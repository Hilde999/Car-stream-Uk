package uk.co.carstream.app;

import android.Manifest;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Matrix;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.widget.*;
import androidx.activity.ComponentActivity;
import androidx.camera.core.*;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.core.content.ContextCompat;
import com.google.mediapipe.framework.image.BitmapImageBuilder;
import com.google.mediapipe.framework.image.MPImage;
import com.google.mediapipe.tasks.core.BaseOptions;
import com.google.mediapipe.tasks.vision.objectdetector.ObjectDetector;
import com.google.mediapipe.tasks.vision.core.RunningMode;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Foreground, non-identifying road-object research prototype; no camera recording or location collection. */
public final class RoadAwarenessActivity extends ComponentActivity {
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final List<String> labels=Arrays.asList("car","truck","bus","motorcycle","bicycle","person");
    private volatile int generation=0;
    private volatile boolean active=false;
    private ObjectDetector detector;
    private ProcessCameraProvider provider;
    private Button start;
    private TextView status;
    private long lastFrame=0;
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        LinearLayout col=new LinearLayout(this);col.setOrientation(LinearLayout.VERTICAL);
        int pad=(int)(16*getResources().getDisplayMetrics().density);
        col.setPadding(pad,pad,pad,pad);
        col.setOnApplyWindowInsetsListener((v,i)->{if(android.os.Build.VERSION.SDK_INT>=30){android.graphics.Insets b=i.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());v.setPadding(b.left+pad,b.top+pad,b.right+pad,b.bottom+pad);}else v.setPadding(i.getSystemWindowInsetLeft()+pad,i.getSystemWindowInsetTop()+pad,i.getSystemWindowInsetRight()+pad,i.getSystemWindowInsetBottom()+pad);return i;});
        TextView title=new TextView(this);title.setText("CarStream AI • Road awareness");title.setTextSize(25);col.addView(title);
        TextView note=new TextView(this);note.setText("Experimental generic object detector. Set up only while parked with the phone securely mounted. No camera preview, plate reading, emergency vehicle identification, images saved, GPS logging or uploads. Not a collision warning or safety system. Do not watch or operate the phone while driving.");col.addView(note);
        start=new Button(this);start.setText("Start automatic session");col.addView(start);start.setOnClickListener(v->{
            if(checkSelfPermission(Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED){requestPermissions(new String[]{Manifest.permission.CAMERA},91);return;}begin();
        });
        Button stop=new Button(this);stop.setText("Stop session");col.addView(stop);stop.setOnClickListener(v->end("Session ended. No observations saved."));
        status=new TextView(this);status.setText("Ready for stationary testing.");status.setTextSize(18);col.addView(status);
        Button back=new Button(this);back.setText("Back to CarStream");col.addView(back);back.setOnClickListener(v->finish());
        setContentView(col);col.requestApplyInsets();
    }
    @Override public void onRequestPermissionsResult(int code,String[] p,int[] g){super.onRequestPermissionsResult(code,p,g);if(code==91)status.setText(g.length>0&&g[0]==PackageManager.PERMISSION_GRANTED?"Permission granted. Tap Start while parked.":"Camera permission denied.");}
    private void begin(){
        if(active)return;active=true;final int token=++generation;start.setEnabled(false);
        status.setText("Starting automatic on-device detection...");
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        worker.execute(()->{
            try{
                if(!active||token!=generation)return;
                if(detector==null){
                    BaseOptions base=BaseOptions.builder().setModelAssetPath("road_objects.tflite").build();
                    detector=ObjectDetector.createFromOptions(this,ObjectDetector.ObjectDetectorOptions.builder().setBaseOptions(base).setRunningMode(RunningMode.IMAGE).setScoreThreshold(0.65f).setMaxResults(12).setCategoryAllowlist(labels).build());
                }
                runOnUiThread(()->{if(active&&token==generation)bindCamera(token);});
            }catch(Exception e){runOnUiThread(()->{if(active&&token==generation)end("Model unavailable. Rebuild using the GitHub workflow.");});}
        });
    }
    private void bindCamera(int token){
        com.google.common.util.concurrent.ListenableFuture<ProcessCameraProvider> f=ProcessCameraProvider.getInstance(this);
        f.addListener(()->{
            if(!active||token!=generation||isFinishing())return;
            try{
                provider=f.get();
                ImageAnalysis analysis=new ImageAnalysis.Builder().setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build();
                analysis.setAnalyzer(worker,frame->analyze(frame,token));
                provider.unbindAll();provider.bindToLifecycle(this,CameraSelector.DEFAULT_BACK_CAMERA,analysis);
                status.setText("Automatic session active. Keep your attention on the road. No observations are stored.");
            }catch(Exception e){end("Camera unavailable.");}
        },ContextCompat.getMainExecutor(this));
    }
    private void analyze(ImageProxy frame,int token){
        Bitmap raw=null,rotated=null;
        try{
            if(!active||token!=generation||detector==null)return;
            long now=SystemClock.elapsedRealtime();if(now-lastFrame<1000)return;lastFrame=now;
            raw=frame.toBitmap();int rotation=frame.getImageInfo().getRotationDegrees();
            if(rotation!=0){Matrix m=new Matrix();m.postRotate(rotation);rotated=Bitmap.createBitmap(raw,0,0,raw.getWidth(),raw.getHeight(),m,true);}else rotated=raw;
            MPImage image=new BitmapImageBuilder(rotated).build();
            int count;
            try{count=detector.detect(image).detections().size();}finally{image.close();}
            final int detected=count;
            runOnUiThread(()->{if(active&&token==generation)status.setText("Session active • "+detected+" generic object candidate(s) in latest sample. Research only; not a hazard judgment.");});
        }catch(Exception e){runOnUiThread(()->{if(active&&token==generation)end("Object detection stopped due to an error.");});}
        finally{if(rotated!=null&&rotated!=raw)rotated.recycle();if(raw!=null)raw.recycle();frame.close();}
    }
    private void end(String msg){active=false;generation++;if(provider!=null)provider.unbindAll();getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);if(start!=null)start.setEnabled(true);if(status!=null)status.setText(msg);}
    @Override protected void onPause(){end("Session stopped on leaving this screen.");super.onPause();}
    @Override protected void onDestroy(){end("Session closed.");worker.execute(()->{if(detector!=null){detector.close();detector=null;}});worker.shutdown();super.onDestroy();}
}
