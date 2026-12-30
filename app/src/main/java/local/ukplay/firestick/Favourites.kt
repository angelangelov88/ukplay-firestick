package local.ukplay.firestick

import android.content.Context

// My channels, as in tPLAY: the channels the viewer has starred (Hold ≡ in the guide), and
// whether the guide shows only those (Hold ▶❚❚). Kept on the stick, by channel name, so
// they survive a reorder of Channels.ALL; shown in the guide's order.
class Favourites(context: Context) {
    private val prefs = context.getSharedPreferences("favourites", Context.MODE_PRIVATE)

    private var names: Set<String> = prefs.getStringSet(KEY_NAMES, emptySet()).orEmpty().toSet()

    var onlyMine: Boolean = prefs.getBoolean(KEY_ONLY_MINE, false)
        set(value) {
            field = value
            prefs.edit().putBoolean(KEY_ONLY_MINE, value).apply()
        }

    fun contains(channel: Channel): Boolean = channel.name in names

    // Indexes into Channels.ALL of the starred channels, in the guide's order.
    fun indexes(): List<Int> = Channels.ALL.indices.filter { contains(Channels.ALL[it]) }

    // Adds the channel, or removes it if it's there. Returns true if it's now in.
    fun toggle(channel: Channel): Boolean {
        val added = channel.name !in names
        names = if (added) names + channel.name else names - channel.name
        prefs.edit().putStringSet(KEY_NAMES, names).apply()
        return added
    }

    private companion object {
        const val KEY_NAMES = "names"
        const val KEY_ONLY_MINE = "onlyMine"
    }
}
