package cl.revival.reddit.viewer;

import java.net.URI;
import java.util.Locale;

/** The only exported entry point opens the local reader, never an arbitrary URL. */
final class Navigation {
    static final String LOCAL="reddit-revival.invalid";
    static final String HOME="https://"+LOCAL+"/";
    static String host(String url) {
        try {
            if (url==null || url.length()>8192 || url.indexOf('\\')>=0) return "";
            URI u=new URI(url);
            if(!"https".equalsIgnoreCase(u.getScheme())||u.getHost()==null||u.getUserInfo()!=null||
               u.getPort()!=-1||!u.getHost().equalsIgnoreCase(u.getRawAuthority()))return "";
            return u.getHost().toLowerCase(Locale.US);
        } catch (Exception ignored) {return "";}
    }
    static boolean allowed(String url) {
        String h=host(url);
        return h.equals(LOCAL)||h.equals("reddit.com")||h.equals("old.reddit.com")||h.equals("www.reddit.com")||
            h.equals("accounts.reddit.com")||h.equals("i.redd.it")||h.equals("preview.redd.it")||
            h.equals("external-preview.redd.it")||h.equals("v.redd.it");
    }
    static String entry(String url) {
        if(!LOCAL.equals(host(url)))return HOME;
        URI u=URI.create(url);
        String f=u.getRawFragment(),p=u.getRawPath();
        if(u.getRawQuery()!=null)return HOME;
        if((p.isEmpty()||p.equals("/")) && (f==null||f.matches("cuenta|publicar(/[a-zA-Z0-9_]{1,32})?|hilo/[a-z0-9]{1,18}")))
            return f==null?HOME:HOME+"#"+f;
        if(p.matches("/go/[a-zA-Z0-9_]{1,32}/[a-z0-9]{1,18}(/[a-z0-9]{1,18})?"))return HOME+p.substring(1);
        return HOME;
    }
    static boolean theme(String url) {
        if(!"old.reddit.com".equals(host(url)))return false;
        String path=URI.create(url).getRawPath();
        return path.matches("/r/[A-Za-z0-9_]{1,32}/(submit/?|comments/[a-z0-9]{1,18}(/[^/]*){0,3}/?)");
    }
    private Navigation(){}
}
