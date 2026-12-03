package dev.stuntloc.ui.onboarding

import dev.stuntloc.copy.SevenLineDraw
import dev.stuntloc.copy.SevenPoolBagCodec
import dev.stuntloc.copy.SevenPoolBagState
import dev.stuntloc.copy.SevenPoolDrawer
import dev.stuntloc.data.Settings
import dev.stuntloc.data.SettingsDefaults
import dev.stuntloc.data.SettingsIssue
import dev.stuntloc.mock.MockState
import dev.stuntloc.ui.components.shouldSuppressAutoAbout
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Startup gate state resolved purely from persisted [Settings] (OB01). */
sealed interface StartupPhase {
    data object Loading : StartupPhase
    data class NoticeRequired(
        val isVersionUpgrade: Boolean,
        val isLegacyMigration: Boolean,
    ) : StartupPhase
    data object ConsoleReady : StartupPhase
}

/**
 * Determines whether the app is still loading settings, requires notice acknowledgement, or may enter the console.
 *
 * Never auto-accepts when settings failed to read ([SettingsIssue.ReadIoError]) or when a legacy `warning_read`
 * flag lacks an explicit [Settings.acknowledgedNoticeVersion].
 */
fun resolveStartupPhase(
    settings: Settings?,
    currentNoticeVersion: Int = SettingsDefaults.CURRENT_NOTICE_VERSION,
): StartupPhase {
    if (settings == null) return StartupPhase.Loading
    if (settings.loadIssue == SettingsIssue.ReadIoError) {
        return StartupPhase.NoticeRequired(isVersionUpgrade = false, isLegacyMigration = false)
    }
    if (settings.acknowledgedNoticeVersion < currentNoticeVersion) {
        return StartupPhase.NoticeRequired(
            isVersionUpgrade = settings.acknowledgedNoticeVersion in 1 until currentNoticeVersion,
            isLegacyMigration = settings.legacyWarningRead,
        )
    }
    return StartupPhase.ConsoleReady
}

data class AboutDrawAction(
    val draw: SevenLineDraw,
    val serializedBag: String,
)

data class AboutSessionSnapshot(
    val activeDraw: SevenLineDraw? = null,
    val isVisible: Boolean = false,
    val lastPersistFailed: Boolean = false,
)

/**
 * In-process session controller for ABOUT auto-presentation, manual reopening, and shuffle-bag degradation (U17-04/05).
 */
class AboutSessionController(
    private val drawer: SevenPoolDrawer = SevenPoolDrawer(),
) {
    var bagState: SevenPoolBagState = SevenPoolBagState()
        private set

    var coldStartTriggered: Boolean = false
        private set

    var activeDraw: SevenLineDraw? = null
        private set

    var isVisible: Boolean = false
        private set

    var lastPersistFailed: Boolean = false
        private set

    private var activeOwnerToken: Long? = null
    private var bagLoadedFromPersistence: Boolean = false

    private val _state = MutableStateFlow(AboutSessionSnapshot())
    val state: StateFlow<AboutSessionSnapshot> = _state.asStateFlow()

    @Synchronized
    fun bindOwner(ownerToken: Long) {
        activeOwnerToken = ownerToken
    }

    @Synchronized
    fun resetSessionIfOwner(ownerToken: Long): Boolean {
        if (activeOwnerToken != ownerToken) return false
        resetSession()
        return true
    }

    @Synchronized
    fun onConsoleReady(mockState: MockState, persistedBagRaw: String?): AboutDrawAction? {
        if (coldStartTriggered) return null
        coldStartTriggered = true
        if (shouldSuppressAutoAbout(mockState)) {
            return null
        }
        val draw = performDraw(persistedBagRaw)
        val encoded = SevenPoolBagCodec.encode(draw.nextState)
        return AboutDrawAction(draw = draw, serializedBag = encoded)
    }

    @Synchronized
    fun openManual(persistedBagRaw: String?): String {
        coldStartTriggered = true
        val draw = performDraw(persistedBagRaw)
        return SevenPoolBagCodec.encode(draw.nextState)
    }

    @Synchronized
    fun dismiss() {
        isVisible = false
        publish()
    }

    @Synchronized
    fun onPersistResult(result: Result<Unit>) {
        lastPersistFailed = result.isFailure
        publish()
    }

    @Synchronized
    fun resetSession() {
        coldStartTriggered = false
        activeDraw = null
        isVisible = false
        lastPersistFailed = false
        activeOwnerToken = null
        publish()
    }

    private fun performDraw(persistedBagRaw: String?): SevenLineDraw {
        if (!bagLoadedFromPersistence) {
            bagLoadedFromPersistence = true
            bagState = SevenPoolBagCodec.decode(persistedBagRaw) ?: SevenPoolBagState()
        }
        val draw = drawer.draw(bagState)
        bagState = draw.nextState
        activeDraw = draw
        isVisible = true
        lastPersistFailed = false
        publish()
        return draw
    }

    private fun publish() {
        _state.value = AboutSessionSnapshot(
            activeDraw = activeDraw,
            isVisible = isVisible,
            lastPersistFailed = lastPersistFailed,
        )
    }
}

/**
 * Process-scoped holder so rotation, theme switches, background return, and Compose recomposition never reset
 * [AboutSessionController.coldStartTriggered] or redraw the active ABOUT lines.
 */
internal object AboutSessionStore {
    val controller = AboutSessionController()
}
