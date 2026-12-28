package cl.revival.twitter;

import java.text.SimpleDateFormat;
import java.util.*;
import java.util.regex.*;
import org.json.*;

/** Conversion to the v1 JSON read by the old app. IDs of posts are never fabricated. */
final class LegacyJson {
    static final String GUEST="pleguest";
    static final long GUEST_ID=8910000000000000000L;
    interface Names {
        long id(String handle);
        String avatar(String handle,String raw);
        String media(String raw,boolean video);
    }
    static String nz(String s){return s==null?"":s;}
    static String date(long ms){if(ms>0&&ms<100000000000L)ms*=1000;SimpleDateFormat f=new SimpleDateFormat("EEE MMM dd HH:mm:ss Z yyyy",Locale.US);f.setTimeZone(TimeZone.getTimeZone("GMT"));return f.format(new Date(Math.max(0,ms)));}
    static JSONObject obj(Object... fields)throws JSONException{
        JSONObject o=new JSONObject();for(int i=0;i<fields.length;i+=2)o.put((String)fields[i],fields[i+1]);return o;
    }
    static JSONObject user(String h,String name,String avatar,PublicSocial.Profile p,Names n)throws JSONException{
        long id=GUEST.equals(h)?GUEST_ID:n.id(h);
        String image=n.avatar(h,avatar);
        return obj("id",id,"id_str",Long.toString(id),"screen_name",h,"name",nz(name).length()==0?h:name,
            "profile_image_url",image,"profile_image_url_https",image,"description",p==null?"":nz(p.bio),
            "location",p==null?"":nz(p.location),"url",p==null||nz(p.website).length()==0?JSONObject.NULL:p.website,
            "followers_count",p==null?0:Math.max(0,p.followers),"friends_count",p==null?0:Math.max(0,p.following),
            "statuses_count",p==null?0:Math.max(0,p.posts),"favourites_count",0,"listed_count",0,
            "protected",p!=null&&p.locked,"verified",p!=null&&p.verified,"following",false,"follow_request_sent",false,
            "notifications",false,"geo_enabled",false,"default_profile",true,"default_profile_image",image.length()==0,
            "profile_background_color","FFFFFF","profile_text_color","333333","profile_link_color","0084B4",
            "profile_sidebar_fill_color","FFFFFF","profile_sidebar_border_color","FFFFFF","profile_use_background_image",false,
            "created_at",date(0),"lang","es","utc_offset",JSONObject.NULL,"time_zone",JSONObject.NULL,"is_translator",false);
    }
    static JSONObject guest(Names n)throws JSONException{
        PublicSocial.Profile p=new PublicSocial.Profile();p.bio="Lector público local de PLE. No es una cuenta de Twitter/X.";
        return user(GUEST,"Invitado local · PLE","",p,n);
    }
    static long snowflake(String id){try{return (Long.parseLong(id)>>>22)+1288834974657L;}catch(Exception e){return 0;}}
    static JSONObject tweet(TweetItem t,Names n,long replyTo)throws JSONException{
        String id=MediaUrls.statusId(t),h=MediaUrls.handle(t);
        if(!PublicSource.validId(id)||h.length()==0)throw new JSONException("Invalid tweet");
        String text=nz(t.textPost),image=n.media(MediaUrls.preview(t),false),video=n.media(MediaUrls.video(t),true);
        JSONArray urls=new JSONArray(),hashtags=new JSONArray(),mentions=new JSONArray(),media=new JSONArray();
        // Exact UTF-16 indices match Android's String spans.
        Matcher m=Pattern.compile("https?://[^\\s<>]+").matcher(text);
        while(m.find()&&urls.length()<20){String u=m.group();if(MediaUrls.valid(u))urls.put(obj("url",u,"expanded_url",u,"display_url",u.replaceFirst("^https?://",""),"indices",indices(m.start(),m.end())));}
        m=Pattern.compile("#([\\p{L}\\p{M}\\p{N}_]+)").matcher(text);
        while(m.find()&&hashtags.length()<24)hashtags.put(obj("text",m.group(1),"indices",indices(m.start(),m.end())));
        m=Pattern.compile("@([A-Za-z0-9_]{1,15})").matcher(text);
        while(m.find()&&mentions.length()<24){String handle=m.group(1);long uid=n.id(handle);mentions.put(obj("id",uid,"id_str",Long.toString(uid),"screen_name",handle,"name",handle,"indices",indices(m.start(),m.end())));}
        if(video.length()>0){
            int start=text.length();if(start>0){text+=" ";start++;}
            text+=video;
            urls.put(obj("url",video,"expanded_url",video,"display_url","Vídeo (MP4)","indices",indices(start,text.length())));
        }
        if(image.length()>0){
            String publicUrl=nz(t.originalUrl);if(!MediaUrls.valid(publicUrl))publicUrl="https://x.com/"+h+"/status/"+id;
            int start=text.length();if(start>0){text+=" ";start++;}
            text+=publicUrl;
            JSONObject size=obj("w",480,"h",320,"resize","fit");
            JSONObject sizes=obj("thumb",obj("w",150,"h",150,"resize","crop"),"small",size,"medium",size,"large",size);
            JSONObject a=obj("id",Long.parseLong(id),"id_str",id,"type","photo","media_url",image,"media_url_https",image,
                "url",publicUrl,"display_url","pic.twitter.com","expanded_url",publicUrl,"indices",indices(start,text.length()),"sizes",sizes);
            media.put(a);
        }
        JSONObject e=obj("hashtags",hashtags,"urls",urls,"user_mentions",mentions,"media",media);
        JSONObject u=user(h,t.username,t.avatarUrl,null,n);
        return obj("id",Long.parseLong(id),"id_str",id,"created_at",date(t.publishedAt>0?t.publishedAt:snowflake(id)),
            "text",text,"full_text",text,"source","<a href=\"https://twitter.com\">Twitter</a>","truncated",false,"user",u,
            "entities",e,"extended_entities",obj("media",media),"retweet_count",0,"favorite_count",0,"favorited",false,"retweeted",false,
            "in_reply_to_status_id",replyTo>0?Long.valueOf(replyTo):JSONObject.NULL,"in_reply_to_status_id_str",replyTo>0?Long.toString(replyTo):JSONObject.NULL,
            "in_reply_to_user_id",JSONObject.NULL,"in_reply_to_screen_name",JSONObject.NULL,"geo",JSONObject.NULL,"coordinates",JSONObject.NULL,"place",JSONObject.NULL,
            "contributors",JSONObject.NULL,"possibly_sensitive",false);
    }
    static JSONArray indices(int a,int b){return new JSONArray().put(a).put(b);}
    static JSONObject search(JSONArray statuses)throws JSONException{return obj("statuses",statuses,"results",statuses,"stories",new JSONArray(),"related_queries",new JSONArray(),"spelling_corrections",new JSONArray(),"search_metadata",obj("count",statuses.length()));}
    static JSONArray related(JSONArray replies)throws JSONException{
        JSONArray value=new JSONArray();for(int i=0;i<replies.length();i++)value.put(obj("kind","Tweet","value",replies.getJSONObject(i)));
        return new JSONArray().put(obj("groupName","Conversation","results",value));
    }
}
