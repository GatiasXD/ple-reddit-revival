package cl.revival.reddit;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.zip.CRC32;
import java.util.zip.DeflaterOutputStream;
import net.ple.sdk.Response;
import net.ple.sdk.TweakContext;
import net.ple.sdk.UpstreamRequest;
import net.ple.sdk.UpstreamResponse;
import org.json.JSONObject;

/** Lazy public profile lookups, independent of the feed and limited to two at a time. */
final class Icons {
    private static final class Hit {
        final long expires;
        final String url;
        Hit(String value){url=value;expires=System.currentTimeMillis()+(value.isEmpty()?300000:3600000);}
    }
    private final TweakContext ctx;
    private final LinkedHashMap<String,Hit> cache=new LinkedHashMap<String,Hit>(64,.75f,true);
    private final LinkedHashMap<String,FutureTask<String>> active=new LinkedHashMap<String,FutureTask<String>>();
    private long blocked;
    private int generation;
    Icons(TweakContext ctx){this.ctx=ctx;}
    synchronized void clear(){
        generation++;
        for(FutureTask<String> task:new java.util.ArrayList<FutureTask<String>>(active.values()))task.cancel(true);
        active.clear();cache.clear();blocked=0;
    }
    private String lookup(boolean user,String name,int gen)throws Exception{
        String url="https://www.reddit.com/"+(user?"user/":"r/")+name+"/about.json?raw_json=1";
        UpstreamResponse response=ctx.upstream().execute(UpstreamRequest.get(url)
            .header("Accept","application/json").header("User-Agent",Source.AGENT));
        try{
            int code=response.statusCode();
            if(code==429||code==403||code==401||code>=500){
                long seconds=code==429?120:300;
                String retry=response.header("Retry-After");
                if(code==429&&retry!=null&&retry.matches("[0-9]{1,8}"))seconds=Math.max(seconds,Long.parseLong(retry));
                synchronized(this){if(generation==gen)blocked=Math.max(blocked,System.currentTimeMillis()+seconds*1000L);}
            }
            String type=response.header("Content-Type");
            if(code!=200||type==null||!type.toLowerCase(Locale.US).contains("json")||response.contentLength()>98304)return "";
            String json=Source.read(response.body(),98304);
            Source.boundDepth(json);
            JSONObject profile=new JSONObject(json).getJSONObject("data");
            if(!name.equalsIgnoreCase(profile.optString(user?"name":"display_name"))||profile.optBoolean("over18")||
                    profile.optBoolean("over_18")||profile.optBoolean("quarantine"))return "";
            return Media.profileIcon(profile,user);
        }finally{response.close();}
    }
    private String find(final boolean user,final String name,boolean cachedOnly){
        final String key=(user?"u/":"r/")+name.toLowerCase(Locale.US);
        FutureTask<String> job;
        synchronized(this){
            long now=System.currentTimeMillis();
            Hit cached=cache.get(key);
            if(cached!=null&&cached.expires>now)return cached.url;
            if(cachedOnly)return "";
            job=active.get(key);
            if(job==null){
                if(active.size()>=2||blocked>now)return "";
                final int gen=generation;
                job=new FutureTask<String>(new Callable<String>(){
                    public String call(){
                        String value="";
                        try{value=lookup(user,name,gen);}
                        catch(Exception failed){
                            synchronized(Icons.this){
                                if(gen==generation)blocked=Math.max(blocked,System.currentTimeMillis()+30000);
                            }
                        }
                        synchronized(Icons.this){
                            if(gen==generation){
                                cache.put(key,new Hit(value));
                                if(cache.size()>96)cache.remove(cache.keySet().iterator().next());
                            }
                        }
                        return value;
                    }
                }){
                    protected void done(){synchronized(Icons.this){if(active.get(key)==this)active.remove(key);}}
                };
                active.put(key,job);
                Thread worker=new Thread(job,"Revival-icon");
                worker.setDaemon(true);worker.start();
            }
        }
        try{return job.get(650,TimeUnit.MILLISECONDS);}
        catch(InterruptedException stop){Thread.currentThread().interrupt();}
        catch(Exception late){/* The initial is available immediately and the real URL can be cached. */}
        return "";
    }

    Response get(boolean user,String name,boolean cachedOnly)throws Exception{
        if(Media.icon(user,name).isEmpty())return Response.status(404);
        if(!ctx.settings().getBoolean("selftest")&&ctx.settings().getBoolean("publicIcons")&&
                !name.equalsIgnoreCase("RedditRevival")){
            String real=find(user,name,cachedOnly);
            if(!real.isEmpty())return Response.status(302).header("Location",real).header("Cache-Control","private, max-age=1800");
        }
        return Response.bytes(200,"image/png",initial(name,user)).header("Cache-Control","private, max-age=15");
    }

    // 5x7 glyphs at 4x scale. No Android Bitmap allocation or font loading per list item.
    private static final String[] GLYPHS={
        "0e11111f111111","1e11111e11111e","0f10101010100f","1e11111111111e",
        "1f10101e10101f","1f10101e101010","0f10101711110f","1111111f111111",
        "1f04040404041f","0702020212120c","11121418141211","1010101010101f",
        "111b1515111111","11191513111111","0e11111111110e","1e11111e101010",
        "0e11111115120d","1e11111e141211","0f10100e01011e","1f040404040404",
        "1111111111110e","11111111110a04","1111111515150a","11110a040a1111",
        "11110a04040404","1f01020408101f","0e11131519110e","040c040404040e",
        "0e11010204081f","1e01010e01011e","02060a121f0202","1f101e0101110e",
        "0610101e11110e","1f010204080808","0e11110e11110e","0e11110f01020c","0e110102040004"};
    private static final int[] PALETTE={0x276197,0x9b3d5c,0x277362,0x644b96,0x9b4d25,0x126779,0x375581};
    static byte[] initial(String name,boolean user)throws Exception{
        int i="ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789".indexOf(Character.toUpperCase(name.charAt(0)));
        String glyph=GLYPHS[i<0?36:i];
        int color=PALETTE[((name.toLowerCase(Locale.US).hashCode()+(user?0:3))&0x7fffffff)%PALETTE.length];
        ByteArrayOutputStream png=new ByteArrayOutputStream(400),rows=new ByteArrayOutputStream(400);
        DataOutputStream data=new DataOutputStream(png);
        data.writeLong(0x89504e470d0a1a0aL);
        chunk(data,"IHDR",new byte[]{0,0,0,48,0,0,0,48,8,3,0,0,0});
        chunk(data,"PLTE",new byte[]{0,0,0,(byte)(color>>16),(byte)(color>>8),(byte)color,-1,-1,-1});
        chunk(data,"tRNS",new byte[]{0});
        DeflaterOutputStream zip=new DeflaterOutputStream(rows);
        byte[] line=new byte[49];
        for(int y=0;y<48;y++){
            int gy=(y-10)/4, bits=y>=10&&y<38?Integer.parseInt(glyph.substring(gy*2,gy*2+2),16):0;
            for(int x=0;x<48;x++){
                int a=2*x-47,b=2*y-47;
                boolean ink=x>=14&&x<34&&(bits&(16>>((x-14)/4)))!=0;
                line[x+1]=(byte)(a*a+b*b>2304?0:ink?2:1);
            }
            zip.write(line);
        }
        zip.close();chunk(data,"IDAT",rows.toByteArray());chunk(data,"IEND",new byte[0]);
        return png.toByteArray();
    }
    private static void chunk(DataOutputStream out,String name,byte[] body)throws Exception{
        byte[] type=name.getBytes("US-ASCII");
        CRC32 crc=new CRC32();crc.update(type);crc.update(body);
        out.writeInt(body.length);out.write(type);out.write(body);out.writeInt((int)crc.getValue());
    }
}
