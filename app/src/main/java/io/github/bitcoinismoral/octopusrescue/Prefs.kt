package io.github.bitcoinismoral.octopusrescue

import android.content.SharedPreferences
import kotlin.random.Random

/** Saved progress. Stored only on the device; nothing is ever sent anywhere by the app. */
class Prefs(private val sp: SharedPreferences) {
    var level: Int = sp.getInt(KEY_LEVEL, 1)
    var totalNets: Int = sp.getInt(KEY_NETS, 0)
    var totalFreed: Int = sp.getInt(KEY_FREED, 0)

    /** Plastic bags available to spend in the shop. */
    var bags: Int = sp.getInt(KEY_BAGS, 0)

    /** Every plastic bag ever collected. Spending doesn't reduce this; it drives the cleanup pledge. */
    var lifetimeBags: Int = sp.getInt(KEY_LIFETIME_BAGS, 0)

    /** How many 1,000-bag milestones have been emailed in. */
    var claimedMilestones: Int = sp.getInt(KEY_CLAIMED, 0)

    var suit: String = sp.getString(KEY_SUIT, "classic") ?: "classic"
    var cutter: String = sp.getString(KEY_CUTTER, "knife") ?: "knife"
    var harpoon: String = sp.getString(KEY_HARPOON, "spike") ?: "spike"
    private val owned: MutableSet<String> =
        (sp.getString(KEY_OWNED, "") ?: "").split(',').filter { it.isNotBlank() }.toMutableSet()

    /** Random per-install id, used only to make a claim code for cleanup emails. */
    val installId: String = sp.getString(KEY_INSTALL, null) ?: Random.nextLong().toULong().toString(16).also {
        sp.edit().putString(KEY_INSTALL, it).apply()
    }

    fun owns(cat: ShopCategory, id: String): Boolean = Shop.price(cat, id) == 0 || owned.contains("${cat.prefix}:$id")

    fun addOwned(cat: ShopCategory, id: String) {
        owned.add("${cat.prefix}:$id")
    }

    fun equipped(cat: ShopCategory): String = when (cat) {
        ShopCategory.SUIT -> suit
        ShopCategory.CUTTER -> cutter
        ShopCategory.HARPOON -> harpoon
        ShopCategory.UPGRADE -> ""
    }

    fun hasUpgrade(id: String): Boolean = owned.contains("${ShopCategory.UPGRADE.prefix}:$id")

    fun equip(cat: ShopCategory, id: String) {
        when (cat) {
            ShopCategory.SUIT -> suit = id
            ShopCategory.CUTTER -> cutter = id
            ShopCategory.HARPOON -> harpoon = id
            ShopCategory.UPGRADE -> {}
        }
    }

    fun save() {
        sp.edit()
            .putInt(KEY_LEVEL, level)
            .putInt(KEY_NETS, totalNets)
            .putInt(KEY_FREED, totalFreed)
            .putInt(KEY_BAGS, bags)
            .putInt(KEY_LIFETIME_BAGS, lifetimeBags)
            .putInt(KEY_CLAIMED, claimedMilestones)
            .putString(KEY_SUIT, suit)
            .putString(KEY_CUTTER, cutter)
            .putString(KEY_HARPOON, harpoon)
            .putString(KEY_OWNED, owned.joinToString(","))
            .apply()
    }

    private companion object {
        const val KEY_LEVEL = "level"
        const val KEY_NETS = "total_nets"
        const val KEY_FREED = "total_freed"
        const val KEY_BAGS = "bags"
        const val KEY_LIFETIME_BAGS = "lifetime_bags"
        const val KEY_CLAIMED = "claimed_milestones"
        const val KEY_SUIT = "suit"
        const val KEY_CUTTER = "cutter"
        const val KEY_HARPOON = "harpoon"
        const val KEY_OWNED = "owned"
        const val KEY_INSTALL = "install_id"
    }
}
