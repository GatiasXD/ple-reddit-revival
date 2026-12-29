package cl.revival.twitter;

import java.io.*;
import java.net.*;
import javax.net.ssl.*;

/** Alternative Android resolver/HTTPS transport for the exact documented Weir origin.
 * No certificate/hostname bypass, redirects, cookies, global settings or arbitrary URL. */
final class PhoneWeir {
    static final class Reply {
        final int code;final String body;
        Reply(int code,String body){this.code=code;this.body=body;}
    }
    static Reply request(String path,String key,String json,int sdk)throws IOException{
        if(!("/v1/whoami".equals(path)||"/v1/x/search".equals(path)))throw new IOException("Unsupported provider path");
        if(sdk<19||CookieHandler.getDefault()!=null)throw new IOException("Direct HTTPS unavailable");
        HttpsURLConnection c=(HttpsURLConnection)new URL("https://api.weirapp.io"+path).openConnection();
        try{
            c.setConnectTimeout(6000);c.setReadTimeout(15000);c.setUseCaches(false);
            c.setInstanceFollowRedirects(false);
            c.setRequestProperty("Accept","application/json");
            c.setRequestProperty("Accept-Encoding","identity");
            c.setRequestProperty("Connection","close");
            c.setRequestProperty("Authorization","Bearer "+key);
            if(sdk<20)c.setSSLSocketFactory(new Tls12(c.getSSLSocketFactory()));
            if(json!=null){
                byte[] data=json.getBytes("UTF-8");
                c.setRequestMethod("POST");c.setDoOutput(true);
                c.setRequestProperty("Content-Type","application/json");
                c.setFixedLengthStreamingMode(data.length);
                OutputStream out=c.getOutputStream();try{out.write(data);}finally{out.close();}
            }else c.setRequestMethod("GET");
            int code=c.getResponseCode();
            if(code!=200)return new Reply(code,"");
            InputStream in=c.getInputStream();try{return new Reply(code,new String(PublicSource.readBounded(in,1536*1024),"UTF-8"));}finally{in.close();}
        }finally{c.disconnect();}
    }
    private static final class Tls12 extends SSLSocketFactory{
        final SSLSocketFactory base;
        Tls12(SSLSocketFactory b){base=b;}
        public String[] getDefaultCipherSuites(){return base.getDefaultCipherSuites();}
        public String[] getSupportedCipherSuites(){return base.getSupportedCipherSuites();}
        Socket enable(Socket s)throws IOException{
            try{((SSLSocket)s).setEnabledProtocols(new String[]{"TLSv1.2"});return s;}
            catch(RuntimeException e){s.close();throw new IOException("TLS 1.2 unavailable",e);}
        }
        public Socket createSocket()throws IOException{return enable(base.createSocket());}
        public Socket createSocket(Socket s,String host,int port,boolean auto)throws IOException{return enable(base.createSocket(s,host,port,auto));}
        public Socket createSocket(String host,int port)throws IOException{return enable(base.createSocket(host,port));}
        public Socket createSocket(InetAddress host,int port)throws IOException{return enable(base.createSocket(host,port));}
        public Socket createSocket(String host,int port,InetAddress local,int localPort)throws IOException{return enable(base.createSocket(host,port,local,localPort));}
        public Socket createSocket(InetAddress host,int port,InetAddress local,int localPort)throws IOException{return enable(base.createSocket(host,port,local,localPort));}
    }
}
