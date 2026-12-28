package cl.revival.twitter;

import java.io.*;
import java.net.URL;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.regex.*;
import javax.xml.parsers.SAXParserFactory;
import org.xml.sax.*;
import org.xml.sax.helpers.DefaultHandler;

public final class RssFeedParser {
    private static final Pattern STATUS=Pattern.compile("/([A-Za-z0-9_]{1,15})/status(?:es)?/([0-9]+)");
    private static final Pattern IMAGE=Pattern.compile("(?is)<img\\b[^>]*?\\bsrc\\s*=\\s*[\"']([^\"']+)[\"']");
    private static final Pattern VIDEO=Pattern.compile("(?is)<(?:video|source)\\b[^>]*?\\bsrc\\s*=\\s*[\"']([^\"']+)[\"']");
    private static final Pattern POSTER=Pattern.compile("(?is)<video\\b[^>]*?\\bposter\\s*=\\s*[\"']([^\"']+)[\"']");
    public static List<TweetItem> parse(String xml,final String base,final String handle)throws Exception{
        if(xml==null||xml.length()==0) return new ArrayList<TweetItem>();
        String lower=xml.toLowerCase(Locale.US);
        if(lower.contains("<!doctype")||lower.contains("<!entity")) throw new IOException("XML inseguro");
        final ArrayList<TweetItem> result=new ArrayList<TweetItem>();
        SAXParserFactory f=SAXParserFactory.newInstance();
        f.setNamespaceAware(true);
        try{f.setFeature("http://xml.org/sax/features/external-general-entities",false);}catch(Exception ignored){}
        try{f.setFeature("http://xml.org/sax/features/external-parameter-entities",false);}catch(Exception ignored){}
        f.newSAXParser().parse(new InputSource(new StringReader(xml)),new DefaultHandler(){
            Map<String,String> fields=null;
            String current=null;
            StringBuilder value;
            String enclosure;
            int depth=0,itemDepth=0,channelImageDepth=0;
            String channelAvatar="";
            StringBuilder imageUrl=null;
            String thumbnail="",video="";
            public void startElement(String uri,String local,String q,Attributes a){
                depth++;
                String name=local.length()>0?local:q;
                if(fields==null&&"image".equals(name)){channelImageDepth=depth;String href=a.getValue("href");if(href!=null)channelAvatar=MediaUrls.resolve(href,base);}
                if(fields==null&&channelImageDepth>0&&depth==channelImageDepth+1&&"url".equals(name))imageUrl=new StringBuilder();
                if("item".equals(name)||"entry".equals(name)){fields=new HashMap<String,String>();itemDepth=depth; enclosure=null;thumbnail="";video="";}
                if(fields!=null&&"thumbnail".equals(name)&&a.getValue("url")!=null)thumbnail=MediaUrls.resolve(a.getValue("url"),base);
                if(fields!=null&&("enclosure".equals(name)||"content".equals(name))&&a.getValue("url")!=null){
                    String type=a.getValue("type"),medium=a.getValue("medium"),candidate=MediaUrls.resolve(a.getValue("url"),base);
                    if(type!=null&&type.startsWith("video/")||"video".equals(medium)||MediaUrls.isVideoUrl(candidate)){
                        if(video.length()==0||candidate.toLowerCase(Locale.US).contains(".mp4"))video=candidate;
                    }
                }
                if(fields!=null&&"content".equals(name)&&a.getValue("url")!=null&&(a.getValue("medium")!=null&&a.getValue("medium").equals("image")||a.getValue("type")!=null&&a.getValue("type").startsWith("image")))enclosure=a.getValue("url");
                else if(fields!=null && depth==itemDepth+1) {
                    current=name;value=new StringBuilder();
                    if("link".equals(name)&&a.getValue("href")!=null)fields.put("link",a.getValue("href"));
                    if("enclosure".equals(name)&&a.getValue("url")!=null&&a.getValue("type")!=null&&a.getValue("type").startsWith("image"))enclosure=a.getValue("url");
                }
            }
            public void characters(char[] c,int s,int n){if(current!=null && value!=null && value.length()<65536)value.append(c,s,n);if(imageUrl!=null&&imageUrl.length()<4096)imageUrl.append(c,s,n);}
            public void endElement(String uri,String local,String q) {
                String name=local.length()>0?local:q;
                if(fields==null&&imageUrl!=null&&"url".equals(name)){channelAvatar=MediaUrls.resolve(imageUrl.toString(),base);imageUrl=null;}
                if(fields==null&&depth==channelImageDepth&&"image".equals(name))channelImageDepth=0;
                if(fields!=null && depth==itemDepth+1 && name.equals(current)){
                    String str=value.toString().trim();
                    if(str.length()>0)fields.put(current,str);
                    current=null;value=null;
                }
                if(fields!=null && depth==itemDepth && ("item".equals(name)||"entry".equals(name))){
                    if(result.size()<40){
                        TweetItem i=toItem(fields,enclosure,thumbnail,video,base,handle);
                        if(i!=null){
                            i.avatarUrl=MediaUrls.resolve(first(fields,"avatar","avatar_url","profile_image_url"),base);
                            if(i.thumbnailUrl==null||i.thumbnailUrl.length()==0)i.thumbnailUrl=thumbnail;
                            if(i.mediaUrl==null||i.mediaUrl.length()==0)i.mediaUrl=i.thumbnailUrl;
                            result.add(i);
                        }
                    }
                    fields=null;current=null;value=null;
                }
                depth--;
            }
            @Override public void endDocument(){
                for(TweetItem item:result){if((item.avatarUrl==null||item.avatarUrl.length()==0)&&handle!=null&&handle.equalsIgnoreCase(item.accountId))item.avatarUrl=channelAvatar;}
            }
            public InputSource resolveEntity(String publicId,String systemId) throws SAXException {throw new SAXException("External entity disabled");}
        });
        return result;
    }
    private static TweetItem toItem(Map<String,String> m,String image,String thumbnail,String video,String base,String handle){
        String link=first(m,"link","guid","id");
        Matcher status=STATUS.matcher(link);
        if(!status.find())return null;
        String acct=status.group(1);
        // The RSS source must identify a genuine X status, not an arbitrary blog entry.
        TweetItem t=new TweetItem();
        t.accountId=acct;t.username="@"+acct;t.uniqueId=status.group(2);
        t.originalUrl="https://x.com/"+acct+"/status/"+t.uniqueId;
        String content=first(m,"description","content","encoded","summary","title");
        String titleText=plain(first(m,"title","summary"));
        String fullText=plain(content);
        // Search feeds may shorten <title>; use the actual body when more complete.
        t.textPost=fullText.length()>titleText.length()?fullText:titleText;
        if(image==null){Matcher img=IMAGE.matcher(content);while(img.find()){String candidate=img.group(1);String lowerPath=candidate.toLowerCase(Locale.US);if(lowerPath.indexOf("profile_images")<0&&lowerPath.indexOf("profile%5fimages")<0){image=candidate;break;}}}
        if(image!=null) try{
            URL u=new URL(new URL(base),plain(image));
            if("https".equals(u.getProtocol())||"http".equals(u.getProtocol()))t.mediaUrl=u.toString();
        }catch(Exception ignored){}
        t.videoUrl=video;
        if(t.videoUrl.length()==0){Matcher vid=VIDEO.matcher(content);while(vid.find()){String candidate=MediaUrls.resolve(vid.group(1),base);if(MediaUrls.isVideoUrl(candidate)){t.videoUrl=candidate;break;}}}
        t.thumbnailUrl=thumbnail;
        if(t.thumbnailUrl.length()==0){Matcher poster=POSTER.matcher(content);if(poster.find())t.thumbnailUrl=MediaUrls.resolve(poster.group(1),base);}
        t.mediaType=t.videoUrl.length()>0||MediaUrls.isVideoThumbnail(t.mediaUrl)||MediaUrls.isVideoThumbnail(t.thumbnailUrl)?"video":"image";
        String date=first(m,"pubDate","published","updated","date");
        t.publishedAt=parseDate(date);
        t.relativeDatetime=t.publishedAt>0?new SimpleDateFormat("dd/MM/yyyy HH:mm",Locale.US).format(new Date(t.publishedAt)):date;
        return t.textPost.length()>0||(t.mediaUrl!=null&&t.mediaUrl.length()>0)||t.thumbnailUrl.length()>0||t.videoUrl.length()>0?t:null;
    }
    static String plain(String s) {
        if(s==null)return "";
        return s.replaceAll("(?i)<br\\s*/?>","\n").replaceAll("(?i)</p>","\n").replaceAll("(?s)<[^>]+>","")
          .replace("&amp;","&").replace("&lt;","<").replace("&gt;",">").replace("&quot;","\"").replace("&#39;","'").replace("&apos;","'").replace("&nbsp;"," ").trim();
    }
    private static String first(Map<String,String> m,String... keys){for(String k:keys){String v=m.get(k);if(v!=null&&v.length()>0)return v;}return "";}
    private static long parseDate(String s){
        for(String pattern:new String[]{"EEE, dd MMM yyyy HH:mm:ss Z","EEE, dd MMM yyyy HH:mm:ss z","yyyy-MM-dd'T'HH:mm:ss'Z'","yyyy-MM-dd HH:mm:ss"}){
            try{SimpleDateFormat f=new SimpleDateFormat(pattern,Locale.US);f.setTimeZone(TimeZone.getTimeZone("UTC"));return f.parse(s).getTime();}catch(Exception ignored){}
        }
        return 0;
    }
}
