package cl.revival.twitter;
import java.net.URL;
import java.util.Locale;

/** Resolve only actual HTTP(S) URLs supplied by the feed, including relative paths. */
public final class MediaUrls {
    public static String resolve(String value,String base){
        if(value==null)return "";
        String s=value.trim().replace("&amp;","&").replace(" ","%20");
        if(s.length()==0||s.equalsIgnoreCase("null"))return "";
        try{
            URL u;
            if(s.startsWith("//"))u=new URL("https:"+s);
            else if(base!=null&&base.length()>0)u=new URL(new URL(base),s);
            else u=new URL(s);
            String p=u.getProtocol().toLowerCase(Locale.US);
            if(!("https".equals(p)||"http".equals(p))||u.getHost().length()==0||u.getUserInfo()!=null)return "";
            return u.toExternalForm();
        }catch(Exception e){return "";}
    }
    public static boolean valid(String url){return resolve(url,"").length()>0;}
    public static String host(String url){
        try{return new URL(url).getHost();}catch(Exception e){return "";}
    }
    // Linka labels video thumbnails as images when its video resolver fails.
    public static boolean isVideoThumbnail(String url){
        if(!valid(url)||isVideoUrl(url)||"video.twimg.com".equalsIgnoreCase(host(url)))return false;
        String v=url.toLowerCase(Locale.US);
        try{v=java.net.URLDecoder.decode(v,"UTF-8");}catch(Exception ignored){}
        // ext_tw_video and amplify_video also occur in real MP4 URLs.
        return v.contains("video_thumb")||v.contains("tweet_video_thumb")||
            (v.matches(".*\\.(jpg|jpeg|png|webp)([?#].*)?")&&(v.contains("ext_tw_video")||v.contains("amplify_video")));
    }
    public static boolean unavatar(String url){return "unavatar.io".equalsIgnoreCase(host(url));}
    public static String avatarImage(String url,int size){
        // Restore the image conversion pipeline already used by the supplied RetroBird.
        // Only the public avatar URL is sent, never cookies, credentials or other feed data.
        if(!unavatar(url))return url;
        try{return "https://wsrv.nl/?url="+java.net.URLEncoder.encode(url,"UTF-8")+"&w="+size+"&h="+size+"&fit=cover&q=80&output=jpg";}catch(Exception e){return url;}
    }
    public static String handle(TweetItem t){
        if(t==null||t.accountId==null)return "";
        String h=t.accountId.replaceFirst("^@","");
        return h.matches("[A-Za-z0-9_]{1,15}")?h:"";
    }
    public static String publicStatusId(TweetItem t){
        if(t==null||!valid(t.originalUrl))return "";
        java.util.regex.Matcher m=java.util.regex.Pattern.compile("/([A-Za-z0-9_]{1,15})/status(?:es)?/([0-9]{1,20})(?:[/?#]|$)").matcher(t.originalUrl);
        if(!m.find()||!m.group(1).equalsIgnoreCase(handle(t)))return "";
        return m.group(2);
    }
    public static String statusId(TweetItem t){
        String u=t.originalUrl==null?"":t.originalUrl;
        java.util.regex.Matcher m=java.util.regex.Pattern.compile("/status(?:es)?/([0-9]{1,20})(?:[/?#]|$)").matcher(u);
        if(m.find())return m.group(1);
        return t.uniqueId!=null&&t.uniqueId.matches("[0-9]{1,20}")?t.uniqueId:"";
    }
    public static boolean isVideoUrl(String url){
        return valid(url)&&url.toLowerCase(Locale.US).matches(".*\\.(mp4|m4v|3gp|m3u8|webm)([?#].*)?");
    }
    public static String video(TweetItem t){
        if(valid(t.videoUrl)&&!isVideoThumbnail(t.videoUrl)&&!t.videoUrl.toLowerCase(Locale.US).matches(".*\\.(jpg|jpeg|png|webp|gif)([?#].*)?"))return t.videoUrl;
        return isVideoUrl(t.mediaUrl)?t.mediaUrl:"";
    }
    public static boolean isVideo(TweetItem t){
        String type=t.mediaType==null?"":t.mediaType.toLowerCase(Locale.US);
        return video(t).length()>0||isVideoThumbnail(t.mediaUrl)||isVideoThumbnail(t.thumbnailUrl)||type.contains("video")||type.contains("animated_gif")||type.contains("gifv");
    }
    public static String preview(TweetItem t){
        if(valid(t.thumbnailUrl))return t.thumbnailUrl;
        String type=t.mediaType==null?"":t.mediaType.toLowerCase(Locale.US);
        String url=t.mediaUrl==null?"":t.mediaUrl;
        String lower=url.toLowerCase(Locale.US);
        if(isVideo(t))return valid(url)&&!url.equals(video(t))&&!isVideoUrl(url)&&(isVideoThumbnail(url)||video(t).length()>0)?url:"";
        return valid(url)?url:"";
    }
}
