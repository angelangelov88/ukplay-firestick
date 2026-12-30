package local.ukplay.firestick

// One channel in the guide.
// serviceIds: its ids in the Freeview guide feed (see Guide), HD first, except ITV1, whose HD
// service carries Meridian news here, not Anglia. The first one
// that has programmes is used. These are the Cambs & Beds ones.
// stream: the address from streams.properties, or "" to use the broadcaster's app.
// appName: the app's name as the Fire TV shows it, matched ignoring case; also what the
// Appstore is searched for when the app isn't installed.
// liveLink: opened in that app, it goes straight to the channel live (see Apps).
data class Channel(
    val name: String,
    val serviceIds: List<String>,
    val stream: String,
    val appName: String,
    val liveLink: String,
)

object Channels {
    // iPlayer on Fire TV is a frame around this BBC web app; a "deeplink" added to it
    // opens a channel or programme. The live links are the ones the Fire TV's own live
    // guide uses (prod.ftvpartnercontent.com/bbc/live-tv/v1/config.json).
    const val IPLAYER_TV_APP = "https://www.live.bbctvapps.co.uk/tap/iplayer"

    private fun iplayerLive(service: String) =
        "$IPLAYER_TV_APP?deeplink=tv/playback/urn:bbc:iplayer:service:$service/live"

    // The order of the guide: as on Freely and Freeview, except ITV2 next to ITV1.
    val ALL = listOf(
        Channel("BBC One", listOf("17549", "4173"), BuildConfig.STREAM_BBC_ONE, "BBC iPlayer", iplayerLive("bbc_one")),
        Channel("BBC Two", listOf("17472", "4287"), BuildConfig.STREAM_BBC_TWO, "BBC iPlayer", iplayerLive("bbc_two")),
        Channel("ITV1", listOf("8258", "17603"), BuildConfig.STREAM_ITV1, "ITVX", "https://www.itv.com/watch?channel=itv"),
        Channel("ITV2", listOf("8325"), BuildConfig.STREAM_ITV2, "ITVX", "https://www.itv.com/watch?channel=itv2"),
        Channel("Channel 4", listOf("17664", "8384"), BuildConfig.STREAM_CHANNEL4, "Channel 4", "https://www.channel4.com/now/C4"),
        Channel("BBC News", listOf("4352"), BuildConfig.STREAM_BBC_NEWS, "BBC iPlayer", iplayerLive("bbc_news")),
    )
}
