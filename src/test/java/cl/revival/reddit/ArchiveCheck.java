package cl.revival.reddit;

import net.ple.sdk.*;
import org.json.*;
import java.io.*;
import java.nio.file.*;
import java.lang.reflect.*;
import java.util.*;
import java.net.ProtocolException;
import java.net.SocketTimeoutException;
import java.util.concurrent.*;

import java.nio.charset.StandardCharsets;

/**
 * Offline integration tests for the PLE handler. Run from the repository root with JDK 17+.
 * PLE_SDK points to the PLE sdk.jar and ANDROID_JSON to an Android org.json implementation.
 * The stub android.jar from the Android SDK cannot execute JSON code.
 *
 * javac -encoding UTF-8 -d /tmp/rr-check -cp "$PLE_SDK:$ANDROID_JSON" src/main/java/cl/revival/reddit/*.java src/test/java/cl/revival/reddit/*.java
 * java -Xmx32m -cp "/tmp/rr-check:$PLE_SDK:$ANDROID_JSON" cl.revival.reddit.ArchiveCheck
 */
public class ArchiveCheck {
    static int count;
    static void check(boolean ok, String reason) {
        if (!ok) throw new AssertionError(reason);
        count++;
    }
    static <T> T proxy(Class<T> type, InvocationHandler fn) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, fn));
    }

    interface Remote { UpstreamResponse issue(String endpoint) throws Exception; }
    static class Phone {
        final List<String> requests = new CopyOnWriteArrayList<>();
        final List<String> logs = new CopyOnWriteArrayList<>();
        final Map<String,String> saved = new ConcurrentHashMap<>();
        final Map<String,Object> options = new HashMap<>();
        final RedditRevival tweak = new RedditRevival();
        final Map<String,Handler> routes = new HashMap<>();
        final TweakContext ctx;
        Phone(Remote fixture) throws Exception {
            JSONObject manifest = new JSONObject(Files.readString(Paths.get("manifest.json")));
            JSONArray settings = manifest.getJSONArray("settings");
            for(int i=0;i<settings.length();i++) {
                JSONObject s = settings.getJSONObject(i); options.put(s.getString("key"),s.opt("default"));
            }
            // The original timing tests exercise the immediate, single-response mode.
            options.put("autoFeed",false);
            Settings vals = proxy(Settings.class, (p,m,a)->options.get((String)a[0]));
            KeyValueStore store = proxy(KeyValueStore.class, (p,m,a)->{
                String key = (String)a[0];
                switch (m.getName()) {
                    case "put": saved.put(key,(String)a[1]);return null;
                    case "get": return saved.get(key);
                    case "remove": saved.remove(key);return null;
                    default:throw new AssertionError(m.getName());
                }
            });
            Router router = proxy(Router.class,(p,m,a)->{
                routes.put(m.getName()+" "+a[0]+a[1],(Handler)a[2]);
                return null;
            });
            Logger log = proxy(Logger.class,(p,m,a)->{logs.add((String)a[0]);return null;});
            UpstreamClient client = req->{
                if (req.hasBody() || !req.method().equals("GET")) throw new AssertionError("unexpected body/method");
                for (String[] h:req.headerList()) if (!h[0].matches("Accept|User-Agent")) throw new AssertionError("unexpected header");
                String url = req.url();
                requests.add(url);
                try {return fixture.issue(url);}
                catch(IOException e) {throw e;}
                catch(InterruptedException e){Thread.currentThread().interrupt(); throw new IOException(e);}
                catch(Exception e){throw new RuntimeException(e);}
            };
            ctx = proxy(TweakContext.class,(p,m,a)->{
                switch (m.getName()) {
                    case "router":return router;
                    case "settings":return vals;
                    case "storage":return store;
                    case "log":return log;
                    case "upstream":return client;
                    case "deviceSdkInt":return 19;
                    case "notifyUser":return false;
                    default: throw new AssertionError(m.getName());
                }
            });
            tweak.onLoad(ctx);
            tweak.onEnable();
        }
        Object invoke(String path,String form,String... args) throws Exception {
            Map<String,String> params = new HashMap<>();
            for(int i=0;i<args.length;i+=2)params.put(args[i],args[i+1]);
            Request r=proxy(Request.class,(p,m,a)->{
                switch (m.getName()){
                    case "method":return form==null?"GET":"POST";
                    case "path":return path;
                    case "host":return "oauth.reddit.com";
                    case "header":return "application/x-www-form-urlencoded";
                    case "queryParam":return params.get((String)a[0]);
                    case "body":return new ByteArrayInputStream(form.getBytes(StandardCharsets.UTF_8));
                    case "contentLength":return form==null?0L:(long)form.getBytes(StandardCharsets.UTF_8).length;
                    default:throw new AssertionError(m.getName());
                }
            });
            Response result = tweak.handle(r);
            String data=Source.read(result.body(),2<<20);
            if(result.statusCode()!=200) throw new AssertionError(path+" => "+result.statusCode()+" "+data+" "+logs+" "+requests);
            return new JSONTokener(data).nextValue();
        }
        Object get(String path,String... args)throws Exception{return invoke(path,null,args);}
        JSONObject search(String term) throws Exception {return (JSONObject)get("/search/.json","q",term,"type","link");}
        JSONArray thread(String post) throws Exception{return (JSONArray)get("/comments/"+post+"/.json");}
        int callsTo(String fragment) {
            int n=0;
            for(String req:requests)if(req.contains(fragment))n++;
            return n;
        }
    }
    static UpstreamResponse http(int status,String data) {
        byte[] bytes = data.getBytes(StandardCharsets.UTF_8);
        return proxy(UpstreamResponse.class,(p,m,a)->{
            switch(m.getName()){
                case "statusCode": return status;
                case "header": return a[0].equals("Content-Type")?"application/json":a[0].equals("Retry-After")?"60":null;
                case "contentLength":return (long)bytes.length;
                case "body":return new ByteArrayInputStream(bytes);
                case "close":return null;
                default:throw new AssertionError(m.getName());
            }
        });
    }
    static UpstreamResponse ok(String data){return http(200,data);}
    static JSONArray rows(JSONObject l)throws Exception {return l.getJSONObject("data").getJSONArray("children");}
    static JSONArray comments(JSONArray thread)throws Exception{return rows(thread.getJSONObject(1));}
    static JSONArray things(JSONObject o)throws Exception{return o.getJSONObject("json").getJSONObject("data").getJSONArray("things");}
    static JSONObject entry(JSONArray rows,int pos)throws Exception{return rows.getJSONObject(pos).getJSONObject("data");}
    static long elapsed(long t){return TimeUnit.NANOSECONDS.toMillis(System.nanoTime()-t);}
    static String entryJson(String id,String sub,String title){
        return "{\"id\":\""+id+"\",\"subreddit\":\""+sub+"\",\"title\":\""+title+"\",\"num_comments\":2,\"author\":\"tester\",\"is_self\":true,\"selftext\":\"text\"}";
    }
    static String response(String... data){return "{\"data\":["+String.join(",",data)+"]}";}
    static String comment(String post,String id,String parent,String body){
        return "{\"link_id\":\""+post+"\",\"id\":\""+id+"\",\"parent_id\":\""+parent+"\",\"author\":\"tester\",\"subreddit\":\"android\",\"body\":\""+body+"\"}";
    }
    static int flatten(JSONArray current,Set<String> names,int depth)throws Exception{
        int total=0;
        for(int i=0;i<current.length();i++){
            JSONObject c=entry(current,i);
            check(names.add(c.getString("name")), "duplicate comment");
            check(c.getInt("depth")==depth && depth<=6, "nesting "+c);
            check(c.optString("body_html").contains("<p>"),"html");
            check(c.getString("body").indexOf("Responder en Reddit web")==c.getString("body").lastIndexOf("Responder en Reddit web"),"duplicate links");
            total++;
            if(c.optJSONObject("replies")!=null) total+=flatten(rows(c.getJSONObject("replies")),names,depth+1);
        }
        return total;
    }
    static void fallback() throws Exception {
        Phone app = new Phone(url->{
            if(url.contains("comment/?")) return ok(response());
            if(url.startsWith(ArchiveQuery.PULL))return http(500,"{}");
            if(url.contains("comments/search?")) return ok(response(comment("t3_a1","b2","t3_a1","Archive reply")));
            return ok(response(entryJson("a1","android","KitKat")));
        });
        JSONArray search=rows((JSONObject)app.get("/r/android/search","q","KitKat"));
        check(search.length()==1 && entry(search,0).getString("id").equals("a1"),"search fallback");
        JSONArray out=comments(app.thread("a1"));
        check(out.length()==1 && "b2".equals(entry(out,0).getString("id")), "empty fallback");
        check(app.callsTo("arctic-shift")==2 && app.callsTo("api.pullpush.io")==2,"providers");
        app.thread("a1");
        check(app.requests.size()==4, "fallback not cached");
        System.out.println("Server error and empty primary recovered via Arctic Shift.");
    }
    static void redirect()throws Exception{
        Phone app = new Phone(url->{
            if(url.contains("arctic-shift")) throw new ProtocolException("Too many follow-up requests: 21");
            if(url.contains("q=absent"))return ok(response());
            if(url.contains("q=broken"))return ok("{not json");
            if(url.contains("comment/"))return ok(response(comment("t3_a1","b1","t3_a1","real")));
            return ok(response(entryJson("a1","android","test")));
        });
        app.get("/r/android/search","q","absent");
        app.get("/r/android/search","q","broken");
        app.get("/r/android/search","q","test");
        check(entry(comments(app.thread("a1")),0).getString("id").equals("b1"),"unblocked");
        check(app.callsTo("arctic-shift")==1,"arctic cooldown "+app.requests);
        System.out.println("ProtocolException 21: one failed Arctic call. Subsequent public requests returned via PullPush.");
    }
    static void passivity()throws Exception{
        Phone app=new Phone(url->{throw new IOException("unexpected "+url);});
        app.options.put("searchPostsOnline",false);
        app.options.put("key","offline-test");
        app.search("local");
        app.search("!historial");
        app.search("!borrarhistorial");
        app.get("/api/subreddit_autocomplete_v2/.json","query","android");
        app.get("/subreddits/search","q","aww");
        app.options.put("selftest",true);
        app.thread("rrtest");
        app.invoke("/api/morechildren","link_id=t3_abc&children=d1,d2");
        check(app.requests.size()==0, "offline network "+app.requests);
        check(!app.saved.containsKey("search-history"),"history clear");
        System.out.println("Offline mode, search history and suggestions used no network.");
    }
    static void replyTree() throws Exception{
        List<String> raw = new ArrayList<>();
        for(int i=0;i<14;i++)raw.add(comment("t3_a1","c"+i,i==0?"t3_a1":"t1_c"+(i-1),"ok"));
        raw.add(comment("a1","bare","c1","bare"));
        raw.add(comment("t3_b1","wrong","t3_b1","bad"));
        raw.add(comment("t3_a1","c2","t1_c1","dup"));
        raw.add(comment("t3_a1","x","t1_y","cycle"));
        raw.add(comment("t3_a1","y","t1_x","cycle"));
        raw.add(comment("t3_a1","ghost","t1_missing","orphan"));
        raw.add(comment("t3_a1","gone","t3_a1","[deleted]"));
        Collections.reverse(raw);
        Phone app = new Phone(url-> url.contains("comment/")?ok(response(raw.toArray(new String[0]))):ok(response(entryJson("a1","android","post"))));
        JSONArray thread=app.thread("a1");
        Set<String> ids=new HashSet<>();
        check(flatten(comments(thread),ids,0)==15&&ids.contains("t1_bare")&&ids.contains("t1_c13"),"reply tree "+ids);
        System.out.println("Out-of-order, long thread, cross-post, removed, duplicate, cyclic and orphaned rows checked.");
    }
    static void searchBudget()throws Exception {
        CountDownLatch release = new CountDownLatch(1);
        CountDownLatch started = new CountDownLatch(3);
        Phone app=new Phone(url->{
            started.countDown();
            if(url.contains("subreddit=android"))return ok(response(entryJson("ok","android","Kit Kat")));
            release.await(6,TimeUnit.SECONDS);
            if(url.contains("subreddit=aww"))return ok(response(entryJson("cat","aww","Kit Kat")));
            return ok(response(entryJson("phone","technology","Kit Kat")));
        });
        long t=System.nanoTime();
        JSONArray result=(JSONArray)app.get("/search/.json","q","Kit Kat","type","sr,link");
        long took=elapsed(t);
        check(started.getCount()==0 && took<2200,"parallel search "+took+" "+app.logs);
        check(rows(result.getJSONObject(1)).length()==2 && entry(rows(result.getJSONObject(1)),0).getString("id").equals("ok"), "partial "+result);
        release.countDown();
        Thread.sleep(130);
        JSONArray full=rows(app.search("Kit Kat"));
        check(full.length()==3 && app.requests.size()==3, "late search "+app.requests);
        check(!String.join(" ",app.logs).contains("Kit Kat"),"leaked term");
        check(app.callsTo("q=Kit+Kat&size=25")==3,"url-encoding");
        System.out.println("Three simultaneous communities, first partial response "+took+"ms; "+full.length()+" late matches with no duplicate requests.");
    }
    static void slowComment()throws Exception {
        CountDownLatch release = new CountDownLatch(1);
        Phone app=new Phone(url->{
            if(url.contains("comment/")){
                release.await(6,TimeUnit.SECONDS);
                return ok(response(comment("t3_a1","b1","t3_a1","yes")));
            }
            return ok(response(entryJson("a1","android","topic")));
        });
        app.get("/r/android/new");
        long t = System.nanoTime();
        JSONArray first=comments(app.thread("a1"));
        long took=elapsed(t);
        check(took<2250&&first.length()==1&&entry(first,0).getString("author").equals("RedditRevival"),"bounded "+took);
        release.countDown();
        Thread.sleep(130);
        JSONArray again=comments(app.thread("a1"));
        check(entry(again,0).getString("id").equals("b1")&&app.callsTo("comment/?")==1,"late "+app.requests);
        System.out.println("Slow thread released in "+took+"ms; prefetch and tap shared one late reply.");
    }
    static void replyBatch()throws Exception{
        Phone app=new Phone(url->ok(response(comment("t3_a1","c1","t3_a1","yes"),comment("t3_b1","c2","t3_b1","wrong thread"),comment("t3_a1","c99","t3_a1","wrong id"),comment("t3_a1","c1","t3_a1","dup"))));
        JSONArray data=things((JSONObject)app.get("/api/morechildren.json","link_id","t3_a1","children","c1,c1,c2"));
        check(data.length()==1 && entry(data,0).getString("id").equals("c1"),"reply batch "+data);
        check(app.requests.get(0).endsWith("ids=c1,c2&size=2"),"duplicate request ids");
        System.out.println("GET and POST expansion both enforce post and child IDs.");
    }
    static void rateLimits()throws Exception{
        Phone app = new Phone(url->{
            if(url.startsWith(ArchiveQuery.PULL))return http(429,"{}");
            if(url.contains("comment"))return ok(response(comment("t3_a1","cc","t3_a1","test")));
            return ok(response(entryJson("a1","android","test")));
        });
        app.get("/r/android/search","q","test");
        check(entry(comments(app.thread("a1")),0).optString("id").equals("cc"),"PP limit blocked Arctic");
        check(app.callsTo("api.pullpush.io")==1&&app.callsTo("arctic-shift")==2,"retry-after");
        Phone other = new Phone(url->{
            if(url.contains("arctic-shift")) return http(429,"{}");
            if(url.contains("comment/"))return ok(response(comment("t3_a1","cc","t3_a1","OK")));
            if(url.contains("q=bad"))throw new SocketTimeoutException();
            return ok(response(entryJson("a1","android","test")));
        });
        other.get("/r/android/search","q","bad");
        check(entry(comments(other.thread("a1")),0).optString("id").equals("cc"),"Arctic limit blocked PP");
        System.out.println("Independent Retry-After limits and secondary lookup after SocketTimeoutException.");
    }

    static void outages()throws Exception {
        Phone offline=new Phone(url->{throw new IOException("down");});
        JSONObject scoped=(JSONObject)offline.get("/r/android/search","q","unavailable");
        check(entry(rows(scoped),0).getString("id").equals("rrfind"),"search error response");
        JSONArray direct=offline.thread("cc713");
        check(comments(direct).length()==0&&entry(rows(direct.getJSONObject(0)),0).getString("id").equals("cc713"),"missing post response");
        JSONArray expansion=things((JSONObject)offline.get("/api/morechildren","link_id","t3_cc713","children","aa"));
        check(expansion.length()==0 && offline.callsTo("arctic-shift")==1,"both down stops loading");
        Phone existing=new Phone(url->{
            if(url.contains("submission/"))return ok(response(entryJson("a1","android","known")));
            if(url.contains("arctic-shift"))throw new ProtocolException("Too many follow-up requests: 21");
            return http(500,"{}");
        });
        existing.get("/r/android/search","q","known");
        JSONArray partial=existing.thread("a1");
        check(entry(comments(partial),0).getString("id").equals("rrpreview"),"notice");
        // The community color #ff4500 is metadata. Check the text and HTML the user actually sees.
        JSONObject notice=entry(comments(partial),0);
        String text=notice.getString("body")+notice.getString("body_html");
        check(!text.contains("500")&&!text.contains("ProtocolException")&&!partial.toString().contains("HTTP 500"),"error detail");
        existing.thread("a1");
        check(existing.callsTo("comment/?")==1,"error backoff");
        Phone empty=new Phone(url->{
            if (url.contains("submission/"))return ok(response(entryJson("b1","android","visible")));
            return ok(response());
        });
        check(comments(empty.thread("b1")).length()==0,"empty comments handled");
        check(comments(empty.thread("b1")).length()==0&&empty.callsTo("comment/?")==1,"empty short cache");
        System.out.println("Both archives down, empty results, cold link and missing replies terminate with valid listings.");
    }
    static void manyResults()throws Exception {
        Phone app=new Phone(url->{
            if(url.contains("comment/"))return ok(response(comment("t3_a0","abc","t3_a0","first comment")));
            if(url.contains("ids="))throw new IOException("lost article");
            String sub=url.split("subreddit=")[1].split("&")[0];
            String[] posts=new String[25];
            for(int i=0;i<25;i++)posts[i]=entryJson((sub.equals("android")?"b":sub.substring(0,1))+i,sub,"hit "+i);
            return ok(response(posts));
        });
        JSONArray hits=rows(app.search("hit"));
        check(hits.length()==20,"20 visible "+hits.length());
        check(entry(hits,0).getString("id").equals("a0"),"unstable order");
        check(entry(comments(app.thread("a0")),0).getString("id").equals("abc"),"missing selected");
        check(app.callsTo("ids=")==0,"eviction");
        System.out.println("75 candidates narrowed to 20; first visible hit opens without a second post lookup.");
    }
    static void profile()throws Exception {
        Phone app=new Phone(url->{
            if (url.contains("comment/"))return ok(response(comment("t3_a1","cc","t3_a1","profile")));
            return ok(response(entryJson("a1","android","tester profile")));
        });
        check(rows((JSONObject)app.get("/user/Tester/submitted/.json")).length()==1,"author submissions");
        check(rows((JSONObject)app.get("/user/Tester/comments/.json")).length()==1,"profile replies");
        check(app.callsTo("author=Tester&size=25")==2,"by author");
        check(rows((JSONObject)app.get("/user/different/comments/.json")).length()==0,"cross profile");
        System.out.println("Profile posts and comments checked, including author isolation.");
    }
    static void orderAndEncoding()throws Exception{
        String term="teléfono & pócket+2";
        Phone app=new Phone(url->ok(response(entryJson("ok","android",term))));
        app.get("/r/android/search.json","type","link","q",term);
        check(app.callsTo("q=tel%C3%A9fono+%26+p%C3%B3cket%2B2&size=25")==1,"query escape "+app.requests);
        check(!String.join(" ",app.logs).contains(term),"term disclosure");
        ArchiveQuery query=ArchiveQuery.thread("1a");
        JSONObject old=new JSONObject().put("id",54).put("link_id",46).put("parent_id",46).put("body","test");
        JSONObject parsed=query.parse(response(old.toString())).getJSONObject(0);
        check(parsed.getString("name").equals("t1_1i")&&parsed.getString("link_id").equals("t3_1a"),"old ids");
        Phone app2=new Phone(url->{
            if(url.contains("comment/?"))return ok(response(comment("t3_a1","d","t1_missing","orphan")));
            if(url.contains("/comments/search?"))return ok(response(comment("t3_a1","ok","t3_a1","root")));
            return ok(response(entryJson("a1","android","valid")));
        });
        check(entry(comments(app2.thread("a1")),0).getString("id").equals("ok"),"incomplete primary");
        System.out.println("Escaped query, decimal IDs and orphan-only snapshots handled.");
    }
    static void concurrency() throws Exception {
        CountDownLatch start = new CountDownLatch(1);
        CountDownLatch entered = new CountDownLatch(1);
        Phone app=new Phone(url->{
            if(url.contains("comment/")){
                entered.countDown();
                start.await(7,TimeUnit.SECONDS);
                return ok(response(comment("t3_a1","x","t3_a1","a")));
            }
            return ok(response(entryJson("a1","android","subject")));
        });
        app.get("/r/android/search","q","subject");
        ExecutorService pool=Executors.newFixedThreadPool(4);
        try{
            List<Future<JSONArray>> answers=new ArrayList<>();
            for(int i=0;i<4;i++)answers.add(pool.submit(()->app.thread("a1")));
            check(entered.await(1,TimeUnit.SECONDS),"no background task");
            start.countDown();
            for(Future<JSONArray> f:answers) check(entry(comments(f.get()),0).getString("id").equals("x"),"missing concurrent result");
            check(app.callsTo("comment/?")==1,"multiple requests");
            app.tweak.onDisable();
            app.tweak.onEnable();
            app.thread("a1");
            check(app.callsTo("comment/?")==2,"old generation reused");
        }finally{pool.shutdownNow();}
        System.out.println("Four simultaneous thread reads coalesced; disabling/enabling clears memory state.");
    }
    static void visibility()throws Exception {
        Phone app = new Phone(url->{
            if(url.contains("submission/"))return ok(response(entryJson("a1","android","safe")));
            return ok(response(comment("t3_a1","ok","t3_a1","ok")));
        });
        app.options.put("archiveDetails", false);
        app.get("/r/android/new");
        app.thread("a1");
        app.invoke("/api/morechildren","link_id=t3_a1&children=cc");
        check(app.callsTo("comment/")==0,"comments disabled");
        String ok=entryJson("safe","android","samsung");
        String[] items = {ok,ok,entryJson("other","aww","samsung"),
            new JSONObject(entryJson("hidden","android","samsung")).put("over_18",true).toString(),
            new JSONObject(entryJson("gone","android","samsung")).put("removed_by_category","deleted").toString()};
        JSONArray visible=ArchiveQuery.search("android","samsung").parse(response(items));
        check(visible.length()==1&&visible.getJSONObject(0).getString("id").equals("safe"),"visibility");
        System.out.println("Disabled detail opt-out, duplicates and archive visibility checked.");
    }
    static void safeDiscussion()throws Exception{
        CountDownLatch hold = new CountDownLatch(1);
        Phone app = new Phone(url->{
            if(url.contains("comment/?subreddit=")){
                hold.await(4,TimeUnit.SECONDS);
                return ok(response(
                    comment("t3_a1","x1","t3_a1","ok"),
                    comment("t3_a1","x2","t3_a1","ok"),
                    comment("t3_a2","x3","t3_a2","wrong sub"),
                    comment("t3_a3","x4","t3_a3","[deleted]"),
                    comment("t3_a4","x5","t1_unknown","missing parent"),
                    comment("t3_a5","x6","t3_a5","removed parent"),
                    comment("t3_a6","x7","t3_a6","sensitive")));
            }
            if(url.contains("submission/?ids="))return ok(response(
                    entryJson("a1","Android","ok"),entryJson("a2","aww","different"),
                    new JSONObject(entryJson("a5","android","removed")).put("removed_by_category","moderator").toString(),
                    new JSONObject(entryJson("a6","android","hidden")).put("over_18",true).toString()));
            if(url.contains("link_id="))return ok(response(
                    comment("t3_a1","x1","t3_a1","ok"),comment("t3_a1","x2","t3_a1","ok"),comment("t3_a1","x3","t1_x2","extended")));
            return ok(response(new JSONObject(entryJson("a7","android","latest")).put("num_comments",0).toString()));
        });
        app.options.put("popularCommunities","Android");
        long start=System.nanoTime();
        JSONArray initial=rows((JSONObject)app.get("/r/popular/hot"));
        check(elapsed(start)<800&&initial.length()==1,"slow archive affected hot list");
        hold.countDown();
        for(int i=0;i<30&&initial.length()<2;i++){
            Thread.sleep(20);
            initial=rows((JSONObject)app.get("/r/popular/hot"));
        }
        check(initial.length()==2&&entry(initial,0).getString("id").equals("a1"),"unexpected post "+app.requests);
        check(entry(initial,0).getInt("num_comments")>=2,"count");
        check(app.callsTo("ids=a1,a2,a5,a6&size=4")==1,"filter or duplicate");
        JSONArray expanded=comments(app.thread("a1"));
        for(int i=0;i<15&&entry(expanded,1).optJSONObject("replies")==null;i++){
            Thread.sleep(20);
            expanded=comments(app.thread("a1"));
        }
        check(flatten(expanded,new HashSet<>(),0)==3,"late expansion");
        check(app.callsTo("comment/?link_id=")==1,"redundant prefetch");
        Phone off=new Phone(url->ok(response(entryJson("aa","aww","new"))));
        off.options.put("archiveDetails",false);
        off.get("/r/popular/hot");
        check(off.callsTo("comment/")==0,"no samples if disabled");
        System.out.println("Popular samples respect scope, visibility, settings and late full threads.");
    }

    static void busyReader()throws Exception{
        CountDownLatch background = new CountDownLatch(2), started = new CountDownLatch(3), release = new CountDownLatch(1);
        Phone app = new Phone(url->{
            if(url.contains("subreddit=aww&size=8"))return ok(response(entryJson("a1","aww","first"),entryJson("a2","aww","second")));
            if(url.contains("link_id=a2&"))return ok(response(comment("t3_a2","x1","t3_a2","visible")));
            if(url.contains("q=target")){
                started.countDown();
                release.await(6,TimeUnit.SECONDS);
                String sub=url.split("subreddit=")[1].split("&")[0];
                return ok(response(entryJson("hit"+sub, sub, "target")));
            }
            background.countDown();
            release.await(6,TimeUnit.SECONDS);
            return ok(response());
        });
        ExecutorService pool = Executors.newFixedThreadPool(1);
        try{
            app.get("/r/popular/hot");
            check(background.await(1,TimeUnit.SECONDS),"no feed warmups");
            Future<JSONObject> search=pool.submit(()->app.search("target"));
            check(started.await(1,TimeUnit.SECONDS),"one warm-up crowded out a search "+app.requests);
            JSONArray tapped=comments(app.thread("a2"));
            check(entry(tapped,0).getString("id").equals("x1"),"no capacity for an opened thread");
            release.countDown();
            check(rows(search.get(2,TimeUnit.SECONDS)).length()==3,"missing search while feed active");
        } finally { release.countDown();pool.shutdownNow(); }
        System.out.println("Two background tasks, all three search scopes and a tapped thread completed concurrently.");
    }
    static void stalledBackup()throws Exception{
        CountDownLatch release=new CountDownLatch(1);
        Phone app=new Phone(url->{
            if(url.startsWith(ArchiveQuery.ARCTIC)){
                release.await(10,TimeUnit.SECONDS);
                throw new ProtocolException("Too many follow-up requests: 21");
            }
            if(url.contains("q=visible")){
                String sub=url.split("subreddit=")[1].split("&")[0];
                return ok(response(entryJson("ok"+sub,sub,"visible")));
            }
            if(url.contains("link_id=okandroid"))return ok(response(comment("t3_okandroid","c","t3_okandroid","available")));
            return ok(response());
        });
        try{
            long start=System.nanoTime();
            app.search("absent1");
            app.search("absent2");
            JSONArray hits=rows(app.search("visible"));
            check(hits.length()==3&&app.callsTo("q=visible")==3,"blocked primary searches "+app.requests);
            check(app.callsTo("arctic-shift")==1,"parallel backup calls");
            check(entry(comments(app.thread("okandroid")),0).getString("id").equals("c"),"no active thread");
            check(elapsed(start)<1300,"redirect occupied foreground");
        }finally{release.countDown();}
        Thread.sleep(100);
        check(app.callsTo("arctic-shift")==1,"queued lookups ignored backoff");
        System.out.println("A stalled backup cannot consume PullPush slots or multiply redirects.");
    }
    static void lateBackup()throws Exception{
        CountDownLatch finish=new CountDownLatch(1);
        Phone app=new Phone(url->{
            if(url.contains("submission/"))return ok(response(entryJson("a1","android","post")));
            if(url.contains("comment/"))return ok(response());
            finish.await(4,TimeUnit.SECONDS);
            return ok(response(comment("t3_a1","c","t3_a1","late")));
        });
        try{
            long start=System.nanoTime();
            check(comments(app.thread("a1")).length()==0,"expected empty response");
            check(comments(app.thread("a1")).length()==0,"busy on second tap");
            check(elapsed(start)<1000,"hung fallback");
        }finally{finish.countDown();}
        JSONArray tree=comments(app.thread("a1"));
        for(int i=0;i<20&&tree.length()==0;i++){
            Thread.sleep(25);
            tree=comments(app.thread("a1"));
        }
        check(entry(tree,0).getString("id").equals("c"),"late backup lost");
        check(app.requests.size()==3,"duplicate download "+app.requests);
        System.out.println("Empty primary ends loading and a late backup remains readable.");
    }
    static void cachedReplies()throws Exception{
        Phone app=new Phone(url->{
            if(url.contains("submission/"))return ok(response(entryJson("a1","android","post")));
            if(url.contains("link_id=a1"))return ok(response(
                comment("t3_a1","a","t3_a1","parent"),comment("t3_a1","b","t1_a","reply")));
            if(url.contains("ids=c"))return ok(response(comment("t3_a1","c","t1_b","new")));
            throw new IOException("offline");
        });
        app.thread("a1");
        int original=app.requests.size();
        JSONArray existing=things((JSONObject)app.invoke("/api/morechildren/.json","link_id=t3_a1&children=t1_b%2Ca%2Cb"));
        check(existing.length()==2&&"a".equals(entry(existing,0).getString("id")),"reply order");
        check("b".equals(entry(existing,1).getString("id"))&&app.requests.size()==original,"redownloaded comments");
        JSONArray mixed=things((JSONObject)app.get("/api/morechildren","link_id","t3_a1","children","c,b,a"));
        check(mixed.length()==3&&entry(mixed,2).getString("id").equals("c"),"mixed cache");
        check(app.callsTo("ids=c&size=1")==1&&app.requests.size()==original+1,"requested more than missing children");
        String[] invalid={"b,%","b,","t3_b","",String.join(",",Collections.nCopies(101,"b"))};
        for(String ids:invalid)check(things((JSONObject)app.invoke("/api/morechildren","link_id=t3_a1&children="+ids)).length()==0,"bad children");
        check(app.requests.size()==original+1,"invalid requests reached server");
        JSONObject unrelated=(JSONObject)app.get("/api/morechildren","link_id","t3_other","children","a,b");
        check(things(unrelated).length()==0,"cached replies from different post");
        System.out.println("Cached expansion is ordered, isolated by post and fetches only missing IDs.");
    }
    static void lateLink()throws Exception{
        CountDownLatch allowPost=new CountDownLatch(1), finishSearch=new CountDownLatch(1);
        CountDownLatch fetching=new CountDownLatch(1), replies=new CountDownLatch(1);
        Phone app=new Phone(url->{
            if(url.contains("q=topic")){
                fetching.countDown();
                finishSearch.await(6,TimeUnit.SECONDS);
                return ok(response(entryJson("other","android","topic")));
            }
            if(url.contains("link_id=a1")){
                replies.countDown();
                return ok(response(comment("t3_a1","c","t3_a1","ok")));
            }
            allowPost.await(6,TimeUnit.SECONDS);
            return ok(response(entryJson("a1","android","slow post")));
        });
        ExecutorService pool=Executors.newSingleThreadExecutor();
        try{
            JSONArray first=app.thread("a1");
            check(comments(first).length()==0,"unexpected cold reply");
            Future<Object> waiting=pool.submit(()->app.get("/r/android/search","q","topic"));
            check(fetching.await(1,TimeUnit.SECONDS),"search not started");
            allowPost.countDown();
            check(replies.await(1,TimeUnit.SECONDS),"search blocked comments of a late link");
            finishSearch.countDown();
            waiting.get(2,TimeUnit.SECONDS);
            check(entry(comments(app.thread("a1")),0).getString("id").equals("c"),"late comment missing");
            check(app.callsTo("link_id=a1")==1&&app.callsTo("ids=a1")==1,"repeated cold link");
        }finally{finishSearch.countDown();allowPost.countDown();pool.shutdownNow();}
        Phone filtered=new Phone(url->ok(response(new JSONObject(entryJson("a1","android","removed"))
            .put("removed_by_category","moderator").toString())));
        filtered.thread("a1");
        check(filtered.callsTo("link_id=")==0,"prefetch before post validation");
        System.out.println("Late direct links fetch comments after validation even during a search.");
    }
    static void overlappingBatches()throws Exception{
        Phone app=new Phone(url->{
            if(!url.contains("comment/?ids="))throw new IOException("unexpected");
            List<String> rows=new ArrayList<>();
            for(String id:url.split("ids=")[1].split("&")[0].split(",")){
                int n=Integer.parseInt(id.substring(1));
                rows.add(comment("t3_a1",id,n==0?"t3_a1":"t1_z"+(n-1),"reply"));
            }
            return ok(response(rows.toArray(new String[0])));
        });
        List<String> ids=new ArrayList<>();
        for(int i=99;i>=0;i--)ids.add("t1_z"+i);
        JSONArray batch=things((JSONObject)app.get("/api/morechildren","link_id","t3_a1","children",String.join(",",ids)));
        check(batch.length()==100&&app.requests.size()==4,"expected four pages");
        for(int i=0;i<100;i++)check(entry(batch,i).optString("id").equals("z"+i),"child before parent");
        JSONArray again=things((JSONObject)app.get("/api/morechildren","link_id","t3_a1","children","z27,z62,z0"));
        check(again.length()==3&&app.requests.size()==4,"reloaded overlapping pages");
        app.tweak.onDisable();
        app.tweak.onEnable();
        app.get("/api/morechildren","link_id","t3_a1","children","z0");
        check(app.requests.size()==5,"old batches survived reset");
        System.out.println("100 reversed replies across four pages, later subsets and reset checked.");
    }
    static void stopBackup()throws Exception{
        CountDownLatch entered=new CountDownLatch(1), blocked=new CountDownLatch(1);
        Phone app=new Phone(url->{
            if(url.contains("arctic-shift")){
                entered.countDown();
                blocked.await(5,TimeUnit.SECONDS);
                return ok(response(entryJson("old","android","old")));
            }
            if(url.contains("q=fresh"))return ok(response(entryJson("latest","android","fresh")));
            return ok(response());
        });
        try{
            app.search("old");
            check(entered.await(1,TimeUnit.SECONDS),"no backup started");
            app.tweak.onDisable();
            app.tweak.onEnable();
        }finally{blocked.countDown();}
        JSONArray rows=rows((JSONObject)app.get("/r/android/search","q","fresh"));
        check(rows.length()==1&&entry(rows,0).getString("id").equals("latest"),"restart data");
        check(app.callsTo("arctic-shift")==1,"queued work escaped reset");
        System.out.println("Reset while the fallback was running cancels the queue.");
    }
    public static void main(String[] args)throws Exception{
        overlappingBatches();stopBackup();
        stalledBackup();lateBackup();cachedReplies();lateLink();
        busyReader();
        safeDiscussion();
        outages();manyResults();profile();orderAndEncoding();concurrency();visibility();

        fallback();redirect();passivity();replyTree();replyBatch();rateLimits();searchBudget();slowComment();
        System.out.println("OK, "+count+" assertions.");
    }
}
