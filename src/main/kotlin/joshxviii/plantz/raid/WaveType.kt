package joshxviii.plantz.raid

import joshxviii.plantz.PazEntities
import joshxviii.plantz.SeasonalEvents
import joshxviii.plantz.entity.zombie.*
import joshxviii.plantz.item.PazItems
import net.minecraft.network.chat.Component
import net.minecraft.resources.ResourceLocation
import net.minecraft.server.level.ServerLevel
import net.minecraft.util.Mth
import net.minecraft.util.RandomSource
import net.minecraft.util.StringRepresentable
import net.minecraft.world.DifficultyInstance
import net.minecraft.world.entity.EntityType
import net.minecraft.world.entity.EquipmentSlot
import net.minecraft.world.entity.Mob
import net.minecraft.world.entity.MobSpawnType
import net.minecraft.world.item.DyeColor
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items
import net.minecraft.world.item.enchantment.EnchantmentHelper
import net.minecraft.world.item.enchantment.Enchantments
import net.minecraft.world.level.block.Blocks
import kotlin.math.pow

// Port of upstream raid/WaveType.kt: what each kind of raid wave spawns, how often it comes, and what its reward letter holds.

enum class WaveType(
    val minWave: Int,
    val maxWave: Int,
    private val creditsRequired: Boolean,
    private val weightFn: (ZombieRaid, Boolean) -> Float,
    private val spawnFn: (ZombieRaid, Boolean) -> List<WaveSpawnEntry>,
    /** extra Brains in the reward letter */
    val brains: IntRange = 0..0,
    val lootTableFn: (Int) -> ResourceLocation = { RaidLoot.MAIL_REWARD_DEFAULT_EASY },
    val color: Int = 0xCA3D32,
): StringRepresentable {
    DEFAULT(
        minWave = 0,
        maxWave = 99,
        creditsRequired = false,
        weightFn = { _, credits -> if (credits) 1.2f else 1.75f },
        spawnFn = { raid, credits ->
            val wave = raid.currentWaveNumber()
            val omen = raid.zombieRaidOmenLevel

            listOf(
                WaveSpawnEntry(
                    PazEntities.BROWN_COAT.get(),
                    scaled((7f * wave).pow(.7f), omen, credits, min = 3), {
                        configureDefaultBalloonChance(it, raid)
                    }),
                WaveSpawnEntry(
                    PazEntities.NEWSPAPER_ZOMBIE.get(),
                    scaled(wave * 0.5f, omen, credits, min = 0)
                ),
                WaveSpawnEntry(
                    PazEntities.DIGGER_ZOMBIE.get(),
                    if (wave > 3) scaled(0.7f + (wave - 3) * 0.4f, omen, credits) else 0
                ),
                WaveSpawnEntry(
                    PazEntities.IMP.get(),
                    if (wave > 4) scaled(0.7f + (wave - 4) * 0.7f, omen, credits) else 0, {
                        configureDefaultBalloonChance(it, raid)
                    }),
                WaveSpawnEntry(
                    PazEntities.ALL_STAR.get(),
                    if (wave > 5) scaled(0.5f + (wave - 5) * 0.5f, omen, credits) else 0
                ),
                WaveSpawnEntry(
                    PazEntities.DISCO_ZOMBIE.get(),
                    if (wave > 5) scaled(0.8f + (wave - 7) * 0.35f, omen, credits) else 0
                ),
                WaveSpawnEntry(
                    PazEntities.ENGINEER_ZOMBIE.get(),
                    if (wave > 7) scaled(1f + (wave - 7) * 0.4f, omen, true) else 0
                ),
                WaveSpawnEntry(
                    PazEntities.SOLDIER_ZOMBIE.get(),
                    if (credits && wave > 10) scaled(1f + (wave - 10) * 0.4f, omen, true) else 0
                ),
                if (raid.random.nextFloat() < 0.4f) WaveSpawnEntry(
                    PazEntities.SUPER_BRAINZ.get(),
                    if (wave > 15) scaled(0.3f + (wave - 15) * 0.3f, omen, credits, max = 2) else 0,
                )
                else WaveSpawnEntry(
                    PazEntities.ROBO_ZOMBIE.get(),
                    if (wave > 16) scaled(0.3f + (wave - 16) * 0.3f, omen, credits, max = 2) else 0,
                ),
                graveDiggerEntry(raid),
            )
        },
        lootTableFn = { if (it > 7) RaidLoot.MAIL_REWARD_DEFAULT_HARD else RaidLoot.MAIL_REWARD_DEFAULT_EASY },
    ),
    BUCKET_BRIGADE(
        minWave = 1,
        maxWave = 4,
        creditsRequired = false,
        weightFn = { raid, _ ->
            0.11f + (raid.zombieRaidOmenLevel * 0.02f)
        },
        spawnFn = { raid, credits ->
            val wave = raid.currentWaveNumber()
            val omen = raid.zombieRaidOmenLevel

            listOf(
                WaveSpawnEntry(
                    PazEntities.BROWN_COAT.get(),
                    scaled(5f + wave * 1.6f, omen, credits, min = 3), {
                        configureBucketBrigade(it)
                        configureDefaultBalloonChance(it, raid)
                    }),
                WaveSpawnEntry(
                    PazEntities.NEWSPAPER_ZOMBIE.get(),
                    scaled(1f + wave * 0.7f, omen, credits, min = 1),
                    ::configureBucketBrigade
                )
            )
        },
        brains = 1..2,
        lootTableFn = { RaidLoot.MAIL_REWARD_BUCKET },
    ),
    HALFTIME_SHOWDOWN(
        minWave = 2,
        maxWave = 6,
        creditsRequired = false,
        weightFn = { raid, credits ->
            0.11f + (raid.zombieRaidOmenLevel * 0.04f)
        },
        spawnFn = { raid, credits ->
            val wave = raid.currentWaveNumber()
            val omen = raid.zombieRaidOmenLevel

            listOf(
                WaveSpawnEntry(
                    PazEntities.BROWN_COAT.get(),
                    scaled(6f + wave * 0.9f, omen, credits, min = 3),
                    ::configureHalftimeShowdown
                ),
                WaveSpawnEntry(
                    PazEntities.ALL_STAR.get(),
                    scaled(2.5f + (wave - 2) * 0.6f, omen, credits, min = 2, max = 10)
                ),
                WaveSpawnEntry(
                    PazEntities.IMP.get(),
                    scaled(3.0f + (wave - 2) * 0.8f, omen, credits, min = 1), {
                        configureHalftimeShowdown(it)
                        configureDefaultBalloonChance(it, raid)
                    }
                ),
                graveDiggerEntry(raid),
            )
        },
        brains = 1..3,
        lootTableFn = { RaidLoot.MAIL_REWARD_HALFTIME },
        color = 0xf72811,
    ),
    DISCO_PARTY(
        minWave = 4,
        maxWave = 15,
        creditsRequired = false,
        weightFn = { raid, credits ->
            0.08f + (raid.zombieRaidOmenLevel * 0.03f)
        },
        spawnFn = { raid, credits ->
            val wave = raid.currentWaveNumber()
            val omen = raid.zombieRaidOmenLevel
            listOf(
                WaveSpawnEntry(
                    PazEntities.BROWN_COAT.get(),
                    scaled(6.5f + wave * 1.4f, omen, credits, min = 5), {
                        configureDiscoParty(it)
                    }),
                WaveSpawnEntry(
                    PazEntities.IMP.get(),
                    scaled(3f + wave * 0.75f, omen, credits, min = 3), {
                        configureDiscoParty(it)
                    }),
                WaveSpawnEntry(
                    PazEntities.DISCO_ZOMBIE.get(),
                    if (wave > 2) scaled(0.4f + (wave - 2) * 0.35f, omen, credits) else 0
                ),
                WaveSpawnEntry(
                    PazEntities.ELECTRIC_SLIDE.get(),
                    if (wave > 7) scaled(0.3f + wave * 0.2f, omen, credits, min = 0, max = 3) else 0,
                ),
            )
        },
        brains = 3..10,
        lootTableFn = { RaidLoot.MAIL_REWARD_DISCO_PARTY },
        color = 0xf792f4
    ),
    WINTER_WONDERLAND(
        minWave = 5,
        maxWave = 9,
        creditsRequired = false,
        weightFn = { raid, credits ->
            0.12f + (raid.zombieRaidOmenLevel * 0.04f) + if (credits) 0.03f else 0f
        },
        spawnFn = { raid, credits ->
            val wave = raid.currentWaveNumber()
            val omen = raid.zombieRaidOmenLevel

            listOf(
                WaveSpawnEntry(
                    PazEntities.BROWN_COAT.get(),
                    scaled(5f + wave * 0.9f, omen, credits, min = 5), {
                        configureWinterWonderland(it)
                        configureDefaultBalloonChance(it, raid)
                    }),
                WaveSpawnEntry(
                    PazEntities.IMP.get(),
                    scaled(2f + wave * 0.7f, omen, credits, min = 2), {
                        configureWinterWonderland(it)
                        configureDefaultBalloonChance(it, raid)
                    }
                ),
                WaveSpawnEntry(
                    PazEntities.ZOMBIE_YETI.get(),
                    scaled(1f + (wave - 4) * 0.3f, omen, credits, min = 1)
                ),
                graveDiggerEntry(raid),
            )
        },
        brains = 2..5,
        lootTableFn = { RaidLoot.MAIL_REWARD_WINTER },
        color = 0x00cbeb,
    ),
    ZOMBOWEEN(
        minWave = 4,
        maxWave = 11,
        creditsRequired = false,
        weightFn = { raid, credits ->
            if (SeasonalEvents.isHalloween()) 1f else 0f
        },
        spawnFn = { raid, credits ->
            val wave = raid.currentWaveNumber()
            val omen = raid.zombieRaidOmenLevel

            listOf(
                WaveSpawnEntry(
                    PazEntities.BROWN_COAT.get(),
                    scaled(6.25f + wave * 0.9f, omen, credits, min = 5),
                    { configureZomboween(it, raid) }
                ),
                WaveSpawnEntry(
                    PazEntities.IMP.get(),
                    scaled(1f + wave * 0.4f, omen, credits, max = 5),
                    { configureZomboween(it, raid) }
                ),
                WaveSpawnEntry(
                    PazEntities.ZOMBAT.get(),
                    scaled(1.4f + wave * 0.8f, omen, credits, min = 2),
                    { configureZomboween(it, raid) }
                ),
                WaveSpawnEntry(
                    PazEntities.GRAVE_DIGGER.get(),
                    scaled(0.5f + wave * 0.35f, omen, credits, min = 1)
                ),
                if (raid.random.nextFloat() < 0.4f) WaveSpawnEntry(
                    PazEntities.SUPER_BRAINZ.get(),
                    if (wave > 7) scaled(0.4f + (wave - 7) * 0.3f, omen, credits, max = 2) else 0,
                    { configureZomboween(it, raid) }
                )
                else WaveSpawnEntry(
                    PazEntities.PIRATE_CAPTAIN_GHOST.get(),
                    if (wave > 6) scaled(0.55f + (wave - 6) * 0.4f, omen, credits, max = 6) else 0,
                    { configureZomboween(it, raid) }
                )
            )
        },
        brains = 5..10,
        lootTableFn = { RaidLoot.MAIL_REWARD_ZOMBOWEEN },
        color = 0xeb8500,
    ),
    PIRATE_INVASION(
        minWave = 9,
        maxWave = 15,
        creditsRequired = false,
        weightFn = { raid, credits ->
            0.13f + (raid.zombieRaidOmenLevel * 0.05f) + if (credits) 0.08f else 0f
        },
        spawnFn = { raid, credits ->
            val wave = raid.currentWaveNumber()
            val omen = raid.zombieRaidOmenLevel

            listOf(
                WaveSpawnEntry(
                    PazEntities.BROWN_COAT.get(),
                    scaled(6.5f + wave * 1.4f, omen, credits, min = 5), {
                        configurePirateInvasion(it)
                        configureDefaultBalloonChance(it, raid)
                    }),
                WaveSpawnEntry(
                    PazEntities.IMP.get(),
                    scaled(3f + wave * 0.6f, omen, credits, min = 2), {
                        configurePirateInvasion(it)
                        configureDefaultBalloonChance(it, raid)
                    }),
                WaveSpawnEntry(
                    PazEntities.PIRATE_CAPTAIN.get(),
                    if (credits) scaled(1f + wave * 0.4f, omen, true, min = 1) else if (wave>10) 1 else 0
                ),
                graveDiggerEntry(raid),
            )
        },
        brains = 3..8,
        lootTableFn = { RaidLoot.MAIL_REWARD_PIRATE },
        color = 0x000000,
    ),
    ROBO_ARMY(
        minWave = 10,
        maxWave = 16,
        creditsRequired = false,
        weightFn = { raid, credits ->
            if (!credits) 0f else 0.2f + (raid.zombieRaidOmenLevel * 0.05f)
        },
        spawnFn = { raid, credits ->
            val wave = raid.currentWaveNumber()
            val omen = raid.zombieRaidOmenLevel

            listOf(
                WaveSpawnEntry(
                    PazEntities.BROWN_COAT.get(),
                    scaled(0.7f + wave * 1.2f, omen, credits, min = 2)
                ),
                WaveSpawnEntry(
                    PazEntities.ZOMBIE_DRONE.get(),
                    scaled(2f + wave * 0.9f, omen, credits, min = 2, max = 10)
                ),
                WaveSpawnEntry(
                    PazEntities.ENGINEER_ZOMBIE.get(),
                    scaled(0.6f + wave * 0.45f, omen, credits, min = 1)
                ),
                WaveSpawnEntry(
                    PazEntities.SOLDIER_ZOMBIE.get(),
                    scaled(2f + wave * 0.6f, omen, credits, min = 1)
                ),
                WaveSpawnEntry(
                    PazEntities.ROBO_ZOMBIE.get(),
                    scaled(0.3f + wave * 0.2f, omen, credits, min = 0, max = 4),
                    ::configureRoboArmy
                ),
            )
        },
        brains = 10..16,
        lootTableFn = { RaidLoot.MAIL_REWARD_ARMY },
        color = 0x8c898f,
    ),
    LEAGUE_OF_AWESOME(
        minWave = 12,
        maxWave = 20,
        creditsRequired = true,
        weightFn = { raid, credits ->
            if (!credits) 0f else 0.2f + (raid.zombieRaidOmenLevel * 0.05f)
        },
        spawnFn = { raid, credits ->
            val wave = raid.currentWaveNumber()
            val omen = raid.zombieRaidOmenLevel

            listOf(
                WaveSpawnEntry(
                    PazEntities.BROWN_COAT.get(),
                    scaled(4f + wave * 1.5f, omen, credits, min = 5),
                    ::configureLeagueOfAwesome
                ),
                WaveSpawnEntry(
                    PazEntities.SUPER_BRAINZ.get(),
                    scaled(1f + wave * 0.3f, omen, credits, min = 3),
                    ::configureLeagueOfAwesome
                )
            )
        },
        brains = 10..16,
        lootTableFn = { RaidLoot.MAIL_REWARD_LEAGUE },
        color = 0xa53dff,
    ),
    ZOMBOSS(
        minWave = 20,
        maxWave = 20,
        creditsRequired = true,
        weightFn = { raid, credits -> 0f },
        spawnFn = { raid, credits -> listOf() },
        lootTableFn = { RaidLoot.MAIL_REWARD_ZOMBOSS },
    );


    override fun getSerializedName(): String = name.lowercase()

    companion object {
        fun byName(name: String): WaveType? = entries.firstOrNull { it.serializedName.equals(name, true) }
        private const val MAX_EQUIPMENT_LOCAL_DIFFICULTY = 3_600_000L

        fun pickWaveType(raid: ZombieRaid, creditsUnlocked: Boolean): WaveType {
            val eligible = WaveType.entries.filter { it.isAvailable(raid, creditsUnlocked) }
            val totalWeight = eligible.sumOf { it.weight(raid, creditsUnlocked).toDouble() }.toFloat()
            if (totalWeight <= 0f) return DEFAULT

            val roll = raid.random.nextFloat() * totalWeight
            var runningWeight = 0f
            for (wave in eligible) {
                runningWeight += wave.weight(raid, creditsUnlocked)
                if (roll < runningWeight) return wave
            }
            return DEFAULT
        }

        fun omenScale(omen: Float): Float = 1f+(omen-1f) * 0.002f
        fun creditsBonus(credits: Boolean): Float = if (credits) 1.2f else 1f // credits bonus

        fun scaled(base: Float, omen: Float, credits: Boolean, min: Int = 0, max: Int = Int.MAX_VALUE): Int {
            val raw = base.coerceAtLeast(0f) * omenScale(omen) * creditsBonus(credits)
            val jitter = 0.85f + Math.random().toFloat() * 0.3f // +-15 %
            val value = Mth.ceil(raw * jitter)
            return value.coerceIn(min, max)
        }

        // configurations
        /** 26.x MOB_SPAWN_EQUIPMENT enchantment provider = 1.20.1 Mob.enchantSpawnedArmor */
        fun enchantMobSpawn(random: RandomSource, stack: ItemStack, difficulty: DifficultyInstance): ItemStack =
            EnchantmentHelper.enchantItem(random, stack, (5.0f + difficulty.specialMultiplier * random.nextInt(18)).toInt(), false)

        fun configureDefaultBalloonChance(zombie: PazZombie, raid: ZombieRaid) {
            val wave = raid.currentWaveNumber()
            if (wave < 3) return
            val balloonChance = 0.3 * ((wave.toDouble() / ZombieRaid.MAXIMUM_WAVE_COUNT).pow(.5)).coerceIn(0.0, 1.0).toFloat()
            val random = raid.random
            if (random.nextFloat() < balloonChance) {
                if (zombie is BrownCoat) zombie.spawnWithBalloons()
                if (zombie is Imp) zombie.spawnWithBalloons()
            }
        }

        fun configureBucketBrigade(zombie: PazZombie) {
            if (zombie.random.nextFloat() < 0.65f) {
                zombie.setItemSlot(EquipmentSlot.HEAD, Items.BUCKET.defaultInstance)
                zombie.setDropChance(EquipmentSlot.HEAD, 0.0f)
            }
            for (slot in mutableListOf(EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET)) {
                val level = zombie.level() as? ServerLevel ?: continue
                val difficulty = level.getCurrentDifficultyAt(zombie.blockPosition())
                if (zombie.random.nextFloat() < 0.7f) {
                    val itemStack = Mob.getEquipmentForSlot(slot, 2)?.defaultInstance ?: continue
                    if (zombie.random.nextFloat() < 0.3f * difficulty.specialMultiplier) enchantMobSpawn(zombie.random, itemStack, level.getCurrentDifficultyAt(zombie.blockPosition()))
                    zombie.setItemSlot(slot, itemStack)
                    zombie.setDropChance(slot, 0f)
                }
            }
            if (zombie is BrownCoat && zombie.random.nextFloat() < 0.2f) {
                val doorShield = joshxviii.plantz.item.DoorShieldItem.stackFor(Blocks.IRON_DOOR)
                doorShield.damageValue = zombie.random.nextIntBetweenInclusive(250, 300)
                zombie.setItemSlot(EquipmentSlot.OFFHAND, doorShield)
                zombie.setDropChance(EquipmentSlot.OFFHAND, 0f)
            }
        }

        fun configureHalftimeShowdown(zombie: PazZombie) {
            if (zombie is Imp) {
                zombie.setItemSlot(EquipmentSlot.HEAD, PazItems.FOOTBALL_HELMET.get().defaultInstance)
                zombie.setDropChance(EquipmentSlot.HEAD, 0.0f)
            }
            if (zombie is BrownCoat && zombie.random.nextFloat() < 0.6f) zombie.spawnWithBalloons()
        }

        fun configureWinterWonderland(zombie: PazZombie) {
            if (zombie is Imp) zombie.variant = ImpVariant.YETI
            if (zombie is BrownCoat) {
                zombie.variant = BrownCoatVariant.SNOWCOAT
                val boots = Items.LEATHER_BOOTS.defaultInstance
                (boots.item as net.minecraft.world.item.DyeableLeatherItem).setColor(boots, 0xFFFFFF)
                if (zombie.random.nextFloat() < 0.65f) {
                    boots.enchant(Enchantments.FROST_WALKER, 2)
                }
                zombie.setItemSlot(EquipmentSlot.FEET, boots)
                zombie.setDropChance(EquipmentSlot.FEET, 0.0f)
                if (zombie.random.nextFloat() < 0.4f) {
                    zombie.setItemSlot(EquipmentSlot.MAINHAND, Items.IRON_SHOVEL.defaultInstance)
                    zombie.setDropChance(EquipmentSlot.MAINHAND, 0.0f)
                }
            }
        }

        fun configureDiscoParty(zombie: PazZombie) {
            if (zombie is Imp) zombie.variant = ImpVariant.DISCO_BALL
            if (zombie is Imp || zombie is BrownCoat) {
                if (zombie.random.nextFloat() < 0.45f) {
                    zombie.setItemSlot(EquipmentSlot.HEAD, PazItems.PARTY_HAT.get().defaultInstance)
                    zombie.setDropChance(EquipmentSlot.HEAD, 0.0f)
                }
            }
            val balloonCount = when (zombie) {
                is BrownCoat -> zombie.random.nextIntBetweenInclusive(2,3)
                is Imp -> 1
                else -> 0
            }
            if (balloonCount > 0) {
                if (zombie.random.nextFloat() < 0.18 && zombie is PazZombie) zombie.spawnBalloons(balloonCount, listOf(DyeColor.LIME, DyeColor.YELLOW, DyeColor.MAGENTA, DyeColor.LIGHT_BLUE))
            }
        }

        fun configureZomboween(zombie: PazZombie, raid: ZombieRaid) {
            val wave = raid.currentWaveNumber()
            val random = raid.random
            if (zombie is SuperBrainz) zombie.variant = SuperBrainzVariant.TOXIC
            if (zombie is BrownCoat) zombie.variant = BrownCoatVariant.VAMPIRE

            val pumpkinChance = random.nextFloat() < 0.65f || zombie is PirateCaptainGhost
            if (zombie !is SuperBrainz && zombie !is Zombat && zombie.getItemBySlot(EquipmentSlot.HEAD).isEmpty && pumpkinChance) {
                if (random.nextFloat() < 0.4f) zombie.setItemSlot(EquipmentSlot.HEAD, Items.JACK_O_LANTERN.defaultInstance)
                else zombie.setItemSlot(EquipmentSlot.HEAD, Items.CARVED_PUMPKIN.defaultInstance)
                zombie.setDropChance(EquipmentSlot.HEAD, 0.0f)
            }

            val balloonCount = when (zombie) {
                is BrownCoat -> random.nextIntBetweenInclusive(2,3)
                is Imp -> 1
                else -> 0
            }
            if (balloonCount > 0) {
                val balloonChance = 0.4 * ((wave.toDouble() / ZombieRaid.MAXIMUM_WAVE_COUNT).pow(.5)).coerceIn(0.0, 1.0).toFloat()
                if (random.nextFloat() < balloonChance && zombie is PazZombie) zombie.spawnBalloons(balloonCount, listOf(DyeColor.ORANGE, DyeColor.BLACK, DyeColor.PURPLE))
            }
        }

        fun configurePirateInvasion(zombie: PazZombie) {
            if (zombie is Gargantuar) zombie.variant = GargantuarVariant.PIRATE
            if (zombie is Imp) zombie.variant = ImpVariant.PIRATE
            if (zombie is BrownCoat) {
                zombie.variant = BrownCoatVariant.BUCCANEER
                if (zombie.random.nextFloat() < 0.4f) {
                    zombie.setItemSlot(EquipmentSlot.MAINHAND, Items.IRON_SWORD.defaultInstance)
                    zombie.setDropChance(EquipmentSlot.MAINHAND, 0.0f)
                }
            }

            if (zombie !is Gargantuar && zombie !is Imp) {
                for (slot in mutableListOf(EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET)) {
                    val level = zombie.level() as? ServerLevel ?: continue
                    val difficulty = level.getCurrentDifficultyAt(zombie.blockPosition())
                    if (zombie.random.nextFloat() < 0.25f) {
                        val itemStack = Mob.getEquipmentForSlot(slot, 1)?.defaultInstance ?: continue
                        if (zombie.random.nextFloat() < 0.3f * difficulty.specialMultiplier) enchantMobSpawn(zombie.random, itemStack, level.getCurrentDifficultyAt(zombie.blockPosition()))
                        zombie.setItemSlot(slot, itemStack)
                        zombie.setDropChance(slot, 0f)
                    }
                }
            }
        }

        fun configureRoboArmy(zombie: PazZombie) {
            if (zombie is RoboZombie) {
                val level = zombie.level() as? ServerLevel ?: return
                if (zombie.random.nextFloat() < 0.33f) {
                    PazEntities.SOLDIER_ZOMBIE.get().create(zombie.level())?.let {
                        it.moveTo(zombie.x, zombie.y, zombie.z, zombie.yRot, 0.0f)
                        it.finalizeSpawn(level, level.getCurrentDifficultyAt(zombie.blockPosition()), MobSpawnType.JOCKEY, null, null)
                        zombie.level().addFreshEntity(it)
                        it.startRiding(zombie)
                    }
                    zombie.isTransformed = true
                }
            }
        }

        fun configureLeagueOfAwesome(zombie: PazZombie) {
            if (zombie is SuperBrainz) zombie.variant = SuperBrainzVariant.pickRandomVariant()
            if (zombie is BrownCoat) {
                val random = zombie.random
                if (random.nextFloat() < 0.15f) {
                    zombie.spawnBalloons(
                        zombie.random.nextIntBetweenInclusive(2, 3), listOf(
                            DyeColor.PURPLE,
                            DyeColor.LIME,
                            DyeColor.LIGHT_BLUE
                        )
                    )
                }
            }
        }

        fun graveDiggerEntry(raid: ZombieRaid): WaveSpawnEntry = WaveSpawnEntry(
            PazEntities.GRAVE_DIGGER.get(), if (raid.currentWaveNumber() > 4 && raid.random.nextFloat() < 0.175f) 1 else 0
        )

        fun configureRaidEquipment(zombie: PazZombie, raid: ZombieRaid) {
            val serverLevel = zombie.level() as? ServerLevel ?: return
            val progress = if (raid.numWaves <= 1 && raid.currentWaveNumber() >= raid.numWaves) 1f
            else ((raid.currentWaveNumber() - 1).toFloat() / ZombieRaid.MAXIMUM_WAVE_COUNT).coerceIn(0f, 1f)
            val localDifficulty = serverLevel.getCurrentDifficultyAt(zombie.blockPosition())
            val difficulty = raidEquipmentDifficulty(serverLevel, localDifficulty, progress)
            val random = zombie.random

            with(joshxviii.plantz.entity.ZombieEquipment) {
                zombie.equipZombieEquipment(random, progress)
                zombie.enchantZombieEquipment(random, difficulty)
            }
        }

        private fun raidEquipmentDifficulty(
            level: ServerLevel,
            difficulty: DifficultyInstance,
            progress: Float,
        ): DifficultyInstance {
            val gameTime = level.dayTime

            fun difficultyAt(localTime: Long) = DifficultyInstance(
                difficulty.difficulty,
                gameTime,
                localTime,
                1f
            )

            var low = 0L
            var high = MAX_EQUIPMENT_LOCAL_DIFFICULTY
            while (low < high) {
                val middle = (low + high) / 2
                if (difficultyAt(middle).effectiveDifficulty < difficulty.effectiveDifficulty) low = middle + 1
                else high = middle
            }

            val localTime = low + ((MAX_EQUIPMENT_LOCAL_DIFFICULTY - low) * progress).toLong()
            return difficultyAt(localTime)
        }
    }


    fun isAvailable(raid: ZombieRaid, creditsUnlocked: Boolean): Boolean {
        return raid.currentWaveNumber()+1 in minWave..maxWave && (!creditsRequired || creditsUnlocked)
    }

    fun weight(raid: ZombieRaid, creditsUnlocked: Boolean): Float = weightFn(raid, creditsUnlocked)

    fun spawnEntries(raid: ZombieRaid, creditsUnlocked: Boolean): List<WaveSpawnEntry> =
        spawnFn(raid, creditsUnlocked).map { entry ->
            entry.copy(configure = { zombie ->
                if (zombie is BrownCoat) configureRaidEquipment(zombie, raid)
                entry.configure(zombie)
            })
        }

    fun popupMessage(): Component {
        return Component.translatable("event.plantz.zombie_raid.wave.${name.lowercase()}")
    }

    data class WaveSpawnEntry(
        val entityType: EntityType<out PazZombie>,
        val count: Int = 1,
        val configure: (PazZombie) -> Unit = {},
    )
}