package app.wallettracker

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.os.Bundle
import android.util.Log
import android.view.WindowManager
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.compose.ui.platform.LocalFocusManager
import app.wallettracker.ui.WindowShield
import app.wallettracker.ui.LocalPrivacyToggle
import app.wallettracker.ui.Celebration
import app.wallettracker.ui.DoneScreen
import kotlinx.coroutines.delay
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.ContentScale
import app.wallettracker.ui.LocalScreenGrab
import app.wallettracker.ui.ScreenTransition
import androidx.compose.animation.EnterTransition
import app.wallettracker.ui.PrivacyCover
import app.wallettracker.ui.AppNav
import app.wallettracker.ui.AppViewModel
import app.wallettracker.ui.LockScreen
import app.wallettracker.ui.screens.OnboardingScreen
import app.wallettracker.ui.theme.WalletTheme
import app.wallettracker.ui.theme.effectiveTheme
import app.wallettracker.ui.theme.styleOf

private const val TAG = "WalletFront"

class MainActivity : ComponentActivity() {
    private val vm: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // No saved picture of the app for the recent-apps view.
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
            setRecentsScreenshotEnabled(false)
        }
        // The square button shows the app *live*, so the saved-picture switch above isn't enough:
        // a secure window is shown blank there (and can't be screenshotted). Set before anything is drawn.
        applySecure(vm.hideInRecents.value)
        @Suppress("DEPRECATION")
        ContextCompat.registerReceiver(this, systemButtons, IntentFilter(Intent.ACTION_CLOSE_SYSTEM_DIALOGS), ContextCompat.RECEIVER_EXPORTED)
        normalSoftInput = window.attributes.softInputMode
        enableEdgeToEdge()
        setContent {
            val hideInRecents by vm.hideInRecents.collectAsState()
            LaunchedEffect(hideInRecents) { applySecure(hideInRecents) }
            val lockedNow = vm.locked.collectAsState().value && vm.onboarded.collectAsState().value
            val focusManager = LocalFocusManager.current
            // While locked: nothing may hold the keyboard (it used to pop up over the PIN pad).
            LaunchedEffect(lockedNow) {
                if (lockedNow) focusManager.clearFocus(force = true)
                applyLockInput(lockedNow)
            }
            // Open panels/dialogs hide while the lock or the cover shows (checked again in case one opens meanwhile).
            LaunchedEffect(lockedNow, hideInRecents, inFront.value) {
                refreshShield()
                while (shieldWanted()) {
                    delay(300)
                    refreshShield()
                }
            }
            val theme by vm.theme.collectAsState()
            val followPhone by vm.followPhone.collectAsState()
            val privacy by vm.privacy.collectAsState()
            val onboarded by vm.onboarded.collectAsState()
            val locked by vm.locked.collectAsState()
            val biometric by vm.biometric.collectAsState()
            val target = effectiveTheme(theme, followPhone, isSystemInDarkTheme())
            val dark = styleOf(target).dark

            // Keep status/navigation bar icons readable on light and dark themes.
            LaunchedEffect(dark) {
                val style = if (dark) SystemBarStyle.dark(Color.TRANSPARENT)
                else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
            }

            // Crossfade for theme / hide changes (and language, whose picture survives the restart):
            // the screen is drawn into a layer; on a change we keep a picture of the old look,
            // apply the new one underneath, then fade the picture out.
            val layer = rememberGraphicsLayer()
            val grab: suspend () -> ImageBitmap? = { runCatching { layer.toImageBitmap() }.getOrNull() }
            var shownTheme by remember { mutableStateOf(target) }
            var shownPrivacy by remember { mutableStateOf(privacy) }
            val startShot = remember { ScreenTransition.takeRecent() }
            var overlay by remember { mutableStateOf(startShot) }
            val fade = remember { Animatable(if (startShot != null) 1f else 0f) }
            LaunchedEffect(Unit) {
                if (startShot != null) {
                    fade.animateTo(0f, tween(550))
                    overlay = null
                }
            }
            LaunchedEffect(target, privacy) {
                if (target == shownTheme && privacy == shownPrivacy) return@LaunchedEffect
                val themeChanged = target != shownTheme
                val shot = grab()
                if (shot != null) {
                    overlay = shot
                    fade.snapTo(1f)
                }
                shownTheme = target
                shownPrivacy = privacy
                if (shot != null) {
                    fade.animateTo(0f, tween(if (themeChanged) 500 else 320))
                    overlay = null
                }
            }

            WalletTheme(styleOf(shownTheme), shownPrivacy) {
                val rowLayout = vm.rowTitle.collectAsState().value to vm.rowSubtitle.collectAsState().value
                val categorySort = vm.categorySort.collectAsState().value to vm::setCategorySort
                val showMain = vm.showMainEquivalent.collectAsState().value
                CompositionLocalProvider(
                    LocalScreenGrab provides grab, LocalPrivacyToggle provides vm::togglePrivacy, app.wallettracker.ui.LocalRowLayout provides rowLayout,
                    app.wallettracker.ui.LocalCategorySort provides categorySort, app.wallettracker.ui.LocalShowMain provides showMain,
                ) {
                    Box(Modifier.fillMaxSize()) {
                        Surface(
                            color = MaterialTheme.colorScheme.background,
                            modifier = Modifier.fillMaxSize().drawWithContent {
                                layer.record { this@drawWithContent.drawContent() }
                                drawLayer(layer)
                            },
                        ) {
                            Box {
                                // The app's own number pad docks under the screens when an amount is typed.
                                app.wallettracker.ui.KeypadHost {
                                    Crossfade(onboarded, label = "root") { done ->
                                        if (done) AppNav(vm) else OnboardingScreen(vm)
                                    }
                                }
                                // "Everything is in order" with the big tick, after setup or a backup restore.
                                // (Under the lock and the privacy cover; the last value is kept while it fades out.)
                                val celebration by vm.celebration.collectAsState()
                                var shownCelebration by remember { mutableStateOf<Celebration?>(null) }
                                if (celebration != null) shownCelebration = celebration
                                AnimatedVisibility(celebration != null, enter = fadeIn(tween(220)), exit = fadeOut(tween(320))) {
                                    shownCelebration?.let { DoneScreen(it, onClose = vm::dismissCelebration) }
                                }
                                // The lock appears instantly (no fade-in, which let amounts show through for a moment).
                                AnimatedVisibility(onboarded && locked, enter = EnterTransition.None, exit = fadeOut()) {
                                    // Fingerprint asked only once the app is really in front (not while in recent apps).
                                    LockScreen(vm.pinLength, biometric, vm::checkPin, vm::unlock, active = inFront.value)
                                }
                            }
                        }
                        overlay?.let { shot ->
                            Image(
                                shot, contentDescription = null, contentScale = ContentScale.FillBounds,
                                modifier = Modifier.matchParentSize().graphicsLayer { alpha = fade.value },
                            )
                        }
                        // Privacy cover: in recent apps Android shows the app LIVE (not a saved picture),
                        // so "secure window" alone isn't enough. Whenever the app is not the one in front,
                        // a plain logo screen covers everything. A tap removes it (safety net).
                        if (hideInRecents && !inFront.value) PrivacyCover(onTap = { leftByButton = false; updateFront("tap on cover") })
                    }
                }
            }
        }
    }

    // ----- "is the app the one in front?" (drives the privacy cover) -----
    private val inFront = mutableStateOf(true)
    private var resumed = false
    private var topResumed = true
    /** The square (recent apps) or Home button was pressed while the app was showing. */
    private var leftByButton = false
    /** After that press, the app lost focus (recent apps opened); getting it back = the user is back. */
    private var lostFocusSinceButton = false
    private var normalSoftInput = 0

    private fun updateFront(why: String) {
        inFront.value = resumed && topResumed && !leftByButton
        Log.i(TAG, "$why -> front=${inFront.value} (resumed=$resumed top=$topResumed button=$leftByButton)")
        refreshShield()
    }

    private fun shieldWanted() =
        (vm.hideInRecents.value && !inFront.value) || (vm.locked.value && vm.onboarded.value)

    private fun refreshShield() {
        if (shieldWanted()) WindowShield.hideOthers(window.decorView) else WindowShield.restore()
    }

    /** Locked: the keyboard stays down whatever had focus; unlocked: back to normal. */
    private fun applyLockInput(locked: Boolean) {
        val state = WindowManager.LayoutParams.SOFT_INPUT_MASK_STATE
        window.setSoftInputMode(
            if (locked) (normalSoftInput and state.inv()) or WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN
            else normalSoftInput
        )
        if (locked) WindowCompat.getInsetsController(window, window.decorView).hide(WindowInsetsCompat.Type.ime())
    }

    /**
     * The square button does NOT pause the app: Android keeps it running live inside the
     * recent-apps view (checked on the phone, 2026-11-18), so no lifecycle call arrives. What
     * does arrive is the system's "close system dialogs" broadcast, with reason "recentapps"
     * (or "homekey" for Home), the moment the button is pressed.
     */
    private val systemButtons = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val reason = intent.getStringExtra("reason")
            if (reason == "recentapps" || reason == "homekey") {
                if (!leftByButton) lostFocusSinceButton = !hasWindowFocus()
                leftByButton = true
                // Leaving through recent apps counts as leaving: the PIN is asked again on return.
                vm.lockNow()
            }
            updateFront("closeSystemDialogs reason=$reason")
        }
    }

    override fun onResume() {
        super.onResume()
        resumed = true
        topResumed = true
        leftByButton = false
        updateFront("onResume")
    }

    override fun onPause() {
        super.onPause()
        resumed = false
        leaving("onPause")
        updateFront("onPause")
    }

    /** Lost when another app takes over, even if the app stays visible. */
    override fun onTopResumedActivityChanged(isTopResumedActivity: Boolean) {
        super.onTopResumedActivityChanged(isTopResumedActivity)
        topResumed = isTopResumedActivity
        if (!isTopResumedActivity) leaving("topResumed=false")
        updateFront("topResumed=$isTopResumedActivity")
    }

    /**
     * The app stops being the one in front. On this phone (log of 26 Nov 2026) the square button often
     * just pauses the app, with no "recentapps" broadcast and no stop, so the PIN was not asked on return.
     * Now any pause locks, except a restart for rotation/language and the app's own pickers/permission asks.
     */
    private fun leaving(why: String) {
        if (isChangingConfigurations) return
        if (vm.expectingOwnActivity()) { Log.i(TAG, "$why: own picker/permission, no lock"); return }
        vm.lockNow()
    }

    /**
     * Back from recent apps by tapping the app's tile: Android only gives the focus back (checked
     * on the phone: no resume call), so focus returning after the button press removes the cover.
     */
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (!hasFocus) {
            if (leftByButton) lostFocusSinceButton = true
        } else {
            if (resumed && !topResumed) topResumed = true
            if (leftByButton && lostFocusSinceButton) leftByButton = false
        }
        updateFront("focus=$hasFocus")
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(systemButtons) }
        super.onDestroy()
    }

    private fun applySecure(on: Boolean) {
        if (on) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
    }

    override fun onStart() {
        super.onStart()
        vm.onAppStart()
    }

    override fun onStop() {
        super.onStop()
        // Rotating the phone or changing language restarts the screen: that's not "leaving the app".
        if (!isChangingConfigurations) vm.onAppStop()
        // Locked now: drop any typing focus and hide open panels before the app can be seen again
        // (the screen itself isn't redrawn until the app is back).
        if (vm.locked.value && vm.onboarded.value) {
            window.decorView.findFocus()?.clearFocus()
            applyLockInput(true)
        }
        refreshShield()
    }
}
