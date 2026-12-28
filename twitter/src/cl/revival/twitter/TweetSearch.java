package cl.revival.twitter;
import java.net.URLEncoder;
import java.util.*;
import java.util.regex.*;

/** Match the public text itself, independently of author/display names. */
final class TweetSearch {
    private static final Pattern TERMS=Pattern.compile("\"([^\"]+)\"|(\\S+)");
    static String profile(String q){
        return q!=null&&q.trim().matches("@[A-Za-z0-9_]{1,15}")?q.trim().substring(1):"";
    }
    private static String norm(String s){
        return s==null?"":s.toLowerCase(Locale.US).replaceAll("\\s+"," ").trim();
    }
    static List<String> terms(String q){
        ArrayList<String> out=new ArrayList<String>();Matcher m=TERMS.matcher(q==null?"":q.trim());
        while(m.find()&&out.size()<24){
            String t=norm(m.group(1)!=null?m.group(1):m.group(2));
            if(t.length()>0)out.add(t);
        }
        return out;
    }
    static List<TweetItem> filter(List<TweetItem> rows,String query){
        ArrayList<TweetItem> out=new ArrayList<TweetItem>();
        if(rows==null)return out;
        String h=profile(query),q=norm(query);
        List<String> tokens=terms(query);
        for(TweetItem t:rows){
            if(t==null)continue;
            // Explicit @handle is the separate profile view; ordinary words must
            // never match the account handle or display name alone.
            if(q.length()==0){out.add(t);continue;}
            if(h.length()>0){if(h.equalsIgnoreCase(MediaUrls.handle(t)))out.add(t);continue;}
            String body=norm(t.textPost);
            boolean match=!tokens.isEmpty();
            for(String term:tokens){
                if(!body.contains(term)){match=false;break;}
            }
            if(match)out.add(t);
        }
        return out;
    }
    static String rssUrl(String base,String query)throws Exception{
        // A global search (not /account/rss), with the query encoded once.
        return base+"/search/rss?f=tweets&q="+URLEncoder.encode(query.trim(),"UTF-8");
    }
    private TweetSearch(){}
}
