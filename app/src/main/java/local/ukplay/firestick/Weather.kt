package local.ukplay.firestick

import android.content.Context
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.roundToInt

// The temperature in the main town of the chosen region (see Regions), shown with the clock
// in the guide and the player, from Open-Meteo (no sign-up needed). It checks again every
// 15 minutes, for as long as the app is open, and at once when the region changes.
object Weather {

    // For example "7°C", or "" until the first reading.
    @Volatile
    var temperature = ""
        private set

    private var thread: Thread? = null

    @Synchronized
    fun start(context: Context) {
        if (thread != null) return
        val app = context.applicationContext
        val worker = Thread {
            while (true) {
                try {
                    val region = Regions.current(app)
                    val json = JSONObject(download("https://api.open-meteo.com/v1/forecast?latitude=${region.latitude}&longitude=${region.longitude}&current=temperature_2m"))
                    val celsius = json.getJSONObject("current").getDouble("temperature_2m")
                    temperature = "${celsius.roundToInt()}°C"
                } catch (_: Exception) {
                    // No internet or an odd reply: try again next time.
                }
                try {
                    Thread.sleep(15 * 60 * 1000L)
                } catch (_: InterruptedException) {
                    // regionChanged: read again now.
                }
            }
        }
        worker.isDaemon = true
        worker.start()
        thread = worker
    }

    // After the region changes: the old town's temperature goes, and the new one is read.
    @Synchronized
    fun regionChanged() {
        temperature = ""
        thread?.interrupt()
    }

    private fun download(url: String): String {
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 30000
            connection.readTimeout = 30000
            return connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }
}
