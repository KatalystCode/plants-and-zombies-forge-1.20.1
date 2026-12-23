package joshxviii.plantz.entity.zombie

import joshxviii.plantz.PazDamageTypes
import joshxviii.plantz.PazEffects
import joshxviii.plantz.PazEntities
import joshxviii.plantz.PazSounds
import joshxviii.plantz.ai.goal.ProjectileAttackGoal
import joshxviii.plantz.item.PazItems
import net.minecraft.core.BlockPos
import net.minecraft.core.Direction
import net.minecraft.core.particles.BlockParticleOption
import net.minecraft.core.particles.ParticleTypes
import net.minecraft.nbt.CompoundTag
import net.minecraft.nbt.ListTag
import net.minecraft.nbt.NbtUtils
import net.minecraft.network.chat.Component
import net.minecraft.network.syncher.EntityDataAccessor
import net.minecraft.network.syncher.EntityDataSerializers
import net.minecraft.network.syncher.SynchedEntityData
import net.minecraft.server.level.ServerLevel
import net.minecraft.sounds.SoundEvent
import net.minecraft.sounds.SoundEvents
import net.minecraft.util.Mth
import net.minecraft.util.StringRepresentable
import net.minecraft.world.DifficultyInstance
import net.minecraft.world.damagesource.DamageSource
import net.minecraft.world.effect.MobEffectInstance
import net.minecraft.world.entity.*
import net.minecraft.world.entity.ai.attributes.AttributeModifier
import net.minecraft.world.entity.ai.attributes.Attributes
import net.minecraft.world.entity.ai.control.MoveControl
import net.minecraft.world.entity.ai.goal.FloatGoal
import net.minecraft.world.entity.ai.goal.Goal
import net.minecraft.world.entity.item.FallingBlockEntity
import net.minecraft.world.entity.monster.Zombie
import net.minecraft.world.entity.projectile.ThrowableItemProjectile
import net.minecraft.world.item.Item
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items
import net.minecraft.world.level.Level
import net.minecraft.world.level.ServerLevelAccessor
import net.minecraft.world.level.block.Blocks
import net.minecraft.world.level.gameevent.GameEvent
import net.minecraft.world.level.material.Fluids
import net.minecraft.world.phys.EntityHitResult
import net.minecraft.world.phys.HitResult
import net.minecraft.world.phys.Vec3
import java.util.UUID
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

// Ports of upstream entity/zombie/{NewspaperZombie, BackupDancer, DiscoZombie, AllStar(+Variant), ZombieYeti}.kt,
// ai/goal/SummonMinionsGoal.kt and entity/projectile/PowderSnowChunk.kt.

private fun uuid(name: String) = UUID.nameUUIDFromBytes("plantz:$name".toByteArray())

class NewspaperZombie(type: EntityType<out NewspaperZombie>, level: Level) : PazZombie(type, level) {
    companion object {
        val ANGRY_BONUS_ID: UUID = uuid("angry_zombie_bonus")
        val PREFERRED_WEAPONS: net.minecraft.tags.TagKey<net.minecraft.world.item.Item> = net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.ITEM, joshxviii.plantz.pazResource("newspaper_zombie_preferred_weapons"))
    }
    override fun canReplaceCurrentItem(new: net.minecraft.world.item.ItemStack, current: net.minecraft.world.item.ItemStack): Boolean =
        joshxviii.plantz.entity.preferredWeapon(PREFERRED_WEAPONS, new, current) ?: super.canReplaceCurrentItem(new, current)

    fun isAngry(): Boolean = !offhandItem.`is`(PazItems.NEWSPAPER.get())

    // 26.x calls onEquipItem for any equipment change; 1.20.1 not when the paper breaks (shrink), so check each tick
    override fun tick() {
        super.tick()
        if (!level().isClientSide) { if (isAngry()) applyAngerBoost() else removeAngerBoost() }
    }

    fun removeAngerBoost() {
        val speed = getAttribute(Attributes.MOVEMENT_SPEED) ?: return
        if (speed.getModifier(ANGRY_BONUS_ID) == null) return
        speed.removeModifier(ANGRY_BONUS_ID)
        getAttribute(Attributes.ATTACK_DAMAGE)?.removeModifier(ANGRY_BONUS_ID)
        setCanBreakDoors(false)
    }

    fun applyAngerBoost() {
        val speed = getAttribute(Attributes.MOVEMENT_SPEED) ?: return
        if (speed.getModifier(ANGRY_BONUS_ID) != null) return
        speed.addTransientModifier(AttributeModifier(ANGRY_BONUS_ID, "plantz:angry_zombie_bonus", 0.11, AttributeModifier.Operation.ADDITION))
        getAttribute(Attributes.ATTACK_DAMAGE)?.addTransientModifier(AttributeModifier(ANGRY_BONUS_ID, "plantz:angry_zombie_bonus", 2.0, AttributeModifier.Operation.ADDITION))
        setCanBreakDoors(true)
    }

    override fun finalizeSpawn(level: ServerLevelAccessor, difficulty: DifficultyInstance, spawnReason: MobSpawnType,
                               groupData: SpawnGroupData?, tag: CompoundTag?): SpawnGroupData? {
        val data = super.finalizeSpawn(level, difficulty, spawnReason, groupData, tag)
        if (getItemBySlot(EquipmentSlot.OFFHAND).isEmpty) {
            setItemSlot(EquipmentSlot.OFFHAND, PazItems.NEWSPAPER.get().defaultInstance)
            setDropChance(EquipmentSlot.OFFHAND, 0.0f)
        }
        useItems()
        return data
    }
}

class BackupDancer(type: EntityType<out BackupDancer>, level: Level) : PazZombie(type, level) {
    override fun getAmbientSound(): SoundEvent = PazSounds.get("entity.backup_dancer.ambient")
    override fun getHurtSound(source: DamageSource): SoundEvent = PazSounds.get("entity.backup_dancer.hurt")
    override fun getDeathSound(): SoundEvent = PazSounds.get("entity.backup_dancer.death")
    override fun handleAttributes(difficulty: Float) {}
    override fun randomizeReinforcementsChance() {}
    override fun finalizeSpawn(level: ServerLevelAccessor, difficulty: DifficultyInstance, spawnReason: MobSpawnType,
                               groupData: SpawnGroupData?, tag: CompoundTag?): SpawnGroupData? {
        val data = super.finalizeSpawn(level, difficulty, spawnReason, groupData, tag)
        setCanBreakDoors(false)
        return data
    }
}

class DiscoZombie(type: EntityType<out DiscoZombie>, level: Level) : PazZombie(type, level) {
    companion object {
        val SUMMON_TIME_ID: EntityDataAccessor<Int> = SynchedEntityData.defineId(DiscoZombie::class.java, EntityDataSerializers.INT)
    }
    init { xpReward = 12 }
    var summoningTime: Int
        get() = this.entityData.get(SUMMON_TIME_ID)
        set(value) = this.entityData.set(SUMMON_TIME_ID, value)
    private val trackedBackupDancerIds = mutableSetOf<UUID>()

    override fun defineSynchedData() { super.defineSynchedData(); entityData.define(SUMMON_TIME_ID, 0) }
    override fun addAdditionalSaveData(tag: CompoundTag) {
        super.addAdditionalSaveData(tag)
        tag.put("tracked_backup", ListTag().also { l -> trackedBackupDancerIds.forEach { l.add(NbtUtils.createUUID(it)) } })
    }
    override fun readAdditionalSaveData(tag: CompoundTag) {
        super.readAdditionalSaveData(tag)
        trackedBackupDancerIds.clear()
        tag.getList("tracked_backup", 11).forEach { trackedBackupDancerIds.add(NbtUtils.loadUUID(it)) }
    }
    override val holdsStill: Boolean get() = summoningTime > 0

    override fun tick() {
        super.tick()
        if (summoningTime > 0) { actionAnimation.startIfStopped(tickCount); summoningTime++ }
        if (summoningTime == 10) playSound(PazSounds.get("entity.disco_zombie.boogie"), 1.0f, 1.0f)
        if (summoningTime == 20) playSound(PazSounds.get("entity.disco_zombie.summon"), 1.0f, 1.0f)
        if (summoningTime > 40) { actionAnimation.stop(); summoningTime = 0 }
    }

    override fun registerGoals() {
        super.registerGoals()
        goalSelector.addGoal(1, SummonMinionsGoal(this, { PazEntities.BACKUP_DANCER.get() }, trackedBackupDancerIds,
            isSummoning = { summoningTime > 0 }, beginSummoning = { summoningTime = 1 }, addToRaidHealth = false))
    }

    override fun getAmbientSound(): SoundEvent = PazSounds.get("entity.disco_zombie.ambient")
    override fun getHurtSound(source: DamageSource): SoundEvent = PazSounds.get("entity.disco_zombie.hurt")
    override fun getDeathSound(): SoundEvent = PazSounds.get("entity.disco_zombie.death")
    override fun randomizeReinforcementsChance() {}
    override fun finalizeSpawn(level: ServerLevelAccessor, difficulty: DifficultyInstance, spawnReason: MobSpawnType,
                               groupData: SpawnGroupData?, tag: CompoundTag?): SpawnGroupData? {
        val data = super.finalizeSpawn(level, difficulty, spawnReason, groupData, tag)
        if (spawnReason != MobSpawnType.CONVERSION) setCanBreakDoors(true)
        return data
    }
}

/** Upstream ai/goal/SummonMinionsGoal.kt (raid bookkeeping + hypnosis carry-over come with those systems). */
class SummonMinionsGoal(
    private val summoner: PazZombie,
    private val minionType: () -> EntityType<out PazZombie>,
    private val trackedMinionIds: MutableSet<UUID>?,
    private val isSummoning: () -> Boolean,
    private val beginSummoning: () -> Unit,
    private val configureMinion: (PazZombie) -> Unit = {},
    private val canSummon: () -> Boolean = { true },
    private val addToRaidHealth: Boolean = true,
) : Goal() {
    companion object {
        const val DEFAULT_AMOUNT = 3
        const val MAX_TRACKED_MINIONS = 3
        const val MAX_NEARBY_MINIONS = 7
        const val SUMMON_DISTANCE = 2
        const val SUMMON_DELAY_TIME = 255
    }
    private var summonTime = summoner.random.nextInt(20, 60)

    override fun canUse(): Boolean {
        if (isSummoning()) return true
        if (!canSummon() || !summoner.isAggressive || summoner.isDeadOrDying || summoner.target?.isAlive != true) return false
        val level = summoner.level() as? ServerLevel ?: return false
        updateTrackedMinions(level)
        return (trackedMinionIds?.size ?: 0) < MAX_TRACKED_MINIONS && countNearbyMinions(level) < MAX_NEARBY_MINIONS
    }

    override fun tick() {
        if (--summonTime == 0 && !isSummoning()) beginSummoning()
        if (isSummoning() && summonTime < -8) summonMinions()
    }

    private fun updateTrackedMinions(level: ServerLevel) {
        trackedMinionIds?.removeIf { uuid -> level.getEntity(uuid)?.let { !it.isAlive } ?: true }
    }

    private fun countNearbyMinions(level: ServerLevel): Int {
        val type = minionType()
        return level.getEntitiesOfClass(PazZombie::class.java, summoner.boundingBox.inflate(16.0)) { it.type == type }.size
    }

    private fun getSummonAmount(level: ServerLevel): Int {
        var amount = DEFAULT_AMOUNT
        val multi = level.getCurrentDifficultyAt(summoner.blockPosition()).specialMultiplier
        if (multi > 0.0f) repeat(3) { if (summoner.random.nextFloat() < 0.25f * multi) amount++ }
        return amount
    }

    private fun summonMinions() {
        summonTime = SUMMON_DELAY_TIME + summoner.random.nextInt(50)
        val target = summoner.target ?: return
        val level = summoner.level() as? ServerLevel ?: return
        updateTrackedMinions(level)
        val amount = min(getSummonAmount(level), min(MAX_TRACKED_MINIONS - (trackedMinionIds?.size ?: 0), MAX_NEARBY_MINIONS - countNearbyMinions(level)))
        if (amount <= 0) return
        val angleToTarget = summoner.yRot * Mth.DEG_TO_RAD
        val minY = (min(target.y, summoner.y) - 2.0).coerceIn(summoner.y - 3.0, summoner.y + 2.0)
        val maxY = (max(target.y, summoner.y) + 2.0).coerceIn(summoner.y - 3.0, summoner.y + 2.0)
        val angleBetween = 2.0 * Math.PI / amount
        for (index in 1..amount) {
            val angleOffset = angleBetween * index - angleBetween * (amount + 1) * 0.5
            tryCreateMinion(level, summoner.x + cos(angleOffset + angleToTarget) * SUMMON_DISTANCE,
                summoner.z + sin(angleOffset + angleToTarget) * SUMMON_DISTANCE, minY, maxY, angleToTarget)
        }
    }

    private fun tryCreateMinion(level: ServerLevel, x: Double, z: Double, minY: Double, maxY: Double, angle: Float) {
        var pos = BlockPos.containing(x, maxY, z)
        var topOffset = 0.0
        var found = false
        do {
            val below = pos.below()
            val state = level.getBlockState(pos)
            if (level.getBlockState(below).isFaceSturdy(level, below, Direction.UP)) {
                if (!level.isEmptyBlock(pos)) {
                    val shape = state.getCollisionShape(level, pos)
                    if (!shape.isEmpty) topOffset = shape.max(Direction.Axis.Y)
                }
                found = true
                break
            }
            if (state.fluidState.`is`(Fluids.WATER)) { topOffset = state.fluidState.getHeight(level, pos).toDouble(); found = true; break }
            pos = pos.below()
        } while (pos.y >= Mth.floor(minY) - 1)
        if (!found) return
        val minion = minionType().create(level) ?: return
        minion.moveTo(x, pos.y + topOffset, z, angle * (180.0f / Math.PI.toFloat()), 0.0f)
        minion.finalizeSpawn(level, level.getCurrentDifficultyAt(pos), MobSpawnType.REINFORCEMENT,
            joshxviii.plantz.raid.PazZombieGroupData(summoner.isFromRaid, isCountedTowardRaidHealth = summoner.isFromRaid && addToRaidHealth, ignoreFlag = true), null)
        summoner.getEffect(PazEffects.HYPNOTIZE.get())?.let { minion.addEffect(MobEffectInstance(it)) }
        configureMinion(minion)
        if (!level.addFreshEntity(minion)) return
        trackedMinionIds?.add(minion.uuid)
        level.gameEvent(GameEvent.ENTITY_PLACE, Vec3(x, pos.y + topOffset, z), GameEvent.Context.of(summoner))
    }
}

enum class AllStarVariant(val suffix: String) : StringRepresentable {
    ALL_STAR(""), GIGA("giga");
    override fun getSerializedName(): String = suffix
    companion object {
        fun getDefault() = ALL_STAR
        fun byName(name: String) = entries.firstOrNull { it.suffix == name } ?: ALL_STAR
        fun byId(id: Int) = entries.getOrElse(id) { ALL_STAR }
    }
}

class AllStar(type: EntityType<out AllStar>, level: Level) : PazZombie(type, level) {
    companion object {
        val CHARGE_TIME_ID: EntityDataAccessor<Int> = SynchedEntityData.defineId(AllStar::class.java, EntityDataSerializers.INT)
        val DATA_VARIANT_ID: EntityDataAccessor<Int> = SynchedEntityData.defineId(AllStar::class.java, EntityDataSerializers.INT)
        val CHARGE_BOOST_ID: UUID = uuid("charge_boost")
        val GIGA_EFFECTS_ID: UUID = uuid("giga_effects")
    }
    init { xpReward = 12 }

    override fun getAmbientSound(): SoundEvent = PazSounds.get("entity.all_star.ambient")
    override fun getHurtSound(source: DamageSource): SoundEvent = PazSounds.get("entity.all_star.hurt")
    override fun getDeathSound(): SoundEvent = PazSounds.get("entity.all_star.death")

    var chargingTime: Int
        get() = this.entityData.get(CHARGE_TIME_ID)
        set(value) = this.entityData.set(CHARGE_TIME_ID, value)
    var variant: AllStarVariant
        get() = AllStarVariant.byId(this.entityData.get(DATA_VARIANT_ID))
        set(value) = this.entityData.set(DATA_VARIANT_ID, value.ordinal)

    override fun defineSynchedData() {
        super.defineSynchedData()
        entityData.define(CHARGE_TIME_ID, -1)
        entityData.define(DATA_VARIANT_ID, AllStarVariant.getDefault().ordinal)
    }

    override fun onSyncedDataUpdated(accessor: EntityDataAccessor<*>) {
        super.onSyncedDataUpdated(accessor)
        if (accessor == DATA_VARIANT_ID && variant == AllStarVariant.GIGA) {
            if (getItemBySlot(EquipmentSlot.HEAD).`is`(PazItems.FOOTBALL_HELMET.get())) setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY)
            getAttribute(Attributes.ARMOR)?.let {
                if (it.getModifier(GIGA_EFFECTS_ID) == null) it.addTransientModifier(AttributeModifier(GIGA_EFFECTS_ID, "plantz:giga_effects", 4.0, AttributeModifier.Operation.ADDITION))
            }
        }
    }

    override fun addAdditionalSaveData(tag: CompoundTag) { super.addAdditionalSaveData(tag); tag.putString("variant", variant.serializedName) }
    override fun readAdditionalSaveData(tag: CompoundTag) { super.readAdditionalSaveData(tag); variant = AllStarVariant.byName(tag.getString("variant")) }

    override fun tick() {
        super.tick()
        val level = level()
        if (chargingTime >= 0) {
            val direction = lookAngle
            deltaMovement = Vec3(direction.x * 0.4, deltaMovement.y, direction.z * 0.4)
            actionAnimation.startIfStopped(tickCount)
            if (level is ServerLevel) {
                level.sendParticles(BlockParticleOption(ParticleTypes.BLOCK, level.getBlockState(blockPosition().below())), x, y + 0.05, z, 1, 0.0, 0.0, 0.0, 0.6)
                if (tickCount % 2 == 0) level.sendParticles(ParticleTypes.WHITE_ASH, x, randomY, z, 2, 0.1, 0.2, 0.1, 0.05) // 26.x white smoke
            }
            if (chargingTime == 0) removeChargeBoost()
            chargingTime--
        } else actionAnimation.stop()
    }

    override fun doPush(entity: Entity) {
        super.doPush(entity)
        if (chargingTime >= 0 && isAlive) {
            if (entity is Zombie) entity.knockback(0.7, x - entity.x, z - entity.z)
            else if (entity is LivingEntity) {
                entity.hurt(PazDamageTypes.source(level(), PazDamageTypes.ZOMBIE_TRAMPLE, this, this), 1.5f)
                entity.knockback(2.0, x - entity.x, z - entity.z)
            }
        }
    }

    fun removeChargeBoost() {
        getAttribute(Attributes.KNOCKBACK_RESISTANCE)?.removeModifier(CHARGE_BOOST_ID)
        getAttribute(Attributes.ATTACK_KNOCKBACK)?.removeModifier(CHARGE_BOOST_ID)
    }

    fun applyChargeBoost() {
        removeChargeBoost()
        getAttribute(Attributes.KNOCKBACK_RESISTANCE)?.addTransientModifier(AttributeModifier(CHARGE_BOOST_ID, "plantz:charge_boost", 99.0, AttributeModifier.Operation.ADDITION))
        getAttribute(Attributes.ATTACK_KNOCKBACK)?.addTransientModifier(AttributeModifier(CHARGE_BOOST_ID, "plantz:charge_boost", 4.0, AttributeModifier.Operation.ADDITION))
    }

    override fun registerGoals() { super.registerGoals(); goalSelector.addGoal(1, ChargeGoal(this)) }
    override fun canPickUpLoot(): Boolean = false

    override fun getTypeName(): Component =
        if (variant != AllStarVariant.ALL_STAR) Component.translatable("entity.plantz.all_star.variant.${variant.name.lowercase()}") else super.getTypeName()

    override fun finalizeSpawn(level: ServerLevelAccessor, difficulty: DifficultyInstance, spawnReason: MobSpawnType,
                               groupData: SpawnGroupData?, tag: CompoundTag?): SpawnGroupData? {
        val data = super.finalizeSpawn(level, difficulty, spawnReason, groupData, tag)
        setCanBreakDoors(true)
        if (getItemBySlot(EquipmentSlot.HEAD).isEmpty && variant != AllStarVariant.GIGA) {
            setItemSlot(EquipmentSlot.HEAD, PazItems.FOOTBALL_HELMET.get().defaultInstance)
            setDropChance(EquipmentSlot.HEAD, 0.0f)
        }
        return data
    }
    override fun onSpawnedFromItem() { if (variant == AllStarVariant.GIGA) bossify() }
    override fun onBossified() { variant = AllStarVariant.GIGA }

    private class ChargeGoal(val allStar: AllStar) : Goal() {
        companion object { const val CHARGE_DELAY_TIME = 125; const val CHARGING_DURATION = 40 }
        var chargeDelayTime = allStar.random.nextInt(40, 50)
        override fun canUse(): Boolean {
            allStar.target?.distanceTo(allStar)?.let { if (it < 1.5f) return false }
            return allStar.isAggressive && !allStar.isDeadOrDying
        }
        override fun stop() { super.stop(); chargeDelayTime = allStar.random.nextInt(40, 50) }
        override fun tick() {
            super.tick()
            if (--chargeDelayTime == 0) {
                allStar.applyChargeBoost()
                allStar.playSound(joshxviii.plantz.PazSounds.newer("trials:wind_charge", SoundEvents.FIREWORK_ROCKET_BLAST), 1.5f, 1.3f) // 26.x wind charge burst
                allStar.playSound(PazSounds.get("entity.all_star.whistle"), 0.5f, allStar.voicePitch)
                allStar.chargingTime = CHARGING_DURATION
                chargeDelayTime = CHARGE_DELAY_TIME + allStar.random.nextInt(50)
            }
        }
    }
}

class ZombieYeti(type: EntityType<out ZombieYeti>, level: Level) : PazZombie(type, level) {
    companion object {
        val BASH_TIME_ID: EntityDataAccessor<Int> = SynchedEntityData.defineId(ZombieYeti::class.java, EntityDataSerializers.INT)
        /** 26.x SCALE attribute 1.25 (no 1.20.1 equivalent): applied by the renderer; the hitbox is registered pre-scaled. */
        const val SCALE = 1.25f
    }
    var bashTime: Int
        get() = this.entityData.get(BASH_TIME_ID)
        set(value) = this.entityData.set(BASH_TIME_ID, value)
    init { xpReward = 25 }

    override fun registerGoals() {
        super.registerGoals()
        goalSelector.addGoal(1, FloatGoal(this))
        goalSelector.addGoal(2, ProjectileAttackGoal(
            usingEntity = this,
            projectileFactory = { PowderSnowChunk(level(), this) },
            velocity = 1.0,
            inaccuracy = 1.2f,
            actionSuccessEffect = { swing(usedItemHand) },
            actionPredicate = {
                val t = it.target
                it.random.nextDouble() < 0.25 && t != null && it.distanceTo(t) > 6.5f &&
                    !canReach(navigation.path, t.blockPosition())
            },
            actionDelay = 35))
    }

    private fun canReach(path: net.minecraft.world.level.pathfinder.Path?, target: BlockPos): Boolean =
        path?.endNode?.let { target.distSqr(net.minecraft.core.Vec3i(it.x, it.y, it.z)) <= 2.25 } ?: false

    override fun getAmbientSound(): SoundEvent = PazSounds.get("entity.zombie_yeti.ambient")
    override fun getHurtSound(source: DamageSource): SoundEvent = PazSounds.get("entity.zombie_yeti.hurt")
    override fun getDeathSound(): SoundEvent = PazSounds.get("entity.zombie_yeti.death")

    override fun defineSynchedData() { super.defineSynchedData(); entityData.define(BASH_TIME_ID, 0) }

    override fun tick() {
        super.tick()
        if (bashTime > 0 || swinging) {
            actionAnimation.startIfStopped(tickCount)
            if (bashTime++ > 20) { actionAnimation.stop(); bashTime = 0 }
        }
    }

    override fun doPush(entity: Entity) {
        super.doPush(entity)
        if (isPathFinding && target != null && entity is LivingEntity && entity !is Zombie) {
            entity.hurt(PazDamageTypes.source(level(), PazDamageTypes.ZOMBIE_TRAMPLE, this, this), 2.5f)
            entity.knockback(0.2, x - entity.x, z - entity.z)
        }
    }

    override fun canEquipDuckyInWater(): Boolean = false
    override fun canPickUpLoot(): Boolean = false
    override fun randomizeReinforcementsChance() {}

    override fun doHurtTarget(target: Entity): Boolean {
        val hurt = super.doHurtTarget(target)
        if (hurt && target is LivingEntity && random.nextFloat() < 0.5f) target.addEffect(MobEffectInstance(PazEffects.CHILLED.get(), 80, 0), this)
        return hurt
    }

    override fun finalizeSpawn(level: ServerLevelAccessor, difficulty: DifficultyInstance, spawnReason: MobSpawnType,
                               groupData: SpawnGroupData?, tag: CompoundTag?): SpawnGroupData? {
        val data = super.finalizeSpawn(level, difficulty, spawnReason, groupData, tag)
        if (spawnReason != MobSpawnType.CONVERSION) {
            if (level.random.nextFloat() < 0.06 && getItemBySlot(EquipmentSlot.HEAD).isEmpty) setItemSlot(EquipmentSlot.HEAD, ItemStack(Items.BUCKET))
            if (level.random.nextFloat() < 0.005) {
                EntityType.POLAR_BEAR.create(level.level)?.let { bear ->
                    bear.moveTo(x, y, z, yRot, 0.0f)
                    bear.finalizeSpawn(level, difficulty, MobSpawnType.JOCKEY, null, null)
                    level.addFreshEntity(bear)
                    startRiding(bear)
                }
            }
        }
        return data
    }
}

/** Upstream entity/projectile/PowderSnowChunk.kt: a thrown powder-snow block riding an invisible snowball. */
class PowderSnowChunk : ThrowableItemProjectile {
    constructor(type: EntityType<out PowderSnowChunk>, level: Level) : super(type, level)
    constructor(level: Level, mob: LivingEntity) : super(PazEntities.POWDER_SNOW_CHUNK.get(), mob, level) {
        block = createFallingBlock(level, Vec3.atCenterOf(blockPosition().above()))
    }
    private var block: FallingBlockEntity? = null

    /** upstream Utils.createFallingBlock (1.20.1's FallingBlockEntity constructor is private: go through its NBT). */
    private fun createFallingBlock(level: Level, pos: Vec3): FallingBlockEntity? {
        if (level !is ServerLevel) return null
        val falling = EntityType.FALLING_BLOCK.create(level) ?: return null
        val tag = falling.saveWithoutId(CompoundTag())
        tag.put("BlockState", NbtUtils.writeBlockState(Blocks.POWDER_SNOW.defaultBlockState()))
        tag.putInt("Time", 1)
        tag.putBoolean("DropItem", false)
        falling.load(tag)
        falling.setPos(pos)
        if (!level.gameRules.getBoolean(net.minecraft.world.level.GameRules.RULE_MOBGRIEFING)) falling.disableDrop()
        level.addFreshEntity(falling)
        return falling
    }

    override fun tick() {
        super.tick()
        val b = block
        if (tickCount <= 2 && b != null && b.vehicle == null) { b.deltaMovement = deltaMovement; b.startRiding(this, true) }
        if (tickCount % 2 == 0 && b != null) (level() as? ServerLevel)?.sendParticles(ParticleTypes.SNOWFLAKE, b.x, b.y + 0.5, b.z, 3, 0.1, 0.1, 0.1, 0.02)
        if (b != null && (b.isRemoved || !b.isAlive)) explode()
    }

    override fun getDefaultItem(): Item = Items.AIR

    override fun onHitEntity(hitResult: EntityHitResult) {
        super.onHitEntity(hitResult)
        hitResult.entity.hurt(damageSources().thrown(this, owner), 5f)
    }

    override fun onHit(hitResult: HitResult) {
        super.onHit(hitResult)
        if (!level().isClientSide) { level().broadcastEntityEvent(this, 3.toByte()); explode() }
    }

    private fun explode() {
        val level = level() as? ServerLevel ?: return
        block?.let { level.sendParticles(ParticleTypes.SNOWFLAKE, it.x, it.y, it.z, 80, 0.13, 0.13, 0.13, 0.1) }
        discard()
        // upstream: a small explosion that hurts entities but never breaks blocks
        level.explode(this, null, null, x, y, z, 1.0f, false, Level.ExplosionInteraction.NONE)
        level.playSound(null, x, y, z, SoundEvents.SNOW_BREAK, soundSource, 1f, 0.8f)
    }
}
