package cl.revival.reddit;

import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import net.ple.sdk.Response;

/**
 * Volley consumes a complete JSON response, but its socket has a short idle timeout.
 * Send legal leading JSON whitespace while the original request is still open. The
 * engine buffers 8192 bytes, so a smaller pulse would stay inside PLE on KitKat.
 */
final class FeedStream extends InputStream {
    interface Render { String listing(String page) throws Exception; }
    private final FutureTask<String> pending;
    private final Render render;
    private final long deadline;
    private byte[] json;
    private boolean started,closed;
    private int position;
    FeedStream(FutureTask<String> task,Render callback,int maxMillis){
        pending=task;render=callback;
        deadline=System.nanoTime()+TimeUnit.MILLISECONDS.toNanos(maxMillis);
    }
    Response response(){
        return Response.stream(200,"application/json; charset=utf-8",this,-1).header("Cache-Control","no-store");
    }
    @Override public int read()throws IOException{
        byte[] single=new byte[1];
        return read(single,0,1)==-1?-1:single[0]&255;
    }
    @Override public int read(byte[] buf,int off,int len)throws IOException{
        if(off<0||len<0||off>buf.length-len)throw new IndexOutOfBoundsException();
        if(len==0)return 0;
        if(closed)return -1;
        if(json==null){
            String page=null;
            long left=deadline-System.nanoTime();
            if(left>0 && !pending.isCancelled()){
                try{
                    long tick=started?TimeUnit.MILLISECONDS.toNanos(1000):0;
                    page=pending.get(Math.min(tick,left),TimeUnit.NANOSECONDS);
                }catch(TimeoutException waiting){
                    if(deadline-System.nanoTime()>0){
                        started=true;
                        int n=Math.min(len,8192);
                        Arrays.fill(buf,off,off+n,(byte)' ');
                        return n;
                    }
                }catch(InterruptedException stopped){
                    Thread.currentThread().interrupt();
                    throw new IOException("interrupted");
                }catch(Exception unavailable){/* Show the last saved page below. */}
            }
            try{
                if(pending.isCancelled())json=Models.empty().toString().getBytes("UTF-8");
                else json=render.listing(page).getBytes("UTF-8");
            }catch(Exception e){throw new IOException("feed",e);}
        }
        if(position==json.length)return -1;
        int n=Math.min(len,json.length-position);
        System.arraycopy(json,position,buf,off,n);position+=n;
        return n;
    }
    @Override public void close(){
        // One UI request may disappear while other screens still share the download.
        closed=true;json=null;
    }
}
