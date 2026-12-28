package cl.revival.twitter;

import java.io.*;
import java.net.URLEncoder;
import java.util.*;
import java.util.concurrent.*;
import net.ple.sdk.*;
import org.json.*;

/** Read public sources only. Never forwards client authorization, cookies, or credentials. */
final class PublicSource {
    static final String LINKA="https://patient-hall-2915.luizsgustavo76.workers.dev";
    static final String RSS="https://nitter.gq";
    static final String FX="https://api.fxtwitter.com/2";
    private final TweakContext ctx;
    private final Map<String, Long> cooldown=new HashMap<String, Long>();
    private volatile List<String> trends=Collections.emptyList();
    private long trendsUntil;
    PublicSource(TweakContext ctx){this.ctx=ctx;}
    static String enc(String s)throws Exception{return URLEncoder.encode(s,"UTF-8");}
    static class Unavailable extends IOException {
        final int status;
        Unavailable(int status){super("Public source HTTP "+status);this.status=status;}
    }
    String fetch(String url,String accept)throws Exception{
        String host=MediaUrls.host(url);
        synchronized(cooldown){Long until=cooldown.get(host);if(until!=null&&until>System.currentTimeMillis())throw new Unavailable(503);}
        UpstreamResponse r=null;
        try{
            r=ctx.upstream().execute(UpstreamRequest.get(url).header("Accept",accept).header("User-Agent","TwitterRevival-PLE/0.1"));
            int code=r.statusCode();
            if(code<200||code>=300){
                if(code==401||code==403||code==429||code>=500){
                    synchronized(cooldown){cooldown.put(host,System.currentTimeMillis()+(code==429?300000:60000));}
                }
                throw new Unavailable(code);
            }
            return new String(readBounded(r.body(),1536*1024),"UTF-8");
        }catch(IOException e){
            if(!(e instanceof Unavailable))synchronized(cooldown){cooldown.put(host,System.currentTimeMillis()+60000);}
            throw e;
        }finally{if(r!=null)r.close();}
    }
    static byte[] readBounded(InputStream in,int limit)throws IOException{
        ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] buf=new byte[8192];int n;
        if(in==null)throw new IOException("Empty response");
        while((n=in.read(buf))!=-1){if(out.size()+n>limit)throw new IOException("Response too large");out.write(buf,0,n);}
        return out.toByteArray();
    }
    List<TweetItem> search(String q)throws Exception{
        ArrayList<TweetItem> out=new ArrayList<TweetItem>();boolean answered=false;Exception last=null;
        try{
            String s=fetch(LINKA+"/feed/twitter/search?q="+enc(q)+"&limit=20","application/json");
            Object root=new JSONTokener(s).nextValue();
            if(!(root instanceof JSONArray)&&!(root instanceof JSONObject))throw new IOException("Invalid feed");
            if(root instanceof JSONObject&&!((JSONObject)root).has("posts")&&!((JSONObject)root).has("data")&&!((JSONObject)root).has("items")&&!((JSONObject)root).has("unique_id"))throw new IOException("Invalid feed");
            out.addAll(TweetSearch.filter(LinkaFeedParser.parse(s,LINKA),q));answered=true;
        }catch(Exception e){last=e;}
        if(out.size()<12&&ctx.settings().getBoolean("rssFallback"))try{
            String s=fetch(TweetSearch.rssUrl(RSS,q),"application/rss+xml, application/xml");
            out.addAll(TweetSearch.filter(RssFeedParser.parse(s,RSS,""),q));answered=true;
        }catch(Exception e){last=e;}
        if(!answered)throw last==null?new IOException("Search unavailable"):last;
        return unique(out);
    }
    List<TweetItem> discover(int round,List<TweetItem> history)throws Exception{
        ArrayList<TweetItem> out=new ArrayList<TweetItem>();boolean answered=false;Exception last=null;
        // Do not let a slow RSS/API server consume the engine's 30s handler deadline.
        // At most three small requests in flight; keep any partial successful responses.
        List<String> topics=HomeDiscovery.queries(round,new ArrayList<String>(trends),history);
        ExecutorService pool=Executors.newFixedThreadPool(Math.min(3,topics.size()));
        CompletionService<List<TweetItem>> jobs=new ExecutorCompletionService<List<TweetItem>>(pool);
        long deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(18);
        try{
            for(final String q:topics)jobs.submit(new Callable<List<TweetItem>>(){public List<TweetItem> call()throws Exception{return search(q);}});
            for(int i=0;i<topics.size();i++){
                long remaining=deadline-System.nanoTime();if(remaining<=0)break;
                Future<List<TweetItem>> f=jobs.poll(remaining,TimeUnit.NANOSECONDS);if(f==null)break;
                try{out.addAll(f.get());answered=true;}catch(ExecutionException e){Throwable cause=e.getCause();last=cause instanceof Exception?(Exception)cause:e;}
            }
        }finally{pool.shutdownNow();}
        if(!answered)throw last==null?new IOException("Discovery unavailable"):last;
        return HomeDiscovery.mix(unique(out),null);
    }
    synchronized List<String> trends(){
        if(System.currentTimeMillis()<trendsUntil)return new ArrayList<String>(trends);
        trendsUntil=System.currentTimeMillis()+600000;
        try{
            JSONObject root=PublicSocial.response(fetch(FX+"/trends?type=trending&count=20","application/json"));
            JSONArray a=root.optJSONArray("trends");ArrayList<String> next=new ArrayList<String>();
            if(a!=null)for(int i=0;i<Math.min(20,a.length());i++){
                String q=HomeDiscovery.safeTopic(PublicSocial.str(a.optJSONObject(i),"name"));
                if(q.length()>0&&!next.contains(q))next.add(q);
            }
            trends=next;
        }catch(Exception ignored){}
        return new ArrayList<String>(trends);
    }
    PublicSocial.Profile profile(String h)throws Exception{
        h=PublicSocial.handle(h);if(h.length()==0)throw new IOException("Invalid handle");
        return PublicSocial.profile(PublicSocial.response(fetch(FX+"/profile/"+h,"application/json")).optJSONObject("user"),h);
    }
    PublicSocial.Page timeline(String h,String cursor)throws Exception{
        h=PublicSocial.handle(h);if(h.length()==0)throw new IOException("Invalid handle");
        String path=FX+"/profile/"+h+"/statuses?count=20&with_replies=1";
        if(cursor.length()>0)path+="&cursor="+enc(cursor);
        try{return PublicSocial.timeline(fetch(path,"application/json"),h);}
        catch(Exception ex){
            if(cursor.length()>0)throw ex;
            if(ex instanceof Unavailable&&(((Unavailable)ex).status==401||((Unavailable)ex).status==403||((Unavailable)ex).status==429))throw ex;
            PublicSocial.Page p=new PublicSocial.Page();boolean answered=false;
            try{p.items.addAll(LinkaFeedParser.parse(fetch(LINKA+"/feed/twitter?user="+enc(h)+"&limit=20","application/json"),LINKA));answered=true;}catch(Exception ignored){}
            if(p.items.isEmpty()&&ctx.settings().getBoolean("rssFallback"))try{
                p.items.addAll(RssFeedParser.parse(fetch(RSS+"/"+h+"/rss","application/rss+xml, application/xml"),RSS,h));answered=true;
            }catch(Exception ignored){}
            if(!answered)throw ex;
            ArrayList<TweetItem> keep=new ArrayList<TweetItem>();
            for(TweetItem t:unique(p.items))if(h.equalsIgnoreCase(MediaUrls.handle(t)))keep.add(t);
            p.items.clear();p.items.addAll(keep);return p;
        }
    }
    JSONObject status(String id)throws Exception{
        if(!id.matches("[0-9]{1,19}"))throw new IOException("Invalid status ID");
        JSONObject root=PublicSocial.response(fetch(FX+"/status/"+id,"application/json"));
        JSONObject s=root.optJSONObject("status");if(s==null)s=root.optJSONObject("tweet");
        if(s==null||!id.equals(PublicSocial.str(s,"id")))throw new IOException("Status mismatch");
        return s;
    }
    JSONObject conversation(String id,String cursor)throws Exception{
        if(!id.matches("[0-9]{1,19}"))throw new IOException("Invalid status ID");
        return PublicSocial.response(fetch(FX+"/conversation/"+id+(cursor.length()>0?"?cursor="+enc(cursor):""),"application/json"));
    }
    static List<TweetItem> unique(List<TweetItem> list){
        LinkedHashMap<String,TweetItem> m=new LinkedHashMap<String,TweetItem>();
        for(TweetItem t:list){String id=MediaUrls.statusId(t);if(validId(id)&&MediaUrls.handle(t).length()>0&&!m.containsKey(id))m.put(id,t);}
        ArrayList<TweetItem> out=new ArrayList<TweetItem>(m.values());Collections.sort(out,new Comparator<TweetItem>(){
            public int compare(TweetItem a,TweetItem b){long x=Long.parseLong(MediaUrls.statusId(a)),y=Long.parseLong(MediaUrls.statusId(b));return x==y?0:x>y?-1:1;}
        });return out;
    }
    static boolean validId(String id){try{return id!=null&&id.matches("[0-9]{1,19}")&&Long.parseLong(id)>0;}catch(Exception e){return false;}}
}
