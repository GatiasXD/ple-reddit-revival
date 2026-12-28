package cl.revival.reddit;

import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.*;
import javax.imageio.ImageIO;
import net.ple.sdk.Request;
import net.ple.sdk.Response;
import org.json.JSONArray;
import org.json.JSONObject;

/** Run after ArchiveCheck using the same class path. All upstream data is synthetic. */
public final class MediaCheck extends ArchiveCheck {
    static Response get(Phone app,String host,String path) {
        Request req=proxy(Request.class,(p,m,a)->{
            switch(m.getName()){
                case "method":return "GET";
                case "host":return host;
                case "path":return path;
                case "queryParam":case "header":return null;
                case "contentLength":return 0L;
                default:throw new AssertionError(m.getName());
            }
        });
        return app.tweak.handle(req);
    }
    static String body(Response resp)throws Exception{
        check(resp.statusCode()==200,"HTTP "+resp.statusCode());
        try(InputStream in=resp.body()){return Source.read(in,2<<20);}
    }
    static String header(Response resp,String name){
        for(String[] h:resp.headerList())if(name.equalsIgnoreCase(h[0]))return h[1];
        return "";
    }
    static String example(String sub,String id)throws Exception{
        JSONObject source=new JSONObject().put("url","https://preview.redd.it/sample.jpg?a=1&amp;b=2")
            .put("width",1280).put("height",720);
        JSONArray sizes=new JSONArray();
        for(int width:new int[]{108,320,640,1280})sizes.put(new JSONObject().put("width",width)
            .put("height",width/2).put("url","https://preview.redd.it/sample.jpg?width="+width));
        JSONObject image=new JSONObject().put("source",source).put("resolutions",sizes);
        return new JSONObject(entryJson(id,sub,"Test image")).put("author","Person")
            .put("num_comments",0).put("is_self",false).put("url","https://i.redd.it/sample.jpg")
            .put("preview",new JSONObject().put("images",new JSONArray().put(image))).toString();
    }
    static String clip(String sub,String id)throws Exception{
        JSONObject video=new JSONObject().put("width",640).put("height",360).put("duration",11)
            .put("fallback_url","https://v.redd.it/abc/DASH_360.mp4?test=1&amp;key=2")
            .put("hls_url","https://v.redd.it/abc/HLSPlaylist.m3u8")
            .put("dash_url","https://v.redd.it/abc/DASHPlaylist.mpd");
        return new JSONObject(example(sub,id)).put("url","https://v.redd.it/abc")
            .put("secure_media",new JSONObject().put("reddit_video",video)).put("is_video",true)
            .put("title","Test video").toString();
    }
    static void automatic()throws Exception{
        CountDownLatch release=new CountDownLatch(1);
        Phone app=new Phone(url->{release.await(5,TimeUnit.SECONDS);return ok(response(example("android","aa")));});
        app.options.put("autoFeed",true);
        try{
            Response response=get(app,"oauth.reddit.com","/r/android/new/.json");
            check(response.statusCode()==200&&response.contentLength()==-1,"not a streamed response");
            byte[] pulse=new byte[8192];
            check(response.body().read(pulse)==8192,"cannot flush PLE buffer");
            for(byte b:pulse)if(b!=' ')throw new AssertionError("non-whitespace prefix");
            release.countDown();
            JSONObject item=entry(rows(new JSONObject(body(response))),0);
            check(item.getString("id").equals("aa")&&item.has("preview"),"placeholder or missing preview");
            check(app.requests.size()==1,"unneeded reload");
            check(get(app,"oauth.reddit.com","/r/android/new").contentLength()>0,"cached refresh still streams");
        }finally{release.countDown();}
        FutureTask<String> pending=new FutureTask<>(()->"later");
        Response bounded=new FeedStream(pending,s->s==null?"{}":s,80).response();
        long start=System.nanoTime();
        check(body(bounded).trim().equals("{}")&&elapsed(start)<600,"deadline");
        check(!pending.isCancelled(),"closed shared connection");
        pending.cancel(true);
        Phone offline=new Phone(url->{throw new IOException("unavailable");});
        offline.options.put("autoFeed",true);
        JSONArray recovery=rows(new JSONObject(body(get(offline,"oauth.reddit.com","/r/android/new"))));
        check(recovery.length()==1&&entry(recovery,0).optString("url").equals(Media.BASE+"/"),"offline access to live reader");
        System.out.println("One native feed request delivers fresh data, with a bounded wait and a cache hit.");
    }
    static void formats()throws Exception{
        Phone app=new Phone(url->ok(response(clip("android","movie"),example("android","pic"))));
        JSONArray list=rows((JSONObject)app.get("/r/android/new"));
        JSONObject vid=entry(list,0),photo=entry(list,1);
        check(vid.getBoolean("is_video")&&vid.has("secure_media")&&vid.has("media"),"lost video");
        check(Media.playback(vid).equals("https://v.redd.it/abc/DASH_360.mp4?test=1&key=2"),"bad MP4");
        check(vid.getJSONObject("media").getJSONObject("reddit_video").getString("dash_url").endsWith(".mpd"),"lost DASH");
        check(vid.getJSONObject("media").getJSONObject("reddit_video").getString("hls_url").endsWith(".m3u8"),"lost HLS");
        check(Media.poster(photo).endsWith("width=320")&&photo.getString("thumbnail").endsWith("width=108"),"preview size");
        JSONObject direct=new JSONObject();
        Media.copy(direct,new JSONObject().put("url","https://i.redd.it/clip.mp4"));
        check(Media.playback(direct).endsWith("clip.mp4")&&Media.poster(direct).isEmpty(),"video as thumbnail");
        JSONObject onlyThumb=new JSONObject().put("url","https://i.redd.it/huge.jpg").put("thumbnail","https://a.thumbs.redditmedia.com/small.jpg");
        check(Media.poster(onlyThumb).endsWith("small.jpg"),"original downloaded as thumbnail");
        check(photo.getString("author_icon_img").endsWith("/icon/u/Person"),"author");
        check(photo.getJSONObject("sr_detail").getString("icon_img").endsWith("/icon/r/android"),"subreddit");
        check(app.saved.get("feed-android").contains("DASH_360.mp4"),"offline metadata");
        JSONObject search=entry(rows((JSONObject)app.get("/r/android/search","q","test")),0);
        check(search.getBoolean("is_video")&&search.has("preview"),"search lost video");
        JSONObject raw=new JSONObject(entryJson("g","android","gallery")).put("gallery_data",
            new JSONObject().put("items",new JSONArray().put(new JSONObject().put("media_id","x"))))
            .put("media_metadata",new JSONObject().put("x",new JSONObject().put("s",
                new JSONObject().put("u","https://preview.redd.it/cover.jpg").put("x",256).put("y",512))));
        JSONObject gallery=ArchiveQuery.search("android","gallery").parse(response(raw.toString())).getJSONObject(0);
        check(gallery.getString("url").endsWith("cover.jpg")&&gallery.has("preview"),"gallery");
        for(String bad:new String[]{"http://v.redd.it/test.mp4","https://v.redd.it.example.org/a.mp4",
            "https://example.com@i.redd.it/file","javascript:alert(1)","https://127.0.0.1/a"}){
            check(Media.safe(bad,true).isEmpty()&&Media.safe(bad,false).isEmpty(),"unsafe media");
        }
        System.out.println("Feeds, cached pages, searches, small previews, gallery, MP4/HLS/DASH and URL filters checked.");
    }
    static void pictures()throws Exception{
        Phone app=new Phone(url->{
            if(url.contains("/user/Person/"))return ok("{\"data\":{\"name\":\"Person\",\"icon_img\":\"https://styles.redditmedia.com/pic.png?x=1&amp;y=2\"}}");
            if(url.contains("/r/Android/"))return ok("{\"data\":{\"display_name\":\"Android\",\"community_icon\":\"https://styles.redditmedia.com/android.png\"}}");
            return http(403,"{}");
        });
        Response person=get(app,Media.HOST,"/icon/u/Person"),sub=get(app,Media.HOST,"/icon/r/Android");
        check(person.statusCode()==302&&header(person,"Location").endsWith("pic.png?x=1&y=2"),"profile icon");
        check(sub.statusCode()==302&&header(sub,"Location").endsWith("android.png"),"community icon");
        get(app,Media.HOST,"/icon/u/person");check(app.requests.size()==2,"logo not cached");
        Response missing=get(app,Media.HOST,"/icon/u/Missing");
        BufferedImage png=ImageIO.read(missing.body());
        check(png.getWidth()==48&&png.getHeight()==48&&(png.getRGB(0,0)>>>24)==0,"monogram");
        get(app,Media.HOST,"/icon/u/Another");
        check(app.requests.size()==3,"ignored access restriction");
        check(get(app,Media.HOST,"/icon/u/..").statusCode()==404,"path traversal");
        Phone disabled=new Phone(url->{throw new IOException("should stay local");});
        disabled.options.put("publicIcons",false);
        check(get(disabled,Media.HOST,"/icon/u/Example").statusCode()==200&&disabled.requests.isEmpty(),"icon opt-out");
        Phone delayed=new Phone(url->{
            Thread.sleep(830);
            return ok("{\"data\":{\"name\":\"Person\",\"icon_img\":\"https://styles.redditmedia.com/ok.png\"}}");
        });
        check(get(delayed,Media.HOST,"/icon/u/Person").statusCode()==200,"slow profile did not return a placeholder");
        Thread.sleep(350);
        check(get(delayed,Media.HOST,"/icon/u/Person").statusCode()==302&&delayed.requests.size()==1,"late profile not cached");
        Phone profile=new Phone(url->ok("{\"data\":{\"name\":\"Person\",\"icon_img\":\"\",\"snoovatar_img\":\"https://i.redd.it/test.png\"}}"));
        check(((JSONObject)profile.get("/user/Person/about")).getJSONObject("data").getString("icon_img").endsWith("test.png"),"profile photo");
        JSONObject row=ArchiveQuery.thread("a1").parse(response(new JSONObject(comment("t3_a1","c","t3_a1","Test"))
            .put("author_icon_img","https://styles.redditmedia.com/archived.png").toString())).getJSONObject(0);
        check(Models.commentRow(row).getJSONObject("data").getString("author_icon").endsWith("archived.png"),"archived avatar");
        System.out.println("Verified avatars, community logos, generated PNGs, denied lookups and icon opt-out.");
    }
    static void live()throws Exception{
        Phone app=new Phone(url->{
            if(url.contains("link_id="))return ok(response(comment("t3_a1","c2","t1_c1","child"),comment("t3_a1","c1","t3_a1","root")));
            return ok(response(clip("aww","a1")));
        });
        JSONObject link=entry(rows(app.search("!vivo")),0);
        check(link.getString("url").equals(Media.BASE+"/")&&app.requests.isEmpty(),"local command");
        String html=body(get(app,Media.HOST,"/"));
        check(html.contains("XMLHttpRequest")&&!html.contains("innerHTML"),"live rendering");
        CountDownLatch release=new CountDownLatch(1);
        Phone slow=new Phone(url->{release.await(4,TimeUnit.SECONDS);return ok(response(clip("aww","a2")));});
        try{
            JSONObject initial=new JSONObject(body(get(slow,Media.HOST,"/feed/0")));
            check(initial.getBoolean("pending")&&initial.getJSONArray("items").length()==0,"sample before download");
            slow.saved.put("feed-aww",System.currentTimeMillis()+"\n"+response(example("aww","a3")));
            JSONObject saved=new JSONObject(body(get(slow,Media.HOST,"/feed/0")));
            check(saved.getBoolean("pending")&&saved.getJSONArray("items").getJSONObject(0).getBoolean("saved"),"offline copy during download");
            check(slow.requests.size()==1,"duplicate live requests");
        }finally{release.countDown();}
        JSONObject page=null;
        for(int i=0;i<20;i++){
            page=new JSONObject(body(get(app,Media.HOST,"/feed/0")));
            if(!page.getBoolean("pending"))break;
            Thread.sleep(15);
        }
        check(page!=null&&page.getInt("count")==3&&!page.getBoolean("pending"),"live poll");
        check(page.getJSONArray("items").getJSONObject(0).getString("video").contains("360.mp4"),"live video");
        Response reader=get(app,Media.HOST,"/thread/a1");
        for(int i=0;i<20&&reader.statusCode()==202;i++){
            Thread.sleep(15);reader=get(app,Media.HOST,"/thread/a1");
        }
        JSONArray comments=new JSONObject(body(reader)).getJSONArray("comments");
        check(comments.length()==2&&comments.getJSONObject(1).getInt("depth")==1,"live replies");
        check(comments.getJSONObject(1).getString("icon").endsWith("/icon/u/tester"),"reply avatar");
        check(app.requests.size()==2,"live duplicate calls");
        app.options.put("selftest",true);
        check(get(app,Media.HOST,"/feed/0").statusCode()==403,"offline mode");
        System.out.println("Local view, progressive feed, author icons and threaded comments verified.");
    }
    public static void main(String[] args)throws Exception{
        automatic();formats();pictures();live();
        System.out.println("OK, "+count+" assertions.");
    }
}
