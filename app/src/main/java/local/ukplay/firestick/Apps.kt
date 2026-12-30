package local.ukplay.firestick

import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri

// Opens a channel or programme in its broadcaster's app (BBC iPlayer, ITVX, Channel 4),
// or that app's Appstore page when it isn't installed.
object Apps {

    // The installed app whose name contains appName (ignoring case), or null.
    // TV apps (leanback launcher) are checked first, then phone-style ones.
    fun findPackage(context: Context, appName: String): String? {
        val pm = context.packageManager
        for (category in listOf(Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER)) {
            val query = Intent(Intent.ACTION_MAIN).addCategory(category)
            for (info in pm.queryIntentActivities(query, 0)) {
                val label = info.loadLabel(pm).toString()
                if (label.contains(appName, ignoreCase = true)) return info.activityInfo.packageName
            }
        }
        return null
    }

    // Opens link (a channel's live link, or a catch-up link) in the channel's app; with
    // link "" just the app. Returns a short message for the screen when nothing could be
    // opened, else null.
    fun open(context: Context, channel: Channel, link: String): String? {
        val pkg = findPackage(context, channel.appName) ?: return openStore(context, channel.appName)
        val pm = context.packageManager
        val launch = pm.getLeanbackLaunchIntentForPackage(pkg) ?: pm.getLaunchIntentForPackage(pkg)
        if (link.isNotEmpty()) {
            // Apps that declare the link's website (ITVX: itv.com) take it as it is.
            if (start(context, Intent(Intent.ACTION_VIEW, Uri.parse(link)).setPackage(pkg))) return null
            // iPlayer declares none, but its start screen reads the link it is given.
            val component: ComponentName? = launch?.component
            if (component != null &&
                start(context, Intent(Intent.ACTION_VIEW, Uri.parse(link)).setComponent(component))
            ) {
                return null
            }
        }
        if (launch != null && start(context, launch)) return null
        return "Couldn't open ${channel.appName}."
    }

    // The Appstore's search for appName, so it can be installed.
    private fun openStore(context: Context, appName: String): String? {
        val store = Intent(Intent.ACTION_VIEW, Uri.parse("amzn://apps/android?s=" + Uri.encode(appName)))
        if (start(context, store)) return null
        return "$appName isn't installed. Install it from the Appstore."
    }

    private fun start(context: Context, intent: Intent): Boolean =
        try {
            context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            true
        } catch (_: ActivityNotFoundException) {
            false
        } catch (_: SecurityException) {
            false
        }
}
