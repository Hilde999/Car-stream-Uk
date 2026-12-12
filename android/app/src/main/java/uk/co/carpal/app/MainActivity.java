package uk.co.carpal.app;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.view.WindowInsets;
import android.webkit.CookieManager;
import android.webkit.GeolocationPermissions;
import android.webkit.PermissionRequest;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceError;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.*;
import java.net.URI;

public final class MainActivity extends Activity {
    private static final int BG=0xff101820, GREEN=0xff58e3bb, FG=0xffeef5f6;
    private static final int GPS=71,MIC=72;
    private LinearLayout root;
    private WebView web;
    private String origin="";
    private PermissionRequest pendingMic;
    private GeolocationPermissions.Callback pendingGeo;
    private String geoOrigin;
    private boolean foreground;
    private boolean failed=false;
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setBackgroundColor(BG);
        root.setOnApplyWindowInsetsListener((v,i)->{if(android.os.Build.VERSION.SDK_INT>=30){android.graphics.Insets b=i.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());v.setPadding(b.left,b.top,b.right,b.bottom);}else v.setPadding(i.getSystemWindowInsetLeft(),i.getSystemWindowInsetTop(),i.getSystemWindowInsetRight(),i.getSystemWindowInsetBottom());return i;});
        setContentView(root);root.requestApplyInsets();
        origin=normalise(getPreferences(MODE_PRIVATE).getString("server",""));
        if(origin.isEmpty())setup("");else open();
    }
    private int dp(int n){return (int)(n*getResources().getDisplayMetrics().density+.5f);}
    private TextView label(String s,int size){TextView t=new TextView(this);t.setText(s);t.setTextColor(FG);t.setTextSize(size);t.setPadding(dp(8),dp(10),dp(8),dp(10));return t;}
    private Button button(String s,Runnable r){Button b=new Button(this);b.setAllCaps(false);b.setText(s);b.setOnClickListener(v->r.run());return b;}
    private static String normalise(String text){
        try{
            URI u=new URI(text.trim());if(!"https".equalsIgnoreCase(u.getScheme())||u.getHost()==null||u.getUserInfo()!=null||u.getQuery()!=null||u.getFragment()!=null||u.getHost().contains(".."))return "";
            String path=u.getPath();if(path!=null&&!path.isEmpty()&&!"/".equals(path))return "";
            if(u.getPort()!=-1&&u.getPort()!=443)return "";
            return "https://"+u.getHost().toLowerCase(java.util.Locale.ROOT);
        }catch(Exception e){return "";}
    }
    private boolean trusted(String url){
        if(origin.isEmpty()||url==null)return false;
        try{URI u=new URI(url);return "https".equalsIgnoreCase(u.getScheme())&&u.getUserInfo()==null&&u.getHost()!=null&&(u.getPort()==-1||u.getPort()==443)&&origin.equals("https://"+u.getHost().toLowerCase(java.util.Locale.ROOT));}catch(Exception e){return false;}
    }
    private void denyPending(){if(pendingMic!=null){pendingMic.deny();pendingMic=null;}if(pendingGeo!=null){pendingGeo.invoke(geoOrigin,false,false);pendingGeo=null;geoOrigin=null;}}
    private void closeWeb(){
        denyPending();if(web!=null){root.removeView(web);web.stopLoading();web.destroy();web=null;}root.removeAllViews();
    }
    private void setup(String note){
        closeWeb();ScrollView scroll=new ScrollView(this);LinearLayout body=new LinearLayout(this);body.setOrientation(LinearLayout.VERTICAL);body.setPadding(dp(18),dp(20),dp(18),dp(20));scroll.addView(body);root.addView(scroll);
        TextView brand=label("CarPal",36);brand.setTextColor(GREEN);brand.setTypeface(null,android.graphics.Typeface.BOLD);body.addView(brand);
        body.addView(label("Your car. Your friends. Your world.",20));
        body.addView(label("Connect to your CarPal server",23));
        body.addView(label("This pilot application requires a deployed CarPal HTTPS server. Enter its exact address. All friends must use the same trusted server. No hosted service is bundled with this APK.",15));
        if(!note.isEmpty())body.addView(label(note,15));
        EditText input=new EditText(this);input.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_URI);input.setSingleLine(true);input.setHint("https://your-carpal-server.example");input.setText(origin);body.addView(input);
        body.addView(button("Connect",()->{
            String next=normalise(input.getText().toString());
            if(next.isEmpty()){input.setError("Enter an HTTPS origin, without a path or credentials");return;}
            new AlertDialog.Builder(this).setTitle("Trust this server?").setMessage(next+"\nOnly connect to a CarPal server you trust. It stores your account, private messages, and opted-in locations. This pilot is not end-to-end encrypted.").setNegativeButton("Cancel",null).setPositiveButton("Connect",(d,w)->{
                if(!next.equals(origin)){
                    CookieManager.getInstance().removeAllCookies(ok->{CookieManager.getInstance().flush();android.webkit.WebStorage.getInstance().deleteAllData();GeolocationPermissions.getInstance().clearAll();origin=next;getPreferences(MODE_PRIVATE).edit().putString("server",origin).apply();open();});
                }else open();
            }).show();
        }));
        body.addView(label("Private accounts • approved friends • voice notes • optional journey sharing\nSet up while safely parked. No Android Auto support in this pilot.",14));
    }
    private void open(){
        closeWeb();failed=false;LinearLayout top=new LinearLayout(this);top.setOrientation(LinearLayout.HORIZONTAL);TextView brand=label("CarPal",24);brand.setTextColor(GREEN);top.addView(brand,new LinearLayout.LayoutParams(0,-2,1));
        top.addView(button("Reload",()->{if(web!=null)web.reload();}));top.addView(button("Server",()->setup("Changing servers will clear local sign-in information.")));root.addView(top);
        web=new WebView(this);web.setBackgroundColor(BG);root.addView(web,new LinearLayout.LayoutParams(-1,0,1));
        android.webkit.WebSettings s=web.getSettings();s.setJavaScriptEnabled(true);s.setDomStorageEnabled(true);s.setGeolocationEnabled(true);s.setAllowFileAccess(false);s.setAllowContentAccess(false);s.setMixedContentMode(android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW);s.setMediaPlaybackRequiresUserGesture(true);s.setJavaScriptCanOpenWindowsAutomatically(false);
        CookieManager.getInstance().setAcceptCookie(true);CookieManager.getInstance().setAcceptThirdPartyCookies(web,false);
        web.setWebViewClient(new WebViewClient(){
            @Override public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest r){return r.isForMainFrame()&&!trusted(r.getUrl().toString());}
            @Override public void onReceivedError(WebView v,WebResourceRequest r,WebResourceError e){if(r.isForMainFrame()&&!failed){failed=true;v.post(()->{if(web==v)setup("Cannot reach the server. Check that the backend is deployed and the address is correct.");});}}
        });
        web.setWebChromeClient(new WebChromeClient(){
            @Override public void onGeolocationPermissionsShowPrompt(String requested,GeolocationPermissions.Callback cb){
                if(!foreground||!trusted(requested)||!trusted(web==null?null:web.getUrl())){cb.invoke(requested,false,false);return;}
                if(checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)==PackageManager.PERMISSION_GRANTED||checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION)==PackageManager.PERMISSION_GRANTED){cb.invoke(requested,true,false);return;}
                denyPending();pendingGeo=cb;geoOrigin=requested;requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION,Manifest.permission.ACCESS_COARSE_LOCATION},GPS);
            }
            @Override public void onPermissionRequest(PermissionRequest req){
                runOnUiThread(()->{
                    String[] resources=req.getResources();
                    if(!foreground||!trusted(req.getOrigin().toString())||!trusted(web==null?null:web.getUrl())||resources.length!=1||!PermissionRequest.RESOURCE_AUDIO_CAPTURE.equals(resources[0])){req.deny();return;}
                    if(checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED){req.grant(new String[]{PermissionRequest.RESOURCE_AUDIO_CAPTURE});return;}
                    denyPending();pendingMic=req;requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},MIC);
                });
            }
            @Override public void onPermissionRequestCanceled(PermissionRequest req){if(req==pendingMic)pendingMic=null;}
        });
        web.loadUrl(origin+"/");
    }
    @Override public void onRequestPermissionsResult(int code,String[] permissions,int[] results){
        super.onRequestPermissionsResult(code,permissions,results);
        boolean valid=foreground&&web!=null&&trusted(web.getUrl());
        if(code==GPS&&pendingGeo!=null){boolean allowed=valid&&(checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)==PackageManager.PERMISSION_GRANTED||checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION)==PackageManager.PERMISSION_GRANTED);pendingGeo.invoke(geoOrigin,allowed,false);pendingGeo=null;geoOrigin=null;}
        if(code==MIC&&pendingMic!=null){if(valid&&checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED)pendingMic.grant(new String[]{PermissionRequest.RESOURCE_AUDIO_CAPTURE});else pendingMic.deny();pendingMic=null;}
    }
    @Override protected void onResume(){super.onResume();foreground=true;if(web!=null)web.onResume();}
    @Override protected void onPause(){foreground=false;if(web!=null){web.evaluateJavascript("if(typeof clearWatch==='function'){clearWatch();}if(typeof cancelVoice==='function'){cancelVoice();}fetch('/api/share/stop',{method:'POST',headers:{'Content-Type':'application/json','X-CSRF-Token':typeof csrf==='string'?csrf:''},body:'{}',keepalive:true}).catch(()=>{});",null);web.onPause();}super.onPause();}
    @Override public void onBackPressed(){if(web!=null&&web.canGoBack())web.goBack();else super.onBackPressed();}
    @Override protected void onDestroy(){closeWeb();super.onDestroy();}
}
