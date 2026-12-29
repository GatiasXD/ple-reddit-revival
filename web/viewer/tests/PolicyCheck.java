package cl.revival.reddit.viewer;

public class PolicyCheck {
    static int tests;
    static void check(boolean ok) {
        if(!ok)throw new AssertionError("case "+(tests+1));
        tests++;
    }
    public static void main(String[] args){
        for(String bad:new String[]{"https://www.reddit.com.example.org/","https://old.reddit.com@evil.org",
                "https://evil.org@www.reddit.com/","http://www.reddit.com/login/","javascript:confirm(0)",
                "file:///data/", "content://local","intent://reddit.com/","https://reddit.com:8000/",
                "https://evil.com\\@www.reddit.com/","https://www.reddit.com%00.evil.com/","https://reddit-revival.invalid.evil/"}){
            check(!Navigation.allowed(bad));
            check(Navigation.HOME.equals(Navigation.entry(bad)));
        }
        for(String good:new String[]{"https://old.reddit.com/r/android/comments/abc/_/def/?context=1",
            "https://old.reddit.com/r/aww/submit?selftext=true","https://old.reddit.com/r/aww/comments/a2/"}){
            check(Navigation.allowed(good)&&Navigation.theme(good));
            check(Navigation.HOME.equals(Navigation.entry(good)));
        }
        for(String auth:new String[]{"https://www.reddit.com/login/","https://old.reddit.com/login/","https://old.reddit.com/prefs/",
                "https://www.reddit.com/r/aww/submit","https://accounts.reddit.com/"})
            check(Navigation.allowed(auth)&&!Navigation.theme(auth));
        for(String local:new String[]{"#cuenta","#publicar/Android","#hilo/a12","go/Android/abc/123","go/aww/abc"}){
            String url=Navigation.HOME+local;
            check(url.equals(Navigation.entry(url)));
        }
        for(String other:new String[]{"?jump=1","#user=abc","go/../evil","go/aww/abc?u=x"}){
            check(Navigation.HOME.equals(Navigation.entry(Navigation.HOME+other)));
        }
        System.out.println("Viewer URL scope and style exclusions. OK, "+tests+" assertions.");
    }
}
