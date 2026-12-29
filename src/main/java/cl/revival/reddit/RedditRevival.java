package cl.revival.reddit;

import java.io.InputStream;
import java.net.URLDecoder;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import net.ple.sdk.*;
import org.json.JSONArray;
import org.json.JSONObject;

/** Local, read-only guest reader. This code does not implement any Reddit account operations. */
public final class RedditRevival extends AbstractTweak implements Handler {
    static final String WEB="www.reddit.com", GATE="gateway.reddit.com", OAUTH="oauth.reddit.com", API="api.reddit.com";
    private static final String FEED="/redditmobile/1/mainfeed";
    private static final String CONFIG="/redditmobile/1/android/config";
    private static final String ANON="/api/v1/access_token";
    private final LinkedHashMap<String,JSONObject> posts=new LinkedHashMap<String,JSONObject>();
    private final Map<String,JSONObject> replies=new LinkedHashMap<String,JSONObject>();
    private final LinkedHashMap<String,Integer> pages=new LinkedHashMap<String,Integer>();
    private final LinkedHashMap<String,JSONObject> moreResults=new LinkedHashMap<String,JSONObject>();
    private Source source;
    private Icons icons;
    private String defaults;

    @Override public void onLoad(TweakContext ctx)throws Exception{
        super.onLoad(ctx);
        source=new Source(ctx);
        icons=new Icons(ctx);
        Router r=ctx.router();
        r.get(Media.HOST,"/icon/u/{name}",this);
        r.get(Media.HOST,"/icon/r/{name}",this);
        r.get(Media.HOST,"/",this);
        r.get(Media.HOST,"/feed/{page}",this);
        r.get(Media.HOST,"/thread/{id}",this);
        r.get(Media.HOST,"/go/{sub}/{post}",this);
        r.get(Media.HOST,"/go/{sub}/{post}/{comment}",this);
        for(String h:new String[]{GATE,OAUTH,API,WEB}){
            for(String path:new String[]{"/r/{sub}","/r/{sub}/{order}","/comments/{id}","/comments/{id}/{slug}",
                "/comments/{id}/{slug}/{comment}","/comments/{id}//{comment}","/r/{sub}/comments/{id}",
                "/r/{sub}/comments/{id}/{slug}","/r/{sub}/comments/{id}/{slug}/{comment}","/subreddits/{kind}",
                "/subreddits/mine/{kind}"})get(r,h,path);
            for(String path:new String[]{"/hot","/new","/top","/best","/search"}){
                if(!WEB.equals(h))get(r,h,path);
                get(r,h,path+".json");
            }
            for(String suffix:new String[]{"","/",".json","/.json"}){
                r.get(h,"/api/morechildren"+suffix,this);r.post(h,"/api/morechildren"+suffix,this);
            }
            for(String p:new String[]{ANON,ANON+"/",ANON+".json"})r.post(h,p,this);
            for(String path:Find.SUGGEST){
                get(r,h,path);get(r,h,path+".json");
                for(String suffix:new String[]{"","/",".json","/.json"})r.post(h,path+suffix,this);
            }
            if(WEB.equals(h)){r.get(h,"/search/.json",this);continue;}
            r.get(h,"/",this);
            for(String path:new String[]{FEED,"/redditmobile/1/onboarding","/redditmobile/1/inbox/badge_count",
                "/redditmobile/1/inbox","/rising","/controversial","/.json","/rising.json","/controversial.json",
                "/api/v1/me/prefs","/api/v1/me/prefs.json","/api/info","/api/info.json","/by_id/{id}","/api/multi/mine","/api/geopopular_config",
                "/api/available_subreddit_categories","/api/recommended_subreddits","/api/subreddits_in_category",
                "/user/{user}/{tab}","/user/{user}/submitted/{sort}"})get(r,h,path);
            r.post(h,CONFIG,this);r.post(h,CONFIG+"/",this);
        }
        ctx.log().info("Reddit Revival "+Source.VERSION+" · lector invitado");
    }
    private void get(Router r,String h,String path){
        r.get(h,path,this);
        r.get(h,path+"/",this);
        // The actual Volley path on Android 4.4.2 ends in "/.json", a separate segment.
        if(!path.endsWith(".json"))r.get(h,path+"/.json",this);
    }
    @Override public void onEnable(){
        try{
            boolean requested=context().settings().getBoolean("webLogin");
            if(!requested){if(context().storage().get("web-notice")!=null)context().storage().remove("web-notice");}
            else if(context().storage().get("web-notice")==null&&notifyLogin())context().storage().put("web-notice","1");
        }catch(RuntimeException unavailable){context().log().warn("Aviso web no disponible");}
    }
    private boolean notifyLogin(){
        try{
            return context().notifyUser("Iniciar sesión en Reddit web","Elige un navegador. La sesión quedará allí.",
                "https://www.reddit.com/login/");
        }catch(RuntimeException unavailable){return false;}
    }
    @Override public void onDisable(){clear();}
    @Override public void onUnload(){clear();}
    private void clear(){if(source!=null)source.reset();if(icons!=null)icons.clear();synchronized(this){posts.clear();replies.clear();pages.clear();moreResults.clear();defaults=null;}}

    private String setting(String key){String value=context().settings().getString(key);return value==null?"":value.trim();}
    private boolean test(){return context().settings().getBoolean("selftest");}
    private static String q(Request r,String key){String value=r.queryParam(key);return value==null?"":value.trim();}
    private static String clean(String path){
        if(path.endsWith("/"))path=path.substring(0,path.length()-1);
        if(path.endsWith(".json"))path=path.substring(0,path.length()-5);
        if(path.endsWith("/"))path=path.substring(0,path.length()-1);
        return path;
    }
    private static Response json(Object o){return Response.json(o.toString()).header("Cache-Control","no-store");}
    private static Response fail(int code){return Response.json(code,"{\"error\":"+code+",\"message\":\"Reddit Revival: lectura como invitado\"}");}

    @Override public Response handle(Request r){
        String p=clean(r.path());
        try{
            if(Media.HOST.equals(r.host()))return live(r,p);
            if(p.equals("/api/morechildren"))return json(moreChildren(r));
            if(Find.suggests(p)&&("POST".equals(r.method())||"GET".equals(r.method()))){
                String typed=Find.form(r);
                JSONObject list=Find.communities(typed,knownNames(),null,false);
                context().log().info("Sugerencias locales · "+Find.rows(list).length());
                return json(Find.suggestions(p,list));
            }
            if("POST".equals(r.method())){
                if(ANON.equals(p)){
                    Response result=guest(r);
                    if(result.statusCode()!=200)context().log().info("Modo de cuenta no admitido");
                    return result;
                }
                if(CONFIG.equals(p)){
                    Response cfg=configuration();
                    context().log().info("Configuración local · "+cfg.statusCode());
                    return cfg;
                }
                return fail(405);
            }
            if(!"GET".equals(r.method())&&!"HEAD".equals(r.method()))return fail(405);
            if(p.length()>512||p.contains("..")||p.indexOf('\\')>=0)return fail(400);
            if(isFeed(p))context().log().info("Solicitud de portada recibida");
            Object body=read(r,p);
            if(body instanceof Response)return (Response)body;
            if(!threadId(p).isEmpty() && body instanceof JSONArray){
                // Render on a detached copy because posts can be shared by several cached feeds.
                JSONArray thread=new JSONArray(body.toString());
                JSONArray posts=thread.getJSONObject(0).getJSONObject("data").getJSONArray("children");
                JSONObject comments=thread.getJSONObject(1);
                Models.ensureCommentHtml(comments);
                if(posts.length()>0){
                    JSONObject post=posts.getJSONObject(0).getJSONObject("data");
                    String sub=post.optString("subreddit");
                    String id=post.optString("id");
                    if(validCommunity(sub) && id.matches("[a-z0-9]+") && !"RedditRevival".equalsIgnoreCase(sub)){
                        String base=Media.BASE+"/go/"+sub+"/"+id;
                        String play=Media.playback(post);
                        if(!play.isEmpty())appendWebLink(post,"selftext","Reproducir video",play);
                        appendWebLink(post,"selftext","Comentar en Reddit",base);
                        appendWebLink(post,"selftext","Publicar en r/"+sub,Media.BASE+"/#publicar/"+sub);
                        addReplyLinks(comments.getJSONObject("data").getJSONArray("children"),id,sub);
                    }
                }
                body=thread;
            }
            if(isFeed(p))context().log().info(test()?"Lista de prueba local":"Lista de lectura");
            else if(p.contains("/comments/"))context().log().info("Hilo · "+(body!=null?200:404));
            return body==null?fail(404):json(body);
        }catch(Source.Pending pending){
            context().log().info("Reddit Revival · la descarga continúa en segundo plano");
            if(isFeed(p)){
                try{
                    if(!redlisten()&&context().settings().getBoolean("autoFeed"))return json(one(liveLink()));
                    return json(one(Models.local("Reddit Revival · Descargando. Desliza hacia abajo en unos segundos",
                        "Popular ya llega al lector. La fuente aún no ha respondido. Vuelve a Popular y desliza hacia abajo para ver las publicaciones. Si sigue igual en un minuto, revisa PLE → Logs o carga las vistas desde el PC.",false)));
                }catch(Exception ignored){}
            }
            return fail(503);
        }catch(Exception e){
            int code=e instanceof Source.Failure?((Source.Failure)e).status:502;
            context().log().warn("Lectura no disponible · "+code+" · "+e.getClass().getSimpleName());
            if(isFeed(p)&&q(r,"after").length()==0){
                if(!redlisten()&&context().settings().getBoolean("autoFeed")){
                    try{return json(one(liveLink()));}catch(Exception ignored){}
                }
                String note=!redlisten()?"No se pudo cargar la portada archivada. Vuelve a Popular y desliza para actualizar. Si se repite, consulta PLE → Logs.":code==429?"La fuente ha alcanzado su límite. Espera antes de actualizar.":
                    (code==401||code==403)?"Revisa tu clave opcional de Redlisten o déjala vacía para usar el modo público.":
                    code==404?"La fuente no ofrece una vista de esta comunidad. Prueba Android o aww.":
                    "No llegó una respuesta válida de Redlisten. Revisa Internet y la fecha del teléfono. Espera unos segundos y desliza hacia abajo. También puedes usar Actualizar_desde_PC.bat.";

                try{return json(one(Models.local("Reddit Revival · Fuente no disponible ("+code+")",note,false)));}catch(Exception ignored){}
            }
            return fail(code>=400&&code<600?code:502);
        }
    }

    // Only the guest form is recognized. The fixed label has no authority on any server.
    // Do not read cookies or Authorization, persist form data, or send the label upstream.
    private Response guest(Request r)throws Exception{
        String type=r.header("Content-Type");
        if(type==null||!type.toLowerCase(Locale.US).startsWith("application/x-www-form-urlencoded")||
            r.contentLength()>512)return fail(403);
        boolean guest=false;
        InputStream in=r.body();
        StringBuilder field=new StringBuilder();int n=0;
        boolean skip=false;
        while(true){
            int c=in.read();if(++n>513)return fail(403);
            if(c<0||c=='&'){
                // Volley 1.x appends '&' after the final form field.
                if(c<0&&!skip&&field.length()==0&&guest)break;
                if(!skip){
                    String s=field.toString();
                    if(!s.startsWith("grant_type=")||guest)return fail(403);
                    String grant=URLDecoder.decode(s.substring(11),"UTF-8");
                    guest="https://oauth.reddit.com/grants/installed_client".equals(grant)||"client_credentials".equals(grant);
                    if(!guest)return fail(403);
                }
                if(c<0)break;
                skip=false;field.setLength(0);
            }else if(!skip){
                field.append((char)c);
                if(c=='='){
                    if("device_id=".equals(field.toString()))skip=true;
                    else if(!"grant_type=".equals(field.toString()))return fail(403);
                }
            }
        }
        if(!guest)return fail(403);
        context().log().info("Inicio de lector local");
        preparePopular();
        return Response.json("{\"access_token\":\"local-reader-only\",\"token_type\":\"bearer\",\"expires_in\":3600,\"scope\":\"read\"}")
            .header("Cache-Control","no-store");
    }
    private boolean redlisten(){return context().settings().getBoolean("useRedlisten");}
    private void preparePopular(){
        if(test()||(redlisten()&&!setting("key").isEmpty()))return;
        String sub=communities("popular").get(0);
        if(!redlisten()||context().settings().getBoolean("archiveDetails")){
            try{source.archiveFeed(sub,true);}catch(Exception pending){}
        }else source.warm(sub);
    }
    // Use the installed app's own defaults. Without them leave its existing configuration intact.
    private synchronized Response configuration(){
        try{
            if(defaults==null){
                String apk=context().installedPackagePath("com.reddit.frontpage");
                if(apk==null)return fail(503);
                ZipFile zip=new ZipFile(apk);
                try{
                    ZipEntry e=zip.getEntry("res/raw/handshake.json");
                    if(e==null)return fail(503);
                    JSONObject cfg=new JSONObject(Source.read(zip.getInputStream(e),131072));
                    if(!cfg.has("global")||!cfg.has("experiments"))return fail(503);
                    defaults=cfg.toString();
                }finally{zip.close();}
            }
            return Response.json(defaults);
        }catch(Exception unavailable){return fail(503);}
    }

    private List<String> communities(String pref){
        List<String> subs=new ArrayList<String>();
        String configured=setting(pref+"Communities");
        for(String part:configured.split(",")){
            String sub=part.trim().toLowerCase(Locale.US).replaceFirst("^/?r/","");
            if(validSub(sub)&&!subs.contains(sub))subs.add(sub);
            if(subs.size()==3)break;
        }
        if(subs.isEmpty())subs.add("android");
        return subs;
    }
    static boolean validSub(String sub){
        return sub.matches("[a-zA-Z0-9_]{1,32}")&&!sub.matches("(?i)all|popular|friends|mod|random|randnsfw");
    }
    private static boolean isFeed(String p){
        return p.length()==0||FEED.equals(p)||p.matches("/(best|hot|new|top|rising|controversial)|/r/[A-Za-z0-9_]+(/(best|hot|new|top|rising|controversial))?");
    }
    private static String order(String val){
        return val.matches("new|top|rising|controversial|hot")?val:"hot";
    }
    private static String threadId(String p){
        if(!p.matches("(/r/[A-Za-z0-9_]{1,32})?/comments/[A-Za-z0-9]{1,18}(/[^/]*?){0,2}"))return "";
        return p.substring(p.indexOf("/comments/")+10).split("/")[0];
    }
    private Object read(Request r,String p)throws Exception{
        String after=q(r,"after");
        if(!after.matches("[A-Za-z0-9_=-]{0,160}"))return null;
        if(p.equals("/api/v1/me/prefs"))return new JSONObject().put("over_18",false).put("show_flair",true)
            .put("show_link_flair",true).put("media","subreddit").put("label_nsfw",true)
            .put("default_comment_sort","confidence").put("numsites",15).put("num_comments",20);
        if(p.equals("/redditmobile/1/onboarding"))return new JSONObject().put("version",1).put("onboarding",new JSONArray());
        if(p.equals("/redditmobile/1/inbox/badge_count"))return new JSONObject().put("count",0).put("badge_count",0);
        if(p.equals("/redditmobile/1/inbox")||p.startsWith("/subreddits/mine/"))return Models.empty();
        if(p.equals("/api/multi/mine")||p.startsWith("/api/available_")||p.startsWith("/api/recommended_")||p.startsWith("/api/subreddits_"))return new JSONArray();
        if(p.equals("/api/geopopular_config"))return new JSONObject().put("popular_regions",new JSONArray());
        String id=threadId(p);
        if(test()){
            JSONObject row=Models.local("Reddit Revival · Prueba sin conexión","Este contenido es local. Desactiva la prueba en PLE y actualiza Inicio para leer las comunidades.",true);
            if(id.length()>0)return Models.thread(row,new JSONObject().put("author","RedditRevival").put("text","Comentario de prueba local."));
            if(p.endsWith("/about"))return Models.community("RedditRevival",0,"Prueba local");
            if(p.startsWith("/subreddits/"))return Find.communities("",knownNames(),null,false);
            return after.length()==0?one(row):Models.empty();
        }
        if(id.equals("rrlive"))return Models.thread(liveLink(),null);
        if(id.equals("rrinfo")||id.equals("rrtest")||id.equals("rrweb")||id.equals("rrpost")||id.equals("rrfind")||id.equals("rrend"))return cachedThread(id);
        String key=redlisten()?setting("key"):"";
        boolean expanded=key.length()>0;
        if(p.matches("/subreddits/(popular|default|new)")){
            preparePopular();
            return Find.communities("",knownNames(),null,false);
        }
        if(id.length()>0){
            if(!expanded){
                long deadline = Source.deadline();
                boolean details = context().settings().getBoolean("archiveDetails");
                JSONObject post;
                synchronized(this){post=posts.get(id);}
                if(post==null&&(!redlisten()||details)){
                    try {
                        JSONArray matches = Find.rows(archivePosts(ArchiveQuery.openPost(id,details), deadline));
                        if (matches.length()==0) return threadNotice(id, "Los archivos no tienen una copia visible de esta publicación.");
                        post=matches.getJSONObject(0);
                        remember(post,null);
                    } catch (Source.Pending pending) {
                        return threadNotice(id, "La red tardó en responder. Vuelve a abrir el hilo en unos segundos.");
                    } catch (Exception unavailable) {
                        return threadNotice(id, "No se pudo consultar la publicación. Vuelve a intentarlo más tarde.");
                    }
                }
                if(post!=null&&details){
                    try{
                        // A visible Popular sample already has confirmed comments. Return those at
                        // once if the complete archive lookup has not finished yet.
                        synchronized(this){
                            JSONObject preview = replies.get(id);
                            if(preview!=null && preview.has("_rr_roots")) deadline=System.nanoTime();
                        }
                        JSONArray rich=Models.archiveThread(post,source.rows(ArchiveQuery.thread(id),deadline));
                        if(rich.getJSONObject(1).getJSONObject("data").getJSONArray("children").length()>0)return rich;
                    }catch(Exception unavailable){
                        synchronized(this){if(replies.containsKey(id))return cachedThread(id);}
                        String notice=unavailable instanceof Source.Pending?
                            "La consulta tardó demasiado. Vuelve a abrir el hilo en unos segundos para ver los comentarios recibidos.":
                            "No se pudieron descargar los comentarios. Vuelve a abrir el hilo para reintentar.";
                        return Models.thread(post,new JSONObject().put("author","RedditRevival").put("text",notice));
                    }
                }
                return cachedThread(id);
            }
            String sort=q(r,"sort");
            return source.api("/comments/"+id,"&depth=3"+(sort.matches("confidence|best|top|hot|new|old")?"&sort="+sort:""),key);
        }
        String sub=p.startsWith("/r/")?p.split("/")[2].toLowerCase(Locale.US):"";
        if(p.equals("/search")||p.matches("/r/[a-zA-Z0-9_]+/search")||p.equals("/subreddits/search")){
            return search(r,p,sub,key,after);
        }
        if(p.endsWith("/about")&&validSub(sub)){
            if(expanded)return source.api("/r/"+sub+"/about","",key);
            if(!redlisten())return Models.community(sub,0,"Publicaciones archivadas de r/"+sub);
            JSONObject page;
            try{page=source.preview(sub,false);}
            catch(Source.Pending pending){return Models.community(sub,0,"Reddit Revival · Descargando");}
            return Models.community(page.getString("subreddit").substring(2),page.optLong("members",0),"Vista previa semanal · https://redlisten.com/r/"+sub);
        }
        if(isFeed(p)){
            boolean pop="popular".equals(sub)||"all".equals(sub);
            List<String> group=communities(pop?"popular":"home");
            if(!pop&&sub.length()>0){
                if(!validSub(sub))return null;
                group.clear();group.add(sub);
            }
            String sort=order(q(r,"sort"));
            if(p.matches(".*/(new|top|hot|rising|controversial|best)")&&(!p.startsWith("/r/")||p.split("/").length>3))
                sort=order(p.substring(p.lastIndexOf('/')+1));
            if(expanded)return source.api("/r/"+join(group,"+")+"/"+sort,params(r,after),key);
            String pageGroup=join(group,",")+"|"+sort+"|";
            int page=0;
            if(after.length()>0){
                Integer target;
                synchronized(this){target=pages.get(pageGroup+after);}
                if(target==null||target.intValue()>=group.size())return Models.empty();
                page=target.intValue();
            }
            if(!redlisten()||(context().settings().getBoolean("archiveDetails")&&("hot".equals(sort)||"best".equals(sort)||"new".equals(sort)))){
                try{
                    boolean prefetchComments = context().settings().getBoolean("archiveDetails");
                    boolean discussions = prefetchComments && !redlisten() && page==0 &&
                        (pop || sub.isEmpty()) && ("hot".equals(sort)||"best".equals(sort));
                    if(!redlisten() && context().settings().getBoolean("autoFeed") && "GET".equals(r.method())){
                        Response deferred=waitForPage(group,page,pageGroup,prefetchComments,discussions);
                        if(deferred!=null)return deferred;
                    }
                    JSONArray rows;
                    try {
                        rows=source.archiveFeed(group.get(page),false);
                    } catch (Exception unavailable) {
                        if(!discussions)throw unavailable;
                        rows=source.includeDiscussions(group.get(page),new JSONArray());
                        if(rows.length()==0)throw unavailable;
                        discussions=false;
                    }
                    if(discussions)rows=source.includeDiscussions(group.get(page),rows);
                    JSONObject result=renderFeed(rows,group,page,pageGroup,prefetchComments);
                    if(!redlisten()||Find.rows(result).length()>0)return result;
                }catch(Exception unavailable){if(!redlisten())throw unavailable;context().log().info("Portada de archivo pendiente");}
            }
            return preview(group.get(page),sort,false,pageGroup,page,group.size());
        }
        if(p.startsWith("/by_id/")||p.equals("/api/info")){
            String name=p.startsWith("/by_id/")?p.substring(7):q(r,"id");
            if(!name.matches("t3_[A-Za-z0-9]{1,18}"))return null;
            synchronized(this){JSONObject post=posts.get(name.substring(3));if(post!=null)return Models.list(new JSONArray().put(post),null);}
            return expanded?source.api("/by_id/"+name,"",key):Models.empty();
        }
        if(p.matches("/user/[a-zA-Z0-9_-]{1,32}/[a-z_]+(/[a-z]+)?")){
            String[] parts=p.split("/");
            String user=parts[2],tab=parts[3];
            if(tab.equals("trophies"))return Models.row("TrophyList",new JSONObject().put("trophies",new JSONArray()));
            if(tab.equals("top_karma_subreddits"))return new JSONArray();
            if(expanded&&tab.matches("submitted|comments|about")){
                try{return source.api("/user/"+user+"/"+tab,params(r,after),key);}catch(Exception unavailable){}
            }
            if(tab.equals("about")){
                try{JSONObject profile=source.publicProfile(user),data=profile.getJSONObject("data");
                    if(user.equalsIgnoreCase(data.optString("name"))){
                        String photo=Media.profileIcon(data,true);
                        data.put("icon_img",photo.isEmpty()?Media.icon(true,user):photo);
                        return profile;
                    }
                }catch(Exception unavailable){}
                return Models.row("t2",new JSONObject().put("name",user).put("icon_img",Media.icon(true,user)).put("is_employee",false)
                    .put("subreddit",Models.community("u_"+user,0,"").getJSONObject("data")));
            }
            if(!after.isEmpty())return Models.empty();
            if(tab.equals("comments")){
                JSONArray found,rows=new JSONArray();
                try{found=source.rows(ArchiveQuery.author(true,user),Source.deadline());}
                catch(Exception unavailable){return Models.list(rows,null);}
                for(int i=0;i<found.length();i++)rows.put(Models.commentRow(found.getJSONObject(i)));
                return Models.list(rows,null);
            }
            if(tab.equals("submitted")||tab.equals("overview")){
                try{
                    JSONObject result=archivePosts(ArchiveQuery.author(false,user),Source.deadline());
                    rememberListed(result);
                    return result;
                }catch(Exception unavailable){
                    JSONArray rows=new JSONArray();synchronized(this){for(JSONObject row:posts.values())
                        if(user.equalsIgnoreCase(row.getJSONObject("data").optString("author")))rows.put(row);}
                    return Models.list(rows,null);
                }
            }
        }
        return null;
    }
    private static String join(List<String> a,String delim){
        StringBuilder s=new StringBuilder();
        for(String v:a){if(s.length()>0)s.append(delim);s.append(v);}
        return s.toString();
    }
    private static String params(Request r,String after)throws Exception{
        String time=q(r,"t");
        return (after.length()>0?"&after="+Source.param(after):"")+(time.matches("hour|day|week|month|year|all")?"&t="+time:"");
    }
    private JSONObject renderFeed(JSONArray rows,List<String> group,int page,String pageGroup,
                                     boolean prefetchComments)throws Exception{
        JSONArray out=new JSONArray();
        String last=null;
        for(int i=0;i<rows.length();i++){
            JSONObject raw=rows.optJSONObject(i);
            if(raw==null||!group.get(page).equalsIgnoreCase(raw.optString("subreddit"))||
               !raw.isNull("removed_by_category")||raw.optBoolean("over_18")||raw.optBoolean("quarantine")||
               !raw.optString("id").matches("[a-z0-9]{1,18}")||raw.isNull("title"))continue;
            JSONArray roots = raw.optJSONArray("_rr_roots");
            raw.remove("_rr_roots");
            Models.def(raw,"name","t3_"+raw.getString("id"));
            Models.fill(raw);
            Models.enrich(raw,raw);
            String body=Models.text(raw,"selftext","");
            if(!body.isEmpty())Models.def(raw,"selftext_html",Models.html(body));
            JSONObject row=Models.row("t3",raw);
            remember(row,roots==null?null:new JSONObject().put("_rr_roots",roots.toString()));
            out.put(row);last=raw.getString("name");
        }
        if(out.length()>0){
            for(int i=0;prefetchComments&&i<out.length();i++){
                JSONObject post=out.getJSONObject(i).getJSONObject("data");
                if(post.optInt("num_comments")>0){
                    source.prefetchThread(post.getString("id"));
                    break;
                }
            }
            return pageList(out,last,pageGroup,page,group.size());
        }
        return Models.empty();
    }

    private Response waitForPage(final List<String> group,final int page,final String pageGroup,
                                 final boolean comments,final boolean discussions){
        final String sub=group.get(page);
        try{source.archiveFeed(sub,true);}catch(Exception starting){/* The task may already exist. */}
        java.util.concurrent.FutureTask<String> task=source.feedTask(sub);
        if(task==null)return null;
        if(discussions)source.includeDiscussions(sub,new JSONArray());
        return new FeedStream(task,new FeedStream.Render(){
            public String listing(String data)throws Exception{
                JSONArray rows=null;
                if(data!=null)rows=new JSONObject(data).getJSONArray("data");
                if(rows==null||rows.length()==0){
                    try{rows=source.savedFeed(sub,new Source.Failure(503));}
                    catch(Exception missing){rows=new JSONArray();}
                }
                if(discussions)rows=source.includeDiscussions(sub,rows);
                JSONObject result=renderFeed(rows,group,page,pageGroup,comments);
                if(page==0){
                    JSONArray entries=Find.rows(result);
                    if(entries.length()==0)return one(liveLink()).toString();
                    if(data==null){
                        // The saved posts are still usable. Keep the native pagination cursor
                        // and offer the user a way to see later arrivals without a refresh.
                        entries.put(liveLink());
                    }
                }
                context().log().info("Portada automática · "+Find.rows(result).length()+" publicaciones");
                return result.toString();
            }
        },22000).response();
    }

    private JSONObject liveLink()throws Exception{
        return localCard("rrlive","","Abrir la vista en vivo","Las comunidades aparecen a medida que se descargan.");
    }
    private JSONObject localCard(String id,String fragment,String title,String detail)throws Exception{
        String url=Media.BASE+"/"+fragment;
        JSONObject card=message(id,title,detail);
        JSONObject data=card.getJSONObject("data");
        data.put("url",url).put("is_self",false).put("domain",Media.HOST).put("post_hint","link");
        appendWebLink(data,"selftext",title,url);
        return card;
    }

    private Response live(Request request,String path)throws Exception{
        if(!"GET".equals(request.method())&&!"HEAD".equals(request.method()))return Response.status(405);
        if(path.matches("/icon/[ur]/[a-zA-Z0-9_-]{1,32}")){
            return icons.get(path.startsWith("/icon/u/"),path.substring(8),"1".equals(q(request,"cached")));
        }
        if(path.isEmpty())return LivePage.response(communities("popular"),!test()&&!redlisten());
        // A link on the reader host opens the app's web reader instead of a native
        // Reddit deep link. Only public permalink components are accepted.
        if(path.matches("/go/[a-zA-Z0-9_]{1,32}/[a-z0-9]{1,18}(/[a-z0-9]{1,18})?")){
            String[] part=path.split("/");
            if(!validSub(part[2]))return Response.status(404);
            String dest="https://old.reddit.com/r/"+part[2]+"/comments/"+part[3]+"/";
            if(part.length==5)dest+="_/"+part[4]+"/?context=1";
            return Response.status(302).header("Location",dest).header("Cache-Control","no-store")
                .header("Referrer-Policy","no-referrer");
        }
        if(test()||redlisten())return Response.json(403,"{\"unavailable\":true}");
        if(path.matches("/feed/[0-2]")){
            int page=path.charAt(6)-'0';
            List<String> group=communities("popular");
            if(page>=group.size())return Response.status(404);
            String sub=group.get(page);
            boolean waiting=false,failed=false;
            JSONArray rows;
            try{rows=source.archiveFeed(sub,true);}
            catch(Exception error){
                waiting=error instanceof Source.Pending||error instanceof Source.Failure&&((Source.Failure)error).status==503;
                failed=!waiting;
                // Don't fill a live timeline with bundled samples while real posts are still coming.
                try{rows=source.savedFeed(sub,error,!waiting);}catch(Exception missing){rows=new JSONArray();}
            }
            JSONObject listing=renderFeed(rows,group,page,"live|",false);
            return json(LivePage.feed(Find.rows(listing),sub,group.size(),waiting,failed));
        }
        if(path.matches("/thread/[a-z0-9]{1,18}")){
            String id=path.substring(8);
            JSONObject post;
            synchronized(this){post=posts.get(id);}
            if(post==null || !context().settings().getBoolean("archiveDetails"))return Response.status(404);
            try{
                JSONArray rows=source.rows(ArchiveQuery.thread(id),0);
                return json(LivePage.thread(Models.archiveThread(post,rows)));
            }catch(Source.Pending loading){return Response.json(202,"{\"pending\":true}");}
            catch(Exception error){return Response.status(503);}
        }
        return Response.status(404);
    }

    private synchronized void remember(JSONObject post,JSONObject reply)throws Exception{
        String id=post.getJSONObject("data").getString("id");
        posts.remove(id);posts.put(id,post);
        if(reply!=null)replies.put(id,reply);
        if(posts.size()>60){
            String oldest=posts.keySet().iterator().next();posts.remove(oldest);replies.remove(oldest);
        }
    }
    private synchronized JSONObject one(JSONObject post)throws Exception{
        remember(post,null);return Models.list(new JSONArray().put(post),null);
    }
    private synchronized Object cachedThread(String id)throws Exception{
        JSONObject post=posts.get(id);
        if(post==null)return null;
        JSONObject reply=replies.get(id);
        if(reply!=null && reply.has("_rr_roots")){
            if(!context().settings().getBoolean("archiveDetails"))return Models.thread(post,null);
            return Models.archiveThread(post,new JSONArray(reply.getString("_rr_roots")));
        }
        return Models.thread(post,reply);
    }
    private static JSONArray threadNotice(String id,String detail)throws Exception{
        // A direct link can open before its post is cached. Return a complete, non-cached thread.
        JSONObject notice=Models.local("Reddit Revival · Publicación no disponible",detail,false);
        notice.getJSONObject("data").put("id",id).put("name","t3_"+id).put("permalink","/comments/"+id+"/")
            .put("url","https://www.reddit.com/comments/"+id+"/");
        return Models.thread(notice,null);
    }
    private void rememberListed(JSONObject listing)throws Exception{
        JSONArray rows=Find.rows(listing);
        for(int i=0;i<rows.length();i++)remember(rows.getJSONObject(i),null);
    }
    private JSONObject preview(String slug,String sort,boolean keyword,String group,int pageIndex,int count)throws Exception{
        return render(source.preview(slug,keyword),slug,sort,keyword,group,pageIndex,count);
    }
    private JSONObject render(JSONObject raw,String slug,String sort,boolean keyword,String group,int pageIndex,int count)throws Exception{
        String copy=raw.optString("_rr_copy","");
        String src="https://redlisten.com/"+(keyword?"reddit/":"r/")+slug;
        String[] keys=keyword?new String[]{"sample_posts"}:"new".equals(sort)?
            new String[]{"newest_posts","top_threads_this_week"}:new String[]{"top_threads_this_week","newest_posts"};
        LinkedHashMap<String,JSONObject> map=new LinkedHashMap<String,JSONObject>();
        for(String k:keys){
            JSONArray rows=raw.optJSONArray(k);if(rows==null)continue;
            for(int i=0;i<rows.length()&&i<10;i++){
                JSONObject p=rows.optJSONObject(i);
                if(p==null)continue;
                JSONObject post=Models.preview(p,src);
                if(post==null)continue;
                JSONObject d=post.getJSONObject("data");
                if(!keyword&&!slug.equalsIgnoreCase(d.optString("subreddit")))continue;
                if(copy.length()>0){
                    d.put("title","["+copy+"] "+d.getString("title")).put("link_flair_text",copy);
                }
                String id=d.getString("id");
                if(map.containsKey(id)&&Models.text(p,"snippet","").length()==0)continue;
                map.put(id,post);remember(post,Models.comment(p));
            }
        }
        if(!map.isEmpty()&&context().settings().getBoolean("archiveDetails")){
            try{
                String ids=join(new ArrayList<String>(map.keySet()),",");
                JSONArray details=source.rows(ArchiveQuery.byId(false,ids),Source.deadline());
                for(int i=0;i<details.length();i++){
                    JSONObject rawPost=details.optJSONObject(i);
                    JSONObject entry=rawPost==null?null:map.get(rawPost.optString("id"));
                    if(entry!=null)synchronized(this){Models.enrich(entry.getJSONObject("data"),rawPost);}
                }
            }catch(Exception unavailable){context().log().info("Imágenes y autores pendientes o sin datos");}
        }
        JSONArray out=new JSONArray();String last=null;
        for(JSONObject post:map.values()){out.put(post);last=post.getJSONObject("data").getString("name");}
        if(out.length()==0)throw new Source.Failure(502);
        context().log().info((copy.length()==0?"Vista pública":copy)+" · "+out.length()+" publicaciones");
        return pageList(out,last,group,pageIndex,count);
    }
    private JSONObject pageList(JSONArray out,String last,String group,int pageIndex,int count)throws Exception{
        String after=null;
        if(pageIndex+1<count&&last!=null){
            after=last;
            synchronized(this){
                pages.put(group+after,Integer.valueOf(pageIndex+1));
                if(pages.size()>32)pages.remove(pages.keySet().iterator().next());
            }
        }
        return Models.list(out,after);
    }
    private List<String> knownNames()throws Exception{
        List<String> names=communities("home");
        names.addAll(communities("popular"));
        synchronized(this){
            for(JSONObject post:posts.values())names.add(post.getJSONObject("data").getString("subreddit"));
        }
        return names;
    }
    private JSONObject message(String id,String title,String detail)throws Exception{
        JSONObject message=Models.post(id,"RedditRevival","/r/RedditRevival/comments/"+id+"/",title,detail,
            System.currentTimeMillis()/1000L,0,0);
        message.getJSONObject("data").put("author","RedditRevival").put("link_flair_text","Local");
        return message;
    }
    private JSONArray combined(String term,JSONObject communities,JSONObject links)throws Exception{
        // The 2.26.1 adapter allocates an extra "More" row above three communities.
        // It only renders the row if the first listing also carries an after cursor.
        JSONArray subs=Find.rows(communities);
        if(subs.length()>3){
            JSONArray first=new JSONArray();
            for(int i=0;i<3;i++)first.put(subs.get(i));
            String cursor=subs.getJSONObject(2).getJSONObject("data").getString("name");
            JSONArray remaining=new JSONArray();
            for(int i=3;i<subs.length();i++)remaining.put(subs.get(i));
            synchronized(this){
                moreResults.put(Find.fold(term)+"|"+cursor,Models.list(remaining,null));
                if(moreResults.size()>4)moreResults.remove(moreResults.keySet().iterator().next());
            }
            communities=Models.list(first,cursor);
        }
        // Reddit 2.26.1 counts the posts heading as one of the link slots.
        // A local footer keeps the last actual result visible, even for a single hit.
        JSONArray rows=Find.rows(links);
        if(rows.length()>0){
            JSONObject end=message("rrend","Reddit Revival · Fin de resultados",
                "Los resultados del lector pueden combinar copias del teléfono con vistas públicas. Para ver más, precisa la búsqueda.");
            remember(end,null);rows.put(end);
            links=Models.list(rows,null);
        }
        return new JSONArray().put(communities).put(links);
    }
    private static boolean validCommunity(String sub){
        return sub.matches("[A-Za-z0-9_]{1,32}");
    }

    private static void appendWebLink(JSONObject data,String field,String label,String url)throws Exception{
        String plain=Models.text(data,field,"");
        String markup=Models.text(data,field+"_html","");
        if(markup.trim().isEmpty())markup=Models.html(plain);
        data.put(field,plain+"\n\n["+label+"]("+url+")");
        data.put(field+"_html",markup+"<p><a href=\""+url.replace("&","&amp;")+"\">"+label+"</a></p>");
    }

    private static void addReplyLinks(JSONArray rows,String post,String sub)throws Exception{
        for(int i=0;i<rows.length();i++){
            JSONObject row=rows.optJSONObject(i);
            if(row==null || !"t1".equals(row.optString("kind")))continue;
            JSONObject comment=row.getJSONObject("data");
            String id=comment.optString("id");
            String community=Models.text(comment,"subreddit",sub);
            if(validCommunity(community) && id.matches("[a-z0-9]+") && !"rrpreview".equals(id)){
                String root=Media.BASE+"/go/"+community+"/"+post+"/"+id;
                appendWebLink(comment,"body","Responder en Reddit",root);
            }
            JSONObject replies=comment.optJSONObject("replies");
            if(replies!=null)addReplyLinks(replies.getJSONObject("data").getJSONArray("children"),post,community);
        }
    }

    private static void collectChildren(JSONArray rows,String link,LinkedHashSet<String> wanted,
                                        Map<String,JSONObject> found)throws Exception{
        for(int i=0;i<rows.length();i++){
            JSONObject c=rows.optJSONObject(i);
            if(c==null || !link.equals(c.optString("link_id")))continue;
            String id=c.optString("id");
            if(wanted.contains(id)&&!found.containsKey(id))found.put(id,c);
        }
    }

    private static JSONArray orderedChildren(LinkedHashSet<String> wanted,Map<String,JSONObject> found)throws Exception{
        JSONArray things=new JSONArray();
        // morechildren returns a flat list. A child can arrive in a different batch from its parent.
        while(!found.isEmpty()){
            int previous=found.size();
            for(Iterator<String> it=wanted.iterator();it.hasNext();){
                String id=it.next();
                JSONObject comment=found.get(id);
                if(comment==null)continue;
                String parent=comment.getString("parent_id");
                if(parent.startsWith("t1_")&&found.containsKey(parent.substring(3)))continue;
                things.put(Models.commentRow(comment));
                found.remove(id);
                it.remove();
            }
            if(previous==found.size())break; // Malformed cycles cannot be displayed.
        }
        return things;
    }

    private static LinkedHashSet<String> childIds(String ids){
        LinkedHashSet<String> wanted=new LinkedHashSet<String>();
        if(ids.length()>2200)return wanted;
        String[] parts=ids.toLowerCase(Locale.US).split(",",-1);
        if(parts.length>100)return wanted;
        for(String part:parts){
            String child=part.startsWith("t1_")?part.substring(3):part;
            if(!child.matches("[a-z0-9]{1,18}")){
                wanted.clear();
                break;
            }
            wanted.add(child);
        }
        return wanted;
    }

    private JSONObject moreChildren(Request r)throws Exception{
        String ids=q(r,"children"),link=q(r,"link_id");
        if("POST".equals(r.method())&&r.contentLength()<=8192){
            for(String field:Source.read(r.body(),8192).split("&")){
                int eq=field.indexOf('=');
                if(eq<0)continue;
                try{
                    if(field.startsWith("children="))ids=URLDecoder.decode(field.substring(eq+1),"UTF-8");
                    if(field.startsWith("link_id="))link=URLDecoder.decode(field.substring(eq+1),"UTF-8");
                }catch(IllegalArgumentException invalid){ids="";break;}
            }
        }
        link=link.toLowerCase(Locale.US);
        LinkedHashSet<String> wanted=childIds(ids);
        JSONArray things=new JSONArray();
        if(!test() && context().settings().getBoolean("archiveDetails") &&
                link.matches("t3_[a-z0-9]{1,18}")&&!wanted.isEmpty()){
            long deadline=Source.deadline();
            String postId=link.substring(3);
            Map<String,JSONObject> found=source.cachedComments(postId,wanted);
            JSONObject preview;
            synchronized(this){preview=replies.get(postId);}
            if(preview!=null&&preview.has("_rr_roots")){
                collectChildren(new JSONArray(preview.getString("_rr_roots")),link,wanted,found);
            }
            List<String> requested=new ArrayList<String>();
            for(String id:wanted)if(!found.containsKey(id))requested.add(id);
            List<ArchiveQuery> batches=new ArrayList<ArchiveQuery>();
            for(int start=0;start<requested.size();start+=25){
                List<String> batch=requested.subList(start,Math.min(start+25,requested.size()));
                ArchiveQuery query=ArchiveQuery.byId(true,join(batch,","));
                batches.add(query);
                source.prefetch(query);
            }
            for(ArchiveQuery query:batches){
                JSONArray rows;
                try{rows=source.rows(query,deadline);}
                catch(Exception unavailable){context().log().info("Respuestas adicionales no disponibles");continue;}
                collectChildren(rows,link,wanted,found);
            }
            things=orderedChildren(wanted,found);
        }
        if(things.length()>0)addReplyLinks(things,link.substring(3),"");
        return new JSONObject().put("json",new JSONObject().put("errors",new JSONArray()).put("data",new JSONObject().put("things",things)));
    }
    private JSONObject archivePosts(ArchiveQuery query,long deadline)throws Exception{
        JSONArray received=source.rows(query,deadline),out=new JSONArray();
        for(int i=0;i<received.length();i++){
            JSONObject d=received.getJSONObject(i);
            Models.fill(d);
            String body=Models.text(d,"selftext","");
            if(!body.isEmpty())d.put("selftext_html",Models.html(body));
            out.put(Models.row("t3",d));
        }
        return Models.list(out,null);
    }
    private synchronized JSONArray history(String term)throws Exception{
        String saved=context().storage().get("search-history");
        JSONArray old=saved==null?new JSONArray():new JSONArray(saved);
        if(term.isEmpty())return old;
        JSONArray latest=new JSONArray().put(term);
        for(int i=0;i<old.length()&&latest.length()<20;i++)
            if(!term.equalsIgnoreCase(old.optString(i)))latest.put(old.getString(i));
        context().storage().put("search-history",latest.toString());
        return latest;
    }
    private static String navigationTerm(String term){
        return term.replaceFirst("(?i)^(?:https://(?:www\\.)?reddit\\.com/|/)(?=(?:r|u|user)/)", "")
            .replaceFirst("(?i)^user/", "u/").replaceFirst("(?i)^(r/[a-z0-9_]{1,32}|u/[a-z0-9_-]{1,32})/$", "$1");
    }
    private Object search(Request r,String path,String sub,String key,String after)throws Exception{
        String term=Find.value(q(r,"q"));
        if(term.isEmpty())term=Find.value(q(r,"query"));
        term=navigationTerm(term);
        String types=q(r,"type");
        if(types.isEmpty())types=q(r,"types");
        boolean community=path.equals("/subreddits/search")||Find.has(types,"sr")||Find.has(types,"subreddit");
        boolean links=!community||Find.has(types,"link");
        boolean mixed=community&&links;
        boolean online=context().settings().getBoolean("searchPostsOnline");
        boolean expanded=!key.isEmpty()&&online;
        boolean named=Find.explicitSub(term);
        String filter=named?Find.communityTerm(term):sub;
        if(!validSub(filter))filter="";
        if(!after.isEmpty()&&community){
            JSONObject more;
            synchronized(this){more=moreResults.get(Find.fold(term)+"|"+after);}
            if(more!=null){
                context().log().info("Más comunidades · "+Find.rows(more).length());
                return mixed?new JSONArray().put(more).put(Models.empty()):more;
            }
        }
        if(!after.isEmpty()&&(!expanded||mixed))return mixed?new JSONArray().put(Models.empty()).put(Models.empty()):Models.empty();
        context().log().info(mixed?"Búsqueda combinada":community?"Búsqueda de comunidades":"Búsqueda de publicaciones");
        if(term.equalsIgnoreCase("!vivo")){
            if(!links)return Models.empty();
            JSONObject list=one(liveLink());
            return mixed?combined(term,Models.empty(),list):list;
        }
        if(term.equalsIgnoreCase("!login")||term.equalsIgnoreCase("!cuenta")){
            if(!links)return Models.empty();
            JSONObject card=localCard("rrweb","#cuenta","Abrir mi cuenta de Reddit",
                "Inicia sesión en la página oficial y vuelve con Atrás. El lector usa la misma ventana para abrir hilos y publicar.");
            JSONObject list=one(card);
            return mixed?combined(term,Models.empty(),list):list;
        }
        if(term.toLowerCase(Locale.US).matches("!publicar( .*|$)")){
            if(!links)return Models.empty();
            String where=term.substring(9).trim().replaceFirst("(?i)^/?r/","");
            if(where.isEmpty()&&validSub(sub))where=sub;
            boolean selected=validSub(where);
            JSONObject card=localCard("rrpost","#publicar"+(selected?"/"+where:""),
                selected?"Publicar en r/"+where:"Crear publicación",
                "Elige la comunidad y el tipo de publicación. Escribe y confirma en Reddit.");
            JSONObject list=one(card);
            return mixed?combined(term,Models.empty(),list):list;
        }
        if(term.equalsIgnoreCase("!historial")||term.equalsIgnoreCase("!borrarhistorial")||(term.isEmpty()&&links&&context().storage().get("search-history")!=null)){
            if(term.equalsIgnoreCase("!borrarhistorial"))context().storage().remove("search-history");
            JSONArray saved=history("");StringBuilder detail=new StringBuilder();
            for(int i=0;i<saved.length();i++)detail.append(saved.getString(i)).append("\n");
            JSONObject result=one(message("rrfind","Historial de búsquedas",saved.length()==0?"Historial vacío":detail.toString()));
            return mixed?combined(term,Models.empty(),result):result;
        }
        if(links&&!term.isEmpty()&&!term.startsWith("!")&&after.isEmpty())history(term);
        if(term.matches("(?i)u/[a-z0-9_-]{1,32}")){
            String user=term.substring(2);
            JSONObject results=Models.empty();
            if(links&&after.isEmpty()){
                LinkedHashMap<String,JSONObject> matches=new LinkedHashMap<String,JSONObject>();
                if(online&&context().settings().getBoolean("archiveDetails")){
                    try{Find.add(matches,archivePosts("author",user,""),"");}
                    catch(Exception unavailable){context().log().info("Perfil de archivo pendiente");}
                }
                synchronized(this){
                    for(JSONObject post:posts.values()){
                        JSONObject data=post.getJSONObject("data");
                        if(user.equalsIgnoreCase(data.optString("author")))matches.put(data.getString("id"),post);
                    }
                }
                results=Find.finish(matches,q(r,"sort"));
            }
            return mixed?combined(term,Models.empty(),results):results;
        }
        if(term.isEmpty()||"user".equals(types))return mixed?new JSONArray().put(Models.empty()).put(Models.empty()):
            community?Find.communities("",knownNames(),null,false):Models.empty();
        if(!links){
            if(expanded){
                try{return source.api("/subreddits/search","&q="+Source.param(term)+params(r,after),key);}
                catch(Exception unavailable){context().log().info("Comunidades locales");}
            }
            return Find.communities(term,knownNames(),null,true);
        }
        LinkedHashMap<String,JSONObject> items=new LinkedHashMap<String,JSONObject>();
        String folded=Find.fold(named?filter:term);
        String sort=q(r,"sort");
        JSONArray related=null;
        JSONObject api=null;
        boolean pending=false,missing=false;
        if(expanded){
            try{
                String endpoint=filter.isEmpty()?"/search":"/r/"+filter+"/search";
                api=(JSONObject)source.api(endpoint,"&q="+Source.param(term)+"&type=link"+params(r,after),key);
                if(!mixed)return api;
                Find.add(items,api,filter);
            }catch(Source.Pending loading){pending=true;}
            catch(Source.Failure failure){pending=failure.status==202;missing=!pending;}
            catch(Exception unavailable){missing=true;}
            if(!after.isEmpty())return Models.empty();
        }else if(online&&!redlisten()){
            List<String> scope=communities("popular");
            if(!filter.isEmpty()){scope.clear();scope.add(filter);}
            long deadline=Source.deadline();
            List<ArchiveQuery> queries=new ArrayList<ArchiveQuery>();
            for(String communityName:scope){
                ArchiveQuery query=ArchiveQuery.search(communityName,named?"":term);
                queries.add(query);
                source.prefetch(query);
            }
            for(ArchiveQuery query:queries){
                try{Find.add(items,archivePosts(query,deadline),filter);}
                catch(Source.Pending loading){pending=true;}
                catch(Exception unavailable){missing=true;}
            }
        }else if(online){
            if(context().settings().getBoolean("archiveDetails")){
                String candidate=filter.isEmpty()?term:filter;
                if(validSub(candidate)){
                    try{Find.add(items,archivePosts(ArchiveQuery.search(candidate,filter.isEmpty()||named?"":term),Source.deadline()),filter);}
                    catch(Exception unavailable){context().log().info("Búsqueda de archivo pendiente");}
                }
            }
            String topic=Find.slug(term);
            try{
                if(items.size()>=20){context().log().info("Página de búsqueda completa");}
                else if(named&&!filter.isEmpty()){
                    Find.add(items,preview(filter,"hot",false,"",0,1),filter);
                }else if(!topic.isEmpty()){
                    JSONObject raw=source.preview(topic,true);
                    related=raw.optJSONArray("top_communities");
                    Find.add(items,render(raw,topic,"hot",true,"",0,1),filter);
                }
            }catch(Source.Pending loading){pending=true;}
            catch(Source.Failure failure){pending=failure.status==202;missing=!pending;}
            catch(Exception unavailable){missing=true;}
        }
        // Always merge the phone's existing posts, even if an online lookup was slow or unavailable.
        if(!folded.isEmpty()&&api==null){
            String[] words=folded.split(" ");
            matchCached(items,words,filter);
            if(redlisten()&&items.size()<20){
                for(String name:new String[]{"android","aww","technology"}){
                    if(!filter.isEmpty()&&!filter.equalsIgnoreCase(name))continue;
                    if(items.size()>=10)continue;
                    try{
                        JSONObject saved=source.localCopy(name);
                        if(saved!=null)addCopy(items,saved,name,words,filter);
                    }catch(Exception ignored){}
                    if(items.size()>=20)break;
                }
            }
        }
        if(items.isEmpty()&&!online&&filter.isEmpty()){
            JSONObject help=message("rrfind","Sin publicaciones locales para esta búsqueda",
                "Si deseas buscar en Internet, abre PLE, toca Reddit Revival, activa Buscar publicaciones en línea y pulsa Save. Las consultas confirmadas se enviarán a la fuente seleccionada.");
            remember(help,null);items.put("rrfind",help);
        }
        if(items.isEmpty()&&(pending||missing)){
            JSONObject card=message("rrfind",pending?"La red tardó en responder · repite la búsqueda en unos segundos":
                "Sin resultados locales · no hay vista pública disponible",
                "Prueba otra palabra o escribe r/Android para abrir una comunidad. Las vistas públicas cubren una parte de Reddit.");
            remember(card,null);items.put("rrfind",card);
        }
        JSONObject result=Find.finish(items,sort);
        // Three communities can produce 75 candidates. Keep the 20 shown to the user in the post cache.
        if(online && !expanded)rememberListed(result);
        if(!mixed)return result;
        JSONObject communities=Find.communities(term,knownNames(),related,named);
        return combined(term,communities,result);
    }
    private void matchCached(Map<String,JSONObject> out,String[] words,String filter)throws Exception{
        List<JSONObject> copy;
        synchronized(this){copy=new ArrayList<JSONObject>(posts.values());}
        for(JSONObject row:copy){
            if(!Find.matches(row,words,filter))continue;
            String id=row.getJSONObject("data").getString("id");
            if(!out.containsKey(id))out.put(id,row);
        }
    }
    private void addCopy(Map<String,JSONObject> out,JSONObject saved,String sub,String[] words,String filter)throws Exception{
        String copy=saved.optString("_rr_copy","");
        for(String k:new String[]{"top_threads_this_week","newest_posts"}){
            JSONArray rows=saved.optJSONArray(k);
            if(rows==null)continue;
            for(int i=0;i<rows.length()&&i<10;i++){
                JSONObject raw=rows.optJSONObject(i);
                if(raw==null)continue;
                JSONObject row=Models.preview(raw,"https://redlisten.com/r/"+sub);
                if(row==null||!Find.matches(row,words,filter))continue;
                JSONObject data=row.getJSONObject("data");
                String id=data.getString("id");
                if(!sub.equalsIgnoreCase(data.getString("subreddit"))||out.containsKey(id))continue;
                if(!copy.isEmpty())data.put("title","["+copy+"] "+data.getString("title")).put("link_flair_text",copy);
                out.put(id,row);remember(row,Models.comment(raw));
                if(out.size()>=20)return;
            }
        }
    }
}
