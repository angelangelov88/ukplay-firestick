package local.ukplay.firestick

// One channel in the guide.
// serviceIds: its ids in the Freeview guide feed (see Guide), HD first; the first one that
// has programmes is used. They're the same in every region.
// titles: for the channels each region has its own version of (BBC One, BBC Two, ITV1, which
// is STV in Scotland and UTV in Northern Ireland), the names to look for in the region's
// feed instead, in order. ITV1's HD service comes last: in some regions it carries a
// neighbouring region's news.
// stream: the address from streams.properties, or "" to use the broadcaster's app.
// appName: the app's name as the Fire TV shows it, matched ignoring case; also what the
// Appstore is searched for when the app isn't installed.
// liveLink: opened in that app, it goes straight to the channel live (see Apps); "" just
// opens the app (Sky News, which opens on its live stream).
data class Channel(
    val name: String,
    val serviceIds: List<String>,
    val titles: List<Regex>,
    val stream: String,
    val appName: String,
    val liveLink: String,
)

object Channels {
    // iPlayer on Fire TV is a frame around this BBC web app; a "deeplink" added to it
    // opens a channel or programme. The live links are the ones the Fire TV's own live
    // guide uses (prod.ftvpartnercontent.com/bbc/live-tv/v1/config.json).
    const val IPLAYER_TV_APP = "https://www.live.bbctvapps.co.uk/tap/iplayer"

    // For example "BBC ONE EastHD", "BBC 1 Scot HD", "BBC TWO", "BBC 2 Wales HD".
    private fun bbc(number: String) = listOf(Regex("^BBC ($number)\\b.*HD$"), Regex("^BBC ($number)\\b(?!.*HD)"))

    // For example "ITV1", "ITV1 Wales", "STV", "UTV", then "ITV1 HD"; never "ITV1+1".
    private val ITV1 = listOf(Regex("^(ITV1|STV|UTV)(?!.*(\\+1|HD))"), Regex("^(ITV1|STV|UTV)(?!.*\\+1).*HD$"))

    private fun iplayerLive(service: String) =
        "$IPLAYER_TV_APP?deeplink=tv/playback/urn:bbc:iplayer:service:$service/live"

    // The order of the guide: as on Freely and Freeview (BBC One, BBC Two, ITV1, Channel 4),
    // then the other ITV and Channel 4 channels each kept together, then the news channels. Channel 4's app opens its channels by code: C4, E4, F4.
    val ALL = listOf(
        Channel("BBC One", emptyList(), bbc("ONE|1"), BuildConfig.STREAM_BBC_ONE, "BBC iPlayer", iplayerLive("bbc_one")),
        Channel("BBC Two", emptyList(), bbc("TWO|2"), BuildConfig.STREAM_BBC_TWO, "BBC iPlayer", iplayerLive("bbc_two")),
        Channel("ITV1", emptyList(), ITV1, BuildConfig.STREAM_ITV1, "ITVX", "https://www.itv.com/watch?channel=itv"),
        Channel("Channel 4", listOf("17664", "8384"), emptyList(), BuildConfig.STREAM_CHANNEL4, "Channel 4", "https://www.channel4.com/now/C4"),
        Channel("ITV2", listOf("8325"), emptyList(), BuildConfig.STREAM_ITV2, "ITVX", "https://www.itv.com/watch?channel=itv2"),
        Channel("ITV3", listOf("8294"), emptyList(), BuildConfig.STREAM_ITV3, "ITVX", "https://www.itv.com/watch?channel=itv3"),
        Channel("ITV4", listOf("8330"), emptyList(), BuildConfig.STREAM_ITV4, "ITVX", "https://www.itv.com/watch?channel=itv4"),
        Channel("E4", listOf("8448"), emptyList(), BuildConfig.STREAM_E4, "Channel 4", "https://www.channel4.com/now/E4"),
        Channel("Film4", listOf("8385"), emptyList(), BuildConfig.STREAM_FILM4, "Channel 4", "https://www.channel4.com/now/F4"),
        Channel("BBC News", listOf("4352"), emptyList(), BuildConfig.STREAM_BBC_NEWS, "BBC iPlayer", iplayerLive("bbc_news")),
        Channel("Sky News", listOf("22080"), emptyList(), BuildConfig.STREAM_SKY_NEWS, "Sky News", ""),
    )
}
