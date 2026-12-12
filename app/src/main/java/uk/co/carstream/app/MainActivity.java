package uk.co.carstream.app;
import android.app.Activity;
import android.content.Intent;
import android.content.ComponentName;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.view.WindowInsets;
import android.webkit.*;
import android.widget.*;
import androidx.media3.session.MediaController;
import androidx.media3.session.SessionToken;
import androidx.media3.common.MediaItem;
import com.google.common.util.concurrent.ListenableFuture;
import java.util.Locale;

public final class MainActivity extends Activity {
    private final int BG=0xff10151f, CARD=0xff243047, FG=0xfff1f5fb;
    private FrameLayout root;
    private LinearLayout content;
    private VideoView video;
    private WebView web;
    private ListenableFuture<MediaController> future;
    private MediaController radio;
    private String pending;
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        root=new FrameLayout(this);root.setBackgroundColor(BG);
        root.setOnApplyWindowInsetsListener((v,i)->{
            if(android.os.Build.VERSION.SDK_INT>=30){android.graphics.Insets b=i.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());v.setPadding(b.left,b.top,b.right,b.bottom);}
            else v.setPadding(i.getSystemWindowInsetLeft(),i.getSystemWindowInsetTop(),i.getSystemWindowInsetRight(),i.getSystemWindowInsetBottom());
            return i;
        });
        setContentView(root);root.requestApplyInsets();home();
        future=new MediaController.Builder(this,new SessionToken(this,new ComponentName(this,RadioService.class))).buildAsync();
        future.addListener(()->{try{radio=future.get();if(pending!=null){String id=pending;pending=null;playRadio(id);}}catch(Exception e){toast("Radio unavailable");}},this::runOnUiThread);
    }
    private int dp(int x){return (int)(getResources().getDisplayMetrics().density*x+.5f);}
    private void toast(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
    private TextView label(String s,int size){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(FG);t.setPadding(dp(4),dp(8),dp(4),dp(8));return t;}
    private Button button(String s,Runnable action){Button b=new Button(this);b.setText(s);b.setAllCaps(false);b.setTextColor(FG);b.setBackgroundTintList(android.content.res.ColorStateList.valueOf(CARD));b.setMinHeight(dp(52));b.setOnClickListener(v->action.run());return b;}
    private void add(String s,Runnable action){content.addView(button(s,action),new LinearLayout.LayoutParams(-1,-2));}
    private void title(String s){content.addView(label(s,21));}
    private void clear(){if(video!=null){video.stopPlayback();video=null;}if(web!=null){web.stopLoading();web.onPause();android.view.ViewParent p=web.getParent();if(p instanceof android.view.ViewGroup)((android.view.ViewGroup)p).removeView(web);web.destroy();web=null;}root.removeAllViews();}
    private void pauseRadio(){pending=null;if(radio!=null)radio.pause();}
    private void home(){
        clear();ScrollView scroll=new ScrollView(this);content=new LinearLayout(this);content.setOrientation(1);content.setPadding(dp(16),dp(12),dp(16),dp(24));scroll.addView(content);root.addView(scroll);
        title("CarStream UK  •  TV / VIDEO / RADIO");
        content.addView(label("Watch on your phone when safely parked. Listen to radio using Android Auto's media interface.",15));
        title("Navigation — route planning prototype");
        add("CarStream GPS • Map and route",()->startActivity(new Intent(this,NavigationActivity.class)));
        title("Road awareness — experimental");
        add("Automatic road-object detection",()->startActivity(new Intent(this,RoadAwarenessActivity.class)));
        title("Vehicle tools — parked phone use");
        add("ANPR • Live camera reader",()->startActivity(new Intent(this,LivePlateActivity.class)));
        add("ANPR • Read a plate photo",()->startActivity(new Intent(this,PlateActivity.class)));
        title("Live UK radio");
        String[][] stations={{"LBC London","lbc"},{"LBC News","lbcnews"},{"Heart","heart"},{"Classic FM","classic"},{"Virgin Radio","virgin"}};
        for(String[] s:stations)add(s[0],()->playRadio(s[1]));
        add("Pause radio",this::pauseRadio);
        title("YouTube — parked phone use");
        add("Browse YouTube",()->youtube("https://m.youtube.com/"));
        add("Open official YouTube app",()->external("https://www.youtube.com/"));
        EditText yt=new EditText(this);yt.setHint("Paste YouTube URL");yt.setInputType(17);yt.setSingleLine(true);content.addView(yt);
        add("Open video",()->youtube(yt.getText().toString().trim()));
        title("UK television — official services");
        String[][] providers={{"BBC iPlayer","https://www.bbc.co.uk/iplayer"},{"ITVX","https://www.itv.com/watch"},{"Channel 4","https://www.channel4.com/"},{"5","https://www.channel5.com/"},{"U","https://u.co.uk/"},{"Pluto TV","https://pluto.tv/uk/"},{"Sky News","https://news.sky.com/watch-live"}};
        for(String[] s:providers)add(s[0],()->external(s[1]));
        content.addView(label("Services open in their official apps or browser. Accounts and geographic restrictions may apply. A TV Licence is required for live television and BBC iPlayer.",13));
        title("Direct internet video");
        EditText stream=new EditText(this);stream.setHint("HTTPS .m3u8 / .mp4 / .webm");stream.setInputType(17);stream.setSingleLine(true);content.addView(stream);
        add("Open authorised stream",()->stream(stream.getText().toString().trim()));
        content.addView(label("CarStream UK v0.5 · independent development build · video only while safely parked",13));
    }
    private boolean https(String s){try{Uri u=Uri.parse(s);return "https".equalsIgnoreCase(u.getScheme())&&u.getHost()!=null&&!u.getHost().isEmpty()&&u.getUserInfo()==null;}catch(Exception e){return false;}}
    private boolean ytUrl(String s){if(!https(s))return false;String h=Uri.parse(s).getHost().toLowerCase(Locale.ROOT);return h.equals("youtube.com")||h.endsWith(".youtube.com")||h.equals("youtu.be")||h.equals("youtube-nocookie.com")||h.endsWith(".youtube-nocookie.com");}
    private void external(String s){if(!https(s)){toast("Secure HTTPS link required");return;}pauseRadio();try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(s)));}catch(Exception e){toast("No compatible app found");}}
    private void playRadio(String id){MediaItem m=RadioService.byId(id);if(m==null)return;if(radio==null){pending=id;toast("Connecting to radio");return;}radio.setMediaItem(m);radio.prepare();radio.play();toast("Radio: "+m.mediaMetadata.title);}
    private LinearLayout playerScreen(String name){pauseRadio();clear();LinearLayout col=new LinearLayout(this);col.setOrientation(1);root.addView(col,new FrameLayout.LayoutParams(-1,-1));col.addView(button("‹ Home",this::home));col.addView(label(name,18));return col;}
    private void youtube(String s){
        if(!ytUrl(s)){toast("Enter a valid YouTube HTTPS URL");return;}
        LinearLayout col=playerScreen("YouTube • parked phone use");col.addView(button("Open official app",()->external(s)));
        web=new WebView(this);WebSettings w=web.getSettings();w.setJavaScriptEnabled(true);w.setDomStorageEnabled(true);w.setAllowFileAccess(false);w.setAllowContentAccess(false);w.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);w.setMediaPlaybackRequiresUserGesture(true);
        web.setWebViewClient(new WebViewClient(){@Override public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest r){if(!r.isForMainFrame())return !"https".equalsIgnoreCase(r.getUrl().getScheme());String u=r.getUrl().toString();if(ytUrl(u))return false;if(https(u))external(u);return true;}});
        col.addView(web,new LinearLayout.LayoutParams(-1,0,1));web.loadUrl(s);
    }
    private void stream(String s){
        String p=https(s)?Uri.parse(s).getPath():null;if(p==null||!(p.toLowerCase(Locale.ROOT).endsWith(".m3u8")||p.toLowerCase(Locale.ROOT).endsWith(".mp4")||p.toLowerCase(Locale.ROOT).endsWith(".webm"))){toast("Enter an authorised HTTPS video URL");return;}
        LinearLayout col=playerScreen("Internet video • parked phone use");
        video=new VideoView(this);col.addView(video,new LinearLayout.LayoutParams(-1,0,1));
        TextView status=label("Connecting…",14);col.addView(status);
        video.setOnPreparedListener(mp->status.setText("Ready — press Play"));
        video.setOnErrorListener((mp,a,b)->{status.setText("Stream unavailable or unsupported");return true;});
        col.addView(button("Play",()->{if(video!=null)video.start();}));
        col.addView(button("Pause",()->{if(video!=null)video.pause();}));
        video.setVideoURI(Uri.parse(s));
    }
    @Override protected void onPause(){super.onPause();if(video!=null||web!=null)home();}
    @Override public void onBackPressed(){if(video!=null||web!=null)home();else super.onBackPressed();}
    @Override protected void onDestroy(){clear();if(future!=null)MediaController.releaseFuture(future);super.onDestroy();}
}
