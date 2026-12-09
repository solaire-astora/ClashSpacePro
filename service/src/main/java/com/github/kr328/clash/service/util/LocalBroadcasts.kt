package com.github.kr328.clash.service.util

import android.content.Intent
import android.content.IntentFilter
import android.os.Process
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Delivers the app's own broadcasts to receivers in the sending process directly.
 *
 * Swan port: PICO OS 6.3 can hold broadcasts to an app process indefinitely ("not runnable
 * because INFINITE_DEFER", reason mBroadcastConsumerDeferApply), the `:background` process
 * included. The service signals itself this way (profile changed, override changed, profile
 * loaded), so a held broadcast left a profile switch or mode change unapplied. Senders in
 * the same process now reach those receivers at once; other processes still get the system
 * broadcast, which carries [EXTRA_ORIGIN_PID] so the sending process can skip its copy.
 */
object LocalBroadcasts {
    const val EXTRA_ORIGIN_PID = "com.github.kr328.clash.extra.ORIGIN_PID"

    class Registration internal constructor(
        internal val filter: IntentFilter,
        internal val receiver: (Intent) -> Unit,
    )

    private val registrations = CopyOnWriteArrayList<Registration>()

    fun register(filter: IntentFilter, receiver: (Intent) -> Unit): Registration =
        Registration(filter, receiver).also { registrations.add(it) }

    fun unregister(registration: Registration) {
        registrations.remove(registration)
    }

    /** Marks [intent] as sent by this process and hands it to this process's receivers. */
    fun dispatch(intent: Intent) {
        intent.putExtra(EXTRA_ORIGIN_PID, Process.myPid())
        registrations.forEach {
            if (it.filter.matchAction(intent.action)) it.receiver(Intent(intent))
        }
    }

    /** True for a system-delivered copy of a broadcast this process already dispatched. */
    fun isFromThisProcess(intent: Intent): Boolean =
        intent.getIntExtra(EXTRA_ORIGIN_PID, -1) == Process.myPid()
}
