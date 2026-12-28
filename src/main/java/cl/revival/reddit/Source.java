package cl.revival.reddit;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.net.URLEncoder;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.HashMap;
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
    static final String AGENT="RedditRevival/0.1.12 (PROJECT Legacy reader)";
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
    private final LinkedHashMap<String,Long> failed=new LinkedHashMap<String,Long>();
    private long waitPublic,waitKey;
    private volatile int generation;
    private int used;
    Source(TweakContext c){ctx=c;}
    synchronized void reset(){
        generation++;
        for(FutureTask<String> task:new java.util.ArrayList<FutureTask<String>>(inFlight.values()))task.cancel(true);
        inFlight.clear();failed.clear();cache.clear();used=0;waitKey=0;waitPublic=0;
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
    // The old Volley client gives up long before a slow DNS lookup can finish.
    // Each URL has at most one worker. Network I/O never holds the cache lock.
    private String load(final String url,final String key,final String persist,boolean warm)throws Exception{
        boolean openThread=!warm&&(url.startsWith(ARCHIVE+"comments/")||url.startsWith("https://api.redlisten.com/comments/"));
        FutureTask<String> task;
        synchronized(this){
            long now=System.currentTimeMillis();
            Entry hit=cache.get(url);
            if(hit!=null&&hit.expires>now)return hit.data;
            if((key!=null?waitKey:waitPublic)>now)throw new Failure(429);
            Long retry=failed.get(url);
            if(retry!=null&&Math.abs(retry.longValue())>now)throw new Failure(retry.longValue()<0?202:503);
            task=inFlight.get(url);
            if(task==null){
                if(inFlight.size()>=(openThread?3:2))throw new Pending();
                final int gen=generation;
                task=new FutureTask<String>(new Callable<String>(){
                    public String call()throws Exception{
                        try{return download(url,key,persist,gen);}
                        catch(Exception ex){
                            synchronized(Source.this){
                                if(gen==generation){
                                    boolean computing=ex instanceof Failure&&((Failure)ex).status==202;
                                    if(computing||!(ex instanceof Failure)){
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
                        synchronized(Source.this){if(inFlight.get(url)==this)inFlight.remove(url);}
                    }
                };
                inFlight.put(url,task);
                Thread thread=new Thread(task,"Revival-reader");
                thread.setDaemon(true);
                thread.start();
            }
        }
        if(warm)throw new Pending();
        try{
            // Keep a little more time for an explicit search. Never hold up the feed.
            int budget=url.startsWith("https://redlisten.com/reddit/")||url.contains("/search?")?1500:MAX_WAIT_MS;
            if(url.startsWith("https://www.reddit.com/user/"))budget=4000;
            if(url.contains("&limit=25&sort=desc"))budget=3500;
            return task.get(openThread||url.contains("/comments/ids?")?10000:budget,TimeUnit.MILLISECONDS);
        }
        catch(TimeoutException stillRunning){throw new Pending();}
        catch(InterruptedException stopped){Thread.currentThread().interrupt();throw new Pending();}
        catch(ExecutionException error){
            Throwable cause=error.getCause();
            if(cause instanceof Exception)throw (Exception)cause;
            throw new IOException("download",cause);
        }
    }
    // No incoming headers, query strings, device identifiers or bodies enter this client.
    private String download(String url,String key,String persist,int gen)throws Exception{
        boolean paid=key!=null;
        String content;
        try{
            if(url.startsWith(ARCHIVE+"posts/search?subreddit=") && url.endsWith("&limit=8&sort=desc")){
                try{
                    content=fetch(url,key,persist,gen);
                    boundDepth(content);
                    new JSONObject(content).getJSONArray("data");
                }catch(Exception failure){
                    if(failure instanceof Failure){
                        int status=((Failure)failure).status;
                        if(status<300 || (status>=400 && status<500))throw failure;
                    }
                    if(gen!=generation || Thread.currentThread().isInterrupted())throw failure;
                    String sub=url.substring((ARCHIVE+"posts/search?subreddit=").length(),url.indexOf('&'));
                    if(!sub.matches("[a-z0-9_]{1,32}"))throw failure;
                    ctx.log().info("Portada: Arctic Shift no disponible; consultando PullPush");
                    content=fetch("https://api.pullpush.io/reddit/search/submission/?subreddit="+sub+"&size=8",null,null,gen);
                    boundDepth(content);
                    new JSONObject(content).getJSONArray("data");
                }
            }else content=fetch(url,key,persist,gen);
        }catch(Failure failure){
            if(failure.status==429){
                String retry=failure.retry;
                int seconds=retry!=null&&retry.matches("[0-9]{1,8}")?Math.max(1,Integer.parseInt(retry)):60;
                synchronized(this){
                    long until=System.currentTimeMillis()+seconds*1000L;
                    if(gen==generation){if(paid)waitKey=until;else waitPublic=until;}
                }
            }
            throw failure;
        }
        boundDepth(content);
        if(persist!=null)validate(content,persist);
        long now=System.currentTimeMillis();
        synchronized(this){
            if(gen!=generation)throw new IOException("stopped");
            failed.remove(url);
            if(content.length()<(url.startsWith(ARCHIVE)?512000:90000)){
                Entry old=cache.remove(url);
                if(old!=null)used-=old.data.length();
                while((used+content.length()>768000||cache.size()>=12)&&!cache.isEmpty()){
                    String first=cache.keySet().iterator().next();
                    used-=cache.remove(first).data.length();
                }
                cache.put(url,new Entry(content,now+(paid?60000L:HOUR)));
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
            int max=paid||url.startsWith(ARCHIVE)||url.startsWith("https://api.pullpush.io/")?1048576:98304;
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
    private static final String ARCHIVE="https://arctic-shift.photon-reddit.com/api/";
    JSONArray archiveFeed(String sub,boolean warm)throws Exception{
        if(!sub.matches("[a-z0-9_]{1,32}"))throw new Failure(400);
        String data=load(ARCHIVE+"posts/search?subreddit="+sub+"&limit=8&sort=desc",null,null,warm);
        return new JSONObject(data).getJSONArray("data");
    }
    JSONArray archiveQuery(String collection,String parameter,String value,String title)throws Exception{
        if(!collection.matches("posts|comments")||!parameter.matches("author|subreddit|ids")||value.isEmpty())throw new Failure(400);
        String path=parameter.equals("ids")?"/ids?ids="+param(value):"/search?"+parameter+"="+param(value)+"&limit=25&sort=desc";
        if(!title.isEmpty())path+="&title="+param(title);
        return new JSONObject(load(ARCHIVE+collection+path,null,null,false)).getJSONArray("data");
    }
    JSONObject publicProfile(String user)throws Exception{
        if(!user.matches("[A-Za-z0-9_-]{1,32}"))throw new Failure(400);
        return new JSONObject(load("https://www.reddit.com/user/"+user+"/about.json?raw_json=1",null,null,false));
    }
    JSONArray archivedPosts(String ids)throws Exception{
        if(!ids.matches("[a-zA-Z0-9]{1,18}(,[a-zA-Z0-9]{1,18}){0,19}"))throw new Failure(400);
        return new JSONObject(load(ARCHIVE+"posts/ids?ids="+ids,null,null,false)).getJSONArray("data");
    }
    JSONArray archivedComments(String id,boolean warm)throws Exception{
        if(!id.matches("[a-zA-Z0-9]{1,18}"))throw new Failure(400);
        return new JSONObject(load(ARCHIVE+"comments/search?link_id="+id+"&sort=asc&limit=25&fields=id,author,body,score,parent_id,link_id,created_utc",null,null,warm)).getJSONArray("data");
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
    private static void boundDepth(String data)throws IOException{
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
