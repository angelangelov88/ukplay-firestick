package local.ukplay.firestick

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

// New versions of ukPLAY, from the GitHub releases (made by .github/workflows/release.yml).
// The guide asks GitHub for the newest release at most every 12 hours; if it is newer than
// this copy, the guide's top bar says so and Settings → Updates offers to install it.
// Installing downloads the APK into an Android install session; Fire TV then shows its own
// "Install" screen, and keeps ukPLAY's settings and history.
// The repository must be public: GitHub answers "not found" for a private one, and ukPLAY
// then quietly finds no update.
object Updates {

    data class Release(val version: String, val apkUrl: String)

    const val ACTION_INSTALLED = "local.ukplay.firestick.INSTALL_STATUS"
    private const val LATEST = "https://api.github.com/repos/angelangelov88/ukplay-firestick/releases/latest"
    private const val APK_NAME = "ukplay-firestick.apk"
    private const val EVERY = 12 * 60 * 60 * 1000L
    private const val PREFS = "updates"

    // The newest release if it's newer than this copy, else null. Kept between starts.
    @Volatile
    var available: Release? = null
        private set

    // True when GitHub's last answer was "not found": the repository is private (or gone).
    @Volatile
    var notFound = false
        private set

    @Volatile
    private var checking = false

    val installed: String get() = BuildConfig.VERSION_NAME

    // Reads the last answer, then asks GitHub again if it is due (or [now] is true).
    // [done] runs on the checking thread, with true if GitHub answered.
    fun check(context: Context, now: Boolean = false, done: (Boolean) -> Unit = {}) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val version = prefs.getString("version", null)
        val url = prefs.getString("url", null)
        available = if (version != null && url != null && isNewer(version, installed)) Release(version, url) else null
        if (checking || (!now && System.currentTimeMillis() - prefs.getLong("checkedAt", 0L) < EVERY)) return
        checking = true
        Thread {
            val ok = try {
                val latest = latest()
                prefs.edit()
                    .putLong("checkedAt", System.currentTimeMillis())
                    .putString("version", latest?.version)
                    .putString("url", latest?.apkUrl)
                    .apply()
                available = latest?.takeIf { isNewer(it.version, installed) }
                true
            } catch (_: Exception) {
                false
            } finally {
                checking = false
            }
            done(ok)
        }.start()
    }

    // The latest release with its APK, or null if there is none (or the repo is private).
    private fun latest(): Release? {
        val connection = URL(LATEST).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 30000
            connection.readTimeout = 30000
            connection.setRequestProperty("Accept", "application/vnd.github+json")
            connection.setRequestProperty("User-Agent", "ukPLAY")
            notFound = connection.responseCode == 404
            if (notFound) return null
            val json = JSONObject(connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() })
            val version = json.getString("tag_name").removePrefix("v")
            val assets = json.getJSONArray("assets")
            for (at in 0 until assets.length()) {
                val asset = assets.getJSONObject(at)
                if (asset.getString("name") == APK_NAME) return Release(version, asset.getString("browser_download_url"))
            }
            return null
        } finally {
            connection.disconnect()
        }
    }

    // "1.18" is newer than "1.9": compared number by number.
    fun isNewer(version: String, than: String): Boolean {
        val a = version.split('.').map { it.toIntOrNull() ?: 0 }
        val b = than.split('.').map { it.toIntOrNull() ?: 0 }
        for (at in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(at) { 0 }
            val y = b.getOrElse(at) { 0 }
            if (x != y) return x > y
        }
        return false
    }

    // Downloads [release] into an install session and hands it to Fire TV, which asks the
    // user to confirm. The result arrives as an ACTION_INSTALLED broadcast (see
    // SettingsActivity). [progress] gets 0–100 while downloading. Runs on the calling thread.
    fun install(context: Context, release: Release, progress: (Int) -> Unit) {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
        params.setAppPackageName(context.packageName)
        val sessionId = installer.createSession(params)
        val session = installer.openSession(sessionId)
        try {
            val connection = URL(release.apkUrl).openConnection() as HttpURLConnection
            try {
                connection.connectTimeout = 30000
                connection.readTimeout = 60000
                connection.setRequestProperty("User-Agent", "ukPLAY")
                val size = connection.contentLength.toLong()
                session.openWrite(APK_NAME, 0, size).use { out ->
                    connection.inputStream.use { input ->
                        val buffer = ByteArray(64 * 1024)
                        var total = 0L
                        var shown = -1
                        while (true) {
                            val read = input.read(buffer)
                            if (read < 0) break
                            out.write(buffer, 0, read)
                            total += read
                            if (size > 0) {
                                val percent = (total * 100 / size).toInt()
                                if (percent != shown) {
                                    shown = percent
                                    progress(percent)
                                }
                            }
                        }
                    }
                    session.fsync(out)
                }
            } finally {
                connection.disconnect()
            }
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
            val intent = Intent(ACTION_INSTALLED).setPackage(context.packageName)
            val pending = PendingIntent.getBroadcast(context, sessionId, intent, flags)
            session.commit(pending.intentSender)
        } catch (e: Exception) {
            session.abandon()
            throw e
        } finally {
            session.close()
        }
    }
}
