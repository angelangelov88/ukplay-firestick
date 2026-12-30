package local.ukplay.firestick

import android.content.Context

// The viewer's channel lists, as in tPLAY, kept on the stick by channel name:
// - My channels: the starred channels, in the viewer's own order (new ones go last);
// - the order of all channels, which the viewer can change (Hold ≡ → Move);
// - whether the guide shows only My channels (Hold ▶❚❚).
// Channels added to Channels.ALL later go at the end of the order.
class Favourites(context: Context) {
    private val prefs = context.getSharedPreferences("favourites", Context.MODE_PRIVATE)

    private var mine: List<String> = loadMine()
    private var order: List<String> = split(prefs.getString(KEY_ORDER, "").orEmpty())

    var onlyMine: Boolean = prefs.getBoolean(KEY_ONLY_MINE, false)
        set(value) {
            field = value
            prefs.edit().putBoolean(KEY_ONLY_MINE, value).apply()
        }

    fun contains(channel: Channel): Boolean = channel.name in mine

    // Indexes into Channels.ALL of My channels, in the viewer's order.
    fun indexes(): List<Int> = toIndexes(mine)

    // Indexes into Channels.ALL of every channel, in the viewer's order.
    fun allIndexes(): List<Int> {
        val saved = toIndexes(order)
        return saved + Channels.ALL.indices.filter { it !in saved }
    }

    // The list the guide shows.
    fun shown(): List<Int> = if (onlyMine) indexes() else allIndexes()

    // True when all channels are in ukPLAY's own order.
    fun isStandardOrder(): Boolean = allIndexes() == Channels.ALL.indices.toList()

    // Adds the channel (last in My channels), or removes it if it's there. Returns true if it's now in.
    fun toggle(channel: Channel): Boolean {
        val added = channel.name !in mine
        mine = if (added) mine + channel.name else mine - channel.name
        prefs.edit().putString(KEY_MINE, mine.joinToString(SEPARATOR)).apply()
        return added
    }

    // Saves a new order for My channels (forMine) or all channels; by default the list shown.
    fun saveOrder(indexes: List<Int>, forMine: Boolean = onlyMine) {
        val names = indexes.map { Channels.ALL[it].name }
        if (forMine) {
            mine = names
            prefs.edit().putString(KEY_MINE, names.joinToString(SEPARATOR)).apply()
        } else {
            order = names
            prefs.edit().putString(KEY_ORDER, names.joinToString(SEPARATOR)).apply()
        }
    }

    // All channels back in ukPLAY's own order.
    fun resetOrder() {
        order = emptyList()
        prefs.edit().remove(KEY_ORDER).apply()
    }

    private fun toIndexes(names: List<String>): List<Int> =
        names.mapNotNull { name -> Channels.ALL.indexOfFirst { it.name == name }.takeIf { it >= 0 } }.distinct()

    // Version 1.12 kept My channels as an unordered set: those keep the guide's order.
    private fun loadMine(): List<String> {
        prefs.getString(KEY_MINE, null)?.let { return split(it) }
        val old = prefs.getStringSet(KEY_OLD_NAMES, emptySet()).orEmpty()
        return Channels.ALL.map { it.name }.filter { it in old }
    }

    private fun split(text: String): List<String> = text.split(SEPARATOR).filter { it.isNotEmpty() }

    private companion object {
        const val KEY_MINE = "mine"
        const val KEY_ORDER = "order"
        const val KEY_OLD_NAMES = "names"
        const val KEY_ONLY_MINE = "onlyMine"
        const val SEPARATOR = "\n"
    }
}
