package cl.revival.reddit;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import net.ple.sdk.Response;
import org.json.JSONArray;
import org.json.JSONObject;

/** Checks the links actually given to the 2.x app. No authenticated requests. */
public final class WebCheck extends ArchiveCheck {
    static JSONObject card(Phone app,String query)throws Exception {
        return entry(rows(app.search(query)),0);
    }
    public static void main(String[] args)throws Exception {
        Phone app=new Phone(url->{
            if(url.contains("link_id="))return ok(response(comment("t3_a1","p1","t3_a1","Ainda funciona no Android 4.4?"),
                   comment("t3_a1","p2","t1_p1","Sí, ya carga en mi Pocket 2.")));
            if(url.contains("subreddit=aww"))return ok(response(new JSONObject(entryJson("a1","aww","Una tarde de descanso"))
                .put("author","catlover").put("selftext","Mi compañero de estudio.").put("score",33).toString()));
            if(url.contains("subreddit=android"))return ok(response(entryJson("b1","Android","¿Cuál fue tu primer Android?")));
            return ok(response(entryJson("c1","technology","Nuevos teléfonos")));
        });
        for(String query:Arrays.asList("!login","!cuenta","!CUENTA")){
            JSONObject item=card(app,query);
            check(item.getString("url").equals(Media.BASE+"/#cuenta"),"account link");
            check(item.getString("selftext_html").contains("/#cuenta"),"account link fallback");
            check(!item.getBoolean("is_self"),"web item must open as a link");
        }
        check(card(app,"!publicar").getString("url").equals(Media.BASE+"/#publicar"),"new post");
        check(card(app,"!publicar r/Android").getString("url").endsWith("/#publicar/Android"),"community");
        check(card(app,"!publicar ../invalid").getString("url").endsWith("/#publicar"),"invalid sub");
        check(app.requests.isEmpty()&&!app.saved.containsKey("search-history"),"local commands made a request");
        check(!app.routes.containsKey("get www.reddit.com/login/")&&!app.routes.containsKey("post www.reddit.com/login"),"login intercepted");
        for(String key:app.routes.keySet()){
            if(key.contains("old.reddit.com")||key.startsWith("post "+Media.HOST))throw new AssertionError("unexpected writer");
        }
        String root="https://old.reddit.com/r/android/comments/abc/";
        Response reply=MediaCheck.get(app,Media.HOST,"/go/android/abc/def");
        check(reply.statusCode()==302&&MediaCheck.header(reply,"Location").equals(root+"_/def/?context=1"),"reply permalink");
        check(MediaCheck.header(MediaCheck.get(app,Media.HOST,"/go/android/abc"),"Location").equals(root),"post");
        for(String bad:new String[]{"/go/android/..","/go/android/abc/../a","/go/android/abc?url=x","/go/all/abc","/go/android/https://example.org","/go/evil.org/abc","/go/%2f/abc"}){
            check(MediaCheck.get(app,Media.HOST,bad).statusCode()==404,"invalid path "+bad);
        }
        Response home=MediaCheck.get(app,Media.HOST,"/");
        String html=MediaCheck.body(home);
        for(String bad:new String[]{"document.cookie","window.open","innerHTML","_blank","localStorage","password","/api/submit","/api/comment","postMessage"}){
            check(!html.contains(bad),"unexpected "+bad);
        }
        String csp=MediaCheck.header(home,"Content-Security-Policy");
        check(csp.contains("form-action 'none'")&&csp.contains("connect-src 'self'"),"unsafe local requests");
        check(html.contains("https://www.reddit.com/login/")&&!html.contains("__SUBS__"),"login");
        check(html.contains("https://old.reddit.com/r/"),"official thread");
        check(app.requests.isEmpty(),"read a session");
        Path base=args.length==0?null:Path.of(args[0]);
        if(base!=null){
            Files.createDirectories(base);
            Files.writeString(base.resolve("reader.html"),html);
            Files.writeString(base.resolve("policy.txt"),csp);
        }
        for(int i=0;i<3;i++){
            JSONObject data=null;
            for(int j=0;j<30;j++){
                Response page=MediaCheck.get(app,Media.HOST,"/feed/"+i);
                data=new JSONObject(Source.read(page.body(),524288));
                if(!data.optBoolean("pending"))break;
                Thread.sleep(20);
            }
            check(data!=null&&data.getJSONArray("items").length()==1,"page "+i);
            if(base!=null)Files.writeString(base.resolve("feed"+i+".json"),data.toString());
        }
        Response thread=MediaCheck.get(app,Media.HOST,"/thread/a1");
        for(int j=0;j<40&&thread.statusCode()==202;j++){
            Thread.sleep(15);
            thread=MediaCheck.get(app,Media.HOST,"/thread/a1");
        }
        String branch=MediaCheck.body(thread);
        JSONArray resp=new JSONObject(branch).getJSONArray("comments");
        check(resp.length()==2&&resp.getJSONObject(1).getString("id").equals("p2"),"stable comment id");
        String nativeThread=app.thread("a1").toString().replace("\\/","/");
        check(nativeThread.contains(Media.BASE+"/go/aww/a1"),"native link");
        check(nativeThread.contains("/#publicar/aww"),"native publish");
        check(nativeThread.contains("/go/aww/a1/p2"),"reply must point to the parent post's community");
        if(base!=null){
            Files.writeString(base.resolve("thread.json"),branch);
            Files.write(base.resolve("r.png"),Icons.initial("Aww",false));
            Files.write(base.resolve("u.png"),Icons.initial("Catlover",true));
        }
        System.out.println("Web reader, navigation and official hand-off. OK, "+count+" assertions.");
    }
}
