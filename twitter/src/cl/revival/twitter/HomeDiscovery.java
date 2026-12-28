package cl.revival.twitter;

import java.util.*;

/** Guest discovery by topics only: live trends, hashtags from public posts, and
 * rotating general search terms. No predefined accounts or personalization API. */
final class HomeDiscovery {
    static final int LIMIT=40;
    private static final int PER_AUTHOR=6;
    static final String LEGACY_PROFILES="Android,Google,SamsungMobile";
    private static final String[][] TOPICS={
        {"noticias","Chile","actualidad","mundo"},
        {"fútbol","sports","NBA","deportes"},
        {"videojuegos","gaming","Minecraft","Nintendo"},
        {"cine","películas","series","anime"},
        {"animales","naturaleza","fotografía","wildlife"},
        {"ciencia","espacio","astronomía","science"},
        {"música","conciertos","music","artistas"},
        {"comida","recetas","viajes","cultura"},
        {"humor","memes","cosas curiosas","funny"},
        {"tecnología","android","gadgets","software"}
    };
    static int positive(int i){return i&Integer.MAX_VALUE;}
    static String[] topics(int round){
        int n=positive(round);
        String[] out=new String[3];
        for(int i=0;i<out.length;i++){
            int category=(int)(((long)n*3+i)%TOPICS.length);
            String[] options=TOPICS[category];
            out[i]=options[(n/3)%options.length];
        }
        return out;
    }
    static List<String> extraProfiles(String raw){
        ArrayList<String> out=new ArrayList<String>();
        if(raw==null||LEGACY_PROFILES.equalsIgnoreCase(raw.replaceAll("\\s+","")))return out;
        HashSet<String> known=new HashSet<String>();
        for(String item:raw.split("[,; ]+")){
            String p=item.replaceFirst("^@","");
            if(p.matches("[A-Za-z0-9_]{1,15}")&&known.add(p.toLowerCase(Locale.US)))out.add(p);
            if(out.size()>=12)break;
        }
        return out;
    }
    // Only plain topics or hashtags. Never convert a trend or a post into a user
    // timeline, a search operator, a URL, or an arbitrary server path.
    static String safeTopic(String raw){
        if(raw==null)return "";
        String s=raw.trim().replaceAll("\\s+"," ");
        return s.length()>=2&&s.length()<=64&&s.matches("#?[\\p{L}\\p{M}\\p{N}_][\\p{L}\\p{M}\\p{N}_ .’'&-]*")?s:"";
    }
    static List<String> hashtags(List<TweetItem> context){
        LinkedHashSet<String> tags=new LinkedHashSet<String>();
        if(context!=null)for(TweetItem t:context){
            if(t.textPost==null)continue;
            java.util.regex.Matcher matches=java.util.regex.Pattern.compile("#[\\p{L}\\p{M}\\p{N}_]{2,40}").matcher(t.textPost);
            while(matches.find()&&tags.size()<40){String tag=safeTopic(matches.group());if(tag.length()>0)tags.add(tag);}
            if(tags.size()>=40)break;
        }
        return new ArrayList<String>(tags);
    }
    static List<String> queries(int round,List<String> trends,List<TweetItem> context){
        int n=positive(round);LinkedHashMap<String,String> set=new LinkedHashMap<String,String>();
        ArrayList<String> live=new ArrayList<String>();
        if(trends!=null)for(String raw:trends){String t=safeTopic(raw);if(t.length()>0)live.add(t);}
        if(!live.isEmpty()){
            String topic=live.get(n%live.size());set.put(topic.toLowerCase(Locale.US),topic);
        }
        String[] general=topics(round);
        for(String topic:general){if(set.size()<3)set.put(topic.toLowerCase(Locale.US),topic);}
        List<String> tags=hashtags(context);
        if(!tags.isEmpty()){
            String tag=tags.get(n%tags.size());set.put(tag.toLowerCase(Locale.US),tag);
        }
        // At most four independent topic searches; live authors are unrestricted.
        ArrayList<String> out=new ArrayList<String>(set.values());
        return new ArrayList<String>(out.subList(0,Math.min(4,out.size())));
    }
    static List<TweetItem> unseen(List<TweetItem> rows,Set<String> excluded,int max){
        ArrayList<TweetItem> out=new ArrayList<TweetItem>();HashSet<String> found=new HashSet<String>();
        for(TweetItem t:rows){
            String key=identity(t);
            if(author(t).length()>0&&!excluded.contains(key)&&found.add(key))out.add(t);
            if(out.size()>=max)break;
        }
        return out;
    }
    static String author(TweetItem t){return MediaUrls.handle(t).toLowerCase(Locale.US);}
    static int authorCount(List<TweetItem> posts){
        HashSet<String> authors=new HashSet<String>();
        for(TweetItem t:posts){String a=author(t);if(a.length()>0)authors.add(a);}
        return authors.size();
    }
    static String identity(TweetItem t){
        String id=MediaUrls.statusId(t);
        if(id.length()>0)return id;
        if(t.uniqueId!=null&&t.uniqueId.length()>0)return t.uniqueId;
        return author(t)+"|"+String.valueOf(t.textPost);
    }
    static final Comparator<TweetItem> NEWEST=new Comparator<TweetItem>(){
        public int compare(TweetItem a,TweetItem b){
            return a.publishedAt==b.publishedAt?0:a.publishedAt>b.publishedAt?-1:1;
        }
    };
    static List<TweetItem> mix(List<TweetItem> fresh,List<TweetItem> previous){
        // Offline: keep the whole previously displayed feed instead of shrinking
        // it to the normal 12-post carryover budget.
        if(fresh.isEmpty()&&previous!=null){fresh=previous;previous=null;}
        ArrayList<TweetItem> ordered=new ArrayList<TweetItem>(fresh);
        Collections.sort(ordered,NEWEST);
        HashSet<String> seen=new HashSet<String>();
        LinkedHashMap<String,ArrayList<TweetItem>> buckets=new LinkedHashMap<String,ArrayList<TweetItem>>();
        for(TweetItem t:ordered)add(t,seen,buckets);
        // Keep a small number of other recently discovered authors when a refresh
        // returns few sources; never replace the freshly fetched version of a post.
        if(previous!=null){
            ArrayList<TweetItem> cached=new ArrayList<TweetItem>(previous);
            Collections.sort(cached,NEWEST);
            int accepted=0;
            for(TweetItem t:cached){
                if(accepted>=12)break;
                if(!buckets.containsKey(author(t))||fresh.size()<24){
                    if(add(t,seen,buckets))accepted++;
                }
            }
        }
        ArrayList<TweetItem> out=new ArrayList<TweetItem>();
        for(int i=0;i<PER_AUTHOR&&out.size()<LIMIT;i++){
            for(ArrayList<TweetItem> list:buckets.values()){
                if(i<list.size())out.add(list.get(i));
                if(out.size()>=LIMIT)break;
            }
        }
        return out;
    }
    private static boolean add(TweetItem t,Set<String> seen,Map<String,ArrayList<TweetItem>> buckets){
        String a=author(t);if(a.length()==0||!seen.add(identity(t)))return false;
        ArrayList<TweetItem> b=buckets.get(a);
        if(b==null){b=new ArrayList<TweetItem>();buckets.put(a,b);}
        if(b.size()>=PER_AUTHOR)return false;
        b.add(t);return true;
    }
    private HomeDiscovery(){}
}
