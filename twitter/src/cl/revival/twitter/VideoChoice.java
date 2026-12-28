package cl.revival.twitter;
import java.util.Locale;

/** Pick decodable, modest H.264 MP4 variants for low-memory Android 2/4 phones. */
final class VideoChoice {
    private String best="";
    private long bestScore=Long.MAX_VALUE;
    void consider(String raw,String container,String codec,long bitrate,int width,int height){
        String url=MediaUrls.resolve(raw,"");
        if(url.length()==0||MediaUrls.isVideoThumbnail(url))return;
        String format=container==null?"":container.toLowerCase(Locale.US),c=codec==null?"":codec.toLowerCase(Locale.US);
        boolean mp4=format.contains("mp4")||url.toLowerCase(Locale.US).matches(".*\\.mp4([?#].*)?");
        if(!mp4||(!c.isEmpty()&&!c.contains("h264")&&!c.contains("avc")))return;
        long pixels=width>0&&height>0?(long)width*height:300000;
        // Prefer an explicit H.264, known small rendition. Retain unknown MP4 only if no better variant exists.
        long score=pixels*4+(bitrate>0?Math.min(bitrate,100000000):2000000);
        if(c.isEmpty())score+=10000000;
        if(width>854||height>854)score+=50000000;
        if(score<bestScore){best=url;bestScore=score;}
    }
    String url(){return best;}
}
