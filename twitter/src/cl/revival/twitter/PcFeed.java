package cl.revival.twitter;

import java.io.*;
import java.util.*;

/** User-provided public API response copied over ADB; never a credential.
 * Only the named app-specific external directory, with bounded parsing and expiry. */
final class PcFeed {
    static final long TTL=7L*24*60*60*1000;
    private PcFeed(){}
    static File file(){
        String root=System.getenv("EXTERNAL_STORAGE");
        return new File(root==null?"/sdcard":root,"Android/data/net.ple.manager/files/TwitterRevival/home.json");
    }
    static List<TweetItem> read(File f,long now)throws Exception{
        long m=f.lastModified();
        if(!f.isFile()||m<=0||m>now+300000L||now-m>TTL||f.length()>1536*1024||
            !f.getCanonicalFile().getParentFile().equals(f.getParentFile().getCanonicalFile()))
            return Collections.emptyList();
        FileInputStream in=new FileInputStream(f);
        try{return WeirSource.parse(new String(PublicSource.readBounded(in,1536*1024),"UTF-8")).items;}
        finally{in.close();}
    }
}
