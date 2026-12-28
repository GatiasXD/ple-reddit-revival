package cl.revival.reddit;

import java.net.URLDecoder;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;
import net.ple.sdk.Request;
import org.json.JSONArray;
import org.json.JSONObject;

/** Shapes used by Reddit 2.26.1's SearchResponse and SubredditSearchList deserializers. */
final class Find {
    static final String[] SUGGEST={"/api/search_subreddits","/api/search_reddit_names",
        "/api/subreddit_autocomplete","/api/subreddit_autocomplete_v2"};
    private static final Pattern MARKS=Pattern.compile("\\p{M}+");
    private static final Pattern BREAKS=Pattern.compile("[^\\p{L}\\p{N}_]+");
    private static final String[] NAMES={"Android","technology","aww","AskReddit","gaming",
        "Minecraft","samsung","AndroidApps","AndroidGaming","GalaxyS","AndroidQuestions","playstation",
        "Xbox","nintendo","linux","windows","programming","science","space","pics","news","movies","music"};
    private Find(){}
    static boolean suggests(String path){
        for(String s:SUGGEST)if(s.equals(path))return true;
        return false;
    }
    static String fold(String term){
        String s=Normalizer.normalize(term.toLowerCase(Locale.US),Normalizer.Form.NFD);
        return BREAKS.matcher(MARKS.matcher(s).replaceAll("")).replaceAll(" ").trim();
    }
    static String slug(String term){
        String s=fold(term).replace(' ','-').replace('_','-');
        return s.matches("[a-z0-9][a-z0-9-]{0,47}")?s:"";
    }
    static String value(String s){return s==null?"":Models.clip(s.trim(),110);}
    static String form(Request r)throws Exception{
        String search=value(r.queryParam("query"));
        if(search.isEmpty())search=value(r.queryParam("q"));
        String type=r.header("Content-Type");
        if(!search.isEmpty()||!"POST".equals(r.method())||r.contentLength()>4096||
            type==null||!type.toLowerCase(Locale.US).startsWith("application/x-www-form-urlencoded"))return search;
        for(String field:Source.read(r.body(),4096).split("&")){
            int eq=field.indexOf('=');
            if(eq<1)continue;
            String name=field.substring(0,eq);
            if("query".equals(name)||"q".equals(name))return value(URLDecoder.decode(field.substring(eq+1),"UTF-8"));
        }
        return "";
    }
    static boolean has(String types,String value){
        for(String s:types.split(","))if(value.equals(s.trim()))return true;
        return false;
    }
    static String communityTerm(String term){
        return term.trim().toLowerCase(Locale.US).replaceFirst("^/?r/","").replaceFirst("/$","");
    }
    static boolean explicitSub(String term){return term.toLowerCase(Locale.US).matches("/?r/[a-z0-9_]{1,32}/?");}
    static JSONObject communities(String query,List<String> configured,JSONArray related,boolean direct)throws Exception{
        final String needle=communityTerm(query);
        LinkedHashMap<String,String> names=new LinkedHashMap<String,String>();
        for(String name:NAMES)names.put(name.toLowerCase(Locale.US),name);
        for(String name:configured){
            String key=name.toLowerCase(Locale.US);
            if(RedditRevival.validSub(key)&&!"redditrevival".equals(key)&&!names.containsKey(key))names.put(key,name);
        }
        Map<String,String> found=new LinkedHashMap<String,String>();
        for(int pass=0;pass<3;pass++)for(String name:names.keySet()){
            if(needle.length()==0)continue;
            if(pass==0?name.equals(needle):pass==1?name.startsWith(needle):name.contains(needle))
                found.put(name,names.get(name));
        }
        if(needle.isEmpty())for(String name:configured){
            String key=name.toLowerCase(Locale.US);
            if(names.containsKey(key))found.put(key,names.get(key));
        }
        boolean candidate=direct&&!names.containsKey(needle)&&RedditRevival.validSub(needle)&&needle.length()>=2;
        if(candidate)found.put(needle,needle);
        if(related!=null)for(int i=0;i<related.length()&&i<20;i++){
            JSONObject entry=related.optJSONObject(i);
            if(entry==null)continue;
            String s=communityTerm(entry.optString("subreddit",""));
            if(RedditRevival.validSub(s)&&s.contains(needle)&&!found.containsKey(s))found.put(s,s);
        }
        JSONArray result=new JSONArray();
        for(String key:found.keySet()){
            String label=candidate&&key.equals(needle)?"Abrir por nombre · disponibilidad sin confirmar":"Reddit Revival · comunidades";
            JSONObject item=Models.community(found.get(key),0,label);
            item.getJSONObject("data").put("title",found.get(key));
            result.put(item);
            if(result.length()>=12)break;
        }
        return Models.list(result,null);
    }
    static JSONArray rows(JSONObject list)throws Exception{return list.getJSONObject("data").getJSONArray("children");}
    static JSONObject suggestions(String path,JSONObject listing)throws Exception{
        if(path.endsWith("_v2"))return listing;
        JSONArray result=new JSONArray(),all=rows(listing);
        boolean names=path.equals("/api/search_reddit_names");
        for(int i=0;i<all.length()&&i<8;i++){
            JSONObject item=all.getJSONObject(i).getJSONObject("data");
            String sub=item.getString("display_name");
            if(names)result.put(sub);
            else result.put(new JSONObject().put("id",item.getString("name")).put("name",sub)
                .put("subscriber_count",item.optInt("subscribers")).put("icon_img",item.optString("icon_img","")));
        }
        return new JSONObject().put(names?"names":"subreddits",result);
    }
    static boolean matches(JSONObject row,String[] words,String sub)throws Exception{
        JSONObject data=row.getJSONObject("data");
        if("RedditRevival".equalsIgnoreCase(data.optString("subreddit")))return false;
        if(!sub.isEmpty()&&!sub.equalsIgnoreCase(data.optString("subreddit")))return false;
        String body=data.optString("selftext","");
        int end=body.indexOf("Vista previa de Redlisten");
        if(end>=0)body=body.substring(0,end);
        String haystack=fold(data.optString("title")+" "+body+" "+data.optString("subreddit"));
        for(String word:words)if(!haystack.contains(word))return false;
        return true;
    }
    static void add(Map<String,JSONObject> target,JSONObject listing,String sub)throws Exception{
        JSONArray array=rows(listing);
        for(int i=0;i<array.length();i++){
            JSONObject row=array.getJSONObject(i),data=row.getJSONObject("data");
            String id=data.optString("id","");
            if("t3".equals(row.optString("kind"))&&!id.isEmpty()&&!target.containsKey(id)&&
                (sub.isEmpty()||sub.equalsIgnoreCase(data.optString("subreddit"))))target.put(id,row);
        }
    }
    static JSONObject finish(Map<String,JSONObject> target,String sort)throws Exception{
        ArrayList<JSONObject> ordered=new ArrayList<JSONObject>(target.values());
        final String key="new".equals(sort)?"created_utc":"top".equals(sort)?"score":"comments".equals(sort)?"num_comments":"";
        if(!key.isEmpty())Collections.sort(ordered,new Comparator<JSONObject>(){
            public int compare(JSONObject a,JSONObject b){
                long x=a.optJSONObject("data").optLong(key),y=b.optJSONObject("data").optLong(key);
                return x>y?-1:x==y?0:1;
            }
        });
        JSONArray data=new JSONArray();
        for(JSONObject row:ordered){data.put(row);if(data.length()>=20)break;}
        return Models.list(data,null);
    }
}
