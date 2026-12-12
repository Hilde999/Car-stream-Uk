package uk.co.carstream.app;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.WindowInsets;
import android.widget.*;
import org.maplibre.android.MapLibre;
import org.maplibre.android.maps.MapView;
import org.maplibre.android.maps.MapLibreMap;
import org.maplibre.android.maps.Style;
import org.maplibre.android.geometry.LatLng;
import org.maplibre.android.camera.CameraUpdateFactory;
import org.maplibre.android.annotations.Marker;
import org.maplibre.android.annotations.MarkerOptions;
import org.maplibre.android.annotations.Polyline;
import org.maplibre.android.annotations.PolylineOptions;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Foreground route planning prototype. No shared or historical vehicle locations. */
public final class NavigationActivity extends Activity implements LocationListener {
    private MapView view;
    private MapLibreMap map;
    private LocationManager manager;
    private Location fix;
    private LatLng destination;
    private Marker me, dest, localHazard;
    private final android.os.Handler hazardTimer=new android.os.Handler(android.os.Looper.getMainLooper());
    private Polyline routeLine;
    private final List<Marker> cameras=new ArrayList<>();
    private TextView status, speed;
    private String routeSummary="";
    private final ArrayList<String> routeSteps=new ArrayList<>();
    private final ExecutorService network=Executors.newSingleThreadExecutor();
    private boolean follow=true, ready=false, foreground=false, closed=false;
    private long lastCamera=-60000,lastRoute=-5000;
    private int routeGeneration=0, cameraGeneration=0;
    private int dp(int n){return (int)(n*getResources().getDisplayMetrics().density+.5f);}
    private Button button(String title,Runnable action){Button b=new Button(this);b.setAllCaps(false);b.setText(title);b.setOnClickListener(v->action.run());return b;}
    private void message(String msg){if(!closed)status.setText(msg);}
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        MapLibre.getInstance(this);
        LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setBackgroundColor(0xff10151f);
        root.setOnApplyWindowInsetsListener((v,i)->{if(android.os.Build.VERSION.SDK_INT>=30){android.graphics.Insets b=i.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());v.setPadding(b.left,b.top,b.right,b.bottom);}else v.setPadding(i.getSystemWindowInsetLeft(),i.getSystemWindowInsetTop(),i.getSystemWindowInsetRight(),i.getSystemWindowInsetBottom());return i;});
        TextView title=new TextView(this);title.setText("CarStream GPS  •  Route planner");title.setTextSize(20);title.setPadding(dp(10),dp(8),dp(10),dp(4));root.addView(title);
        status=new TextView(this);status.setPadding(dp(10),dp(4),dp(10),dp(6));status.setText("Planning prototype. Set up while parked. Long press a map location to choose a destination.");root.addView(status);
        speed=new TextView(this);speed.setText("GPS speed: unavailable");speed.setPadding(dp(10),0,dp(10),dp(4));root.addView(speed);
        view=new MapView(this);root.addView(view,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout row=new LinearLayout(this);
        row.addView(button("My location",()->{follow=true;if(fix!=null)center(fix);else{message("Waiting for GPS. Enable location and grant permission.");startGps();}}),new LinearLayout.LayoutParams(0,-2,1));
        row.addView(button("Plan route",this::confirmRoute),new LinearLayout.LayoutParams(0,-2,1));
        root.addView(row);
        LinearLayout row2=new LinearLayout(this);
        row2.addView(button("Fixed cameras",this::confirmCameras),new LinearLayout.LayoutParams(0,-2,1));
        row2.addView(button("Local hazard",this::chooseHazard),new LinearLayout.LayoutParams(0,-2,1));
        root.addView(row2);
        LinearLayout row3=new LinearLayout(this);row3.addView(button("Saved places",this::savedPlaces),new LinearLayout.LayoutParams(0,-2,1));row3.addView(button("Route steps",this::showSteps),new LinearLayout.LayoutParams(0,-2,1));root.addView(row3);
        root.addView(button("Back to CarStream",this::finish));
        TextView copyright=new TextView(this);copyright.setText("OpenFreeMap • © OpenMapTiles • © OpenStreetMap contributors • OSRM demo routing");copyright.setTextSize(11);copyright.setPadding(dp(8),0,dp(8),dp(5));root.addView(copyright);
        setContentView(root);root.requestApplyInsets();
        manager=(LocationManager)getSystemService(LOCATION_SERVICE);
        view.onCreate(state);
        view.getMapAsync(m->{if(closed)return;map=m;map.setStyle(new Style.Builder().fromUri("https://tiles.openfreemap.org/styles/liberty"),style->{
            if(closed)return;ready=true;map.moveCamera(CameraUpdateFactory.newLatLngZoom(new LatLng(54,-2.5),5.4));
            if(fix!=null){drawFix();center(fix);}
            map.addOnMapLongClickListener(point->{selectDestination(point);return true;});
        });});
    }
    private boolean permitted(){return checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)==PackageManager.PERMISSION_GRANTED||checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION)==PackageManager.PERMISSION_GRANTED;}
    private void startGps(){
        if(!foreground||manager==null)return;
        if(!permitted()){requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION,Manifest.permission.ACCESS_COARSE_LOCATION},61);return;}
        try{
            manager.removeUpdates(this);
            boolean requested=false;
            for(String p:new String[]{LocationManager.GPS_PROVIDER,LocationManager.NETWORK_PROVIDER}){
                if(LocationManager.GPS_PROVIDER.equals(p)&&checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)!=PackageManager.PERMISSION_GRANTED)continue;
                if(manager.isProviderEnabled(p)){manager.requestLocationUpdates(p,1500,2f,this);requested=true;}
            }
            if(!requested)message("No enabled location provider.");
        }catch(SecurityException e){message("Location permission unavailable.");}catch(Exception e){message("GPS not available.");}
    }
    @Override public void onRequestPermissionsResult(int req,String[] perms,int[] results){super.onRequestPermissionsResult(req,perms,results);if(req==61&&permitted())startGps();}
    @Override public void onLocationChanged(Location l){
        if(!foreground||closed)return;
        if(fix!=null&&l.getElapsedRealtimeNanos()<fix.getElapsedRealtimeNanos())return;
        if(fix!=null&&l.getAccuracy()>fix.getAccuracy()+60&&(l.getElapsedRealtimeNanos()-fix.getElapsedRealtimeNanos())<10000000000L)return;
        fix=l;speed.setText(l.hasSpeed()?String.format(Locale.UK,"GPS speed: %.0f mph • accuracy %.0f m",l.getSpeed()*2.236936,l.getAccuracy()):String.format(Locale.UK,"GPS speed: unavailable • accuracy %.0f m",l.getAccuracy()));
        if(ready){drawFix();if(follow)center(l);}
    }
    @Override public void onProviderEnabled(String provider){}
    @Override public void onProviderDisabled(String provider){speed.setText("GPS provider changed; speed may be unavailable");}
    @Override public void onStatusChanged(String provider,int state,Bundle extras){}
    private LatLng coord(Location l){return new LatLng(l.getLatitude(),l.getLongitude());}
    private void center(Location l){if(ready)map.moveCamera(CameraUpdateFactory.newLatLngZoom(coord(l),Math.max(14,map.getCameraPosition().zoom)));}
    private void drawFix(){if(me!=null)map.removeAnnotation(me);me=map.addMarker(new MarkerOptions().position(coord(fix)).title("Your GPS location"));}
    private void selectDestination(LatLng p){
        if(!ready)return;follow=false;routeGeneration++;
        routeSteps.clear();routeSummary="";destination=p;if(dest!=null)map.removeAnnotation(dest);if(routeLine!=null){map.removeAnnotation(routeLine);routeLine=null;}
        dest=map.addMarker(new MarkerOptions().position(p).title("Selected destination"));message("Destination selected. Tap Plan route while parked.");
    }
    private boolean recentFix(){return fix!=null&&SystemClock.elapsedRealtimeNanos()-fix.getElapsedRealtimeNanos()<120000000000L;}
    private static boolean uk(LatLng p){return p.getLatitude()>=49.8&&p.getLatitude()<=61.0&&p.getLongitude()>=-9.0&&p.getLongitude()<=2.0;}
    private void confirmRoute(){
        if(!ready||destination==null||!recentFix()){message("Wait for a recent GPS fix and long press a destination.");return;}
        final LatLng a=coord(fix),b=destination;
        if(!uk(a)||!uk(b)){message("This route-planning trial is limited to the UK region.");return;}
        new AlertDialog.Builder(this).setTitle("Plan a trial route?").setMessage("While parked only. Your start and destination coordinates will be sent to the public FOSSGIS OSRM demo routing service, which may log them. No live traffic, automatic rerouting or guaranteed road restrictions. Do not rely on this as your only navigation.").setNegativeButton("Cancel",null).setPositiveButton("Calculate",(d,w)->requestRoute(a,b)).show();
    }
    private void requestRoute(LatLng a,LatLng b){
        if(SystemClock.elapsedRealtime()-lastRoute<5000){message("Please avoid repeated demo routing requests.");return;}lastRoute=SystemClock.elapsedRealtime();
        final int generation=++routeGeneration;message("Calculating route...");
        network.execute(()->{try{
            String url=String.format(Locale.US,"https://routing.openstreetmap.de/routed-car/route/v1/driving/%.6f,%.6f;%.6f,%.6f?overview=full&geometries=geojson&steps=true",a.getLongitude(),a.getLatitude(),b.getLongitude(),b.getLatitude());
            JSONObject route=get(url).getJSONArray("routes").getJSONObject(0);
            JSONArray pts=route.getJSONObject("geometry").getJSONArray("coordinates");
            if(pts.length()<2||pts.length()>100000)throw new IllegalStateException("Invalid route size");
            List<LatLng> line=new ArrayList<>();for(int i=0;i<pts.length();i++){JSONArray p=pts.getJSONArray(i);line.add(new LatLng(p.getDouble(1),p.getDouble(0)));}
            ArrayList<String> steps=new ArrayList<>();JSONArray legs=route.optJSONArray("legs");if(legs!=null)for(int k=0;k<legs.length();k++){JSONArray seg=legs.getJSONObject(k).optJSONArray("steps");if(seg==null)continue;for(int j=0;j<seg.length()&&steps.size()<200;j++){JSONObject st=seg.getJSONObject(j),man=st.optJSONObject("maneuver");String type=man==null?"continue":man.optString("type","continue");String modifier=man==null?"":man.optString("modifier","");String name=st.optString("name","");steps.add(type.replace("_"," ")+" "+modifier+(name.isEmpty()?"":" • "+name)+String.format(Locale.UK," • %.0f m",st.optDouble("distance",0)));}}
            String summary=String.format(Locale.UK,"Route: %.1f miles • approx. %d min (no live traffic)",route.getDouble("distance")/1609.344,Math.round(route.getDouble("duration")/60));
            runOnUiThread(()->{if(closed||generation!=routeGeneration||!ready)return;if(routeLine!=null)map.removeAnnotation(routeLine);routeLine=map.addPolyline(new PolylineOptions().addAll(line).color(Color.rgb(30,120,240)).width(6));follow=false;
                if(line.size()>1){try{org.maplibre.android.geometry.LatLngBounds bounds=new org.maplibre.android.geometry.LatLngBounds.Builder().includes(line).build();map.moveCamera(CameraUpdateFactory.newLatLngBounds(bounds,dp(32)));}catch(Exception ignored){}}
                routeSteps.clear();routeSteps.addAll(steps);routeSummary=summary;message(summary);});
        }catch(Exception e){runOnUiThread(()->{if(generation==routeGeneration)message("Route unavailable. Try later or use an established navigation app.");});}});
    }
    private void showSteps(){
        if(routeSteps.isEmpty()){message("Plan a route first.");return;}
        new AlertDialog.Builder(this).setTitle("Route preview • parked use").setMessage(routeSummary+"\n\n"+android.text.TextUtils.join("\n\n",routeSteps)+"\n\nNot turn-by-turn navigation. Use an established navigation app for live guidance.").setPositiveButton("Close",null).show();
    }
    private void savedPlaces(){
        if(!ready)return;
        android.content.SharedPreferences prefs=getSharedPreferences("saved_places",MODE_PRIVATE);
        ArrayList<String> names=new ArrayList<>();
        for(String key:prefs.getAll().keySet())if(key.startsWith("place:"))names.add(key.substring(6));
        java.util.Collections.sort(names);
        ArrayList<String> items=new ArrayList<>();items.add("Save selected destination");items.addAll(names);
        new AlertDialog.Builder(this).setTitle("Saved places • local only").setItems(items.toArray(new String[0]),(d,i)->{
            if(i==0){
                if(destination==null){message("Select a destination on the map first.");return;}
                if(names.size()>=30){message("Saved places limit reached; remove a place first.");return;}
                LatLng p=destination;EditText entry=new EditText(this);entry.setSingleLine(true);entry.setHint("Place name");
                new AlertDialog.Builder(this).setTitle("Name this destination").setView(entry).setNegativeButton("Cancel",null).setPositiveButton("Save",(a,b)->{
                    String name=entry.getText().toString().trim();if(name.isEmpty()||name.length()>60){message("Use a name of 1–60 characters.");return;}
                    prefs.edit().putString("place:"+name,p.getLatitude()+","+p.getLongitude()).apply();message("Place saved on this phone.");
                }).show();return;
            }
            String name=names.get(i-1);
            new AlertDialog.Builder(this).setTitle(name).setItems(new String[]{"Select destination","Remove saved place"},(a,b)->{
                if(b==1){prefs.edit().remove("place:"+name).apply();message("Saved place removed.");return;}
                try{String[] xy=prefs.getString("place:"+name,"").split(",");LatLng p=new LatLng(Double.parseDouble(xy[0]),Double.parseDouble(xy[1]));selectDestination(p);map.moveCamera(CameraUpdateFactory.newLatLngZoom(p,14));}catch(Exception e){message("Saved coordinates unavailable.");}
            }).show();
        }).setNegativeButton("Close",null).show();
    }
    private void confirmCameras(){
        if(!ready)return;final LatLng center=map.getCameraPosition().target;
        if(!uk(center)){message("Move the map to a UK location.");return;}
        new AlertDialog.Builder(this).setTitle("Load mapped fixed cameras?").setMessage("Queries OpenStreetMap's public Overpass service for mapped fixed camera points within 5 km of the map centre. Coverage may be incomplete or stale. Always obey posted speed limits. No live enforcement or police vehicle data.").setNegativeButton("Cancel",null).setPositiveButton("Load",(d,w)->loadCameras(center)).show();
    }
    private void loadCameras(LatLng center){
        if(SystemClock.elapsedRealtime()-lastCamera<60000){message("Camera queries are limited to one per minute.");return;}lastCamera=SystemClock.elapsedRealtime();
        final int generation=++cameraGeneration;message("Loading mapped camera points...");
        network.execute(()->{try{
            String q=String.format(Locale.US,"[out:json][timeout:15];node[\"highway\"=\"speed_camera\"](around:5000,%.5f,%.5f);out body 300;",center.getLatitude(),center.getLongitude());
            JSONArray list=get("https://overpass-api.de/api/interpreter?data="+URLEncoder.encode(q,"UTF-8")).getJSONArray("elements");
            List<MarkerOptions> points=new ArrayList<>();for(int i=0;i<list.length();i++){JSONObject o=list.getJSONObject(i);if(!o.has("lat")||!o.has("lon"))continue;JSONObject tags=o.optJSONObject("tags");String limit=tags==null?"":tags.optString("maxspeed","");points.add(new MarkerOptions().position(new LatLng(o.getDouble("lat"),o.getDouble("lon"))).title("Mapped fixed camera").snippet(limit.isEmpty()?"Speed limit unverified":("Mapped limit: "+limit+" (verify signage)")));}
            runOnUiThread(()->{if(closed||!ready||generation!=cameraGeneration)return;for(Marker p:cameras)map.removeAnnotation(p);cameras.clear();for(MarkerOptions p:points)cameras.add(map.addMarker(p));message(points.size()+" mapped fixed camera points. Data not exhaustive.");});
        }catch(Exception e){runOnUiThread(()->{if(generation==cameraGeneration)message("Camera data unavailable; no coverage guarantee.");});}});
    }
    private void chooseHazard(){
        if(!ready||destination==null){message("Long press the map to select a hazard point first.");return;}
        final LatLng point=destination;String[] options={"Road obstruction","Roadworks","Flooding","Collision or breakdown"};
        new AlertDialog.Builder(this).setTitle("Local hazard marker • parked use").setItems(options,(d,i)->{
            if(localHazard!=null)map.removeAnnotation(localHazard);localHazard=map.addMarker(new MarkerOptions().position(point).title(options[i]).snippet("Private note; not verified or shared"));message("Local marker added. It is not shared and expires after 15 minutes.");
            hazardTimer.removeCallbacksAndMessages(null);hazardTimer.postDelayed(()->{if(!closed&&localHazard!=null&&map!=null){map.removeAnnotation(localHazard);localHazard=null;message("Temporary local hazard marker expired.");}},900000);
        }).setNegativeButton("Cancel",null).show();
    }
    private JSONObject get(String url)throws Exception{
        HttpURLConnection c=(HttpURLConnection)new URL(url).openConnection();c.setConnectTimeout(12000);c.setReadTimeout(20000);c.setRequestProperty("User-Agent","CarStreamUK-RoutePrototype/0.3 (github.com/Hilde999/Car-stream-Uk)");c.setInstanceFollowRedirects(false);
        try{if(c.getResponseCode()!=200)throw new IllegalStateException("HTTP "+c.getResponseCode());try(InputStream in=c.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){byte[] buf=new byte[8192];int n;while((n=in.read(buf))!=-1){out.write(buf,0,n);if(out.size()>8000000)throw new IllegalStateException("Response too large");}return new JSONObject(out.toString("UTF-8"));}}finally{c.disconnect();}
    }
    @Override protected void onStart(){super.onStart();view.onStart();}
    @Override protected void onResume(){super.onResume();view.onResume();foreground=true;if(permitted())startGps();else startGps();}
    @Override protected void onPause(){foreground=false;if(manager!=null)manager.removeUpdates(this);view.onPause();super.onPause();}
    @Override protected void onStop(){view.onStop();super.onStop();}
    @Override protected void onSaveInstanceState(Bundle b){super.onSaveInstanceState(b);view.onSaveInstanceState(b);}
    @Override public void onLowMemory(){super.onLowMemory();view.onLowMemory();}
    @Override protected void onDestroy(){closed=true;hazardTimer.removeCallbacksAndMessages(null);network.shutdownNow();view.onDestroy();super.onDestroy();}
}
