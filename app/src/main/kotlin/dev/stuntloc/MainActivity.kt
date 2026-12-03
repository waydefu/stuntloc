package dev.stuntloc

import kotlinx.coroutines.flow.first
import android.content.pm.ApplicationInfo
import android.Manifest
import android.app.ForegroundServiceStartNotAllowedException
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.os.TransactionTooLargeException
import android.provider.Settings
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import dev.stuntloc.data.SettingsStore
import dev.stuntloc.geo.LatLng
import dev.stuntloc.mock.MockSource
import dev.stuntloc.mock.MockService
import dev.stuntloc.mock.MockState
import dev.stuntloc.mock.MockStateHolder
import dev.stuntloc.ui.StuntActions
import dev.stuntloc.ui.StuntApp
import dev.stuntloc.ui.onboarding.TechDetailScreen
import dev.stuntloc.ui.onboarding.WelcomeScreen
import dev.stuntloc.ui.theme.StuntColors
import dev.stuntloc.ui.theme.PanelMode
import dev.stuntloc.ui.theme.StuntLocTheme
import kotlinx.coroutines.launch

/** What the user last asked to push. Kept so a gate cleared later resumes THAT, not a default. */
private data class PushRequest(
    val points: List<LatLng>,
    val source: MockSource,
    val speedMps: Double = 0.0,
    val loop: Boolean = false,
)

class MainActivity : ComponentActivity() {

    private val settingsStore by lazy { SettingsStore(applicationContext) }

    /**
     * The request waiting on a gate (permission / location services). A scenario point or a route must survive a
     * trip to Settings: falling back to "push the target" after the user fixed a gate would push the wrong thing.
     */
    private var pending: PushRequest? = null
    private var awaitingDevOptions = false
    private var settingsWriteError by mutableStateOf(false)

    /**
     * The service refuses to start without ACCESS_FINE_LOCATION, so this is requested from here rather than
     * discovered inside the service: a `location` foreground service throws if the permission is not already held
     * at `startForeground`. POST_NOTIFICATIONS rides along because without it the ongoing notification — the only
     * place the coordinate is visible once backgrounded — never appears.
     */
    private val permissions = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { granted ->
        refreshCapabilities()
        if (granted[Manifest.permission.ACCESS_FINE_LOCATION] == true) {
            val req = pending
            if (req != null) {
                push(req)
            } else if (MockStateHolder.state.value == MockState.NeedLocationPermission) {
                MockStateHolder.set(MockState.Failed(getString(R.string.failed_pending_cancelled)))
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        refreshCapabilities()
        if (savedInstanceState != null) {
            awaitingDevOptions = savedInstanceState.getBoolean(STATE_AWAITING_DEV_OPTIONS, false)
            val sourceName = savedInstanceState.getString(STATE_PENDING_SOURCE)
            if (sourceName != null &&
                savedInstanceState.containsKey(STATE_PENDING_LAT) &&
                savedInstanceState.containsKey(STATE_PENDING_LON)
            ) {
                val source = runCatching { MockSource.valueOf(sourceName) }.getOrNull()
                val point = runCatching {
                    LatLng(
                        savedInstanceState.getDouble(STATE_PENDING_LAT),
                        savedInstanceState.getDouble(STATE_PENDING_LON),
                    )
                }.getOrNull()
                if (source != null && point != null) {
                    pending = PushRequest(listOf(point), source)
                }
            }
            if (MockStateHolder.state.value.isGateState() && pending == null) {
                awaitingDevOptions = false
                MockStateHolder.set(MockState.Failed(getString(R.string.failed_pending_cancelled)))
            }
        }
        setContent {
            val settings by settingsStore.settings.collectAsStateWithLifecycle(initialValue = null)
            StuntLocTheme(settings?.panelMode ?: PanelMode.System) {
                val state by MockStateHolder.state.collectAsStateWithLifecycle()
                LaunchedEffect(state) {
                    if (state is MockState.Running) {
                        pending = null
                        awaitingDevOptions = false
                    }
                }

                Scaffold(containerColor = StuntColors.Background) { padding ->
                    val s = settings
                    Box(
                        Modifier
                            .fillMaxSize()
                            .padding(padding)
                            .consumeWindowInsets(padding)
                            .background(StuntColors.Background),
                    ) {
                        when {
                            // First frame, before DataStore answers: blank rather than flashing the warning at a
                            // user who already read it.
                            s == null -> Unit
                            !s.warningRead -> Warning(
                                state = state,
                                onAccept = { save { setWarningRead(true) } },
                                onStop = ::cancelPendingAndStop,
                                writeError = settingsWriteError,
                            )
                            else -> StuntApp(
                                state = state,
                                settings = s,
                                settingsWriteError = settingsWriteError,
                                backgroundRestricted = backgroundRestricted,
                                notificationMissing = notificationMissing,
                                actions = StuntActions(
                                    startTarget = { push(PushRequest(listOf(s.target), MockSource.Fixed)) },
                                    startPoints = { points, source, speedMps, loop ->
                                        push(PushRequest(points, source, speedMps, loop))
                                    },
                                    stop = ::cancelPendingAndStop,
                                    requestPermission = ::requestPermissions,
                                    openLocationSettings = { open(Settings.ACTION_LOCATION_SOURCE_SETTINGS) },
                                    openDevOptions = {
                                        if (open(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)) {
                                            awaitingDevOptions = true
                                        }
                                    },
                                    allowBackground = ::requestBackgroundExemption,
                                    allowNotifications = ::allowNotifications,
                                    setTarget = { save { setTarget(it) } },
                                    setRadius = { save { setRadius(it) } },
                                    setMapStyleUrl = { save { setMapStyleUrl(it) } },
                                    setPanelMode = { save { setPanelMode(it) } },
                                    setSpeedKmh = { save { setSpeedKmh(it) } },
                                    setLoopRoute = { save { setLoopRoute(it) } },
                                    rereadWarning = { save { setWarningRead(false) } },
                                ),
                            )
                        }
                    }
                }
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(STATE_AWAITING_DEV_OPTIONS, awaitingDevOptions)
        pending?.takeIf { it.points.size == 1 }?.let { req ->
            val point = req.points.first()
            outState.putString(STATE_PENDING_SOURCE, req.source.name)
            outState.putDouble(STATE_PENDING_LAT, point.lat)
            outState.putDouble(STATE_PENDING_LON, point.lon)
        }
    }

    /**
     * Debug builds only: lets adb drive what HyperOS will not let it tap, for the on-device checks in DESIGN.md
     * §6.11.6 item 3. `am start -n dev.stuntloc/.MainActivity -f 0x20000000 --es debug start|stop|stall`.
     */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE == 0) return
        when (intent.getStringExtra("debug")) {
            "start" -> lifecycleScope.launch { push(PushRequest(listOf(settingsStore.settings.first().target), MockSource.Fixed)) }
            "stop" -> cancelPendingAndStop()
            "stall" -> MockService.debugStall(this)
        }
    }

    /**
     * Re-checks a gate when the user comes back from fixing it.
     *
     * Gate states are written once, when "start" is pressed. Without this, a user who turned location on in
     * Settings came back to a screen still saying it was off, whose only button sent them to Settings again —
     * stuck until the app was restarted (found on the device, 2026-12-02). They were trying to push something, so
     * once the gate is clear this carries on with the pending request; if it is still shut, push() re-sets it.
     */
    override fun onResume() {
        super.onResume()
        refreshCapabilities()
        when (MockStateHolder.state.value) {
            MockState.NeedLocationPermission, MockState.NeedLocationEnabled -> {
                val req = pending
                if (req != null) {
                    push(req)
                } else {
                    MockStateHolder.set(MockState.Failed(getString(R.string.failed_pending_cancelled)))
                }
            }
            MockState.NeedDevOptionsSelection -> if (awaitingDevOptions) {
                awaitingDevOptions = false
                val req = pending
                if (req != null) {
                    push(req)
                } else {
                    MockStateHolder.set(MockState.Failed(getString(R.string.failed_pending_cancelled)))
                }
            }
            else -> Unit
        }
    }

    /**
     * Started from here, never from a receiver or a background task: `location` is a while-in-use foreground
     * service type, so it has to begin while an activity is visible.
     *
     * The two gates are checked HERE, before the service exists, not left to the service. A service started with
     * startForegroundService() must call startForeground() or the system kills the whole app ("did not then call
     * Service.startForeground()") once it stops — and a `location` service cannot call startForeground() without
     * the permission. So a service that discovers a missing permission has no safe way out; the activity has to
     * catch it first.
     */
    private fun push(request: PushRequest) {
        val current = MockStateHolder.state.value
        if (current is MockState.Starting || current is MockState.Stopping) return
        pending = request
        val hasPermission = ContextCompat.checkSelfPermission(
            this, Manifest.permission.ACCESS_FINE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasPermission) {
            MockStateHolder.set(MockState.NeedLocationPermission)
            return
        }
        if (!getSystemService(LocationManager::class.java).isLocationEnabled) {
            MockStateHolder.set(MockState.NeedLocationEnabled)
            return
        }
        val wasRunning = current is MockState.Running
        // Transition atomically before starting so interleaved permission callbacks and onResume() cannot launch a
        // second service. Keep pending until MockState.Running or stop() so NeedDevOptionsSelection can resume.
        if (!MockStateHolder.tryStart()) return
        fun failStart(reason: String) {
            pending = null
            awaitingDevOptions = false
            // If an existing push loop was running before this start failed, stop it before reporting Failed so the
            // old loop cannot overwrite the error with Running within 1 second.
            if (wasRunning) MockService.stop(this)
            MockStateHolder.set(MockState.Failed(reason))
        }
        try {
            MockService.start(
                context = this,
                points = request.points,
                source = request.source,
                speedMps = request.speedMps,
                loopRoute = request.loop,
            )
        } catch (e: IllegalArgumentException) {
            Log.e(TAG, "mock service start rejected", e)
            failStart(
                e.message?.takeIf { it.isNotBlank() }
                    ?: getString(R.string.failed_start_runtime, e.javaClass.simpleName),
            )
        } catch (e: ForegroundServiceStartNotAllowedException) {
            Log.e(TAG, "foreground service start not allowed", e)
            failStart(getString(R.string.failed_fgs_not_allowed))
        } catch (e: SecurityException) {
            Log.e(TAG, "mock service start security exception", e)
            failStart(getString(R.string.failed_security))
        } catch (e: TransactionTooLargeException) {
            Log.e(TAG, "mock service start transaction too large", e)
            failStart(getString(R.string.failed_route_too_large))
        } catch (e: RuntimeException) {
            Log.e(TAG, "mock service start failed", e)
            val reason = if (e.cause is TransactionTooLargeException) {
                getString(R.string.failed_route_too_large)
            } else {
                getString(R.string.failed_start_runtime, e.javaClass.simpleName)
            }
            failStart(reason)
        }
    }

    private fun cancelPendingAndStop() {
        pending = null
        awaitingDevOptions = false
        MockService.stop(this)
    }

    private fun requestPermissions() {
        val wanted = buildList {
            add(Manifest.permission.ACCESS_FINE_LOCATION)
            add(Manifest.permission.ACCESS_COARSE_LOCATION)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        permissions.launch(wanted.toTypedArray())
    }

    private fun save(block: suspend SettingsStore.() -> Result<Unit>) {
        lifecycleScope.launch {
            settingsStore.block()
                .onSuccess { settingsWriteError = false }
                .onFailure { settingsWriteError = true }
        }
    }

    private fun open(action: String): Boolean = try {
        startActivity(Intent(action))
        true
    } catch (e: ActivityNotFoundException) {
        Log.w(TAG, "activity not found for $action, falling back to app details", e)
        try {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
            true
        } catch (fallbackError: ActivityNotFoundException) {
            Log.w(TAG, "fallback app details activity not found", fallbackError)
            false
        }
    }

    /**
     * True while the system may stop the push loop once the app is backgrounded (no battery-optimisation exemption).
     * Re-read in onResume, so coming back from the dialog or from Settings updates the warning.
     */
    private var backgroundRestricted by mutableStateOf(false)

    /**
     * True while POST_NOTIFICATIONS is missing on API 33+. Pushing still works, but the ongoing notification
     * (and its Stop action) will not appear when backgrounded.
     */
    private var notificationMissing by mutableStateOf(false)

    private fun refreshCapabilities() {
        backgroundRestricted = !getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(packageName)
        notificationMissing = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
    }

    /** Re-prompts when rationale is appropriate; otherwise opens notification settings (or app details). */
    private fun allowNotifications() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS)
        ) {
            permissions.launch(arrayOf(Manifest.permission.POST_NOTIFICATIONS))
            return
        }
        val settings = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
        try {
            startActivity(settings)
        } catch (_: ActivityNotFoundException) {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
        }
    }

    /** The system's one-tap dialog; the app's own settings page if a vendor ROM does not offer it. */
    private fun requestBackgroundExemption() {
        val dialog = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName"))
        try {
            startActivity(dialog)
        } catch (_: ActivityNotFoundException) {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
        }
    }

    companion object {
        private const val TAG = "MainActivity"
        private const val STATE_AWAITING_DEV_OPTIONS = "awaiting_dev_options"
        private const val STATE_PENDING_SOURCE = "pending_source"
        private const val STATE_PENDING_LAT = "pending_lat"
        private const val STATE_PENDING_LON = "pending_lon"
    }
}

private fun MockState.isGateState(): Boolean =
    this == MockState.NeedLocationPermission ||
        this == MockState.NeedLocationEnabled ||
        this == MockState.NeedDevOptionsSelection

/** The warning page, with the technical page one tap away. Back from the technical page returns here. */
@Composable
private fun Warning(
    state: MockState,
    onAccept: () -> Unit,
    onStop: () -> Unit,
    writeError: Boolean = false,
) {
    var showTech by rememberSaveable { mutableStateOf(false) }
    BackHandler(enabled = showTech) { showTech = false }
    if (showTech) TechDetailScreen(onClose = { showTech = false }, state = state, onStop = onStop)
    else WelcomeScreen(
        onAccept = onAccept,
        onTech = { showTech = true },
        writeError = writeError,
        state = state,
        onStop = onStop,
    )
}
