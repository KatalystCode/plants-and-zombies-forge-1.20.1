package joshxviii.plantz.forge

import com.mojang.serialization.Codec
import com.mojang.serialization.codecs.RecordCodecBuilder
import joshxviii.plantz.PazEntities
import joshxviii.plantz.entity.plant.CAVE_SPAWNABLE_ON
import joshxviii.plantz.entity.plant.Plant
import joshxviii.plantz.pazResource
import net.minecraft.core.BlockPos
import net.minecraft.core.Holder
import net.minecraft.core.HolderSet
import net.minecraft.core.registries.Registries
import net.minecraft.tags.BlockTags
import net.minecraft.tags.FluidTags
import net.minecraft.tags.TagKey
import net.minecraft.util.RandomSource
import net.minecraft.world.Difficulty
import net.minecraft.world.entity.EntityType
import net.minecraft.world.entity.Mob
import net.minecraft.world.entity.MobCategory
import net.minecraft.world.entity.MobSpawnType
import net.minecraft.world.entity.SpawnPlacements
import net.minecraft.world.entity.monster.Monster
import net.minecraft.world.level.LevelAccessor
import net.minecraft.world.level.ServerLevelAccessor as SLA
import net.minecraft.world.level.biome.Biome
import net.minecraft.world.level.biome.MobSpawnSettings
import net.minecraft.world.level.block.Blocks
import net.minecraft.world.level.levelgen.Heightmap
import net.minecraft.world.phys.AABB
import net.minecraftforge.common.world.BiomeModifier
import net.minecraftforge.common.world.ModifiableBiomeInfo
import net.minecraftforge.event.entity.SpawnPlacementRegisterEvent
import net.minecraftforge.registries.DeferredRegister
import net.minecraftforge.registries.ForgeRegistries
import net.minecraftforge.registries.RegistryObject

/**
 * Port of upstream PazSpawnPlacements.kt + the NeoForge PazBiomeModifier: natural plant and zombie spawns.
 * The biome side is data (the JSON files in data/plantz/forge/biome_modifier, one per upstream addBiomeSpawn line, ported entities
 * only), read by [AddSpawns] so the mob category can differ from the entity's own (upstream spawns plants as AMBIENT).
 * The spawn-rule functions are upstream's, with 1.20.1 names.
 */
object PazSpawning {
    // region biome modifier
    data class AddSpawns(val biomes: HolderSet<Biome>, val category: MobCategory, val spawners: List<MobSpawnSettings.SpawnerData>) : BiomeModifier {
        override fun modify(biome: Holder<Biome>, phase: BiomeModifier.Phase, builder: ModifiableBiomeInfo.BiomeInfo.Builder) {
            if (phase != BiomeModifier.Phase.ADD || !biomes.contains(biome)) return
            for (s in spawners) builder.mobSpawnSettings.addSpawn(category, s)
        }
        override fun codec(): Codec<out BiomeModifier> = ADD_SPAWNS_CODEC.get()
    }

    val SERIALIZERS: DeferredRegister<Codec<out BiomeModifier>> =
        DeferredRegister.create(ForgeRegistries.Keys.BIOME_MODIFIER_SERIALIZERS, "plantz")
    val ADD_SPAWNS_CODEC: RegistryObject<Codec<AddSpawns>> = SERIALIZERS.register("add_spawns") {
        RecordCodecBuilder.create<AddSpawns> { i ->
            i.group(
                net.minecraft.core.RegistryCodecs.homogeneousList(Registries.BIOME).fieldOf("biomes").forGetter(AddSpawns::biomes),
                MobCategory.CODEC.fieldOf("category").forGetter(AddSpawns::category),
                MobSpawnSettings.SpawnerData.CODEC.listOf().fieldOf("spawners").forGetter(AddSpawns::spawners),
            ).apply(i, ::AddSpawns)
        }
    }
    // endregion

    // region spawn rules (upstream Plant / PazZombie / species companions)
    private val PLANTABLE: TagKey<net.minecraft.world.level.block.Block> = Plant.PLANTABLE
    private val YETI_SPAWNABLE_ON: TagKey<net.minecraft.world.level.block.Block> = TagKey.create(Registries.BLOCK, pazResource("yeti_spawnable_on"))
    private val DAY_SPAWNS: TagKey<Biome> = TagKey.create(Registries.BIOME, pazResource("zombie/day_spawns"))
    private val WATER_SPAWNS: TagKey<Biome> = TagKey.create(Registries.BIOME, pazResource("zombie/water_spawns"))

    private fun isSpawner(reason: MobSpawnType) = reason == MobSpawnType.SPAWNER
    private fun isNearRaid(level: LevelAccessor, pos: BlockPos) = (level as? SLA)?.level?.let { it.isRaided(pos) || joshxviii.plantz.raid.ZombieRaids.isNearActiveRaid(it.dimension(), pos) } == true

    /** Plant.checkValidSpawn: plant groups spread out (none within 42 blocks), or a spawner with 60 %. Same precedence as upstream. */
    fun checkValidSpawn(level: LevelAccessor, pos: BlockPos, reason: MobSpawnType, random: RandomSource): Boolean {
        if (isNearRaid(level, pos)) return false
        val state = level.getBlockState(pos)
        return (level.getEntitiesOfClass(Plant::class.java, AABB(pos).inflate(42.0)) { it.tickCount > 0 }.isEmpty()
            && state.getCollisionShape(level, pos.above()).isEmpty) || isSpawner(reason) && random.nextFloat() < 0.6f
    }

    fun plant(type: EntityType<out Plant>, level: LevelAccessor, reason: MobSpawnType, pos: BlockPos, random: RandomSource): Boolean =
        checkValidSpawn(level, pos, reason, random) && level.getBlockState(pos.below()).`is`(PLANTABLE) && pos.y > level.seaLevel - 8

    fun mushroom(type: EntityType<out Plant>, level: LevelAccessor, reason: MobSpawnType, pos: BlockPos, random: RandomSource): Boolean =
        checkValidSpawn(level, pos, reason, random) && level.getBlockState(pos.below()).`is`(CAVE_SPAWNABLE_ON)

    fun cactus(type: EntityType<out Plant>, level: LevelAccessor, reason: MobSpawnType, pos: BlockPos, random: RandomSource): Boolean {
        val below = level.getBlockState(pos.below())
        return checkValidSpawn(level, pos, reason, random) && (below.`is`(PLANTABLE) || below.`is`(BlockTags.SAND) || below.`is`(Blocks.SOUL_SAND))
    }

    fun cherryBomb(type: EntityType<out Plant>, level: LevelAccessor, reason: MobSpawnType, pos: BlockPos, random: RandomSource): Boolean {
        val below = level.getBlockState(pos.below())
        return checkValidSpawn(level, pos, reason, random) && (below.`is`(PLANTABLE) || !below.isAir)
    }

    fun icy(type: EntityType<out Plant>, level: LevelAccessor, reason: MobSpawnType, pos: BlockPos, random: RandomSource): Boolean {
        val below = level.getBlockState(pos.below())
        return checkValidSpawn(level, pos, reason, random) && (below.`is`(PLANTABLE) || below.`is`(BlockTags.SNOW))
    }

    fun doomShroom(type: EntityType<out Plant>, level: LevelAccessor, reason: MobSpawnType, pos: BlockPos, random: RandomSource): Boolean {
        val below = level.getBlockState(pos.below())
        return checkValidSpawn(level, pos, reason, random) &&
            (below.`is`(PLANTABLE) || below.`is`(Blocks.GRAVEL) || below.`is`(Blocks.BASALT)) || below.`is`(Blocks.NETHERRACK)
    }

    fun coffeeBean(type: EntityType<out Plant>, level: LevelAccessor, reason: MobSpawnType, pos: BlockPos, random: RandomSource): Boolean {
        val below = level.getBlockState(pos.below())
        return checkValidSpawn(level, pos, reason, random) && (below.`is`(PLANTABLE) || !below.isAir)
    }

    fun lightningReed(type: EntityType<out Plant>, level: LevelAccessor, reason: MobSpawnType, pos: BlockPos, random: RandomSource): Boolean {
        val thundering = (level as? SLA)?.level?.isThundering == true
        return checkValidSpawn(level, pos, reason, random) && thundering && pos.y > level.seaLevel - 8
    }

    /** SeaShroom / TangleKelp spawn rules: in water, more often in rain (upstream Plant.checkWaterSpawn) */
    private fun water(level: LevelAccessor, reason: MobSpawnType, pos: BlockPos, random: RandomSource, chance: Double): Boolean {
        val surface = level.getHeight(Heightmap.Types.WORLD_SURFACE, pos.x, pos.z)
        val rain = if ((level as? SLA)?.level?.isRaining == true) 2.25 else 1.0
        return checkValidSpawn(level, pos.atY(surface), reason, random) && level.getFluidState(pos).`is`(FluidTags.WATER) && random.nextFloat() < chance * rain
    }
    fun seaShroom(type: EntityType<out Plant>, level: LevelAccessor, reason: MobSpawnType, pos: BlockPos, random: RandomSource) = water(level, reason, pos, random, 0.25)
    fun tangleKelp(type: EntityType<out Plant>, level: LevelAccessor, reason: MobSpawnType, pos: BlockPos, random: RandomSource) = water(level, reason, pos, random, 0.1)

    /** PazZombie.checkPazZombieSpawnRules */
    fun zombie(type: EntityType<out Mob>, level: SLA, reason: MobSpawnType, pos: BlockPos, random: RandomSource): Boolean {
        if (level.difficulty == Difficulty.PEACEFUL) return false
        val biome = level.getBiome(pos)
        val raining = level.level.isRaining
        val inWater = level.getFluidState(pos).`is`(FluidTags.WATER)
        val canSpawn = (inWater && raining) || isSpawner(reason) || biome.`is`(DAY_SPAWNS) || Monster.isDarkEnoughToSpawn(level, pos, random)
        if (!canSpawn) return false
        if (inWater) {
            val rainBonus = if (raining) 2.75f else 1.25f
            val chance = if (biome.`is`(WATER_SPAWNS)) 0.085f else 0.015f
            return isSpawner(reason) || (random.nextFloat() < chance * rainBonus && pos.y > level.seaLevel - 3)
        }
        return Mob.checkMobSpawnRules(type, level, reason, pos, random)
    }

    /** ZombieYeti.checkZombieYetiSpawnRules (same precedence as upstream) */
    fun yeti(type: EntityType<out Mob>, level: SLA, reason: MobSpawnType, pos: BlockPos, random: RandomSource): Boolean =
        level.difficulty != Difficulty.PEACEFUL && (isSpawner(reason) || Monster.isDarkEnoughToSpawn(level, pos, random)) &&
            Mob.checkMobSpawnRules(type, level, reason, pos, random) ||
            level.getBlockState(pos.below()).`is`(YETI_SPAWNABLE_ON) && pos.y > level.seaLevel

    /** DiggerZombie.checkMinerSpawnRules: dark and deep, or anywhere inside a mineshaft */
    fun digger(type: EntityType<out Mob>, level: SLA, reason: MobSpawnType, pos: BlockPos, random: RandomSource): Boolean {
        if (level.difficulty == Difficulty.PEACEFUL) return false
        if (pos.y < 10 && (isSpawner(reason) || Monster.isDarkEnoughToSpawn(level, pos, random)) && Mob.checkMobSpawnRules(type, level, reason, pos, random)) return true
        return (level as? net.minecraft.server.level.ServerLevel)?.structureManager()
            ?.getStructureWithPieceAt(pos, net.minecraft.tags.StructureTags.MINESHAFT)?.isValid == true
    }

    fun zombat(type: EntityType<out Mob>, level: SLA, reason: MobSpawnType, pos: BlockPos, random: RandomSource): Boolean =
        level.difficulty != Difficulty.PEACEFUL && Mob.checkMobSpawnRules(type, level, reason, pos, random)

    /** ElectricSlide.checkElectricSlideSpawnRules: thunderstorms only, above sea level */
    fun electricSlide(type: EntityType<out Mob>, level: SLA, reason: MobSpawnType, pos: BlockPos, random: RandomSource): Boolean =
        level.difficulty != Difficulty.PEACEFUL && (isSpawner(reason) || Monster.isDarkEnoughToSpawn(level, pos, random)) &&
            Mob.checkMobSpawnRules(type, level, reason, pos, random) && pos.y > level.seaLevel && level.level.isThundering

    fun onPlacements(event: SpawnPlacementRegisterEvent) {
        val ground = SpawnPlacements.Type.ON_GROUND
        val hm = Heightmap.Types.MOTION_BLOCKING_NO_LEAVES
        fun <T : Plant> p(type: EntityType<T>, rule: (EntityType<out Plant>, LevelAccessor, MobSpawnType, BlockPos, RandomSource) -> Boolean,
                          heightmap: Heightmap.Types = hm, placement: SpawnPlacements.Type = ground) =
            event.register(type, placement, heightmap, { t, l, r, pos, rnd -> rule(t, l, r, pos, rnd) }, SpawnPlacementRegisterEvent.Operation.REPLACE)
        fun <T : Mob> z(type: EntityType<T>, rule: (EntityType<out Mob>, SLA, MobSpawnType, BlockPos, RandomSource) -> Boolean,
                        placement: SpawnPlacements.Type = ground) =
            event.register(type, placement, hm, { t, l, r, pos, rnd -> rule(t, l, r, pos, rnd) }, SpawnPlacementRegisterEvent.Operation.REPLACE)
        with(PazEntities) {
            p(CACTUS.get(), ::cactus); p(LIGHTNING_REED.get(), ::lightningReed); p(CHERRY_BOMB.get(), ::cherryBomb)
            p(CHOMPER.get(), ::plant); p(FIRE_PEA_SHOOTER.get(), ::plant); p(FUME_SHROOM.get(), ::mushroom)
            p(ICE_SHROOM.get(), ::icy); p(DOOM_SHROOM.get(), ::doomShroom); p(ICE_PEA_SHOOTER.get(), ::icy)
            p(CABBAGE_PULT.get(), ::plant); p(KERNEL_PULT.get(), ::plant); p(MELON_PULT.get(), ::plant); p(BONK_CHOY.get(), ::plant)
            p(PEA_SHOOTER.get(), ::plant); p(POTATO_MINE.get(), ::plant); p(SCAREDY_SHROOM.get(), ::mushroom)
            p(SUNFLOWER.get(), ::plant); p(PUFF_SHROOM.get(), ::mushroom); p(WALL_NUT.get(), ::plant); p(SUN_SHROOM.get(), ::mushroom)
            p(COFFEE_BEAN.get(), ::coffeeBean, Heightmap.Types.MOTION_BLOCKING); p(SQUASH.get(), ::plant)
            p(HYPNOSHROOM.get(), ::plant); p(GRAVE_BUSTER.get(), ::plant)
            p(SEA_SHROOM.get(), ::seaShroom, placement = SpawnPlacements.Type.IN_WATER)
            p(TANGLE_KELP.get(), ::tangleKelp, placement = SpawnPlacements.Type.IN_WATER)
            z(BROWN_COAT.get(), ::zombie, SpawnPlacements.Type.NO_RESTRICTIONS)
            z(NEWSPAPER_ZOMBIE.get(), ::zombie, SpawnPlacements.Type.NO_RESTRICTIONS)
            z(ZOMBIE_YETI.get(), ::yeti); z(DISCO_ZOMBIE.get(), ::zombie); z(ALL_STAR.get(), ::zombie)
            z(DIGGER_ZOMBIE.get(), ::digger); z(GRAVE_DIGGER.get(), ::zombie); z(IMP.get(), ::zombie); z(ZOMBAT.get(), ::zombat)
            z(ELECTRIC_SLIDE.get(), ::electricSlide)
        }
    }
    // endregion
}
