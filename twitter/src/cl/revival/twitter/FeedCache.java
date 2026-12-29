package cl.revival.twitter;

import java.util.*;
import org.json.*;

/** Private bounded cache of previously received public posts, never credentials. */
final class FeedCache {
    static final String KEY="home-v3";
    static final long TTL=7L*24*60*60*1000;
    static final int LIMIT=400000;
    private static String cap(String s,int n){return s==null?"":s.substring(0,Math.min(n,s.length()));}
    static String encode(List<TweetItem> list,long saved)throws JSONException{
        JSONArray a=new JSONArray();int size=64;
        for(TweetItem t:PublicSource.unique(list)){
            if(a.length()>=120)break;
            JSONObject row=LegacyJson.obj("id",MediaUrls.statusId(t),"h",MediaUrls.handle(t),
              "name",cap(t.username,256),"text",cap(t.textPost,8192),"date",t.publishedAt,
              "relative",cap(t.relativeDatetime,128),"avatar",cap(t.avatarUrl,2048),"media",cap(t.mediaUrl,2048),
              "thumb",cap(t.thumbnailUrl,2048),"video",cap(t.videoUrl,2048),"type",cap(t.mediaType,32));
            int n=row.toString().length();
            if(size+n+2>LIMIT)break;
            size+=n+2;a.put(row);
        }
        return LegacyJson.obj("saved",saved,"posts",a).toString();
    }
    static List<TweetItem> decode(String raw,long now){
        ArrayList<TweetItem> out=new ArrayList<TweetItem>();
        if(raw==null||raw.length()>LIMIT+1024)return out;
        try{
            JSONObject root=new JSONObject(raw);long saved=root.optLong("saved",0);
            if(saved<=0||saved>now+60000||now-saved>TTL)return out;
            JSONArray a=root.optJSONArray("posts");if(a==null)return out;
            for(int i=0;i<Math.min(120,a.length());i++){
                JSONObject row=a.optJSONObject(i);if(row==null)continue;
                String h=PublicSocial.handle(row.optString("h","")),id=row.optString("id","");
                if(h.isEmpty()||!PublicSource.validId(id))continue;
                TweetItem t=new TweetItem();t.accountId=h;t.uniqueId=id;
                t.originalUrl="https://x.com/"+h+"/status/"+id;t.username=cap(row.optString("name",""),256);
                t.textPost=cap(row.optString("text",""),8192);t.publishedAt=row.optLong("date",0);
                t.relativeDatetime=cap(row.optString("relative",""),128);t.avatarUrl=cap(row.optString("avatar",""),2048);
                t.mediaUrl=cap(row.optString("media",""),2048);t.thumbnailUrl=cap(row.optString("thumb",""),2048);
                t.videoUrl=cap(row.optString("video",""),2048);t.mediaType=cap(row.optString("type",""),32);
                out.add(t);
            }
        }catch(Exception malformed){out.clear();}
        return PublicSource.unique(out);
    }
    private FeedCache(){}
}
