package cl.revival.reddit;

import java.io.IOException;
import java.io.InputStream;
import java.net.CookieHandler;
import java.net.InetAddress;
import java.net.Socket;
import java.net.URL;
import java.util.Locale;
import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;

/** System resolver and HTTPS for public previews only. Never accepts a URL or a credential. */
final class PhoneHttps {
    private PhoneHttps(){}
    static String get(String slug,int sdk)throws IOException{
        if(!slug.matches("[a-z0-9_]{1,32}"))throw new Source.Failure(400);
        return fetch("r/"+slug,sdk);
    }
    static String topic(String slug,int sdk)throws IOException{
        if(!slug.matches("[a-z0-9][a-z0-9-]{0,47}"))throw new Source.Failure(400);
        return fetch("reddit/"+slug,sdk);
    }
    private static String fetch(String path,int sdk)throws IOException{
        if(sdk<16||CookieHandler.getDefault()!=null)throw new IOException("platform");
        URL target=java.net.URI.create("https://redlisten.com/"+path+"?format=json").toURL();
        HttpsURLConnection c=(HttpsURLConnection)target.openConnection();
        try{
            c.setConnectTimeout(5500);
            c.setReadTimeout(9000);
            c.setInstanceFollowRedirects(false);
            c.setUseCaches(false);
            c.setRequestMethod("GET");
            c.setRequestProperty("Accept","application/json");
            c.setRequestProperty("Accept-Encoding","identity");
            c.setRequestProperty("User-Agent",Source.AGENT);
            // Keep the default trust manager and hostname verifier. Only change the protocol on old Android.
            if(sdk<20)c.setSSLSocketFactory(new OldAndroidTls(c.getSSLSocketFactory()));
            int status=c.getResponseCode();
            if(status!=200)throw new Source.Failure(status,c.getHeaderField("Retry-After"));
            String type=c.getContentType();
            if(type==null||!type.toLowerCase(Locale.US).contains("json")||c.getContentLength()>98304)
                throw new Source.Failure(502);
            InputStream in=c.getInputStream();
            try{return Source.read(in,98304).trim();}
            finally{in.close();}
        }finally{c.disconnect();}
    }
    private static final class OldAndroidTls extends SSLSocketFactory {
        private final SSLSocketFactory base;
        OldAndroidTls(SSLSocketFactory base){this.base=base;}
        public String[] getDefaultCipherSuites(){return base.getDefaultCipherSuites();}
        public String[] getSupportedCipherSuites(){return base.getSupportedCipherSuites();}
        private Socket enable(Socket socket)throws IOException{
            try{
                SSLSocket ssl=(SSLSocket)socket;
                ssl.setEnabledProtocols(new String[]{"TLSv1.2"});
                return ssl;
            }catch(RuntimeException unsupported){
                socket.close();
                throw new IOException("TLS 1.2 unavailable",unsupported);
            }
        }
        public Socket createSocket()throws IOException{return enable(base.createSocket());}
        public Socket createSocket(Socket socket,String host,int port,boolean close)throws IOException{
            return enable(base.createSocket(socket,host,port,close));
        }
        public Socket createSocket(String host,int port)throws IOException{return enable(base.createSocket(host,port));}
        public Socket createSocket(InetAddress host,int port)throws IOException{return enable(base.createSocket(host,port));}
        public Socket createSocket(String host,int port,InetAddress addr,int local)throws IOException{
            return enable(base.createSocket(host,port,addr,local));
        }
        public Socket createSocket(InetAddress host,int port,InetAddress addr,int local)throws IOException{
            return enable(base.createSocket(host,port,addr,local));
        }
    }
}
