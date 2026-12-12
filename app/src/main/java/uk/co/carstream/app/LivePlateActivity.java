package uk.co.carstream.app;

import android.Manifest;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.WindowInsets;
import android.widget.*;
import androidx.activity.ComponentActivity;
import androidx.camera.core.*;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.camera.view.PreviewView;
import androidx.core.content.ContextCompat;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;
import java.util.Locale;
import java.util.regex.Pattern;
import java.util.concurrent.atomic.AtomicBoolean;

/** Short, explicit, foreground scan of a single authorised plate. No watchlist, GPS or persistence. */
public final class LivePlateActivity extends ComponentActivity {
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final Pattern plate=Pattern.compile("[A-Z]{2}[0-9]{2}[A-Z]{3}");
    private final TextRecognizer recognizer=TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
    private final AtomicBoolean busy=new AtomicBoolean(false);
    private PreviewView preview;
    private TextView result;
    private Button scan;
    private ProcessCameraProvider provider;
    private boolean active=false;
    private int generation=0;
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        LinearLayout col=new LinearLayout(this);col.setOrientation(LinearLayout.VERTICAL);
        col.setOnApplyWindowInsetsListener((v,i)->{if(android.os.Build.VERSION.SDK_INT>=30){android.graphics.Insets b=i.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());v.setPadding(b.left,b.top,b.right,b.bottom);}else v.setPadding(i.getSystemWindowInsetLeft(),i.getSystemWindowInsetTop(),i.getSystemWindowInsetRight(),i.getSystemWindowInsetBottom());return i;});
        TextView title=new TextView(this);title.setText("Live ANPR • authorised plate reader");title.setTextSize(22);col.addView(title);
        TextView note=new TextView(this);note.setText("Use only when parked in a controlled setting. Aim at one plate belonging to a vehicle you own or are authorised to inspect. Each scan stops after one result or 10 seconds. No images, sightings or locations are saved.");col.addView(note);
        preview=new PreviewView(this);col.addView(preview,new LinearLayout.LayoutParams(-1,0,1));
        result=new TextView(this);result.setTextSize(22);col.addView(result);
        scan=new Button(this);scan.setText("Start single live scan");col.addView(scan);scan.setOnClickListener(v->{
            if(checkSelfPermission(Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED){requestPermissions(new String[]{Manifest.permission.CAMERA},83);return;}
            begin();
        });
        Button stop=new Button(this);stop.setText("Stop / clear");col.addView(stop);stop.setOnClickListener(v->{end();result.setText("");});
        Button back=new Button(this);back.setText("Back");col.addView(back);back.setOnClickListener(v->finish());
        setContentView(col);col.requestApplyInsets();
    }
    @Override public void onRequestPermissionsResult(int req,String[] p,int[] g){super.onRequestPermissionsResult(req,p,g);if(req==83)result.setText(g.length>0&&g[0]==PackageManager.PERMISSION_GRANTED?"Permission granted. Tap Start to scan.":"Camera permission denied.");}
    @androidx.annotation.OptIn(markerClass=androidx.camera.core.ExperimentalGetImage.class)
    private void begin(){
        if(active||busy.get())return;
        active=true;final int token=++generation;scan.setEnabled(false);result.setText("Aim at a single plate...");
        handler.postDelayed(()->{if(active&&generation==token){end();result.setText("No plate confirmed. Try again with a clear view.");}},10000);
        final com.google.common.util.concurrent.ListenableFuture<ProcessCameraProvider> f=ProcessCameraProvider.getInstance(this);
        f.addListener(()->{
            if(!active||token!=generation||isFinishing())return;
            try{
                provider=f.get();Preview p=new Preview.Builder().build();p.setSurfaceProvider(preview.getSurfaceProvider());
                ImageAnalysis a=new ImageAnalysis.Builder().setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build();
                a.setAnalyzer(ContextCompat.getMainExecutor(this),frame->analyze(frame,token));
                provider.unbindAll();provider.bindToLifecycle(this,CameraSelector.DEFAULT_BACK_CAMERA,p,a);
            }catch(Exception e){end();result.setText("Camera unavailable.");}
        },ContextCompat.getMainExecutor(this));
    }
    @androidx.annotation.OptIn(markerClass=androidx.camera.core.ExperimentalGetImage.class)
    private void analyze(ImageProxy frame,int token){
        if(!active||token!=generation||!busy.compareAndSet(false,true)){frame.close();return;}
        android.media.Image image=frame.getImage();
        if(image==null){frame.close();busy.set(false);return;}
        try{
            recognizer.process(InputImage.fromMediaImage(image,frame.getImageInfo().getRotationDegrees())).addOnCompleteListener(ContextCompat.getMainExecutor(this),task->{
                try{
                    if(!active||token!=generation||!task.isSuccessful())return;
                    java.util.LinkedHashSet<String> found=new java.util.LinkedHashSet<>();
                    for(com.google.mlkit.vision.text.Text.TextBlock block:task.getResult().getTextBlocks())for(com.google.mlkit.vision.text.Text.Line line:block.getLines()){
                        String s=line.getText().toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]","");
                        if(plate.matcher(s).matches())found.add(s);
                    }
                    if(found.size()==1){
                        String s=found.iterator().next();end();result.setText("Possible registration: "+s.substring(0,4)+" "+s.substring(4)+"\nVerify visually.");
                    }else if(found.size()>1){end();result.setText("Multiple plates detected. Aim at only one and try again.");}
                }finally{frame.close();busy.set(false);}
            });
        }catch(Exception e){frame.close();busy.set(false);end();result.setText("Recognition failed.");}
    }
    private void end(){active=false;generation++;handler.removeCallbacksAndMessages(null);if(provider!=null)provider.unbindAll();if(scan!=null)scan.setEnabled(true);}
    @Override protected void onPause(){end();if(result!=null)result.setText("");super.onPause();}
    @Override protected void onDestroy(){end();recognizer.close();super.onDestroy();}
}
