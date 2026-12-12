package uk.co.carstream.app;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.WindowInsets;
import android.widget.*;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.regex.Pattern;

/** User-selected still photos only. No location, background scanning, or plate history. */
public final class PlateActivity extends Activity {
    private static final int PICK=42;
    private static final Pattern UK=Pattern.compile("[A-Z]{2}[0-9]{2}[A-Z]{3}");
    private final TextRecognizer recognizer=TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
    private TextView result;
    private Button select;
    private int generation=0;
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        ScrollView scroll=new ScrollView(this);
        LinearLayout col=new LinearLayout(this);col.setOrientation(1);
        int pad=(int)(16*getResources().getDisplayMetrics().density);
        col.setPadding(pad,pad,pad,pad);scroll.addView(col);
        scroll.setOnApplyWindowInsetsListener((v,i)->{
            if(android.os.Build.VERSION.SDK_INT>=30){android.graphics.Insets b=i.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());v.setPadding(b.left,b.top,b.right,b.bottom);}
            else v.setPadding(i.getSystemWindowInsetLeft(),i.getSystemWindowInsetTop(),i.getSystemWindowInsetRight(),i.getSystemWindowInsetBottom());return i;});
        setContentView(scroll);scroll.requestApplyInsets();
        TextView title=new TextView(this);title.setTextSize(25);title.setText("ANPR • Vehicle photo reader");col.addView(title);
        TextView note=new TextView(this);note.setText("Use only while safely parked, with photos of your own or authorised vehicles. Crop the photo to one plate before choosing it. Recognition is on-device. No plate history, GPS, or uploads. Results are suggestions, not verified registrations.");note.setPadding(0,pad,0,pad);col.addView(note);
        select=new Button(this);select.setText("Choose plate photo");col.addView(select);select.setOnClickListener(v->{
            generation++;result.setText("");Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType("image/*");i.addCategory(Intent.CATEGORY_OPENABLE);
            try{startActivityForResult(i,PICK);}catch(Exception e){result.setText("No photo picker available.");}
        });
        result=new TextView(this);result.setTextSize(20);result.setPadding(0,pad,0,pad);col.addView(result);
        Button clear=new Button(this);clear.setText("Clear result");col.addView(clear);clear.setOnClickListener(v->{generation++;result.setText("");});
        Button back=new Button(this);back.setText("Back to CarStream UK");col.addView(back);back.setOnClickListener(v->finish());
    }
    @Override protected void onActivityResult(int req,int code,Intent data){
        super.onActivityResult(req,code,data);
        if(req!=PICK||code!=RESULT_OK||data==null||data.getData()==null)return;
        final int token=++generation;result.setText("Reading selected photo...");
        try{
            InputImage photo=InputImage.fromFilePath(this,data.getData());
            recognizer.process(photo).addOnSuccessListener(this,recognized->{
                if(token!=generation||isFinishing())return;
                LinkedHashSet<String> candidates=new LinkedHashSet<>();
                for(com.google.mlkit.vision.text.Text.TextBlock b:recognized.getTextBlocks()){
                    for(com.google.mlkit.vision.text.Text.Line line:b.getLines()){
                        String compact=line.getText().toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]","");
                        if(UK.matcher(compact).matches())candidates.add(compact.substring(0,4)+" "+compact.substring(4));
                    }
                }
                result.setText(candidates.isEmpty()?"No standard UK current-format plate found. Try a clear crop. Older and personalised plates are not supported in this version.":"Possible registration (verify visually):\n"+String.join("\n",candidates));
            }).addOnFailureListener(this,e->{if(token==generation&&!isFinishing())result.setText("Could not recognise the image. Try a clearer photo.");});
        }catch(Exception e){result.setText("Unable to open this image.");}
    }
    @Override protected void onDestroy(){generation++;recognizer.close();super.onDestroy();}
}
