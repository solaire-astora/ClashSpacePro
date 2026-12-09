package com.github.kr328.clash.spatial

import android.content.Context
import com.github.kr328.clash.R
import com.github.kr328.clash.core.model.FetchStatus

/** One line for the core's download/verify progress of a profile import or update. */
fun FetchStatus.describe(context: Context): String = when (action) {
    // args[0] is only the host, never the full URL (which may carry a token).
    FetchStatus.Action.FetchConfiguration ->
        context.getString(R.string.fetch_configuration, args.firstOrNull().orEmpty())
    // progress is the 0-based index of the provider being downloaded.
    FetchStatus.Action.FetchProviders ->
        context.getString(R.string.fetch_provider, args.firstOrNull().orEmpty(), progress + 1, max)
    FetchStatus.Action.Verifying -> context.getString(R.string.fetch_verifying)
    FetchStatus.Action.SubscriptionInfo -> ""
}
