package local.ukplay.firestick

// One channel in the guide.
// serviceIds: its ids in the Freeview guide feed (see Guide), HD first, except ITV1, whose HD
// service carries Meridian news here, not Anglia. The first one
// that has programmes is used. These are the Cambs & Beds ones.
// stream: the address from streams.properties, or "" to use the broadcaster's app.
// appName: the app's name as the Fire TV shows it, matched ignoring case; also what the
// Appstore is searched for when the app isn't installed.
// liveLink: opened in that app, it goes straight to the channel live (see Apps); "" just
// opens the app (Sky News, which opens on its live stream).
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

    // The order of the guide: as on Freely and Freeview (BBC One, BBC Two, ITV1, Channel 4),
    // then the other ITV and Channel 4 channels each kept together, then the news channels. Channel 4's app opens its channels by code: C4, E4, F4.
    val ALL = listOf(
        Channel("BBC One", listOf("17549", "4173"), BuildConfig.STREAM_BBC_ONE, "BBC iPlayer", iplayerLive("bbc_one")),
        Channel("BBC Two", listOf("17472", "4287"), BuildConfig.STREAM_BBC_TWO, "BBC iPlayer", iplayerLive("bbc_two")),
        Channel("ITV1", listOf("8258", "17603"), BuildConfig.STREAM_ITV1, "ITVX", "https://www.itv.com/watch?channel=itv"),
        Channel("Channel 4", listOf("17664", "8384"), BuildConfig.STREAM_CHANNEL4, "Channel 4", "https://www.channel4.com/now/C4"),
        Channel("ITV2", listOf("8325"), BuildConfig.STREAM_ITV2, "ITVX", "https://www.itv.com/watch?channel=itv2"),
        Channel("ITV3", listOf("8294"), BuildConfig.STREAM_ITV3, "ITVX", "https://www.itv.com/watch?channel=itv3"),
        Channel("ITV4", listOf("8330"), BuildConfig.STREAM_ITV4, "ITVX", "https://www.itv.com/watch?channel=itv4"),
        Channel("E4", listOf("8448"), BuildConfig.STREAM_E4, "Channel 4", "https://www.channel4.com/now/E4"),
        Channel("Film4", listOf("8385"), BuildConfig.STREAM_FILM4, "Channel 4", "https://www.channel4.com/now/F4"),
        Channel("BBC News", listOf("4352"), BuildConfig.STREAM_BBC_NEWS, "BBC iPlayer", iplayerLive("bbc_news")),
        Channel("Sky News", listOf("22080"), BuildConfig.STREAM_SKY_NEWS, "Sky News", ""),
    )
}
