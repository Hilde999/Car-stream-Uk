package uk.co.carstream.next

import android.Manifest
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.view.View
import android.widget.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AlertDialog
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.content.ContextCompat
import com.google.android.gms.maps.GoogleMap
import com.google.android.libraries.navigation.*
import com.google.android.libraries.places.api.Places
import com.google.android.libraries.places.widget.PlaceAutocomplete

class MainActivity : AppCompatActivity() {
    private val ink = 0xff102126.toInt()
    private val accent = 0xff62e6bc.toInt()
    private lateinit var host: FrameLayout
    private lateinit var status: TextView
    private lateinit var search: Button
    private lateinit var go: Button
    private lateinit var stop: Button
    private lateinit var activate: Button
    private var nav: Navigator? = null
    private var fragment: SupportNavigationFragment? = null
    private var starting = false
    private var generation = 0
    private var guiding = false
    private var destinationName = ""
    private var destroyed = false
    private val permissionLauncher = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (fineLocation()) initialise() else showStatus("Precise location is required. Grant it in Settings, then retry.")
    }
    private val placeLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val data = result.data
        if (result.resultCode == RESULT_OK && data != null && !destroyed) {
            val p = PlaceAutocomplete.getPredictionFromIntent(data)
            if (p != null) plan(p.placeId, p.getFullText(null).toString())
        }
    }
    private fun dp(v: Int) = (v * resources.displayMetrics.density + 0.5f).toInt()
    private fun label(s: String, size: Float, color: Int = Color.WHITE) = TextView(this).apply {
        text = s; textSize = size; setTextColor(color)
        setPadding(dp(16),dp(8),dp(16),dp(8))
    }
    private fun action(s: String, primary: Boolean = false, click: () -> Unit) = Button(this).apply {
        text = s; isAllCaps = false; textSize = 15f
        minHeight = dp(52); setTextColor(if(primary) ink else Color.WHITE)
        backgroundTintList = ColorStateList.valueOf(if(primary) accent else 0xff29444a.toInt())
        setOnClickListener { click() }
    }
    private fun showStatus(s: String) { if (!destroyed) status.text = s }
    private fun fineLocation() = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(ink) }
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, i ->
            val b=i.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            v.setPadding(b.left,b.top,b.right,b.bottom);i
        }
        root.addView(label("CarStream  /  2.0",23f,accent).apply {setTypeface(null,Typeface.BOLD)})
        status=label("Navigation development alpha",14f,0xffc2d2d6.toInt());root.addView(status)
        activate=action("Enable navigation",true){activateNavigation()};root.addView(activate)
        search=action("Where to? Search address or place",true){choosePlace()}.apply{isEnabled=false;visibility=View.GONE}
        root.addView(search)
        host=FrameLayout(this).apply{id=R.id.navigation_host;setBackgroundColor(ink)}
        root.addView(host,LinearLayout.LayoutParams(-1,0,1f))
        val buttons=LinearLayout(this).apply{orientation=LinearLayout.HORIZONTAL;setPadding(dp(8),0,dp(8),dp(8))}
        go=action("Start guidance",true){startGuidance()}.apply{isEnabled=false}
        stop=action("End route"){endRoute()}.apply{isEnabled=false}
        buttons.addView(go,LinearLayout.LayoutParams(0,-2,1f));buttons.addView(stop,LinearLayout.LayoutParams(0,-2,1f));root.addView(buttons)
        root.addView(action("About & provider information"){about()})
        setContentView(root)
        if(BuildConfig.MAPS_API_KEY.isBlank()){
            activate.isEnabled=false
            showStatus("Setup required: Google Maps Platform key missing.")
            host.addView(label("The navigation engine is integrated in source. This build has no service credentials. No simulated map or fake route is shown. A configured development build is required.",17f))
        }else showStatus("Enable while safely parked. Google provides the map, route and guidance.")
    }
    private fun activateNavigation(){
        if(starting||nav!=null||BuildConfig.MAPS_API_KEY.isBlank())return
        if(!fineLocation()){permissionLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION,Manifest.permission.ACCESS_COARSE_LOCATION));return}
        initialise()
    }
    private fun initialise(){
        if(starting||nav!=null||destroyed)return
        starting=true;activate.isEnabled=false;showStatus("Connecting to Google navigation…")
        try{
            if(!Places.isInitialized()) Places.initializeWithNewPlacesApiEnabled(applicationContext,BuildConfig.MAPS_API_KEY)
            NavigationApi.getNavigator(this,object:NavigationApi.NavigatorListener{
                override fun onNavigatorReady(n:Navigator){
                    if(destroyed){n.cleanup();return}
                    starting=false;nav=n
                    n.setTaskRemovedBehavior(Navigator.TaskRemovedBehavior.QUIT_SERVICE)
                    n.setAudioGuidanceSettings(AudioGuidanceSettings.builder().setGuidanceMode(AudioGuidanceSettings.GuidanceMode.VOICE_ALERTS_AND_GUIDANCE).build())
                    val existing=supportFragmentManager.findFragmentById(R.id.navigation_host) as? SupportNavigationFragment
                    val v=existing?:SupportNavigationFragment()
                    if(existing==null)supportFragmentManager.beginTransaction().replace(R.id.navigation_host,v).commitNow()
                    fragment=v
                    v.getMapAsync{map->
                        if(destroyed)return@getMapAsync
                        map.isTrafficEnabled=true
                        if(fineLocation())try{map.isMyLocationEnabled=true}catch(_:SecurityException){}
                        map.followMyLocation(GoogleMap.CameraPerspective.TILTED)
                    }
                    activate.visibility=View.GONE;search.visibility=View.VISIBLE;search.isEnabled=true
                    showStatus("Ready · choose a destination while parked.")
                }
                override fun onError(code:Int){
                    if(destroyed)return
                    starting=false;activate.isEnabled=true
                    showStatus("Navigation setup failed (code "+code+"). Check authorisation, location, network and Google terms.")
                }
            })
        }catch(e:Exception){starting=false;activate.isEnabled=true;showStatus("Navigation initialisation failed. Check configuration.")}
    }
    private fun choosePlace(){
        if(guiding||nav==null)return
        try{placeLauncher.launch(PlaceAutocomplete.IntentBuilder().build(this))}
        catch(e:Exception){showStatus("Destination search unavailable. Check Places API (New).")}
    }
    private fun plan(placeId:String,name:String){
        val n=nav?:return
        if(guiding)return
        val token=++generation
        go.isEnabled=false;search.isEnabled=false;stop.isEnabled=true;destinationName=name
        showStatus("Calculating route to "+name+"…")
        try{
            val waypoint=Waypoint.builder().setPlaceIdString(placeId).build()
            val options=RoutingOptions().travelMode(RoutingOptions.TravelMode.DRIVING)
            n.setDestination(waypoint,options).setOnResultListener{result->
                if(destroyed||token!=generation)return@setOnResultListener
                search.isEnabled=true
                if(result==Navigator.RouteStatus.OK){go.isEnabled=true;showStatus("Route ready · "+destinationName+". Start guidance when ready.")}
                else{go.isEnabled=false;showStatus("Unable to calculate route: "+result+". Choose another destination or retry.")}
            }
        }catch(e:Exception){search.isEnabled=true;go.isEnabled=false;showStatus("Could not create route.")}
    }
    private fun startGuidance(){
        val n=nav?:return
        if(!go.isEnabled||guiding)return
        try{
            n.startGuidance();guiding=true;go.isEnabled=false;search.isEnabled=false
            fragment?.getMapAsync{it.followMyLocation(GoogleMap.CameraPerspective.TILTED)}
            showStatus("Guidance active · "+destinationName+". Keep your attention on the road.")
        }catch(e:Exception){showStatus("Guidance could not start.")}
    }
    private fun endRoute(){
        generation++;nav?.let{it.stopGuidance();it.clearDestinations()}
        guiding=false;go.isEnabled=false;stop.isEnabled=false;search.isEnabled=nav!=null
        showStatus("Route ended · choose your next destination when parked.")
    }
    private fun about(){
        AlertDialog.Builder(this).setTitle("CarStream 2.0 • Navigation alpha")
        .setMessage("Powered by Google Navigation and Places SDKs. Navigation requests and location are processed by Google under its terms. No CarStream location-sharing backend or journey history. This development build needs on-device testing and provider configuration before road use. No ANPR, video, radio, Android Auto or community reporting yet. Full third-party legal notices required before distribution.")
        .setPositiveButton("Close",null).show()
    }
    override fun onDestroy(){
        destroyed=true;generation++
        nav?.let{it.stopGuidance();it.clearDestinations();it.cleanup()};nav=null
        super.onDestroy()
    }
}
