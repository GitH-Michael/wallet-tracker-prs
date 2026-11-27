package app.wallettracker.ui

import android.os.SystemClock
import android.view.View
import android.view.inspector.WindowInspector
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.wallettracker.R
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.launch

/**
 * Smooth changes: before the look changes (theme, hidden amounts, language), the app takes a
 * picture of the screen, applies the change underneath and fades the picture away (a crossfade).
 *
 * A language change restarts the screen, so its picture is kept here for the new screen to fade out.
 */
object ScreenTransition {
    private var pending: ImageBitmap? = null
    private var pendingAt = 0L

    fun keep(shot: ImageBitmap?) {
        pending = shot
        pendingAt = SystemClock.elapsedRealtime()
    }

    /** The picture taken just before a language change, if it is recent (otherwise it's stale). */
    fun takeRecent(): ImageBitmap? {
        val shot = pending.takeIf { SystemClock.elapsedRealtime() - pendingAt < 3_000 }
        pending = null
        return shot
    }
}

/**
 * Hides the app's other windows (open panels, dialogs, menus) while the lock or the privacy cover
 * is showing. They float above the main screen, so the cover and the lock can't hide them on their
 * own (and a search field in one of them could pop the keyboard up over the PIN pad).
 * A hidden window can't be seen, touched or focused; afterwards it comes back exactly as it was.
 */
object WindowShield {
    private val hidden = mutableMapOf<View, Int>()

    fun hideOthers(main: View) {
        for (v in WindowInspector.getGlobalWindowViews()) {
            if (v === main || hidden.containsKey(v) || v.visibility != View.VISIBLE) continue
            hidden[v] = v.visibility
            v.visibility = View.INVISIBLE
        }
    }

    fun restore() {
        if (hidden.isEmpty()) return
        for ((v, vis) in hidden) if (v.isAttachedToWindow) v.visibility = vis
        hidden.clear()
    }
}

/** Plain screen with the logo, shown over everything while the app isn't in front (recent apps). */
@Composable
fun PrivacyCover(onTap: (() -> Unit)? = null) {
    Box(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
            // Takes every touch, so nothing underneath can be tapped while it shows.
            .pointerInput(onTap) { detectTapGestures { onTap?.invoke() } },
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Icons.Rounded.AccountBalanceWallet, null, Modifier.size(72.dp), tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(12.dp))
            Text(stringResource(R.string.app_name), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
        }
    }
}

/** Takes a picture of the current screen (provided by the app's root). */
val LocalScreenGrab = staticCompositionLocalOf<suspend () -> ImageBitmap?> { { null } }

/** Changes the app language with a crossfade instead of a jump. "" = automatic. */
@Composable
fun rememberLanguageSetter(): (String) -> Unit {
    val ctx = LocalContext.current
    val grab = LocalScreenGrab.current
    val scope = rememberCoroutineScope()
    return { tag ->
        if (tag != AppLanguage.current(ctx)) {
            scope.launch {
                ScreenTransition.keep(grab())
                AppLanguage.set(ctx, tag)
            }
        }
    }
}
