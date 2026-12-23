package joshxviii.plantz.entity.zombie

import net.minecraft.world.item.DyeColor
import net.minecraft.nbt.CompoundTag
import net.minecraft.network.chat.Component
import net.minecraft.network.syncher.EntityDataAccessor
import net.minecraft.network.syncher.EntityDataSerializers
import net.minecraft.network.syncher.SynchedEntityData
import net.minecraft.server.level.ServerLevel
import net.minecraft.tags.BiomeTags
import net.minecraft.util.RandomSource
import net.minecraft.world.DifficultyInstance
import net.minecraft.world.entity.EntityType
import net.minecraft.world.entity.MobSpawnType
import net.minecraft.world.entity.SpawnGroupData
import net.minecraft.world.level.Level
import net.minecraft.world.level.ServerLevelAccessor
import net.minecraft.world.level.levelgen.structure.BuiltinStructures
import net.minecraftforge.common.Tags

/**
 * Port of upstream entity/zombie/BrownCoat.kt. Variants (snow/desert/buccaneer/vampire) by biome like upstream; the biome
 * checks use Forge/vanilla 1.20.1 biome tags instead of upstream's own has_browncoat_* tags.
 * Zombie equipment (cones/buckets/doors/coffins) ported in Batch C.
 */
class BrownCoat(type: EntityType<out BrownCoat>, level: Level) : PazZombie(type, level) {
    companion object {
        /** Upstream: true. Kept (user DECIDED 2026-12-19: P&Z zombies may break doors). */
        const val BREAK_DOORS = true
        val DATA_VARIANT_ID: EntityDataAccessor<Int> = SynchedEntityData.defineId(BrownCoat::class.java, EntityDataSerializers.INT)
    }

    init { xpReward = 3 }

    var variant: BrownCoatVariant
        get() = BrownCoatVariant.byId(this.entityData.get(DATA_VARIANT_ID))
        set(value) = this.entityData.set(DATA_VARIANT_ID, value.ordinal)

    override fun defineSynchedData() {
        super.defineSynchedData()
        entityData.define(DATA_VARIANT_ID, BrownCoatVariant.getDefault().ordinal)
    }

    /** Balloons are tied on after this zombie is in the world (finalizeSpawn runs before it is added). */
    private var balloonsNextTick = false
    override fun tick() {
        super.tick()
        (level() as? ServerLevel)?.let { if (transformationTrap) tickTrap(it) }
        if (balloonsNextTick && !level().isClientSide) { balloonsNextTick = false; spawnWithBalloons() }
    }

    /** upstream TransformationTrapGoal: a rare, sparking Browncoat that lightning turns into Super Brainz when a player comes near */
    private var transformationTrap = false
    private fun tickTrap(level: ServerLevel) {
        if (tickCount % 6 == 0) level.sendParticles(joshxviii.plantz.particles.PazParticleTypes.ELECTRIFIED.get(), x, y + bbHeight * 0.5, z, 1, 0.25, bbHeight * 0.15, 0.25, 0.0)
        if (!level.hasNearbyAlivePlayer(x, y, z, 10.0)) return
        transformationTrap = false
        net.minecraft.world.entity.EntityType.LIGHTNING_BOLT.create(level)?.let { bolt -> bolt.moveTo(x, y, z); bolt.setVisualOnly(true); level.addFreshEntity(bolt) }
        dropLeash(true, true)
        convertTo(joshxviii.plantz.PazEntities.SUPER_BRAINZ.get(), true)?.let {
            it.playSound(net.minecraft.sounds.SoundEvents.ZOMBIE_VILLAGER_CONVERTED)
            it.playSound(joshxviii.plantz.PazSounds.get("entity.super_brainz.hurt"), 3f, 0.9f)
            it.heal(it.maxHealth)
            it.isFlying = isFlying
        }
    }

    override fun isBaby(): Boolean = isBabyZombie()
    override fun populateDefaultEquipmentSlots(random: RandomSource, difficulty: DifficultyInstance) = randomEquip(random, difficulty)

    override fun addAdditionalSaveData(tag: CompoundTag) {
        super.addAdditionalSaveData(tag)
        tag.putString("variant", variant.serializedName)
        tag.putBoolean("transformation_trap", transformationTrap)
    }

    override fun readAdditionalSaveData(tag: CompoundTag) {
        super.readAdditionalSaveData(tag)
        variant = BrownCoatVariant.byName(tag.getString("variant"))
        transformationTrap = tag.getBoolean("transformation_trap")
    }

    fun spawnWithBalloons() {
        var count = random.nextIntBetweenInclusive(2, 3)
        if (variant == BrownCoatVariant.BROWNCOAT && random.nextFloat() < 0.33) { variant = BrownCoatVariant.BALLOON; count += 2 }
        spawnBalloons(count, when (variant) {
            BrownCoatVariant.DESERT -> listOf(DyeColor.ORANGE, DyeColor.BROWN)
            BrownCoatVariant.SNOWCOAT -> listOf(DyeColor.LIGHT_BLUE, DyeColor.WHITE)
            BrownCoatVariant.BUCCANEER -> listOf(DyeColor.BLACK, DyeColor.RED)
            else -> listOf(DyeColor.RED, DyeColor.YELLOW, DyeColor.BLUE)
        })
    }
    override fun onSpawnedFromItem() {
        if (variant == BrownCoatVariant.BALLOON) spawnWithBalloons()
        if (variant == BrownCoatVariant.BUCCANEER) joshxviii.plantz.raid.WaveType.configurePirateInvasion(this)
    }

    override fun canFreeze(): Boolean = if (variant == BrownCoatVariant.SNOWCOAT) false else super.canFreeze()

    override fun getTypeName(): Component =
        if (variant != BrownCoatVariant.BROWNCOAT) Component.translatable("entity.plantz.browncoat.variant.${variant.name.lowercase()}")
        else super.getTypeName()

    override fun finalizeSpawn(level: ServerLevelAccessor, difficulty: DifficultyInstance, spawnReason: MobSpawnType,
                               groupData: SpawnGroupData?, tag: CompoundTag?): SpawnGroupData? {
        val data = super.finalizeSpawn(level, difficulty, spawnReason, groupData, tag)
        setCanBreakDoors(BREAK_DOORS)
        if (spawnReason != MobSpawnType.EVENT && spawnReason != MobSpawnType.SPAWN_EGG && spawnReason != MobSpawnType.COMMAND) {
            with(joshxviii.plantz.entity.ZombieEquipment) { equipZombieEquipment(level.random, difficulty.specialMultiplier + 0.1f) }
            val biome = level.getBiome(blockPosition())
            val server = level.level as? ServerLevel
            val shipwreck = server?.structureManager()?.let { sm ->
                val s = server.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.STRUCTURE)
                listOf(BuiltinStructures.SHIPWRECK, BuiltinStructures.SHIPWRECK_BEACHED).any { key ->
                    s.get(key)?.let { sm.getStructureWithPieceAt(blockPosition(), it).isValid } == true
                }
            } ?: false
            variant = BrownCoatVariant.pickForBiome(
                biome.`is`(Tags.Biomes.IS_SNOWY),
                biome.`is`(Tags.Biomes.IS_DESERT),
                biome.`is`(BiomeTags.IS_BEACH),
                shipwreck,
                level.random
            )
            if (spawnReason != MobSpawnType.REINFORCEMENT && y > level.seaLevel && level.random.nextFloat() < 0.02f) balloonsNextTick = true
        }
        if (spawnReason == MobSpawnType.NATURAL && variant == BrownCoatVariant.BROWNCOAT && level.random.nextFloat() < 0.001f + difficulty.specialMultiplier * 0.01f) transformationTrap = true
        return data
    }
}
