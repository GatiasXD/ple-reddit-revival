package cl.revival.reddit.viewer;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Intent;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.CookieSyncManager;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.io.ByteArrayOutputStream;

/**
 * Optional single-window viewer for devices without an in-app browser.
 * Forms run on Reddit itself. No JS interface, session extraction, request replay
 * or custom certificate handling. WebView keeps its own normal browser profile.
 */
public final class Viewer extends Activity {
    private WebView web;
    private LinearLayout bar;
    private TextView host,problem;
    private ProgressBar progress;
    private String styleScript;
    private String pendingLocal;
    private final Runnable readerTimeout=new Runnable(){
        @Override public void run(){
            if(web==null||pendingLocal==null)return;
            String requested=pendingLocal;
            pendingLocal=null;
            web.stopLoading();
            showFailure(requested);
        }
    };
    private void stopWatch(){
        pendingLocal=null;
        web.removeCallbacks(readerTimeout);
    }
    private void showFailure(String url){
        bar.setVisibility(View.VISIBLE);
        web.setVisibility(View.GONE);progress.setVisibility(View.GONE);
        problem.setText(Navigation.LOCAL.equals(Navigation.host(url))?
            "Activa Reddit Revival en PLE y reinicia el motor tras instalar el visor. Toca aquí para volver a probar.":
            "No se pudo abrir Reddit. Revisa la conexión y la compatibilidad del navegador. Toca aquí para volver.");
        problem.setVisibility(View.VISIBLE);
    }
    private int dp(float unit){return (int)(unit*getResources().getDisplayMetrics().density+.5f);}
    private Button button(String text,String label, View.OnClickListener click) {
        Button b=new Button(this);
        b.setText(text);b.setTextSize(14);b.setContentDescription(label);
        b.setTextColor(0xffc6ddef);b.setPadding(0,0,0,0);b.setGravity(Gravity.CENTER);
        b.setBackgroundColor(0xff232930);b.setOnClickListener(click);
        return b;
    }
    private String themeScript() {
        try {
            InputStream in=getAssets().open("theme.js");
            try {
                ByteArrayOutputStream data=new ByteArrayOutputStream();
                byte[] buf=new byte[2048];int n;
                while((n=in.read(buf))>0)data.write(buf,0,n);
                return data.toString("UTF-8");
            } finally {in.close();}
        }catch(Exception ignored){return "";}
    }
    private void home(){web.stopLoading();web.loadUrl(Navigation.HOME);}
    private void origin(String url) {
        String domain=Navigation.host(url);
        boolean local=Navigation.LOCAL.equals(domain);
        host.setText(local?"Revival Web":domain.isEmpty()?"Conectando…":domain);
        bar.setVisibility(local&&problem.getVisibility()!=View.VISIBLE?View.GONE:View.VISIBLE);
    }
    @SuppressWarnings("deprecation")
    @SuppressLint("SetJavaScriptEnabled")
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout frame=new LinearLayout(this);
        frame.setOrientation(LinearLayout.VERTICAL);frame.setBackgroundColor(0xff1b1e22);
        bar=new LinearLayout(this);bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackgroundColor(0xff232930);
        bar.addView(button("←","Atrás",new View.OnClickListener(){public void onClick(View v){onBackPressed();}}),dp(32),dp(36));
        host=new TextView(this);host.setGravity(Gravity.CENTER);host.setTextSize(13);host.setTextColor(0xffeeeeee);
        bar.addView(host,new LinearLayout.LayoutParams(0,dp(36),1));
        bar.addView(button("Inicio","Volver a Popular",new View.OnClickListener(){public void onClick(View v){home();}}),dp(51),dp(36));
        frame.addView(bar,-1,-2);
        progress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
        frame.addView(progress,-1,dp(2));
        problem=new TextView(this);problem.setTextColor(0xffe6edf2);problem.setTextSize(15);
        problem.setPadding(dp(14),dp(24),dp(14),dp(24));problem.setGravity(Gravity.CENTER);
        problem.setVisibility(View.GONE);
        problem.setOnClickListener(new View.OnClickListener(){public void onClick(View v){home();}});
        frame.addView(problem,-1,-2);
        CookieSyncManager.createInstance(getApplicationContext());
        web=new WebView(this);
        frame.addView(web,new LinearLayout.LayoutParams(-1,0,1));
        setContentView(frame);
        styleScript=themeScript();
        WebSettings s=web.getSettings();
        s.setJavaScriptEnabled(true);s.setDomStorageEnabled(true);
        s.setSavePassword(false);s.setSaveFormData(false);
        s.setJavaScriptCanOpenWindowsAutomatically(false);
        s.setSupportMultipleWindows(false);
        s.setAllowFileAccess(false);s.setAllowContentAccess(false);
        s.setAllowFileAccessFromFileURLs(false);s.setAllowUniversalAccessFromFileURLs(false);
        s.setBuiltInZoomControls(true);s.setDisplayZoomControls(false);s.setUseWideViewPort(true);
        s.setMediaPlaybackRequiresUserGesture(true);
        web.setBackgroundColor(0xff1b1e22);
        web.setWebChromeClient(new WebChromeClient(){
            @Override public void onProgressChanged(WebView v,int value){
                progress.setProgress(value);progress.setVisibility(value<100?View.VISIBLE:View.GONE);
            }
        });
        web.setWebViewClient(new WebViewClient(){
            @Override public boolean shouldOverrideUrlLoading(WebView v,String url) {
                if(Navigation.allowed(url))return false;
                Toast.makeText(Viewer.this,"Este enlace queda fuera del visor de Reddit.",Toast.LENGTH_SHORT).show();
                return true;
            }
            @Override public WebResourceResponse shouldInterceptRequest(WebView view,String url) {
                if(url!=null&&url.regionMatches(true,0,"http:",0,5))
                    return new WebResourceResponse("text/plain","UTF-8",new ByteArrayInputStream(new byte[0]));
                return null;
            }
            @Override public void onPageStarted(WebView v,String url,Bitmap icon){
                stopWatch();
                if(!Navigation.allowed(url)){v.stopLoading();showFailure(url);return;}
                problem.setVisibility(View.GONE);v.setVisibility(View.VISIBLE);origin(url);
                if(Navigation.LOCAL.equals(Navigation.host(url))){
                    pendingLocal=url;v.postDelayed(readerTimeout,6500);
                }
            }
            @Override public void onPageFinished(WebView v,String url){
                if(url==null||!url.equals(v.getUrl())||!Navigation.allowed(url))return;
                stopWatch();
                origin(url);
                if(Navigation.theme(url)&&!styleScript.isEmpty())v.evaluateJavascript(styleScript,null);
            }
            @Override public void onReceivedError(WebView v,int error,String description,String url){
                stopWatch();showFailure(url);
            }
        });
        String request=Intent.ACTION_VIEW.equals(getIntent().getAction())?getIntent().getDataString():null;
        String entry=Navigation.entry(request);
        origin(entry);
        web.loadUrl(entry);
    }
    @Override public void onBackPressed(){if(web.canGoBack())web.goBack();else finish();}
    @Override protected void onPause(){web.onPause();CookieSyncManager.getInstance().sync();super.onPause();}
    @Override protected void onResume(){super.onResume();web.onResume();}
    @Override protected void onDestroy(){
        stopWatch();web.stopLoading();((ViewGroup)web.getParent()).removeView(web);web.destroy();super.onDestroy();
    }
}
