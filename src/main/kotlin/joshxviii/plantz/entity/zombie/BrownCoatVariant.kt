package joshxviii.plantz.entity.zombie

import net.minecraft.util.RandomSource
import net.minecraft.util.StringRepresentable
import java.time.LocalDate
import java.time.Month

/** Upstream entity/zombie/BrownCoatVariant.kt (codecs dropped: synced as INT ordinal). */
enum class BrownCoatVariant(val suffix: String, val id: Int) : StringRepresentable {
    BROWNCOAT("", 0),
    BALLOON("balloon", 1),
    SNOWCOAT("snowcoat", 2),
    DESERT("desert", 3),
    BUCCANEER("buccaneer", 4),
    VAMPIRE("vampire", 5);

    override fun getSerializedName(): String = suffix

    companion object {
        fun getDefault(): BrownCoatVariant = BROWNCOAT
        fun byId(id: Int): BrownCoatVariant = entries.getOrElse(id) { BROWNCOAT }
        fun byName(name: String): BrownCoatVariant = entries.firstOrNull { it.suffix == name } ?: BROWNCOAT

        private fun isHalloween(): Boolean {
            val d = LocalDate.now()
            return (d.month == Month.OCTOBER && d.dayOfMonth >= 20) || (d.month == Month.NOVEMBER && d.dayOfMonth <= 3)
        }

        fun pickForBiome(isSnowy: Boolean, isDesert: Boolean, isBeach: Boolean, isShipwreck: Boolean, random: RandomSource): BrownCoatVariant = when {
            isShipwreck -> BUCCANEER
            isSnowy -> if (random.nextFloat() < 0.75f) SNOWCOAT else BROWNCOAT
            isDesert -> if (random.nextFloat() < 0.75f) DESERT else BROWNCOAT
            isBeach -> if (random.nextFloat() < 0.6f) BUCCANEER else BROWNCOAT
            isHalloween() -> if (random.nextFloat() < 0.08f) VAMPIRE else BROWNCOAT
            else -> BROWNCOAT
        }
    }
}
