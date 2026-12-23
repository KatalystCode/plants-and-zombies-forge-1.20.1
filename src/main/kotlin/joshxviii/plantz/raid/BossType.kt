package joshxviii.plantz.raid

import joshxviii.plantz.PazEntities
import joshxviii.plantz.entity.zombie.Gargantuar
import joshxviii.plantz.entity.zombie.GargantuarVariant
import joshxviii.plantz.entity.zombie.PazZombie
import net.minecraft.util.Mth
import net.minecraft.util.StringRepresentable
import net.minecraft.world.entity.EntityType

// Port of upstream raid/BossType.kt.

// Hero reward bonus loot should only be given out when a boss wave happens, rather than every 5 waves (current).

/**
 * Defines a boss type for a zombie raid. Multiple entities can be spawned as a single boss type.
 */
enum class BossType(
    private val minWave: Int,
    private val maxWave: Int,
    private val weightFn: (ZombieRaid, WaveType) -> Float,
    private val bossSpawns: (ZombieRaid, WaveType) -> List<BossEntry>,
): StringRepresentable {
    GIGA_ALL_STAR(
        minWave = 1,
        maxWave = 7,
        weightFn = { raid, wave -> 1f },
        bossSpawns = { raid, wave ->
            mutableListOf<BossEntry>().let {
                val waveCount = raid.currentWaveNumber()
                val count = Mth.floor(waveCount/3.0).coerceAtLeast(1)
                for (i in 0 until count) it.add(BossEntry(PazEntities.ALL_STAR.get(), ::bossify))
                it
            }
        }
    ),
    BARON_VON_BATS(
        minWave = 6,
        maxWave = 18,
        weightFn = { _, wave -> if (wave == WaveType.DEFAULT || wave == WaveType.ZOMBOWEEN) 2f else 0f },
        bossSpawns = { raid, wave ->
            mutableListOf<BossEntry>().let {
                val waveCount = raid.currentWaveNumber()
                val count = Mth.floor(waveCount/6.0).coerceAtLeast(1)
                for (i in 0 until count) it.add(BossEntry(PazEntities.BARON_VON_BATS.get()))
                it
            }
        }
    ),
    ELECTRIC_BOOGALOO(
        minWave = 6,
        maxWave = 18,
        weightFn = { _, wave -> if (wave == WaveType.DEFAULT || wave == WaveType.DISCO_PARTY) 1.5f else 0f },
        bossSpawns = { raid, wave ->
            mutableListOf<BossEntry>().let {
                val waveCount = raid.currentWaveNumber()
                val count = Mth.floor(waveCount/6.0).coerceAtLeast(1)
                for (i in 0 until count) it.add(BossEntry(PazEntities.ELECTRIC_SLIDE.get(), ::bossify))
                it
            }
        }
    ),
    GARGANTUAR(
        minWave = 9,
        maxWave = 30,
        weightFn = { _, wave -> if (wave == WaveType.DEFAULT || wave == WaveType.PIRATE_INVASION) 3f else 0f },
        bossSpawns = { raid, wave ->
            mutableListOf<BossEntry>().let {
                val waveCount = raid.currentWaveNumber()
                val count = Mth.floor(waveCount/7.5).coerceAtLeast(1)
                for (i in 0 until count) it.add(
                    BossEntry(PazEntities.GARGANTUAR.get(),
                    { if (it is Gargantuar && wave == WaveType.PIRATE_INVASION) it.variant = GargantuarVariant.PIRATE }
                ),)
                it
            }
        }
    ),
    ROBO_GENERAL(
        minWave = 10,
        maxWave = 99,
        weightFn = { _, wave -> if (wave == WaveType.DEFAULT || wave == WaveType.ROBO_ARMY) 1f else 0f },
        bossSpawns = { raid, wave ->
            mutableListOf<BossEntry>().let {
                val waveCount = raid.currentWaveNumber()
                val count = Mth.floor(waveCount/6.5).coerceAtLeast(1)
                for (i in 0 until count) it.add(BossEntry(PazEntities.ROBO_ZOMBIE.get(), ::bossify))
                it
            }
        }
    ),
    ZOMBOSS(
        minWave = 20,
        maxWave = 99,
        weightFn = { _, wave -> if (wave == WaveType.ZOMBOSS) 1f else 0f },
        bossSpawns = { raid, wave -> listOf() }
    );

    override fun getSerializedName(): String = name.lowercase()

    companion object {
        fun byName(name: String): BossType? = entries.firstOrNull { it.serializedName.equals(name, true) }

        fun pickBossType(raid: ZombieRaid, waveType: WaveType): BossType? {
            val eligible = BossType.entries.filter { it.isAvailable(raid) }
            val totalWeight = eligible.sumOf { it.weight(raid, waveType).toDouble() }.toFloat()
            if (totalWeight <= 0f) return null

            val roll = raid.random.nextFloat() * totalWeight
            var runningWeight = 0f
            for (bossType in eligible) {
                runningWeight += bossType.weight(raid, waveType)
                if (roll < runningWeight) return bossType
            }
            return null
        }

        fun bossify(zombie: PazZombie) = zombie.bossify()
    }

    fun bossEntityEntries(raid: ZombieRaid, wave: WaveType): List<BossEntry> = bossSpawns(raid, wave)

    fun isAvailable(raid: ZombieRaid): Boolean = raid.currentWaveNumber() + 1 in minWave..maxWave

    fun weight(raid: ZombieRaid, waveType: WaveType): Float = weightFn(raid, waveType)

    data class BossEntry(
        val entityType: EntityType<out PazZombie>,
        val configure: (PazZombie) -> Unit = {},
    )
}