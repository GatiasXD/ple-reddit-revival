package cl.revival.twitter;

import java.io.*;
import java.util.*;
import net.ple.sdk.*;
import org.json.*;

/** Opt-in read-only X search. The sole credential is a user-owned Weir key.
 * Never use client credentials or log response bodies, keys or query strings. */
final class WeirSource {
    static final String ENDPOINT="https://api.weirapp.io/v1/x/search";
    static final String BUDGET="weir-budget-v1";
    static final int PAGE_SIZE=20, MAX_MONTH=1800;
    private final TweakContext ctx;
    private long pauseUntil=0,verifiedUntil;
    private volatile boolean phoneTransport;
    static final String IDENTITY="https://api.weirapp.io/v1/whoami";
    WeirSource(TweakContext ctx){this.ctx=ctx;}
    String key(){String s=ctx.settings().getString("weirKey");return s==null?"":s.trim();}
    boolean configured(){return !key().isEmpty();}
    static String month(){
        Calendar c=Calendar.getInstance(TimeZone.getTimeZone("UTC"));
        return c.get(Calendar.YEAR)+"-"+(c.get(Calendar.MONTH)+1);
    }
    // Reserve the maximum per documented search (1 + up to 20 posts) before
    // sending. Persist reservations; even ambiguous timeouts count against our cap.
    private synchronized void reserve()throws Exception{
        if(System.currentTimeMillis()<pauseUntil)throw new PublicSource.Unavailable(429);
        String m=month();String raw=ctx.storage().get(BUDGET);
        int used=0;
        if(raw!=null&&raw.startsWith(m+":"))try{used=Integer.parseInt(raw.substring(m.length()+1));}catch(NumberFormatException e){used=MAX_MONTH;}
        if(used<0||used>MAX_MONTH-PAGE_SIZE-1){
            ctx.log().warn("Weir: límite mensual local alcanzado. Se conserva la caché.");
            throw new PublicSource.Unavailable(402);
        }
        ctx.storage().put(BUDGET,m+":"+(used+PAGE_SIZE+1));
    }
    private synchronized void pause(long ms){pauseUntil=Math.max(pauseUntil,System.currentTimeMillis()+ms);}
    private PhoneWeir.Reply engine(String path,String secret,String json)throws IOException{
        String url="https://api.weirapp.io"+path;
        UpstreamRequest request=json==null?UpstreamRequest.get(url):UpstreamRequest.postJson(url,json);
        UpstreamResponse response=ctx.upstream().execute(request.header("Authorization","Bearer "+secret).header("Accept","application/json"));
        try{
            int code=response.statusCode();
            return new PhoneWeir.Reply(code,code==200?new String(PublicSource.readBounded(response.body(),1536*1024),"UTF-8"):"");
        }finally{response.close();}
    }
    /** Free preflight; the POST is sent on exactly one known-good transport. */
    private synchronized void verify(String secret)throws Exception{
        if(System.currentTimeMillis()<pauseUntil)throw new PublicSource.Unavailable(429);
        if(System.currentTimeMillis()<verifiedUntil)return;
        PhoneWeir.Reply reply=null;
        phoneTransport=false;
        if(ctx.settings().getBoolean("androidNetwork")){
            try{
                reply=PhoneWeir.request("/v1/whoami",secret,null,ctx.deviceSdkInt());
                phoneTransport=true;
            }catch(IOException e){ctx.log().warn("Weir comprobación Android: "+e.getClass().getSimpleName()+"; intentando DNS/TLS de PLE.");}
        }
        if(reply==null)try{reply=engine("/v1/whoami",secret,null);}
        catch(IOException e){pause(60000);ctx.log().warn("Weir comprobación PLE: "+e.getClass().getSimpleName());throw e;}
        ctx.log().info("Weir comprobación de clave: HTTP "+reply.code+" · "+(phoneTransport?"red Android":"red PLE"));
        if(reply.code!=200){pause(reply.code==401||reply.code==403?3600000:60000);throw new PublicSource.Unavailable(reply.code);}
        JSONObject identity=new JSONObject(reply.body).optJSONObject("data");
        JSONArray scopes=identity==null?null:identity.optJSONArray("scopes");
        if(scopes==null){pause(60000);throw new IOException("Invalid Weir identity");}
        boolean read=false;for(int i=0;i<scopes.length();i++){String x=scopes.optString(i,"");if("read:x".equals(x)||"read:social".equals(x))read=true;}
        if(!read){ctx.log().warn("Weir: clave válida pero falta permiso read:x.");pause(3600000);throw new PublicSource.Unavailable(403);}
        ctx.log().info("Weir: clave válida, permiso de lectura X confirmado.");
        verifiedUntil=System.currentTimeMillis()+600000;
    }
    static String text(JSONObject o,String k){return PublicSocial.str(o,k);}
    static PublicSocial.Page parse(String body)throws Exception{
        JSONObject root=new JSONObject(body);
        JSONArray data=root.optJSONArray("data");
        if(data==null)throw new IOException("Invalid Weir data");
        PublicSocial.Page page=new PublicSocial.Page();
        for(int i=0;i<Math.min(data.length(),100);i++){
            JSONObject p=data.optJSONObject(i);if(p==null)continue;
            JSONObject a=p.optJSONObject("author");
            String h=PublicSocial.handle(text(a,"username")),id=text(p,"id"),bodyText=text(p,"text");
            if(h.length()==0||!PublicSource.validId(id)||bodyText.length()==0)continue;
            TweetItem t=new TweetItem();t.uniqueId=id;t.accountId=h;t.username=text(a,"name");
            if(t.username.isEmpty())t.username=h;
            t.textPost=bodyText;t.originalUrl="https://x.com/"+h+"/status/"+id;
            try{t.publishedAt=(Long.parseLong(id)>>22)+1288834974657L;}catch(Exception ignored){}
            // Optional media/avatar fields may be absent. Never guess an image or MP4.
            t.avatarUrl=TwitterRevival.allowed(text(a,"profileImageUrl"),false);
            if(t.avatarUrl.isEmpty())t.avatarUrl=TwitterRevival.allowed(text(a,"avatarUrl"),false);
            t.mediaUrl=TwitterRevival.allowed(text(p,"mediaUrl"),false);
            t.thumbnailUrl=TwitterRevival.allowed(text(p,"thumbnailUrl"),false);
            t.videoUrl=TwitterRevival.allowed(text(p,"videoUrl"),true);
            t.mediaType=t.videoUrl.isEmpty()?"":"video";
            page.items.add(t);
        }
        JSONObject meta=root.optJSONObject("meta");page.cursor=text(meta,"nextCursor");
        if(page.cursor.length()>2048)page.cursor="";
        List<TweetItem> unique=PublicSource.unique(page.items);page.items.clear();page.items.addAll(unique);
        return page;
    }
    PublicSocial.Page query(String q,String cursor)throws Exception{
        String secret=key();
        if(!secret.matches("[A-Za-z0-9_.~-]{8,256}")){
            ctx.log().warn("Weir: añade una clave API válida en los ajustes del tweak.");
            throw new PublicSource.Unavailable(401);
        }
        JSONObject body=new JSONObject().put("query",q).put("sort","latest").put("limit",PAGE_SIZE);
        if(cursor!=null&&!cursor.isEmpty())body.put("cursor",cursor);
        verify(secret);
        reserve();
        try{
            String json=body.toString();
            // Do not retry a billed POST on another transport after an uncertain outcome.
            PhoneWeir.Reply response=phoneTransport?PhoneWeir.request("/v1/x/search",secret,json,ctx.deviceSdkInt()):engine("/v1/x/search",secret,json);
            int status=response.code;
            if(status!=200){
                if(status==401||status==403||status==402)pause(3600000);
                else if(status==429)pause(300000);else pause(60000);
                ctx.log().warn("Weir búsqueda: HTTP "+status+(status==401||status==403?" · revisa la clave y permisos":status==402?" · créditos agotados":status==429?" · límite temporal":""));
                throw new PublicSource.Unavailable(status);
            }
            JSONObject root=new JSONObject(response.body);JSONArray received=root.optJSONArray("data");
            PublicSocial.Page page=parse(response.body);
            ctx.log().info("Weir búsqueda: HTTP 200 · "+(received==null?0:received.length())+" recibidos, "+page.items.size()+" válidos.");
            return page;
        }catch(Exception e){
            if(!(e instanceof PublicSource.Unavailable)){synchronized(this){verifiedUntil=0;}pause(60000);ctx.log().warn("Weir: fallo de conexión o respuesta no válida ("+e.getClass().getSimpleName()+").");}
            throw e;
        }
    }
    static String homeQuery(List<String> topics){
        StringBuilder b=new StringBuilder("(");
        for(String topic:topics){
            String t=HomeDiscovery.safeTopic(topic);if(t.isEmpty())continue;
            if(b.length()>1)b.append(" OR ");
            b.append('"').append(t).append('"');
        }
        if(b.length()==1)b.append("noticias OR gaming OR music");
        return b.append(")").toString();
    }
    List<TweetItem> search(String q)throws Exception{
        String h=TweetSearch.profile(q);
        PublicSocial.Page p=query(h.isEmpty()?q:"from:"+h,"");
        return PublicSource.unique(TweetSearch.filter(p.items,q));
    }
}
