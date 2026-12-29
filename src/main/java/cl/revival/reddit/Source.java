package cl.revival.reddit;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import net.ple.sdk.TweakContext;
import net.ple.sdk.UpstreamRequest;
import net.ple.sdk.UpstreamResponse;
import org.json.JSONArray;
import org.json.JSONObject;
import org.json.JSONTokener;

final class Source {
    static final String VERSION="0.1.13-nightly.7";
    static final String AGENT="RedditRevival/"+VERSION+" (PROJECT Legacy reader)";
    static final class Failure extends IOException {
        private static final long serialVersionUID=1;
        final int status;
        final String retry;
        Failure(int status){this(status,null);}
        Failure(int status,String retry){super("HTTP "+status);this.status=status;this.retry=retry;}
    }
    static final class Pending extends IOException {
        private static final long serialVersionUID=1;
    }
    private static final long HOUR=3600000L, RETAIN=7*24*HOUR;
    private static final int MAX_WAIT_MS=650;
    private static final class Entry {
        final long expires;
        final String data;
        Entry(String data,long expires){this.data=data;this.expires=expires;}
    }
    private final TweakContext ctx;
    private final LinkedHashMap<String,Entry> cache = new LinkedHashMap<String,Entry>(16,0.75f,true);
    private final HashMap<String,FutureTask<String>> inFlight=new HashMap<String,FutureTask<String>>();
    // Serial, bounded backup queue. A stuck redirect must never take a PullPush slot.
    private final LinkedHashMap<String,FutureTask<String>> backups=new LinkedHashMap<String,FutureTask<String>>();
    private final Set<String> emptyOnPullPush=new HashSet<String>();
    private long backupStarted;
    private final LinkedHashMap<String,Long> failed=new LinkedHashMap<String,Long>();
    private final Map<String,Long> blocked = new HashMap<String,Long>();
    private volatile int generation;
    private int used;
    Source(TweakContext c){ctx=c;}
    synchronized void reset(){
        generation++;
        List<FutureTask<String>> stop=new ArrayList<FutureTask<String>>(inFlight.values());
        stop.addAll(backups.values());
        inFlight.clear();backups.clear();emptyOnPullPush.clear();
        for(FutureTask<String> task:stop)task.cancel(true);
        failed.clear();cache.clear();used=0;
        blocked.clear();
    }
    static String read(InputStream in,int limit) throws IOException {
        byte[] buf=new byte[4096]; ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        int n;
        while((n=in.read(buf))!=-1){
            if(n>limit-bytes.size())throw new IOException("size");
            bytes.write(buf,0,n);
        }
        return bytes.toString("UTF-8");
    }
    // Reddit 2.x uses Volley. Share one deadline across all parts of a single request.
    static long deadline() {
        return System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(1700);
    }

    void prefetch(ArchiveQuery query) {
        try {
            load(query.pullUrl, null, null, query, 0);
        } catch (Exception unavailable) {
            // A warm-up never delays the screen that requested it.
        }
    }

    synchronized void prefetchThread(String id) throws Exception {
        if (inFlight.size() < 2) prefetch(ArchiveQuery.thread(id));
    }

    JSONArray rows(ArchiveQuery query, long deadline) throws Exception {
        return new JSONArray(load(query.pullUrl, null, null, query, deadline));
    }

    Map<String,JSONObject> cachedComments(String postId, Set<String> wanted) throws Exception {
        String url=ArchiveQuery.thread(postId).pullUrl;
        String prefix=ArchiveQuery.PULL+"comment/?ids=";
        List<String> pages=new ArrayList<String>();
        synchronized(this){
            long now=System.currentTimeMillis();
            Entry hit=cache.get(url);
            if(hit!=null && hit.expires>now)pages.add(hit.data);
            // A later tap can request a different subset of an earlier batch.
            for(Map.Entry<String,Entry> page:cache.entrySet()){
                String path=page.getKey();
                if(!path.startsWith(prefix)||page.getValue().expires<=now)continue;
                int end=path.indexOf('&',prefix.length());
                if(end<0)continue;
                for(String id:path.substring(prefix.length(),end).split(",")){
                    if(wanted.contains(id)){pages.add(page.getValue().data);break;}
                }
            }
        }
        // Parse outside the cache lock. Never return mutable state shared with another screen.
        Map<String,JSONObject> found=new LinkedHashMap<String,JSONObject>();
        String link="t3_"+postId;
        for(String page:pages){
            JSONArray rows=new JSONArray(page);
            for(int i=0;i<rows.length();i++){
                JSONObject row=rows.getJSONObject(i);
                String id=row.optString("id");
                if(wanted.contains(id)&&link.equals(row.optString("link_id"))&&!found.containsKey(id))found.put(id,row);
            }
            if(found.size()==wanted.size())break;
        }
        return found;
    }

    private String load(String url, String key, String persist, boolean warm) throws Exception {
        int wait = MAX_WAIT_MS;
        if (url.startsWith("https://redlisten.com/reddit/")) wait = 1500;
        if (url.startsWith("https://www.reddit.com/user/")) wait = 4000;
        if (url.startsWith("https://api.redlisten.com/comments/")) wait = 10000;
        return load(url, key, persist, null, warm ? 0 : System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(wait));
    }

    private void start(FutureTask<String> task, boolean backup) {
        if (backup) backupStarted = System.nanoTime();
        Thread worker=new Thread(task,backup?"Revival-backup":"Revival-reader");
        worker.setDaemon(true);
        worker.start();
    }

    // A worker that hands its request to the backup queue returns null. Only the final
    // result is cached, under the original logical key, so late data cannot be overwritten.
    private String load(final String url, final String key, final String persist, final ArchiveQuery query,
                        long deadline) throws Exception {
        boolean openThread = query != null ? query.comments : url.startsWith("https://api.redlisten.com/comments/");
        FutureTask<String> task;
        synchronized(this){
            long now=System.currentTimeMillis();
            Entry hit=cache.get(url);
            if(hit!=null&&hit.expires>now)return hit.data;
            Long retry=failed.get(url);
            if(retry!=null&&Math.abs(retry.longValue())>now)throw new Failure(retry.longValue()<0?202:503);
            if(backups.containsKey(url)) task=null;
            else {
                task=inFlight.get(url);
                if(task==null){
                    int limit = query == null || query.isDiscussionList() ? 2 : 5;
                    if (openThread && deadline != 0) limit = 6;
                    if(inFlight.size()>=limit)throw new Failure(503);
                    task=schedule(url,key,persist,query,false,false);
                }
            }
        }
        if(deadline==0)throw new Pending();
        if(task!=null){
            String data=await(task,deadline);
            if(data!=null)return data;
        }
        boolean confirmedEmpty;
        synchronized(this){
            // Completion can race the handoff. A finished backup has already stored its result.
            Entry ready=cache.get(url);
            if(ready!=null&&ready.expires>System.currentTimeMillis())return ready.data;
            task=backups.get(url);
            if(task==null)throw new Failure(503);
            confirmedEmpty=emptyOnPullPush.contains(url);
            // All lookups behind the same slow backup share one grace period.
            long grace=backupStarted+TimeUnit.MILLISECONDS.toNanos(350);
            if(grace-deadline<0)deadline=grace;
        }
        try{return await(task,deadline);}
        catch(Pending late){
            // A real empty listing ends the old client's spinner. The worker can still populate
            // the cache for a refresh. Keep the retry notice for transport failures and cold links.
            if(confirmedEmpty && query!=null && query.warmThread==null)return "[]";
            throw late;
        }
    }

    private FutureTask<String> schedule(final String url,final String key,final String persist,
                                        final ArchiveQuery query,final boolean backup,final boolean emptyPrimary){
        final int gen=generation;
        final Map<String,FutureTask<String>> jobs=backup?backups:inFlight;
        FutureTask<String> task=new FutureTask<String>(new Callable<String>(){
            public String call()throws Exception{
                try{return download(url,key,persist,query,gen,backup,emptyPrimary);}
                catch(Exception ex){
                    synchronized(Source.this){
                        if(gen==generation){
                            boolean computing=ex instanceof Failure&&((Failure)ex).status==202;
                            if(computing||query!=null||!(ex instanceof Failure)){
                                failed.put(url,Long.valueOf(computing?-(System.currentTimeMillis()+60000L):System.currentTimeMillis()+10000L));
                                if(failed.size()>12)failed.remove(failed.keySet().iterator().next());
                            }
                            int status=ex instanceof Failure?((Failure)ex).status:502;
                            ctx.log().warn("Descarga pendiente de reintento · "+status+" · "+ex.getClass().getSimpleName());
                        }
                    }
                    throw ex;
                }
            }
        }){
            @Override protected void done(){
                synchronized(Source.this){
                    if(jobs.get(url)!=this)return;
                    jobs.remove(url);
                    if(backup){
                        emptyOnPullPush.remove(url);
                        if(!jobs.isEmpty())start(jobs.values().iterator().next(),true);
                    }
                    // A direct link was explicitly opened, even if Reddit has since given up
                    // waiting. Start its comments after releasing the post's own slot.
                    if(query!=null && query.warmThread!=null){
                        Entry post=cache.get(url);
                        if(post!=null && post.expires>System.currentTimeMillis() && !"[]".equals(post.data)
                                && ctx.settings().getBoolean("archiveDetails")){
                            try{prefetch(ArchiveQuery.thread(query.warmThread));}
                            catch(Exception ignored){/* The next tap can try again. */}
                        }
                    }
                }
            }
        };
        jobs.put(url,task);
        if(backup&&emptyPrimary)emptyOnPullPush.add(url);
        if(!backup||jobs.size()==1)start(task,backup);
        return task;
    }

    private static String await(FutureTask<String> task,long deadline)throws Exception{
        try{
            return task.get(Math.max(0L,deadline-System.nanoTime()),TimeUnit.NANOSECONDS);
        }
        catch(TimeoutException stillRunning){throw new Pending();}
        catch(InterruptedException stopped){Thread.currentThread().interrupt();throw new Pending();}
        catch(ExecutionException error){
            Throwable cause=error.getCause();
            if(cause instanceof Exception)throw (Exception)cause;
            throw new IOException("download",cause);
        }
    }
    private synchronized void pause(String provider, int gen, long millis) {
        if (gen != generation) return;
        Long current = blocked.get(provider);
        long until = System.currentTimeMillis() + millis;
        if (current == null || until > current) blocked.put(provider, until);
    }

    private String request(String url, String key, String persist, int gen) throws Exception {
        String provider = java.net.URI.create(url).getHost();
        synchronized (this) {
            Long until = blocked.get(provider);
            if (until != null && until > System.currentTimeMillis()) throw new Failure(429);
        }
        try {
            return fetch(url, key, persist, gen);
        } catch (Failure failure) {
            if (failure.status == 429) {
                String retry = failure.retry;
                int seconds = retry != null && retry.matches("[0-9]{1,8}") ? Math.max(1, Integer.parseInt(retry)) : 60;
                pause(provider, gen, seconds * 1000L);
            }
            throw failure;
        }
    }

    private String archivePage(ArchiveQuery query, String url, int gen) throws Exception {
        String content = request(url, null, null, gen);
        boundDepth(content);
        JSONArray rows = query.parse(content);
        String provider = url.equals(query.pullUrl) ? "PullPush" : "Arctic Shift";
        ctx.log().info(provider + " · " + (query.comments ? "comentarios" : "publicaciones") + " · " + rows.length());
        return rows.toString();
    }

    private String archive(ArchiveQuery query, int gen) throws Exception {
        if (query.isDiscussionList()) {
            // This optional sample runs in a single background slot. Do not retry it on every swipe.
            try {
                JSONArray recent = new JSONArray(archivePage(query,query.pullUrl,gen));
                Map<String,JSONArray> roots = ArchiveQuery.rootsByPost(recent);
                String ids = ArchiveQuery.discussionIds(roots);
                if (ids.isEmpty()) return "[]";
                ArchiveQuery lookup = ArchiveQuery.byId(false,ids);
                JSONArray posts = new JSONArray(archivePage(lookup,lookup.pullUrl,gen));
                JSONArray sample = query.discussions(roots,ids,posts);
                if (sample.length() > 0) ctx.log().info("Popular · hilos con comentarios listos para actualizar");
                return sample.toString();
            } catch (Exception missing) {
                return "[]";
            }
        }
        // PullPush comes first so a redirect loop in Arctic Shift cannot delay usable results.
        String primary = null;
        try {
            primary = archivePage(query, query.pullUrl, gen);
            if (!"[]".equals(primary)) return primary;
        } catch (Exception failure) {
            if (failure instanceof Failure) {
                int status = ((Failure)failure).status;
                if (status == 401 || status == 403 || status == 410) throw failure;
            }
            ctx.log().info("PullPush · consulta no disponible · " + failure.getClass().getSimpleName());
        }
        synchronized(this) {
            if (gen != generation || Thread.currentThread().isInterrupted()) throw new IOException("stopped");
            Long until=blocked.get(java.net.URI.create(query.arcticUrl).getHost());
            if (backups.size()>=4 || (until!=null && until>System.currentTimeMillis())) {
                if (primary!=null) return primary;
                throw new Failure(503);
            }
            schedule(query.pullUrl,null,null,query,true,primary!=null);
        }
        return null;
    }

    private String fallback(ArchiveQuery query,int gen,boolean emptyPrimary)throws Exception{
        try {
            return archivePage(query, query.arcticUrl, gen);
        } catch (Exception failure) {
            // A failing archive must not consume workers on every subsequent search.
            int status = failure instanceof Failure ? ((Failure)failure).status : 502;
            if (status >= 500 || (status >= 300 && status < 400)) {
                pause(java.net.URI.create(query.arcticUrl).getHost(), gen, 120000L);
            }
            if (emptyPrimary) return "[]";
            throw failure;
        }
    }

    // No incoming headers, device identifiers or request bodies enter this client.
    private String download(String url,String key,String persist,ArchiveQuery query,int gen,
                            boolean backup,boolean emptyPrimary)throws Exception{
        boolean paid=key!=null;
        String content = query == null ? request(url,key,persist,gen) :
            backup ? fallback(query,gen,emptyPrimary) : archive(query,gen);
        if(content==null)return null;
        boundDepth(content);
        if(query==null && url.startsWith(FEED_URL)){
            JSONArray raw=new JSONObject(content).getJSONArray("data"), compact=new JSONArray();
            for(int i=0;i<raw.length();i++){
                JSONObject row=raw.optJSONObject(i);
                if(row==null || row.isNull("title") || !row.isNull("removed_by_category") ||
                   row.optBoolean("over_18") || row.optBoolean("quarantine"))continue;
                JSONObject keep=new JSONObject();
                for(String field:FEED_FIELDS)if(!row.isNull(field))keep.put(field,row.get(field));
                if(keep.has("selftext"))keep.put("selftext",Models.clip(keep.optString("selftext"),1600));
                Media.copy(keep,row);
                compact.put(keep);
            }
            content=new JSONObject().put("data",compact).toString();
            String sub=url.substring(FEED_URL.length(),url.indexOf('&'));
            if(known(sub)&&content.length()<30000 && compact.length()>0 && gen==generation){
                try{ctx.storage().put("feed-"+sub,System.currentTimeMillis()+"\n"+content);}
                catch(RuntimeException full){ctx.log().warn("No se pudo guardar la portada");}
            }
            ctx.log().info("PullPush · "+compact.length()+" publicaciones recibidas");
        }
        if(persist!=null)validate(content,persist);
        long now=System.currentTimeMillis();
        synchronized(this){
            if(gen!=generation)throw new IOException("stopped");
            failed.remove(url);
            if(content.length()<(query!=null?512000:90000)){
                Entry old=cache.remove(url);
                if(old!=null)used-=old.data.length();
                while((used+content.length()>768000||cache.size()>=12)&&!cache.isEmpty()){
                    String first=cache.keySet().iterator().next();
                    used-=cache.remove(first).data.length();
                }
                long lifetime = paid || "[]".equals(content) ? 60000L : HOUR;
                if (query != null && query.isDiscussionList() && "[]".equals(content)) lifetime = 600000L;
                cache.put(url,new Entry(content,now+lifetime));
                used+=content.length();
            }
        }
        if(persist!=null&&known(persist)&&content.length()<=32000&&gen==generation){
            try{ctx.storage().put("public-"+persist,now+"\n"+content);}
            catch(RuntimeException full){ctx.log().warn("No se pudo guardar la copia privada");}
        }
        if(persist!=null&&gen==generation)ctx.log().info("Descarga pública lista · desliza para actualizar");
        return content;
    }
    private String fetch(String url,String key,String slug,int gen)throws Exception{
        boolean paid=key!=null;
        boolean topic=!paid&&url.startsWith("https://redlisten.com/reddit/");
        if(!paid&&(slug!=null||topic)&&ctx.settings().getBoolean("androidNetwork")){
            try{
                String result=topic?PhoneHttps.topic(url.substring("https://redlisten.com/reddit/".length(),url.indexOf('?')),ctx.deviceSdkInt())
                                   :PhoneHttps.get(slug,ctx.deviceSdkInt());
                ctx.log().info("Vista pública recibida por HTTPS del sistema");
                return result;
            }catch(Failure http){throw http;}
            catch(IOException unavailable){
                ctx.log().info("HTTPS del sistema · "+unavailable.getClass().getSimpleName()+" · probando PLE");
            }catch(RuntimeException unavailable){
                ctx.log().info("HTTPS del sistema no disponible · probando PLE");
            }
        }
        if(gen!=generation||Thread.currentThread().isInterrupted())throw new IOException("stopped");
        UpstreamRequest request=UpstreamRequest.get(url).header("Accept","application/json")
            .header("User-Agent",AGENT);
        if(paid){
            if(!url.startsWith("https://api.redlisten.com/")||!key.matches("rl_live_[A-Za-z0-9_-]{6,190}"))throw new Failure(401);
            request.header("Authorization","Bearer "+key);
        }
        UpstreamResponse resp=ctx.upstream().execute(request);
        try{
            int status=resp.statusCode();
            if(status!=200)throw new Failure(status,resp.header("Retry-After"));
            int max=paid||url.startsWith(ArchiveQuery.ARCTIC)||url.startsWith(ArchiveQuery.PULL)?1048576:98304;
            if(resp.contentLength()>max)throw new IOException("size");
            String type=resp.header("Content-Type");
            if(type==null||type.toLowerCase(Locale.US).indexOf("json")<0)throw new IOException("format");
            String content=read(resp.body(),max).trim();
            if(!(content.startsWith("{")||content.startsWith("[")))throw new IOException("format");
            return content;
        }finally{resp.close();}
    }
    private static boolean known(String slug){return slug.matches("android|aww|technology");}
    private static JSONObject validate(String raw,String slug)throws Exception{
        boundDepth(raw);
        JSONObject page=new JSONObject(raw);
        if(!("r/"+slug).equalsIgnoreCase(page.optString("subreddit")))throw new IOException("layout");
        for(String name:new String[]{"top_threads_this_week","newest_posts"}){
            JSONArray arr=page.optJSONArray(name);
            if(arr==null)continue;
            for(int i=0;i<Math.min(10,arr.length());i++){
                JSONObject row=arr.optJSONObject(i);
                if(row==null)continue;
                JSONObject post=Models.preview(row,"https://redlisten.com/r/"+slug);
                if(post!=null&&slug.equalsIgnoreCase(post.getJSONObject("data").getString("subreddit")))return page;
            }
        }
        throw new IOException("empty");
    }
    private static final class Saved {
        final long time;
        final JSONObject page;
        final boolean pc;
        Saved(long t,JSONObject p,boolean fromPC){time=t;page=p;pc=fromPC;}
        boolean fresh(){return System.currentTimeMillis()-time<HOUR;}
        JSONObject view()throws Exception{
            page.remove("_rr_copy");
            if(!fresh()||pc){
                java.text.SimpleDateFormat fmt=new java.text.SimpleDateFormat("dd/MM HH:mm",Locale.US);
                page.put("_rr_copy",(pc?"Copia del PC":"Copia local")+" · "+fmt.format(new java.util.Date(time)));
            }
            return page;
        }
    }
    // Only three public communities are eligible for persistence. Never save settings, searches or keys.
    private Saved snapshot(String slug){
        if(!known(slug))return null;
        long now=System.currentTimeMillis();
        Saved local=null;
        try{
            String record=ctx.storage().get("public-"+slug);
            if(record!=null){
                int pos=record.indexOf('\n');
                long time=Long.parseLong(record.substring(0,pos));
                if(time>now-RETAIN&&time<=now+300000L&&record.length()<=32018)
                    local=new Saved(time,validate(record.substring(pos+1),slug),false);
                else ctx.storage().remove("public-"+slug);
            }
        }catch(Exception ignored){}
        try{
            String root=System.getenv("EXTERNAL_STORAGE");
            File folder=new File(root==null?"/sdcard":root,"Android/data/net.ple.manager/files/RedditRevival");
            File f=new File(folder,slug+".json");
            long time=f.lastModified();
            if(!f.isFile()||time>now+300000L||time<=now-RETAIN||f.length()>98304||
                (local!=null&&local.time>time)||!folder.getCanonicalFile().equals(f.getCanonicalFile().getParentFile()))return local;
            FileInputStream in=new FileInputStream(f);
            try{return new Saved(time,validate(read(in,98304),slug),true);}
            finally{in.close();}
        }catch(Exception ignored){return local;}
    }
    JSONObject localCopy(String slug)throws Exception{
        Saved saved=snapshot(slug);
        return saved==null?null:saved.view();
    }
    private String endpoint(String slug){return "https://redlisten.com/r/"+slug+"?format=json";}
    void warm(String slug){
        if(!slug.matches("[a-z0-9_]{1,32}"))return;
        Saved saved=snapshot(slug);
        if(saved!=null&&saved.fresh())return;
        try{load(endpoint(slug),null,slug,true);}catch(Exception ignored){}
    }
    JSONObject preview(String slug,boolean keyword)throws Exception{
        if(!slug.matches(keyword?"[a-z0-9][a-z0-9-]{0,47}":"[a-z0-9_]{1,32}"))throw new Failure(400);
        if(keyword){
            String raw=load("https://redlisten.com/reddit/"+slug+"?format=json",null,null,false);
            JSONObject page=new JSONObject(raw);
            if(page.optJSONArray("sample_posts")==null)throw new IOException("layout");
            page.remove("_rr_copy");
            return page;
        }
        Saved saved=snapshot(slug);
        if(saved!=null&&saved.fresh())return saved.view();
        try{
            String raw=load(endpoint(slug),null,slug,saved!=null);
            JSONObject page=validate(raw,slug);
            page.remove("_rr_copy");
            return page;
        }catch(Exception failure){
            if(saved!=null){
                if(failure instanceof Failure){
                    int status=((Failure)failure).status;
                    if(status==403||status==404||status==410)throw failure;
                }
                return saved.view();
            }
            throw failure;
        }
    }
    static String param(String v) throws Exception { return URLEncoder.encode(v,"UTF-8"); }
    private static final String FEED_URL=ArchiveQuery.PULL+"submission/?subreddit=";
    private static final String[] FEED_FIELDS={"id","subreddit","title","author","score","num_comments","created_utc","permalink","url","thumbnail","is_self","selftext","locked","archived"};
    private static final String SAMPLE_AWW="[{\"id\": \"1x50a9h\", \"subreddit\": \"aww\", \"title\": \"The kitties living outside in my backyard napping\", \"author\": \"FroakieLover3\", \"score\": 20, \"num_comments\": 1, \"created_utc\": 1791906612.0, \"permalink\": \"/r/aww/comments/1x50a9h/the_kitties_living_outside_in_my_backyard_napping/\", \"url\": \"https://i.redd.it/iv1jxzeca9vh1.jpeg\", \"thumbnail\": \"https://preview.redd.it/iv1jxzeca9vh1.jpeg?width=140&height=105&auto=webp&s=1a461e1161f6cfa8779b4b199d09f296278f8722\", \"is_self\": false, \"selftext\": \"\", \"link_flair_text\": \"Copia incluida · r/aww\"}, {\"id\": \"1x4zupi\", \"subreddit\": \"aww\", \"title\": \"Cute trainer but doesn’t do his job\", \"author\": \"imprettynerdy\", \"score\": 13, \"num_comments\": 2, \"created_utc\": 1791905630.0, \"permalink\": \"/r/aww/comments/1x4zupi/cute_trainer_but_doesnt_do_his_job/\", \"url\": \"https://i.redd.it/x0am5fhf79vh1.jpeg\", \"thumbnail\": \"https://preview.redd.it/x0am5fhf79vh1.jpeg?width=140&height=105&auto=webp&s=9de61e4ffc4273ade579678ae26f4d910a398ab7\", \"is_self\": false, \"selftext\": \"\", \"link_flair_text\": \"Copia incluida · r/aww\"}, {\"id\": \"1x4zucv\", \"subreddit\": \"aww\", \"title\": \"Jake from our shelter is flirting with the cute Bria. His ex, Exillia, may not be happy to see this 😄\", \"author\": \"sonia72quebec\", \"score\": 32, \"num_comments\": 6, \"created_utc\": 1791905608.0, \"permalink\": \"/r/aww/comments/1x4zucv/jake_from_our_shelter_is_flirting_with_the_cute/\", \"url\": \"https://i.redd.it/6roojq6d79vh1.jpeg\", \"thumbnail\": \"https://preview.redd.it/6roojq6d79vh1.jpeg?width=140&height=100&auto=webp&s=88a6cca8452c093113e9f8ada7ebf5ea3b2d5a5f\", \"is_self\": false, \"selftext\": \"\", \"link_flair_text\": \"Copia incluida · r/aww\"}, {\"id\": \"1x4zlm4\", \"subreddit\": \"aww\", \"title\": \"the lady checking the schedule, I'll be back\", \"author\": \"latinabusinesswoman\", \"score\": 5, \"num_comments\": 2, \"created_utc\": 1791905071.0, \"permalink\": \"/r/aww/comments/1x4zlm4/the_lady_checking_the_schedule_ill_be_back/\", \"url\": \"https://i.redd.it/yg2yjpjr59vh1.jpeg\", \"thumbnail\": \"https://preview.redd.it/yg2yjpjr59vh1.jpeg?width=140&height=140&crop=1:1,smart&auto=webp&s=fff055c613ed02e11ceb28388f80a9fab0feaea5\", \"is_self\": false, \"selftext\": \"\", \"link_flair_text\": \"Copia incluida · r/aww\"}]";
    JSONArray includeDiscussions(String sub, JSONArray recent) {
        try {
            JSONArray sample = rows(ArchiveQuery.discussions(sub),0);
            if (sample.length() == 0) return recent;
            java.util.Set<String> ids = new java.util.HashSet<String>();
            for (int i=0;i<sample.length();i++) ids.add(sample.getJSONObject(i).getString("id"));
            for (int i=0;i<recent.length();i++) {
                JSONObject post = recent.optJSONObject(i);
                if (post != null && !ids.contains(post.optString("id"))) sample.put(post);
            }
            return sample;
        } catch (Exception notReady) {
            return recent;
        }
    }
    JSONArray archiveFeed(String sub,boolean warm)throws Exception{
        if(!sub.matches("[a-z0-9_]{1,32}"))throw new Failure(400);
        try{
            String data=load(FEED_URL+sub+"&size=8",null,null,warm);
            return new JSONObject(data).getJSONArray("data");
        }catch(Exception unavailable){
            if(warm)throw unavailable;
            return savedFeed(sub,unavailable);
        }
    }
    synchronized FutureTask<String> feedTask(String sub){
        return inFlight.get(FEED_URL+sub+"&size=8");
    }
    JSONArray savedFeed(String sub,Exception unavailable)throws Exception{
        return savedFeed(sub,unavailable,true);
    }
    JSONArray savedFeed(String sub,Exception unavailable,boolean allowSample)throws Exception{
        String saved=known(sub)?ctx.storage().get("feed-"+sub):null;
        if(saved!=null){
            int split=saved.indexOf('\n');
            try{
                long age=System.currentTimeMillis()-Long.parseLong(saved.substring(0,split));
                if(age>=0 && age<RETAIN){
                    JSONArray rows=new JSONObject(saved.substring(split+1)).getJSONArray("data");
                    for(int i=0;i<rows.length();i++)rows.getJSONObject(i).put("link_flair_text","Copia guardada");
                    return rows;
                }
            }catch(Exception malformed){ctx.log().warn("Copia de portada ilegible");}
        }
        if(allowSample&&"aww".equals(sub))return new JSONArray(SAMPLE_AWW);
        throw unavailable;
    }
    JSONObject publicProfile(String user)throws Exception{
        if(!user.matches("[A-Za-z0-9_-]{1,32}"))throw new Failure(400);
        return new JSONObject(load("https://www.reddit.com/user/"+user+"/about.json?raw_json=1",null,null,false));
    }
    Object api(String path,String params,String key) throws Exception {
        if(!path.matches("/(?:r/[A-Za-z0-9_+]{1,102}/(?:hot|rising|controversial|new|top|search|about)|comments/[A-Za-z0-9]{1,18}|search|subreddits/search|user/[A-Za-z0-9_-]{1,32}/(?:submitted|comments|about)|api/info|by_id/t3_[A-Za-z0-9]{1,18})"))throw new Failure(400);
        String data=load("https://api.redlisten.com"+path+"?raw_json=1&limit=15"+params,key,null,false);
        boundDepth(data);
        Object value=new JSONTokener(data).nextValue();
        if(path.startsWith("/comments/")){
            if(!(value instanceof JSONArray))throw new IOException("thread");
            JSONArray pair=(JSONArray)value;
            if(pair.length()!=2)throw new IOException("thread");
            normalize(pair.getJSONObject(0));normalize(pair.getJSONObject(1));
        }else if(path.endsWith("/about")){
            JSONObject about=(JSONObject)value;
            if(!about.has("data"))value=Models.row(path.startsWith("/r/")?"t5":"t2",about);
            if(path.startsWith("/r/")){
                JSONObject d=((JSONObject)value).getJSONObject("data");
                if(d.optBoolean("quarantine")||"private".equals(d.optString("subreddit_type")))throw new Failure(403);
                String sub=path.split("/")[2];
                JSONObject defaults=Models.community(sub,0,"").getJSONObject("data");
                java.util.Iterator<?> it=defaults.keys();
                while(it.hasNext()){String k=(String)it.next(); Models.def(d,k,defaults.get(k));}
            }
        }else normalize((JSONObject)value);
        return value;
    }
    static void boundDepth(String data)throws IOException{
        // Bound nesting before Android 4.4's recursive JSON parser runs.
        boolean quoted=false; int depth=0;
        for(int i=0;i<data.length();i++){
            char c=data.charAt(i);
            if(quoted&&c=='\\'){i++;continue;}
            if(c=='"')quoted=!quoted;
            if(!quoted){
                if(c=='['||c=='{'){if(++depth>70)throw new IOException("depth");}
                if(c==']'||c=='}')depth--;
            }
        }
    }
    private static void normalize(JSONObject obj)throws Exception {
        JSONArray in=obj.getJSONObject("data").getJSONArray("children"),out=new JSONArray();
        for(int i=0;i<in.length();i++){
            JSONObject row=in.optJSONObject(i);
            if(row==null)continue;
            JSONObject d=row.optJSONObject("data");
            if(d==null)continue;
            String kind=row.optString("kind");
            if("t3".equals(kind)){
                if(d.optBoolean("promoted")||d.optBoolean("quarantine")||d.isNull("title")||d.isNull("id"))continue;
                Models.def(d,"name","t3_"+d.getString("id"));
                Models.fill(d);
            }else if(!"t1".equals(kind)&&!"t5".equals(kind)&&!"more".equals(kind))continue;
            out.put(row);
        }
        obj.getJSONObject("data").put("children",out).put("dist",out.length());
    }
}
