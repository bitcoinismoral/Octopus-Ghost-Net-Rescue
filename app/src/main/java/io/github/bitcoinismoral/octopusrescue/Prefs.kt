package io.github.bitcoinismoral.octopusrescue

import android.content.SharedPreferences

/** Saved progress. Stored only on the device; nothing is ever sent anywhere. */
class Prefs(private val sp: SharedPreferences) {
    var level: Int = sp.getInt(KEY_LEVEL, 1)
    var totalNets: Int = sp.getInt(KEY_NETS, 0)
    var totalFreed: Int = sp.getInt(KEY_FREED, 0)

    fun save() {
        sp.edit()
            .putInt(KEY_LEVEL, level)
            .putInt(KEY_NETS, totalNets)
            .putInt(KEY_FREED, totalFreed)
            .apply()
    }

    private companion object {
        const val KEY_LEVEL = "level"
        const val KEY_NETS = "total_nets"
        const val KEY_FREED = "total_freed"
    }
}
