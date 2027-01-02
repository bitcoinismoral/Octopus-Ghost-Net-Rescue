package io.github.bitcoinismoral.octopusrescue

enum class ShopCategory(val title: String, val prefix: String) {
    SUIT("Suits", "suit"),
    CUTTER("Cutters", "cutter"),
    HARPOON("Harpoons", "harpoon"),
    UPGRADE("Upgrades", "upgrade")
}

/** A permanent upgrade for the octopuses you free. */
class Upgrade(val id: String, val name: String, val price: Int, val blurb: String, val requires: String? = null)

/** A wetsuit color scheme. [pattern]: 0 plain, 1 glowing dots, 2 octopus spots, 3 gold sparkle. */
class Suit(
    val id: String, val name: String, val price: Int,
    val suit: Int, val suitDark: Int, val stripe: Int, val fin: Int, val tank: Int, val pattern: Int
)

/** A cutter (for nets) or harpoon (for hulls and sharks). [mult] speeds it up; [fx] colors its sparks. */
class Tool(val id: String, val category: ShopCategory, val name: String, val price: Int, val mult: Float, val fx: Int)

/** Everything you can buy with collected plastic bags. All items are made-up designs drawn in code. */
object Shop {
    val suits = listOf(
        Suit("classic", "Classic", 0, 0xFF1D2B36.toInt(), 0xFF121B22.toInt(), 0xFF2FA3A0.toInt(), 0xFFF2C230.toInt(), 0xFFF2C230.toInt(), 0),
        Suit("reef", "Reef Runner", 40, 0xFF0F6E7A.toInt(), 0xFF0A4A52.toInt(), 0xFFFFD166.toInt(), 0xFFFF7A59.toInt(), 0xFFFF7A59.toInt(), 0),
        Suit("coral", "Coral Sunset", 80, 0xFF8A2E4F.toInt(), 0xFF5E1F36.toInt(), 0xFFFFB37A.toInt(), 0xFFFF8C42.toInt(), 0xFFFFD6A5.toInt(), 0),
        Suit("kelp", "Kelp Forest", 120, 0xFF2F5D3A.toInt(), 0xFF1E3D26.toInt(), 0xFFA7D676.toInt(), 0xFF7CB342.toInt(), 0xFFC9E4A6.toInt(), 0),
        Suit("abyss", "Bioluminescent", 200, 0xFF0B1630.toInt(), 0xFF060C1C.toInt(), 0xFF4DF3FF.toInt(), 0xFF3A7BD5.toInt(), 0xFF1F3A68.toInt(), 1),
        Suit("octo", "Octo Camo", 300, 0xFFB5583A.toInt(), 0xFF7E3826.toInt(), 0xFFE89A72.toInt(), 0xFFD9573B.toInt(), 0xFFEADBD2.toInt(), 2),
        Suit("gold", "Golden Hour", 500, 0xFF3B2A12.toInt(), 0xFF24190A.toInt(), 0xFFFFD700.toInt(), 0xFFFFC300.toInt(), 0xFFFFE08A.toInt(), 3)
    )

    val cutters = listOf(
        Tool("knife", ShopCategory.CUTTER, "Dive Knife", 0, 1f, 0xFFE8F4FF.toInt()),
        Tool("shears", ShopCategory.CUTTER, "Net Shears", 60, 1.15f, 0xFFFFA24C.toInt()),
        Tool("coral", ShopCategory.CUTTER, "Coral Blade", 150, 1.3f, 0xFFFF7BAC.toInt()),
        Tool("ink", ShopCategory.CUTTER, "Ink Saber", 350, 1.45f, 0xFFC77DFF.toInt()),
        Tool("kraken", ShopCategory.CUTTER, "Kraken Cutter", 600, 1.6f, 0xFF4FF0D8.toInt())
    )

    val harpoons = listOf(
        Tool("spike", ShopCategory.HARPOON, "Steel Spike", 0, 1f, 0xFFE8F4FF.toInt()),
        Tool("barbed", ShopCategory.HARPOON, "Barbed Harpoon", 100, 1.2f, 0xFFFF6B5B.toInt()),
        Tool("narwhal", ShopCategory.HARPOON, "Narwhal Lance", 250, 1.4f, 0xFFBFEFFF.toInt()),
        Tool("trident", ShopCategory.HARPOON, "Sea Trident", 450, 1.6f, 0xFFFFD34D.toInt())
    )

    val upgrades = listOf(
        Upgrade("satchel", "Octopus Satchels", 1000, "1 in 3 freed octopuses carry a satchel and collect plastic bags for you."),
        Upgrade("armor", "Octopus Armor", 1500, "1 in 5 freed octopuses become armored spear warriors that attack boats and hunt sharks."),
        Upgrade("scissors", "Scissor Octopuses", 2100, "1 in 7 freed octopuses hold scissors in every arm and cut nets twice as fast."),
        Upgrade("satchelarmor", "Satchel Armor", 2100, "Satchel octopuses wear armor, so trawls and lasers can't stop them collecting bags.", "satchel"),
        Upgrade("scissorarmor", "Scissor Armor", 2100, "Scissor octopuses wear armor, so trawls and lasers can't stop them cutting nets.", "scissors"),
        Upgrade("jets", "Warrior Jets", 2100, "Warrior octopuses strap on propulsion jets and swim twice as fast to reach boats and sharks.", "armor")
    )

    fun upgrade(id: String): Upgrade = upgrades.firstOrNull { it.id == id } ?: upgrades[0]

    fun suit(id: String): Suit = suits.firstOrNull { it.id == id } ?: suits[0]
    fun cutter(id: String): Tool = cutters.firstOrNull { it.id == id } ?: cutters[0]
    fun harpoon(id: String): Tool = harpoons.firstOrNull { it.id == id } ?: harpoons[0]

    fun price(cat: ShopCategory, id: String): Int = when (cat) {
        ShopCategory.SUIT -> suit(id).price
        ShopCategory.CUTTER -> cutter(id).price
        ShopCategory.HARPOON -> harpoon(id).price
        ShopCategory.UPGRADE -> upgrade(id).price
    }
}
