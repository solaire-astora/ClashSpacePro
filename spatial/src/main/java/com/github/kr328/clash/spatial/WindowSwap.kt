package com.github.kr328.clash.spatial

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.os.bundleOf
import androidx.lifecycle.compose.LifecycleStartEffect
import com.github.kr328.clash.MainActivity
import com.github.kr328.clash.common.log.Log
import com.github.kr328.clash.remote.StatusClient
import com.github.kr328.clash.spatial.toggle.TOGGLE_CARD_ID
import com.pico.spatial.ui.platform.containers.openWindowContainer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.lang.ref.WeakReference

/*
 * The main window collapses into the toggle card and the card expands back into the main
 * window (docs/design/compact-main-window.md, option C-2). Only one of the two is shown at
 * a time: each hides the other when it comes up.
 *
 * PICO OS force-stops the package, VPN included, when the close button closes the app's last
 * container, but a hidden (background) container still counts. So instead of resizing one
 * window, the two containers swap: one is shown, the other hidden. While the VPN runs both
 * exist, and closing the visible one leaves the other.
 *
 * Hiding uses Activity.moveTaskToBack: the SDK's minimizeWindowContainer and
 * restoreWindowContainer (6.3.4) throw "There is no stage open" outside Full Space. PICO OS
 * turns a task moved to the back into a hidden container, and starting the task's activity
 * again shows it.
 *
 * The Dock lists the app's containers, hidden ones too, and tapping the icon shows a hidden
 * one. The card runs in its own activity (ToggleCardActivity) whose manifest entry carries
 * PICO system UI's excludeRunning meta-data, so the Dock lists only the main window: one
 * entry, not two. That changes only the Dock: the system still counts the card when the
 * close button asks to force-stop the app's last container.
 *
 * When the user closes the visible window and the VPN is not running, the hidden one is
 * closed as well: a hidden main window would keep the app in the Dock with nothing on
 * screen, and a hidden card would keep the process alive for nothing.
 */

/** Id of the default container; must match pico.spatial.windowcontainer.id in the manifest. */
const val MAIN_ID = "Main"

/** How long a swap waits for the other window to show before hiding this one. */
private const val SWAP_TIMEOUT_MS = 3_000L

/** Bundle key of a new card: hide it as soon as it opens (it only keeps the app open). */
const val EXTRA_START_HIDDEN = "start_hidden"

/**
 * Which windows are up, as seen by the UI process (all windows run in it). Set from each
 * window's composition and lifecycle: "started" means shown, not hidden.
 */
object WindowStates {
    val mainStarted = MutableStateFlow(false)
    val cardOpen = MutableStateFlow(false)
    val cardStarted = MutableStateFlow(false)

    /** The main window's activity while the main window exists (shown or hidden). */
    @Volatile
    var main: WeakReference<Activity>? = null

    /** The card's activity while the card exists (shown or hidden). */
    @Volatile
    var card: WeakReference<Activity>? = null

    val cardExists: Boolean
        get() = card?.get()?.let { !it.isFinishing && !it.isDestroyed } == true
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/** Hides the window of this activity; it stays open, so it still counts as one of the app's. */
private fun Activity.hideWindow() {
    moveTaskToBack(true)
}

/** Outlives the windows: the follow-up of a window the user closed runs after it is gone. */
private val closeScope = MainScope()

/**
 * Called when the window of [closed] goes away. If the user closed it (close button, Back),
 * the VPN is not running and the other window [partner] is hidden, closes [partner] too:
 * otherwise the app stays in the Dock with nothing on screen. While the VPN runs, or when its
 * state cannot be read, the hidden window stays, because it keeps the app and the VPN alive.
 *
 * @param partnerShown whether [partner] is shown; read again after the VPN check.
 */
private fun closeHiddenPartner(
    closed: Activity?,
    partner: Activity?,
    partnerShown: () -> Boolean,
) {
    if (closed == null || !closed.isFinishing || closed.isChangingConfigurations) return
    if (partner == null || partner.isFinishing || partner.isDestroyed || partnerShown()) return

    val context = closed.applicationContext
    closeScope.launch {
        val running = withContext(Dispatchers.IO) { StatusClient(context).queryRunning() }
        if (running != false) return@launch
        if (partner.isFinishing || partner.isDestroyed || partnerShown()) return@launch

        Log.i("Window ${closed.javaClass.simpleName} closed while stopped: closing the hidden ${partner.javaClass.simpleName}")
        partner.finishAndRemoveTask()
    }
}

/** Shows the toggle card: brings it back when hidden, creates it when it does not exist. */
private fun Context.showToggleCard() {
    // With a tag the window is reused: opening it again brings the existing one to the front.
    openWindowContainer(TOGGLE_CARD_ID, TOGGLE_CARD_ID)
}

/** Creates the toggle card hidden, only to keep the app open. */
private fun Context.openHiddenToggleCard() {
    openWindowContainer(TOGGLE_CARD_ID, TOGGLE_CARD_ID, bundleOf(EXTRA_START_HIDDEN to true))
}

/**
 * Shows the main window the way the launcher icon does: brings it back when hidden, opens a
 * new one when it was closed.
 */
private fun Context.showMainWindow() {
    startActivity(
        Intent(this, MainActivity::class.java)
            .setAction(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    )
}

/**
 * Main window side of the swap. Call from the main window's content.
 *
 * @param running whether the VPN runs, as the main window sees it.
 * @return the action of the main window's collapse button.
 */
@Composable
fun rememberMainWindowSwap(running: Boolean): () -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    DisposableEffect(context) {
        val activity = context.findActivity()
        WindowStates.main = activity?.let(::WeakReference)
        onDispose {
            closeHiddenPartner(activity, WindowStates.card?.get()) {
                WindowStates.cardStarted.value
            }
            if (WindowStates.main?.get() === activity) {
                WindowStates.main = null
            }
        }
    }

    // One window at a time: whenever the main window shows (launch, launcher icon, the VPN
    // notification, expand), the card is hidden again.
    LifecycleStartEffect(Unit) {
        WindowStates.mainStarted.value = true
        if (WindowStates.cardStarted.value) {
            WindowStates.card?.get()?.hideWindow()
        }
        onStopOrDispose { WindowStates.mainStarted.value = false }
    }

    // While the VPN runs, the card must exist, so that closing this window never closes the
    // app's last container. It is created hidden (only one of the two windows shows at a
    // time; the card comes up when the user collapses this window), also when the user
    // closed it and this window shows again.
    val cardOpen by WindowStates.cardOpen.collectAsState()
    val mainShown by WindowStates.mainStarted.collectAsState()
    LaunchedEffect(running, cardOpen, mainShown) {
        if (running && mainShown && !cardOpen && !WindowStates.cardExists) {
            context.openHiddenToggleCard()
        }
    }

    return remember(context, scope) {
        {
            scope.launch {
                context.showToggleCard()
                // Hide this window only once the card shows: the app always keeps a visible
                // window, and a new card is placed next to this window while it is there.
                val shown = withTimeoutOrNull(SWAP_TIMEOUT_MS) {
                    WindowStates.cardStarted.first { it }
                }
                if (shown != null) {
                    context.findActivity()?.hideWindow()
                }
            }
        }
    }
}

/**
 * Toggle card side of the swap. Call from the card's content.
 *
 * @param startHidden the card was opened only to keep the app open ([EXTRA_START_HIDDEN]).
 * @return the action of the card's expand button.
 */
@Composable
fun rememberToggleCardSwap(startHidden: Boolean): () -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    DisposableEffect(context) {
        val activity = context.findActivity()
        WindowStates.card = activity?.let(::WeakReference)
        WindowStates.cardOpen.value = true
        onDispose {
            closeHiddenPartner(activity, WindowStates.main?.get()) {
                WindowStates.mainStarted.value
            }
            if (WindowStates.card?.get() === activity) {
                WindowStates.card = null
                WindowStates.cardOpen.value = false
            }
        }
    }

    var hidePending by rememberSaveable { mutableStateOf(startHidden) }
    LaunchedEffect(hidePending) {
        if (hidePending) {
            context.findActivity()?.hideWindow()
            hidePending = false
        }
    }

    // One window at a time, as on the main window's side: whenever the card shows, the main
    // window is hidden. Not while a card created hidden is still being hidden: its first start
    // is not a show.
    LifecycleStartEffect(Unit) {
        WindowStates.cardStarted.value = true
        if (!hidePending && WindowStates.mainStarted.value) {
            WindowStates.main?.get()?.hideWindow()
        }
        onStopOrDispose { WindowStates.cardStarted.value = false }
    }

    return remember(context, scope) {
        {
            scope.launch {
                context.showMainWindow()
                // The main window hides the card when it starts; this covers a main window
                // that was already showing.
                val shown = withTimeoutOrNull(SWAP_TIMEOUT_MS) {
                    WindowStates.mainStarted.first { it }
                }
                if (shown != null && WindowStates.cardStarted.value) {
                    context.findActivity()?.hideWindow()
                }
            }
        }
    }
}
