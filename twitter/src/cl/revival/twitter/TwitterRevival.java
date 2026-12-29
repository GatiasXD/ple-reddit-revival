package cl.revival.twitter;

import java.io.*;
import java.net.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.*;
import net.ple.sdk.*;
import org.json.*;

/** A protocol translation tweak, not an Android Activity or replacement APK. */
public final class TwitterRevival extends AbstractTweak implements Handler {
    static final String PATCHED="twb.preloading.dev";
    static final String X_WEB_LOGIN="https://x.com/login";
    static final String WEB_NOTICE="web-login-notice";
    static final String[] HOSTS={PATCHED,"api.twitter.com"};
    private TweakContext ctx;private PublicSource source;
    private final LinkedHashMap<String,TweetItem> posts=lru(700);
    private final LinkedHashMap<String,String> names=lru(1000);
    private final LinkedHashMap<String,String> media=lru(700);
    private final LinkedHashMap<String,String> avatars=lru(400);
    private final LinkedHashMap<String,PublicSocial.Profile> profiles=lru(180);
    private final LinkedHashMap<String,String> cursors=lru(150);
    private final LinkedHashMap<String,List<TweetItem>> queries=lru(12);
    private final LinkedHashMap<String,List<TweetItem>> timeline=lru(24);
    private final LinkedHashMap<String,List<TweetItem>> replies=lru(24);
    private List<TweetItem> home=new ArrayList<TweetItem>();private int round=0;private long homeFetch=0,homeMoreFetch=0;
    private boolean stopped=false,homeLoading=false,homeFailed=false;
    private long pcSeen=0;
    private int epoch=0;
    private ExecutorService homeWorker,searchWorker;
    private final Set<String> pendingSearch=new HashSet<String>();
    private final LinkedHashMap<String,Long> searchFetched=lru(20);
    private final Set<String> failedSearch=new HashSet<String>();
    // Leave margin below PLE's handler deadline; a timeout here never interrupts a download.
    private static final long WAIT_MS=22000L;
    // Shorter per-request waits for tests can be set without changing the public settings.
    long waitMs=WAIT_MS;
    static <K,V> LinkedHashMap<K,V> lru(final int max){return new LinkedHashMap<K,V>(16,0.75f,true){protected boolean removeEldestEntry(Map.Entry<K,V> e){return size()>max;}};}
    @Override public void onLoad(TweakContext c)throws Exception{
        super.onLoad(c);ctx=c;source=new PublicSource(c);round=(int)(System.currentTimeMillis()/60000L);
        loadMap("names",names);loadMap("media",media);loadMap("avatars",avatars);
        home=FeedCache.decode(ctx.storage().get(FeedCache.KEY),System.currentTimeMillis());remember(home);
        if(!home.isEmpty()&&source.keyed())try{homeFetch=number(ctx.storage().get("weir-home-fetched"),0);if(homeFetch>System.currentTimeMillis())homeFetch=0;}catch(Exception ignored){}
        if(!home.isEmpty())ctx.log().info("Inicio: "+home.size()+" publicaciones recuperadas de la caché.");
        for(String host:HOSTS){
            // Exact routes for documented old-client resources plus bounded segment fallbacks.
            String[] exact={"/oauth/access_token","/1/account/verify_credentials.json","/1/account/settings.json",
                "/1/client_applications/configuration.json","/1/help/configuration.json","/1/statuses/home_timeline.json",
                "/1/statuses/user_timeline.json","/1/statuses/mentions.json","/1/statuses/show.json","/1/statuses/show/{id}",
                "/1/users/show.json","/1/users/search.json","/1/users/profile_image","/1/related_results/show/{id}",
                "/i/search.json","/1/i/search.json","/1/search.json","/1/search/tweets.json","/i/activity/about_me.json",
                "/i/activity/by_friends.json","/1/i/activity/about_me.json","/1/i/activity/by_friends.json",
                "/i/statuses/{id}/activity/summary.json","/1/i/statuses/{id}/activity/summary.json",
                "/1/trends/current.json","/1/trends/daily.json","/1/trends/{id}","/1/trends.json","/1/trends/available.json",
                "/1/friendships/show.json","/1/users/lookup.json","/1/direct_messages.json","/1/direct_messages/sent.json",
                "/1/favorites.json","/1/friends/ids.json","/1/followers/ids.json","/1/saved_searches.json",
                "/mobile_client_api/{a}","/mobile_client_api/{a}/{b}","/mobile_client_api/{a}/{b}/{c}",
                "/ple-twitter/avatar/{key}","/ple-twitter/media/{key}","/scribe","/1/{a}/{b}","/1/{a}/{b}/{c}",
                "/i/{a}","/i/{a}/{b}","/i/{a}/{b}/{c}","/i/{a}/{b}/{c}/{d}","/oauth/{a}"};
            for(String path:exact){
                c.router().get(host,path,this);
                // Never proxy writes using legacy credentials.
                if(!path.startsWith("/ple-twitter/"))c.router().post(host,path,this);
            }
        }
        ctx.log().info("Twitter Revival 0.1.5 · lector público local · sin cuenta X");
    }
    @Override public void onEnable(){
        synchronized(this){stopped=false;try{if(ctx.settings().getBoolean("preloadHome"))startHomeLocked();}catch(RuntimeException ignored){}}
        ctx.log().info(source.keyed()?"Proveedor Inicio/búsqueda: Weir (clave configurada).":"Proveedor Inicio/búsqueda: fuentes antiguas. Añade la clave Weir en Settings.");
        ctx.log().info("Invitado local: usuario pleguest; contraseña pleguest. Nunca usar credenciales de Twitter en el APK antiguo.");
        // The PLE 1 manager reloads enabled tweaks after Save. A deliberate on/off setting is the
        // supported way to request one notification; never intercept X browser credentials or cookies.
        try{
            if(!ctx.settings().getBoolean("webLogin")){
                if(ctx.storage().get(WEB_NOTICE)!=null)ctx.storage().remove(WEB_NOTICE);
            }else if(ctx.storage().get(WEB_NOTICE)==null){
                if(ctx.notifyUser("Iniciar sesión en Twitter/X (web)",
                        "Abre x.com en el navegador. La cuenta web no se vincula al lector invitado.",X_WEB_LOGIN)){
                    ctx.storage().put(WEB_NOTICE,"1");
                    ctx.log().info("Acceso web solicitado; toca la notificación. El APK sigue en modo invitado.");
                }else ctx.log().warn("No se pudo mostrar el acceso web. Revisa las notificaciones de PLE y vuelve a intentarlo.");
            }
        }catch(RuntimeException unavailable){ctx.log().warn("Acceso al inicio web no disponible en esta versión de PLE.");}
    }
    @Override public Response handle(Request r){
        try{
            Response response=dispatch(r);
            if(response.statusCode()==200&&!r.path().startsWith("/ple-twitter/")&&!r.path().equals("/oauth/access_token"))persistMaps();
            return response;
        }
        catch(PublicSource.Unavailable e){ctx.log().warn("Fuente pública no disponible: HTTP "+e.status);return error(e.status==429?429:503,"Public source unavailable. Retry later.");}
        catch(Exception e){ctx.log().warn("Twitter bridge: "+e.getClass().getSimpleName()+" · "+r.path());return error(503,"Public content unavailable. Retry later.");}
    }
    static Response json(Object o){return Response.json(o.toString()).header("Cache-Control","no-cache");}
    static Response error(int code,String msg){try{return Response.json(code,LegacyJson.obj("error",msg,"errors",new JSONArray().put(LegacyJson.obj("code",code,"message",msg))).toString());}catch(Exception e){return Response.status(code);}}
    static String s(String x){return x==null?"":x;}
    static String query(Request r,String k){return s(r.queryParam(k));}
    static long number(String s,long fallback){try{return Long.parseLong(s);}catch(Exception e){return fallback;}}
    static int count(Request r){return (int)Math.min(40,Math.max(1,number(query(r,"count"),number(query(r,"rpp"),20))));}
    static String prefix(Request r){return PATCHED.equals(r.host())?"http://"+PATCHED:"https://api.twitter.com";}
    static boolean pathIs(String path,String name){return path.equals(name)||path.equals("/1"+name);}
    static String cleanId(String id){return s(id).replaceFirst("\\.json$","");}
    static String pathId(String path){return cleanId(path.substring(path.lastIndexOf('/')+1));}
    private LegacyJson.Names resolver(final Request r){
        return new LegacyJson.Names(){
            public long id(String h){return userId(h);}
            public String avatar(String h,String raw){
                if(LegacyJson.GUEST.equals(h))return "";
                String allowed=allowed(raw,false);
                synchronized(TwitterRevival.this){if(allowed.length()>0)avatars.put(h.toLowerCase(Locale.US),allowed);}
                return prefix(r)+"/ple-twitter/avatar/"+h+".jpg";
            }
            public String media(String raw,boolean video){
                String url=allowed(raw,video);if(url.length()==0)return "";
                String key=digest(url)+(video?".mp4":".jpg");
                synchronized(TwitterRevival.this){media.put(key,url);}
                return prefix(r)+"/ple-twitter/media/"+key;
            }
        };
    }
    private static String digest(String raw){try{byte[] bytes=MessageDigest.getInstance("SHA-256").digest(raw.getBytes("UTF-8"));StringBuilder b=new StringBuilder();for(int i=0;i<16;i++)b.append(String.format(Locale.US,"%02x",bytes[i]&255));return b.toString();}catch(Exception e){throw new IllegalStateException(e);}}
    synchronized long userId(String h){
        if(LegacyJson.GUEST.equals(h))return LegacyJson.GUEST_ID;
        h=s(h).toLowerCase(Locale.US);
        PublicSocial.Profile p=profiles.get(h);
        String real=p==null?"":p.id;
        // Local ID namespace for feed sources that have no numeric user ID. Stable across refreshes.
        long v=8000000000000000000L+(Long.parseLong(digest(h).substring(0,14),16)%900000000000000000L);
        String key=Long.toString(v);names.put(key,h);
        // Keep a real-ID alias, but never change an ID already shown by the legacy client.
        if(PublicSource.validId(real))names.put(real,h);
        return v;
    }
    synchronized String handleFor(Request r){
        String h=PublicSocial.handle(query(r,"screen_name"));if(h.length()>0)return h;
        String id=query(r,"user_id");if(id.isEmpty())id=query(r,"id");
        if(Long.toString(LegacyJson.GUEST_ID).equals(id))return LegacyJson.GUEST;
        return s(names.get(id));
    }
    private synchronized void loadMap(String key,Map<String,String> map){
        try{String raw=ctx.storage().get(key);if(raw==null||raw.length()>1500000)return;JSONObject o=new JSONObject(raw);
            Iterator<?> it=o.keys();while(it.hasNext()){String k=(String)it.next();String v=o.optString(k,"");if(k.length()<100&&v.length()<4096)map.put(k,v);}
        }catch(Exception ignored){}
    }
    private synchronized void persistMaps(){
        try{if(names.size()>0)ctx.storage().put("names",new JSONObject(names).toString());
            if(media.size()>0)ctx.storage().put("media",new JSONObject(media).toString());
            if(avatars.size()>0)ctx.storage().put("avatars",new JSONObject(avatars).toString());
        }catch(Exception ignored){}
    }
    private synchronized void remember(List<TweetItem> rows){
        for(TweetItem t:rows){String id=MediaUrls.statusId(t);if(PublicSource.validId(id)){posts.put(id,t);userId(MediaUrls.handle(t));}}
    }
    private synchronized List<TweetItem> cachedPosts(){return new ArrayList<TweetItem>(posts.values());}
    private static List<TweetItem> page(List<TweetItem> rows,Request r){
        long max=number(query(r,"max_id"),Long.MAX_VALUE),since=number(query(r,"since_id"),0);int count=count(r);
        ArrayList<TweetItem> out=new ArrayList<TweetItem>();
        for(TweetItem t:PublicSource.unique(rows)){long id=number(MediaUrls.statusId(t),0);if(id<=max&&id>since){out.add(t);if(out.size()>=count)break;}}
        return out;
    }
    private JSONArray array(List<TweetItem> rows,LegacyJson.Names n,long reply)throws Exception{
        JSONArray a=new JSONArray();for(TweetItem t:rows){try{a.put(LegacyJson.tweet(t,n,reply));}catch(JSONException ignored){}}return a;
    }
    private synchronized void stopWorkers(){
        stopped=true;epoch++;homeLoading=false;pendingSearch.clear();notifyAll();
        if(homeWorker!=null){homeWorker.shutdownNow();homeWorker=null;}
        if(searchWorker!=null){searchWorker.shutdownNow();searchWorker=null;}
    }
    @Override public void onDisable(){stopWorkers();}
    @Override public void onUnload(){stopWorkers();}
    private synchronized void mergeHome(int generation,List<TweetItem> rows){
        if(stopped||epoch!=generation||rows.isEmpty())return;
        ArrayList<TweetItem> all=new ArrayList<TweetItem>(rows);all.addAll(home);
        List<TweetItem> sorted=PublicSource.unique(all);
        if(sorted.size()>240)sorted=new ArrayList<TweetItem>(sorted.subList(0,240));
        home=sorted;remember(rows);
        try{ctx.storage().put(FeedCache.KEY,FeedCache.encode(home,System.currentTimeMillis()));}catch(Exception ignored){}
        ctx.log().info("Inicio: "+home.size()+" publicaciones disponibles; descarga en progreso.");
        notifyAll();
    }
    private synchronized void finishHome(int generation,boolean failed,boolean more){
        if(stopped||epoch!=generation)return;
        homeLoading=false;homeFailed=failed;
        if(more)homeMoreFetch=System.currentTimeMillis();else{homeFetch=System.currentTimeMillis();if(source.keyed()&&!failed)try{ctx.storage().put("weir-home-fetched",Long.toString(homeFetch));}catch(Exception ignored){}}
        notifyAll();
        ctx.log().info("Inicio: descarga terminada; "+home.size()+" publicaciones disponibles"+(failed?" (fuente vacía o inaccesible).":"."));
    }
    private void startHomeLocked(){startHomeLocked(false);}
    private void startHomeLocked(final boolean more){
        if(stopped||homeLoading)return;
        if(more&&(!source.keyed()||!source.hasMoreHome()||System.currentTimeMillis()-homeMoreFetch<20000))return;
        long interval=source.keyed()?(homeFailed?60000:900000):(homeFailed?15000:45000);
        if(!more&&homeFetch!=0&&System.currentTimeMillis()-homeFetch<interval)return;
        if(homeWorker==null||homeWorker.isShutdown())homeWorker=Executors.newSingleThreadExecutor(PublicSource.DAEMON);
        final int generation=epoch,cycle=round++;
        final List<TweetItem> prior=new ArrayList<TweetItem>(home);
        homeLoading=true;
        ctx.log().info("Inicio: descargando en segundo plano; las peticiones lentas no se cancelan al salir de la pantalla.");
        homeWorker.execute(new Runnable(){public void run(){
            boolean ok=false;
            try{
                PublicSource.Found found=new PublicSource.Found(){public void accept(List<TweetItem> rows){mergeHome(generation,rows);}};
                List<TweetItem> fresh=more?source.moreHome(found):source.discover(cycle,prior,found);
                if(!fresh.isEmpty()){mergeHome(generation,fresh);ok=true;}
            }catch(Exception e){if(!Thread.currentThread().isInterrupted())ctx.log().warn("Inicio: "+e.getClass().getSimpleName());}
            finally{finishHome(generation,!ok,more);}
        }});
    }
    private synchronized void importPcFeed(){
        if(!ctx.settings().getBoolean("pcFeed"))return;
        try{
            File f=PcFeed.file();long stamp=f.lastModified();if(stamp<=0||stamp==pcSeen)return;pcSeen=stamp;
            List<TweetItem> rows=PcFeed.read(f,System.currentTimeMillis());
            if(!rows.isEmpty()){mergeHome(epoch,rows);ctx.log().info("Inicio: "+rows.size()+" publicaciones importadas desde el PC.");}
            else ctx.log().warn("Copia del PC: vacía, vencida o no válida.");
        }catch(Exception e){ctx.log().warn("Copia del PC: "+e.getClass().getSimpleName());}
    }
    private synchronized List<TweetItem> home(Request r)throws Exception{
        importPcFeed();
        List<TweetItem> p=page(home,r);boolean hadRows=!home.isEmpty();
        boolean more=!query(r,"max_id").isEmpty()&&p.size()<count(r)&&source.keyed()&&source.hasMoreHome();
        if(!stopped&&more)startHomeLocked(true);
        else if(!stopped&&(home.isEmpty()||System.currentTimeMillis()-homeFetch>45000||p.size()<count(r)))startHomeLocked();
        // An existing page is returned immediately. A first page waits only until the handler budget,
        // leaving the worker running; an eventual partial or final page is available on refresh.
        if(!hadRows||(more&&p.size()<Math.min(8,count(r)))){
            long deadline=System.nanoTime()+TimeUnit.MILLISECONDS.toNanos(waitMs);
            while(!stopped&&homeLoading&&p.size()<Math.min(8,count(r))){
                long remaining=deadline-System.nanoTime();if(remaining<=0)break;
                wait(Math.max(1,TimeUnit.NANOSECONDS.toMillis(remaining)));p=page(home,r);
            }
        }
        if(home.isEmpty()){
            ctx.log().warn(homeLoading?"Inicio: todavía descargando; espera y vuelve a actualizar.":"Inicio: no hay publicaciones recibidas de los proveedores.");
            throw new IOException("Public feed pending or unavailable");
        }
        return page(home,r);
    }
    private synchronized void mergeSearch(int generation,String q,List<TweetItem> found){
        if(stopped||epoch!=generation||found.isEmpty())return;
        ArrayList<TweetItem> rows=new ArrayList<TweetItem>(found);
        List<TweetItem> old=queries.get(q);if(old!=null)rows.addAll(old);
        rows.addAll(TweetSearch.filter(cachedPosts(),q));
        List<TweetItem> sorted=PublicSource.unique(rows);
        if(sorted.size()>120)sorted=new ArrayList<TweetItem>(sorted.subList(0,120));
        queries.put(q,sorted);remember(sorted);notifyAll();
    }
    private void startSearchLocked(final String q){
        if(stopped||pendingSearch.contains(q)||pendingSearch.size()>=4)return;
        Long fetched=searchFetched.get(q);
        if(fetched!=null&&System.currentTimeMillis()-fetched<(source.keyed()?180000:25000))return;
        if(searchWorker==null||searchWorker.isShutdown())searchWorker=Executors.newFixedThreadPool(2,PublicSource.DAEMON);
        final int generation=epoch;
        pendingSearch.add(q);
        searchWorker.execute(new Runnable(){public void run(){
            boolean successful=false;
            try{
                List<TweetItem> rows=source.search(q,new PublicSource.Found(){
                    public void accept(List<TweetItem> rows){mergeSearch(generation,q,rows);}
                });
                mergeSearch(generation,q,rows);successful=true;
            }catch(Exception e){if(!Thread.currentThread().isInterrupted())ctx.log().warn("Búsqueda: "+e.getClass().getSimpleName());}
            finally{synchronized(TwitterRevival.this){
                if(!stopped&&generation==epoch){
                    pendingSearch.remove(q);searchFetched.put(q,System.currentTimeMillis());
                    if(successful)failedSearch.remove(q);else{if(failedSearch.size()>=20)failedSearch.clear();failedSearch.add(q);}
                    TwitterRevival.this.notifyAll();
                }
            }}
        }});
    }
    private synchronized List<TweetItem> search(Request r)throws Exception{
        importPcFeed();
        String q=query(r,"q").trim();if(q.length()==0||q.length()>160)return Collections.emptyList();
        List<TweetItem> old=queries.get(q);
        if(old==null)old=PublicSource.unique(TweetSearch.filter(cachedPosts(),q));
        if(!stopped&&(old.isEmpty()||query(r,"max_id").isEmpty()))startSearchLocked(q);
        if(old.isEmpty()){
            long deadline=System.nanoTime()+TimeUnit.MILLISECONDS.toNanos(waitMs);
            while(!stopped&&pendingSearch.contains(q)&&old.isEmpty()){
                long remaining=deadline-System.nanoTime();if(remaining<=0)break;
                wait(Math.max(1,TimeUnit.NANOSECONDS.toMillis(remaining)));
                List<TweetItem> found=queries.get(q);if(found!=null)old=found;
            }
        }
        if(old.isEmpty()&&(pendingSearch.contains(q)||failedSearch.contains(q)))throw new IOException("Public search pending or unavailable");
        return page(old,r);
    }
    private synchronized PublicSocial.Profile profile(String h)throws Exception{
        PublicSocial.Profile p=profiles.get(h.toLowerCase(Locale.US));
        if(p==null){p=source.profile(h);profiles.put(h.toLowerCase(Locale.US),p);userId(h);}
        return p;
    }
    private synchronized List<TweetItem> userTimeline(Request r,String h)throws Exception{
        if(LegacyJson.GUEST.equals(h))return Collections.emptyList();
        List<TweetItem> existing=timeline.get(h);
        boolean more=query(r,"max_id").length()>0;String key="user:"+h;String cursor=s(cursors.get(key));
        if(existing==null||(!more)||(more&&page(existing,r).size()<count(r)&&cursor.length()>0)){
            try{
                PublicSocial.Page p=source.timeline(h,more?cursor:"");if(p.profile!=null)profiles.put(h.toLowerCase(Locale.US),p.profile);
                if(existing==null)existing=new ArrayList<TweetItem>();
                ArrayList<TweetItem> all=new ArrayList<TweetItem>(p.items);all.addAll(existing);
                existing=PublicSource.unique(all);if(existing.size()>120)existing=new ArrayList<TweetItem>(existing.subList(0,120));
                timeline.put(h,existing);cursors.put(key,p.cursor.equals(cursor)&&more?"":p.cursor);remember(p.items);
            }catch(Exception e){if(existing==null)throw e;}
        }
        return page(existing,r);
    }
    private synchronized TweetItem status(String id)throws Exception{
        if(!PublicSource.validId(id))return null;
        TweetItem t=posts.get(id);
        if(t!=null&&source.keyed())return t;
        try{
            JSONObject o=source.status(id);TweetItem fresh=PublicSocial.status(o);
            if(fresh!=null){if(t==null||MediaUrls.handle(t).equalsIgnoreCase(MediaUrls.handle(fresh))){remember(Collections.singletonList(fresh));return fresh;}}
        }catch(Exception e){if(t==null)throw e;}
        return t;
    }
    private synchronized List<TweetItem> conversation(Request r,String id)throws Exception{
        if(!PublicSource.validId(id))return Collections.emptyList();
        List<TweetItem> existing=replies.get(id);String key="reply:"+id;String cursor=s(cursors.get(key));
        boolean more=query(r,"max_id").length()>0||query(r,"cursor").length()>0;
        if(existing!=null&&!more)return page(existing,r);
        if(existing!=null&&more&&cursor.length()==0)return page(existing,r);
        JSONObject root=source.conversation(id,more?cursor:"");
        PublicSocial.Page result=PublicSocial.conversation(root.toString(),id,more&&cursor.length()>0);
        ArrayList<TweetItem> all=new ArrayList<TweetItem>(result.items);if(existing!=null)all.addAll(existing);
        List<TweetItem> sorted=PublicSource.unique(all);if(sorted.size()>160)sorted=new ArrayList<TweetItem>(sorted.subList(0,160));
        replies.put(id,sorted);cursors.put(key,result.cursor.equals(cursor)?"":result.cursor);remember(result.items);
        return page(sorted,r);
    }
    static String allowed(String raw,boolean video){
        try{
            URL u=new URL(MediaUrls.resolve(raw,""));if(u.getUserInfo()!=null||(u.getPort()!=-1&&u.getPort()!=443&&u.getPort()!=80))return "";
            String host=u.getHost().toLowerCase(Locale.US);
            if(video){if(!host.equals("video.twimg.com")||!MediaUrls.isVideoUrl(raw)||!raw.matches("(?i).*\\.mp4([?#].*)?"))return "";}
            else if(!host.equals("pbs.twimg.com")&&!host.equals("unavatar.io")&&!host.equals("nitter.gq"))return "";
            if(raw.length()>2048)return "";
            return new URL("https",host,u.getFile()).toExternalForm();
        }catch(Exception e){return "";}
    }
    private Response getMedia(Request r,boolean avatar)throws Exception{
        String k=s(r.pathParam("key"));
        if(k.isEmpty())k=r.path().substring(r.path().lastIndexOf('/')+1);
        String url;
        if(avatar){
            String h=PublicSocial.handle(k.replaceFirst("(?i)(?:_normal|_bigger|_mini)?\\.(jpg|jpeg|png|webp)(?::[a-z]+)?$",""));
            if(h.length()==0||h.equals(LegacyJson.GUEST))return Response.status(404);
            synchronized(this){url=s(avatars.get(h.toLowerCase(Locale.US)));}
            if(url.isEmpty())url=allowed(profile(h).avatar,false);
            if(url.isEmpty())return Response.status(404);
            url=allowed(url,false);if(url.isEmpty())return Response.status(404);
            if(MediaUrls.unavatar(url))url=MediaUrls.avatarImage(url,96);
        }else{
            k=k.replaceFirst(":[a-zA-Z0-9_]+$","");
            synchronized(this){url=s(media.get(k));}
            if(url.isEmpty())return Response.status(404);
            url=allowed(url,k.endsWith(".mp4"));if(url.isEmpty())return Response.status(404);
        }
        UpstreamRequest req=UpstreamRequest.get(url).header("Accept",avatar?"image/*":"image/*, video/mp4");
        String range=s(r.header("Range"));if(!avatar&&k.endsWith(".mp4")&&range.matches("bytes=[0-9]+-[0-9]*"))req.header("Range",range);
        final UpstreamResponse up=ctx.upstream().execute(req);
        boolean handoff=false;
        try{
            int code=up.statusCode();if(code!=200&&code!=206)return Response.status(code==404?404:502);
            String mime=s(up.header("Content-Type")).toLowerCase(Locale.US);
            boolean movie=!avatar&&k.endsWith(".mp4");
            if(movie?!mime.startsWith("video/")&&!mime.startsWith("application/octet-stream"):!mime.startsWith("image/"))return Response.status(502);
            long len=up.contentLength();if(len>(movie?64L*1024*1024:6L*1024*1024))return Response.status(413);
            if(!movie){byte[] body=PublicSource.readBounded(up.body(),6*1024*1024);return Response.bytes(200,mime,body).header("Cache-Control","public, max-age=3600");}
            InputStream body=new FilterInputStream(up.body()){
                public void close()throws IOException{try{super.close();}finally{up.close();}}
            };
            Response resp=Response.stream(code,"video/mp4",body,len).header("Cache-Control","public, max-age=3600");
            String cr=up.header("Content-Range");if(cr!=null&&cr.matches("bytes [0-9]+-[0-9]+/[0-9]+"))resp.header("Content-Range",cr);
            resp.header("Accept-Ranges","bytes");handoff=true;return resp;
        }finally{if(!handoff)up.close();}
    }
    /** Accept only the dedicated local guest pair; the query/body is never forwarded or logged. */
    private static void localForm(Map<String,String> fields,String raw)throws Exception{
        if(raw==null||raw.length()==0)return;
        if(raw.length()>4096)throw new IOException("Local form too large.");
        if(raw.startsWith("?"))raw=raw.substring(1);
        for(String field:raw.split("&")){
            int i=field.indexOf('=');if(i<=0)continue;
            String key=URLDecoder.decode(field.substring(0,i),"UTF-8");
            if(!key.equals("x_auth_username")&&!key.equals("x_auth_password"))continue;
            String v=URLDecoder.decode(field.substring(i+1),"UTF-8");
            String prev=fields.get(key);
            if(prev!=null&&!prev.equals(v))throw new IOException("Conflicting local fields.");
            fields.put(key,v);
        }
    }
    private Response login(Request r)throws Exception{
        if(!"POST".equals(r.method()))return error(405,"Use local guest sign-in.");
        Map<String,String> fields=new HashMap<String,String>();
        try{
            String user=query(r,"x_auth_username"),pass=query(r,"x_auth_password");
            if(user.length()>0)fields.put("x_auth_username",user);
            if(pass.length()>0)fields.put("x_auth_password",pass);
            localForm(fields,r.rawQuery());
            if(!fields.containsKey("x_auth_username")||!fields.containsKey("x_auth_password")){
                if(r.contentLength()>4096)return error(400,"Local guest only.");
                InputStream body=r.body();
                if(body!=null)try{localForm(fields,new String(PublicSource.readBounded(body,4096),"UTF-8"));}finally{body.close();}
            }
        }catch(Exception malformed){
            ctx.log().warn("Invitado local: formulario no válido. No se enviaron datos al proveedor.");
            return error(400,"Invalid local guest sign-in.");
        }
        if(!LegacyJson.GUEST.equals(fields.get("x_auth_username"))||!LegacyJson.GUEST.equals(fields.get("x_auth_password"))){
            ctx.log().warn("Invitado local: credenciales locales no coinciden. Usa pleguest / pleguest.");
            return error(401,"Local reader only. Use pleguest / pleguest, never your Twitter account.");
        }
        // The client parses a URL-encoded response body, but its HTTP layer from 2012 rejects
        // application/x-www-form-urlencoded as a RESPONSE content type (network/c, MIME whitelist).
        // text/plain is accepted by that layer and then consumed by the OAuth parameter parser.
        ctx.log().info("Invitado local: token local emitido con MIME text/plain compatible con Twitter 3.2.1.");
        return Response.text("oauth_token=ple-local-guest&oauth_token_secret=ple-local-only&user_id="+LegacyJson.GUEST_ID+"&screen_name=pleguest")
                .header("Cache-Control","no-store");
    }
    private Response dispatch(Request r)throws Exception{
        String p=r.path();LegacyJson.Names n=resolver(r);
        if(p.equals("/oauth/access_token"))return login(r);
        if(!"GET".equals(r.method())){
            if(p.equals("/scribe"))return Response.status(204); // drop obsolete telemetry, never relay it
            return error(403,"Read-only public reader. Account actions are not supported.");
        }
        if(p.startsWith("/ple-twitter/avatar/"))return getMedia(r,true);
        if(p.startsWith("/ple-twitter/media/"))return getMedia(r,false);
        if(p.equals("/1/account/verify_credentials.json")){
            String auth=s(r.header("Authorization"));
            if(auth.contains("oauth_token=")&&!auth.contains("ple-local-guest"))return error(401,"Sign out and use the local guest account.");
            ctx.log().info("Invitado local: verify_credentials completado.");
            return json(LegacyJson.guest(n));
        }
        if(p.equals("/1/account/settings.json"))return json(LegacyJson.obj("screen_name",LegacyJson.GUEST,"language","es","protected",false,"discoverable_by_email",false,"geo_enabled",false,"trend_location",new JSONArray()));
        if(p.endsWith("/configuration.json"))return json(LegacyJson.obj("short_url_length",20,"short_url_length_https",21,"characters_reserved_per_media",20,"photo_size_limit",3145728,"max_media_per_upload",1,"photo_sizes",new JSONObject(),"non_username_paths",new JSONArray()));
        if(p.equals("/1/statuses/home_timeline.json")){
            ctx.log().info("Twitter solicita Inicio (since_id presente: "+!query(r,"since_id").isEmpty()+", max_id presente: "+!query(r,"max_id").isEmpty()+").");
            List<TweetItem> rows=home(r);JSONArray nativeRows=array(rows,n,0);
            ctx.log().info("Twitter Inicio: HTTP 200 · "+nativeRows.length()+" tweets enviados al APK de "+rows.size()+" candidatos.");
            return json(nativeRows);
        }
        if(p.equals("/1/statuses/user_timeline.json")){String h=handleFor(r);if(h.isEmpty())return error(404,"Unknown public user. Reopen the tweet.");return json(array(userTimeline(r,h),n,0));}
        if(p.equals("/1/users/show.json")||p.equals("/1/users/profile_image")){
            String h=handleFor(r);if(h.length()==0)return error(404,"Unknown public user.");
            if(h.equals(LegacyJson.GUEST))return p.endsWith("show.json")?json(LegacyJson.guest(n)):Response.status(404);
            PublicSocial.Profile profile;
            try{profile=profile(h);}catch(Exception e){
                TweetItem t=null;for(TweetItem a:cachedPosts())if(h.equalsIgnoreCase(MediaUrls.handle(a))){t=a;break;}
                if(t==null)throw e;
                profile=new PublicSocial.Profile();profile.handle=h;profile.name=t.username;profile.avatar=t.avatarUrl;
            }
            if(p.endsWith("profile_image"))return Response.status(302).header("Location",n.avatar(h,profile.avatar));
            return json(LegacyJson.user(h,profile.name,profile.avatar,profile,n));
        }
        if(p.equals("/1/statuses/show.json")||p.startsWith("/1/statuses/show/")){
            String id=p.endsWith("show.json")?query(r,"id"):pathId(p);TweetItem t=status(id);
            return t==null?error(404,"Public tweet unavailable"):json(LegacyJson.tweet(t,n,0));
        }
        if(p.startsWith("/1/related_results/show/")){
            String id=pathId(p);return json(LegacyJson.related(array(conversation(r,id),n,number(id,0))));
        }
        if(pathIs(p,"/i/search.json")||p.equals("/1/search.json")||p.equals("/1/search/tweets.json")||p.equals("/search.json")){
            JSONArray rows=array(search(r),n,0);
            ctx.log().info("Twitter búsqueda: HTTP 200 · "+rows.length()+" tweets enviados al APK.");
            return json(LegacyJson.search(rows));
        }
        if(p.equals("/1/users/search.json")){
            String q=query(r,"q").trim();JSONArray users=new JSONArray();HashSet<String> seen=new HashSet<String>();
            String h=PublicSocial.handle(q);
            if(h.length()>0)try{PublicSocial.Profile pr=profile(h);users.put(LegacyJson.user(h,pr.name,pr.avatar,pr,n));seen.add(h.toLowerCase(Locale.US));}catch(Exception ignored){}
            try{for(TweetItem t:search(r)){String handle=MediaUrls.handle(t);if(seen.add(handle.toLowerCase(Locale.US)))users.put(LegacyJson.user(handle,t.username,t.avatarUrl,null,n));}}catch(Exception e){if(users.length()==0)throw e;}
            return json(users);
        }
        if(p.startsWith("/1/trends")){
            if(p.endsWith("available.json"))return json(new JSONArray());
            JSONArray a=new JSONArray();for(String t:source.trends())a.put(LegacyJson.obj("name",t,"query",t,"url","https://twitter.com/search?q="+PublicSource.enc(t),"promoted_content",JSONObject.NULL));
            return json(new JSONArray().put(LegacyJson.obj("trends",a,"as_of",LegacyJson.date(System.currentTimeMillis()),"locations",new JSONArray())));
        }
        if(p.contains("/activity/summary.json"))return json(LegacyJson.obj("favorite_count",0,"retweet_count",0,"favorited",false,"retweeted",false));
        if(p.equals("/1/friendships/show.json"))return json(LegacyJson.obj("relationship",LegacyJson.obj("source",LegacyJson.obj("following",false,"followed_by",false,"can_dm",false),"target",LegacyJson.obj("following",false,"followed_by",false))));
        if(p.endsWith("/ids.json"))return json(LegacyJson.obj("ids",new JSONArray(),"next_cursor",0,"previous_cursor",0));
        if(p.endsWith("/mentions.json")||p.contains("/activity/about_me")||p.contains("/activity/by_friends")||p.contains("direct_messages")||p.contains("favorites")||p.contains("saved_searches")||p.contains("retweeted_")||p.endsWith("/users/lookup.json"))return json(new JSONArray());
        if(p.startsWith("/mobile_client_api/"))return error(404,"Legacy private endpoint not available.");
        return error(404,"Unsupported legacy endpoint in public reader.");
    }
}
