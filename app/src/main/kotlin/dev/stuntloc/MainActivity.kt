package dev.stuntloc

import kotlinx.coroutines.flow.first
import android.content.pm.ApplicationInfo
import android.Manifest
import android.app.ForegroundServiceStartNotAllowedException
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.os.PowerManager
import android.os.TransactionTooLargeException
import android.provider.Settings
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import dev.stuntloc.copy.CopyCatalog
import dev.stuntloc.copy.QuipContext
import dev.stuntloc.data.SettingsIssue
import dev.stuntloc.data.Requested
import dev.stuntloc.data.RequestedSettings
import dev.stuntloc.data.failed
import dev.stuntloc.data.Settings as ConsoleSettings
import androidx.compose.runtime.SideEffect
import dev.stuntloc.data.retryable
import dev.stuntloc.data.SettingsField
import dev.stuntloc.data.SettingsSession
import dev.stuntloc.data.SettingsStore
import dev.stuntloc.data.requestedFromSaved
import dev.stuntloc.data.toSaved
import dev.stuntloc.geo.LatLng
import dev.stuntloc.mock.MockEngine
import dev.stuntloc.mock.MockSource
import dev.stuntloc.mock.MockService
import dev.stuntloc.mock.MockState
import dev.stuntloc.mock.MockStateHolder
import dev.stuntloc.ui.StuntActions
import dev.stuntloc.ui.StuntApp
import dev.stuntloc.ui.FineRefusal
import dev.stuntloc.ui.fineRefusalAfter
import dev.stuntloc.ui.opensSettings
import dev.stuntloc.ui.permissionHelp
import dev.stuntloc.ui.components.SegmentedLoader
import dev.stuntloc.ui.components.ActiveRunStopBanner
import dev.stuntloc.ui.onboarding.AboutSessionStore
import dev.stuntloc.ui.onboarding.FullNoticeScreen
import dev.stuntloc.ui.onboarding.LicenseScreen
import dev.stuntloc.ui.onboarding.StartupPhase
import dev.stuntloc.ui.onboarding.TechDetailScreen
import dev.stuntloc.ui.onboarding.UsageNoticeScreen
import dev.stuntloc.ui.onboarding.resolveStartupPhase
import dev.stuntloc.ui.theme.StuntColors
import dev.stuntloc.ui.theme.GlowLevel
import dev.stuntloc.ui.theme.StuntLocTheme
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val settingsSession by lazy { SettingsSession.get(applicationContext) }
    private val settingsStore get() = settingsSession.store

    /**
     * The request waiting on a gate (permission / location services). A scenario point or a route must survive a
     * trip to Settings: falling back to "push the target" after the user fixed a gate would push the wrong thing.
     */
    private var pending: PushRequest? = null

    /** What the console was last composed from; with the live write status, [currentSettings] rebuilds it. */
    private var latestStored: ConsoleSettings? = null
    private var latestRequested = RequestedSettings()

    /**
     * The settings the console shows, with the write status read now rather than at the last composition: a write
     * can fail while the Activity is stopped (a gate's settings page in front), and onResume pushes before the
     * console recomposes (PR #71 review).
     */
    private val currentSettings: ConsoleSettings?
        get() = consoleSettings(latestStored, latestRequested, settingsSession.status.value)
    private var awaitingDevOptions = false

    /**
     * Gates already opened by themselves for the current start press. Pressing start opens a blocking gate's screen
     * (permission dialog, location settings, developer options) straight away, once per gate; coming back still
     * blocked shows the gate card instead of bouncing the user back. Null when no start press is in flight.
     */
    private var autoOpened: MutableSet<MockState>? = null

    /** The start or stop pressed on screen whose outcome has not been felt yet (see [giveFeedback]). */
    private var pressed: Press? = null

    /** Times the Quick Settings tile asked for Home while this activity was alive. */
    private var homeRequests by mutableIntStateOf(0)

    private val ownerToken = nextOwnerToken.incrementAndGet()

    /**
     * The service refuses to start without ACCESS_FINE_LOCATION, so this is requested from here rather than
     * discovered inside the service: a `location` foreground service throws if the permission is not already held
     * at `startForeground`. POST_NOTIFICATIONS rides along because without it the ongoing notification — the only
     * place the coordinate is visible once backgrounded — never appears.
     */
    private val permissions = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { granted ->
        // Only a result that asked for FINE says anything about it (the notification request shares this launcher).
        granted[Manifest.permission.ACCESS_FINE_LOCATION]?.let { fine ->
            fineRefusal = fineRefusalAfter(
                refused = !fine,
                rationaleBefore = fineRationaleBefore,
                rationaleAfter = shouldShowRequestPermissionRationale(Manifest.permission.ACCESS_FINE_LOCATION),
                previous = fineRefusal,
                answeredInMs = SystemClock.elapsedRealtime() - fineAskedAtMs,
            )
        }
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
        // The pages are dark whatever the system theme says. The default follows the system: in light mode that is black
        // icons on our black status bar and a white strip behind the three-button navigation.
        val overDark = SystemBarStyle.dark(Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = overDark, navigationBarStyle = overDark)
        AboutSessionStore.controller.bindOwner(ownerToken)
        refreshCapabilities()
        if (savedInstanceState != null) {
            awaitingDevOptions = savedInstanceState.getBoolean(STATE_AWAITING_DEV_OPTIONS, false)
            fineRefusal = savedInstanceState.getString(STATE_FINE_REFUSAL)
                ?.let { name -> FineRefusal.entries.firstOrNull { it.name == name } } ?: FineRefusal.None
            // A request still open when the process was killed answers after the restore: its baseline must survive
            // too, or a second refusal reads as a first (issue #58). elapsedRealtime counts from boot, not process.
            fineRationaleBefore = savedInstanceState.getBoolean(STATE_FINE_RATIONALE_BEFORE, false)
            fineAskedAtMs = savedInstanceState.getLong(STATE_FINE_ASKED_AT_MS, 0L)
            refreshCapabilities()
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
                    pending = PushRequest(
                        listOf(point),
                        source,
                        followsTarget = savedInstanceState.getBoolean(STATE_PENDING_FOLLOWS_TARGET, false),
                    )
                }
            }
            if (MockStateHolder.state.value.isGateState() && pending == null) {
                awaitingDevOptions = false
                MockStateHolder.set(MockState.Failed(getString(R.string.failed_pending_cancelled)))
            }
        }
        setContent {
            val stored by settingsStore.settings.collectAsStateWithLifecycle(initialValue = null)
            val settingsWriteStatus by settingsSession.status.collectAsStateWithLifecycle()
            // What the user asked for counts before the store re-emits it: screens and pushes read the same value.
            var requested by rememberSaveable(
                stateSaver = listSaver(save = { it.toSaved() }, restore = ::requestedFromSaved),
            ) { mutableStateOf(RequestedSettings()) }
            // Kept for a retry, so the recent place it adds still has its name.
            var requestedTargetName by rememberSaveable { mutableStateOf("") }
            fun requestTarget(target: LatLng, name: String): String {
                requestedTargetName = name
                return save(SettingsField.Target) { setTarget(target, name) }.also { requested = requested.copy(target = Requested(target, it)) }
            }
            fun startTarget(shown: ConsoleSettings, point: LatLng, name: String) {
                if (point != shown.target) {
                    requestTarget(point, name)
                    // userPush reads the console's target before the next composition writes this.
                    latestRequested = requested
                }
                userPush(startTargetRequest(shown.copy(target = point)))
            }
            fun requestSpeed(kmh: Double) {
                val token = save(SettingsField.Speed) { setSpeedKmh(kmh) }
                requested = requested.copy(speedKmh = Requested(kmh, token))
            }
            fun requestLoop(loop: Boolean) {
                val token = save(SettingsField.Loop) { setLoopRoute(loop) }
                requested = requested.copy(loopRoute = Requested(loop, token))
            }
            val settings = consoleSettings(stored, requested, settingsWriteStatus)
            SideEffect {
                latestStored = stored
                latestRequested = requested
            }
            StuntLocTheme(settings?.glowLevel ?: GlowLevel.Standard) {
                val state by MockStateHolder.state.collectAsStateWithLifecycle()
                val cleanupConfirmedAtMs by MockStateHolder.cleanupConfirmedAtMs.collectAsStateWithLifecycle()
                LaunchedEffect(state) {
                    when (state) {
                        is MockState.Running -> {
                            pending = null
                            awaitingDevOptions = false
                            autoOpened = null
                        }
                        // Reported by the service once its probe is refused, so it is caught here rather than in push().
                        MockState.NeedDevOptionsSelection -> autoOpen(MockState.NeedDevOptionsSelection, ::openDevOptions)
                        MockState.Idle, is MockState.Failed -> autoOpened = null
                        else -> Unit
                    }
                    giveFeedback()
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
                        when (val phase = resolveStartupPhase(s)) {
                            StartupPhase.Loading -> Column(Modifier.fillMaxSize()) {
                                ActiveRunStopBanner(state, ::userStop, Modifier.padding(horizontal = 12.dp, vertical = 6.dp))
                                StartupLoadingView(Modifier.weight(1f).fillMaxWidth())
                            }
                            is StartupPhase.NoticeRequired -> if (s != null) {
                                NoticeGateHost(
                                    phase = phase,
                                    state = state,
                                    readIoError = s.loadIssue == SettingsIssue.ReadIoError,
                                    onRetryRead = { settingsStore.retryRead() },
                                    onAccept = { save(SettingsField.Notice) { acceptNotice() } },
                                    onStop = ::userStop,
                                    writeError = SettingsField.Notice in settingsWriteStatus.failures,
                                )
                            }
                            StartupPhase.ConsoleReady -> if (s != null) {
                                StuntApp(
                                    state = state,
                                    cleanupConfirmedAtMs = cleanupConfirmedAtMs,
                                    homeRequests = homeRequests,
                                    settings = s,
                                    settingsWriteStatus = settingsWriteStatus,
                                    retryableWrites = requested.retryable(settingsWriteStatus),
                                    backgroundRestricted = backgroundRestricted,
                                    notificationMissing = notificationMissing,
                                    permissionHelp = permissionHelp(coarseGranted, fineRefusal),
                                    actions = StuntActions(
                                        startTarget = { point, name -> startTarget(s, point, name) },
                                        startPoints = { points, source, speedMps, loop, label ->
                                            userPush(PushRequest(points, source, speedMps, loop, label))
                                        },
                                        startRoute = { userPush(it.toPushRequest()) },
                                        stop = ::userStop,
                                        requestPermission = ::fixPermission,
                                        cancelGate = ::cancelGate,
                                        openLocationSettings = ::openLocationSettings,
                                        openDevOptions = ::openDevOptions,
                                        allowBackground = ::requestBackgroundExemption,
                                        allowNotifications = ::allowNotifications,
                                        setTarget = ::requestTarget,
                                        setRadius = { save(SettingsField.Radius) { setRadius(it) } },
                                        setMapStyleUrl = { url -> save(SettingsField.MapStyle) { setMapStyleUrl(url) } },
                                        setGlowLevel = { save(SettingsField.Glow) { setGlowLevel(it) } },
                                        setSpeedKmh = ::requestSpeed,
                                        setLoopRoute = ::requestLoop,
                                        // Resubmits exactly the values whose write failed, wherever the notice is.
                                        retryFailedWrites = {
                                            val r = requested
                                            val status = settingsWriteStatus
                                            r.target?.takeIf { r.target.failed(status[SettingsField.Target]) }?.let { requestTarget(it.value, requestedTargetName) }
                                            r.speedKmh?.takeIf { r.speedKmh.failed(status[SettingsField.Speed]) }?.let { requestSpeed(it.value) }
                                            r.loopRoute?.takeIf { r.loopRoute.failed(status[SettingsField.Loop]) }?.let { requestLoop(it.value) }
                                        },
                                        saveAboutCopyBag = { serialized ->
                                            AboutSessionStore.persist(settingsStore, serialized)
                                        },
                                        saveFavourite = { point, name -> save(SettingsField.Places) { saveFavourite(point, name) } },
                                        deleteFavourite = { point -> save(SettingsField.Places) { deleteFavourite(point) } },
                                        clearRecents = { save(SettingsField.Places) { clearRecents() } },
                                    ),
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onStop() {
        super.onStop()
        // An outcome that arrives out of sight is not felt when the user comes back, unless a gate sent them away.
        if (!MockStateHolder.state.value.isGateState() && !awaitingDevOptions) pressed = null
    }

    override fun onDestroy() {
        if (isFinishing && !isChangingConfigurations) {
            AboutSessionStore.controller.resetSessionIfOwner(ownerToken)
        }
        super.onDestroy()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(STATE_AWAITING_DEV_OPTIONS, awaitingDevOptions)
        outState.putString(STATE_FINE_REFUSAL, fineRefusal.name)
        outState.putBoolean(STATE_FINE_RATIONALE_BEFORE, fineRationaleBefore)
        outState.putLong(STATE_FINE_ASKED_AT_MS, fineAskedAtMs)
        // A target push is saved as the target the screen shows now: a recreated Activity resumes it before the
        // console has composed, when there is nothing yet to resolve it against (PR #71 review).
        pending?.resolvedAgainst(currentSettings)?.takeIf { it.points.size == 1 }?.let { req ->
            val point = req.points.first()
            outState.putString(STATE_PENDING_SOURCE, req.source.name)
            outState.putBoolean(STATE_PENDING_FOLLOWS_TARGET, req.followsTarget)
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
        if (intent.getBooleanExtra(EXTRA_HOME, false)) homeRequests++
        if (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE == 0) return
        when (intent.getStringExtra("debug")) {
            // The target the console shows, not the stored one, which a pending or failed write may differ from.
            "start" -> lifecycleScope.launch { push(startTargetRequest(currentSettings ?: settingsStore.settings.first())) }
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
        when (val state = MockStateHolder.state.value) {
            MockState.NeedLocationPermission, MockState.NeedLocationEnabled -> {
                val req = pending
                if (req != null) {
                    push(req)
                } else {
                    MockStateHolder.set(MockState.Failed(getString(R.string.failed_pending_cancelled)))
                }
            }
            is MockState.Failed -> if (state.needsCleanup && awaitingDevOptions) {
                awaitingDevOptions = false
                MockService.stop(this)
                // A retry that fails in the same words as the last one changes no state.
                giveFeedback()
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
    private fun push(asked: PushRequest) {
        val request = asked.resolvedAgainst(currentSettings)
        val current = MockStateHolder.state.value
        if (current is MockState.Starting || current is MockState.Stopping || current.needsCleanup) return
        pending = request
        val hasPermission = ContextCompat.checkSelfPermission(
            this, Manifest.permission.ACCESS_FINE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED
        // A gate that blocks this request blocks the run it was meant to replace as well. Stop that run before
        // showing the gate: left alone, its next push would put Running back, and Running clears `pending`, so
        // coming back from Settings would no longer start what was asked for. `pending` is kept on purpose.
        fun stopReplacedRun() {
            if (current is MockState.Running) MockService.stop(this)
        }
        if (!hasPermission) {
            stopReplacedRun()
            MockStateHolder.set(MockState.NeedLocationPermission)
            autoOpen(MockState.NeedLocationPermission, ::fixPermission)
            return
        }
        if (!getSystemService(LocationManager::class.java).isLocationEnabled) {
            stopReplacedRun()
            MockStateHolder.set(MockState.NeedLocationEnabled)
            autoOpen(MockState.NeedLocationEnabled, ::openLocationSettings)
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
            if (request.track != null) {
                MockService.startTrack(
                    context = this,
                    track = request.track,
                    speedMps = request.speedMps,
                    loopRoute = request.loop,
                    label = request.label,
                    recordedPace = request.recordedPace,
                )
            } else {
                MockService.start(
                    context = this,
                    points = request.points,
                    source = request.source,
                    speedMps = request.speedMps,
                    loopRoute = request.loop,
                    label = request.label,
                )
            }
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

    /** A start the user pressed: each blocking gate may open its own screen once (see [autoOpened]). */
    private fun userPush(request: PushRequest) {
        autoOpened = mutableSetOf()
        pressed = Press.Start
        push(request)
        giveFeedback()
    }

    /** A stop the user pressed on screen; it also retries an unconfirmed cleanup. */
    private fun userStop() {
        pressed = Press.Stop
        cancelPendingAndStop()
        // Off to developer options first: the retry on the way back has the outcome.
        if (!awaitingDevOptions) giveFeedback()
    }

    /**
     * Vibrates once for the outcome of what the user pressed. Reads the live state, not the composed one, which can
     * still be the run a press has just replaced. Also called straight after the press, because a start that fails
     * at once with the same error as before changes no state.
     */
    private fun giveFeedback() {
        val state = MockStateHolder.state.value
        val feedback = pushFeedback(pressed, state)
        if (feedback != null) window.decorView.performHapticFeedback(feedback.constant)
        if (feedback != null || state == MockState.Idle) pressed = null
    }

    private fun autoOpen(gate: MockState, open: () -> Unit) {
        if (autoOpened?.add(gate) == true) open()
    }

    private fun openLocationSettings() {
        open(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
    }

    /** Developer options; AOSP-style Settings also highlight the mock-location row from the extra, others ignore it. */
    private fun openDevOptions() {
        val intent = Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)
            .putExtra(":settings:fragment_args_key", "mock_location_app")
        if (open(intent)) awaitingDevOptions = true
    }

    private fun cancelPendingAndStop() {
        pending = null
        awaitingDevOptions = false
        // The stop key doubles as "retry cleanup" after an unconfirmed provider removal (issue #46). Without the
        // mock-location grant a retry cannot succeed, so open the setting first; onResume retries on the way back.
        if (MockStateHolder.state.value.needsCleanup && !MockEngine(this).isMockLocationAllowed()) {
            openDevOptions()
            // Settings could not be opened: retry anyway, so the key still reports a fresh result.
            if (awaitingDevOptions) return
        }
        MockService.stop(this)
    }

    /**
     * The location-permission gate's fix: the system dialog while it can still appear, else the app's settings page,
     * where onResume picks the waiting push back up (issue #44). Pressing a key that launches a dialog the system
     * no longer shows did nothing at all.
     */
    private fun fixPermission() {
        if (fineRefusal.opensSettings) {
            open(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
        } else {
            requestPermissions()
        }
    }

    /** The user gave up on the push waiting at a gate: nothing is pending, so fixing the gate later starts nothing. */
    private fun cancelGate() {
        if (!MockStateHolder.state.value.isGateState()) return
        pending = null
        awaitingDevOptions = false
        autoOpened = null
        MockStateHolder.set(MockState.Idle)
    }

    private fun requestPermissions() {
        val wanted = buildList {
            add(Manifest.permission.ACCESS_FINE_LOCATION)
            add(Manifest.permission.ACCESS_COARSE_LOCATION)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        fineRationaleBefore = shouldShowRequestPermissionRationale(Manifest.permission.ACCESS_FINE_LOCATION)
        fineAskedAtMs = SystemClock.elapsedRealtime()
        permissions.launch(wanted.toTypedArray())
    }

    private fun save(field: SettingsField, block: suspend SettingsStore.() -> Result<Unit>): String =
        settingsSession.submit(field, block)

    private fun open(intent: Intent): Boolean = try {
        startActivity(intent)
        true
    } catch (e: ActivityNotFoundException) {
        Log.w(TAG, "activity not found for ${intent.action}, falling back to app details", e)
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

    /** Approximate location is allowed (precise may not be). */
    private var coarseGranted by mutableStateOf(false)

    /** How FINE requests have ended so far: whether the dialog will still show (see [fixPermission]). */
    private var fineRefusal by mutableStateOf(FineRefusal.None)
    private var fineRationaleBefore = false
    private var fineAskedAtMs = 0L

    private fun granted(permission: String): Boolean =
        ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED

    private fun refreshCapabilities() {
        backgroundRestricted = !getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(packageName)
        coarseGranted = granted(Manifest.permission.ACCESS_COARSE_LOCATION)
        if (granted(Manifest.permission.ACCESS_FINE_LOCATION)) fineRefusal = FineRefusal.None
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
        private const val EXTRA_HOME = "home"

        /**
         * Shows Home in the task the launcher opened, if there is one: the same action, category and component as the
         * launcher's intent, and the activity that is already there takes it in [onNewIntent].
         */
        internal fun homeIntent(context: Context): Intent = Intent(context, MainActivity::class.java)
            .setAction(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .putExtra(EXTRA_HOME, true)

        private val nextOwnerToken = AtomicLong(0L)
        private const val STATE_AWAITING_DEV_OPTIONS = "awaiting_dev_options"
        private const val STATE_PENDING_SOURCE = "pending_source"
        private const val STATE_PENDING_FOLLOWS_TARGET = "pending_follows_target"
        private const val STATE_FINE_REFUSAL = "fine_refusal"
        private const val STATE_FINE_RATIONALE_BEFORE = "fine_rationale_before"
        private const val STATE_FINE_ASKED_AT_MS = "fine_asked_at_ms"
        private const val STATE_PENDING_LAT = "pending_lat"
        private const val STATE_PENDING_LON = "pending_lon"
    }
}

private fun MockState.isGateState(): Boolean =
    this == MockState.NeedLocationPermission ||
        this == MockState.NeedLocationEnabled ||
        this == MockState.NeedDevOptionsSelection

private enum class NoticeGateOverlay {
    FullNotice,
    TechDetail,
    License,
}

@Composable
private fun StartupLoadingView(modifier: Modifier = Modifier) {
    Column(
        modifier.padding(horizontal = 36.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        SegmentedLoader(stringResource(R.string.app_loading), Modifier.fillMaxWidth())
        Spacer(Modifier.height(10.dp))
        Text(
            CopyCatalog.quip(QuipContext.INITIALIZING).text,
            style = MaterialTheme.typography.bodySmall,
            color = StuntColors.TextSecondary,
        )
    }
}

/** Formal notice gate with nested full-notice, technical, and license overlays. */
@Composable
private fun NoticeGateHost(
    phase: StartupPhase.NoticeRequired,
    state: MockState,
    readIoError: Boolean,
    onRetryRead: () -> Unit,
    onAccept: () -> Unit,
    onStop: () -> Unit,
    writeError: Boolean,
) {
    var stack by rememberSaveable { mutableStateOf<List<String>>(emptyList()) }
    val top = stack.lastOrNull()?.let { name -> NoticeGateOverlay.entries.firstOrNull { it.name == name } }
    val push: (NoticeGateOverlay) -> Unit = { overlay -> stack = stack + overlay.name }
    val pop: () -> Unit = { if (stack.isNotEmpty()) stack = stack.dropLast(1) }

    BackHandler(enabled = top != null) { pop() }

    when (top) {
        null -> UsageNoticeScreen(
            onAccept = onAccept,
            onOpenFullNotice = { push(NoticeGateOverlay.FullNotice) },
            onOpenTech = { push(NoticeGateOverlay.TechDetail) },
            isVersionUpgrade = phase.isVersionUpgrade,
            isLegacyMigration = phase.isLegacyMigration,
            readIoError = readIoError,
            onRetryRead = onRetryRead,
            writeError = writeError,
            state = state,
            onStop = onStop,
        )
        NoticeGateOverlay.FullNotice -> FullNoticeScreen(
            onClose = pop,
            state = state,
            onStop = onStop,
        )
        NoticeGateOverlay.TechDetail -> TechDetailScreen(
            onClose = pop,
            state = state,
            onStop = onStop,
            onOpenLicense = { push(NoticeGateOverlay.License) },
        )
        NoticeGateOverlay.License -> LicenseScreen(
            onClose = pop,
            state = state,
            onStop = onStop,
        )
    }
}
