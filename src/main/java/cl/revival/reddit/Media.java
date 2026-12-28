package cl.revival.reddit;

import java.net.URI;
import java.util.Locale;
import org.json.JSONArray;
import org.json.JSONObject;

/** Keep only the media metadata the 2.x app and the light reader can use. */
final class Media {
    static final String HOST="reddit-revival.invalid";
    static final String BASE="https://"+HOST;
    private Media(){}

    static String safe(String value,boolean video){
        if(value==null||value.length()>2048)return "";
        String url=value.trim().replace("&amp;","&");
        try{
            URI u=new URI(url);
            String h=u.getHost();
            if(h==null||!"https".equalsIgnoreCase(u.getScheme())||u.getUserInfo()!=null||
                    u.getPort()!=-1||u.getRawFragment()!=null||u.getRawPath().length()<2)return "";
            h=h.toLowerCase(Locale.US);
            String path=u.getRawPath().toLowerCase(Locale.US);
            boolean clip=path.endsWith(".mp4")||path.endsWith(".m3u8")||path.endsWith(".mpd")||
                ("preview.redd.it".equals(h)&&url.contains("format=mp4"));
            if(video){
                if(("v.redd.it".equals(h)||"preview.redd.it".equals(h)||"i.redd.it".equals(h)||
                     "external-preview.redd.it".equals(h)) && clip)return url;
                return "";
            }
            if(clip)return "";
            if("preview.redd.it".equals(h)||"i.redd.it".equals(h)||"external-preview.redd.it".equals(h)||
               "a.thumbs.redditmedia.com".equals(h)||"b.thumbs.redditmedia.com".equals(h)||
               "i.redditmedia.com".equals(h)||"i.reddituploads.com".equals(h)||
               "styles.redditmedia.com".equals(h)||"styles.reddit.com".equals(h)||"www.redditstatic.com".equals(h))return url;
        }catch(Exception invalid){return "";}
        return "";
    }
    static String image(String url){return safe(url,false);}
    private static String pick(JSONObject obj,String... keys){
        if(obj!=null)for(String key:keys){
            String url=image(obj.optString(key,""));
            if(!url.isEmpty())return url;
        }
        return "";
    }
    static String icon(boolean user,String name){
        if(name==null||!name.matches(user?"[A-Za-z0-9_-]{1,32}":"[A-Za-z0-9_]{1,32}"))return "";
        return BASE+"/icon/"+(user?"u/":"r/")+name;
    }
    static String profileIcon(JSONObject data,boolean user){
        String url=pick(data,user?"icon_img":"community_icon",user?"snoovatar_img":"icon_img","profile_img");
        if(user&&url.isEmpty()&&data!=null)url=pick(data.optJSONObject("subreddit"),"icon_img","community_icon");
        return url;
    }
    static void copyIcons(JSONObject row,JSONObject raw)throws Exception{
        String user=pick(raw,"author_icon_img","author_icon","author_icon_url","author_avatar","profile_img");
        if(user.isEmpty())user=profileIcon(raw.optJSONObject("author_detail"),true);
        String sub=pick(raw,"subreddit_icon_img","subreddit_icon","community_icon");
        if(sub.isEmpty())sub=profileIcon(raw.optJSONObject("sr_detail"),false);
        if(sub.isEmpty())sub=profileIcon(raw.optJSONObject("subreddit_detail"),false);
        if(!user.isEmpty())row.put("author_icon_img",user);
        if(!sub.isEmpty())row.put("subreddit_icon",sub);
    }
    static void decorate(JSONObject row,boolean post)throws Exception{
        String author=pick(row,"author_icon_img","author_icon");
        if(author.isEmpty())author=icon(true,row.optString("author",""));
        if(!author.isEmpty())row.put("author_icon_img",author).put("author_icon",author).put("author_icon_url",author);
        String sub=row.optString("subreddit","");
        if(!RedditRevival.validSub(sub))return;
        String logo=pick(row,"subreddit_icon","community_icon");
        if(logo.isEmpty())logo=icon(false,sub);
        row.put("subreddit_icon",logo).put("subreddit_icon_img",logo);
        if(post){
            JSONObject detail=Models.community(sub,0,"").getJSONObject("data");
            detail.put("community_icon",logo).put("icon_img",logo);
            String name=row.optString("subreddit_id","");
            if(name.startsWith("t5_"))detail.put("name",name).put("id",name.substring(3));
            row.put("sr_detail",detail);
        }
    }
    private static JSONObject imageSize(JSONObject raw)throws Exception{
        if(raw==null)return null;
        String url=pick(raw,"url","u","gif");
        int width=raw.optInt("width",raw.optInt("x")),height=raw.optInt("height",raw.optInt("y"));
        if(url.isEmpty()||width<=0||height<=0||width>65535||height>65535)return null;
        return new JSONObject().put("url",url).put("width",width).put("height",height);
    }
    private static JSONObject first(JSONObject raw,String key){
        JSONArray array=raw==null?null:raw.optJSONArray(key);
        return array==null?null:array.optJSONObject(0);
    }
    private static JSONObject capturePreview(JSONObject source,JSONArray sizes,String id)throws Exception{
        JSONObject main=imageSize(source);
        if(main==null)return null;
        JSONArray small=new JSONArray();
        if(sizes!=null)for(int i=0;i<sizes.length()&&small.length()<4;i++){
            JSONObject size=imageSize(sizes.optJSONObject(i));
            if(size!=null&&size.optInt("width")<=720)small.put(size);
        }
        return new JSONObject().put("source",main).put("resolutions",small)
                .put("id",Models.clip(id,100)).put("variants",new JSONObject());
    }
    private static JSONObject videoInfo(JSONObject obj)throws Exception{
        if(obj==null)return null;
        JSONObject video=new JSONObject();
        for(String key:new String[]{"fallback_url","hls_url","dash_url","scrubber_media_url"}){
            String value=safe(obj.optString(key,""),true);
            if(!value.isEmpty())video.put(key,value);
        }
        if(video.length()==0)return null;
        for(String key:new String[]{"width","height","bitrate_kbps","duration"})
            video.put(key,Math.max(0,obj.optInt(key)));
        video.put("is_gif",obj.optBoolean("is_gif")).put("has_audio",obj.optBoolean("has_audio"))
             .put("transcoding_status","completed");
        return video;
    }
    private static JSONObject fromMedia(JSONObject raw,String key)throws Exception{
        JSONObject container=raw.optJSONObject(key);
        return container==null?null:videoInfo(container.optJSONObject("reddit_video"));
    }
    static String playback(JSONObject row){
        JSONObject container=row.optJSONObject("secure_media");
        JSONObject video=container==null?null:container.optJSONObject("reddit_video");
        if(video==null)return "";
        for(String key:new String[]{"fallback_url","hls_url"}){
            String src=safe(video.optString(key),true);
            if(!src.isEmpty())return src;
        }
        return "";
    }
    static String poster(JSONObject row){
        JSONObject preview=first(row.optJSONObject("preview"),"images");
        if(preview!=null){
            JSONArray versions=preview.optJSONArray("resolutions");
            String best="";int delta=Integer.MAX_VALUE;
            if(versions!=null)for(int i=0;i<versions.length();i++){
                JSONObject frame=versions.optJSONObject(i);
                if(frame==null)continue;
                String src=pick(frame,"url");
                int distance=Math.abs(frame.optInt("width")-360);
                if(!src.isEmpty()&&distance<delta){delta=distance;best=src;}
            }
            if(!best.isEmpty())return best;
            JSONObject full=preview.optJSONObject("source");
            if(full!=null&&full.optInt("width")>1200&&!pick(row,"thumbnail").isEmpty())return pick(row,"thumbnail");
            best=pick(preview.optJSONObject("source"),"url");
            if(!best.isEmpty())return best;
        }
        return pick(row,"thumbnail","url");
    }
    static void copy(JSONObject out,JSONObject raw)throws Exception{
        copyIcons(out,raw);
        String id=raw.optString("id","");
        String original=pick(raw,"url_overridden_by_dest","url");
        String thumb=pick(raw,"thumbnail");
        JSONObject preview=raw.optJSONObject("preview"), top=first(preview,"images"), image=null;
        if(top!=null)image=capturePreview(top.optJSONObject("source"),top.optJSONArray("resolutions"),top.optString("id",id));
        JSONObject gallery=first(raw.optJSONObject("gallery_data"),"items"),meta=raw.optJSONObject("media_metadata");
        if(gallery!=null&&meta!=null){
            JSONObject asset=meta.optJSONObject(gallery.optString("media_id",""));
            if(asset!=null){
                JSONObject frame=capturePreview(asset.optJSONObject("s"),asset.optJSONArray("p"),id);
                if(frame!=null){image=frame;original=frame.getJSONObject("source").getString("url");}
                else if(original.isEmpty())original=pick(asset.optJSONObject("s"),"u","gif");
            }
        }
        JSONObject video=fromMedia(raw,"secure_media");
        if(video==null)video=fromMedia(raw,"media");
        if(video==null&&preview!=null)video=videoInfo(preview.optJSONObject("reddit_video_preview"));
        if(video==null&&top!=null){
            JSONObject variants=top.optJSONObject("variants");
            JSONObject mp4=variants==null?null:variants.optJSONObject("mp4");
            JSONObject clip=mp4==null?null:mp4.optJSONObject("source");
            if(clip!=null)video=videoInfo(new JSONObject().put("fallback_url",clip.optString("url"))
                .put("width",clip.optInt("width")).put("height",clip.optInt("height")).put("is_gif",true));
        }
        if(video==null){
            String direct=safe(raw.optString("url_overridden_by_dest",raw.optString("url")),true);
            if(!direct.isEmpty())video=videoInfo(new JSONObject().put("fallback_url",direct));
        }
        if(video!=null){
            JSONObject wrapper=new JSONObject().put("reddit_video",video);
            out.put("media",wrapper).put("secure_media",wrapper).put("is_video",true)
               .put("is_self",false).put("post_hint","hosted:video");
            String play=playback(out);
            if(!play.isEmpty()){
                out.put("domain",new URI(play).getHost());
                if(!out.has("url")||out.optString("url").startsWith("https://www.reddit.com/"))out.put("url",play);
            }
        }else if(!original.isEmpty()){
            out.put("url",original).put("is_self",false).put("post_hint","image");
        }
        if(image!=null){
            out.put("preview",new JSONObject().put("enabled",true).put("images",new JSONArray().put(image)));
            JSONArray sizes=image.getJSONArray("resolutions");
            if(thumb.isEmpty()&&sizes.length()>0)thumb=sizes.getJSONObject(0).getString("url");
            if(original.isEmpty() && video==null && "image".equals(raw.optString("post_hint"))){
                out.put("url",image.getJSONObject("source").getString("url")).put("is_self",false).put("post_hint","image");
            }
        }
        if(thumb.isEmpty())thumb=poster(out);
        if(!thumb.isEmpty()){
            out.put("thumbnail",thumb);
            for(String key:new String[]{"thumbnail_width","thumbnail_height"}){
                int n=raw.optInt(key);
                if(n>0&&n<=4096)out.put(key,n);
            }
        }else if(!out.optString("thumbnail","").matches("self|default|spoiler|nsfw|"))out.remove("thumbnail");
    }
}
