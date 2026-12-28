package cl.revival.twitter;

import org.json.*;
import java.io.IOException;
import java.util.*;
import java.net.URLEncoder;

/** Documented public FxTwitter V2 profile and conversation surfaces.
 * No login, cookies, account actions, private data, or unofficial credentials. */
final class PublicSocial {
    private static final String BASE="https://api.fxtwitter.com/2";
    static final int PAGE_SIZE=15;
    static class Profile {
        String handle="",name="",avatar="",bio="",location="",website="",id="";
        long posts=-1,followers=-1,following=-1;
        boolean verified,locked;
    }
    static class Page {
        final List<TweetItem> items=new ArrayList<TweetItem>();
        String cursor="";
        Profile profile;
    }
    static String str(JSONObject o,String... names){
        if(o!=null)for(String name:names){String v=o.optString(name,"");if(v.length()>0&&!"null".equalsIgnoreCase(v))return v;}
        return "";
    }
    static String handle(String value){String h=value==null?"":value.replaceFirst("^@","");return h.matches("[A-Za-z0-9_]{1,15}")?h:"";}
    static String id(String v){return v!=null&&v.matches("[0-9]{1,20}")?v:"";}
    static String cURL(String raw){String url=MediaUrls.resolve(raw,"");return url.startsWith("https://")&&("pbs.twimg.com".equalsIgnoreCase(MediaUrls.host(url))||"video.twimg.com".equalsIgnoreCase(MediaUrls.host(url)))?url:"";}
    static JSONObject response(String raw)throws Exception{
        JSONObject root=new JSONObject(raw);
        int code=root.optInt("code",200);
        if(code!=200)throw new IOException("Public metadata unavailable ("+code+")");
        return root;
    }
    static Profile profile(JSONObject o,String expected)throws IOException{
        if(o==null)throw new IOException("Perfil ausente");
        Profile p=new Profile();p.handle=handle(str(o,"screen_name","username"));
        if(p.handle.length()==0||!p.handle.equalsIgnoreCase(expected))throw new IOException("Perfil no coincide");
        p.id=id(str(o,"id","id_str"));p.name=str(o,"name");if(p.name.length()==0)p.name="@"+p.handle;
        p.avatar=cURL(str(o,"avatar_url"));p.bio=str(o,"description");p.location=str(o,"location");
        JSONObject site=o.optJSONObject("website");p.website=MediaUrls.resolve(str(site,"url"),"");
        p.posts=o.optLong("statuses",-1);p.followers=o.optLong("followers",-1);p.following=o.optLong("following",-1);
        JSONObject verify=o.optJSONObject("verification");p.verified=verify!=null&&verify.optBoolean("verified",false);
        p.locked=o.optBoolean("protected",false);
        return p;
    }
    static TweetItem status(JSONObject o){
        if(o==null||!"status".equals(str(o,"type")))return null;
        JSONObject a=o.optJSONObject("author");
        if(a==null||a.optBoolean("protected",false))return null;
        String h=handle(str(a,"screen_name")),i=id(str(o,"id"));
        if(h.length()==0||i.length()==0)return null;
        TweetItem t=new TweetItem();t.accountId=h;t.username=str(a,"name");if(t.username.length()==0)t.username="@"+h;
        t.uniqueId=i;t.originalUrl="https://x.com/"+h+"/status/"+i;
        t.textPost=str(o,"text");t.relativeDatetime=str(o,"created_at");t.publishedAt=o.optLong("created_timestamp",0);
        if(t.publishedAt>0&&t.publishedAt<100000000000L)t.publishedAt*=1000;
        t.avatarUrl=cURL(str(a,"avatar_url"));
        t.mediaType="image";t.mediaUrl="";t.thumbnailUrl="";t.videoUrl="";
        JSONObject media=o.optJSONObject("media");
        if(media!=null){
            JSONArray photos=media.optJSONArray("photos");if(photos!=null&&photos.length()>0)t.mediaUrl=cURL(str(photos.optJSONObject(0),"url"));
            JSONArray videos=media.optJSONArray("videos");
            if(videos!=null&&videos.length()>0){
                JSONObject v=videos.optJSONObject(0);
                if(v!=null){
                    t.mediaType="video";t.thumbnailUrl=cURL(str(v,"thumbnail_url"));
                    VideoChoice choice=new VideoChoice();
                    JSONArray formats=v.optJSONArray("formats");
                    if(formats!=null)for(int j=0;j<Math.min(24,formats.length());j++){
                        JSONObject f=formats.optJSONObject(j);if(f!=null)choice.consider(cURL(str(f,"url")),str(f,"container","content_type"),str(f,"codec"),f.optLong("bitrate",0),f.optInt("width",0),f.optInt("height",0));
                    }
                    choice.consider(cURL(str(v,"url")),str(v,"format","content_type"),str(v,"codec"),v.optLong("bitrate",0),v.optInt("width",0),v.optInt("height",0));
                    t.videoUrl=choice.url();
                }
            }
        }
        return t.textPost.length()>0||t.mediaUrl.length()>0||t.thumbnailUrl.length()>0||t.videoUrl.length()>0?t:null;
    }
    static String cursor(JSONObject root){
        JSONObject c=root.optJSONObject("cursor");String s=str(c,"bottom");
        return s.length()<=4096?s:"";
    }
    static Page timeline(String raw,String wanted)throws Exception{
        JSONObject root=response(raw);JSONArray rows=root.optJSONArray("results");
        if(rows==null)throw new IOException("Timeline no disponible");
        Page page=new Page();page.cursor=cursor(root);
        Set<String> seen=new HashSet<String>();
        for(int j=0;j<Math.min(rows.length(),60);j++){
            JSONObject o=rows.optJSONObject(j);TweetItem t=status(o);if(t==null)continue;
            // Show only the selected author, not unrelated RTs or context tweets.
            if(!wanted.equalsIgnoreCase(t.accountId)||!seen.add(t.uniqueId))continue;
            if(page.profile==null)try{page.profile=profile(o.optJSONObject("author"),wanted);}catch(IOException ignored){}
            page.items.add(t);
        }
        return page;
    }
    static void collectReplies(JSONArray rows,Page page,Set<String> seen,int depth){
        if(rows==null||depth>3)return;
        for(int j=0;j<Math.min(rows.length(),80)&&page.items.size()<80;j++){
            Object x=rows.opt(j);
            if(x instanceof JSONArray){collectReplies((JSONArray)x,page,seen,depth+1);continue;}
            if(!(x instanceof JSONObject))continue;
            JSONObject o=(JSONObject)x;
            TweetItem t=status(o);
            if(t!=null){if(seen.add(t.uniqueId))page.items.add(t);}
            else if("thread".equals(str(o,"type"))){collectReplies(o.optJSONArray("statuses"),page,seen,depth+1);collectReplies(o.optJSONArray("thread"),page,seen,depth+1);}
        }
    }
    static Page conversation(String raw,String wanted)throws Exception{
        return conversation(raw,wanted,false);
    }
    static Page conversation(String raw,String wanted,boolean continuation)throws Exception{
        JSONObject root=response(raw);JSONObject main=root.optJSONObject("status");
        // Cursor pages may contain the next replies but no focal status (FxEmbed #2552).
        // The first page must identify the post; a mismatched status is never accepted.
        boolean hasExpected=main!=null&&wanted.equals(str(main,"id"));
        if(!hasExpected&&!(continuation&&root.isNull("status")))throw new IOException("Conversación no coincide");
        JSONArray rows=root.optJSONArray("replies");if(rows==null)throw new IOException("Respuestas no disponibles");
        Page page=new Page();page.cursor=cursor(root);Set<String> seen=new HashSet<String>();seen.add(wanted);
        // Ancestors are in 'thread'; never mislabel them as replies.
        JSONArray ancestors=root.optJSONArray("thread");
        if(ancestors!=null)for(int i=0;i<Math.min(ancestors.length(),80);i++){JSONObject o=ancestors.optJSONObject(i);if(o!=null)seen.add(str(o,"id"));}
        collectReplies(rows,page,seen,0);return page;
    }

}
