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
import java.util.ArrayList;
import java.util.Collections;
import android.content.SharedPreferences;
import java.util.Locale;
import java.util.regex.Pattern;

/** User-selected still photos only. No location, background scanning, or plate history. */
public final class PlateActivity extends Activity {
    private static final int PICK=42, BULK_PICK=43, MAX_BATCH=20;
    private boolean bulkBusy=false;
    private Button bulk;
    private static final Pattern UK=Pattern.compile("[A-Z]{2}[0-9]{2}[A-Z]{3}");
    private final TextRecognizer recognizer=TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
    private TextView result;
    private Button select;
    private int generation=0;
    private SharedPreferences owned;
    private Spinner saved;
    private ArrayAdapter<String> registrations;
    private String expectedAtSelection="";
    private void refreshOwned(){
        ArrayList<String> values=new ArrayList<>(owned.getStringSet("registrations",Collections.emptySet()));
        Collections.sort(values);registrations.clear();registrations.add("Select an owned vehicle");registrations.addAll(values);registrations.notifyDataSetChanged();saved.setSelection(0);
    }
    private String selectedRegistration(){return saved.getSelectedItemPosition()>0?(String)saved.getSelectedItem():"";}
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        ScrollView scroll=new ScrollView(this);
        LinearLayout col=new LinearLayout(this);col.setOrientation(LinearLayout.VERTICAL);
        int pad=(int)(16*getResources().getDisplayMetrics().density);
        col.setPadding(pad,pad,pad,pad);scroll.addView(col);
        scroll.setOnApplyWindowInsetsListener((v,i)->{
            if(android.os.Build.VERSION.SDK_INT>=30){android.graphics.Insets b=i.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());v.setPadding(b.left,b.top,b.right,b.bottom);}
            else v.setPadding(i.getSystemWindowInsetLeft(),i.getSystemWindowInsetTop(),i.getSystemWindowInsetRight(),i.getSystemWindowInsetBottom());return i;});
        setContentView(scroll);scroll.requestApplyInsets();
        TextView title=new TextView(this);title.setTextSize(25);title.setText("ANPR • Vehicle photo reader");col.addView(title);
        TextView note=new TextView(this);note.setText("Use only while safely parked, with photos of your own or authorised vehicles. Crop the photo to one plate before choosing it. Recognition is on-device. No plate history, GPS, or uploads. Results are suggestions, not verified registrations.");note.setPadding(0,pad,0,pad);col.addView(note);
        owned=getSharedPreferences("owned_vehicle_registrations",MODE_PRIVATE);
        TextView listTitle=new TextView(this);listTitle.setText("My owned or authorised vehicles");listTitle.setTextSize(20);col.addView(listTitle);
        EditText entry=new EditText(this);entry.setSingleLine(true);entry.setHint("UK registration e.g. AB12 CDE");entry.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS);col.addView(entry);
        Button add=new Button(this);add.setText("Save my registration");col.addView(add);
        saved=new Spinner(this);registrations=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,new ArrayList<String>());registrations.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);saved.setAdapter(registrations);col.addView(saved);refreshOwned();
        add.setOnClickListener(v->{
            String plate=entry.getText().toString().toUpperCase(Locale.ROOT).replaceAll("\\s+","");
            if(!UK.matcher(plate).matches()){entry.setError("Use current UK format, e.g. AB12 CDE");return;}
            LinkedHashSet<String> values=new LinkedHashSet<>(owned.getStringSet("registrations",Collections.emptySet()));
            if(values.size()>=100&&!values.contains(plate)){entry.setError("Maximum 100 saved registrations");return;}
            values.add(plate);owned.edit().putStringSet("registrations",values).apply();entry.setText("");generation++;result.setText("Registration saved on this phone only.");refreshOwned();saved.setSelection(registrations.getPosition(plate));
        });
        Button remove=new Button(this);remove.setText("Remove selected registration");col.addView(remove);remove.setOnClickListener(v->{
            String plate=selectedRegistration();if(plate.isEmpty())return;
            LinkedHashSet<String> values=new LinkedHashSet<>(owned.getStringSet("registrations",Collections.emptySet()));values.remove(plate);owned.edit().putStringSet("registrations",values).apply();generation++;result.setText("Registration removed.");refreshOwned();
        });
        bulk=new Button(this);bulk.setText("Bulk scan my vehicle photos");col.addView(bulk);
        bulk.setOnClickListener(v->{
            if(bulkBusy)return;
            new android.app.AlertDialog.Builder(this).setTitle("Import authorised vehicle registrations")
                .setMessage("Choose up to 20 individual, cropped plate photos of vehicles you own or are authorised to manage. One vehicle per photo. Review the results before saving. No location data, roadside video, or uploads.")
                .setNegativeButton("Cancel",null).setPositiveButton("Choose photos",(dialog,which)->{
                    generation++;result.setText("");Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType("image/*");i.addCategory(Intent.CATEGORY_OPENABLE);i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE,true);
                    try{startActivityForResult(i,BULK_PICK);}catch(Exception e){result.setText("No compatible photo picker.");}
                }).show();
        });
        TextView privacy=new TextView(this);privacy.setText("Select one of your saved registrations to check it against a manually selected plate photograph. The saved list stays on this device. No automatic roadside scanning, sightings, location, history or sharing.");col.addView(privacy);
        select=new Button(this);select.setText("Choose plate photo");col.addView(select);select.setOnClickListener(v->{
            generation++;expectedAtSelection=selectedRegistration();result.setText("");Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType("image/*");i.addCategory(Intent.CATEGORY_OPENABLE);
            try{startActivityForResult(i,PICK);}catch(Exception e){result.setText("No photo picker available.");}
        });
        result=new TextView(this);result.setTextSize(20);result.setPadding(0,pad,0,pad);col.addView(result);
        Button clear=new Button(this);clear.setText("Clear result");col.addView(clear);clear.setOnClickListener(v->{generation++;result.setText("");});
        Button back=new Button(this);back.setText("Back to CarStream UK");col.addView(back);back.setOnClickListener(v->finish());
    }
    @Override protected void onActivityResult(int req,int code,Intent data){
        super.onActivityResult(req,code,data);
        if(req==BULK_PICK){if(code==RESULT_OK&&data!=null)startBulk(data);return;}
        if(req!=PICK||code!=RESULT_OK||data==null||data.getData()==null)return;
        final int token=++generation;final String expected=expectedAtSelection;result.setText("Reading selected photo...");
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
                if(!expected.isEmpty()){
                    String formatted=expected.substring(0,4)+" "+expected.substring(4);
                    result.setText(candidates.contains(formatted)?"Selected registration matches the photo. Verify visually.":"Selected registration not confirmed. Check the photo manually.");return;
                }
                result.setText(candidates.isEmpty()?"No standard UK current-format plate found. Try a clear crop. Older and personalised plates are not supported in this version.":"Possible registration (verify visually):\n"+String.join("\n",candidates));
            }).addOnFailureListener(this,e->{if(token==generation&&!isFinishing())result.setText("Could not recognise the image. Try a clearer photo.");});
        }catch(Exception e){result.setText("Unable to open this image.");}
    }
    private void startBulk(Intent data){
        if(bulkBusy)return;
        ArrayList<android.net.Uri> photos=new ArrayList<>();
        android.content.ClipData clips=data.getClipData();
        if(clips!=null){
            if(clips.getItemCount()>MAX_BATCH){result.setText("Select no more than "+MAX_BATCH+" photos at a time.");return;}
            for(int i=0;i<clips.getItemCount();i++){android.net.Uri uri=clips.getItemAt(i).getUri();if(uri!=null&&!photos.contains(uri))photos.add(uri);}
        }else if(data.getData()!=null)photos.add(data.getData());
        if(photos.isEmpty())return;
        bulkBusy=true;bulk.setEnabled(false);select.setEnabled(false);
        scanBatch(photos,0,new LinkedHashSet<String>(),0,++generation);
    }
    private void finishBulk(){bulkBusy=false;if(bulk!=null)bulk.setEnabled(true);if(select!=null)select.setEnabled(true);}
    private void scanBatch(ArrayList<android.net.Uri> photos,int index,LinkedHashSet<String> matches,int skipped,int token){
        if(isFinishing()||isDestroyed())return;
        if(token!=generation){finishBulk();return;}
        if(index>=photos.size()){finishBulk();reviewBatch(matches,skipped);return;}
        result.setText("Reading photo "+(index+1)+" of "+photos.size()+"...");
        try{
            InputImage photo=InputImage.fromFilePath(this,photos.get(index));
            recognizer.process(photo).addOnCompleteListener(this,task->{
                if(isFinishing()||isDestroyed())return;
                if(token!=generation){finishBulk();return;}
                LinkedHashSet<String> found=new LinkedHashSet<>();
                if(task.isSuccessful()){
                    for(com.google.mlkit.vision.text.Text.TextBlock block:task.getResult().getTextBlocks())
                        for(com.google.mlkit.vision.text.Text.Line line:block.getLines()){
                            String p=line.getText().toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]","");
                            if(UK.matcher(p).matches())found.add(p);
                        }
                }
                if(found.size()==1)matches.add(found.iterator().next());
                scanBatch(photos,index+1,matches,skipped+(found.size()==1?0:1),token);
            });
        }catch(Exception e){scanBatch(photos,index+1,matches,skipped+1,token);}
    }
    private void reviewBatch(LinkedHashSet<String> matches,int skipped){
        ArrayList<String> candidates=new ArrayList<>(matches);
        candidates.removeAll(owned.getStringSet("registrations",Collections.emptySet()));
        Collections.sort(candidates);
        result.setText(candidates.size()+" new unique candidate(s). "+skipped+" photo(s) unreadable or ambiguous. Existing registrations skipped.");
        if(candidates.isEmpty())return;
        String[] labels=new String[candidates.size()];boolean[] checked=new boolean[candidates.size()];
        for(int i=0;i<candidates.size();i++){String p=candidates.get(i);labels[i]=p.substring(0,4)+" "+p.substring(4);}
        android.app.AlertDialog dialog=new android.app.AlertDialog.Builder(this)
            .setTitle("Verify and select authorised plates")
            .setMultiChoiceItems(labels,checked,(d,i,on)->checked[i]=on)
            .setNegativeButton("Cancel",null).setNeutralButton("Select all",null)
            .setPositiveButton("Save selected",null).create();
        dialog.setOnShowListener(v->{
            dialog.getButton(android.app.AlertDialog.BUTTON_NEUTRAL).setOnClickListener(b->{for(int i=0;i<checked.length;i++){checked[i]=true;dialog.getListView().setItemChecked(i,true);}});
            dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE).setOnClickListener(b->{
                LinkedHashSet<String> values=new LinkedHashSet<>(owned.getStringSet("registrations",Collections.emptySet()));int before=values.size();
                for(int i=0;i<checked.length;i++)if(checked[i])values.add(candidates.get(i));
                if(values.size()>100){Toast.makeText(this,"Limit of 100 registrations. Select fewer.",Toast.LENGTH_LONG).show();return;}
                if(values.size()==before){Toast.makeText(this,"Select registrations first.",Toast.LENGTH_SHORT).show();return;}
                new android.app.AlertDialog.Builder(this).setTitle("Confirm authorisation")
                    .setMessage("Confirm these registrations belong to vehicles you own or are authorised to manage and that you have checked the recognised text.")
                    .setNegativeButton("Cancel",null).setPositiveButton("Confirm and save",(d,w)->{
                        owned.edit().putStringSet("registrations",values).apply();refreshOwned();result.setText((values.size()-before)+" registrations saved privately on this device.");dialog.dismiss();
                    }).show();
            });
        });
        dialog.show();
    }
    @Override protected void onDestroy(){generation++;recognizer.close();super.onDestroy();}
}
