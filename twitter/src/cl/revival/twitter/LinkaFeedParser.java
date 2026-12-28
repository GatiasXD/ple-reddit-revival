package cl.revival.twitter;

import org.json.JSONArray;
import org.json.JSONObject;
import org.json.JSONTokener;

import java.util.ArrayList;
import java.util.List;

public class LinkaFeedParser {

    public static List<TweetItem> parse(String rawJson) {return parse(rawJson,"");}
    public static List<TweetItem> parse(String rawJson,String base) {
        List<TweetItem> result = new ArrayList<TweetItem>();
        if (rawJson == null) return result;

        String trimmed = rawJson.trim();
        if (trimmed.length() == 0) return result;

        try {
            Object root = new JSONTokener(trimmed).nextValue();
            JSONArray array = null;

            if (root instanceof JSONArray) {
                array = (JSONArray) root;
            } else if (root instanceof JSONObject) {
                JSONObject obj = (JSONObject) root;
                if (obj.has("posts")) array = obj.optJSONArray("posts");
                else if (obj.has("data")) array = obj.optJSONArray("data");
                else if (obj.has("items")) array = obj.optJSONArray("items");
                else {
                    TweetItem single = parseObject(obj,base);
                    if (single != null) result.add(single);
                    return result;
                }
            }

            if (array == null) return result;

            for (int i = 0; i < Math.min(array.length(), 80); i++) {
                JSONObject obj = array.optJSONObject(i);
                if (obj != null) {
                    TweetItem item = parseObject(obj,base);
                    if (item != null) result.add(item);
                }
            }
        } catch (Exception ignored) {
        }

        return result;
    }

    private static String field(JSONObject obj,String... names){
        if(obj==null)return "";
        for(String name:names){String v=obj.optString(name,"");if(v.length()>0&&!"null".equalsIgnoreCase(v))return v;}
        return "";
    }
    private static String videoVariant(JSONObject media,String base){
        if(media==null)return "";
        String direct=MediaUrls.resolve(field(media,"video_url","playback_url","mp4_url"),base);
        if(direct.length()>0)return direct;
        JSONArray variants=media.optJSONArray("variants");
        JSONObject info=media.optJSONObject("video_info");if(variants==null&&info!=null)variants=info.optJSONArray("variants");
        String best="",other="";long bitrate=Long.MAX_VALUE;
        if(variants!=null)for(int i=0;i<Math.min(variants.length(),20);i++){
            JSONObject v=variants.optJSONObject(i);if(v==null)continue;
            String url=MediaUrls.resolve(field(v,"url","src","video_url"),base),type=field(v,"content_type","type");
            if(url.length()==0)continue;
            if(type.contains("mp4")||url.toLowerCase(java.util.Locale.US).matches(".*\\.mp4([?#].*)?")){
                long rate=v.optLong("bitrate",Long.MAX_VALUE-1);if(rate<bitrate){best=url;bitrate=rate;}
            }else if(other.length()==0&&(MediaUrls.isVideoUrl(url)||type.contains("mpegurl")))other=url;
        }
        return best.length()>0?best:other;
    }
    private static TweetItem parseObject(JSONObject obj,String base) {
        TweetItem item = new TweetItem();
        item.publishedAt = obj.optLong("published_at", 0);
        item.uniqueId = obj.optString("unique_id", "");
        item.accountId = obj.optString("account_id", "twitter_user");
        item.username = obj.optString("username", "@" + item.accountId);
        item.textPost = field(obj,"full_text","text_post","text","tweet_text");
        item.relativeDatetime = obj.optString("relative_datetime", obj.optString("datetime", ""));
        item.avatarUrl = MediaUrls.resolve(field(obj,"avatar_url","avatar","profile_image_url_https","profile_image_url"),base);
        JSONObject author=obj.optJSONObject("user");if(author==null)author=obj.optJSONObject("author");
        if(item.avatarUrl.length()==0)item.avatarUrl=MediaUrls.resolve(field(author,"avatar_url","avatar","profile_image_url_https","profile_image_url"),base);
        item.originalUrl = field(obj,"original_url","url","tweet_url","link");
        JSONObject media = obj.optJSONObject("media");
        JSONArray mediaList=obj.optJSONArray("media");
        if(mediaList==null)mediaList=obj.optJSONArray("media_list");
        if(mediaList==null)mediaList=obj.optJSONArray("media_attachments");
        if(media==null&&mediaList!=null&&mediaList.length()>0)media=mediaList.optJSONObject(0);
        if(media!=null){
            item.mediaUrl=MediaUrls.resolve(field(media,"media_url","url","media_url_https","image_url"),base);
            item.mediaType=field(media,"media_type","type");
            item.thumbnailUrl=MediaUrls.resolve(field(media,"thumbnail_url","thumbnail","preview_url","preview_image_url"),base);
        }else{
            item.mediaUrl=MediaUrls.resolve(field(obj,"media_url","image_url"),base);
            item.mediaType=field(obj,"media_type");
            item.thumbnailUrl=MediaUrls.resolve(field(obj,"thumbnail_url","thumbnail","preview_url"),base);
        }
        item.videoUrl=videoVariant(media,base);
        if(item.videoUrl.length()==0)item.videoUrl=videoVariant(obj,base);
        // Linka supplies the complete attachment list separately from its first attachment.
        if(mediaList!=null)for(int j=0;j<Math.min(mediaList.length(),20);j++){
            JSONObject attachment=mediaList.optJSONObject(j);if(attachment==null)continue;
            String type=field(attachment,"media_type","type").toLowerCase(java.util.Locale.US);
            String url=MediaUrls.resolve(field(attachment,"media_url","url","media_url_https","image_url"),base);
            String v=videoVariant(attachment,base);
            if(v.length()==0&&(MediaUrls.isVideoUrl(url)||((type.equals("video")||type.equals("gif"))&&!MediaUrls.isVideoThumbnail(url)&&!url.matches("(?i).*\\.(jpg|jpeg|png|webp|gif)([?#].*)?"))))v=url;
            if(v.length()>0&&item.videoUrl.length()==0){
                item.videoUrl=v;String thumb=MediaUrls.resolve(field(attachment,"thumbnail_url","thumbnail","preview_url"),base);
                if(thumb.length()>0)item.thumbnailUrl=thumb;
                break;
            }
            if(MediaUrls.isVideoThumbnail(url)&&item.videoUrl.length()==0){item.thumbnailUrl=url;item.mediaType="video";}
        }
        if(item.videoUrl.length()==0&&MediaUrls.isVideoUrl(item.mediaUrl))item.videoUrl=item.mediaUrl;
        if(item.videoUrl.length()==0&&item.mediaType.toLowerCase(java.util.Locale.US).contains("video")&&MediaUrls.valid(item.mediaUrl)&&!MediaUrls.isVideoThumbnail(item.mediaUrl)&&!item.mediaUrl.toLowerCase(java.util.Locale.US).matches(".*\\.(jpeg|jpg|png|webp|gif)([?#].*)?"))item.videoUrl=item.mediaUrl;
        if(item.videoUrl.length()>0||MediaUrls.isVideoThumbnail(item.mediaUrl)||MediaUrls.isVideoThumbnail(item.thumbnailUrl))item.mediaType="video";
        if(item.mediaType.length()==0)item.mediaType="image";
        if (item.textPost.length() == 0 && item.mediaUrl.length() == 0 && item.thumbnailUrl.length() == 0 && item.videoUrl.length()==0) {
            return null;
        }
        return item;
    }
}

