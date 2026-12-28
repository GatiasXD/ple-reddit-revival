package cl.revival.reddit;

import java.net.URI;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.json.JSONArray;
import org.json.JSONObject;

/** Reddit 2.x envelopes. Keep the Kotlin model's non-null strings and arrays non-null. */
final class Models {
    private Models() {}
    private static final Pattern LINK = Pattern.compile("/r/([A-Za-z0-9_]{1,32})/comments/([A-Za-z0-9]{1,18})(?:/[^/?#]*)?/?");
    static String text(JSONObject o,String name,String fallback) {
        return o.isNull(name) ? fallback : o.optString(name,fallback);
    }
    static String clip(String str,int n) {
        if (str.length()<=n) return str;
        return str.substring(0, (str.charAt(n-1)>=0xD800 && str.charAt(n-1)<=0xDBFF) ? n-1 : n)+"…";
    }
    static String esc(String s) {
        return s.replace("&","&amp;").replace("<","&lt;").replace(">","&gt;")
            .replace("\"","&quot;").replace("\n","<br/>");
    }
    static String html(String s) { return "<!-- SC_OFF --><div class=\"md\"><p>"+esc(s)+"</p></div><!-- SC_ON -->"; }
    static JSONObject row(String kind,JSONObject o) throws Exception {
        return new JSONObject().put("kind",kind).put("data",o);
    }
    static JSONObject list(JSONArray items,String next) throws Exception {
        return row("Listing",new JSONObject().put("children",items).put("before",JSONObject.NULL)
            .put("after",next==null ? JSONObject.NULL : next).put("modhash","").put("dist",items.length()));
    }
    static JSONObject empty() throws Exception { return list(new JSONArray(),null); }
    static void def(JSONObject o,String key,Object value) throws Exception {
        if(o.isNull(key)) o.put(key,value);
    }
    static String localId(String sub) {
        return "rr"+Long.toString(0xffffffffL & sub.toLowerCase(Locale.US).hashCode(),36);
    }
    static JSONObject community(String sub,long members,String desc) throws Exception {
        String id=localId(sub);
        return row("t5",new JSONObject().put("name","t5_"+id).put("id",id)
            .put("display_name",sub).put("display_name_prefixed","r/"+sub).put("title",sub)
            .put("subreddit_type","public").put("subscribers",members).put("accounts_active",0)
            .put("url","/r/"+sub+"/").put("description",desc).put("public_description",desc)
            .put("description_html",html(desc)).put("key_color","#ff4500").put("primary_color","#ff4500")
            .put("icon_img","").put("banner_img","").put("header_img","")
            .put("user_is_subscriber",false).put("over18",false).put("created_utc",0L));
    }
    static JSONObject post(String id,String sub,String path,String title,String body,long time,int score,int replies) throws Exception {
        JSONObject o=new JSONObject().put("name","t3_"+id).put("id",id).put("created_utc",time).put("created",time)
            .put("title",title).put("domain","self."+sub).put("url","https://www.reddit.com"+path)
            .put("permalink",path).put("is_self",true).put("selftext",body).put("selftext_html",html(body))
            .put("subreddit",sub).put("score",score).put("num_comments",Math.max(0,replies))
            .put("thumbnail","self").put("author","[no disponible]").put("locked",true);
        fill(o);
        return row("t3",o);
    }
    static void fill(JSONObject o) throws Exception {
        String sub=text(o,"subreddit","Reddit");
        def(o,"author","[deleted]");def(o,"subreddit",sub);def(o,"subreddit_id","t5_"+localId(sub));
        def(o,"subreddit_name_prefixed","r/"+sub);def(o,"websocket_url","");
        def(o,"domain","self."+sub);def(o,"thumbnail","self");def(o,"selftext","");
        def(o,"permalink","/r/"+sub+"/comments/"+text(o,"id","")+"/");
        def(o,"url","https://www.reddit.com"+o.optString("permalink"));
        def(o,"mod_reports",new JSONArray());def(o,"user_reports",new JSONArray());
        def(o,"author_flair_richtext",new JSONArray());def(o,"link_flair_richtext",new JSONArray());
        def(o,"ups",o.optInt("score",0));def(o,"downs",0);def(o,"gilded",0);
        def(o,"likes",JSONObject.NULL);def(o,"num_comments",0);
        for (String k: new String[]{"over_18","archived","is_video","hidden","saved","stickied","spoiler","edited","promoted","quarantine","is_self","can_gild","can_mod_post","hide_score"}) def(o,k,false);
    }
    static JSONObject comment(JSONObject raw) throws Exception {
        JSONObject c=raw.optJSONObject("top_comment");
        if(c==null || text(c,"text","").trim().isEmpty())return null;
        return new JSONObject().put("text",clip(c.getString("text"),500))
            .put("author",text(c,"author","[no disponible]")).put("score",c.optInt("score",0));
    }
    static JSONObject preview(JSONObject p,String source) throws Exception {
        String title=clip(text(p,"title","").trim(),300);
        if(title.length()==0) return null;
        URI u;
        try {u=new URI(text(p,"url",""));} catch(Exception badUrl) {return null;}
        if (!"https".equals(u.getScheme())||!("www.reddit.com".equalsIgnoreCase(u.getHost())||
            "reddit.com".equalsIgnoreCase(u.getHost()))||u.getUserInfo()!=null||u.getPort()!=-1||
            u.getRawQuery()!=null||u.getRawFragment()!=null||u.getRawPath()==null)return null;
        Matcher m=LINK.matcher(u.getRawPath());
        if(!m.matches())return null;
        String snippet=clip(text(p,"snippet","").trim(),800);
        JSONObject item=post(m.group(2),m.group(1),u.getRawPath(),title,snippet,p.optLong("created_utc",0),
            p.optInt("score",0),p.optInt("comments",0));
        JSONObject d=item.getJSONObject("data");
        d.put("author",text(p,"author","[no disponible]"));
        String thumb=text(p,"thumbnail","");
        if(thumb.matches("https://(?:[ab]\\.thumbs\\.redditmedia\\.com|preview\\.redd\\.it|i\\.redd\\.it)/[A-Za-z0-9_./?=&%+-]+"))
            d.put("thumbnail",thumb);
        return item;
    }
    static void enrich(JSONObject data,JSONObject raw)throws Exception {
        if(!raw.isNull("removed_by_category")||raw.optBoolean("over_18")||raw.optBoolean("quarantine"))return;
        data.put("author",text(raw,"author",data.optString("author")));
        String thumb=text(raw,"thumbnail","").replace("&amp;","&");
        if(imageUrl(thumb))data.put("thumbnail",thumb);
        String url=text(raw,"url","").replace("&amp;","&");
        JSONObject gallery=raw.optJSONObject("gallery_data"),meta=raw.optJSONObject("media_metadata");
        JSONArray items=gallery==null?null:gallery.optJSONArray("items");
        if(items!=null&&items.length()>0&&meta!=null&&items.optJSONObject(0)!=null){
            JSONObject media=meta.optJSONObject(items.getJSONObject(0).optString("media_id"));
            JSONObject first=media==null?null:media.optJSONObject("s");
            if(first!=null)url=text(first,"u",url).replace("&amp;","&");
        }
        if(imageUrl(url)){
            data.put("url",url).put("domain",new URI(url).getHost()).put("is_self",false);
            if(!imageUrl(thumb))data.put("thumbnail",url);
        }
        JSONObject preview=raw.optJSONObject("preview");
        if(preview!=null&&preview.optJSONArray("images")!=null)data.put("preview",preview);
    }
    private static boolean imageUrl(String url){
        try{
            URI u=new URI(url);
            return "https".equals(u.getScheme())&&u.getUserInfo()==null&&u.getPort()==-1&&
                ("i.redd.it".equals(u.getHost())||"preview.redd.it".equals(u.getHost())||"external-preview.redd.it".equals(u.getHost())||
                 "a.thumbs.redditmedia.com".equals(u.getHost())||"b.thumbs.redditmedia.com".equals(u.getHost()));
        }catch(Exception invalid){return false;}
    }
    static void ensureCommentHtml(JSONObject listing)throws Exception{
        JSONArray children=listing.getJSONObject("data").getJSONArray("children");
        for(int i=0;i<children.length();i++){
            JSONObject row=children.optJSONObject(i);
            if(row==null||!"t1".equals(row.optString("kind")))continue;
            JSONObject data=row.getJSONObject("data");
            if(!(data.opt("body_html") instanceof String)||data.optString("body_html").trim().isEmpty()){
                String body=text(data,"body","");
                data.put("body_html",html(body));
            }
            JSONObject nested=data.optJSONObject("replies");
            if(nested!=null&&nested.optJSONObject("data")!=null&&nested.getJSONObject("data").optJSONArray("children")!=null)
                ensureCommentHtml(nested);
        }
    }
    static JSONObject commentRow(JSONObject raw) throws Exception {
        raw.put("name","t1_"+raw.getString("id")).put("body_html",html(raw.getString("body"))).put("replies","");
        def(raw,"author","[deleted]");
        def(raw,"score",0);
        def(raw,"ups",raw.optInt("score"));
        def(raw,"downs",0);
        def(raw,"edited",false);
        def(raw,"likes",JSONObject.NULL);
        def(raw,"mod_reports",new JSONArray());
        def(raw,"user_reports",new JSONArray());
        return row("t1",raw);
    }

    static JSONArray archiveThread(JSONObject post, JSONArray comments) throws Exception {
        JSONObject article = post.getJSONObject("data");
        String link = article.getString("name");
        String sub = article.getString("subreddit");
        JSONArray result = thread(post,null);
        Map<String,JSONArray> byParent = new HashMap<String,JSONArray>();
        for (int i = 0; i < comments.length(); i++) {
            JSONObject comment = comments.optJSONObject(i);
            if (comment == null || !link.equals(comment.optString("link_id"))) continue;
            String parent = comment.getString("parent_id");
            JSONArray siblings = byParent.get(parent);
            if (siblings == null) {
                siblings = new JSONArray();
                byParent.put(parent,siblings);
            }
            siblings.put(comment);
        }
        // Walk from the post outwards. Unrelated, missing and cyclic parents cannot enter the tree.
        Map<String,JSONObject> level = new LinkedHashMap<String,JSONObject>();
        level.put(link,result.getJSONObject(1));
        for (int depth = 0; !level.isEmpty(); depth++) {
            Map<String,JSONObject> next = new LinkedHashMap<String,JSONObject>();
            for (Map.Entry<String,JSONObject> entry : level.entrySet()) {
                JSONArray siblings = byParent.remove(entry.getKey());
                if (siblings == null) continue;
                JSONObject listing = entry.getValue().getJSONObject("data");
                JSONArray children = listing.getJSONArray("children");
                for (int i = 0; i < siblings.length(); i++) {
                    JSONObject c = siblings.getJSONObject(i);
                    c.put("subreddit",sub).put("subreddit_id",article.getString("subreddit_id"))
                        .put("subreddit_name_prefixed","r/"+sub).put("depth",Math.min(depth,6));
                    def(c,"permalink",article.getString("permalink")+c.getString("id")+"/");
                    children.put(commentRow(c));
                    String name = c.getString("name");
                    if (byParent.containsKey(name)) {
                        // Cap JSON nesting on Dalvik while retaining the real parent_id and permalink.
                        JSONObject replies = entry.getValue();
                        if (depth < 6) {
                            replies = empty();
                            c.put("replies",replies);
                        }
                        next.put(name,replies);
                    }
                }
                listing.put("dist",children.length());
            }
            level = next;
        }
        return result;
    }
    static JSONObject local(String title,String detail,boolean test) throws Exception {
        String id=test?"rrtest":"rrinfo";
        JSONObject item=post(id,"RedditRevival","/r/RedditRevival/comments/"+id+"/",title,detail,
            System.currentTimeMillis()/1000L,0,test?1:0);
        item.getJSONObject("data").put("author","RedditRevival").put("link_flair_text","Local");
        return item;
    }
    static JSONArray thread(JSONObject post,JSONObject reply) throws Exception {
        JSONArray rows=new JSONArray();
        if(reply!=null){
            JSONObject d=post.getJSONObject("data");
            String name=d.getString("name"), sub=d.getString("subreddit");
            String text=reply.getString("text");
            JSONObject c=new JSONObject().put("name","t1_rrpreview").put("id","rrpreview")
                .put("author",text(reply,"author","[no disponible]")).put("link_id",name)
                .put("parent_id",name).put("permalink",d.getString("permalink")+"rrpreview/")
                .put("subreddit",sub).put("subreddit_id",d.getString("subreddit_id"))
                .put("subreddit_name_prefixed","r/"+sub).put("body",text).put("body_html",html(text))
                .put("score",reply.optInt("score",0)).put("ups",reply.optInt("score",0)).put("downs",0)
                .put("created_utc",d.optLong("created_utc")).put("depth",0).put("likes",JSONObject.NULL)
                .put("edited",false).put("replies","").put("mod_reports",new JSONArray()).put("user_reports",new JSONArray());
            rows.put(row("t1",c));
        }
        return new JSONArray().put(list(new JSONArray().put(post),null)).put(list(rows,null));
    }
}
