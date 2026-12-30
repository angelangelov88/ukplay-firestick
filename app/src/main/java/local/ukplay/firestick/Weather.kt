package local.ukplay.firestick

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.roundToInt

// The temperature in Huntingdon, shown with the clock in the guide and the player, from
// Open-Meteo (no sign-up needed). It checks again every 15 minutes, for as long as the
// app is open.
object Weather {
    // Huntingdon, Cambridgeshire.
    private const val LATITUDE = "52.33"
    private const val LONGITUDE = "-0.18"

    // For example "7°C", or "" until the first reading.
    @Volatile
    var temperature = ""
        private set

    private var started = false

    @Synchronized
    fun start() {
        if (started) return
        started = true
        val thread = Thread {
            while (true) {
                try {
                    val json = JSONObject(download("https://api.open-meteo.com/v1/forecast?latitude=$LATITUDE&longitude=$LONGITUDE&current=temperature_2m"))
                    val celsius = json.getJSONObject("current").getDouble("temperature_2m")
                    temperature = "${celsius.roundToInt()}°C"
                } catch (_: Exception) {
                    // No internet or an odd reply: try again next time.
                }
                Thread.sleep(15 * 60 * 1000L)
            }
        }
        thread.isDaemon = true
        thread.start()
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
