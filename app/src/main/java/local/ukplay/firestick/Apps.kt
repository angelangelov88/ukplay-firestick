package local.ukplay.firestick

import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import java.net.HttpURLConnection
import java.net.URL

// Opens a channel or programme in its broadcaster's app (BBC iPlayer, ITVX, Channel 4,
// Sky News), or that app's Appstore page when it isn't installed.
object Apps {

    // The installed app whose name contains appName (ignoring case), or null.
    // TV apps (leanback launcher) are checked first, then phone-style ones.
    fun findPackage(context: Context, appName: String): String? {
        val pm = context.packageManager
        STORE_PACKAGES[appName]?.let { known ->
            if (pm.getLeanbackLaunchIntentForPackage(known) != null || pm.getLaunchIntentForPackage(known) != null) return known
        }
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

    // A link that finds a programme in its app, for one with no catch-up link; "" when the
    // app has none (ITVX: its own search can't be opened from outside). Reads the network
    // (Channel 4), so call it off the main thread.
    // BBC iPlayer: its search page with one word typed in. Its links allow no spaces, so
    //   the title's first word of 4 or more letters (A Place in the Sun → PLACE).
    // Channel 4: the show's page, channel4.com/programmes/<title as a slug>, if that exists.
    fun searchLink(channel: Channel, title: String): String = when (channel.appName) {
        "BBC iPlayer" -> {
            val words = title.uppercase().split(Regex("[^A-Z0-9]+")).filter { it.isNotEmpty() }
            val word = words.firstOrNull { it.length >= 4 } ?: words.maxByOrNull { it.length }
            if (word == null) "" else Channels.IPLAYER_TV_APP + "?deeplink=tv/search/" + word
        }
        "Channel 4" -> {
            val slug = title.lowercase().replace("&", "and").replace(Regex("['’]"), "")
                .replace(Regex("[^a-z0-9]+"), "-").trim('-')
            val link = "https://www.channel4.com/programmes/$slug"
            if (slug.isNotEmpty() && exists(link)) link else ""
        }
        else -> ""
    }

    private fun exists(link: String): Boolean =
        try {
            val connection = URL(link).openConnection() as HttpURLConnection
            connection.requestMethod = "HEAD"
            connection.connectTimeout = 5000
            connection.readTimeout = 5000
            val code = connection.responseCode
            connection.disconnect()
            code == 200
        } catch (_: Exception) {
            false
        }

    // The Appstore packages of the apps ukPLAY opens, for their Appstore pages. The
    // Appstore's search link (amzn://apps/android?s=…) does nothing on Fire OS 8, so an
    // app without a known package gets a message instead.
    private val STORE_PACKAGES = mapOf(
        "BBC iPlayer" to "uk.co.bbc.iplayer",
        "ITVX" to "air.ITVMobilePlayer",
        "Channel 4" to "com.channel4.ondemand",
        "Sky News" to "com.onemainstream.skynews.android",
    )

    // The app's own Appstore page, with its Download button, so it can be installed.
    private fun openStore(context: Context, appName: String): String? {
        val notInstalled = "$appName isn't installed. Find it in the Appstore: Search, then type $appName."
        val pkg = STORE_PACKAGES[appName] ?: return notInstalled
        val store = Intent(Intent.ACTION_VIEW, Uri.parse("amzn://apps/android?p=$pkg"))
        return if (start(context, store)) null else notInstalled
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
