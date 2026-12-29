package cl.revival.twitter;
import java.io.*;
import java.net.*;
import java.util.*;
import net.ple.sdk.*;
import net.ple.sdk.json.JsonReader;
import org.json.*;

public final class BridgeTest {
    static final String POST="1900000000000000031";
    static final String OTHER="1900000000000000021";
    static final String REPLY="1900000000000000050";
    static final ArrayList<String> calls=new ArrayList<String>();
    static void check(boolean b,String msg){if(!b)throw new AssertionError(msg);}
    static JSONObject author()throws Exception{return LegacyJson.obj("id","42","screen_name","TestUser","name","Test User","avatar_url","https://pbs.twimg.com/profile_images/42/a.jpg","description","Public bio","statuses",5,"followers",9,"following",3);}
    static JSONObject status(String id,String text)throws Exception{return LegacyJson.obj("type","status","id",id,"author",author(),"text",text,"created_timestamp",1730000000,"media",LegacyJson.obj("photos",new JSONArray().put(LegacyJson.obj("url","https://pbs.twimg.com/media/aa.jpg")),"videos",new JSONArray().put(LegacyJson.obj("thumbnail_url","https://pbs.twimg.com/ext_tw_video_thumb/1/a.jpg","formats",new JSONArray().put(LegacyJson.obj("url","https://video.twimg.com/ext_tw_video/1/a.mp4","codec","h264","container","mp4","width",360,"height",240))))));}
    static JSONObject linka(String id,String handle,String name,String body)throws Exception{return LegacyJson.obj("unique_id",id,"account_id",handle,"username",name,"text_post",body,"original_url","https://x.com/"+handle+"/status/"+id,"avatar_url","https://pbs.twimg.com/profile_images/42/a.jpg","published_at",1730000000000L,"media",LegacyJson.obj("media_url","https://pbs.twimg.com/media/aa.jpg","media_type","image"));}
    static class Req implements Request {
        final String path,method;final Map<String,String> q=new HashMap<String,String>();String body="",auth="",rawQuery="";
        Req(String method,String path){this.method=method;this.path=path;}
        Req param(String k,String v){q.put(k,v);return this;}
        public String method(){return method;}public String host(){return TwitterRevival.PATCHED;}public String scheme(){return "http";}
        public String path(){return path;}public String rawQuery(){return rawQuery;}
        public String queryParam(String n){return q.get(n);}public List<String> queryParams(String n){return q.containsKey(n)?Collections.singletonList(q.get(n)):Collections.<String>emptyList();}
        public String pathParam(String n){return path.substring(path.lastIndexOf('/')+1);}
        public String header(String n){return "Authorization".equals(n)?auth:null;}
        public List<String> headers(String n){return Collections.emptyList();}public List<String> headerNames(){return Collections.emptyList();}
        public long contentLength(){return body.length();}public InputStream body(){return new ByteArrayInputStream(body.getBytes());}
        public String bodyAsString(){return body;}public JsonReader json(){throw new UnsupportedOperationException();}
    }
    static class Up implements UpstreamResponse{
        final byte[] bytes;final String mime;final int code;Up(String s,String mime,int code)throws Exception{bytes=s.getBytes("UTF-8");this.mime=mime;this.code=code;}
        public int statusCode(){return code;}public String header(String n){return "Content-Type".equalsIgnoreCase(n)?mime:null;}
        public List<String> headers(String n){return Collections.emptyList();}public List<String> headerNames(){return Collections.emptyList();}
        public long contentLength(){return bytes.length;}public InputStream body(){return new ByteArrayInputStream(bytes);}
        public String bodyAsString()throws IOException{return new String(bytes,"UTF-8");}public JsonReader json(){throw new UnsupportedOperationException();}public void close(){}
    }
    static class Ctx implements TweakContext {
        final Map<String,String> storageMap=Collections.synchronizedMap(new HashMap<String,String>());final Set<String> routes=new HashSet<String>();
        boolean requestWebLogin=false,allowNotification=true; int notices=0,attempts=0; String noticeUrl="";
        public Router router(){return new Router(){
            public void get(String h,String p,Handler a){route("GET",h,p,a);}public void post(String h,String p,Handler a){route("POST",h,p,a);}
            public void put(String h,String p,Handler a){route("PUT",h,p,a);}public void delete(String h,String p,Handler a){route("DELETE",h,p,a);}
            public void route(String m,String h,String p,Handler a){
                check(routes.add(m+" "+h+p),"duplicate route: "+p);
                check(p.matches("/(1|i|oauth|mobile_client_api|ple-twitter)/.*")||p.equals("/scribe"),"route scope "+p);
            }
        };}
        public Settings settings(){return new Settings(){public String getString(String k){return "";}public boolean getBoolean(String k){return "webLogin".equals(k)&&requestWebLogin;}public long getLong(String k){return 0;}public boolean isSet(String k){return true;}};}
        public KeyValueStore storage(){return new KeyValueStore(){public String get(String k){return storageMap.get(k);}public void put(String k,String v){storageMap.put(k,v);}public void remove(String k){storageMap.remove(k);}public Set<String> keys(){return storageMap.keySet();}};}
        public Logger log(){return new Logger(){public void debug(String m){}public void info(String m){}public void warn(String m){}public void warn(String m,Throwable t){}public void error(String m){}public void error(String m,Throwable t){}};}
        public UpstreamClient upstream(){return new UpstreamClient(){public UpstreamResponse execute(UpstreamRequest r)throws IOException{
            try{
                String url=r.url();synchronized(calls){calls.add(url);}
                for(String[] h:r.headerList())check(!h[0].equalsIgnoreCase("Authorization")&&!h[0].equalsIgnoreCase("Cookie"),"credential forwarding");
                if(url.contains("/feed/twitter/search")){
                    String q=URLDecoder.decode(url.split("q=")[1].split("&")[0],"UTF-8");
                    String id=q.equals("Minecraft")?POST:Long.toString(1900000000000000100L+(q.hashCode()&0xFFFFFF));
                    return new Up(new JSONArray().put(linka(id,"TestUser","Test User","Likes "+q)).put(linka(OTHER,"MinecraftOnly","Minecraft","A post about gardens")).toString(),"application/json",200);
                }
                if(url.toLowerCase(java.util.Locale.US).contains("/profile/testuser/statuses"))return new Up(LegacyJson.obj("code",200,"results",new JSONArray().put(status(POST,"Minecraft and Java")),"cursor",LegacyJson.obj("bottom","next")).toString(),"application/json",200);
                if(url.contains("/profile/TestUser")||url.contains("/profile/testuser"))return new Up(LegacyJson.obj("code",200,"user",author()).toString(),"application/json",200);
                if(url.contains("/status/"+POST))return new Up(LegacyJson.obj("code",200,"status",status(POST,"Minecraft and Java")).toString(),"application/json",200);
                if(url.contains("/conversation/"+POST))return new Up(LegacyJson.obj("code",200,"status",status(POST,"root"),"replies",new JSONArray().put(status(REPLY,"reply")),"thread",new JSONArray()).toString(),"application/json",200);
                if(url.startsWith("https://pbs.twimg.com/"))return new Up("IMAGE","image/jpeg",200);
                if(url.startsWith("https://video.twimg.com/"))return new Up("VIDEO","video/mp4",200);
                return new Up("","text/plain",404);
            }catch(Exception e){throw new IOException(e.toString());}
        }};}
        public java.io.File dataDir(){return new java.io.File(".");}public int deviceSdkInt(){return 19;}public boolean isFeatureEnabled(String f){return true;}public RootAccess root(String f){return null;}
        public void observePassthrough(String h,PassthroughObserver o){}public boolean notifyUser(String t,String s,String u){attempts++;if(!allowNotification)return false;notices++;noticeUrl=u;return true;}public void handleRawStream(String h,RawStreamHandler a){}public String installedPackagePath(String p){return null;}
    }
    static String text(Response r)throws Exception{
        if(r.body()==null)return "";try{return new String(PublicSource.readBounded(r.body(),2000000),"UTF-8");}finally{r.body().close();}
    }
    static void delayedFeedTest()throws Exception{
        final java.util.concurrent.atomic.AtomicInteger slowCalls=new java.util.concurrent.atomic.AtomicInteger();
        final java.util.concurrent.atomic.AtomicInteger interrupted=new java.util.concurrent.atomic.AtomicInteger();
        final Ctx slow=new Ctx(){
            @Override public UpstreamClient upstream(){final UpstreamClient base=super.upstream();return new UpstreamClient(){
                public UpstreamResponse execute(UpstreamRequest r)throws IOException{
                    if(r.url().contains("/feed/twitter/search")){
                        slowCalls.incrementAndGet();
                        try{Thread.sleep(260);}catch(InterruptedException e){interrupted.incrementAndGet();throw new IOException("interrupted");}
                    }
                    return base.execute(r);
                }
            };}
        };
        TwitterRevival delayed=new TwitterRevival();delayed.waitMs=35;delayed.onLoad(slow);delayed.onEnable();
        Req homeReq=new Req("GET","/1/statuses/home_timeline.json");
        Response first=delayed.handle(homeReq);
        check(first.statusCode()==503,"initial handler budget expired while slow fetch continues");
        int started=slowCalls.get();
        check(delayed.handle(homeReq).statusCode()==503,"second request while same download is pending");
        check(slowCalls.get()<=Math.max(3,started),"waiter did not start duplicate workers");
        long end=System.currentTimeMillis()+5000;
        while(slow.storage().get(FeedCache.KEY)==null&&System.currentTimeMillis()<end)Thread.sleep(20);
        check(slow.storage().get(FeedCache.KEY)!=null,"late response persisted");
        JSONArray loaded=new JSONArray(text(delayed.handle(homeReq)));
        check(loaded.length()>0&&interrupted.get()==0,"late posts available on refresh without cancelled fetch");
        check(FeedCache.decode(slow.storage().get(FeedCache.KEY),System.currentTimeMillis()+FeedCache.TTL+100000).isEmpty(),"cache expires");

        // Search is decoupled from the handler too.
        Req search=new Req("GET","/i/search.json").param("q","slowtopic");
        check(delayed.handle(search).statusCode()==503,"slow search initially pending");
        end=System.currentTimeMillis()+5000;Response res=null;
        while(System.currentTimeMillis()<end){
            res=delayed.handle(search);
            if(res.statusCode()==200)break;
            Thread.sleep(20);
        }
        check(res!=null&&res.statusCode()==200&&new JSONObject(text(res)).getJSONArray("statuses").length()>0,"slow search completes later");
        // After recreating the tweak, the private cache immediately serves genuine fetched rows.
        delayed.onDisable();
        TwitterRevival restarted=new TwitterRevival();restarted.onLoad(new Ctx(){
            @Override public KeyValueStore storage(){return slow.storage();}
            @Override public UpstreamClient upstream(){return new UpstreamClient(){public UpstreamResponse execute(UpstreamRequest r)throws IOException{throw new IOException("offline");}};}
        });
        check(new JSONArray(text(restarted.handle(homeReq))).length()>0,"home after reload/offline");
        restarted.onDisable();

        final java.util.concurrent.atomic.AtomicInteger rssAttempts=new java.util.concurrent.atomic.AtomicInteger();
        Ctx empty=new Ctx(){
            @Override public Settings settings(){return new Settings(){public String getString(String k){return "";}public boolean getBoolean(String k){return "rssFallback".equals(k);}public long getLong(String k){return 0;}public boolean isSet(String k){return true;}};}
            @Override public UpstreamClient upstream(){return new UpstreamClient(){public UpstreamResponse execute(UpstreamRequest r)throws IOException{
                try{if(r.url().contains("nitter.gq")){rssAttempts.incrementAndGet();return new Up("", "text/plain",402);}
                    return new Up("[]","application/json",200);
                }catch(Exception e){throw new IOException(e);}
            }};}
        };
        PublicSource source=new PublicSource(empty);
        check(source.search("one").isEmpty()&&source.search("two").isEmpty(),"empty provider never fabricates rows");
        check(rssAttempts.get()==1,"HTTP 402 suppressed for next request");
        System.out.println("PASS: handler timeout retains background fetch, no duplicate workers, persistent genuine feed, cache expiry, slow search and HTTP 402 cooldown.");
    }
    static void weirTest()throws Exception{
        final java.util.concurrent.atomic.AtomicInteger requests=new java.util.concurrent.atomic.AtomicInteger();
        final java.util.concurrent.atomic.AtomicInteger statusCode=new java.util.concurrent.atomic.AtomicInteger(200);
        final ArrayList<JSONObject> sent=new ArrayList<JSONObject>();
        final Ctx c=new Ctx(){
            public Settings settings(){return new Settings(){public String getString(String k){return "weirKey".equals(k)?"weir_fixture_test_only":"";}public boolean getBoolean(String k){return false;}public long getLong(String k){return 0;}public boolean isSet(String k){return true;}};}
            public UpstreamClient upstream(){return new UpstreamClient(){public UpstreamResponse execute(UpstreamRequest r)throws IOException{
                try{
                    if(r.url().equals(WeirSource.IDENTITY)){
                        check(r.method().equals("GET"),"free identity check");
                        boolean authorized=false;for(String[] h:r.headerList())if(h[0].equalsIgnoreCase("Authorization"))authorized=h[1].equals("Bearer weir_fixture_test_only");
                        check(authorized,"identity receives only own key");
                        return new Up(LegacyJson.obj("data",LegacyJson.obj("scopes",new JSONArray().put("read:x"))).toString(),"application/json",200);
                    }
                    check(r.url().equals(WeirSource.ENDPOINT)&&r.method().equals("POST"),"Weir fixed HTTPS endpoint");
                    boolean auth=false;for(String[] h:r.headerList()){if(h[0].equalsIgnoreCase("Authorization"))auth=h[1].equals("Bearer weir_fixture_test_only");check(!h[0].equalsIgnoreCase("Cookie"),"no legacy cookies");}
                    check(auth,"only own Weir key");
                    JSONObject j=new JSONObject(new String(PublicSource.readBounded(r.bodyStream(),16384),"UTF-8"));
                    sent.add(j);requests.incrementAndGet();
                    check(j.getInt("limit")==20,"bounded cost");
                    return new Up(LegacyJson.obj("data",new JSONArray().put(
                        LegacyJson.obj("id",POST,"text","Minecraft for everyone","author",LegacyJson.obj("username","TestUser","name","Test User","profileImageUrl","https://pbs.twimg.com/profile_images/test.jpg"))).put(
                        LegacyJson.obj("id",OTHER,"text","gardens","author",LegacyJson.obj("username","MinecraftOnly","name","Minecraft"))),
                        "meta",LegacyJson.obj("nextCursor","cursor-fixture")).toString(),"application/json",statusCode.get());
                }catch(Exception e){throw new IOException(e);}
            }};}
        };
        PublicSource source=new PublicSource(c);
        List<TweetItem> home=source.discover(0,Collections.<TweetItem>emptyList());
        check(home.size()==2&&requests.get()==1&&sent.get(0).optString("query").contains(" OR "),"single broad Weir search, two real-shaped rows");
        check(source.hasMoreHome(),"cursor available");
        source.moreHome(null);check(requests.get()==2&&sent.get(1).optString("cursor").equals("cursor-fixture"),"cursor pagination");
        check(!source.hasMoreHome(),"repeated cursor stops");
        List<TweetItem> search=source.search("Minecraft");
        check(search.size()==1&&MediaUrls.statusId(search.get(0)).equals(POST),"search by text, not author");
        check(search.get(0).avatarUrl.startsWith("https://pbs.twimg.com/"),"allowed avatar");
        check(source.timeline("TestUser","").items.size()==1&&sent.get(3).optString("query").equals("from:TestUser"),"profile timeline path");
        check(c.storage().get(WeirSource.BUDGET).endsWith(":84"),"persistent request reservations");
        TwitterRevival bridge=new TwitterRevival();bridge.onLoad(c);
        bridge.waitMs=2000;
        JSONArray nativeHome=new JSONArray(text(bridge.handle(new Req("GET","/1/statuses/home_timeline.json").param("count","2"))));
        check(nativeHome.length()==2&&nativeHome.getJSONObject(0).getString("id_str").equals(POST),"Weir -> native home JSON");
        JSONObject nativePost=new JSONObject(text(bridge.handle(new Req("GET","/1/statuses/show.json").param("id",POST))));
        check(nativePost.getString("text").equals("Minecraft for everyone"),"Weir -> native cached status");
        JSONObject nativeSearch=new JSONObject(text(bridge.handle(new Req("GET","/i/search.json").param("q","Minecraft"))));
        check(nativeSearch.getJSONArray("statuses").length()==1,"Weir -> native search JSON");
        bridge.onDisable();
        statusCode.set(402);
        try{source.search("error");throw new AssertionError("expected exhausted credits");}catch(PublicSource.Unavailable e){check(e.status==402,"402 preserved");}
        int n=requests.get();
        try{source.search("another");throw new AssertionError("expected cooldown");}catch(PublicSource.Unavailable e){check(e.status==429,"cooldown");}
        check(requests.get()==n,"no repeated billable requests after 402");
        c.storage().put(WeirSource.BUDGET,WeirSource.month()+":1800");
        try{new PublicSource(c).search("limit");throw new AssertionError("expected local cap");}catch(PublicSource.Unavailable e){check(e.status==402,"local monthly cap");}
        check(requests.get()==n,"no network on monthly cap even after reload");
        File pc=File.createTempFile("weir-public-feed",".json");
        try{
            JSONObject fixture=LegacyJson.obj("data",new JSONArray().put(LegacyJson.obj("id",POST,"text","Fixture from PC","author",LegacyJson.obj("username","TestUser","name","Test User"))));
            FileOutputStream out=new FileOutputStream(pc);try{out.write(fixture.toString().getBytes("UTF-8"));}finally{out.close();}
            long now=System.currentTimeMillis();check(PcFeed.read(pc,now).size()==1,"valid PC copy");
            pc.setLastModified(now-PcFeed.TTL-10000);check(PcFeed.read(pc,now).isEmpty(),"expired PC copy rejected");
        }finally{pc.delete();}
        System.out.println("PASS: new Weir provider: fixed HTTPS + owned key, one OR query, cursor, text search, timeline, persistent cap, 402 cooldown.");
    }
    public static void main(String[] args)throws Exception{
        final Ctx c=new Ctx();TwitterRevival t=new TwitterRevival();t.onLoad(c);check(c.routes.size()>100,"missing routes");
        t.onEnable();check(c.notices==0,"no unsolicited web login");
        c.requestWebLogin=true;t.onEnable();check(c.notices==1&&c.noticeUrl.equals("https://x.com/login")&&calls.isEmpty(),"official web login notification");
        t.onEnable();check(c.notices==1,"do not repeat on service restart");
        c.requestWebLogin=false;t.onEnable();check(c.storage().get(TwitterRevival.WEB_NOTICE)==null,"reset notice after turning off");
        c.requestWebLogin=true;c.allowNotification=false;t.onEnable();check(c.notices==1&&c.storage().get(TwitterRevival.WEB_NOTICE)==null,"failed notification can be retried");
        c.allowNotification=true;t.onEnable();check(c.notices==2&&calls.isEmpty(),"retry after notification available");
        c.requestWebLogin=false;t.onEnable();
        Req bad=new Req("POST","/oauth/access_token").param("x_auth_username","other").param("x_auth_password","password");
        check(t.handle(bad).statusCode()==401&&calls.isEmpty(),"real credential rejected");
        Req login=new Req("POST","/oauth/access_token");login.body="x_auth_username=pleguest&x_auth_password=pleguest";
        Response token=t.handle(login);
        String mime="";for(String[] h:token.headerList())if(h[0].equalsIgnoreCase("Content-Type"))mime=h[1];
        // The APK's network/c whitelists text/plain, NOT application/x-www-form-urlencoded.
        check(token.statusCode()==200&&mime.startsWith("text/plain")&&token.contentLength()>0,"legacy OAuth response MIME/framing");
        check(text(token).contains("oauth_token=ple-local-guest&oauth_token_secret=ple-local-only")&&calls.isEmpty(),"local session");
        Req actualQuery=new Req("POST","/oauth/access_token");actualQuery.rawQuery="x_auth_mode=client_auth&x_auth_password=pleguest&x_auth_username=pleguest";
        check(text(t.handle(actualQuery)).contains("ple-local-guest")&&calls.isEmpty(),"legacy xAuth URL query");
        Req conflict=new Req("POST","/oauth/access_token").param("x_auth_username","other").param("x_auth_password","pleguest");
        conflict.rawQuery="x_auth_username=pleguest&x_auth_password=pleguest";
        check(t.handle(conflict).statusCode()==400&&calls.isEmpty(),"reject conflicting local credentials");
        Req verify=new Req("GET","/1/account/verify_credentials.json");verify.auth="OAuth oauth_token=\"ple-local-guest\"";
        JSONObject guest=new JSONObject(text(t.handle(verify)));
        check(guest.getString("screen_name").equals("pleguest")&&guest.getLong("id")==LegacyJson.GUEST_ID,"guest profile verified after local OAuth");
        Req denied=new Req("GET","/1/account/verify_credentials.json");denied.auth="OAuth oauth_token=\"real-token\"";
        check(t.handle(denied).statusCode()==401&&calls.isEmpty(),"foreign token rejected");
        Req write=new Req("POST","/1/statuses/update.json");check(t.handle(write).statusCode()==403&&calls.isEmpty(),"write denied");
        JSONArray home=new JSONArray(text(t.handle(new Req("GET","/1/statuses/home_timeline.json"))));check(home.length()>=2,"dynamic home");
        long max=home.getJSONObject(1).getLong("id");
        JSONArray h2=new JSONArray(text(t.handle(new Req("GET","/1/statuses/home_timeline.json").param("max_id",Long.toString(max)).param("count","1"))));check(h2.getJSONObject(0).getLong("id")<=max,"home max_id");
        JSONObject result=new JSONObject(text(t.handle(new Req("GET","/i/search.json").param("q","Minecraft"))));
        JSONArray tweets=result.getJSONArray("statuses");check(tweets.length()==1&&tweets.getJSONObject(0).getString("id_str").equals(POST),"text search excludes account-name match");
        JSONObject row=tweets.getJSONObject(0),user=row.getJSONObject("user");String uid=user.getString("id_str");
        String avatar=new URL(user.getString("profile_image_url")).getPath();check(t.handle(new Req("GET",avatar)).statusCode()==200,"avatar gateway");
        String picture=new URL(row.getJSONObject("entities").getJSONArray("media").getJSONObject(0).getString("media_url")).getPath();check(t.handle(new Req("GET",picture)).statusCode()==200,"picture gateway");
        JSONObject pr=new JSONObject(text(t.handle(new Req("GET","/1/users/show.json").param("user_id",uid))));check(pr.getString("description").equals("Public bio"),"profile numeric mapping");
        JSONArray tl=new JSONArray(text(t.handle(new Req("GET","/1/statuses/user_timeline.json").param("user_id",uid))));check(tl.length()==1,"profile timeline");
        JSONObject detail=new JSONObject(text(t.handle(new Req("GET","/1/statuses/show/"+POST+".json"))));check(detail.getString("id_str").equals(POST),"status detail");
        JSONArray urls=detail.getJSONObject("entities").getJSONArray("urls");String videoPath=new URL(urls.getJSONObject(0).getString("url")).getPath();Response video=t.handle(new Req("GET",videoPath));check(video.statusCode()==200&&text(video).equals("VIDEO"),"MP4 gateway");
        JSONArray related=new JSONArray(text(t.handle(new Req("GET","/1/related_results/show/"+POST+".json"))));check(related.getJSONObject(0).getJSONArray("results").getJSONObject(0).getJSONObject("value").getString("id_str").equals(REPLY),"legacy replies wrapper");
        TwitterRevival restart=new TwitterRevival();restart.onLoad(new Ctx(){@Override public KeyValueStore storage(){return c.storage();}});check(restart.handle(new Req("GET",picture)).statusCode()==200,"persistent image mapping");
        check(TwitterRevival.allowed("https://127.0.0.1/admin",false).isEmpty(),"media allowlist");
        t.onDisable();restart.onDisable();
        delayedFeedTest();
        weirTest();
        System.out.println("PASS: "+c.routes.size()+" routes, official web notification with opt-in/retry, legacy OAuth MIME/query/verification, local-only guest, home and max_id, text search, avatars, images, profile, timeline, status, MP4, replies, persisted media, rejected unsafe URLs.");
    }
}
