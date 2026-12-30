package local.ukplay.firestick

import android.content.Context

// The Freeview region the guide shows, chosen in Settings and kept on the stick.
// networkId: the region's number in the guide feed (see Guide), from
// freeview.co.uk/api/get-network-id?postcode=… for a postcode in the main town.
// Regions with the same channels as their neighbour are one entry (Freeview has about 50
// numbers, mostly for local TV channels ukPLAY doesn't show).
// latitude/longitude: where the temperature next to the clock is for (see Weather).
data class Region(
    val networkId: Int,
    val name: String,
    val places: String,
    val latitude: String,
    val longitude: String,
)

object Regions {
    val ALL = listOf(
        Region(64321, "West", "Bristol, Bath, Gloucester, Swindon", "51.45", "-2.59"),
        Region(64289, "Berks & North Hants", "Reading, Basingstoke, Salisbury", "51.45", "-0.97"),
        Region(64385, "Border England", "Carlisle, Cumbria", "54.89", "-2.93"),
        Region(64393, "Border Scotland", "Dumfries, Scottish Borders", "55.07", "-3.61"),
        Region(64313, "Cambs & Beds", "Cambridge, Huntingdon, Luton, Milton Keynes", "52.21", "0.12"),
        Region(64401, "Central Scotland", "Glasgow, Edinburgh, Stirling, Ayrshire", "55.86", "-4.25"),
        Region(64334, "Channel Islands", "Jersey, Guernsey", "49.19", "-2.11"),
        Region(64305, "East Anglia", "Norwich, Ipswich, Colchester, King's Lynn", "52.63", "1.30"),
        Region(64345, "East Midlands", "Nottingham, Leicester, Derby", "52.95", "-1.15"),
        Region(64269, "East Surrey & North Sussex", "Crawley, Redhill", "51.11", "-0.19"),
        Region(64353, "East Yorks & Lincs", "Hull, Lincoln, Peterborough", "53.74", "-0.33"),
        Region(64257, "Greater London", "London, Hertfordshire, west Essex", "51.51", "-0.13"),
        Region(64409, "North Scotland", "Aberdeen, Dundee, Perth, Inverness", "57.15", "-2.09"),
        Region(64369, "North East", "Newcastle, Sunderland, Durham, Teesside", "54.97", "-1.61"),
        Region(64425, "Northern Ireland", "Belfast", "54.60", "-5.93"),
        Region(64377, "North West", "Manchester, Liverpool, Preston, Isle of Man", "53.48", "-2.24"),
        Region(64297, "Oxon & Bucks", "Oxford", "51.75", "-1.26"),
        Region(64273, "South", "Southampton, Portsmouth, Bournemouth, Brighton", "50.90", "-1.40"),
        Region(64281, "South East", "Kent: Maidstone, Canterbury, Tunbridge Wells", "51.27", "0.52"),
        Region(64328, "South West", "Exeter, Plymouth, Cornwall", "50.72", "-3.53"),
        Region(64357, "South Yorkshire", "Sheffield", "53.38", "-1.47"),
        Region(64265, "Surrey & North Hants", "Guildford", "51.24", "-0.57"),
        Region(64417, "Wales", "Cardiff, Swansea, North Wales", "51.48", "-3.18"),
        Region(64337, "West Midlands", "Birmingham, Coventry, Stoke, Worcester", "52.48", "-1.90"),
        Region(64361, "Yorkshire", "Leeds, Bradford, York, Doncaster", "53.80", "-1.55"),
    ).sortedBy { it.name }

    // Versions before 1.16 always showed Cambs & Beds.
    val CAMBS_AND_BEDS = ALL.first { it.networkId == 64313 }

    // The chosen region, or null before the viewer has chosen one.
    fun saved(context: Context): Region? {
        val id = prefs(context).getInt(KEY_NETWORK, 0)
        return ALL.firstOrNull { it.networkId == id }
    }

    fun current(context: Context): Region = saved(context) ?: CAMBS_AND_BEDS

    fun save(context: Context, region: Region) {
        prefs(context).edit().putInt(KEY_NETWORK, region.networkId).apply()
    }

    private fun prefs(context: Context) = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    private const val KEY_NETWORK = "networkId"
}
