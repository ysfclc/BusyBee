package com.ysfclc.busybee.drivercommandcentre

import android.animation.ValueAnimator
import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.BroadcastReceiver
import android.content.Context
import android.content.IntentFilter
import android.content.ClipData
import android.content.ComponentName
import android.content.ClipboardManager
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.PointF
import android.graphics.RectF
import android.graphics.Color
import android.graphics.drawable.BitmapDrawable
import android.graphics.Typeface
import org.maplibre.android.annotations.Icon
import org.maplibre.android.annotations.IconFactory
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.FillExtrusionLayer
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.SymbolLayer
import android.graphics.drawable.GradientDrawable
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.net.Uri
import android.media.projection.MediaProjectionManager
import android.os.Bundle
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.speech.tts.TextToSpeech
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.inputmethod.InputMethodManager
import android.view.animation.LinearInterpolator
import android.view.View
import android.util.Log
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import org.json.JSONObject
import org.maplibre.android.MapLibre
import org.maplibre.android.annotations.Marker
import org.maplibre.android.annotations.MarkerOptions
import org.maplibre.android.annotations.Polyline
import org.maplibre.android.annotations.PolylineOptions
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.geojson.Feature
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

private data class RoadEvent(val title:String,val category:String,val point:LatLng,val detail:String)

class MainActivity : AppCompatActivity() {
    private lateinit var commands:DriverCommandStore
    private lateinit var mirror:DriverMirrorStore
    private lateinit var locationManager:LocationManager
    private lateinit var mapView:MapView
    private var mapViewCreated=false
    private lateinit var content:FrameLayout
    private lateinit var screenHost:TabScreenHost
    private lateinit var appHeader:View
    private var threeDButton:TextView?=null
    private lateinit var nav:LinearLayout
    private val worker=Executors.newFixedThreadPool(2)
    private val uiCallbacks by lazy { LifecycleSafeUiDispatcher(this) }
    private var map:MapLibreMap?=null
    private val mapStyleState=MapStyleState()
    private var lastLocation:Location?=null
    private var acceptedLocationSample:NavigationLocationSample?=null
    private var tilted=false
    private var activeLoadedStyle:Style?=null
    private var selectedTab="DRIVE"
    private var daylightPhase=DaylightPhase.NIGHT
    private var palette=BusyBeePalettes.forPhase(daylightPhase)
    private var activeMapStyleUri=""
    private lateinit var driveSessionStore:DriveSessionStore
    private var restoredDriveSession:DriveSessionSnapshot?=null
    private var lastDriveSessionWriteAt=0L
    private var activeRouteOrigin:LatLng?=null
    private val themedActions=java.util.WeakHashMap<TextView,Boolean>()
    private var mapTopChrome:LinearLayout?=null
    private var mapQuickFilters:View?=null
    private var navigationTopPanel:View?=null
    private var navigationTopIcon:TextView?=null
    private var navigationTopDistance:TextView?=null
    private var navigationTopInstruction:TextView?=null
    private var mapBottomChrome:LinearLayout?=null
    private var mapWorkspaceDock:View?=null
    private var mapWorkspaceDockDivider:View?=null
    private var mapExternalNavigationAction:View?=null
    private var mapOfferPulse:LinearLayout?=null
    private var mapWorkspaceExtra:View?=null
    private var mapSourceStatus:TextView?=null
    private var mapNearbyBadge:View?=null
    private var mapFloatingControls:View?=null
    private var mapReportAction:View?=null
    private var mapWorkspaceExpanded=false
    private var workspaceTouchStartY=0f
    private var mapDestinationField:EditText?=null
    private var rootContainer:LinearLayout?=null
    private val appearanceHandler=Handler(Looper.getMainLooper())
    private val navigationGpsWatchdogHandler=Handler(Looper.getMainLooper())
    private val navigationGpsWatchdog=object:Runnable {
        override fun run() {
            if(!navigating || !lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) return
            val age=acceptedLocationSample?.let {
                SystemClock.elapsedRealtime()-it.fixElapsedRealtimeMs
            }
            if(age==null || age>10_000L) {
                mapStatus?.text="● WAITING FOR A RELIABLE GPS FIX"
                navigationStatus?.text="GPS SEARCHING · HOLDING LAST POSITION\nETA PAUSED UNTIL A NEW FIX"
                navigationStatus?.setTextColor(palette.warning)
                navigationStatus?.visibility=View.VISIBLE
            }
            navigationGpsWatchdogHandler.postDelayed(this,2_000L)
        }
    }
    private val appearanceTick=object:Runnable {
        override fun run() {
            updateTimeBasedAppearance()
            if(lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                appearanceHandler.postDelayed(this,15*60*1000L)
            }
        }
    }
    private val BG get()=palette.background
    private val PANEL get()=palette.panel
    private val CARD get()=palette.card
    private val WHITE get()=palette.primaryText
    private val MUTED get()=palette.mutedText
    private val MINT get()=palette.accent
    private val AMBER get()=palette.warning
    private var roadEvents:List<RoadEvent> = emptyList()
    private val eventMarkers=mutableListOf<Marker>()
    private val placeMarkers=mutableListOf<Marker>()
    private val placeMarkerFeatures=linkedMapOf<Marker,MapPlaceFeature>()
    private val mapMarkerActions=linkedMapOf<Marker,()->Unit>()
    private var mapPlaces:List<MapPlaceFeature> = emptyList()
    private var lastPlaceFetchCenter:LatLng? = null
    private var lastPlaceFetchAt=0L
    private var placeFetchInProgress=false
    private var lastRenderedPlaceZoom=-1.0
    private val vehicleIconCache=linkedMapOf<String,Icon>()
    private var lastVehicleIconKey:String?=null
    private var vehicleCategory="Compact / sedan"
    private var smoothedVehicleBearing:Double?=null
    private var smoothedNavigationBearing:Double?=null
    private var vehiclePositionAnimator:ValueAnimator?=null
    private var lastNavigationCameraAt=0L
    private var lastNavigationProgressMeters=0.0
    private var searchResultMarker:Marker?=null
    private val reportMarkers=mutableListOf<Marker>()
    private val routeMarkers=mutableListOf<Marker>()
    private var routeCasingPolyline:Polyline?=null
    private var routePolyline:Polyline?=null
    private var routeSummary:TextView?=null
    private var routeActions:LinearLayout?=null
    private var startNavigationAction:TextView?=null
    private var stopNavigationAction:TextView?=null
    private var routeDestinationInput:EditText?=null
    private var activeRoute:RoutePlan?=null
    private var addStopAction:TextView?=null
    private var addStopMode=false
    private var driverMarker:Marker?=null
    private var followLocation=false
    private var centeredOnFirstFix=false
    private var navigating=false
    private var navigationStepIndex=0
    private var navigationAnnouncementStage=0
    private var rerouteInProgress=false
    private var offRouteReadings=0
    private var lastRerouteAt=0L
    private var textToSpeech:TextToSpeech?=null
    private var speechReady=false
    private var navigationInstruction:TextView?=null
    private var navigationStatus:TextView?=null
    private var vehicleProfileSummary:TextView?=null
    private var mapStatus:TextView?=null
    private var mapSummary:TextView?=null
    private var mapSearchPanel:LinearLayout?=null
    private var mapSearchResults:LinearLayout?=null
    private var mapSearchTitle:TextView?=null
    private var mapAlertSummary:TextView?=null
    private var latestNavigationAlert:NavigationAlertSignal?=null
    private var lastMapAlertRefreshAt=0L
    private var weatherSummary="Weather feed not checked"
    private var weatherText:TextView?=null
    private var pendingCapturePlatform = "Uber"
    private val selectedLayers= mutableSetOf(
        "Roadworks","Hazards","Driver reports","Fuel","Parking","EV charging","Food & drink"
    )
    private val quickLayerChips=mutableMapOf<String,TextView>()
    private val navButtons=mutableMapOf<String,TextView>()
    private var sourceSignalReceiverRegistered=false
    private val sourceSignalReceiver=object:BroadcastReceiver() {
        override fun onReceive(context:Context?,intent:Intent?) {
            if(intent?.action==ConnectedAppStore.ACTION_NOTIFICATION_CAPTURED) {
                refreshMapNavigationAlert(force=true)
                refreshMapOfferPulse()
                if(selectedTab=="WORK" || selectedTab=="SOURCES" || selectedTab=="YOU") showTab(selectedTab)
            }
        }
    }
    private val locationListener=object:LocationListener {
        override fun onLocationChanged(location:Location) {
            // GPS and network providers share this listener. Only a fresh, plausible,
            // sufficiently accurate fix may move the marker or advance route guidance.
            if(!acceptLocation(location)) return
            // A location callback can already be queued when onPause() removes updates.
            // Keep an accepted fix, but do not mutate the paused MapLibre view.
            if(!lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) return
            updateTimeBasedAppearance(location)
            updateDriverLocation(location)
        }
    }
    private val documentPicker=registerForActivityResult(ActivityResultContracts.OpenDocument()){uri->if(uri!=null)importDocument(uri)}
    private val nativeCaptureLauncher=registerForActivityResult(ActivityResultContracts.StartActivityForResult()){ result ->
        val data = result.data
        if(result.resultCode==Activity.RESULT_OK && data!=null) {
            val serviceIntent=Intent(this,DriverAppCaptureService::class.java).apply {
                action=DriverAppCaptureService.ACTION_START
                putExtra(DriverAppCaptureService.EXTRA_RESULT_CODE,result.resultCode)
                putExtra(DriverAppCaptureService.EXTRA_RESULT_DATA,data)
                putExtra(DriverAppCaptureService.EXTRA_PLATFORM,pendingCapturePlatform)
            }
            try {
                ContextCompat.startForegroundService(this,serviceIntent)
                Toast.makeText(this,"Screen capture started. Switch to $pendingCapturePlatform Driver and open the screen you want BusyBee to read.",Toast.LENGTH_LONG).show()
                openPlatform(pendingCapturePlatform)
            } catch(error:Exception) {
                Toast.makeText(this,"Could not start native capture: ${error.javaClass.simpleName}",Toast.LENGTH_LONG).show()
            }
        } else {
            Toast.makeText(this,"Screen capture was not granted. Nothing was read.",Toast.LENGTH_SHORT).show()
        }
    }

    override fun onCreate(savedInstanceState:Bundle?) {
        super.onCreate(savedInstanceState)
        try {
        runCatching { stopService(Intent(this,DriverAppCaptureService::class.java)) }
        CrashDiagnostics.install(this)
        CrashDiagnostics.record(this, "activity:onCreate")
        commands=DriverCommandStore(this);mirror=DriverMirrorStore(this)
        driveSessionStore=DriveSessionStore(this)
        restoredDriveSession=driveSessionStore.load()
        restoredDriveSession?.let { session ->
            activeRoute=session.route
            activeRouteOrigin=session.origin
            lastNavigationProgressMeters=session.progressMeters
        }
        vehicleCategory=commands.vehicleProfile().category
        locationManager=getSystemService(LOCATION_SERVICE) as LocationManager
        textToSpeech=TextToSpeech(this) { status ->
            uiCallbacks.post {
                speechReady=status==TextToSpeech.SUCCESS
                if(speechReady) {
                    val engine=textToSpeech ?: return@post
                    val language=engine.setLanguage(Locale.UK)
                    if(language==TextToSpeech.LANG_MISSING_DATA || language==TextToSpeech.LANG_NOT_SUPPORTED) {
                        engine.setLanguage(Locale.getDefault())
                    }
                }
            }
        }
        updateTimeBasedAppearance(force=true)
        restoreMapLayerPreferences()
        MapLibre.getInstance(this)
        applySystemBars()
        mapView=MapView(this);mapView.onCreate(savedInstanceState);mapViewCreated=true
        val root=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setBackgroundColor(BG)}
        appHeader=buildHeader()
        rootContainer=root
        root.addView(appHeader)
        content=FrameLayout(this);root.addView(content,LinearLayout.LayoutParams(-1,0,1f))
        nav=LinearLayout(this).apply{orientation=LinearLayout.HORIZONTAL;setPadding(dp(7),dp(7),dp(7),dp(9));setBackgroundColor(PANEL)}
        root.addView(nav);setContentView(root)
        buildNavigation()
        // Keep MapLibre's native view attached for the full Activity lifetime.
        // Reparenting it on every tab change can tear down/recreate its GL surface.
        screenHost=TabScreenHost(content,buildMapScreen())
        showTab("MAP")
        intent.getStringExtra(DriverAlertManager.EXTRA_OPEN_TAB)?.let { requested ->
            if(requested in setOf("MAP","OFFERS","EARNINGS","DRIVER HUB","SOURCES","DRIVE","WORK","MONEY","YOU","SETTINGS")) showTab(requested)
        }
        mapView.getMapAsync { instance ->
            uiCallbacks.post {
                CrashDiagnostics.record(this,"map:ready")
                map=instance
                instance.addOnMapClickListener { coordinate ->
                    handleRenderedMapTap(instance,coordinate)
                }
                instance.setOnMarkerClickListener { marker ->
                    val action=mapMarkerActions[marker]
                    if(action==null) false else {
                        action.invoke()
                        true
                    }
                }
                configureMapLibreOrnaments(instance)
                instance.addOnCameraMoveStartedListener { reason ->
                    if(reason==MapLibreMap.OnCameraMoveStartedListener.REASON_API_GESTURE) {
                        followLocation=false
                    }
                }
                instance.addOnCameraIdleListener {
                    updateVehicleMarkerOrientation()
                    instance.cameraPosition.target?.let { center ->
                        maybeRefreshMapPlaces(center)
                        renderMapPlaces()
                    }
                }
                val initialStyleUri=palette.mapStyleUri
                activeMapStyleUri=initialStyleUri
                instance.setStyle(Style.Builder().fromUri(initialStyleUri)) { loadedStyle ->
                    activeLoadedStyle=loadedStyle
                    applyLocalRoadLabels(loadedStyle)
                    install3DBuildings(loadedStyle)
                    if(activeMapStyleUri==initialStyleUri) {
                        uiCallbacks.post {
                            mapStyleState.markReady()
                            CrashDiagnostics.record(this,"map:style-loaded")
                            activateMapAfterStyleIfResumed()
                        }
                    }
                }
            }
        }
        } catch(error:Exception) {
            CrashDiagnostics.recordStartupFailure(this,error)
            renderStartupRecovery()
        }
    }

    /**
     * Keep a usable surface if startup fails before the map shell is ready.
     * The diagnostic report omits exception messages and sensitive screen text.
     */
    private fun renderStartupRecovery() {
        runCatching {
            val root=LinearLayout(this).apply {
                orientation=LinearLayout.VERTICAL
                gravity=Gravity.CENTER
                setPadding(dp(24),dp(28),dp(24),dp(28))
                setBackgroundColor(Color.rgb(13,20,29))
            }
            root.addView(TextView(this).apply {
                text="BUSYBEE"
                textSize=25f
                setTextColor(Color.WHITE)
                gravity=Gravity.CENTER
            })
            root.addView(TextView(this).apply {
                text="BusyBee could not finish starting"
                textSize=18f
                setTextColor(Color.WHITE)
                gravity=Gravity.CENTER
                setPadding(0,dp(18),0,dp(10))
            })
            root.addView(TextView(this).apply {
                text="Your stored data has not been intentionally changed. Copy the diagnostic report and share it for troubleshooting."
                textSize=14f
                setTextColor(Color.LTGRAY)
                gravity=Gravity.CENTER
                setPadding(0,0,0,dp(22))
            })
            root.addView(TextView(this).apply {
                text="COPY STARTUP DIAGNOSTICS"
                textSize=14f
                gravity=Gravity.CENTER
                setTextColor(Color.BLACK)
                setPadding(dp(18),dp(14),dp(18),dp(14))
                background=rounded(Color.rgb(111,226,190),12)
                setOnClickListener {
                    runCatching {
                        val clipboard=getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
                        clipboard.setPrimaryClip(ClipData.newPlainText(
                            "BusyBee startup diagnostics",
                            CrashDiagnostics.snapshot(this@MainActivity)
                        ))
                        Toast.makeText(this@MainActivity,"Diagnostics copied.",Toast.LENGTH_LONG).show()
                    }.onFailure {
                        Toast.makeText(this@MainActivity,"Could not copy diagnostics.",Toast.LENGTH_LONG).show()
                    }
                }
            })
            setContentView(root)
        }.onFailure {
            Log.e("BusyBeeStartup","Could not render startup recovery surface",it)
        }
    }

    /** Activates MapLibre only when its style is ready and this Activity is RESUMED. */
    private fun activateMapAfterStyleIfResumed() {
        if (!lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) return
        val activeMap = map ?: return
        if (!mapStyleState.claimActivation(isResumed = true, hasMap = true)) return

        val initialTarget = lastLocation?.let { LatLng(it.latitude, it.longitude) } ?: KRAKOW
        activeMap.cameraPosition = CameraPosition.Builder().target(initialTarget).zoom(15.5).tilt(if(tilted)48.0 else 0.0).build()
        lastLocation?.let(::updateDriverLocation)
        renderRoadEvents()
        renderMapPlaces()
        mapStatus?.text = "● MAP ONLINE"
        restoreDriveSessionPresentation()
        lastLocation?.let { maybeRefreshMapPlaces(LatLng(it.latitude,it.longitude),force=true) }
        refreshRoadIntelligence()
        requestLocation()
    }

    private fun updateTimeBasedAppearance(location:Location?=lastLocation,force:Boolean=false) {
        val phase=SolarLighting.phase(location?.latitude,location?.longitude,System.currentTimeMillis())
        if(!force && phase==daylightPhase) {
            if(map!=null && activeMapStyleUri!=palette.mapStyleUri) reloadMapStyle()
            return
        }
        daylightPhase=phase
        palette=BusyBeePalettes.forPhase(phase)
        applySystemBars()
        rootContainer?.setBackgroundColor(BG)
        if(::appHeader.isInitialized) {
            rootContainer?.let { root ->
                val oldIndex=root.indexOfChild(appHeader)
                val oldParams=appHeader.layoutParams
                val oldVisibility=appHeader.visibility
                if(oldIndex>=0) {
                    root.removeView(appHeader)
                    appHeader=buildHeader()
                    appHeader.visibility=oldVisibility
                    root.addView(appHeader,oldIndex,oldParams)
                }
            }
        }
        if(::nav.isInitialized) nav.setBackgroundColor(PANEL)
        refreshActionPalettes()
        if(::screenHost.isInitialized) {
            if(selectedTab=="DRIVE") updateMapChromePalette() else showTab(selectedTab)
        }
        map?.let(::configureMapLibreOrnaments)
        if(map!=null) {
            if(activeMapStyleUri!=palette.mapStyleUri) reloadMapStyle()
            else {
                renderMapPlaces(force=true)
                activeRoute?.let { route -> map?.let { drawRouteLine(it,route.points) } }
            }
        }
    }

    private fun configureMapLibreOrnaments(instance:MapLibreMap) {
        // Keep MapLibre/OpenFreeMap attribution and logo above the floating route dock.
        // The dock can grow when navigation instructions/actions are visible, so track its height.
        val dockHeight=mapBottomChrome?.height?.takeIf { it>0 } ?: dp(82)
        val bottomMargin=dockHeight+dp(10)
        instance.uiSettings.apply {
            setAttributionEnabled(true)
            setAttributionMargins(dp(10),dp(10),dp(10),bottomMargin)
            setLogoMargins(dp(10),dp(10),dp(10),bottomMargin)
            setAttributionTintColor(if(daylightPhase==DaylightPhase.DAY) Color.DKGRAY else Color.WHITE)
        }
    }

    private fun applySystemBars() {
        window.statusBarColor=BG
        window.navigationBarColor=PANEL
        val lightBars=daylightPhase==DaylightPhase.DAY
        window.decorView.systemUiVisibility=if(lightBars) {
            View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        } else 0
    }

    private fun refreshActionPalettes() {
        themedActions.entries.toList().forEach { (view,primary) ->
            applyActionPalette(view,primary)
        }
    }

    private fun applyActionPalette(view:TextView,primary:Boolean) {
        view.setTextColor(if(primary)palette.actionText else palette.primaryText)
        view.background=GradientDrawable().apply {
            setColor(if(primary)palette.accent else palette.secondary)
            cornerRadius=dp(11).toFloat()
            if(!primary) setStroke(dp(1),palette.stroke)
        }
    }

    private fun updateMapChromePalette() {
        mapTopChrome?.background=rounded(palette.overlay,18)
        mapBottomChrome?.background=rounded(palette.overlay,20)
        mapSearchPanel?.background=rounded(palette.overlay,18)
        mapFloatingControls?.background=rounded(palette.overlay,16)
        mapReportAction?.background=rounded(palette.overlay,18)
        mapOfferPulse?.background=rounded(palette.overlay,18)
        mapAlertSummary?.apply {
            setTextColor(palette.warning)
            background=rounded(palette.secondary,14)
        }
        mapSearchTitle?.setTextColor(palette.accent)
        mapSourceStatus?.setTextColor(palette.mutedText)
        refreshMapQuickLayerChips()
        mapDestinationField?.apply {
            setTextColor(palette.primaryText)
            setHintTextColor(palette.mutedText)
            background=rounded(palette.field,17)
        }
        mapStatus?.setTextColor(palette.accent)
        weatherText?.setTextColor(palette.mutedText)
        mapSummary?.setTextColor(palette.mutedText)
        routeSummary?.setTextColor(palette.primaryText)
        refreshMapOfferPulse()
        navigationStatus?.setTextColor(palette.warning)
        navigationInstruction?.setTextColor(palette.primaryText)
        navigationTopPanel?.background=rounded(palette.overlay,22)
        navigationTopIcon?.setTextColor(palette.accent)
        navigationTopDistance?.setTextColor(palette.accent)
        navigationTopInstruction?.setTextColor(palette.primaryText)
    }

    private fun clearMapAnnotations() {
        val active=map ?: return
        eventMarkers.forEach { active.removeAnnotation(it) };eventMarkers.clear()
        placeMarkers.forEach { active.removeAnnotation(it) };placeMarkers.clear()
        placeMarkerFeatures.clear()
        lastRenderedPlaceZoom=-1.0
        reportMarkers.forEach { active.removeAnnotation(it) };reportMarkers.clear()
        routeMarkers.forEach { active.removeAnnotation(it) };routeMarkers.clear()
        routeCasingPolyline?.let { active.removeAnnotation(it) };routeCasingPolyline=null
        routePolyline?.let { active.removeAnnotation(it) };routePolyline=null
        driverMarker?.let { active.removeAnnotation(it) };driverMarker=null
        searchResultMarker?.let { active.removeAnnotation(it) };searchResultMarker=null
        mapMarkerActions.clear()
    }

    private fun reloadMapStyle() {
        if(!lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) return
        val active=map ?: return
        val nextStyle=palette.mapStyleUri
        if(nextStyle==activeMapStyleUri) return
        val camera=active.cameraPosition
        clearMapAnnotations()
        activeMapStyleUri=nextStyle
        mapStyleState.markLoading()
        try {
            activeLoadedStyle=null
            active.setStyle(Style.Builder().fromUri(nextStyle)) { loadedStyle ->
                activeLoadedStyle=loadedStyle
                applyLocalRoadLabels(loadedStyle)
                install3DBuildings(loadedStyle)
                if(activeMapStyleUri==nextStyle) {
                    uiCallbacks.post {
                        mapStyleState.markReady()
                        camera?.let { active.cameraPosition=it }
                        renderRoadEvents()
                        renderMapPlaces()
                        lastLocation?.let(::updateDriverLocation)
                        redrawActiveRoute()
                        mapStatus?.text=if(navigating)"● NAVIGATION GPS ACTIVE" else "● MAP "+daylightPhase.name
                    }
                }
            }
        } catch(error:Exception) {
            activeMapStyleUri=""
            mapStatus?.text="● MAP STYLE UNAVAILABLE"
            Log.w("BusyBee","Could not switch map style to $nextStyle",error)
        }
    }

    /** Restores the route as a preview; interrupted turn-by-turn guidance requires explicit resume. */
    private fun restoreDriveSessionPresentation() {
        val session=restoredDriveSession ?: return
        restoredDriveSession=null
        setNavigationPresentation(false)
        activeRoute=session.route
        activeRouteOrigin=session.origin
        lastNavigationProgressMeters=session.progressMeters
        navigating=false
        redrawActiveRoute()
        val routeBounds=org.maplibre.android.geometry.LatLngBounds.Builder().includes(session.route.points).build()
        map?.animateCamera(CameraUpdateFactory.newLatLngBounds(routeBounds,dp(56)),650)
        setMapWorkspaceExpanded(true)
        val remainingKm=((session.route.distanceKm*1000.0-session.progressMeters).coerceAtLeast(0.0))/1000.0
        routeSummary?.text=when(session.phase) {
            DriveSessionPhase.INTERRUPTED -> String.format(Locale.US,"NAVIGATION PAUSED · %.1f km remaining · %s · confirm resume",remainingKm,session.route.destinationName)
            DriveSessionPhase.ARRIVED -> "ARRIVED · ${session.route.destinationName}"
            else -> String.format(Locale.US,"ROUTE RESTORED · %d stop(s) · %.1f km · %s",session.route.intermediateStops.size,session.route.distanceKm,session.route.destinationName)
        }
        routeSummary?.visibility=View.VISIBLE
        routeActions?.visibility=if(session.phase==DriveSessionPhase.ARRIVED) View.GONE else View.VISIBLE
        startNavigationAction?.visibility=if(session.phase==DriveSessionPhase.ARRIVED) View.GONE else View.VISIBLE
        startNavigationAction?.text=if(session.phase==DriveSessionPhase.INTERRUPTED) "Resume navigation" else "Start navigation"
        stopNavigationAction?.visibility=View.GONE
        addStopAction?.visibility=if(session.phase==DriveSessionPhase.ARRIVED) View.GONE else View.VISIBLE
        navigationStatus?.visibility=View.GONE
        navigationInstruction?.visibility=View.GONE
        mapStatus?.text=if(session.phase==DriveSessionPhase.ARRIVED) "● DESTINATION REACHED" else "● ROUTE RESTORED"
    }
    private fun drawRouteLine(active:MapLibreMap,points:List<LatLng>) {
        routeCasingPolyline?.let { active.removeAnnotation(it) }
        routePolyline?.let { active.removeAnnotation(it) }
        val casingColor=RouteVisualPolicy.casingColor(daylightPhase)
        routeCasingPolyline=active.addPolyline(
            PolylineOptions().addAll(points).color(casingColor).width(RouteVisualPolicy.CASING_WIDTH)
        )
        routePolyline=active.addPolyline(
            PolylineOptions().addAll(points).color(MINT).width(RouteVisualPolicy.ROUTE_WIDTH)
        )
    }

    private fun redrawActiveRoute() {
        val route=activeRoute ?: return
        val active=map ?: return
        if(!mapStyleState.isReady) return
        drawRouteLine(active,route.points)
        val origin=activeRouteOrigin ?: lastLocation?.let { LatLng(it.latitude,it.longitude) }
        val factory=IconFactory.getInstance(this)
        val night=daylightPhase==DaylightPhase.NIGHT
        origin?.let { point ->
            val icon=factory.fromBitmap(MapIconArtwork.routeEndpoint(this,false,night))
            active.addMarker(MarkerOptions().position(point).title("Route starts here").icon(icon))?.let { marker ->
                routeMarkers.add(marker)
                mapMarkerActions[marker]={showMapDestinationDetails("Route start","Start of the restored BusyBee route",point,"ROUTE START",allowSave=true)}
            }
        }
        route.intermediateStops.forEachIndexed { index,stop ->
            val icon=factory.fromBitmap(MapIconArtwork.routeEndpoint(this,true,night))
            active.addMarker(MarkerOptions().position(stop.location).title("Personal stop ${index+1}").snippet(stop.displayName).icon(icon))?.let { marker ->
                routeMarkers.add(marker)
                mapMarkerActions[marker]={showMapDestinationDetails(stop.displayName,"Personal stop ${index+1} in your BusyBee route",stop.location,"ROUTE STOP",allowSave=true,onRemove={removeRouteStop(stop)})}
            }
        }
        val destinationIcon=factory.fromBitmap(MapIconArtwork.routeEndpoint(this,true,night))
        active.addMarker(MarkerOptions().position(route.destination).title("Destination").snippet(route.destinationName).icon(destinationIcon))
            ?.let { marker ->
                routeMarkers.add(marker)
                mapMarkerActions[marker]={showMapDestinationDetails(route.destinationName,"Final destination in your BusyBee route",route.destination,"ROUTE DESTINATION",allowSave=true)}
            }
    }

    private fun buildHeader():View {
        val box=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setPadding(dp(17),dp(12),dp(17),dp(10));setBackgroundColor(BG)}
        val row=LinearLayout(this).apply{gravity=Gravity.CENTER_VERTICAL}
        row.addView(label("BusyBee",23f,WHITE,true).apply{letterSpacing=0f})
        row.addView(View(this),LinearLayout.LayoutParams(0,1,1f))
        val diagnostics=label("⋯",22f,AMBER,true).apply {
            contentDescription="Copy diagnostics"
            gravity=Gravity.CENTER
            setPadding(dp(8),dp(2),dp(8),dp(2))
            background=rounded(CARD,12)
            setOnClickListener {
                safeUiAction("copy diagnostics") {
                    CrashDiagnostics.record(this@MainActivity,"diagnostics:copy")
                    val clipboard=getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(ClipData.newPlainText("BusyBee diagnostics",CrashDiagnostics.snapshot(this@MainActivity)))
                    Toast.makeText(this@MainActivity,"Diagnostics copied. Paste the report into the chat.",Toast.LENGTH_LONG).show()
                }
            }
        }
        row.addView(action("SETTINGS",false){showTab("SETTINGS")},LinearLayout.LayoutParams(dp(82),dp(34)).apply{marginStart=dp(8)})
        row.addView(diagnostics,LinearLayout.LayoutParams(-2,dp(30)).apply{marginStart=dp(8)})
        box.addView(row)
        return box
    }

    private fun buildNavigation() {
        nav.removeAllViews()
        listOf("DRIVE","WORK","MONEY","YOU").forEach { tab ->
            val title=tab.lowercase(Locale.ROOT).replaceFirstChar { it.uppercase(Locale.ROOT) }
            val artworkName=when(tab) {
                "DRIVE" -> "MAP"
                "WORK" -> "OFFERS"
                "MONEY" -> "EARNINGS"
                else -> "DRIVER HUB"
            }
            val icon=BitmapDrawable(resources,MapIconArtwork.tab(this,artworkName)).apply {
                setBounds(0,0,dp(22),dp(22))
                setTint(MUTED)
            }
            val b=label(title,12f,MUTED,true).apply{
                gravity=Gravity.CENTER
                minHeight=dp(56)
                contentDescription=title
                setPadding(dp(5),dp(5),dp(5),dp(5))
                setCompoundDrawables(null,icon,null,null)
                compoundDrawablePadding=dp(3)
                setOnClickListener{safeUiAction("open $title"){showTab(tab)}}
            }
            navButtons[tab]=b
            nav.addView(b,LinearLayout.LayoutParams(0,dp(56),1f))
        }
    }
    private fun showTab(tab:String) {
        val destination=when(tab) {
            "MAP" -> "DRIVE"
            "OFFERS" -> "WORK"
            "EARNINGS" -> "MONEY"
            "DRIVER HUB" -> "YOU"
            else -> tab
        }
        CrashDiagnostics.record(this,"tab:$destination")
        val mapSelected=destination=="DRIVE"
        appHeader.visibility=if(mapSelected) View.GONE else View.VISIBLE
        // Drive owns the full screen. Its workspace shortcuts live inside the map dock;
        // the global navigation rail is reserved for the non-map workspaces.
        nav.visibility=if(mapSelected)View.GONE else View.VISIBLE
        selectedTab=destination
        nav.setBackgroundColor(PANEL)
        navButtons.forEach { (key,b) ->
            val selected=key==destination
            val tint=if(selected)WHITE else MUTED
            b.setTextColor(tint)
            b.compoundDrawables[1]?.setTint(tint)
            b.background=rounded(if(selected)palette.selected else Color.TRANSPARENT,14)
        }
        if(mapSelected) {
            updateMapSourceStatus()
            refreshMapOfferPulse()
            screenHost.showMap()
            return
        }
        val view=when(destination) {
            "WORK" -> buildWorkScreen()
            "MONEY" -> buildEarningsScreen()
            "YOU" -> buildDriverHubScreen()
            "SETTINGS" -> buildSettingsScreen()
            "SOURCES" -> buildSourcesScreen()
            else -> buildDriverHubScreen()
        }
        screenHost.show(view)
    }

    private fun buildWorkScreen():View {
        val captureStore=DriverAppCaptureStore(this)
        val offersResult=runCatching { commands.offers() }
        val nowEpochMs=System.currentTimeMillis()
        val liveOffers=offersResult.getOrDefault(emptyList()).filter {
            it.status.equals("pending",true) && DriverOfferFreshnessPolicy.isFresh(it.capturedAt,nowEpochMs)
        }
        val observationsResult=runCatching { captureStore.recent(50) }
        val noticesResult=runCatching { commands.notices(20) }
        val historyResult=runCatching { mirror.recent(100) }
        val providerEventsResult=runCatching {
            // Legacy stores are projected read-only into the same durable event ledger;
            // accessibility events already enter that ledger from the live service.
            LegacyProviderActivityProjector(commands,mirror).project(100)
            SqliteProviderEventRepository(mirror).events(120)
        }
        val providerActivityResult=providerEventsResult.map {
            ProviderJourneyStateReducer.reduce(it,nowEpochMs)
        }
        val routeSession=activeRoute?.let { route ->
            val origin=activeRouteOrigin ?: restoredDriveSession?.origin
            origin?.let {
                val phase=when {
                    navigating -> DriveSessionPhase.NAVIGATING
                    restoredDriveSession?.phase==DriveSessionPhase.INTERRUPTED -> DriveSessionPhase.INTERRUPTED
                    restoredDriveSession?.phase==DriveSessionPhase.ARRIVED -> DriveSessionPhase.ARRIVED
                    else -> DriveSessionPhase.ROUTE_PREVIEW
                }
                DriveSessionSnapshot(
                    phase=phase,
                    route=route,
                    origin=it,
                    progressMeters=lastNavigationProgressMeters,
                    updatedAtMillis=nowEpochMs
                )
            }
        }
        val workspaceSnapshot=DriverWorkspaceStateBuilder.build(
            nowEpochMs=nowEpochMs,
            offers=offersResult.getOrDefault(emptyList()),
            providerEvents=providerEventsResult.getOrDefault(emptyList()),
            navigation=routeSession,
            sources=workspaceSourceStatuses(nowEpochMs,noticesResult.getOrDefault(emptyList())),
            pendingEvidenceReviewCount=observationsResult.getOrDefault(emptyList()).size
        )
        val failures=listOf(
            "offers" to offersResult.exceptionOrNull(),
            "captured observations" to observationsResult.exceptionOrNull(),
            "notifications" to noticesResult.exceptionOrNull(),
            "saved records" to historyResult.exceptionOrNull(),
            "provider state" to providerActivityResult.exceptionOrNull()
        ).filter { it.second != null }.map { it.first }
        return ComposeView(this).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                BusyBeeTheme {
                    WorkScreen(
                        offers=offersResult.getOrDefault(emptyList()),
                        observations=observationsResult.getOrDefault(emptyList()),
                        notices=noticesResult.getOrDefault(emptyList()),
                        history=historyResult.getOrDefault(emptyList()),
                        workspace=workspaceSnapshot,
                        rankedOffers=OfferEngine.rank(
                            liveOffers,
                            num("cost_per_km",0.85),
                            num("min_per_hour",35.0),
                            num("max_pickup",8.0),
                            num("min_rating",0.0)
                        ),
                        unrankedCurrencyCount=liveOffers.count { !it.currency.equals("PLN",true) },
                        loadError=failures.takeIf { it.isNotEmpty() }?.joinToString(),
                        onRetry={ safeUiAction("reload Work data") { showTab("WORK") } },
                        onOpenOffer={ platform -> safeUiAction("open driver app") { openPlatform(platform) } },
                        onSkipOffer={ id -> safeUiAction("skip offer") { commands.updateOfferStatus(id,"skipped");showTab("WORK") } },
                        onReviewObservation={ observation -> safeUiAction("review captured evidence") { reviewNativeObservation(observation) } },
                        onDiscardObservation={ id -> safeUiAction("delete captured evidence") { captureStore.delete(id);showTab("WORK") } }
                    )
                }
            }
        }
    }

    private fun workspaceSourceStatuses(nowEpochMs:Long, notices:List<CapturedNotice>):List<DriverSourceStatus> {
        val providers=listOf(
            Triple("uber","Uber","com.ubercab.driver"),
            Triple("bolt","Bolt","ee.mtakso.driver")
        )
        return providers.flatMap { (id,label,packageName) ->
            val captureEnabled=ConnectedAppStore.isAccessibilityCaptureEnabled(this,packageName)
            val captureHealth=DriverCaptureHealth.snapshot(this,packageName)
            val captureLast=captureHealth.lastSavedAt ?: captureHealth.lastEventAt
            val capturePermission=isDriverAppLiveListenerEnabled()
            val captureState=when {
                !captureEnabled -> DriverSourceHealth.DISABLED
                !capturePermission -> DriverSourceHealth.NEEDS_PERMISSION
                captureLast==null -> DriverSourceHealth.READY_NO_SIGNAL
                DriverOfferFreshnessPolicy.isFresh(captureLast,nowEpochMs) -> DriverSourceHealth.RECEIVING
                else -> DriverSourceHealth.STALE
            }
            val notificationEnabled=ConnectedAppStore.isNotificationCaptureEnabled(this,packageName)
            val notificationLast=notices.filter { it.platform.contains(label,true) }
                .maxOfOrNull { it.capturedAt }
            val notificationPermission=notificationAccessEnabled()
            val notificationState=when {
                !notificationEnabled -> DriverSourceHealth.DISABLED
                !notificationPermission -> DriverSourceHealth.NEEDS_PERMISSION
                notificationLast==null -> DriverSourceHealth.READY_NO_SIGNAL
                DriverOfferFreshnessPolicy.isFresh(notificationLast,nowEpochMs) -> DriverSourceHealth.RECEIVING
                else -> DriverSourceHealth.STALE
            }
            listOf(
                DriverSourceStatus(
                    id="$id-accessibility",
                    label="$label visible UI",
                    enabled=captureEnabled,
                    health=captureState,
                    lastSignalAtEpochMs=captureLast,
                    detail=if(captureEnabled && !capturePermission) "Android Accessibility permission required" else captureHealth.lastOutcome
                ),
                DriverSourceStatus(
                    id="$id-notifications",
                    label="$label notifications",
                    enabled=notificationEnabled,
                    health=notificationState,
                    lastSignalAtEpochMs=notificationLast,
                    detail=if(notificationEnabled && !notificationPermission) "Android notification access required" else null
                )
            )
        }
    }

    private fun showMainMenu() {
        val tabs=arrayOf("Drive","Work","Money","You","Settings","Sources")
        AlertDialog.Builder(this)
            .setTitle("BusyBee")
            .setItems(tabs) { _, index -> showTab(tabs[index].uppercase(Locale.ROOT)) }
            .show()
    }

    private fun restoreMapLayerPreferences() {
        val preferences=getSharedPreferences("busybee_map_preferences",MODE_PRIVATE)
        val saved=preferences.getStringSet("visible_layers",null)
        val migrated=preferences.getBoolean("food_layer_default_migration_v1",false)
        val restored=MapLayerPreferencePolicy.restore(saved,migrated,selectedLayers.toSet())
        selectedLayers.clear()
        selectedLayers.addAll(restored)
        if(!migrated) {
            preferences.edit()
                .putBoolean("food_layer_default_migration_v1",true)
                .putStringSet("visible_layers",HashSet(restored))
                .apply()
        }
    }

    private fun persistMapLayerPreferences() {
        getSharedPreferences("busybee_map_preferences",MODE_PRIVATE)
            .edit()
            .putStringSet("visible_layers",HashSet(selectedLayers))
            .apply()
    }

    private fun buildSettingsScreen():View {
        val root=columnScroll()
        root.addView(section("SETTINGS","One place for app preferences, driver-app handoff and source permissions."))

        root.addView(section("DRIVER APPS","Open the official apps. BusyBee does not accept or decline rides for you."))
        val apps=card()
        listOf("Uber" to "com.ubercab.driver","Bolt" to "ee.mtakso.driver").forEach { (platform,packageName) ->
            val installed=packageManager.getLaunchIntentForPackage(packageName)!=null
            val row=LinearLayout(this).apply {
                orientation=LinearLayout.HORIZONTAL
                gravity=Gravity.CENTER_VERTICAL
                setPadding(0,dp(6),0,dp(6))
            }
            val info=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL }
            info.addView(label("$platform Driver",12f,WHITE,true))
            info.addView(label(if(installed)"Installed · launch available" else "Not detected on this device",9f,if(installed)MINT else AMBER,false).apply { setPadding(0,dp(3),0,0) })
            row.addView(info,LinearLayout.LayoutParams(0,-2,1f))
            row.addView(action("OPEN",true){openPlatform(platform)},LinearLayout.LayoutParams(dp(88),dp(42)))
            apps.addView(row)
            apps.addView(divider())
        }
        apps.addView(label(
            "App handoff only: Android opens Uber Driver or Bolt Driver. BusyBee's live listener is read-only and limited to those packages. It cannot tap, type, accept, decline or change anything inside them.",
            10f,MUTED,false
        ).apply { setPadding(0,dp(8),0,0) })
        root.addView(apps)

        root.addView(section("SOURCE ACCESS & CAPTURE","Review what BusyBee can read and revoke access in Android at any time."))
        root.addView(buildCaptureSettingsCard())
        root.addView(action("OPEN DATA SOURCE CATALOGUE",false){showTab("SOURCES")}.apply { setPadding(0,dp(8),0,dp(8)) })

        root.addView(section("BUSYBEE ALERTS","Local alerts are separate from Android ride-app notification access."))
        val alertCard=card()
        val alertsAllowed=DriverAlertManager.notificationsAllowed(this)
        val alertsEnabled=DriverAlertManager.alertsEnabled(this)
        alertCard.addView(label(
            when {
                !alertsAllowed -> "Android notification permission required"
                alertsEnabled -> "BusyBee driver alerts are on"
                else -> "BusyBee driver alerts are muted"
            },11f,if(alertsAllowed&&alertsEnabled)MINT else AMBER,true
        ))
        alertCard.addView(action(
            when {
                !alertsAllowed -> "GRANT NOTIFICATION PERMISSION"
                alertsEnabled -> "MUTE BUSYBEE ALERTS"
                else -> "ENABLE BUSYBEE ALERTS"
            },true
        ) {
            if(!alertsAllowed) requestBusyBeeAlerts()
            else {
                DriverAlertManager.setAlertsEnabled(this,!alertsEnabled)
                showTab("SETTINGS")
            }
        })
        root.addView(alertCard)

        root.addView(section("MAP PREFERENCES","Choose which nearby places and road observations appear on Drive."))
        val mapCard=card()
        mapCard.addView(label("VISIBLE LAYERS",10f,MINT,true))
        mapCard.addView(label(selectedLayers.sorted().joinToString(" · ").ifBlank { "No map layers selected" },10f,MUTED,false).apply { setPadding(0,dp(5),0,dp(8)) })
        mapCard.addView(action("MANAGE MAP LAYERS",true){showMapLayersDialog()})
        root.addView(mapCard)

        root.addView(section("VEHICLE & OFFER ECONOMICS","The same saved vehicle cost assumption is used by offer ranking."))
        root.addView(buildVehicleCard())
        root.addView(action("EDIT OFFER DECISION RULES",false){showOfferRulesDialog()}.apply { setPadding(0,dp(8),0,dp(8)) })

        root.addView(section("PRIVACY & DATA","BusyBee keeps its local records on this device. Source access is controlled by Android permissions."))
        root.addView(card().apply {
            addView(label("Read-only driver-app listener",10f,WHITE,true))
            addView(label("Accessibility permission is optional. It observes visible text events only in the selected driver apps. Turn it off in Android Accessibility Settings to stop this source.",9f,MUTED,false).apply { setPadding(0,dp(4),0,dp(7)) })
            addView(action("OPEN ANDROID ACCESSIBILITY SETTINGS",false){startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))})
            addView(action("OPEN ANDROID APP SETTINGS",false){
                startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:$packageName")))
            }.apply { setPadding(0,dp(6),0,0) })
        })
        return root
    }

    private fun showOfferRulesDialog() {
        val panel=LinearLayout(this).apply {
            orientation=LinearLayout.VERTICAL
            setPadding(dp(18),0,dp(18),0)
        }
        val cost=field("Vehicle cost per km (PLN)",commands.setting("cost_per_km","0.85"))
        val minHour=field("Minimum net per hour (PLN)",commands.setting("min_per_hour","35"))
        val maxPickup=field("Maximum pickup distance (km)",commands.setting("max_pickup","8"))
        val minRating=field("Minimum passenger rating (0 = ignore)",commands.setting("min_rating","0"))
        listOf(cost,minHour,maxPickup,minRating).forEach { panel.addView(it) }
        AlertDialog.Builder(this).setTitle("Offer decision rules")
            .setView(panel)
            .setNegativeButton("Cancel",null)
            .setPositiveButton("Save rules") { _,_ ->
                val fields=listOf(cost,minHour,maxPickup,minRating)
                val defaults=listOf(0.85,35.0,8.0,0.0)
                val values=fields.mapIndexed { index, edit ->
                    val raw=edit.text.toString().replace(',','.').trim()
                    if(raw.isBlank()) defaults[index] else raw.toDoubleOrNull()
                }
                if(values.any { it==null || it<0.0 }) {
                    Toast.makeText(this,"Enter valid non-negative numbers for all four rules.",Toast.LENGTH_LONG).show()
                    return@setPositiveButton
                }
                commands.setSetting("cost_per_km",values[0].toString())
                commands.setSetting("min_per_hour",values[1].toString())
                commands.setSetting("max_pickup",values[2].toString())
                commands.setSetting("min_rating",values[3].toString())
                showTab("SETTINGS")
            }.show()
    }

    private fun showMapLayersDialog() {
        if(selectedTab!="DRIVE") showTab("MAP")
        val panel=mapSearchPanel ?: return
        val results=mapSearchResults ?: return
        panel.visibility=View.VISIBLE
        mapSearchTitle?.text="MAP LAYERS"
        results.removeAllViews()
        val layers=listOf(
            "Fuel" to "Fuel stations and services",
            "Parking" to "Car parks and parking areas",
            "EV charging" to "Charging locations",
            "Food & drink" to "Restaurants, cafes and shops",
            "Healthcare" to "Pharmacies and healthcare",
            "Toilets" to "Public toilets",
            "Roadworks" to "Mapped construction and roadworks",
            "Hazards" to "Mapped road hazards",
            "Driver reports" to "Reports submitted by drivers"
        )
        layers.forEach { (name,description) ->
            val enabled=selectedLayers.contains(name)
            val row=LinearLayout(this).apply {
                orientation=LinearLayout.HORIZONTAL
                gravity=Gravity.CENTER_VERTICAL
                setPadding(dp(2),dp(8),dp(2),dp(8))
            }
            val details=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL }
            details.addView(label(name,11f,palette.primaryText,true))
            details.addView(label(description,8f,palette.mutedText,false).apply { setPadding(0,dp(2),0,0) })
            row.addView(details,LinearLayout.LayoutParams(0,-2,1f))
            row.addView(action(if(enabled)"On" else "Off",enabled) {
                if(selectedLayers.contains(name)) selectedLayers.remove(name) else selectedLayers.add(name)
                persistMapLayerPreferences()
                refreshMapQuickLayerChips()
                renderRoadEvents()
                renderMapPlaces(force=true)
                updateMapSummary()
                showMapLayersDialog()
            },LinearLayout.LayoutParams(dp(66),dp(36)))
            results.addView(row)
            results.addView(divider())
        }
        results.addView(label("Map data remains limited to the sources described in Sources. A visible layer is not a promise of live traffic coverage.",8f,palette.mutedText,false)
            .apply { setPadding(0,dp(8),0,dp(5)) })
    }

    private fun styleMapQuickLayerChip(chip:TextView,layer:String,title:String) {
        val selected=selectedLayers.contains(layer)
        chip.setTextColor(if(selected)palette.primaryText else palette.mutedText)
        chip.background=GradientDrawable().apply {
            setColor(if(selected)palette.selected else palette.overlay)
            cornerRadius=dp(22).toFloat()
            setStroke(dp(1),if(selected)palette.accent else palette.stroke)
        }
        chip.contentDescription=title + " map layer, " + (if(selected)"on" else "off")
    }

    private fun refreshMapQuickLayerChips() {
        quickLayerChips.forEach { (layer,chip) ->
            styleMapQuickLayerChip(chip,layer,chip.text.toString())
        }
    }

    private fun mapQuickLayerChip(layer:String,title:String):TextView {
        val chip=label(title,11f,if(selectedLayers.contains(layer))WHITE else MUTED,true).apply {
            gravity=Gravity.CENTER
            minHeight=dp(44)
            setPadding(dp(14),0,dp(14),0)
        }
        quickLayerChips[layer]=chip
        styleMapQuickLayerChip(chip,layer,title)
        chip.setOnClickListener {
            if(selectedLayers.contains(layer)) selectedLayers.remove(layer) else selectedLayers.add(layer)
            persistMapLayerPreferences()
            styleMapQuickLayerChip(chip,layer,title)
            renderMapPlaces(force=true)
            renderRoadEvents()
            updateMapSummary()
        }
        return chip
    }

    private fun setMapWorkspaceExpanded(expanded:Boolean) {
        mapWorkspaceExpanded=expanded
        mapWorkspaceExtra?.visibility=if(expanded)View.VISIBLE else View.GONE
        val sheetHeight=NavigationCockpitLayoutPolicy.bottomSheetHeightDp(navigating,expanded)
        val showDock=NavigationCockpitLayoutPolicy.workspaceDockVisible(navigating,expanded)
        mapWorkspaceDock?.visibility=if(showDock)View.VISIBLE else View.GONE
        mapWorkspaceDockDivider?.visibility=if(showDock)View.VISIBLE else View.GONE
        mapBottomChrome?.let { sheet ->
            // buildMapScreen configures the sheet before it is attached to the frame.
            // A detached View has no LayoutParams yet, so defer the size update safely.
            sheet.layoutParams?.let { params ->
                params.height=dp(sheetHeight)
                sheet.layoutParams=params
                sheet.requestLayout()
            }
        }
        mapReportAction?.let { report ->
            (report.layoutParams as? FrameLayout.LayoutParams)?.let { params ->
                params.bottomMargin=dp(NavigationCockpitLayoutPolicy.actionReportBottomMarginDp(navigating,expanded))
                report.layoutParams=params
            }
        }
        mapFloatingControls?.let { controls ->
            (controls as? LinearLayout)?.getChildAt(0)?.visibility=if(navigating)View.GONE else View.VISIBLE
            (controls.layoutParams as? FrameLayout.LayoutParams)?.let { params ->
                params.bottomMargin=dp(NavigationCockpitLayoutPolicy.floatingControlsBottomMarginDp(navigating,expanded))
                controls.layoutParams=params
            }
        }
        mapExternalNavigationAction?.visibility=if(navigating)View.GONE else View.VISIBLE
    }

    private fun setNavigationPresentation(active:Boolean) {
        val exploreChromeVisible=NavigationCockpitLayoutPolicy.exploreChromeVisible(active,addStopMode)
        mapTopChrome?.visibility=if(exploreChromeVisible)View.VISIBLE else View.GONE
        mapQuickFilters?.visibility=if(active)View.GONE else View.VISIBLE
        navigationTopPanel?.visibility=if(active && !addStopMode)View.VISIBLE else View.GONE
        if(active) {
            if(!addStopMode) mapSearchPanel?.visibility=View.GONE
            mapOfferPulse?.visibility=View.GONE
        } else {
            mapTopChrome?.visibility=View.VISIBLE
            refreshMapOfferPulse()
        }
        setMapWorkspaceExpanded(mapWorkspaceExpanded)
        if(activeRoute!=null) {
            routeActions?.visibility=View.VISIBLE
            startNavigationAction?.visibility=if(active)View.GONE else View.VISIBLE
            stopNavigationAction?.visibility=if(active)View.VISIBLE else View.GONE
            addStopAction?.visibility=View.VISIBLE
        }
        if(mapStyleState.isReady) renderMapPlaces(force=true)
        mapNearbyBadge?.visibility=if(active)View.GONE else View.VISIBLE
        mapAlertSummary?.apply {
            maxLines=NavigationCockpitLayoutPolicy.alertSummaryMaxLines(active)
            ellipsize=android.text.TextUtils.TruncateAt.END
            textSize=if(active)10.5f else 10f
            setPadding(dp(11),dp(if(active)5 else 9),dp(11),dp(if(active)5 else 9))
        }
        navigationStatus?.setTextColor(if(active)palette.accent else palette.warning)
        navigationStatus?.textSize=if(active)14f else 9f
        routeSummary?.textSize=if(active)18f else 12f
        routeSummary?.maxLines=if(active)1 else 2
        navigationTopPanel?.let { panel ->
            (panel.layoutParams as? FrameLayout.LayoutParams)?.let { params ->
                params.height=dp(if(active)118 else 82)
                params.topMargin=dp(if(active)12 else 98)
                panel.layoutParams=params
            }
        }
        navigationTopIcon?.textSize=if(active)40f else 34f
        navigationTopDistance?.textSize=if(active)14f else 10f
        navigationTopInstruction?.textSize=if(active)20f else 14f
        mapReportAction?.let { report ->
            val size=dp(if(active)56 else 50)
            report.layoutParams=report.layoutParams.apply { width=size; height=size }
        }
        routeActions?.let { actions ->
            val actionHeight=dp(if(active)52 else 46)
            actions.layoutParams=actions.layoutParams.apply { height=actionHeight }
            for(index in 0 until actions.childCount) {
                val child=actions.getChildAt(index)
                child.layoutParams=child.layoutParams.apply { height=actionHeight }
            }
        }
        mapFloatingControls?.let { controls ->
            (controls as? LinearLayout)?.getChildAt(1)?.let { recenter ->
                recenter.layoutParams=recenter.layoutParams.apply {
                    width=dp(if(active)56 else 48)
                    height=dp(if(active)56 else 46)
                }
            }
            (controls.layoutParams as? FrameLayout.LayoutParams)?.let { params ->
                params.width=if(active)dp(66) else -2
                controls.layoutParams=params
            }
        }
    }

    private fun updateNavigationTopPrompt(instruction:String,distanceMeters:Double?,modifier:String?) {
        navigationTopIcon?.text=NavigationPromptPolicy.turnGlyph(modifier)
        navigationTopDistance?.text=distanceMeters?.let { NavigationPromptPolicy.distanceLabel(it) } ?: "FOLLOW ROUTE"
        navigationTopInstruction?.text=instruction
    }

    private fun updateNavigationTripSummary(gpsLive:Boolean=true) {
        val route=activeRoute ?: return
        val summary=NavigationSummaryMath.calculate(
            totalDistanceMeters=route.distanceKm*1000.0,
            totalDurationMinutes=route.durationMinutes,
            progressMeters=lastNavigationProgressMeters,
            nowMillis=System.currentTimeMillis()
        )
        val gpsLabel=if(gpsLive) "GPS LIVE" else "GPS SEARCHING"
        val status=if(summary==null) {
            "$gpsLabel · ETA ESTIMATE UNAVAILABLE"
        } else {
            val arrival=android.text.format.DateFormat.format("HH:mm",summary.estimatedArrivalTimeMillis)
            val remainingKm=summary.remainingDistanceMeters/1000.0
            val remainingMinutes=kotlin.math.ceil(summary.remainingDurationMinutes).toInt().coerceAtLeast(0)
            String.format(
                Locale.US,
                "%s · EST. ARRIVAL %s\n%.1f KM LEFT · %d MIN · NO LIVE TRAFFIC",
                gpsLabel,arrival,remainingKm,remainingMinutes
            )
        }
        navigationStatus?.text=status
        navigationStatus?.setTextColor(if(gpsLive)palette.accent else palette.warning)
        navigationStatus?.visibility=if(navigating)View.VISIBLE else View.GONE
    }

    private fun refreshMapOfferPulse() {
        val pulse=mapOfferPulse ?: return
        if(navigating) {
            pulse.visibility=View.GONE
            return
        }
        val now=System.currentTimeMillis()
        val providerActivity=runCatching {
            ProviderJourneyStateReducer.reduce(SqliteProviderEventRepository(mirror).events(80),now)
        }.getOrDefault(emptyList())
        val latestProviderEvent=ProviderJourneyStateReducer.focusEvent(providerActivity,now)
        val freshProviderEvent=latestProviderEvent?.takeIf { ProviderJourneyStateReducer.isFresh(it,now) }
        val lifecycleOverride=freshProviderEvent?.takeIf { it.type in setOf(
            ProviderEventType.OFFER_ACCEPTED,
            ProviderEventType.TRIP_STARTED,
            ProviderEventType.TRIP_COMPLETED,
            ProviderEventType.TRIP_CANCELLED
        ) }
        pulse.removeAllViews()
        if(lifecycleOverride!=null) {
            val providerLabel=when(lifecycleOverride.provider) {
                ProviderId.UBER -> "UBER"
                ProviderId.BOLT -> "BOLT"
                ProviderId.OTHER -> "OTHER"
            }
            val text=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL }
            text.addView(label(
                "${ProviderJourneyStateReducer.statusLabel(lifecycleOverride,true)} · $providerLabel",
                9f,MINT,true
            ).apply { maxLines=1 })
            text.addView(label(
                "${ProviderJourneyStateReducer.detailLabel(lifecycleOverride)} · ${ProviderJourneyStateReducer.sourceLabel(lifecycleOverride)}",
                9f,WHITE,false
            ).apply { maxLines=2 })
            pulse.addView(text,LinearLayout.LayoutParams(0,-2,1f))
            pulse.addView(action("REVIEW",true){showTab("WORK")},LinearLayout.LayoutParams(dp(92),dp(40)))
            pulse.visibility=View.VISIBLE
            return
        }
        val pending=runCatching {
            commands.offers().filter {
                it.status.equals("pending",true) && DriverOfferFreshnessPolicy.isFresh(it.capturedAt,now)
            }
        }.getOrDefault(emptyList())
        if(pending.isEmpty()) {
            val observedEvent=latestProviderEvent
            val fresh=observedEvent?.let { ProviderJourneyStateReducer.isFresh(it,now) }==true
            if(observedEvent==null || !fresh) {
                pulse.visibility=View.GONE
                return
            }
            val providerLabel=when(observedEvent.provider) {
                ProviderId.UBER -> "UBER"
                ProviderId.BOLT -> "BOLT"
                ProviderId.OTHER -> "OTHER"
            }
            val text=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL }
            text.addView(label(
                "${ProviderJourneyStateReducer.statusLabel(observedEvent,fresh)} · $providerLabel",
                9f,if(fresh)MINT else AMBER,true
            ).apply { maxLines=1 })
            text.addView(label(
                "${ProviderJourneyStateReducer.detailLabel(observedEvent)} · ${ProviderJourneyStateReducer.sourceLabel(observedEvent)}",
                9f,WHITE,false
            ).apply { maxLines=2 })
            pulse.addView(text,LinearLayout.LayoutParams(0,-2,1f))
            pulse.addView(action("REVIEW",true){showTab("WORK")},LinearLayout.LayoutParams(dp(92),dp(40)))
            pulse.visibility=View.VISIBLE
            return
        }
        val ranked=runCatching {
            OfferEngine.rank(
                pending,
                num("cost_per_km",0.85),
                num("min_per_hour",35.0),
                num("max_pickup",8.0),
                num("min_rating",0.0)
            )
        }.getOrDefault(emptyList())
        val best=ranked.firstOrNull()
        val unrankedCurrencyCount=pending.count { !it.currency.equals("PLN",true) }
        val noMatchDetail=if(unrankedCurrencyCount>0) {
            "$unrankedCurrencyCount offer(s) lack confirmed PLN currency · review details"
        } else {
            "No offer meets your saved rules · open Work to review"
        }
        val text=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL }
        text.addView(label(
            best?.let { "BEST STORED  ·  ${it.offer.platform.uppercase(Locale.ROOT)}  ·  ${String.format(Locale.US,"%.1f",it.netPerHour)} PLN/H" }
                ?: "${pending.size} PENDING OFFERS  ·  COMPARISON INCOMPLETE",
            9f,MINT,true
        ).apply { maxLines=1 })
        text.addView(label(
            best?.let { "${it.offer.pickup.ifBlank { "Pickup unknown" }} → ${it.offer.destination.ifBlank { "Destination unknown" }}" }
                ?: noMatchDetail,
            9f,WHITE,false
        ).apply { maxLines=1 })
        pulse.addView(text,LinearLayout.LayoutParams(0,-2,1f))
        pulse.addView(action("COMPARE",true){showTab("WORK")},LinearLayout.LayoutParams(dp(92),dp(40)))
        pulse.visibility=View.VISIBLE
    }
    private fun updateMapSourceStatus() {
        val notificationAccess = notificationAccessEnabled()
        fun notificationState(label: String, packageName: String): String {
            val enabled = ConnectedAppStore.isNotificationCaptureEnabled(this, packageName)
            return when {
                !enabled -> "$label alerts off"
                !notificationAccess -> "$label selected · Android notification access needed"
                else -> "$label alerts on"
            }
        }
        val accessibilityEnabled = isDriverAppLiveListenerEnabled()
        fun uiState(label: String, packageName: String): String {
            val enabled = ConnectedAppStore.isAccessibilityCaptureEnabled(this, packageName)
            return when {
                !enabled -> "$label UI off"
                !accessibilityEnabled -> "$label UI selected · Android Accessibility permission needed"
                else -> "$label UI on"
            }
        }
        val states = listOf(
            notificationState("Waze", "com.waze"),
            notificationState("Google Maps", "com.google.android.apps.maps"),
            uiState("Uber", "com.ubercab.driver"),
            uiState("Bolt", "ee.mtakso.driver"),
            "Navigation Connect API not configured"
        )
        mapSourceStatus?.text = states.joinToString(" · ")
    }

    private fun buildMapScreen():View {
        val frame=FrameLayout(this)
        frame.addView(mapView,FrameLayout.LayoutParams(-1,-1))

        // Map-first workspace: one search surface, one contextual filter rail,
        // one compact control stack and a single expandable driver sheet.
        val top=LinearLayout(this).apply {
            orientation=LinearLayout.VERTICAL
            setPadding(dp(9),dp(9),dp(9),dp(8))
            background=rounded(palette.overlay,18)
            elevation=dp(10).toFloat()
        }
        val searchRow=LinearLayout(this).apply {
            orientation=LinearLayout.HORIZONTAL
            gravity=Gravity.CENTER_VERTICAL
        }
        searchRow.addView(iconAction(MapIconArtwork.control(this,MapControlIcon.MENU),"Open menu",false){showMainMenu()},
            LinearLayout.LayoutParams(dp(42),dp(48)))
        routeDestinationInput=EditText(this).apply {
            hint="Search a place or destination"
            setSingleLine(true)
            textSize=14f
            setTextColor(WHITE)
            setHintTextColor(MUTED)
            inputType=android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            imeOptions=android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH
            setPadding(dp(13),0,dp(10),0)
            background=rounded(palette.field,17)
            layoutParams=LinearLayout.LayoutParams(0,dp(48),1f).apply { marginStart=dp(7) }
            setOnEditorActionListener { _,actionId,_ ->
                if(actionId==android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH ||
                    actionId==android.view.inputmethod.EditorInfo.IME_ACTION_GO) {
                    planRoute(text?.toString().orEmpty())
                    true
                } else false
            }
        }
        mapDestinationField=routeDestinationInput
        searchRow.addView(routeDestinationInput)
        searchRow.addView(iconAction(MapIconArtwork.control(this,MapControlIcon.SEARCH),"Search places",true){
            planRoute(routeDestinationInput?.text?.toString().orEmpty())
        },LinearLayout.LayoutParams(dp(42),dp(48)).apply { marginStart=dp(4) })
        searchRow.addView(iconAction(MapIconArtwork.control(this,MapControlIcon.LAYERS),"Map layers",false){showMapLayersDialog()},
            LinearLayout.LayoutParams(dp(44),dp(48)).apply { marginStart=dp(6) })
        top.addView(searchRow)

        val statusRow=LinearLayout(this).apply {
            orientation=LinearLayout.HORIZONTAL
            gravity=Gravity.CENTER_VERTICAL
            setPadding(dp(5),dp(8),dp(5),0)
        }
        mapStatus=label("● CONNECTING",9f,MINT,true)
        statusRow.addView(mapStatus)
        mapSummary=label("Nearby places",9f,MUTED,false).apply {
            gravity=Gravity.END
            maxLines=1
        }
        statusRow.addView(View(this),LinearLayout.LayoutParams(0,1,1f))
        statusRow.addView(mapSummary)
        top.addView(statusRow)
        mapTopChrome=top
        frame.addView(top,FrameLayout.LayoutParams(-1,-2,Gravity.TOP or Gravity.CENTER_HORIZONTAL).apply {
            setMargins(dp(12),dp(10),dp(12),0)
        })

        val quickFilters=HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled=false
            clipToPadding=false
            overScrollMode=View.OVER_SCROLL_NEVER
            setPadding(dp(2),dp(1),dp(2),dp(2))
        }
        val quickFilterRow=LinearLayout(this).apply {
            orientation=LinearLayout.HORIZONTAL
            gravity=Gravity.CENTER_VERTICAL
        }
        listOf(
            "Fuel" to "Fuel",
            "Parking" to "Parking",
            "EV charging" to "Charging",
            "Food & drink" to "Food",
            "Healthcare" to "Health",
            "Toilets" to "Toilets",
            "Roadworks" to "Works",
            "Hazards" to "Hazards",
            "Driver reports" to "Reports"
        ).forEach { (layer,title) ->
            quickFilterRow.addView(mapQuickLayerChip(layer,title),
                LinearLayout.LayoutParams(-2,dp(40)).apply { marginEnd=dp(7) })
        }
        quickFilters.addView(quickFilterRow)
        mapQuickFilters=quickFilters
        frame.addView(quickFilters,FrameLayout.LayoutParams(-1,dp(46),Gravity.TOP).apply {
            setMargins(dp(12),dp(98),dp(12),0)
        })

        val navigationPrompt=LinearLayout(this).apply {
            orientation=LinearLayout.HORIZONTAL
            gravity=Gravity.CENTER_VERTICAL
            setPadding(dp(10),dp(8),dp(13),dp(8))
            background=rounded(palette.overlay,22)
            elevation=dp(12).toFloat()
            visibility=View.GONE
        }
        navigationTopIcon=label("↑",34f,palette.accent,true).apply {
            gravity=Gravity.CENTER
            maxLines=1
        }
        navigationPrompt.addView(navigationTopIcon,LinearLayout.LayoutParams(dp(54),-1))
        val promptText=LinearLayout(this).apply {
            orientation=LinearLayout.VERTICAL
            gravity=Gravity.CENTER_VERTICAL
            setPadding(dp(8),0,0,0)
        }
        navigationTopDistance=label("FOLLOW ROUTE",14f,palette.accent,true)
        navigationTopInstruction=label("Continue along the highlighted route.",20f,palette.primaryText,true).apply {
            maxLines=2
            ellipsize=android.text.TextUtils.TruncateAt.END
            setPadding(0,dp(3),0,0)
        }
        promptText.addView(navigationTopDistance)
        promptText.addView(navigationTopInstruction)
        navigationPrompt.addView(promptText,LinearLayout.LayoutParams(0,-2,1f))
        navigationTopPanel=navigationPrompt
        frame.addView(navigationPrompt,FrameLayout.LayoutParams(-1,dp(118),Gravity.TOP).apply {
            setMargins(dp(12),dp(12),dp(12),0)
        })

        val searchPanel=LinearLayout(this).apply {
            orientation=LinearLayout.VERTICAL
            setPadding(dp(15),dp(13),dp(15),dp(13))
            background=rounded(palette.overlay,18)
            elevation=dp(14).toFloat()
            visibility=View.GONE
        }
        val searchHeader=LinearLayout(this).apply {
            orientation=LinearLayout.HORIZONTAL
            gravity=Gravity.CENTER_VERTICAL
        }
        mapSearchTitle=label("PLACES NEAR YOU",10f,MINT,true)
        searchHeader.addView(mapSearchTitle,LinearLayout.LayoutParams(0,-2,1f))
        searchHeader.addView(action("Saved",false){showSavedDestinations()},
            LinearLayout.LayoutParams(dp(68),dp(36)))
        searchHeader.addView(action("Close",false){
            mapSearchPanel?.visibility=View.GONE
            addStopMode=false
            routeDestinationInput?.hint="Search a place or destination"
            setNavigationPresentation(navigating)
        },LinearLayout.LayoutParams(dp(58),dp(36)))
        searchPanel.addView(searchHeader)
        val resultsScroll=ScrollView(this).apply {
            isVerticalScrollBarEnabled=false
            overScrollMode=View.OVER_SCROLL_NEVER
        }
        mapSearchResults=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL }
        resultsScroll.addView(mapSearchResults)
        searchPanel.addView(resultsScroll,LinearLayout.LayoutParams(-1,0,1f).apply { topMargin=dp(8) })
        searchPanel.addView(label("Place data supplied by OpenStreetMap · choose a result to plan a route",8f,MUTED,false)
            .apply { setPadding(0,dp(8),0,0) })
        mapSearchPanel=searchPanel
        frame.addView(searchPanel,FrameLayout.LayoutParams(-1,dp(340),Gravity.TOP).apply {
            setMargins(dp(12),dp(154),dp(12),0)
        })

        val controls=LinearLayout(this).apply {
            orientation=LinearLayout.VERTICAL
            gravity=Gravity.CENTER
            setPadding(dp(5),dp(5),dp(5),dp(5))
            background=rounded(palette.overlay,16)
            elevation=dp(9).toFloat()
        }
        threeDButton=action(if(tilted)"3D" else "2D",false){toggleMapTilt()}.apply {
            textSize=10f
            minHeight=dp(42)
        }
        controls.addView(threeDButton,LinearLayout.LayoutParams(dp(48),dp(44)).apply { bottomMargin=dp(4) })
        controls.addView(iconAction(MapIconArtwork.control(this,MapControlIcon.RECENTER),"Recenter on vehicle",true){
            followLocation=true
            val fix=lastLocation?.takeIf {
                NavigationLocationPolicy.shouldAccept(
                    previous=null,
                    candidate=it.toNavigationLocationSample(),
                    nowElapsedRealtimeMs=SystemClock.elapsedRealtime(),
                    navigationMode=navigating
                )
            }
            if(fix!=null) updateDriverLocation(fix) else requestLocation()
        },LinearLayout.LayoutParams(dp(48),dp(46)))
        mapFloatingControls=controls
        frame.addView(controls,FrameLayout.LayoutParams(-2,-2,Gravity.END or Gravity.CENTER_VERTICAL).apply {
            setMargins(0,0,dp(12),dp(116))
        })
        val report=iconAction(MapIconArtwork.control(this,MapControlIcon.REPORT),"Report road issue",false){
            reportRoadHazard()
        }
        report.background=rounded(palette.overlay,18)
        report.elevation=dp(8).toFloat()
        mapReportAction=report
        frame.addView(report,FrameLayout.LayoutParams(dp(50),dp(50),Gravity.END or Gravity.BOTTOM).apply {
            setMargins(0,0,dp(12),dp(270))
        })
        val offerPulse=LinearLayout(this).apply {
            orientation=LinearLayout.HORIZONTAL
            gravity=Gravity.CENTER_VERTICAL
            setPadding(dp(13),dp(9),dp(9),dp(9))
            background=rounded(palette.overlay,18)
            elevation=dp(9).toFloat()
            visibility=View.GONE
            setOnClickListener { showTab("WORK") }
        }
        mapOfferPulse=offerPulse
        frame.addView(offerPulse,FrameLayout.LayoutParams(-1,dp(64),Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply {
            setMargins(dp(12),0,dp(72),dp(270))
        })

        val bottom=LinearLayout(this).apply {
            orientation=LinearLayout.VERTICAL
            setPadding(dp(15),dp(8),dp(15),dp(13))
            background=rounded(palette.overlay,20)
            elevation=dp(16).toFloat()
        }
        val handleHit=FrameLayout(this).apply {
            isClickable=true
            contentDescription="Expand or collapse driver workspace"
            setOnClickListener { setMapWorkspaceExpanded(!mapWorkspaceExpanded) }
            setOnTouchListener { _,event ->
                when(event.action) {
                    android.view.MotionEvent.ACTION_DOWN -> { workspaceTouchStartY=event.rawY; true }
                    android.view.MotionEvent.ACTION_UP -> {
                        val delta=event.rawY-workspaceTouchStartY
                        if(kotlin.math.abs(delta)>dp(18)) setMapWorkspaceExpanded(delta<0)
                        else setMapWorkspaceExpanded(!mapWorkspaceExpanded)
                        true
                    }
                    android.view.MotionEvent.ACTION_CANCEL -> true
                    else -> true
                }
            }
        }
        val handle=View(this).apply {
            background=rounded(if(daylightPhase==DaylightPhase.NIGHT)0xFF657781.toInt() else 0xFF9AA9AD.toInt(),4)
        }
        handleHit.addView(handle,FrameLayout.LayoutParams(dp(38),dp(4),Gravity.TOP or Gravity.CENTER_HORIZONTAL).apply {
            topMargin=dp(8)
        })
        bottom.addView(handleHit,LinearLayout.LayoutParams(-1,dp(27)))

        val sheetHeader=LinearLayout(this).apply {
            orientation=LinearLayout.HORIZONTAL
            gravity=Gravity.CENTER_VERTICAL
            setPadding(0,dp(1),0,dp(5))
        }
        val heading=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL }
        heading.addView(label("YOUR DRIVE",9f,MINT,true))
        routeSummary=label("Ready when you are · search a destination or explore nearby",12f,WHITE,true).apply {
            setPadding(0,dp(3),0,0)
            maxLines=2
            ellipsize=android.text.TextUtils.TruncateAt.END
        }
        heading.addView(routeSummary)
        sheetHeader.addView(heading,LinearLayout.LayoutParams(0,-2,1f))
        mapNearbyBadge=label("NEARBY",8f,MUTED,true).apply { gravity=Gravity.END }
        sheetHeader.addView(mapNearbyBadge ?: label("MAP",8f,MUTED,true))
        bottom.addView(sheetHeader)

        mapAlertSummary=label("",10f,AMBER,true).apply {
            setPadding(dp(11),dp(9),dp(11),dp(9))
            background=rounded(if(daylightPhase==DaylightPhase.NIGHT)0xFF382B1D.toInt() else 0xFFFFF1D9.toInt(),14)
            visibility=View.GONE
            setOnClickListener {
                latestNavigationAlert?.let { signal ->
                    showMapSearchMessage(
                        "SOURCE ALERT · " + signal.source.uppercase(Locale.ROOT),
                        signal.headline + "\n" + signal.evidence +
                            "\n\nNo coordinates were exposed by this notification, so BusyBee does not place a map pin."
                    )
                }
            }
        }
        bottom.addView(mapAlertSummary,LinearLayout.LayoutParams(-1,-2).apply { bottomMargin=dp(7) })

        navigationStatus=label("GPS · NAVIGATION OFF",12.5f,AMBER,true).apply {
            setPadding(0,dp(5),0,dp(7))
            maxLines=2
            visibility=View.GONE
        }
        bottom.addView(navigationStatus)
        navigationInstruction=label("",15f,WHITE,true).apply {
            setPadding(0,0,0,dp(8))
            maxLines=2
            visibility=View.GONE
        }
        bottom.addView(navigationInstruction)

        mapWorkspaceExtra=ScrollView(this).apply {
            isVerticalScrollBarEnabled=false
            overScrollMode=View.OVER_SCROLL_NEVER
            visibility=View.GONE
            addView(LinearLayout(this@MainActivity).apply {
                orientation=LinearLayout.VERTICAL
                setPadding(0,dp(8),0,dp(7))
                addView(divider())
                addView(label("LIVE CONTEXT",9f,palette.accent,true).apply { setPadding(0,dp(7),0,dp(5)) })
                addView(label("Only connected, timestamped sources are shown as live. Nearby place data is map reference data, not live traffic.",9f,palette.mutedText,false).apply {
                    maxLines=3
                    setPadding(0,0,0,dp(7))
                })
                mapSourceStatus=label("",9f,palette.mutedText,false).apply {
                    maxLines=3
                    setPadding(0,0,0,dp(7))
                }
                addView(mapSourceStatus)
                weatherText=label(weatherSummary,9f,palette.mutedText,false).apply {
                    maxLines=2
                    setPadding(0,0,0,dp(4))
                }
                addView(weatherText)
                addView(action("Manage connected apps",false){showTab("SOURCES")},
                    LinearLayout.LayoutParams(-1,dp(40)).apply { topMargin=dp(5) })
                addView(action("Map layers & filters",false){showMapLayersDialog()},
                    LinearLayout.LayoutParams(-1,dp(40)).apply { topMargin=dp(5) })
            })
        }
        bottom.addView(mapWorkspaceExtra,LinearLayout.LayoutParams(-1,0,1f))

        routeActions=LinearLayout(this).apply {
            orientation=LinearLayout.HORIZONTAL
            gravity=Gravity.CENTER_VERTICAL
            visibility=View.GONE
        }
        val startAction=action("Start navigation",true){startNavigation()}.apply {
            layoutParams=LinearLayout.LayoutParams(0,dp(46),1f)
        }
        val stopAction=action("Stop",false){stopNavigation("Navigation stopped",announce=false)}.apply {
            layoutParams=LinearLayout.LayoutParams(0,dp(46),1f)
            visibility=View.GONE
        }
        startNavigationAction=startAction
        stopNavigationAction=stopAction
        routeActions?.addView(startAction)
        routeActions?.addView(stopAction,LinearLayout.LayoutParams(0,dp(46),1f).apply { marginStart=dp(8) })
        addStopAction=action("Add stop",false){beginAddStop()}
        routeActions?.addView(addStopAction,LinearLayout.LayoutParams(0,dp(46),1f).apply { marginStart=dp(6) })
        val externalAction=action("Open Maps",false){openExternalNavigation()}
        mapExternalNavigationAction=externalAction
        routeActions?.addView(externalAction,
            LinearLayout.LayoutParams(0,dp(46),1f).apply { marginStart=dp(6) })
        bottom.addView(routeActions,LinearLayout.LayoutParams(-1,dp(46)).apply { topMargin=dp(5) })
        // A map-native workspace dock replaces the conventional bottom tab bar on Drive.
        // These are real destinations, not decorative shortcuts, and preserve map state
        // through TabScreenHost while making Offers, Money and driver setup one tap away.
        val dockDivider=divider()
        mapWorkspaceDockDivider=dockDivider
        bottom.addView(dockDivider,LinearLayout.LayoutParams(-1,dp(1)).apply {
            topMargin=dp(7)
            bottomMargin=dp(7)
        })
        val workspaceDock=LinearLayout(this).apply {
            orientation=LinearLayout.HORIZONTAL
            gravity=Gravity.CENTER_VERTICAL
        }
        workspaceDock.addView(action("OFFERS",false){showTab("WORK")},
            LinearLayout.LayoutParams(0,dp(40),1f).apply { marginEnd=dp(6) })
        workspaceDock.addView(action("MONEY",false){showTab("MONEY")},
            LinearLayout.LayoutParams(0,dp(40),1f).apply { marginEnd=dp(6) })
        workspaceDock.addView(action("YOU",false){showTab("YOU")},
            LinearLayout.LayoutParams(0,dp(40),1f))
        mapWorkspaceDock=workspaceDock
        bottom.addView(workspaceDock,LinearLayout.LayoutParams(-1,dp(40)))
        mapExternalNavigationAction=routeActions?.getChildAt(3)
        mapBottomChrome=bottom
        bottom.addOnLayoutChangeListener { _,_,_,_,_,_,_,_,_ ->
            map?.let(::configureMapLibreOrnaments)
        }
        frame.addView(bottom,FrameLayout.LayoutParams(-1,dp(NavigationCockpitLayoutPolicy.bottomSheetHeightDp(navigating,false)),Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply {
            setMargins(dp(10),0,dp(10),dp(9))
        })
        // Apply workspace visibility and dimensions only after the sheet has a parent.
        setMapWorkspaceExpanded(false)
        updateMapChromePalette()
        updateMapSourceStatus()
        return frame
    }

    private fun promptOtherPlatformCapture() {
        Toast.makeText(
            this,
            "Full-display capture is paused because it can mix content from other apps. Use Connected Apps; app-scoped screen observation is being integrated.",
            Toast.LENGTH_LONG
        ).show()
        showTab("SOURCES")
    }

    private fun toggleDriverAppUi(platform:String) {
        val packageName=when(platform.lowercase(Locale.ROOT)) {
            "uber" -> "com.ubercab.driver"
            "bolt" -> "ee.mtakso.driver"
            else -> null
        } ?: return
        if(!isDriverAppLiveListenerEnabled()) {
            openLiveListenerSettings()
            return
        }
        val enabled=ConnectedAppStore.isAccessibilityCaptureEnabled(this,packageName)
        ConnectedAppStore.setAccessibilityCaptureEnabled(this,packageName,!enabled)
        Toast.makeText(
            this,
            if(enabled) "$platform live screen reading paused." else "$platform live screen reading enabled.",
            Toast.LENGTH_SHORT
        ).show()
        showTab("YOU")
    }

    private fun launchDriverScreenCapture(platform:String) {
        val packageName=when(platform.lowercase(Locale.ROOT)) {
            "uber" -> "com.ubercab.driver"
            "bolt" -> "ee.mtakso.driver"
            else -> null
        }
        if(packageName==null) {
            Toast.makeText(this,"No live screen adapter is configured for $platform.",Toast.LENGTH_LONG).show()
            showTab("SOURCES")
            return
        }
        if(!isDriverAppLiveListenerEnabled()) {
            Toast.makeText(this,"Enable BusyBee in Android Accessibility Settings first.",Toast.LENGTH_LONG).show()
            openLiveListenerSettings()
            return
        }
        if(!ConnectedAppStore.isAccessibilityCaptureEnabled(this,packageName)) {
            Toast.makeText(this,"Turn on visible UI for $platform in Sources first.",Toast.LENGTH_LONG).show()
            showTab("SOURCES")
            return
        }
        openPlatform(platform)
    }

    private fun stopDriverScreenCapture() {
        stopService(Intent(this,DriverAppCaptureService::class.java).apply {
            action=DriverAppCaptureService.ACTION_STOP
        })
        Toast.makeText(this,"Native screen capture stopped.",Toast.LENGTH_SHORT).show()
    }

    private fun planRoute(query:String) {
        if(!mapStyleState.isReady) {
            showMapSearchMessage("MAP IS STILL LOADING","Try again in a moment.")
            return
        }
        if(query.isBlank()) {
            showMapSearchMessage("SEARCH FOR A PLACE","Enter a business name, address or destination.")
            return
        }
        val fix=usableLastLocation(navigationMode=navigating || addStopMode)
        if(addStopMode && fix==null) {
            showMapSearchMessage("WAITING FOR GPS","A fresh vehicle position is required to search for a route stop.")
            requestLocation()
            return
        }
        val origin=if(addStopMode) fix?.let { LatLng(it.latitude,it.longitude) }
            else map?.cameraPosition?.target ?: fix?.let { LatLng(it.latitude,it.longitude) }
        if(origin==null) {
            showMapSearchMessage("MAP POSITION UNAVAILABLE","Wait for the map to load, then search again.")
            return
        }
        routeDestinationInput?.clearFocus()
        runCatching {
            (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager)
                .hideSoftInputFromWindow(routeDestinationInput?.windowToken,0)
        }
        showMapSearchMessage("SEARCHING NEAR YOU","Searching places in Poland…")
        worker.execute {
            try {
                val candidates=RoutePlanner.searchDestinations(query,origin)
                uiCallbacks.post {
                    if(candidates.isEmpty()) {
                        showMapSearchMessage("NO MATCHES","Try a more specific business name or address.")
                    } else {
                        showDestinationSearchResults(candidates,origin)
                    }
                }
            } catch(error:Exception) {
                uiCallbacks.post {
                    showMapSearchMessage("SEARCH UNAVAILABLE",
                        error.message?.take(150) ?: "Check your connection and try again.")
                }
            }
        }
    }

    private fun showMapSearchMessage(title:String,detail:String) {
        mapSearchPanel?.visibility=View.VISIBLE
        mapSearchTitle?.text=title
        mapSearchResults?.removeAllViews()
        mapSearchResults?.addView(label(detail,11f,palette.primaryText,false).apply {
            setPadding(dp(3),dp(15),dp(3),dp(15))
        })
    }

    private fun showDestinationSearchResults(candidates:List<DestinationCandidate>,origin:LatLng) {
        mapSearchPanel?.visibility=View.VISIBLE
        mapSearchTitle?.text="PLACES · " + candidates.size
        val results=mapSearchResults ?: return
        results.removeAllViews()
        candidates.forEachIndexed { index,candidate ->
            val row=LinearLayout(this).apply {
                orientation=LinearLayout.HORIZONTAL
                gravity=Gravity.CENTER_VERTICAL
                setPadding(dp(2),dp(10),dp(2),dp(10))
            }
            val details=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL }
            val placeName=candidate.displayName.substringBefore(",").trim().ifBlank { candidate.displayName }
            val address=candidate.displayName.removePrefix(placeName).trim().trimStart(',')
            val distanceKm=RoutePlanner.distanceMeters(origin,candidate.location)/1000.0
            details.addView(label(placeName,12f,palette.primaryText,true))
            details.addView(label(
                (address.ifBlank { "OpenStreetMap place result" }) +
                    String.format(Locale.US," · %.1f km away",distanceKm),
                8f,MUTED,false
            ).apply { setPadding(0,dp(3),0,0);maxLines=2 })
            row.addView(details,LinearLayout.LayoutParams(0,-2,1f))
            row.addView(action("Preview",false) {
                showPlaceOnMap(candidate)
            },LinearLayout.LayoutParams(dp(62),dp(38)).apply { marginStart=dp(4) })
            row.addView(action("Save",false) {
                val saved=SavedDestinationStore(this).save(candidate)
                Toast.makeText(this,if(saved)"Place saved on this device" else "Already saved or invalid place",Toast.LENGTH_SHORT).show()
            },LinearLayout.LayoutParams(dp(54),dp(38)).apply { marginStart=dp(4) })
            row.addView(action(if(addStopMode)"Add stop" else "Route",true) {
                if(addStopMode) addRouteStop(candidate) else calculateRouteOptions(candidate,origin)
            },LinearLayout.LayoutParams(dp(72),dp(38)).apply { marginStart=dp(4) })
            results.addView(row)
            results.addView(divider())
        }
    }

    private fun showSavedDestinations() {
        val saved=SavedDestinationStore(this).all()
        mapSearchPanel?.visibility=View.VISIBLE
        mapSearchTitle?.text="SAVED PLACES · ${saved.size}"
        val results=mapSearchResults ?: return
        results.removeAllViews()
        if(saved.isEmpty()) {
            results.addView(label("No saved places yet. Search for a business or address and tap Save.",10f,MUTED,false)
                .apply { setPadding(dp(3),dp(16),dp(3),dp(16)) })
            return
        }
        saved.forEach { place ->
            val row=LinearLayout(this).apply {
                orientation=LinearLayout.HORIZONTAL
                gravity=Gravity.CENTER_VERTICAL
                setPadding(dp(2),dp(9),dp(2),dp(9))
            }
            val name=label(place.displayName.substringBefore(",").trim(),11f,WHITE,true)
            row.addView(name,LinearLayout.LayoutParams(0,-2,1f))
            row.addView(action("Preview",false){showPlaceOnMap(place)},
                LinearLayout.LayoutParams(dp(62),dp(36)))
            row.addView(action(if(addStopMode)"Add" else "Route",true){
                if(addStopMode) addRouteStop(place) else {
                    val origin=lastLocation?.let { LatLng(it.latitude,it.longitude) } ?: map?.cameraPosition?.target
                    if(origin!=null) calculateRouteOptions(place,origin)
                }
            },LinearLayout.LayoutParams(dp(62),dp(36)).apply { marginStart=dp(4) })
            row.addView(action("×",false){
                SavedDestinationStore(this).remove(place)
                showSavedDestinations()
            },LinearLayout.LayoutParams(dp(36),dp(36)).apply { marginStart=dp(4) })
            results.addView(row)
            results.addView(divider())
        }
    }

    private fun beginAddStop() {
        val route=activeRoute
        if(route==null) {
            Toast.makeText(this,"Plan a destination first.",Toast.LENGTH_SHORT).show()
            return
        }
        if(route.intermediateStops.size>=5) {
            Toast.makeText(this,"This route already has the maximum number of stops.",Toast.LENGTH_LONG).show()
            return
        }
        addStopMode=true
        setNavigationPresentation(navigating)
        mapSearchPanel?.visibility=View.VISIBLE
        routeDestinationInput?.setText("")
        routeDestinationInput?.hint="Search for a stop"
        showJourneyStops(route)
        routeDestinationInput?.requestFocus()
    }

    private fun showJourneyStops(route:RoutePlan) {
        mapSearchPanel?.visibility=View.VISIBLE
        mapSearchTitle?.text="JOURNEY · ${route.intermediateStops.size} STOPS"
        val results=mapSearchResults ?: return
        results.removeAllViews()
        results.addView(label(
            "Search above to add a personal waypoint before the final destination. These stops change BusyBee navigation only, not a provider-managed ride.",
            9f,MUTED,false
        ).apply { setPadding(dp(3),dp(8),dp(3),dp(10)) })
        if(route.intermediateStops.isEmpty()) {
            results.addView(label("No intermediate stops yet.",10f,WHITE,false)
                .apply { setPadding(dp(3),dp(8),dp(3),dp(8)) })
        }
        route.intermediateStops.forEachIndexed { index,stop ->
            val row=LinearLayout(this).apply {
                orientation=LinearLayout.HORIZONTAL
                gravity=Gravity.CENTER_VERTICAL
                setPadding(dp(2),dp(8),dp(2),dp(8))
            }
            row.addView(label("${index+1}. ${stop.displayName.substringBefore(",")}",10f,WHITE,true),
                LinearLayout.LayoutParams(0,-2,1f))
            row.addView(action("Remove",false){removeRouteStop(stop)},
                LinearLayout.LayoutParams(dp(76),dp(36)))
            results.addView(row)
            results.addView(divider())
        }
        results.addView(label("FINAL · ${route.destinationName.substringBefore(",")}",9f,MINT,true)
            .apply { setPadding(dp(3),dp(12),dp(3),dp(8)) })
    }

    private fun removeRouteStop(stop:DestinationCandidate) {
        val resumeNavigation=navigating
        val route=activeRoute ?: return
        val fix=usableLastLocation(navigationMode=true)
        val origin=fix?.let { LatLng(it.latitude,it.longitude) }
        if(origin==null) {
            showMapSearchMessage("WAITING FOR GPS","A fresh GPS fix is needed to update the route.")
            requestLocation()
            return
        }
        val remaining=route.intermediateStops.filterNot {
            RoutePlanner.distanceMeters(it.location,stop.location)<10.0
        } + DestinationCandidate(route.destinationName,route.destination)
        showMapSearchMessage("UPDATING YOUR JOURNEY","Removing ${stop.displayName.substringBefore(",")}…")
        worker.execute {
            try {
                val updated=RoutePlanner.planThroughCoordinates(origin,remaining)
                uiCallbacks.post {
                    addStopMode=false
                    routeDestinationInput?.setText("")
                    routeDestinationInput?.hint="Search a place or destination"
                    displayRoute(updated,origin,"UPDATED ROUTE")
                    if(resumeNavigation) startNavigation()
                    Toast.makeText(this,"Stop removed from your BusyBee route",Toast.LENGTH_SHORT).show()
                }
            } catch(error:Exception) {
                uiCallbacks.post {
                    showMapSearchMessage("STOP NOT REMOVED",error.message?.take(150) ?: "Check the connection and try again.")
                }
            }
        }
    }

    private fun addRouteStop(candidate:DestinationCandidate) {
        val resumeNavigation=navigating
        val route=activeRoute ?: return
        val fix=usableLastLocation(navigationMode=true)
        val origin=fix?.let { LatLng(it.latitude,it.longitude) }
        if(origin==null) {
            showMapSearchMessage("WAITING FOR GPS","A fresh GPS fix is needed to update the route.")
            requestLocation()
            return
        }
        val destinations=route.intermediateStops + candidate + DestinationCandidate(route.destinationName,route.destination)
        if(destinations.size>6) {
            Toast.makeText(this,"A route can contain at most five intermediate stops.",Toast.LENGTH_LONG).show()
            return
        }
        addStopMode=false
        routeDestinationInput?.hint="Search a place or destination"
        showMapSearchMessage("UPDATING YOUR JOURNEY","Adding ${candidate.displayName.substringBefore(",")} before the final destination…")
        worker.execute {
            try {
                val updated=RoutePlanner.planThroughCoordinates(origin,destinations)
                uiCallbacks.post {
                    routeDestinationInput?.setText("")
                    displayRoute(updated,origin,"UPDATED ROUTE")
                    if(resumeNavigation) startNavigation()
                    Toast.makeText(this,"Stop added to your BusyBee route",Toast.LENGTH_SHORT).show()
                }
            } catch(error:Exception) {
                uiCallbacks.post {
                    addStopMode=true
                    setNavigationPresentation(navigating)
                    showMapSearchMessage("STOP NOT ADDED",error.message?.take(150) ?: "Check the connection and try again.")
                }
            }
        }
    }

    private fun showPlaceOnMap(candidate:DestinationCandidate) {
        val active=map ?: return
        if(!mapStyleState.isReady) {
            showMapSearchMessage("MAP IS STILL LOADING","Try again in a moment.")
            return
        }
        searchResultMarker?.let { marker ->
            mapMarkerActions.remove(marker)
            active.removeAnnotation(marker)
        }
        val icon=IconFactory.getInstance(this).fromBitmap(
            MapIconArtwork.routeEndpoint(this,true,daylightPhase==DaylightPhase.NIGHT)
        )
        searchResultMarker=active.addMarker(
            MarkerOptions().position(candidate.location).title(candidate.displayName)
                .snippet("Place preview · OpenStreetMap / Nominatim").icon(icon)
        )
        searchResultMarker?.let { marker ->
            mapMarkerActions[marker]={
                showMapDestinationDetails(candidate.displayName,"Place preview · OpenStreetMap / Nominatim",candidate.location,"SEARCH RESULT",allowSave=true)
            }
        }
        active.animateCamera(CameraUpdateFactory.newCameraPosition(
            CameraPosition.Builder().target(candidate.location).zoom(17.2)
                .tilt(if(tilted)48.0 else 0.0).build()
        ),550)
        mapSearchTitle?.text="PREVIEW · "+candidate.displayName.substringBefore(",")
        routeSummary?.text="PLACE · "+candidate.displayName
        routeSummary?.visibility=View.VISIBLE
        mapStatus?.text="● PLACE FOUND"
    }

    private fun calculateRouteOptions(candidate:DestinationCandidate,origin:LatLng) {
        val fix=lastLocation?.takeIf { System.currentTimeMillis()-it.time in 0..120000L }
        val routeOrigin=fix?.let { LatLng(it.latitude,it.longitude) }
        if(routeOrigin==null) {
            showMapSearchMessage("WAITING FOR GPS","A fresh GPS fix is needed to calculate a driving route.")
            requestLocation()
            return
        }
        showMapSearchMessage("CALCULATING ROUTES","Finding road routes to " + candidate.displayName.substringBefore(",") + "…")
        worker.execute {
            try {
                val plans=RoutePlanner.planAlternatives(routeOrigin,candidate)
                uiCallbacks.post {
                    if(plans.size==1) {
                        mapSearchPanel?.visibility=View.GONE
                        displayRoute(plans.first(),routeOrigin,"FASTEST")
                    } else showRouteOptions(plans,routeOrigin)
                }
            } catch(error:Exception) {
                uiCallbacks.post {
                    showMapSearchMessage("ROUTE UNAVAILABLE",
                        error.message?.take(150) ?: "Check the connection and try again.")
                }
            }
        }
    }

    private fun showRouteOptions(plans:List<RoutePlan>,origin:LatLng) {
        mapSearchPanel?.visibility=View.VISIBLE
        mapSearchTitle?.text="CHOOSE A ROUTE"
        val results=mapSearchResults ?: return
        results.removeAllViews()
        plans.forEachIndexed { index,plan ->
            val row=LinearLayout(this).apply {
                orientation=LinearLayout.VERTICAL
                setPadding(dp(3),dp(10),dp(3),dp(10))
            }
            val title=if(index==0)"FASTEST" else "ALTERNATIVE " + index
            row.addView(label(title,10f,palette.accent,true))
            row.addView(label(
                String.format(Locale.US,"%.1f km  ·  %.0f min",plan.distanceKm,plan.durationMinutes),
                14f,palette.primaryText,true
            ).apply { setPadding(0,dp(3),0,dp(2)) })
            row.addView(label("ROUTE ESTIMATE · NO LIVE TRAFFIC DATA",8f,palette.warning,true))
            row.addView(action("Use this route",true) {
                mapSearchPanel?.visibility=View.GONE
                displayRoute(plan,origin,title)
            },LinearLayout.LayoutParams(-1,dp(38)).apply { topMargin=dp(7) })
            results.addView(row)
            results.addView(divider())
        }
    }

    private fun displayRoute(plan:RoutePlan,origin:LatLng,kind:String) {
        if(!mapStyleState.isReady || isFinishing || isDestroyed) return
        mapSearchPanel?.visibility=View.GONE
        stopNavigation("Route ready",announce=false)
        setMapWorkspaceExpanded(true)
        map?.let { drawRouteLine(it,plan.points) }
        routeMarkers.forEach { marker -> mapMarkerActions.remove(marker); map?.removeAnnotation(marker) };routeMarkers.clear()
        activeRouteOrigin=origin
        val markerFactory=IconFactory.getInstance(this)
        val markerNight=daylightPhase==DaylightPhase.NIGHT
        val startIcon=markerFactory.fromBitmap(MapIconArtwork.routeEndpoint(this,false,markerNight))
        val destinationIcon=markerFactory.fromBitmap(MapIconArtwork.routeEndpoint(this,true,markerNight))
        map?.addMarker(MarkerOptions().position(origin).title("Route starts here").icon(startIcon))?.let { marker ->
            routeMarkers.add(marker)
            mapMarkerActions[marker]={
                showMapDestinationDetails("Route start","Start of the current BusyBee route",origin,"ROUTE START",allowSave=true)
            }
        }
        plan.intermediateStops.forEachIndexed { index,stop ->
            val stopIcon=markerFactory.fromBitmap(MapIconArtwork.routeEndpoint(this,true,markerNight))
            map?.addMarker(MarkerOptions().position(stop.location)
                .title("Personal stop ${index+1}").snippet(stop.displayName).icon(stopIcon))?.let { marker ->
                    routeMarkers.add(marker)
                    mapMarkerActions[marker]={
                        showMapDestinationDetails(stop.displayName,"Personal stop ${index+1} in your BusyBee route",stop.location,"ROUTE STOP",allowSave=true,onRemove={removeRouteStop(stop)})
                    }
                }
        }
        map?.addMarker(MarkerOptions().position(plan.destination).title("Final destination").snippet(plan.destinationName).icon(destinationIcon))?.let { marker ->
            routeMarkers.add(marker)
            mapMarkerActions[marker]={
                showMapDestinationDetails(plan.destinationName,"Final destination in your BusyBee route",plan.destination,"ROUTE DESTINATION",allowSave=true)
            }
        }
        activeRoute=plan
        driveSessionStore.saveRoute(plan,origin)
        restoredDriveSession=null
        startNavigationAction?.text="Start navigation"
        navigationStepIndex=0
        lastNavigationProgressMeters=0.0
        searchResultMarker?.let { marker -> mapMarkerActions.remove(marker); map?.removeAnnotation(marker) };searchResultMarker=null
        routeSummary?.text=String.format(
            Locale.US,"%s · %d stop(s) · %.1f km · %.0f min · no live traffic",
            kind,plan.intermediateStops.size,plan.distanceKm,plan.durationMinutes
        )
        routeSummary?.visibility=View.VISIBLE
        navigationInstruction?.text=plan.steps.firstOrNull { it.type!="depart" }?.instruction ?: "Follow the highlighted route."
        navigationStatus?.text=if(plan.steps.isEmpty())"ROUTE READY · TURN LIST UNAVAILABLE" else "ROUTE READY · ${plan.steps.size} MANOEUVRES"
        navigationStatus?.visibility=View.GONE
        navigationInstruction?.visibility=View.GONE
        routeActions?.visibility=View.VISIBLE
        startNavigationAction?.visibility=View.VISIBLE
        stopNavigationAction?.visibility=View.GONE
        addStopAction?.visibility=View.VISIBLE
        mapStatus?.text="● ROUTE READY"
        val bounds=org.maplibre.android.geometry.LatLngBounds.Builder().includes(plan.points).build()
        map?.animateCamera(CameraUpdateFactory.newLatLngBounds(bounds,dp(48)),650)
        // Re-query mapped observations using the newly planned route geometry.
        refreshRoadIntelligence()
    }

    private fun startNavigation() {
        val route=activeRoute
        if(route==null) {
            Toast.makeText(this,"Plan a route first.",Toast.LENGTH_SHORT).show()
            return
        }
        val fix=lastLocation?.takeIf {
            NavigationLocationPolicy.shouldAccept(
                previous=null,
                candidate=it.toNavigationLocationSample(),
                nowElapsedRealtimeMs=SystemClock.elapsedRealtime(),
                navigationMode=true
            )
        }
        if(fix==null) {
            Toast.makeText(this,"Waiting for a fresh GPS fix. Keep BusyBee open until your position appears.",Toast.LENGTH_LONG).show()
            requestLocation()
            return
        }
        if(route.steps.isEmpty()) {
            Toast.makeText(this,"This route has no turn instructions. Plan it again later.",Toast.LENGTH_LONG).show()
            return
        }
        navigating=true
        mapStatus?.text="● NAVIGATION GPS ACTIVE"
        setNavigationPresentation(true)
        setMapWorkspaceExpanded(false)
        followLocation=true
        navigationStatus?.visibility=View.VISIBLE
        navigationInstruction?.visibility=View.GONE
        startNavigationAction?.visibility=View.GONE
        stopNavigationAction?.visibility=View.VISIBLE
        routeActions?.visibility=View.VISIBLE
        offRouteReadings=0
        navigationAnnouncementStage=0
        val progress=RoutePlanner.progressMeters(LatLng(fix.latitude,fix.longitude),route.points)
        lastNavigationProgressMeters=progress
        routeSummary?.text=route.destinationName
        routeSummary?.visibility=View.VISIBLE
        routeSummary?.textSize=18f
        routeSummary?.maxLines=1
        renderMapPlaces(force=true)
        driveSessionStore.markNavigating(progress)
        lastDriveSessionWriteAt=SystemClock.elapsedRealtime()
        navigationStepIndex=NavigationGuidance.initialStepIndex(route.steps,progress)
        startLocationUpdates()
        updateNavigationCamera(fix)
        val next=route.steps.getOrNull(navigationStepIndex)?.takeIf { it.type!="depart" && it.type!="arrive" }
        if(next!=null) {
            val distance=next.distanceAlongRouteMeters-progress
            val stage=NavigationGuidance.nextAnnouncementStage(distance,navigationAnnouncementStage)
            navigationAnnouncementStage=stage
            val instruction=if(stage>0) NavigationGuidance.announcement(distance,next.instruction,stage) else next.instruction
            navigationInstruction?.text=instruction
            navigationStatus?.text=String.format(Locale.US,"NEXT MANOEUVRE · %.0f M · %.1f KM REMAINING",distance.coerceAtLeast(0.0),((route.distanceKm*1000-progress).coerceAtLeast(0.0))/1000.0)
            updateNavigationTopPrompt(instruction,distance.coerceAtLeast(0.0),if(next.type.contains("roundabout",true))"roundabout" else next.modifier)
            if(stage>0) speak(instruction)
        } else {
            navigationInstruction?.text="Continue along the highlighted route."
            navigationStatus?.text=String.format(Locale.US,"NAVIGATION ACTIVE · %.1f KM REMAINING",((route.distanceKm*1000-progress).coerceAtLeast(0.0))/1000.0)
            updateNavigationTopPrompt("Continue along the highlighted route.",null,null)
        }
        updateNavigationTripSummary(gpsLive=true)
    }

    private fun stopNavigation(message:String,announce:Boolean=true) {
        val wasNavigating=navigating
        navigating=false
        addStopMode=false
        routeDestinationInput?.hint="Search a place or destination"
        mapSearchPanel?.visibility=View.GONE
        navigationGpsWatchdogHandler.removeCallbacks(navigationGpsWatchdog)
        setNavigationPresentation(false)
        val arrived=message.equals("You have arrived",ignoreCase=true)
        mapStatus?.text=if(arrived)"● DESTINATION REACHED" else "● LOCATION LIVE"
        routeSummary?.textSize=12f
        routeSummary?.maxLines=2
        navigationStatus?.setTextColor(palette.warning)
        if(mapStyleState.isReady) renderMapPlaces(force=true)
        if(::driveSessionStore.isInitialized && activeRoute!=null) {
            if(arrived) driveSessionStore.markArrived() else driveSessionStore.markRoutePreview()
        }
        setMapWorkspaceExpanded(false)
        followLocation=false
        // Return to the lower-power Explore cadence after turn-by-turn guidance ends.
        if(wasNavigating && lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            startLocationUpdates()
        }
        rerouteInProgress=false
        offRouteReadings=0
        navigationAnnouncementStage=0
        lastNavigationProgressMeters=0.0
        navigationStatus?.text=message.uppercase(Locale.getDefault())
        navigationStatus?.visibility=View.GONE
        navigationInstruction?.visibility=View.GONE
        if(activeRoute!=null && arrived) {
            routeSummary?.text="ARRIVED · ${activeRoute?.destinationName.orEmpty()}"
            routeSummary?.visibility=View.VISIBLE
            routeActions?.visibility=View.GONE
            startNavigationAction?.visibility=View.GONE
            stopNavigationAction?.visibility=View.GONE
            addStopAction?.visibility=View.GONE
        } else if(activeRoute!=null) {
            routeSummary?.text=String.format(Locale.US,"%s · %.1f KM · %.0f MIN EST.",activeRoute?.destinationName.orEmpty(),activeRoute?.distanceKm ?: 0.0,activeRoute?.durationMinutes ?: 0.0)
            routeSummary?.visibility=View.VISIBLE
            routeActions?.visibility=View.VISIBLE
            startNavigationAction?.visibility=View.VISIBLE
            startNavigationAction?.text="Start navigation"
            stopNavigationAction?.visibility=View.GONE
            addStopAction?.visibility=View.VISIBLE
        } else {
            routeActions?.visibility=View.GONE
        }
        if(announce && wasNavigating) speak(message)
    }

    private fun speak(message:String) {
        if(!speechReady) return
        runCatching { textToSpeech?.speak(message,TextToSpeech.QUEUE_FLUSH,null,"busybee-nav-${System.currentTimeMillis()}") }
    }

    private fun refreshMapNavigationAlert(force:Boolean=false) {
        val now=System.currentTimeMillis()
        if(!force && now-lastMapAlertRefreshAt<2_000L) return
        lastMapAlertRefreshAt=now
        val latest=commands.notices(100).asSequence()
            .mapNotNull { notice ->
                NavigationAlertClassifier.classify(
                    sourceLabel=notice.platform,
                    title=notice.title,
                    body=notice.body,
                    observedAt=notice.capturedAt
                )
            }
            .filter { NavigationAlertClassifier.isFresh(it,now) }
            .maxByOrNull { it.observedAt }
        latestNavigationAlert=latest
        val summary=mapAlertSummary ?: return
        if(latest==null) {
            summary.visibility=View.GONE
            return
        }
        val ageSeconds=((now-latest.observedAt)/1000L).coerceAtLeast(0L)
        val ageLabel=when {
            ageSeconds<60L -> "just now"
            ageSeconds<3600L -> (ageSeconds/60L).toString()+" min ago"
            else -> (ageSeconds/3600L).toString()+" h ago"
        }
        summary.text="⚠ " + latest.headline + " · " + ageLabel
        summary.visibility=View.VISIBLE
    }

    private fun toggleMapTilt() {
        if(!mapStyleState.isReady) {
            mapStatus?.text="● LOADING"
            return
        }
        tilted=!tilted
        activeLoadedStyle?.let(::install3DBuildings)
        val current=map?.cameraPosition
        if(current!=null) {
            map?.animateCamera(CameraUpdateFactory.newCameraPosition(
                CameraPosition.Builder()
                    .target(current.target?:KRAKOW)
                    .zoom(current.zoom)
                    .bearing(current.bearing)
                    .tilt(if(tilted)55.0 else 0.0)
                    .build()
            ),350)
        }
        threeDButton?.text=if(tilted)"3D" else "2D"
    }

    private fun updateDriverLocation(location:Location) {
        // This method is also called when the map style is reloaded and when the
        // vehicle profile changes. Never let those replay paths bypass the live
        // location gate or redraw a stale cached position.
        val sample=location.toNavigationLocationSample()
        val accepted=acceptedLocationSample
        if(accepted==null || sample.fixElapsedRealtimeMs!=accepted.fixElapsedRealtimeMs) return
        if(!NavigationLocationPolicy.shouldAccept(
                previous=null,
                candidate=sample,
                nowElapsedRealtimeMs=SystemClock.elapsedRealtime(),
                navigationMode=navigating
            )) {
            if(navigating) {
                mapStatus?.text="● WAITING FOR A RELIABLE GPS FIX"
                navigationStatus?.text="GPS SEARCHING · HOLDING LAST POSITION\nETA PAUSED UNTIL A NEW FIX"
                navigationStatus?.setTextColor(palette.warning)
                navigationStatus?.visibility=View.VISIBLE
            }
            return
        }
        lastLocation=location
        refreshMapNavigationAlert()
        if(!mapStyleState.isReady || isFinishing || isDestroyed) return
        val point=LatLng(location.latitude,location.longitude)
        mapStatus?.text=if(navigating)"● NAVIGATION GPS ACTIVE" else "● LOCATION LIVE"
        smoothedVehicleBearing=VehicleMarkerMath.nextHeading(
            previousDegrees=smoothedVehicleBearing,
            speedMetersPerSecond=location.speed,
            hasBearing=location.hasBearing(),
            bearingDegrees=location.bearing
        )
        val (iconKey,icon)=vehicleMarkerIcon()
        val marker=driverMarker
        if(marker!=null) {
            if(lastVehicleIconKey!=iconKey) marker.icon=icon
            animateVehicleMarker(marker,point,if(navigating)880L else 650L)
        } else {
            driverMarker=map?.addMarker(
                MarkerOptions().position(point).title("Your vehicle")
                    .snippet(if(smoothedVehicleBearing==null) "Live Android GPS · heading unavailable" else "Live Android GPS · vehicle heading active")
                    .icon(icon)
            )
        }
        lastVehicleIconKey=iconKey
        if(!centeredOnFirstFix || followLocation) {
            maybeRefreshMapPlaces(point)
            updateNavigationCamera(location)
        }
        centeredOnFirstFix=true
        if(navigating) updateNavigation(location)
    }

    private fun animateVehicleMarker(marker:Marker,target:LatLng,durationMs:Long) {
        val start=marker.position
        if(RoutePlanner.distanceMeters(start,target)<0.6) return
        vehiclePositionAnimator?.cancel()
        val animator=ValueAnimator.ofFloat(0f,1f).apply {
            duration=durationMs.coerceIn(350L,950L)
            interpolator=LinearInterpolator()
            addUpdateListener { frame ->
                if(driverMarker===marker) {
                    marker.position=NavigationCameraMath.interpolate(
                        start,target,(frame.animatedValue as Float).toDouble()
                    )
                }
            }
        }
        vehiclePositionAnimator=animator
        animator.start()
    }

    private fun vehicleMarkerIcon():Pair<String,Icon> {
        val cameraBearing=map?.cameraPosition?.bearing ?: 0.0
        val screenRotation=VehicleMarkerMath.screenRotation(smoothedVehicleBearing,cameraBearing)
        val rotationBucket=VehicleMarkerMath.rotationBucket(screenRotation)
        val key=vehicleCategory.lowercase(Locale.ROOT)+":"+rotationBucket
        val icon=vehicleIconCache[key] ?: IconFactory.getInstance(this)
            .fromBitmap(MapMarkerArtwork.vehicle(this,vehicleCategory,rotationBucket.toFloat()))
            .also {
                vehicleIconCache[key]=it
                if(vehicleIconCache.size>80) {
                    val oldest=vehicleIconCache.keys.firstOrNull { cached -> cached!=key }
                    if(oldest!=null) vehicleIconCache.remove(oldest)
                }
            }
        return key to icon
    }

    private fun updateVehicleMarkerOrientation() {
        val marker=driverMarker ?: return
        val (key,icon)=vehicleMarkerIcon()
        if(lastVehicleIconKey!=key) {
            marker.icon=icon
            lastVehicleIconKey=key
        }
    }

    /**
     * Forward-facing navigation camera. The camera looks ahead along the GPS
     * course so the vehicle sits lower in the viewport instead of being pinned
     * to the centre of a flat overview map.
     */
    private fun updateNavigationCamera(location:Location) {
        val active=map ?: return
        val now=SystemClock.elapsedRealtime()
        val elapsed=if(lastNavigationCameraAt==0L)760L else (now-lastNavigationCameraAt).coerceIn(420L,1_100L)
        if(lastNavigationCameraAt!=0L && now-lastNavigationCameraAt<420L) return
        lastNavigationCameraAt=now

        val point=LatLng(location.latitude,location.longitude)
        val previousBearing=active.cameraPosition?.bearing ?: 0.0
        val bearing=if(location.hasBearing() && location.speed>1.0f) {
            NavigationCameraMath.smoothBearing(
                smoothedNavigationBearing ?: previousBearing,
                location.bearing.toDouble(),
                NavigationCameraMath.bearingSmoothingWeight(location.speed)
            ).also { smoothedNavigationBearing=it }
        } else smoothedNavigationBearing ?: previousBearing
        val speed=location.speed.takeIf { it.isFinite() }?.coerceAtLeast(0f) ?: 0f
        val cameraTarget=if(navigating && tilted) {
            NavigationCameraMath.aheadOf(point,bearing,NavigationCameraMath.lookAheadMeters(speed))
        } else point
        val zoom=if(navigating) NavigationCameraMath.navigationZoom(speed) else 15.5
        val tilt=if(navigating && tilted)58.0 else if(tilted)42.0 else 0.0
        val duration=if(navigating)NavigationCameraMath.cameraAnimationDurationMs(elapsed).toInt() else 650
        active.animateCamera(CameraUpdateFactory.newCameraPosition(
            CameraPosition.Builder().target(cameraTarget).zoom(zoom).bearing(bearing).tilt(tilt).build()
        ),duration)
    }

    /**
     * OpenFreeMap Liberty's default road-label expression prefers name_en over
     * the local OSM name. In Poland that can display an English alias instead
     * of the actual street name. Prefer the local name first, with language
     * variants retained only as fallbacks.
     */
    private fun applyLocalRoadLabels(style:Style) {
        val roadName=Expression.coalesce(
            *RoadNamePolicy.fields(Locale.getDefault().language)
                .map { Expression.get(it) }
                .toTypedArray()
        )
        listOf("highway-name-minor","highway-name-major","highway-name-path","highway_name_other").forEach { id ->
            val layer=style.getLayer(id) as? SymbolLayer ?: return@forEach
            layer.setProperties(PropertyFactory.textField(roadName))
        }
    }

    private fun install3DBuildings(style:Style) {
        val buildingColor=when(daylightPhase) {
            DaylightPhase.DAY -> Color.rgb(169,178,169)
            DaylightPhase.DUSK, DaylightPhase.NIGHT -> Color.rgb(65,83,91)
        }
        val visibility=if(tilted)"visible" else "none"
        val existing=style.getLayer("building-3d") as? FillExtrusionLayer
        if(existing!=null) {
            existing.setProperties(
                PropertyFactory.fillExtrusionColor(buildingColor),
                PropertyFactory.fillExtrusionOpacity(0.68f),
                PropertyFactory.visibility(visibility)
            )
            return
        }
        val added=style.getLayer("busybee-3d-buildings") as? FillExtrusionLayer
        if(added!=null) {
            added.setProperties(PropertyFactory.visibility(visibility))
            return
        }
        if(!tilted) return
        val sourceId=listOf("openmaptiles","openfreemap").firstOrNull { style.getSource(it)!=null } ?: return
        runCatching {
            val layer=FillExtrusionLayer("busybee-3d-buildings",sourceId).apply {
                sourceLayer="building"
                minZoom=16.5f
                setFilter(Expression.all(Expression.has("render_height"),Expression.has("render_min_height")))
                setProperties(
                    PropertyFactory.fillExtrusionColor(buildingColor),
                    PropertyFactory.fillExtrusionHeight(Expression.get("render_height")),
                    PropertyFactory.fillExtrusionBase(Expression.get("render_min_height")),
                    PropertyFactory.fillExtrusionOpacity(0.68f),
                    PropertyFactory.visibility("visible")
                )
            }
            val firstLabelLayer=style.layers.firstOrNull { it is SymbolLayer }?.id
            if(firstLabelLayer!=null) style.addLayerBelow(layer,firstLabelLayer) else style.addLayer(layer)
        }.onFailure { error ->
            Log.w("BusyBee","3D building layer unavailable for this basemap style",error)
        }
    }

    private fun updateMapSummary() {
        val driverPlaces=mapPlaces.count {
            it.kind!=MapPlaceKind.BUILDING && it.kind!=MapPlaceKind.ENTRANCE
        }
        val poiLayers=setOf("Fuel","Parking","EV charging","Food & drink","Healthcare","Toilets")
        val activePoiLayers=selectedLayers.count { it in poiLayers }
        mapSummary?.text="OSM · $driverPlaces nearby places · $activePoiLayers POI filters · ${roadEvents.size} road events"
    }

    private fun maybeRefreshMapPlaces(center:LatLng,force:Boolean=false) {
        if(placeFetchInProgress || !mapStyleState.isReady || isFinishing || isDestroyed) return
        val now=System.currentTimeMillis()
        val previous=lastPlaceFetchCenter
        if(!force && previous!=null && now-lastPlaceFetchAt<240000L &&
            RoutePlanner.distanceMeters(center,previous)<450.0) return
        placeFetchInProgress=true
        lastPlaceFetchAt=now
        lastPlaceFetchCenter=center
        worker.execute {
            val result=runCatching { MapPlaceLookup.fetch(center.latitude,center.longitude,radiusMeters=900) }
            uiCallbacks.post {
                placeFetchInProgress=false
                if(result.isSuccess) {
                    mapPlaces=result.getOrDefault(emptyList())
                    renderMapPlaces(force=true)
                    updateMapSummary()
                } else {
                    Log.w("BusyBee","Nearby POI lookup unavailable",result.exceptionOrNull())
                }
            }
        }
    }

    private fun renderMapPlaces(force:Boolean=false) {
        val active=map ?: return
        if(!mapStyleState.isReady) return
        val zoom=active.cameraPosition.zoom
        if(!force && lastRenderedPlaceZoom>=0.0 && kotlin.math.abs(zoom-lastRenderedPlaceZoom)<0.25) return
        lastRenderedPlaceZoom=zoom
        placeMarkers.forEach { marker -> mapMarkerActions.remove(marker); active.removeAnnotation(marker) }
        placeMarkers.clear()
        placeMarkerFeatures.clear()
        if(!NavigationCockpitLayoutPolicy.mapPlacesVisible(navigating)) return
        val center=active.cameraPosition.target ?: KRAKOW
        val eligible=mapPlaces.filter { feature ->
            MapPlaceRenderPolicy.isVisible(feature.kind,zoom,selectedLayers)
        }.sortedBy { RoutePlanner.distanceMeters(center,it.point) }
        val night=daylightPhase!=DaylightPhase.DAY
        val factory=IconFactory.getInstance(this)
        eligible.take(MapPlaceRenderPolicy.markerLimit(zoom)).forEach { feature ->
            val icon=factory.fromBitmap(MapIconArtwork.place(this,feature.kind,night))
            active.addMarker(
                MarkerOptions().position(feature.point).title(feature.label).snippet(feature.detail).icon(icon)
            )?.let { marker ->
                placeMarkers.add(marker)
                placeMarkerFeatures[marker]=feature
                mapMarkerActions[marker]={showMapPlaceDetails(feature)}
            }
        }
    }

    /**
     * Resolve taps against the rendered vector basemap as well as BusyBee's own POI
     * annotations. This makes streets, named buildings and mapped venues discoverable.
     */
    private fun handleRenderedMapTap(active:MapLibreMap,coordinate:LatLng):Boolean {
        if(!mapStyleState.isReady || isFinishing || isDestroyed) return false
        val pixel=active.projection.toScreenLocation(coordinate)
        val radius=dp(13).toFloat()
        val area=RectF(pixel.x-radius,pixel.y-radius,pixel.x+radius,pixel.y+radius)
        val features:List<Feature> = runCatching {
            active.queryRenderedFeatures(area)
        }.getOrDefault(emptyList())
        val resolvedDetails:List<MapRenderedFeatureDetails> = features.mapNotNull { feature:Feature ->
            val properties=MapRenderedFeaturePolicy.propertyKeys.associateWith { key:String ->
                runCatching { feature.getStringProperty(key) }.getOrNull().orEmpty()
            }
            MapRenderedFeaturePolicy.describe(properties)
        }
        val details:MapRenderedFeatureDetails? = resolvedDetails.maxByOrNull { candidate:MapRenderedFeatureDetails ->
            candidate.priority
        }
        if(details==null) return false
        showMapDestinationDetails(
            title=details.title,
            detail=details.detail,
            point=coordinate,
            sourceLabel=details.category,
            allowSave=true
        )
        return true
    }

    /** Opens one consistent destination panel for POIs, route markers, road events and reports. */
    private fun showMapPlaceDetails(feature:MapPlaceFeature) {
        showMapDestinationDetails(
            title=feature.label,
            detail=feature.detail.ifBlank { "OpenStreetMap place reference" },
            point=feature.point,
            sourceLabel=feature.kind.categoryLabel.uppercase(Locale.ROOT),
            allowSave=true
        )
    }

    private fun showMapDestinationDetails(
        title:String,
        detail:String,
        point:LatLng,
        sourceLabel:String,
        allowSave:Boolean=false,
        onRemove:(()->Unit)?=null
    ) {
        val candidate=DestinationCandidate(title,point)
        mapSearchPanel?.visibility=View.VISIBLE
        mapSearchTitle?.text=sourceLabel+" · DETAILS"
        val results=mapSearchResults ?: return
        results.removeAllViews()
        val identity=LinearLayout(this).apply {
            orientation=LinearLayout.VERTICAL
            setPadding(dp(3),dp(10),dp(3),dp(12))
        }
        identity.addView(label(title,15f,palette.primaryText,true))
        identity.addView(label(detail,10f,palette.mutedText,false).apply {
            setPadding(0,dp(5),0,dp(5))
            maxLines=5
        })
        identity.addView(label(
            String.format(Locale.US,"%.5f, %.5f",point.latitude,point.longitude),
            8f,palette.mutedText,false
        ))
        results.addView(identity)
        results.addView(action("GET DIRECTIONS",true) {
            mapSearchPanel?.visibility=View.GONE
            val origin=lastLocation?.let { LatLng(it.latitude,it.longitude) } ?: point
            calculateRouteOptions(candidate,origin)
        },LinearLayout.LayoutParams(-1,dp(44)).apply { topMargin=dp(5) })
        if(allowSave) {
            results.addView(action("SAVE PLACE",false) {
                val saved=SavedDestinationStore(this).save(candidate)
                Toast.makeText(this,if(saved)"Place saved on this device" else "Already saved or invalid place",Toast.LENGTH_SHORT).show()
            },LinearLayout.LayoutParams(-1,dp(40)).apply { topMargin=dp(7) })
        }
        results.addView(action("OPEN IN MAPS",false) {
            openExternalPlaceNavigation(candidate)
        },LinearLayout.LayoutParams(-1,dp(40)).apply { topMargin=dp(7) })
        onRemove?.let { removeAction ->
            results.addView(action("REMOVE FROM ROUTE",false) {
                mapSearchPanel?.visibility=View.GONE
                removeAction.invoke()
            },LinearLayout.LayoutParams(-1,dp(40)).apply { topMargin=dp(7) })
        }
        map?.animateCamera(CameraUpdateFactory.newLatLngZoom(point,17.0),350)
        mapStatus?.text="● "+sourceLabel.uppercase(Locale.ROOT)+" SELECTED"
    }
    private fun openExternalPlaceNavigation(candidate:DestinationCandidate) {
        val label=Uri.encode(candidate.displayName)
        val uri=Uri.parse("google.navigation:q=${candidate.location.latitude},${candidate.location.longitude}($label)&mode=d")
        try {
            startActivity(Intent(Intent.ACTION_VIEW,uri))
        } catch(_:Exception) {
            val web=Uri.parse("https://www.google.com/maps/dir/?api=1&destination=${candidate.location.latitude},${candidate.location.longitude}&travelmode=driving")
            runCatching { startActivity(Intent(Intent.ACTION_VIEW,web)) }
                .onFailure { Toast.makeText(this,"No external navigation app is available. You can still use BusyBee directions.",Toast.LENGTH_LONG).show() }
        }
    }

    private fun updateNavigation(location:Location) {
        val route=activeRoute ?: return
        val current=LatLng(location.latitude,location.longitude)
        val progress=NavigationGuidance.monotonicProgress(lastNavigationProgressMeters,RoutePlanner.progressMeters(current,route.points))
        lastNavigationProgressMeters=progress
        val sessionWriteAt=SystemClock.elapsedRealtime()
        if(sessionWriteAt-lastDriveSessionWriteAt>=15_000L) {
            driveSessionStore.updateProgress(progress)
            lastDriveSessionWriteAt=sessionWriteAt
        }
        val remaining=(route.distanceKm*1000.0-progress).coerceAtLeast(0.0)
        routeSummary?.text=route.destinationName
        if(remaining<35.0 || RoutePlanner.distanceMeters(current,route.destination)<35.0) {
            stopNavigation("You have arrived",announce=false)
            speak("You have arrived at your destination.")
            return
        }

        val nextStepIndex=NavigationGuidance.advanceStepIndex(route.steps,navigationStepIndex,progress)
        val advancedStep=nextStepIndex!=navigationStepIndex
        if(advancedStep) navigationAnnouncementStage=0
        navigationStepIndex=nextStepIndex
        val next=route.steps.getOrNull(navigationStepIndex)?.takeIf { it.type!="depart" && it.type!="arrive" }
        if(next!=null) {
            val metersToTurn=next.distanceAlongRouteMeters-progress
            if(advancedStep) navigationInstruction?.text=next.instruction
            val stage=NavigationGuidance.nextAnnouncementStage(metersToTurn,navigationAnnouncementStage)
            if(stage>navigationAnnouncementStage) {
                navigationAnnouncementStage=stage
                val message=NavigationGuidance.announcement(metersToTurn,next.instruction,stage)
                navigationInstruction?.text=message
                speak(message)
            }
            navigationStatus?.text=String.format(
                Locale.US,
                "NEXT MANOEUVRE · %.0f M · %.1f KM REMAINING",
                metersToTurn.coerceAtLeast(0.0),
                remaining/1000.0
            )
            updateNavigationTopPrompt(navigationInstruction?.text?.toString()?.ifBlank { next.instruction } ?: next.instruction,metersToTurn.coerceAtLeast(0.0),if(next.type.contains("roundabout",true))"roundabout" else next.modifier)
        } else {
            navigationInstruction?.text="Continue along the highlighted route."
            navigationStatus?.text=String.format(Locale.US,"%.1f KM REMAINING · ESTIMATES EXCLUDE LIVE TRAFFIC",remaining/1000.0)
            updateNavigationTopPrompt("Continue along the highlighted route.",null,null)
        }

        val distanceFromRoute=RoutePlanner.distanceToRouteMeters(current,route.points)
        if(distanceFromRoute>75.0) offRouteReadings++ else offRouteReadings=0
        val now=System.currentTimeMillis()
        if(rerouteInProgress) updateNavigationTopPrompt("Recalculating your route",null,null)

        if(offRouteReadings>=3 && !rerouteInProgress && now-lastRerouteAt>20000L) {
            rerouteInProgress=true
            lastRerouteAt=now
            navigationStatus?.text="OFF ROUTE · RECALCULATING"
            updateNavigationTopPrompt("Recalculating your route",null,null)
            speak("You are off the route. Recalculating.")
            worker.execute {
                try {
                    val remainingStops=route.intermediateStops.filter {
                        RoutePlanner.progressMeters(it.location,route.points)>progress+35.0
                    }
                    val destinations=remainingStops + DestinationCandidate(route.destinationName,route.destination)
                    val updated=RoutePlanner.planThroughCoordinates(current,destinations)
                    uiCallbacks.post {
                        if(navigating) {
                            displayRoute(updated,current,"REROUTED")
                            navigating=true
                            followLocation=true
                            lastNavigationProgressMeters=RoutePlanner.progressMeters(current,updated.points)
                            navigationStepIndex=NavigationGuidance.initialStepIndex(updated.steps,lastNavigationProgressMeters)
                            navigationAnnouncementStage=0
                            setNavigationPresentation(true)
                            setMapWorkspaceExpanded(false)
                            startLocationUpdates()
                            val nextStep=updated.steps.getOrNull(navigationStepIndex)
                            updateNavigationTopPrompt(
                                nextStep?.instruction ?: "Continue along the highlighted route.",
                                nextStep?.let { (it.distanceAlongRouteMeters-lastNavigationProgressMeters).coerceAtLeast(0.0) },
                                nextStep?.modifier
                            )
                            updateNavigationTripSummary(gpsLive=true)
                            speak("Route updated. ${updated.steps.getOrNull(navigationStepIndex)?.instruction ?: "Continue to destination."}")
                        }
                        rerouteInProgress=false
                    }
                } catch(error:Exception) {
                    uiCallbacks.post {
                        rerouteInProgress=false
                        offRouteReadings=0
                        updateNavigationTopPrompt("Reroute unavailable · follow route",null,null)
                        updateNavigationTripSummary(gpsLive=true)
                    }
                }
            }
        }
        updateNavigationTripSummary(gpsLive=true)
    }
    private fun openExternalNavigation() {
        val route=activeRoute
        if(route==null) { Toast.makeText(this,"Plan a route first.",Toast.LENGTH_SHORT).show();return }
        val destination="destination=${route.destination.latitude},${route.destination.longitude}"
        val waypoints=route.intermediateStops.joinToString("|") { "${it.location.latitude},${it.location.longitude}" }
        val url="https://www.google.com/maps/dir/?api=1&$destination" +
            (if(waypoints.isNotBlank()) "&waypoints="+Uri.encode(waypoints) else "") +
            "&travelmode=driving"
        val uri=Uri.parse(url)
        try {
            startActivity(Intent(Intent.ACTION_VIEW,uri))
        } catch(_:Exception) {
            Toast.makeText(this,"No navigation app could open this route. BusyBee's in-app route remains available.",Toast.LENGTH_LONG).show()
        }
    }

    private fun refreshRoadIntelligence() {
        if(!mapStyleState.isReady || isFinishing || isDestroyed) {
            mapSummary?.text="Map is still loading…"
            return
        }
        val center=map?.cameraPosition?.target?:KRAKOW
        val routePoints=activeRoute?.points.orEmpty().toList()
        mapStatus?.text="● SOURCES UPDATING"
        mapSummary?.text=if(routePoints.size>1)"Checking mapped road observations along your planned route…" else "Checking mapped road events and weather…"
        worker.execute {
            var events:List<RoadEvent> = emptyList();var roadError:String?=null
            try{events=fetchRoadEvents(center.latitude,center.longitude,routePoints)}catch(e:Exception){roadError=e.message}
            val weather=try{fetchWeather(center.latitude,center.longitude)}catch(e:Exception){"Weather source unavailable"}
            uiCallbacks.post {
                roadEvents=events;weatherSummary=weather;weatherText?.text=weather;renderRoadEvents()
                mapStatus?.text=when {
                    roadError!=null -> "● PARTIAL SOURCE COVERAGE"
                    routePoints.size>1 -> "● ROUTE SAMPLES UPDATED"
                    else -> "● ROAD FEED UPDATED"
                }
                updateMapSummary()
                Toast.makeText(this,when {
                    roadError!=null -> "Some road sources are unavailable"
                    routePoints.size>1 -> "Mapped observations refreshed at sampled points along your route"
                    else -> "Road intelligence refreshed"
                },Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun fetchRoadEvents(lat:Double,lon:Double,routePoints:List<LatLng> = emptyList()):List<RoadEvent> {
        val centres=RoadIntelligencePolicy.queryCentres(routePoints,LatLng(lat,lon))
        val queryRadius=if(routePoints.size>1)RoadIntelligencePolicy.ROUTE_QUERY_RADIUS_METERS else RoadIntelligencePolicy.MAP_QUERY_RADIUS_METERS
        val q=RoadIntelligencePolicy.overpassQuery(centres,queryRadius)
        val endpoints=listOf("https://overpass-api.de/api/interpreter","https://overpass.kumi.systems/api/interpreter")
        var last:Exception?=null
        for(endpoint in endpoints){
            var connection:HttpURLConnection?=null
            try{
                connection=URL(endpoint).openConnection() as HttpURLConnection
                connection.requestMethod="POST";connection.connectTimeout=10000;connection.readTimeout=25000;connection.doOutput=true
                connection.setRequestProperty("User-Agent","BusyBee-DriverCommandCentre/0.3")
                connection.setRequestProperty("Content-Type","application/x-www-form-urlencoded; charset=UTF-8")
                connection.outputStream.use{it.write(("data="+URLEncoder.encode(q,"UTF-8")).toByteArray())}
                if(connection.responseCode !in 200..299)error("Overpass HTTP "+connection.responseCode)
                val arr=JSONObject(connection.inputStream.bufferedReader().use{it.readText()}).optJSONArray("elements")?:return emptyList()
                val out=mutableListOf<RoadEvent>()
                for(i in 0 until arr.length()){
                    val el=arr.optJSONObject(i)?:continue;val tags=el.optJSONObject("tags")?:continue;val center=el.optJSONObject("center")
                    val a=if(center!=null)center.optDouble("lat",Double.NaN) else el.optDouble("lat",Double.NaN)
                    val b=if(center!=null)center.optDouble("lon",Double.NaN) else el.optDouble("lon",Double.NaN)
                    if(!a.isFinite()||!b.isFinite())continue
                    val cat=if(tags.has("hazard"))"Hazards" else "Roadworks"
                    val name=tags.optString("name").takeIf{it.isNotBlank()}?:tags.optString("construction").takeIf{it.isNotBlank()}?:cat
                    val osmEdited=el.optString("timestamp").takeIf{it.isNotBlank() && it!="null"}
                    val detail=listOf(
                        tags.optString("description"),
                        tags.optString("access"),
                        "OpenStreetMap mapped observation",
                        osmEdited?.let{"OSM last edited $it"}
                    ).filter{!it.isNullOrBlank()}.joinToString(" · ")
                    out.add(RoadEvent(name,cat,LatLng(a,b),detail))
                }
                return out.distinctBy{"%.5f:%.5f".format(Locale.US,it.point.latitude,it.point.longitude)}
            }catch(e:Exception){last=e}finally{connection?.disconnect()}
        }
        throw last?:IllegalStateException("No road feed responded")
    }

    private fun fetchWeather(lat:Double,lon:Double):String {
        val url="https://api.open-meteo.com/v1/forecast?latitude="+lat+"&longitude="+lon+"&current=temperature_2m,precipitation,weather_code,wind_speed_10m&timezone=auto"
        val c=URL(url).openConnection() as HttpURLConnection;c.connectTimeout=9000;c.readTimeout=12000
        try{
            val o=JSONObject(c.inputStream.bufferedReader().use{it.readText()}).getJSONObject("current")
            val t=o.optDouble("temperature_2m",Double.NaN);val r=o.optDouble("precipitation",Double.NaN);val w=o.optDouble("wind_speed_10m",Double.NaN)
            val code=o.optInt("weather_code",-1)
            val state=when(code){0->"Clear";1,2->"Mostly clear";3->"Cloudy";45,48->"Fog";51,53,55,61,63,65,80,81,82->"Rain";71,73,75,77,85,86->"Snow";95,96,99->"Storm";else->"Weather"}
            return "WEATHER  "+state+"  "+t+"°C · rain "+r+" mm · wind "+w+" km/h · Open-Meteo"
        }finally{c.disconnect()}
    }

    private fun renderRoadEvents(){
        if(!mapStyleState.isReady || isFinishing || isDestroyed) return
        val active=map?:return
        eventMarkers.forEach{marker->mapMarkerActions.remove(marker);active.removeAnnotation(marker)};eventMarkers.clear()
        val factory=IconFactory.getInstance(this)
        val night=daylightPhase==DaylightPhase.NIGHT
        val eventIconCache=mutableMapOf<MapEventMarkerKind,Icon>()
        val routePoints=activeRoute?.points.orEmpty()
        roadEvents.filter{selectedLayers.contains(it.category)}
            .sortedByDescending{RoadIntelligencePolicy.routeDistanceMeters(it.point,routePoints)?:Double.MAX_VALUE}
            .forEach{e->
                val kind=MapIconPolicy.eventKind(e.category)
                val icon=eventIconCache.getOrPut(kind){factory.fromBitmap(MapIconArtwork.roadEvent(this,e.category,night))}
                val routeDistance=RoadIntelligencePolicy.routeDistanceMeters(e.point,routePoints)
                val routeContext=routeDistance?.let{" · "+RoadIntelligencePolicy.routeDistanceLabel(it)}.orEmpty()
                val routeTitle=if(routeDistance!=null && routeDistance<=1000.0)"NEAR ROUTE · "+e.title else e.title
                active.addMarker(MarkerOptions().position(e.point).title(routeTitle).snippet(e.category+routeContext+" · "+e.detail+" · OpenStreetMap").icon(icon))?.let { marker ->
                    eventMarkers.add(marker)
                    mapMarkerActions[marker]={showMapDestinationDetails(routeTitle,e.category+routeContext+" · "+e.detail+" · OpenStreetMap",e.point,e.category)}
                }
            }
        reportMarkers.forEach{marker->mapMarkerActions.remove(marker);active.removeAnnotation(marker)};reportMarkers.clear()
        if(selectedLayers.contains("Driver reports")) {
            commands.roadReports().forEach{r->
                val reportPoint=LatLng(r.latitude,r.longitude)
                val reportIcon=factory.fromBitmap(MapIconArtwork.driverReport(this,r.category,night))
                val recordedAt=captureTimestampLabel(r.createdAt)
                val reportDetail="${r.description} · Reported ${recordedAt} · Private to this device"
                active.addMarker(MarkerOptions().position(reportPoint).title(r.category).snippet(reportDetail).icon(reportIcon))?.let { marker ->
                    reportMarkers.add(marker)
                    mapMarkerActions[marker]={
                        showMapDestinationDetails(r.category,reportDetail,reportPoint,"DRIVER REPORT",allowSave=true)
                    }
                }
            }
        }
    }

    private fun usableLastLocation(navigationMode:Boolean=navigating):Location? =
        lastLocation?.takeIf {
            NavigationLocationPolicy.shouldAccept(
                previous=null,
                candidate=it.toNavigationLocationSample(),
                nowElapsedRealtimeMs=SystemClock.elapsedRealtime(),
                navigationMode=navigationMode
            )
        }

    private fun acceptLocation(location:Location):Boolean {
        val candidate=location.toNavigationLocationSample()
        val accepted=NavigationLocationPolicy.shouldAccept(
            previous=acceptedLocationSample,
            candidate=candidate,
            nowElapsedRealtimeMs=SystemClock.elapsedRealtime(),
            navigationMode=navigating
        )
        if(accepted) {
            acceptedLocationSample=candidate
            lastLocation=location
        } else if(navigating && acceptedLocationSample?.let {
                SystemClock.elapsedRealtime()-it.fixElapsedRealtimeMs>10_000L
            }!=false) {
            mapStatus?.text="● WAITING FOR A RELIABLE GPS FIX"
            navigationStatus?.text="GPS SEARCHING · HOLDING LAST POSITION\nETA PAUSED UNTIL A NEW FIX"
            navigationStatus?.setTextColor(palette.warning)
            navigationStatus?.visibility=View.VISIBLE
        }
        return accepted
    }

    private fun requestLocation(follow:Boolean=true){
        val fine=ContextCompat.checkSelfPermission(this,Manifest.permission.ACCESS_FINE_LOCATION)==PackageManager.PERMISSION_GRANTED
        val coarse=ContextCompat.checkSelfPermission(this,Manifest.permission.ACCESS_COARSE_LOCATION)==PackageManager.PERMISSION_GRANTED
        if(!fine&&!coarse){
            ActivityCompat.requestPermissions(this,arrayOf(Manifest.permission.ACCESS_FINE_LOCATION,Manifest.permission.ACCESS_COARSE_LOCATION),LOCATION_REQUEST)
            mapStatus?.text="● LOCATION PERMISSION REQUIRED"
            return
        }
        followLocation=follow
        startLocationUpdates()
    }

    private fun startLocationUpdates() {
        // Permission/style callbacks may request location before Activity reaches RESUMED.
        // Defer registration until onResume() rather than registering against a paused MapView.
        if(!lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) return
        navigationGpsWatchdogHandler.removeCallbacks(navigationGpsWatchdog)
        if(navigating) navigationGpsWatchdogHandler.postDelayed(navigationGpsWatchdog,2_000L)
        try {
            // Re-register with mode-appropriate cadence. A previous navigation session
            // must not leave the map using its old high-frequency request after Stop.
            runCatching { locationManager.removeUpdates(locationListener) }
            val providers=locationManager.getProviders(true)
                .filter { it==LocationManager.GPS_PROVIDER || it==LocationManager.NETWORK_PROVIDER }
                .distinct()
                .sortedBy { if(it==LocationManager.GPS_PROVIDER) 0 else 1 }
            if(providers.isEmpty()) {
                mapStatus?.text="● LOCATION SERVICES OFF"
                navigationStatus?.text="LOCATION SERVICES ARE OFF"
                return
            }
            val now=System.currentTimeMillis()
            providers.forEach { provider ->
                val cached=runCatching { locationManager.getLastKnownLocation(provider) }.getOrNull()
                val cacheMaxAge=if(navigating)15_000L else 90_000L
                if(cached!=null) {
                    val age=now-cached.time
                    if(age>=-5_000L && age<=cacheMaxAge && acceptLocation(cached)) {
                        updateDriverLocation(cached)
                    }
                }
                val minTimeMs=when {
                    navigating && provider==LocationManager.GPS_PROVIDER -> 1_000L
                    navigating -> 2_500L
                    else -> 5_000L
                }
                val minDistanceMeters=if(navigating)0f else 20f
                locationManager.requestLocationUpdates(
                    provider,minTimeMs,minDistanceMeters,locationListener,Looper.getMainLooper()
                )
            }
            val latestAge=lastLocation?.let { System.currentTimeMillis()-it.time }
            mapStatus?.text=when {
                navigating && latestAge!=null && latestAge in -5_000L..10_000L -> "● NAVIGATION GPS ACTIVE"
                !navigating && latestAge!=null && latestAge in -5_000L..90_000L -> "● LOCATION LIVE"
                else -> "● WAITING FOR GPS FIX"
            }
        } catch(_:SecurityException) {
            mapStatus?.text="● LOCATION PERMISSION REQUIRED"
        } catch(error:Exception) {
            mapStatus?.text="● LOCATION UNAVAILABLE"
            Log.w("BusyBee","Location update could not start",error)
        }
    }


    private fun reportRoadHazard(){
        val categories=arrayOf("Accident","Road closure","Pothole / surface","Flooding","Dangerous obstruction","Other")
        AlertDialog.Builder(this).setTitle("Report road intelligence").setItems(categories){_,i->
            val input=EditText(this).apply{hint="What should other drivers know?";minLines=2}
            AlertDialog.Builder(this).setTitle(categories[i]).setView(input).setNegativeButton("Cancel",null).setPositiveButton("Save privately"){_,_->
                val p=map?.cameraPosition?.target?:KRAKOW;val loc=lastLocation
                commands.addRoadReport(categories[i],input.text.toString().ifBlank{"Driver observation"},loc?.latitude?:p.latitude,loc?.longitude?:p.longitude)
                renderRoadEvents();Toast.makeText(this,"Saved privately on this device. Not shared.",Toast.LENGTH_LONG).show()
            }.show()
        }.show()
    }

    private fun buildOffersScreen():View{
        val root=columnScroll()
        root.addView(section("OFFER DESK","See the real offer, check the economics, then decide inside the platform."))

        val vehicle=commands.vehicleProfile()
        root.addView(card().apply {
            val line=LinearLayout(this@MainActivity).apply{orientation=LinearLayout.HORIZONTAL;gravity=Gravity.CENTER_VERTICAL}
            val info=LinearLayout(this@MainActivity).apply{orientation=LinearLayout.VERTICAL}
            info.addView(label("ACTIVE VEHICLE",9f,MINT,true))
            info.addView(label(vehicle.summary(),11f,WHITE,true).apply{setPadding(0,dp(4),0,0)})
            line.addView(info,LinearLayout.LayoutParams(0,-2,1f))
            line.addView(action("VEHICLE",false){showTab("DRIVER HUB")},LinearLayout.LayoutParams(dp(88),dp(38)))
            addView(line)
        })

        val rulesButton=action("DECISION RULES  ·  EDIT",false) {
            val panel=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setPadding(dp(18),0,dp(18),0)}
            val cost=field("Vehicle cost per km (PLN)",commands.setting("cost_per_km","0.85"))
            val minHour=field("Minimum net per hour (PLN)",commands.setting("min_per_hour","35"))
            val maxPickup=field("Maximum pickup distance (km)",commands.setting("max_pickup","8"))
            val minRating=field("Minimum passenger rating (0 = ignore)",commands.setting("min_rating","0"))
            listOf(cost,minHour,maxPickup,minRating).forEach{panel.addView(it)}
            AlertDialog.Builder(this).setTitle("Your offer filters")
                .setView(panel)
                .setNegativeButton("Cancel",null)
                .setPositiveButton("Save rules"){_,_->
                    commands.setSetting("cost_per_km",cost.text.toString().replace(',','.').ifBlank{"0.85"})
                    commands.setSetting("min_per_hour",minHour.text.toString().replace(',','.').ifBlank{"35"})
                    commands.setSetting("max_pickup",maxPickup.text.toString().replace(',','.').ifBlank{"8"})
                    commands.setSetting("min_rating",minRating.text.toString().replace(',','.').ifBlank{"0"})
                    showTab("OFFERS")
                }.show()
        }
        root.addView(rulesButton.apply{setPadding(0,dp(9),0,dp(9))})

        val liveListenerEnabled=isDriverAppLiveListenerEnabled()
        root.addView(section("LIVE DRIVER-APP LISTENER","Read-only Android UI events · no screenshots · no button control"))
        root.addView(card().apply {
            addView(label(if(liveListenerEnabled)"● LIVE LISTENER ACTIVE" else "LIVE LISTENER NOT ENABLED",10f,if(liveListenerEnabled) MINT else AMBER,true))
            addView(label("With your Android Accessibility permission, BusyBee observes visible text-change events only inside Uber Driver and Bolt Driver. It extracts relevant trip, offer and earnings text locally, then puts it in your review inbox. It does not read other apps, tap controls, accept/decline rides, record audio or save screenshots.",9f,MUTED,false).apply{setPadding(0,dp(5),0,dp(9))})
            addView(action(if(liveListenerEnabled)"MANAGE ANDROID LIVE LISTENER" else "ENABLE ANDROID LIVE LISTENER",true){openLiveListenerSettings()})
            addView(label("NOTIFICATIONS",9f,MINT,true).apply{setPadding(0,dp(12),0,dp(4))})
            addView(label("Android's notification listener can turn new ride-app notifications into BusyBee alerts. Notifications are a second signal, not the only data path.",9f,MUTED,false).apply{setPadding(0,dp(2),0,dp(7))})
            val notificationPermission=DriverAlertManager.notificationsAllowed(this@MainActivity)
            val alertsOn=DriverAlertManager.alertsEnabled(this@MainActivity)
            addView(label(if(alertsOn)"BUSYBEE ALERTS · ON" else "BUSYBEE ALERTS · MUTED",9f,if(alertsOn) MINT else AMBER,true).apply{setPadding(0,dp(3),0,dp(4))})
            addView(action(
                when {
                    !notificationPermission -> "GRANT NOTIFICATION PERMISSION"
                    alertsOn -> "MUTE BUSYBEE ALERTS"
                    else -> "TURN ON BUSYBEE ALERTS"
                },false
            ){
                if(!notificationPermission) requestBusyBeeAlerts()
                else {
                    DriverAlertManager.setAlertsEnabled(this@MainActivity,!alertsOn)
                    showTab("OFFERS")
                }
            })
            addView(action(if(notificationAccessEnabled())"RIDE-APP NOTIFICATION ACCESS · ON" else "ENABLE RIDE-APP NOTIFICATION ACCESS",false){startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))}.apply{setPadding(0,dp(7),0,dp(7))})
        })

        root.addView(section("APP SCREEN OBSERVATION","Package-scoped sessions only · no whole-display capture"))
        root.addView(card().apply {
            addView(label("PAUSED FOR PRIVACY",9f,AMBER,true))
            addView(label(
                "The previous MediaProjection path mirrored the entire display and could read another app while labelling the text as Uber or Bolt. That path is now disabled. Generic foreground observation will return through a selected-app session with explicit scope. Until then, use per-app notifications and the Uber/Bolt visible-UI switches in Connected Apps.",
                9f,MUTED,false
            ).apply { setPadding(0,dp(4),0,dp(8)) })
            addView(action("STOP ANY LEGACY CAPTURE",false){stopDriverScreenCapture()})
            addView(action("MANAGE CONNECTED APPS",true){showTab("SOURCES")}.apply {
                setPadding(0,dp(6),0,dp(6))
            })
        })

        val ranked=OfferEngine.rank(commands.offers(),num("cost_per_km",0.85),num("min_per_hour",35.0),num("max_pickup",8.0),num("min_rating",0.0))
        val add=LinearLayout(this).apply{orientation=LinearLayout.HORIZONTAL;gravity=Gravity.CENTER_VERTICAL}
        add.addView(label("RANKED OFFERS",13f,WHITE,true),LinearLayout.LayoutParams(0,-2,1f))
        add.addView(action("MANUAL ENTRY",true){offerDialog()},LinearLayout.LayoutParams(dp(112),dp(38)))
        root.addView(add.apply{setPadding(dp(2),dp(17),dp(2),dp(8))})
        root.addView(label("${ranked.size} offers meet your current rules · ranked by estimated net PLN/hour",9f,MUTED,false).apply{setPadding(dp(2),0,0,dp(7))})
        if(ranked.isEmpty()) root.addView(card().apply{
            addView(label("No qualifying offers yet",14f,WHITE,true))
            addView(label("Start a native capture session or add an offer for correction. BusyBee does not insert demo offers.",9f,MUTED,false).apply{setPadding(0,dp(4),0,0)})
        })
        ranked.forEach{root.addView(offerCard(it))}

        root.addView(section("SECONDARY SIGNALS","Notifications are optional evidence, never the primary integration"))
        val notices=commands.notices()
        if(notices.isEmpty()) root.addView(label("No ride-platform notifications captured.",10f,MUTED,false).apply{setPadding(dp(4),dp(3),0,dp(10))})
        notices.forEach { notice ->
            val item=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setPadding(dp(4),dp(9),dp(4),dp(9))}
            item.addView(label(notice.platform.uppercase()+"  ·  "+dateTime(notice.capturedAt),9f,MINT,true))
            item.addView(label(notice.title,11f,WHITE,true).apply{setPadding(0,dp(3),0,dp(2))})
            item.addView(label(notice.body.take(180),9f,MUTED,false).apply{maxLines=3})
            item.addView(action("REVIEW AS OFFER",false){offerDialog(notice.platform,notice.body)}.apply{setPadding(0,dp(7),0,dp(7))})
            root.addView(item)
            root.addView(divider())
        }
        return root
    }

    private fun offerCard(score:RankedOffer):View{
        val o=score.offer
        return card().apply{
            val row=LinearLayout(this@MainActivity).apply{gravity=Gravity.CENTER_VERTICAL}
            row.addView(label(o.platform.uppercase(),10f,MINT,true));row.addView(View(this@MainActivity),LinearLayout.LayoutParams(0,1,1f))
            row.addView(label(String.format(Locale.US,"%.1f PLN/h",score.netPerHour),17f,WHITE,true));addView(row)
            addView(label(o.pickup.ifBlank{"Pickup not supplied"}+" → "+o.destination.ifBlank{"Destination not supplied"},12f,WHITE,true).apply{setPadding(0,dp(7),0,dp(5))})
            addView(label("Fare "+money(o.fare+o.bonus)+" · est. net "+money(score.estimatedNet)+" · "+String.format(Locale.US,"%.1f",o.totalKm)+" km · "+score.totalMinutes.toInt()+" min",10f,MUTED,false))
            addView(label("Pickup "+o.pickupKm+" km · trip "+o.tripKm+" km · passenger "+(o.passengerRating?.toString()?:"not supplied"),10f,MUTED,false).apply{setPadding(0,dp(3),0,dp(9))})
            val actions=LinearLayout(this@MainActivity).apply{orientation=LinearLayout.HORIZONTAL}
            actions.addView(action("OPEN "+o.platform.uppercase()+" TO REVIEW",true){openPlatform(o.platform)},LinearLayout.LayoutParams(0,dp(40),1f))
            actions.addView(action("SKIP",false){commands.updateOfferStatus(o.id,"skipped");showTab("OFFERS")},LinearLayout.LayoutParams(dp(74),dp(40)).apply{marginStart=dp(7)})
            addView(actions)
            addView(label("BusyBee ranks the offer; you make the acceptance decision inside the platform.",9f,MUTED,false).apply{setPadding(0,dp(7),0,0)})
        }
    }

    private fun offerDialog(platformDefault:String="Uber",raw:String=""){
        val box=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setPadding(dp(18),0,dp(18),0)}
        val platform=field("Platform",platformDefault);val pickup=field("Pickup / area","");val destination=field("Destination","")
        val fare=field("Fare (PLN)","");val bonus=field("Bonus (PLN)","0");val pickupKm=field("Pickup distance (km)","")
        val tripKm=field("Trip distance (km)","");val duration=field("Trip duration (minutes)","");val rating=field("Passenger rating (optional)","")
        val evidence=field("Notification evidence (optional)",raw)
        listOf(platform,pickup,destination,fare,bonus,pickupKm,tripKm,duration,rating,evidence).forEach{box.addView(it)}
        AlertDialog.Builder(this).setTitle("Add ride offer").setView(ScrollView(this).apply{addView(box)}).setNegativeButton("Cancel",null).setPositiveButton("Save & rank"){_,_->
            fun value(e:EditText)=e.text.toString().trim().replace(',','.').toDoubleOrNull()
            val f=value(fare);val pk=value(pickupKm);val tk=value(tripKm);val du=value(duration)
            if(f==null||pk==null||tk==null||du==null||f<0||pk<0||tk<0||du<=0){Toast.makeText(this,"Fare, distances and duration must be valid numbers.",Toast.LENGTH_LONG).show();return@setPositiveButton}
            commands.saveOffer(DriverOffer(platform=platform.text.toString().ifBlank{"Other"},pickup=pickup.text.toString(),destination=destination.text.toString(),fare=f,bonus=value(bonus)?:0.0,pickupKm=pk,tripKm=tk,durationMin=du,passengerRating=value(rating),source=if(raw.isBlank())"manual" else "notification-review",raw=evidence.text.toString(),currency="PLN"))
            showTab("OFFERS")
        }.show()
    }

    private fun buildEarningsScreen():View{
        val root=columnScroll()
        val summary=mirror.summary()
        root.addView(section("DRIVER MIRROR","Your confirmed work, evidence and economics · stored privately on this device"))

        // One clear financial focal point instead of a long stack of equal-weight cards.
        val hero=card().apply {
            addView(label("KNOWN NET · PLN TRIPS",9f,MINT,true))
            addView(label(summary.knownNet?.let{money(it)}?:"INCOMPLETE",28f,WHITE,true).apply{setPadding(0,dp(5),0,dp(2))})
            addView(label("${summary.trips} trips  ·  ${summary.offers} offers  ·  ${summary.records} records",10f,MUTED,false))
            addView(label("Gross, fees and bonuses must be known for every counted trip. Vehicle costs, taxes and missing adjustments are excluded.",9f,MUTED,false).apply{setPadding(0,dp(8),0,0)})
        }
        root.addView(hero)

        val kpis=LinearLayout(this).apply{orientation=LinearLayout.HORIZONTAL}
        kpis.addView(metric("GROSS",money(summary.gross)),LinearLayout.LayoutParams(0,dp(72),1f))
        kpis.addView(metric("FEES",money(summary.fees)),LinearLayout.LayoutParams(0,dp(72),1f).apply{marginStart=dp(6)})
        kpis.addView(metric("BONUSES",money(summary.bonuses)),LinearLayout.LayoutParams(0,dp(72),1f).apply{marginStart=dp(6)})
        root.addView(kpis)
        root.addView(label("PLATFORMS  ·  ${summary.platforms.joinToString().ifBlank{"No reviewed platforms yet"}}  ·  ${summary.imports} legacy imports",9f,MUTED,false).apply{setPadding(dp(3),dp(10),dp(3),dp(4))})

        root.addView(card().apply {
            addView(label("REVIEW QUEUE LIVES IN WORK",10f,MINT,true))
            addView(label("Captured driver-app evidence stays out of earnings until you review and explicitly classify it.",10f,MUTED,false).apply{setPadding(0,dp(5),0,dp(8))})
            addView(action("OPEN WORK",true){showTab("WORK")}.apply{setPadding(0,dp(4),0,dp(4))})
        })

        val expenses=commands.totalAmount("Expense",true)
        root.addView(section("VEHICLE ECONOMICS","Keep trip earnings separate from real operating costs"))
        val economics=card().apply {
            val line=LinearLayout(this@MainActivity).apply{orientation=LinearLayout.HORIZONTAL;gravity=Gravity.CENTER_VERTICAL}
            val info=LinearLayout(this@MainActivity).apply{orientation=LinearLayout.VERTICAL}
            info.addView(label("RECORDED VEHICLE EXPENSES",9f,MUTED,true))
            info.addView(label(money(expenses),19f,WHITE,true).apply{setPadding(0,dp(3),0,0)})
            line.addView(info,LinearLayout.LayoutParams(0,-2,1f))
            line.addView(action("LOG COST",true){itemDialog("Expense")},LinearLayout.LayoutParams(dp(112),dp(38)))
            addView(line)
            addView(label("Completed expense items only. They are not subtracted from trip totals until matched to the same period.",9f,MUTED,false).apply{setPadding(0,dp(6),0,0)})
        }
        root.addView(economics)

        val costInput=field("Vehicle cost per km (PLN)",commands.setting("cost_per_km","0.85"))
        costInput.layoutParams=LinearLayout.LayoutParams(0,dp(42),1f)
        root.addView(card().apply {
            addView(label("COST MODEL",10f,MINT,true))
            val line=LinearLayout(this@MainActivity).apply{orientation=LinearLayout.HORIZONTAL;gravity=Gravity.CENTER_VERTICAL}
            line.addView(costInput)
            line.addView(action("SAVE",true){commands.setSetting("cost_per_km",costInput.text.toString().replace(',','.').ifBlank{"0.85"});showTab("EARNINGS")},LinearLayout.LayoutParams(dp(78),dp(42)).apply{marginStart=dp(7)})
            addView(line)
            addView(label("This same saved assumption is used by Offer Desk ranking. It is not a tax or full vehicle-cost calculation.",9f,MUTED,false).apply{setPadding(0,dp(5),0,0)})
        })

        val analytics=DriverAnalyticsEngine.calculate(mirror.recent(5000),num("cost_per_km",0.85))
        root.addView(section("EARNINGS INTELLIGENCE","Only confirmed records · missing values stay unknown"))
        root.addView(card().apply {
            addView(label("SOURCE COVERAGE",10f,MINT,true))
            addView(label("${analytics.plnTripCount} PLN trips  ·  gross ${analytics.tripsWithGross}  ·  fees ${analytics.tripsWithFees}  ·  bonus ${analytics.tripsWithBonus}",10f,WHITE,false).apply{setPadding(0,dp(5),0,dp(2))})
            addView(label("Distance ${analytics.tripsWithDistance}  ·  duration ${analytics.tripsWithTime}",9f,MUTED,false))
            addView(label("ESTIMATED NET AFTER VEHICLE COST",9f,MUTED,true).apply{setPadding(0,dp(10),0,dp(2))})
            addView(label(analytics.estimatedNetPln?.let{money(it)}?:"NOT ENOUGH COMPLETE DATA",21f,MINT,true))
            addView(label("${analytics.estimatedNetTrips} trips include gross, fees, bonus and distance. Excludes tax, unpaid waiting time and costs outside your per-km assumption.",9f,MUTED,false).apply{setPadding(0,dp(4),0,0)})
        })

        if(analytics.platforms.isNotEmpty()) {
            root.addView(section("PLATFORM COMPARISON","Swipe horizontally · incomplete net rows are excluded"))
            val strip=LinearLayout(this).apply{orientation=LinearLayout.HORIZONTAL}
            analytics.platforms.forEach { platform ->
                strip.addView(card().apply {
                    layoutParams=LinearLayout.LayoutParams(dp(238),-2).apply{marginEnd=dp(8)}
                    addView(label(platform.platform.uppercase()+"  ·  "+platform.tripCount+" TRIPS",10f,MINT,true))
                    addView(label("Gross  "+money(platform.grossPln),10f,WHITE,false).apply{setPadding(0,dp(7),0,dp(2))})
                    addView(label("Fees  "+money(platform.feesPln)+"  ·  bonuses  "+money(platform.bonusesPln),9f,MUTED,false))
                    addView(label("Known net  "+money(platform.knownNetBeforeVehiclePln),10f,WHITE,true).apply{setPadding(0,dp(7),0,dp(2))})
                    addView(label("After vehicle  "+money(platform.estimatedNetAfterVehiclePln),10f,MINT,true))
                    addView(label("${platform.completeNetTrips}/${platform.tripCount} complete net  ·  ${platform.tripsWithDistance}/${platform.tripCount} with distance",9f,AMBER,false).apply{setPadding(0,dp(6),0,0)})
                })
            }
            root.addView(HorizontalScrollView(this).apply{isHorizontalScrollBarEnabled=false;addView(strip)})
        }

        if(analytics.hours.isNotEmpty()) {
            root.addView(section("START-TIME SIGNAL","Recorded trip start hour, not hourly wage · swipe for more"))
            val strip=LinearLayout(this).apply{orientation=LinearLayout.HORIZONTAL}
            analytics.hours.take(12).forEach { hour ->
                strip.addView(card().apply {
                    layoutParams=LinearLayout.LayoutParams(dp(132),dp(94)).apply{marginEnd=dp(7)}
                    addView(label(String.format(Locale.US,"%02d:00",hour.hour),14f,WHITE,true))
                    addView(label("${hour.trips} trips",9f,MUTED,false).apply{setPadding(0,dp(4),0,dp(5))})
                    addView(label(money(hour.grossPln),10f,MINT,true))
                    addView(label("net "+money(hour.completeNetPln),9f,MUTED,false).apply{setPadding(0,dp(3),0,0)})
                })
            }
            root.addView(HorizontalScrollView(this).apply{isHorizontalScrollBarEnabled=false;addView(strip)})
        }

        if(analytics.dataWarnings.isNotEmpty()) {
            root.addView(card().apply {
                addView(label("DATA GAPS · READ BEFORE COMPARING",10f,AMBER,true))
                analytics.dataWarnings.forEach { warning -> addView(label("• "+warning,9f,MUTED,false).apply{setPadding(0,dp(5),0,0)}) }
            })
        }

        // Project legacy source stores read-only into the durable Provider Bridge ledger.
        // This source timeline is not an authoritative cross-source earnings reconciliation.
        root.addView(section("UNIFIED DRIVER ACTIVITY","Offers, notifications and imported history · provenance and missing fields stay visible"))
        val activityProjector = LegacyProviderActivityProjector(commands, mirror)
        val unifiedActivity = activityProjector.project(100)
        if (activityProjector.lastReadFailures > 0) root.addView(card().apply {
            addView(label("Some stored activity entries could not be decoded.", 11f, AMBER, true))
            addView(label("They were left untouched in local storage. Original Mirror records and raw evidence are preserved.", 10f, MUTED, false))
        })
        if (unifiedActivity.isEmpty()) {
            root.addView(card().apply {
                addView(label("No provider activity yet.", 13f, WHITE, true))
                addView(label("Enable a permitted source, review a captured offer, or import historical data. No demo records are inserted.", 10f, MUTED, false))
            })
        }
        unifiedActivity.forEach { event ->
            val providerName = when (event.provider) {
                ProviderId.UBER -> "UBER"
                ProviderId.BOLT -> "BOLT"
                ProviderId.OTHER -> "OTHER"
            }
            val detail = when (val payload = event.payload) {
                is ProviderEventPayload.Offer -> listOfNotNull(
                    payload.pickup?.takeIf { it.isNotBlank() },
                    payload.destination?.takeIf { it.isNotBlank() },
                    payload.fare?.let { "Fare ${money(it.amount)} ${it.currency}" },
                    payload.bonus?.let { "Bonus ${money(it.amount)} ${it.currency}" },
                    payload.tripDistanceKm?.let { "${it} km" }
                ).joinToString(" · ").ifBlank { "Offer details incomplete" }
                is ProviderEventPayload.Trip -> listOfNotNull(
                    payload.pickup, payload.destination,
                    payload.distanceKm?.let { "${it} km" },
                    payload.gross?.let { "Gross ${money(it.amount)} ${it.currency}" },
                    payload.fees?.let { "Fees ${money(it.amount)} ${it.currency}" },
                    payload.bonus?.let { "Bonus ${money(it.amount)} ${it.currency}" }
                ).joinToString(" · ").ifBlank { "Trip details incomplete" }
                is ProviderEventPayload.Earnings -> "${payload.category ?: "Earnings"} · ${money(payload.amount.amount)} ${payload.amount.currency}"
                is ProviderEventPayload.Observation -> listOfNotNull(payload.title, payload.detail).joinToString(" · ")
            }
            val missing = event.completeness.missingFields
            val occurred = event.occurredAtEpochMs?.let { dateTime(it) } ?: "Event time not supplied"
            val received = dateTime(event.receivedAtEpochMs)
            val freshness = if (event.expiresAtEpochMs != null && event.expiresAtEpochMs < System.currentTimeMillis()) "EXPIRED" else "RECEIVED"
            root.addView(card().apply {
                addView(label(providerName + " · " + event.type.name.replace('_', ' '), 10f, MINT, true))
                addView(label(occurred + " · " + freshness + " · received " + received + " · " +
                    event.sourceMethod.name.replace('_', ' ') + " · " +
                    event.completeness.presentFields.size + "/" + event.completeness.expectedFields.size + " fields",
                    9f, MUTED, false).apply { setPadding(0, dp(4), 0, dp(5)) })
                addView(label(detail.take(240), 11f, WHITE, false))
                if (missing.isNotEmpty()) addView(label("NOT PROVIDED: " + missing.joinToString(), 9f, AMBER, false)
                    .apply { setPadding(0, dp(5), 0, 0) })
            })
        }

        root.addView(section("RECENT CONFIRMED ACTIVITY","Source evidence remains attached to each saved record"))
        val recent=mirror.recent(30)
        if(recent.isEmpty()) root.addView(label("No confirmed trips or offers yet.",11f,MUTED,false).apply{setPadding(dp(4),dp(4),0,dp(12))})
        recent.forEach { record ->
            val row=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setPadding(dp(4),dp(10),dp(4),dp(10))}
            val title=LinearLayout(this).apply{orientation=LinearLayout.HORIZONTAL;gravity=Gravity.CENTER_VERTICAL}
            title.addView(label(record.platform.uppercase()+"  ·  "+record.type.uppercase(),10f,MINT,true))
            title.addView(View(this@MainActivity),LinearLayout.LayoutParams(0,1,1f))
            title.addView(label(record.occurredAt?: "Date unknown",9f,MUTED,false))
            row.addView(title)
            row.addView(label((record.pickup?: "Pickup unknown")+"  →  "+(record.dropoff?: "Destination unknown"),11f,WHITE,true).apply{setPadding(0,dp(4),0,dp(3))})
            row.addView(label("Gross "+money(record.gross)+"  ·  fees "+money(record.fees)+"  ·  bonus "+money(record.bonus),9f,MUTED,false))
            root.addView(row)
            root.addView(divider())
        }

        val history=mirror.importHistory()
        root.addView(section("LEGACY IMPORT HISTORY","Optional historical evidence · never required for normal use"))
        if(history.isEmpty()) root.addView(label("No legacy imports.",9f,MUTED,false).apply{setPadding(dp(4),0,0,dp(8))})
        else history.take(8).forEach { entry -> root.addView(label("• "+entry,9f,MUTED,false).apply{setPadding(dp(4),dp(3),0,dp(3))}) }
        return root
    }

    private fun reviewNativeObservation(observation: NativeDriverObservation) {
        if(observation.captureScope!="PACKAGE_SCOPED") {
            AlertDialog.Builder(this)
                .setTitle("Unverified legacy capture")
                .setMessage("This record came from full-display capture. BusyBee cannot prove which app produced it, so it cannot be accepted as trip or earnings evidence. Delete it from Work if it is not needed.")
                .setPositiveButton("OK",null)
                .show()
            return
        }
        val form=LinearLayout(this).apply {
            orientation=LinearLayout.VERTICAL
            setPadding(dp(18),0,dp(18),0)
        }
        val types=arrayOf("Choose type…","observation","offer","trip","ride","completed_trip","payout","adjustment")
        val type=Spinner(this).apply {
            adapter=ArrayAdapter(this@MainActivity,android.R.layout.simple_spinner_dropdown_item,types)
            setSelection(0)
        }
        val amount=field("Amount / gross (confirm or correct)",observation.detectedAmount?.toString().orEmpty())
        val fees=field("Platform fees (blank = unknown)","")
        val bonus=field("Bonus (blank = unknown)","")
        val pickup=field("Pickup / start address (optional)",observation.pickup.orEmpty())
        val dropoff=field("Drop-off / destination (optional)",observation.dropoff.orEmpty())
        val distance=field("Trip distance km",observation.distanceKm?.toString().orEmpty())
        val duration=field("Trip duration minutes",observation.durationMinutes?.toString().orEmpty())
        val currency=field("Currency code (3 letters; leave blank if unknown)","")
        val sourceLabel=if(observation.sourceType=="ACCESSIBILITY_UI")"LIVE ANDROID UI OBSERVATION" else "MANUAL ANDROID SCREEN OCR"
        form.addView(label("SOURCE · "+sourceLabel,9f,MINT,true).apply{setPadding(0,0,0,dp(3))})
        form.addView(label("PARSER CONFIDENCE · "+String.format(Locale.US,"%.0f%%",observation.parseConfidence*100)+" · rule-based signal; verify every value",8f,AMBER,false).apply{setPadding(0,0,0,dp(5))})
        form.addView(label("RECORD TYPE",10f,MUTED,true))
        form.addView(type)
        listOf(amount,fees,bonus,pickup,dropoff,distance,duration,currency).forEach { form.addView(it) }
        form.addView(label("Original on-device evidence",10f,MINT,true).apply { setPadding(0,dp(7),0,dp(4)) })
        form.addView(label(observation.visibleText,10f,MUTED,false).apply { maxLines=8 })
        val scroll=ScrollView(this).apply { addView(form) }
        val dialog=AlertDialog.Builder(this)
            .setTitle("Review ${observation.platform} data")
            .setView(scroll)
            .setNegativeButton("Cancel",null)
            .setPositiveButton("Confirm & save",null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                fun parsed(edit:EditText, fieldName:String):Double? {
                    val raw=edit.text.toString().trim()
                    if(raw.isBlank()) return null
                    val value=DriverCsv.number(raw)
                    require(value!=null && value>=0.0) { "$fieldName must be a valid non-negative number" }
                    return value
                }
                try {
                    require(type.selectedItemPosition > 0) { "Choose what this evidence represents, or cancel and leave it in Needs review." }
                    val selectedType=type.selectedItem.toString()
                    val reviewedGross=parsed(amount,"Amount")
                    val reviewedFees=parsed(fees,"Fees")
                    val reviewedBonus=parsed(bonus,"Bonus")
                    val reviewedCurrency=currency.text.toString().trim().uppercase(Locale.ROOT)
                    require(reviewedCurrency.isBlank() || isIso4217CurrencyCode(reviewedCurrency)) {
                        "Currency must be a valid ISO-4217 code."
                    }
                    require(selectedType == "observation" || listOf(reviewedGross,reviewedFees,reviewedBonus).all { it == null } || reviewedCurrency.isNotBlank()) {
                        "Enter the currency for the financial values, or clear those values if the currency is unknown."
                    }
                    mirror.saveReviewedNativeObservation(
                        platform=observation.platform,
                        recordType=selectedType,
                        capturedAt=observation.capturedAt,
                        visibleText=observation.visibleText,
                        gross=reviewedGross,
                        fees=reviewedFees,
                        bonus=reviewedBonus,
                        distanceKm=parsed(distance,"Distance"),
                        durationMinutes=parsed(duration,"Duration"),
                        currency=reviewedCurrency,
                        pickup=pickup.text.toString(),
                        dropoff=dropoff.text.toString(),
                        sourceName=if(observation.sourceType=="ACCESSIBILITY_UI")"Android live UI listener" else "Android screen capture",
                        parseConfidence=observation.parseConfidence
                    )
                    DriverAppCaptureStore(this).delete(observation.id)
                    Toast.makeText(this,"Driver-reviewed record saved with original screen evidence.",Toast.LENGTH_LONG).show()
                    dialog.dismiss()
                    showTab("WORK")
                } catch(error:Exception) {
                    // Keep the dialog and all edits open so the driver can correct this field.
                    Toast.makeText(this,error.message ?: "Record could not be saved",Toast.LENGTH_LONG).show()
                }
            }
        }
        dialog.show()
    }

    private fun openWhatsAppGroup(group: WhatsAppGroupWatch) {
        if(!group.trackingEnabled) {
            AlertDialog.Builder(this)
                .setTitle(group.title)
                .setMessage("Tracking is off. Enable this group first. BusyBee stores no message previews for groups that are off.")
                .setPositiveButton("OK",null)
                .show()
            return
        }
        val messages=commands.whatsappGroupMessages(group.id,80)
        val content=LinearLayout(this).apply {
            orientation=LinearLayout.VERTICAL
            setPadding(dp(18),dp(8),dp(18),dp(8))
        }
        if(messages.isEmpty()) content.addView(label("No message previews have been exposed by Android notifications for this group yet.",11f,MUTED,false))
        messages.asReversed().forEach { message ->
            content.addView(label(message.sender+" · "+dateTime(message.messageAt),9f,MINT,true))
            content.addView(label(message.body,11f,WHITE,false).apply { setPadding(0,dp(3),0,dp(9)) })
            content.addView(divider())
        }
        AlertDialog.Builder(this)
            .setTitle(group.title)
            .setView(ScrollView(this).apply { addView(content) })
            .setPositiveButton("Close",null)
            .setNeutralButton("Stop tracking") { _,_ ->
                commands.setWhatsAppGroupTracking(group.id,false)
                showTab("DRIVER HUB")
            }
            .setNegativeButton("Delete group data") { _,_ ->
                AlertDialog.Builder(this)
                    .setTitle("Delete group data?")
                    .setMessage("This removes saved message previews and the group's tracking choice from this device.")
                    .setNegativeButton("Cancel",null)
                    .setPositiveButton("Delete") { _,_ ->
                        commands.deleteWhatsAppGroup(group.id)
                        showTab("DRIVER HUB")
                    }.show()
            }
            .show()
    }

    private fun captureTimestampLabel(epochMillis:Long?):String =
        epochMillis?.takeIf { it>0L }?.let {
            String.format(Locale.getDefault(),"%1\$tF %1\$tR",it)
        } ?: "never"

    private fun captureOutcomeLabel(value:String):String=when(value) {
        "event_received" -> "event received"
        "throttled" -> "event throttled"
        "no_active_window" -> "no active window"
        "wrong_active_package" -> "active app changed"
        "no_readable_text" -> "no readable text"
        "text_read" -> "text read, not saved yet"
        "duplicate" -> "unchanged screen"
        "database_error" -> "database write failed"
        "saved" -> "saved"
        else -> "waiting for app event"
    }

    private fun captureStatusLine(platform:String,packageName:String):String {
        val health=DriverCaptureHealth.snapshot(this,packageName)
        val detail=if(health.savedScreens>0) {
            "${health.savedScreens} saved · last ${captureTimestampLabel(health.lastSavedAt)} · ${captureOutcomeLabel(health.lastOutcome)}"
        } else if(health.accessibilityEvents>0) {
            "${health.accessibilityEvents} UI events · last ${captureTimestampLabel(health.lastEventAt)} · ${captureOutcomeLabel(health.lastOutcome)}"
        } else {
            "no accessibility events received yet"
        }
        return "$platform · $detail"
    }

    private fun buildCaptureSettingsCard():View {
        val captureStore=DriverAppCaptureStore(this)
        val waiting=runCatching { captureStore.recent(200).size }.getOrDefault(0)
        captureStore.close()
        val liveEnabled=isDriverAppLiveListenerEnabled()
        val notificationsEnabled=notificationAccessEnabled()
        return card().apply {
            addView(label("LIVE DRIVER-APP CAPTURE",10f,MINT,true))
            addView(label(
                if(liveEnabled) "Android's read-only screen listener is enabled"
                else "Android's screen listener is not enabled",
                15f,WHITE,true
            ).apply { setPadding(0,dp(6),0,dp(3)) })
            addView(label(
                "Uber and Bolt are read separately. Ordinary home/online screens are stored as unclassified evidence; no screenshot or ride action is taken.",
                10f,MUTED,false
            ).apply { setPadding(0,dp(3),0,dp(8)) })
            fun appCaptureRow(platform:String,packageName:String):View {
                val uiEnabled=ConnectedAppStore.isAccessibilityCaptureEnabled(this@MainActivity,packageName)
                return LinearLayout(this@MainActivity).apply {
                    orientation=LinearLayout.HORIZONTAL
                    gravity=Gravity.CENTER_VERTICAL
                    setPadding(0,dp(4),0,dp(4))
                    addView(label(captureStatusLine(platform.uppercase(Locale.ROOT),packageName),9.5f,WHITE,true),
                        LinearLayout.LayoutParams(0,-2,1f))
                    addView(action(if(uiEnabled) "PAUSE UI" else "ENABLE UI",uiEnabled) {
                        toggleDriverAppUi(platform)
                    },LinearLayout.LayoutParams(dp(94),dp(36)).apply { marginStart=dp(7) })
                }
            }
            addView(appCaptureRow("Uber","com.ubercab.driver"))
            addView(appCaptureRow("Bolt","ee.mtakso.driver"))
            addView(label("$waiting screen observations stored on this device · notifications ${if(notificationsEnabled)"connected" else "not connected"}",9f,MUTED,false)
                .apply { setPadding(0,dp(1),0,dp(9)) })
            addView(action(if(liveEnabled) "MANAGE ANDROID SCREEN READING" else "ENABLE ANDROID SCREEN READING",true) {
                openLiveListenerSettings()
            },LinearLayout.LayoutParams(-1,dp(46)))
            addView(action(if(notificationsEnabled) "NOTIFICATION ACCESS SETTINGS" else "CONNECT NOTIFICATION ACCESS",false) {
                startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
            }.apply { setPadding(0,dp(7),0,dp(7)) })
            val actions=LinearLayout(this@MainActivity).apply { orientation=LinearLayout.HORIZONTAL }
            actions.addView(action("OPEN UBER DRIVER",false) {
                launchDriverScreenCapture("Uber")
            },LinearLayout.LayoutParams(0,dp(42),1f))
            actions.addView(action("OPEN BOLT DRIVER",false) {
                launchDriverScreenCapture("Bolt")
            },LinearLayout.LayoutParams(0,dp(42),1f).apply { marginStart=dp(7) })
            addView(actions.apply { setPadding(0,dp(5),0,dp(4)) })
            addView(action("OPEN CAPTURE INBOX",false) { showTab("WORK") }.apply {
                setPadding(0,dp(7),0,dp(2))
            })
        }
    }

    private fun buildDriverHubScreen():View{
        val root=columnScroll()
        root.addView(section("YOU","Your vehicle, setup, documents and driver essentials."))
        root.addView(buildCaptureSettingsCard())
        root.addView(buildVehicleCard())

        val quick=LinearLayout(this).apply{orientation=LinearLayout.HORIZONTAL}
        quick.addView(action("REMINDER / PAYMENT",true){itemDialog()},LinearLayout.LayoutParams(0,dp(42),1f))
        quick.addView(action("ADD DOCUMENT",false){documentPicker.launch(arrayOf("*/*"))},LinearLayout.LayoutParams(0,dp(42),1f).apply{marginStart=dp(7)})
        root.addView(quick.apply{setPadding(0,dp(5),0,dp(12))})

        root.addView(section("YOUR ADMIN LIST","Tap an item to mark it completed; linked documents stay on this device."))
        val items=commands.items()
        if(items.isEmpty()) root.addView(label("No reminders yet. Add an insurance renewal, payment, document expiry, maintenance or expense.",10f,MUTED,false).apply{setPadding(dp(4),dp(4),0,dp(12))})
        items.filter{!it.done}.forEach { item ->
            val row=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setPadding(dp(4),dp(10),dp(4),dp(10))}
            val title=LinearLayout(this).apply{orientation=LinearLayout.HORIZONTAL;gravity=Gravity.CENTER_VERTICAL}
            title.addView(label(item.title,12f,WHITE,true),LinearLayout.LayoutParams(0,-2,1f))
            title.addView(label(item.dueAt?.let{date(it)}?:"NO DUE DATE",9f,if(item.dueAt!=null&&item.dueAt<System.currentTimeMillis())AMBER else MUTED,true))
            row.addView(title)
            row.addView(label(item.kind.uppercase()+"  ·  "+(item.recurrence?: "one-time")+(item.amount?.let{"  ·  "+money(it)}?:""),9f,MINT,true).apply{setPadding(0,dp(3),0,dp(3))})
            row.addView(label(item.details.ifBlank{"No additional details"},9f,MUTED,false))
            val actions=LinearLayout(this).apply{orientation=LinearLayout.HORIZONTAL}
            actions.addView(action("MARK DONE",true){commands.completeItem(item.id,true);showTab("DRIVER HUB")},LinearLayout.LayoutParams(0,dp(36),1f))
            if(item.uri!=null) actions.addView(action("OPEN FILE",false){openUri(Uri.parse(item.uri))},LinearLayout.LayoutParams(dp(100),dp(36)).apply{marginStart=dp(7)})
            row.addView(actions.apply{setPadding(0,dp(8),0,0)})
            root.addView(row);root.addView(divider())
        }

        val completed=items.filter{it.done}
        root.addView(section("COMPLETED HISTORY",completed.size.toString()+" paid, renewed or serviced items"))
        if(completed.isEmpty()) root.addView(label("Completed items will appear here.",9f,MUTED,false).apply{setPadding(dp(4),0,0,dp(8))})
        completed.take(20).forEach { item ->
            val row=LinearLayout(this).apply{orientation=LinearLayout.HORIZONTAL;gravity=Gravity.CENTER_VERTICAL;setPadding(dp(4),dp(7),dp(4),dp(7))}
            val info=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL}
            info.addView(label(item.title,10f,WHITE,true))
            info.addView(label(item.kind.uppercase()+"  ·  "+(item.completedAt?.let{dateTime(it)}?:"Completed")+"  ·  "+(item.amount?.let{money(it)}?:"amount not recorded"),8f,MUTED,false).apply{setPadding(0,dp(3),0,0)})
            row.addView(info,LinearLayout.LayoutParams(0,-2,1f))
            row.addView(action("REOPEN",false){commands.completeItem(item.id,false);showTab("DRIVER HUB")},LinearLayout.LayoutParams(dp(78),dp(34)))
            root.addView(row);root.addView(divider())
        }

        root.addView(section("WHATSAPP GROUP WATCH","Discover notification-visible groups, then choose which ones BusyBee may track."))
        val groupCard=card()
        groupCard.addView(label("PRIVATE BY DEFAULT",9f,MINT,true))
        groupCard.addView(label("Android exposes only notification content. BusyBee cannot read WhatsApp's private database or recover full chat history. No message body is stored while a group is off.",9f,MUTED,false).apply{setPadding(0,dp(4),0,dp(8))})
        groupCard.addView(action(if(notificationAccessEnabled())"NOTIFICATION ACCESS ENABLED" else "ENABLE ANDROID NOTIFICATION ACCESS",false){
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        },LinearLayout.LayoutParams(-1,dp(38)))
        val groups=commands.whatsappGroups()
        if(groups.isEmpty()) groupCard.addView(label("No groups discovered. Open WhatsApp and receive a group message notification; only groups exposed by Android can appear here.",9f,MUTED,false).apply{setPadding(0,dp(8),0,0)})
        groups.forEach { group ->
            val row=LinearLayout(this).apply{orientation=LinearLayout.HORIZONTAL;gravity=Gravity.CENTER_VERTICAL;setPadding(0,dp(9),0,dp(9))}
            val info=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL}
            info.addView(label(group.title,10f,WHITE,true))
            info.addView(label((if(group.trackingEnabled)"TRACKING ON" else "DISCOVERED · OFF")+"  ·  "+group.capturedMessages+" saved",8f,if(group.trackingEnabled)MINT else MUTED,true).apply{setPadding(0,dp(3),0,0)})
            row.addView(info,LinearLayout.LayoutParams(0,-2,1f))
            row.addView(action(if(group.trackingEnabled)"PAUSE" else "TRACK",group.trackingEnabled){
                commands.setWhatsAppGroupTracking(group.id,!group.trackingEnabled);showTab("DRIVER HUB")
            },LinearLayout.LayoutParams(dp(76),dp(34)))
            row.addView(action("VIEW",false){openWhatsAppGroup(group)},LinearLayout.LayoutParams(dp(62),dp(34)).apply{marginStart=dp(5)})
            groupCard.addView(row);groupCard.addView(divider())
        }
        root.addView(groupCard)

        root.addView(section("TRUSTED SERVICES","Mechanics, tyre shops, insurers, car washes and fleet contacts."))
        val services=commands.items("Service")
        root.addView(action("SAVE SERVICE / CONTACT",false){itemDialog("Service")}.apply{setPadding(0,dp(9),0,dp(9))})
        if(services.isEmpty()) root.addView(label("No service contacts saved.",9f,MUTED,false).apply{setPadding(dp(4),0,0,dp(8))})
        services.forEach { service ->
            root.addView(label(service.title+"  ·  "+service.details,10f,WHITE,false).apply{setPadding(dp(4),dp(8),0,dp(8))})
            root.addView(divider())
        }
        return root
    }

    private fun buildVehicleCard():View {
        val profile=commands.vehicleProfile()
        val box=card()
        box.addView(label("MY VEHICLE",11f,MINT,true))
        vehicleProfileSummary=label(
            if(profile.totalCostPerKm==null) "Choose your vehicle and add real consumption and energy costs. Offer Desk currently uses its generic 0.85 PLN/km fallback until your vehicle cost is configured."
            else profile.summary(),
            11f,WHITE,false
        ).apply { setPadding(0,dp(6),0,dp(8)) }
        box.addView(vehicleProfileSummary)
        box.addView(action(if(profile.totalCostPerKm==null)"SELECT VEHICLE & COSTS" else "EDIT VEHICLE PROFILE",true){vehicleDialog()})
        return box
    }

    private fun vehicleDialog() {
        val existing=commands.vehicleProfile()
        val form=LinearLayout(this).apply {
            orientation=LinearLayout.VERTICAL
            setPadding(dp(18),0,dp(18),0)
        }
        val name=field("Vehicle name / model (optional)",existing.name)
        val category=Spinner(this)
        category.adapter=ArrayAdapter(this,android.R.layout.simple_spinner_dropdown_item,VehicleProfile.CATEGORIES)
        category.setSelection(VehicleProfile.CATEGORIES.indexOf(existing.category).coerceAtLeast(0))
        val fuel=Spinner(this)
        fuel.adapter=ArrayAdapter(this,android.R.layout.simple_spinner_dropdown_item,VehicleProfile.FUEL_TYPES)
        fuel.setSelection(VehicleProfile.FUEL_TYPES.indexOf(existing.fuelType).coerceAtLeast(0))
        val consumption=field(if(existing.fuelType=="Electric")"Consumption (kWh / 100 km)" else "Consumption (L / 100 km)",existing.consumptionPer100Km?.toString().orEmpty())
        val energyPrice=field(if(existing.fuelType=="Electric")"Energy price (PLN / kWh)" else "Fuel price (PLN / litre)",existing.energyPricePln?.toString().orEmpty())
        val maintenance=field("Maintenance / tyres / other (PLN per km)",existing.maintenanceCostPerKm.toString())
        listOf(name,category,fuel,consumption,energyPrice,maintenance).forEach { view -> form.addView(view) }
        fuel.onItemSelectedListener=object:android.widget.AdapterView.OnItemSelectedListener {
            override fun onNothingSelected(parent:android.widget.AdapterView<*>?) {}
            override fun onItemSelected(parent:android.widget.AdapterView<*>?,view:View?,position:Int,id:Long) {
                val electric=VehicleProfile.FUEL_TYPES[position]=="Electric"
                consumption.hint=if(electric)"Consumption (kWh / 100 km)" else "Consumption (L / 100 km)"
                energyPrice.hint=if(electric)"Energy price (PLN / kWh)" else "Fuel price (PLN / litre)"
            }
        }
        form.addView(label("Routing currently uses a standard passenger-car road profile. Vehicle height, weight and access restrictions are not yet enforced.",10f,MUTED,false))
        AlertDialog.Builder(this)
            .setTitle("Vehicle profile")
            .setView(form)
            .setNegativeButton("Cancel",null)
            .setPositiveButton("Save vehicle") { _,_ ->
                val consumptionValue=consumption.text.toString().replace(',','.').trim().takeIf { it.isNotBlank() }?.toDoubleOrNull()
                val energyValue=energyPrice.text.toString().replace(',','.').trim().takeIf { it.isNotBlank() }?.toDoubleOrNull()
                val maintenanceValue=maintenance.text.toString().replace(',','.').trim().toDoubleOrNull()
                if((consumption.text.isNotBlank() && (consumptionValue==null || consumptionValue<=0.0)) ||
                    (energyPrice.text.isNotBlank() && (energyValue==null || energyValue<=0.0)) ||
                    ((consumptionValue==null)!=(energyValue==null)) ||
                    maintenanceValue==null || maintenanceValue<0.0) {
                    Toast.makeText(this,"Enter valid consumption and energy price together; maintenance must be zero or more.",Toast.LENGTH_LONG).show()
                    return@setPositiveButton
                }
                val profile=VehicleProfile(
                    name=name.text.toString(),
                    category=category.selectedItem.toString(),
                    fuelType=fuel.selectedItem.toString(),
                    consumptionPer100Km=consumptionValue,
                    energyPricePln=energyValue,
                    maintenanceCostPerKm=maintenanceValue
                )
                commands.saveVehicleProfile(profile)
                vehicleCategory=profile.category
                vehicleIconCache.clear()
                lastVehicleIconKey=null
                lastLocation?.let(::updateDriverLocation)
                Toast.makeText(this,if(profile.totalCostPerKm==null)"Vehicle saved. Add consumption and price to calculate cost/km." else "Vehicle saved · ${String.format(Locale.US,"%.3f",profile.totalCostPerKm)} PLN/km used for offer ranking.",Toast.LENGTH_LONG).show()
                showTab("DRIVER HUB")
            }
            .show()
    }

    private fun itemDialog(defaultKind:String="Insurance / payment / document / expense"){
        val box=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setPadding(dp(18),0,dp(18),0)}
        val kind=field("Type",defaultKind);val title=field("Title","");val details=field("Details / provider / policy","")
        val due=field("Due date (YYYY-MM-DD, optional)","");val amount=field("Amount (PLN, optional)","")
        val recurrence=field("Repeat: none / weekly / monthly / yearly","none")
        listOf(kind,title,details,due,amount,recurrence).forEach{box.addView(it)}
        AlertDialog.Builder(this).setTitle("Save driver item").setView(box).setNegativeButton("Cancel",null).setPositiveButton("Save"){_,_->
            val dueAt=due.text.toString().trim().takeIf{it.isNotBlank()}?.let{parseDate(it)}
            if(due.text.isNotBlank()&&dueAt==null){Toast.makeText(this,"Use YYYY-MM-DD for due date",Toast.LENGTH_LONG).show();return@setPositiveButton}
            val cadence=recurrence.text.toString().trim().lowercase().takeIf{it in setOf("weekly","monthly","yearly")}
            if(cadence!=null&&dueAt==null){Toast.makeText(this,"A recurring item needs a due date.",Toast.LENGTH_LONG).show();return@setPositiveButton}
            commands.addItem(kind.text.toString().ifBlank{"Reminder"},title.text.toString().ifBlank{"Untitled"},details.text.toString(),dueAt,amount.text.toString().replace(',','.').toDoubleOrNull(),recurrence=cadence)
            showTab("DRIVER HUB")
        }.show()
    }

    private fun importDocument(uri:Uri){
        try{
            contentResolver.takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION)
            val name=contentResolver.query(uri,null,null,null,null)?.use{c->val i=c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME);if(c.moveToFirst()&&i>=0)c.getString(i)else"Driver document"}?:"Driver document"
            commands.addItem("Document",name,"Private document reference stored on device",null,null,uri.toString());showTab("DRIVER HUB")
        }catch(e:Exception){Toast.makeText(this,"Could not save document: "+e.message,Toast.LENGTH_LONG).show()}
    }

    private fun buildSourcesScreen():View{
        val root=columnScroll()
        val locationGranted =
            ContextCompat.checkSelfPermission(this,Manifest.permission.ACCESS_FINE_LOCATION)==PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(this,Manifest.permission.ACCESS_COARSE_LOCATION)==PackageManager.PERMISSION_GRANTED
        val watchedGroupCount=commands.whatsappGroups().count{it.trackingEnabled}
        root.addView(section("LIVE INTELLIGENCE","Real data sources, their permission state and what BusyBee can actually read."))
        root.addView(section("INSTALLED APPS","Choose exactly which apps may contribute notification signals. Installed does not mean connected."))
        root.addView(buildInstalledAppsManagerCard())
        root.addView(section("RIDE APP DATA COVERAGE","Provider activity remains partial unless a documented API or verified adapter says otherwise."))
        val providerCard = card()
        providerCard.addView(label("UBER DRIVER · BOLT DRIVER", 11f, MINT, true))
        val capturedNotices = commands.notices(500)
        val importedRecords = mirror.recent(500)
        listOf(ProviderId.UBER to "Uber Driver", ProviderId.BOLT to "Bolt Driver").forEach { pair ->
            val provider = pair.first
            val name = pair.second
            val noticeCount = capturedNotices.count { it.platform.contains(name.substringBefore(' '), true) }
            val recordCount = importedRecords.count {
                if (provider == ProviderId.UBER) it.platform.contains("uber", true) else it.platform.contains("bolt", true)
            }
            providerCard.addView(label(name, 13f, WHITE, true).apply { setPadding(0, dp(9), 0, dp(2)) })
            providerCard.addView(label(
                (if (notificationAccessEnabled()) "NOTIFICATION PERMISSION ON · PARTIAL SIGNAL" else "NOTIFICATION PERMISSION OFF") +
                    " · " + noticeCount + " notices · " + recordCount + " reviewed/imported records",
                9f, if (notificationAccessEnabled()) MINT else AMBER, true
            ))
            providerCard.addView(label(
                "No verified provider API connection. Notifications, reviewed captures and imports are separate limited sources. Make ride decisions in the official app.",
                10f, MUTED, false
            ).apply { setPadding(0, dp(3), 0, dp(5)) })
        }
        providerCard.addView(action("MANAGE ANDROID NOTIFICATION ACCESS", false) {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }, LinearLayout.LayoutParams(-1, dp(38)).apply { topMargin = dp(7) })
        root.addView(providerCard)



        val active=card()
        active.addView(label("ACTIVE MAP & DEVICE SOURCES",10f,MINT,true))
        sourceRow(active,"Map · OpenFreeMap / OpenStreetMap","Vector road network, names, land use and building geometry · current ${daylightPhase.name.lowercase()} style","ACTIVE BASE MAP · ${daylightPhase.name}")
        sourceRow(active,"Mapped road observations · Overpass","On-demand OpenStreetMap construction and hazard observations around the map centre or sampled active-route points · OSM edit time shown when returned · not live traffic speed","ON-DEMAND · NOT TRAFFIC SPEED")
        sourceRow(active,"Weather · Open-Meteo","On-demand current weather context near the map centre · not a road-incident feed","ON-DEMAND · WEATHER ONLY")
        sourceRow(active,"Driver location · Android GPS","Location, speed and bearing used for the driver marker and foreground navigation",if(locationGranted)"PERMISSION GRANTED" else "PERMISSION REQUIRED")
        sourceRow(active,"Driver apps · read-only live listener","Uber Driver and Bolt Driver visible UI text-change events, filtered by package · explicit Android Accessibility opt-in",if(isDriverAppLiveListenerEnabled())"ENABLED BY YOU" else "AVAILABLE · USER OPT-IN")
        sourceRow(active,"Driver app · visual fallback","Legacy full-display MediaProjection path disabled because it could ingest unrelated app content; selected-app observer is the replacement","DISABLED · PRIVACY GUARD")
        sourceRow(active,"BusyBee driver alerts","Local notifications for newly detected offer, trip and earnings events",if(DriverAlertManager.notificationsAllowed(this))"ALLOWED" else "NOTIFICATION PERMISSION REQUIRED")
        sourceRow(active,"Ride-app notifications","Secondary signal from OS notifications; never the only driver-app integration",if(notificationAccessEnabled())"LISTENER PERMISSION ENABLED" else "OPTIONAL PERMISSION")
        sourceRow(active,"WhatsApp selected groups","${watchedGroupCount} group(s) currently enabled · notification content only · no private database access",if(watchedGroupCount>0)"USER SELECTED" else "NO GROUPS SELECTED")
        root.addView(active)

        val public=card()
        public.addView(label("PUBLIC ROAD DATA · NEXT CONNECTORS",10f,MINT,true))
        sourceRow(public,"GDDKiA / National Access Point","Polish road disruption events in DATEX II; account/client certificate registration and connector implementation required","PUBLIC DATA · AUTHENTICATION REQUIRED")
        sourceRow(public,"GDDKiA Geoportal · Road disruptions","Official visualisation service for GDDKiA road disruptions · layer/service still needs technical integration and attribution check","CANDIDATE · NOT CONNECTED")
        sourceRow(public,"Kraków MSIP / ZDMK","Municipal roadworks and restrictions · validate dataset freshness, geometry and service terms","OPEN DATA · CONNECTOR NOT BUILT")
        sourceRow(public,"ZTP Kraków / GTFS-RT","Transit disruption context · feed discovery and schema validation","NOT CONNECTED")
        sourceRow(public,"Air quality / severe weather","Official feed selection and quality validation","NOT CONNECTED")
        root.addView(public)

        val gated=card();gated.addView(label("COMMERCIAL / PARTNER CONNECTORS",10f,AMBER,true))
        listOf(
            Pair("TomTom Traffic / Incidents / Routing","Commercial credentials, Kraków coverage and display/storage rights"),
            Pair("HERE Traffic / Routing","Commercial credentials, incident coverage and entitlements"),
            Pair("Mapbox Traffic / Directions","Token, traffic coverage and product licence review"),
            Pair("Google Navigation SDK","Separate navigation SDK and usage-policy evaluation"),
            Pair("Waze for Cities","Partner programme access; no general public traffic API"),
            Pair("Uber Driver API","Approved driver-level access; no API connection is currently established"),
            Pair("Bolt Fleet API","Fleet-company integration; not a general individual-driver API"),
            Pair("Additional driver-app APIs","Provider-specific authorised read scopes and revocation path")
        ).forEach{sourceRow(gated,it.first,it.second,"NOT CONNECTED")}
        root.addView(gated)
        root.addView(card().apply{
            addView(label("DATA HONESTY",10f,MINT,true))
            addView(label("Map geometry is not traffic. Mapped roadworks are not a live closure feed. Weather is not a crash alert. Every future road event must carry its source, observed time, freshness, geometry, access terms and confidence. BusyBee never invents traffic flow or demand heatmaps.",9f,MUTED,false).apply{setPadding(0,dp(5),0,dp(8))})
            addView(action("REFRESH ROAD SOURCES",true){showTab("MAP");refreshRoadIntelligence()})
        })
        return root
    }
    private fun buildInstalledAppsManagerCard(): View {
        val box = card()
        val installed = ConnectedAppCatalog.installedLaunchableApps(this)
        box.addView(label("APP SOURCE CONTROLS", 10f, MINT, true))
        box.addView(label(
            "Only enabled apps can contribute notification content. Android notification access is still required. Uber/Bolt visible-screen reading has a separate per-app switch. Other screen-understanding adapters are not connected yet.",
            9f, MUTED, false
        ).apply { setPadding(0, dp(5), 0, dp(9)) })
        box.addView(action(
            if (notificationAccessEnabled()) "ANDROID NOTIFICATION ACCESS · ENABLED" else "GRANT ANDROID NOTIFICATION ACCESS",
            false
        ) {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }, LinearLayout.LayoutParams(-1, dp(38)))
        box.addView(action("Pause all apps", false) {
            installed.forEach { app ->
                ConnectedAppStore.setNotificationCaptureEnabled(this, app.packageName, false)
                if (ConnectedAppStore.supportsLiveTextObservation(app.packageName)) {
                    ConnectedAppStore.setAccessibilityCaptureEnabled(this, app.packageName, false)
                }
            }
            showTab("SOURCES")
        }, LinearLayout.LayoutParams(-1, dp(38)).apply { topMargin = dp(6) })

        val search = field("Find an installed app", "")
        box.addView(search, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        box.addView(list)
        fun render(query: String) {
            list.removeAllViews()
            val matches = installed.filter {
                query.isBlank() || it.label.contains(query, true) || it.packageName.contains(query, true)
            }
            if (matches.isEmpty()) {
                list.addView(label("No matching launchable apps were found.", 10f, MUTED, false))
                return
            }
            matches.forEach { app ->
                val packageName = app.packageName
                val notificationsOn = ConnectedAppStore.isNotificationCaptureEnabled(this, packageName)
                val hasUiAdapter = ConnectedAppStore.supportsLiveTextObservation(packageName)
                val uiOn = hasUiAdapter && ConnectedAppStore.isAccessibilityCaptureEnabled(this, packageName)
                val captureHealth = if(hasUiAdapter) DriverCaptureHealth.snapshot(this,packageName) else null
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(0, dp(9), 0, dp(9))
                }
                val appIcon = ImageView(this).apply {
                    scaleType = ImageView.ScaleType.FIT_CENTER
                    setImageDrawable(runCatching { packageManager.getApplicationIcon(packageName) }.getOrNull())
                    contentDescription = app.label
                }
                row.addView(appIcon, LinearLayout.LayoutParams(dp(38), dp(38)).apply { marginEnd = dp(10) })
                val details = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
                details.addView(label(app.label, 11f, WHITE, true))
                val subtitle = when {
                    hasUiAdapter -> "Notifications " + (if (notificationsOn) "on" else "off") +
                        " · visible UI " + (if (uiOn) "on" else "off")
                    ConnectedAppStore.supportsGroupScopedNotifications(packageName) ->
                        "Group discovery · message previews only for individually enabled groups"
                    packageName == "com.waze" || packageName == "com.google.android.apps.maps" ->
                        "Navigation Connect not connected · notification signals are optional"
                    else -> "Notification signals only · app-specific screen understanding not connected"
                }
                val captureSummary = captureHealth?.let { health ->
                    if(health.accessibilityEvents>0) " · ${health.savedScreens} saved · event ${captureTimestampLabel(health.lastEventAt)} · ${captureOutcomeLabel(health.lastOutcome)}"
                    else " · no screen event received yet"
                }.orEmpty()
                details.addView(label(subtitle + captureSummary, 8f, MUTED, false).apply {
                    setPadding(0, dp(3), 0, 0)
                    maxLines = 3
                })
                details.addView(label(packageName, 7f, MUTED, false).apply { setPadding(0, dp(2), 0, 0) })
                row.addView(details, LinearLayout.LayoutParams(0, -2, 1f))
                row.addView(action(if (notificationsOn) "PAUSE ALERTS" else "ENABLE ALERTS", notificationsOn) {
                    ConnectedAppStore.setNotificationCaptureEnabled(this, packageName, !notificationsOn)
                    showTab("SOURCES")
                }, LinearLayout.LayoutParams(dp(88), dp(36)).apply { marginStart = dp(5) })
                list.addView(row)
                if (!ConnectedAppStore.supportsGroupScopedNotifications(packageName)) {
                    list.addView(action("Clear saved data", false) {
                        AlertDialog.Builder(this@MainActivity)
                            .setTitle("Clear " + app.label + " data?")
                            .setMessage("Delete saved notification evidence and visible-UI observations attributed to " + app.label + "? This does not delete reviewed offers or your other driver records.")
                            .setNegativeButton("Cancel", null)
                            .setPositiveButton("Delete") { _, _ ->
                                val sourceLabel = when (packageName) {
                                    "com.waze" -> "Waze"
                                    "com.google.android.apps.maps" -> "Google Maps"
                                    else -> RidePlatformPackages.platformFor(packageName) ?: app.label
                                }
                                commands.deleteNoticesForPlatform(sourceLabel)
                                DriverAppCaptureStore(this@MainActivity).apply {
                                    deleteForPlatform(sourceLabel)
                                    close()
                                }
                                refreshMapNavigationAlert(true)
                                showTab("SOURCES")
                            }.show()
                    }, LinearLayout.LayoutParams(-1, dp(32)).apply {
                        leftMargin = dp(48)
                        bottomMargin = dp(4)
                    })
                }

                if (hasUiAdapter) {
                    val uiRow = LinearLayout(this).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                        setPadding(dp(48), 0, 0, dp(7))
                    }
                    val state = if (isDriverAppLiveListenerEnabled()) {
                        if (uiOn) "Live UI reading enabled for this app" else "Live UI reading paused for this app"
                    } else "Android Accessibility permission required"
                    uiRow.addView(label(state, 8f, if (uiOn && isDriverAppLiveListenerEnabled()) MINT else AMBER, false),
                        LinearLayout.LayoutParams(0, -2, 1f))
                    uiRow.addView(action(if (uiOn) "PAUSE LIVE UI" else "ENABLE LIVE UI", uiOn) {
                        ConnectedAppStore.setAccessibilityCaptureEnabled(this, packageName, !uiOn)
                        showTab("SOURCES")
                    }, LinearLayout.LayoutParams(dp(100), dp(36)))
                    list.addView(uiRow)
                } else if (ConnectedAppStore.supportsGroupScopedNotifications(packageName)) {
                    val groupPanel = LinearLayout(this).apply {
                        orientation = LinearLayout.VERTICAL
                        setPadding(dp(48), dp(3), 0, dp(9))
                    }
                    val groups = commands.whatsappGroups().filter { it.packageName == packageName }
                    groupPanel.addView(label("DISCOVERED GROUPS · " + groups.size, 9f, MINT, true))
                    groupPanel.addView(label(
                        if (notificationsOn) "Group discovery is enabled. Message previews are saved only for groups individually switched on."
                        else "Enable this WhatsApp source to discover notification-visible groups. Existing group data remains on this device.",
                        8f, MUTED, false
                    ).apply { setPadding(0, dp(3), 0, dp(6)) })
                    if (groups.isEmpty()) {
                        groupPanel.addView(label("No groups discovered yet. WhatsApp must expose a group notification to Android.", 8f, MUTED, false))
                    } else {
                        val groupActions = LinearLayout(this).apply {
                            orientation = LinearLayout.HORIZONTAL
                            gravity = Gravity.CENTER_VERTICAL
                        }
                        groupActions.addView(action("Pause all", false) {
                            groups.filter { it.trackingEnabled }.forEach { commands.setWhatsAppGroupTracking(it.id, false) }
                            showTab("SOURCES")
                        }, LinearLayout.LayoutParams(0, dp(34), 1f))
                        groupActions.addView(action("Clear data", false) {
                            AlertDialog.Builder(this@MainActivity)
                                .setTitle("Clear WhatsApp group data?")
                                .setMessage("Delete all discovered groups and saved message previews for this WhatsApp app? This cannot be undone.")
                                .setNegativeButton("Cancel", null)
                                .setPositiveButton("Delete") { _, _ ->
                                    groups.forEach { commands.deleteWhatsAppGroup(it.id) }
                                    showTab("SOURCES")
                                }.show()
                        }, LinearLayout.LayoutParams(0, dp(34), 1f).apply { marginStart = dp(6) })
                        groupPanel.addView(groupActions)
                        groups.forEach { group ->
                            val groupRow = LinearLayout(this).apply {
                                orientation = LinearLayout.HORIZONTAL
                                gravity = Gravity.CENTER_VERTICAL
                                setPadding(0, dp(6), 0, dp(6))
                            }
                            val groupInfo = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
                            groupInfo.addView(label(group.title, 9f, WHITE, true).apply { maxLines = 1 })
                            groupInfo.addView(label(
                                (if (group.trackingEnabled) "PREVIEWS ON" else "OFF") + " · " +
                                    group.capturedMessages + " saved · seen " + dateTime(group.lastSeenAt),
                                7f, if (group.trackingEnabled) MINT else MUTED, false
                            ).apply { setPadding(0, dp(2), 0, 0); maxLines = 1 })
                            groupRow.addView(groupInfo, LinearLayout.LayoutParams(0, -2, 1f))
                            groupRow.addView(action(if (group.trackingEnabled) "Pause" else "Track", group.trackingEnabled) {
                                commands.setWhatsAppGroupTracking(group.id, !group.trackingEnabled)
                                showTab("SOURCES")
                            }, LinearLayout.LayoutParams(dp(72), dp(32)))
                            groupRow.addView(action("View", false) {
                                openWhatsAppGroup(group)
                            }, LinearLayout.LayoutParams(dp(58), dp(32)).apply { marginStart = dp(4) })
                            groupPanel.addView(groupRow)
                        }
                    }
                    list.addView(groupPanel)
                }
                list.addView(divider())
            }
            list.addView(label(matches.size.toString() + " launchable app(s) visible to BusyBee · new app sources default off", 8f, MUTED, false)
                .apply { setPadding(0, dp(8), 0, 0) })
        }

        search.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(text: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(text: CharSequence?, start: Int, before: Int, count: Int) {
                render(text?.toString().orEmpty())
            }
            override fun afterTextChanged(editable: Editable?) = Unit
        })
        render("")
        return box
    }

    private fun sourceRow(parent:LinearLayout,name:String,detail:String,status:String){
        val row=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setPadding(0,dp(9),0,dp(9))}
        val healthy=status.startsWith("LIVE") || status.startsWith("ACTIVE") || status.startsWith("ENABLED") || status.startsWith("ALLOWED") || status.startsWith("PERMISSION GRANTED") || status=="USER SELECTED"
        row.addView(label(name,11f,WHITE,true))
        row.addView(label(detail,9f,MUTED,false).apply{setPadding(0,dp(3),0,dp(4))})
        row.addView(label(status,8f,if(healthy)MINT else AMBER,true))
        parent.addView(row);parent.addView(divider())
    }

    private fun isDriverAppLiveListenerEnabled():Boolean {
        val enabled=Settings.Secure.getString(contentResolver,Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty()
        val targetClass=DriverAppAccessibilityService::class.java.name
        return enabled.split(':').any { raw ->
            ComponentName.unflattenFromString(raw)?.className==targetClass
        }
    }

    private fun openLiveListenerSettings() {
        if(isDriverAppLiveListenerEnabled()) {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            return
        }
        AlertDialog.Builder(this)
            .setTitle("Enable BusyBee live driver-app listening?")
            .setMessage("BusyBee will read visible text and screen-change events only from Uber Driver and Bolt Driver. It may capture trip amounts, distance, duration, route/address text and earnings values shown on those screens. The text stays in BusyBee's local review inbox. BusyBee will not read other apps, record audio, take screenshots, tap buttons, accept or decline rides, or change anything inside Uber/Bolt. You can turn the Android service off at any time in Accessibility Settings. Some app screens may not expose readable text.")
            .setNegativeButton("Not now",null)
            .setPositiveButton("I understand · OPEN SETTINGS") { _,_ ->
                getSharedPreferences("busybee_privacy",MODE_PRIVATE)
                    .edit().putBoolean("driver_app_listener_disclosure_v1",true).apply()
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            }
            .show()
    }

    private fun requestBusyBeeAlerts() {
        if(Build.VERSION.SDK_INT>=33 &&
            ContextCompat.checkSelfPermission(this,Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this,arrayOf(Manifest.permission.POST_NOTIFICATIONS),NOTIFICATION_REQUEST)
            return
        }
        val manager=getSystemService(android.app.NotificationManager::class.java)
        if(!manager.areNotificationsEnabled()) {
            startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,packageName))
            return
        }
        DriverAlertManager.setAlertsEnabled(this,true)
        Toast.makeText(this,"BusyBee driver alerts are enabled.",Toast.LENGTH_SHORT).show()
        showTab("OFFERS")
    }

    private fun notificationAccessEnabled():Boolean=try{
        Settings.Secure.getString(contentResolver,"enabled_notification_listeners")?.contains(packageName)==true
    }catch(_:Exception){false}
    private fun openPlatform(platform:String){
        val pkg=when(platform.lowercase()) {
            "bolt" -> "ee.mtakso.driver"
            "uber" -> "com.ubercab.driver"
            else -> null
        }
        if(pkg==null) {
            Toast.makeText(this,"Open "+platform+" Driver manually. This platform has no verified app handoff yet.",Toast.LENGTH_LONG).show()
            return
        }
        val i=packageManager.getLaunchIntentForPackage(pkg)
        if(i!=null)startActivity(i) else Toast.makeText(this,platform+" Driver app is not installed.",Toast.LENGTH_LONG).show()
    }
    private fun openUri(uri:Uri){try{startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri,"*/*").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))}catch(_:Exception){Toast.makeText(this,"No app can open this document.",Toast.LENGTH_SHORT).show()}}

    private fun columnScroll(): ScrollView = ScrollableColumn(this).apply {
        isFillViewport = true
        setBackgroundColor(BG)
        contentLayout.setPadding(dp(14), dp(12), dp(14), dp(24))
    }
    private fun section(title:String,subtitle:String)=LinearLayout(this).apply{
        orientation=LinearLayout.VERTICAL
        setPadding(dp(2),dp(17),dp(2),dp(10))
        addView(label(title,13f,WHITE,true))
        addView(label(subtitle,11f,MUTED,false).apply{setPadding(0,dp(4),0,0)})
    }
    private fun card()=LinearLayout(this).apply{
        orientation=LinearLayout.VERTICAL
        setPadding(dp(16),dp(15),dp(16),dp(15))
        background=GradientDrawable().apply{
            setColor(CARD)
            cornerRadius=dp(17).toFloat()
            setStroke(dp(1),palette.stroke)
        }
        elevation=dp(2).toFloat()
        layoutParams=LinearLayout.LayoutParams(-1,-2).apply{bottomMargin=dp(11)}
    }
    private fun metric(title:String,value:String)=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setPadding(dp(9),dp(10),dp(7),dp(9));background=rounded(palette.secondary,12);addView(label(title,9f,MUTED,true));addView(label(value,12f,WHITE,true).apply{setPadding(0,dp(6),0,0)})}
    private fun label(value:String,size:Float,color:Int,bold:Boolean)=TextView(this).apply {
        text=value
        textSize=size.coerceAtLeast(10f)
        includeFontPadding=false
        setTextColor(color)
        if(bold)typeface=Typeface.DEFAULT_BOLD
    }
    private fun field(hintText:String,value:String)=EditText(this).apply{hint=hintText;setText(value);textSize=13f;setTextColor(WHITE);setHintTextColor(MUTED);setSingleLine(true);setPadding(dp(10),dp(9),dp(10),dp(9));background=rounded(palette.field,10);layoutParams=LinearLayout.LayoutParams(-1,-2).apply{bottomMargin=dp(7)}}
    private fun action(title:String,primary:Boolean,onClick:()->Unit):TextView {
        val button=TextView(this).apply {
            text=title
            gravity=Gravity.CENTER
            textSize=11f
            typeface=Typeface.DEFAULT_BOLD
            letterSpacing=.01f
            minHeight=dp(44)
            setOnClickListener{safeUiAction(title){onClick()}}
        }
        themedActions[button]=primary
        applyActionPalette(button,primary)
        return button
    }

    private fun iconAction(icon:Bitmap,description:String,primary:Boolean,onClick:()->Unit):TextView {
        val button=TextView(this).apply {
            contentDescription=description
            gravity=Gravity.CENTER
            minHeight=dp(38)
            minWidth=dp(40)
            setPadding(dp(6),dp(6),dp(6),dp(6))
            val drawable=BitmapDrawable(resources,icon)
            drawable.setBounds(0,0,dp(22),dp(22))
            drawable.setTint(if(primary)palette.actionText else palette.primaryText)
            setCompoundDrawables(null,drawable,null,null)
            setOnClickListener{safeUiAction(description){onClick()}}
        }
        themedActions[button]=primary
        applyActionPalette(button,primary)
        return button
    }
    private fun safeUiAction(actionName:String, action:()->Unit) {
        if(isFinishing || isDestroyed) return
        CrashDiagnostics.record(this,"tap:start:$actionName")
        try {
            action()
            CrashDiagnostics.record(this,"tap:complete:$actionName")
        } catch(error:Exception) {
            CrashDiagnostics.record(this,"tap:exception:$actionName:${error::class.java.simpleName}")
            CrashDiagnostics.recordActionFailure(this,actionName,error)
            Log.e("BusyBee","UI action failed: $actionName",error)
            Toast.makeText(this,"$actionName failed (${error.javaClass.simpleName}). Open DIAG for details.",Toast.LENGTH_LONG).show()
        }
    }

    private fun addViewAction(parent:LinearLayout,title:String,onClick:()->Unit){parent.addView(action(title,true,onClick),LinearLayout.LayoutParams(-1,dp(40)).apply{topMargin=dp(9)})}
    private fun divider()=View(this).apply{setBackgroundColor(palette.divider);layoutParams=LinearLayout.LayoutParams(-1,dp(1))}
    private fun rounded(color:Int,radius:Int)=GradientDrawable().apply{setColor(color);cornerRadius=dp(radius).toFloat()}
    private fun dp(v:Int)=(v*resources.displayMetrics.density).toInt()
    private fun num(key:String,default:Double)=commands.setting(key,default.toString()).replace(',','.').toDoubleOrNull()?:default
    private fun money(value:Double?)=value?.let{String.format(Locale.US,"%.2f PLN",it)}?:"—"
    private fun date(ms:Long)=SimpleDateFormat("dd MMM yyyy",Locale.getDefault()).format(Date(ms))
    private fun dateTime(ms:Long)=SimpleDateFormat("dd MMM · HH:mm",Locale.getDefault()).format(Date(ms))
    private fun parseDate(s:String):Long?=try{SimpleDateFormat("yyyy-MM-dd",Locale.US).apply{isLenient=false}.parse(s)?.time}catch(_:Exception){null}

    override fun onNewIntent(intent:Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        intent.getStringExtra(DriverAlertManager.EXTRA_OPEN_TAB)?.let { requested ->
            if(requested in setOf("OFFERS","EARNINGS","DRIVER HUB","SOURCES")) showTab(requested)
        }
    }

    override fun onRequestPermissionsResult(requestCode:Int,permissions:Array<out String>,grantResults:IntArray) {
        super.onRequestPermissionsResult(requestCode,permissions,grantResults)
        when(requestCode) {
            LOCATION_REQUEST -> if(grantResults.any{it==PackageManager.PERMISSION_GRANTED}) requestLocation()
            NOTIFICATION_REQUEST -> {
                val granted=grantResults.firstOrNull()==PackageManager.PERMISSION_GRANTED
                DriverAlertManager.setAlertsEnabled(this,granted)
                Toast.makeText(this,if(granted)"BusyBee driver alerts enabled." else "BusyBee alerts remain off. You can enable them in Android settings.",Toast.LENGTH_LONG).show()
                if(selectedTab=="WORK") showTab("WORK")
            }
        }
    }
    override fun onStart() {
        CrashDiagnostics.record(this,"lifecycle:onStart")
        super.onStart()
        if(!mapViewCreated) return
        try {
            mapView.onStart()
        } catch(error:Exception) {
            CrashDiagnostics.recordStartupFailure(this,error)
            renderStartupRecovery()
        }
    }

    override fun onResume() {
        CrashDiagnostics.record(this,"lifecycle:onResume")
        super.onResume()
        if(!mapViewCreated) return
        try {
            updateTimeBasedAppearance()
            updateMapSourceStatus()
            appearanceHandler.removeCallbacks(appearanceTick)
            appearanceHandler.postDelayed(appearanceTick,15*60*1000L)
            mapView.onResume()
            if(selectedTab=="WORK" || selectedTab=="SOURCES" || selectedTab=="YOU") {
                showTab(selectedTab)
            }
            if(!sourceSignalReceiverRegistered) {
                ContextCompat.registerReceiver(
                    this,
                    sourceSignalReceiver,
                    IntentFilter(ConnectedAppStore.ACTION_NOTIFICATION_CAPTURED),
                    ContextCompat.RECEIVER_NOT_EXPORTED
                )
                sourceSignalReceiverRegistered=true
            }
            refreshMapNavigationAlert(force=true)
            refreshMapOfferPulse()
            if(map!=null && activeMapStyleUri!=palette.mapStyleUri) reloadMapStyle()
            if(::locationManager.isInitialized) {
                lastLocation?.takeIf {
                    NavigationLocationPolicy.shouldAccept(
                        previous=null,
                        candidate=it.toNavigationLocationSample(),
                        nowElapsedRealtimeMs=SystemClock.elapsedRealtime(),
                        navigationMode=navigating
                    )
                }?.let(::updateDriverLocation)
                if(selectedTab=="DRIVE") startLocationUpdates()
            }
        } catch(error:Exception) {
            CrashDiagnostics.recordStartupFailure(this,error)
            renderStartupRecovery()
        }
    }

    override fun onPostResume() {
        super.onPostResume()
        if(!mapViewCreated) return
        try {
            if(map!=null && activeMapStyleUri!=palette.mapStyleUri) reloadMapStyle()
            activateMapAfterStyleIfResumed()
        } catch(error:Exception) {
            CrashDiagnostics.recordStartupFailure(this,error)
            renderStartupRecovery()
        }
    }

    override fun onPause() {
        CrashDiagnostics.record(this,"lifecycle:onPause")
        appearanceHandler.removeCallbacks(appearanceTick)
        navigationGpsWatchdogHandler.removeCallbacks(navigationGpsWatchdog)
        if(::locationManager.isInitialized) runCatching { locationManager.removeUpdates(locationListener) }
        if(sourceSignalReceiverRegistered) {
            runCatching { unregisterReceiver(sourceSignalReceiver) }
            sourceSignalReceiverRegistered=false
        }
        if(mapViewCreated) runCatching { mapView.onPause() }
        super.onPause()
    }

    override fun onStop() {
        CrashDiagnostics.record(this,"lifecycle:onStop")
        if(mapViewCreated) runCatching { mapView.onStop() }
        super.onStop()
    }

    override fun onLowMemory() {
        super.onLowMemory()
        if(mapViewCreated) runCatching { mapView.onLowMemory() }
    }

    override fun onSaveInstanceState(outState:Bundle) {
        super.onSaveInstanceState(outState)
        if(mapViewCreated) runCatching { mapView.onSaveInstanceState(outState) }
    }

    override fun onDestroy() {
        CrashDiagnostics.record(this,"lifecycle:onDestroy")
        appearanceHandler.removeCallbacks(appearanceTick)
        navigationGpsWatchdogHandler.removeCallbacks(navigationGpsWatchdog)
        if(::locationManager.isInitialized) runCatching { locationManager.removeUpdates(locationListener) }
        if(sourceSignalReceiverRegistered) {
            runCatching { unregisterReceiver(sourceSignalReceiver) }
            sourceSignalReceiverRegistered=false
        }
        vehiclePositionAnimator?.cancel()
        textToSpeech?.stop()
        textToSpeech?.shutdown()
        worker.shutdownNow()
        if(mapViewCreated) runCatching { mapView.onDestroy() }
        super.onDestroy()
    }

    companion object{
        private const val LOCATION_REQUEST=731
        private const val NOTIFICATION_REQUEST=732
        private val KRAKOW=LatLng(50.0647,19.9450)
    }
}
