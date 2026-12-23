package joshxviii.plantz.entity.zombie

import joshxviii.plantz.PazEntities
import joshxviii.plantz.ai.goal.NavigateToTargetGoal
import joshxviii.plantz.entity.ZombieEquipment
import joshxviii.plantz.item.PazItems
import net.minecraft.core.BlockPos
import net.minecraft.core.Direction
import net.minecraft.core.particles.ParticleTypes
import net.minecraft.nbt.CompoundTag
import net.minecraft.nbt.ListTag
import net.minecraft.nbt.NbtUtils
import net.minecraft.network.syncher.EntityDataAccessor
import net.minecraft.network.syncher.EntityDataSerializers
import net.minecraft.network.syncher.SynchedEntityData
import net.minecraft.server.level.ServerLevel
import net.minecraft.sounds.SoundEvents
import net.minecraft.util.Mth
import net.minecraft.world.DifficultyInstance
import net.minecraft.world.damagesource.DamageSource
import net.minecraft.world.entity.*
import net.minecraft.world.entity.ai.attributes.Attributes
import net.minecraft.world.entity.ai.goal.Goal
import net.minecraft.world.item.ItemStack
import net.minecraft.world.level.Level
import net.minecraft.world.level.ServerLevelAccessor
import net.minecraft.world.phys.Vec3
import java.util.EnumSet
import java.util.UUID
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/**
 * Port of upstream entity/zombie/BaronVonBats.kt: keeps his distance, zaps with his staff, calls vampire Browncoats, blinks
 * away when you get close, and turns into a swarm of bats that share his health (he rides the one with the hat, invisible).
 */
class BaronVonBats(type: EntityType<out BaronVonBats>, level: Level) : PazZombie(type, level) {
    override fun canReplaceCurrentItem(new: net.minecraft.world.item.ItemStack, current: net.minecraft.world.item.ItemStack): Boolean =
        joshxviii.plantz.entity.preferredWeapon(PREFERRED_WEAPONS, new, current) ?: super.canReplaceCurrentItem(new, current)
    companion object {
        val PREFERRED_WEAPONS: net.minecraft.tags.TagKey<net.minecraft.world.item.Item> = net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.ITEM, joshxviii.plantz.pazResource("baron_preferred_weapons"))
        val BAT_TRANSFORMATION: EntityDataAccessor<Boolean> = SynchedEntityData.defineId(BaronVonBats::class.java, EntityDataSerializers.BOOLEAN)
        val SUMMON_TIME_ID = SynchedEntityData.defineId(BaronVonBats::class.java, EntityDataSerializers.INT)
        val TELEPORT_TIME_ID = SynchedEntityData.defineId(BaronVonBats::class.java, EntityDataSerializers.INT)
        private val BEAM_TIME_ID = SynchedEntityData.defineId(BaronVonBats::class.java, EntityDataSerializers.INT)
        private val BEAM_COOLDOWN_ID = SynchedEntityData.defineId(BaronVonBats::class.java, EntityDataSerializers.INT)
        private val TRANSFORM_DELAY_ID = SynchedEntityData.defineId(BaronVonBats::class.java, EntityDataSerializers.INT)
        private const val TELEPORT_COOLDOWN = 190
        private const val ESCAPE_TRIGGER_DISTANCE = 10.0
        private const val MIN_TELEPORT_DISTANCE = 16.0
        private const val MAX_TELEPORT_DISTANCE = 24.0
        private const val TELEPORT_COOLDOWN_VARIANCE = 100
        private const val TRANSFORMATION_DURATION = 200
        private const val TRANSFORMATION_COOLDOWN_MIN = 600
        private const val TRANSFORMATION_COOLDOWN_MAX = 1000
        private const val BEAM_DURATION = 20
        private const val BEAM_COOLDOWN = 220
        private const val BEAM_RANGE = 14.0
        const val TELEPORT_DURATION = 40
    }
    init { xpReward = 100 }
    val teleportAnimation = AnimationState()
    val transformAnimation = AnimationState()
    var summoningTime: Int
        get() = entityData.get(SUMMON_TIME_ID)
        set(value) = entityData.set(SUMMON_TIME_ID, value)
    var teleportTime: Int
        get() = entityData.get(TELEPORT_TIME_ID)
        set(value) = entityData.set(TELEPORT_TIME_ID, value)
    private var beamAttackTime: Int
        get() = entityData.get(BEAM_TIME_ID)
        set(value) = entityData.set(BEAM_TIME_ID, value)
    private var beamCooldown: Int
        get() = entityData.get(BEAM_COOLDOWN_ID)
        set(value) = entityData.set(BEAM_COOLDOWN_ID, value)
    private var transformDelay: Int
        get() = entityData.get(TRANSFORM_DELAY_ID)
        set(value) = entityData.set(TRANSFORM_DELAY_ID, value)
    var isTransformed: Boolean
        get() = entityData.get(BAT_TRANSFORMATION)
        set(value) { entityData.set(BAT_TRANSFORMATION, value); updateBehavior() }
    private val trackedBatIds = mutableSetOf<UUID>()
    private val trackedVampireIds = mutableSetOf<UUID>()
    private var teleportCooldown = TELEPORT_COOLDOWN
    private var transformationCooldown = TRANSFORMATION_COOLDOWN_MIN
    private var transformationTime = 0
    private var pendingTeleportDestination: Vec3? = null

    override fun isImmobile(): Boolean = isTransformed || transformDelay > 0 || teleportTime > 0 || super.isImmobile()
    override fun isPickable(): Boolean = !isTransformed && super.isPickable()
    override fun isPushable(): Boolean = !isTransformed && super.isPushable()
    override val holdsStill: Boolean get() = summoningTime > 0 || transformDelay > 0 || teleportTime > 0
    override fun keepsNoGravity(): Boolean = isTransformed

    override fun defineSynchedData() {
        super.defineSynchedData()
        entityData.define(BAT_TRANSFORMATION, false)
        entityData.define(SUMMON_TIME_ID, 0)
        entityData.define(TELEPORT_TIME_ID, 0)
        entityData.define(BEAM_TIME_ID, 0)
        entityData.define(BEAM_COOLDOWN_ID, BEAM_COOLDOWN)
        entityData.define(TRANSFORM_DELAY_ID, 0)
    }
    private fun ids(set: Set<UUID>) = ListTag().also { l -> set.forEach { l.add(NbtUtils.createUUID(it)) } }
    override fun addAdditionalSaveData(tag: CompoundTag) {
        super.addAdditionalSaveData(tag)
        tag.put("tracked_bats", ids(trackedBatIds)); tag.put("tracked_vampire_browncoats", ids(trackedVampireIds))
        tag.putInt("teleport_cooldown", teleportCooldown); tag.putInt("beam_cooldown", beamCooldown)
        tag.putInt("transformation_cooldown", transformationCooldown); tag.putInt("transformation_time", transformationTime)
        tag.putInt("transform_delay", transformDelay); tag.putBoolean("is_transformed", isTransformed)
    }
    override fun readAdditionalSaveData(tag: CompoundTag) {
        super.readAdditionalSaveData(tag)
        fun int(key: String, default: Int) = if (tag.contains(key)) tag.getInt(key) else default
        trackedBatIds.clear(); tag.getList("tracked_bats", 11).forEach { trackedBatIds.add(NbtUtils.loadUUID(it)) }
        trackedVampireIds.clear(); tag.getList("tracked_vampire_browncoats", 11).forEach { trackedVampireIds.add(NbtUtils.loadUUID(it)) }
        teleportCooldown = int("teleport_cooldown", TELEPORT_COOLDOWN)
        beamCooldown = int("beam_cooldown", BEAM_COOLDOWN)
        beamAttackTime = 0
        transformationCooldown = int("transformation_cooldown", TRANSFORMATION_COOLDOWN_MIN)
        transformationTime = int("transformation_time", 0)
        transformDelay = int("transform_delay", 0)
        isTransformed = tag.getBoolean("is_transformed")
    }

    override fun registerGoals() {
        super.registerGoals()
        goalSelector.addGoal(3, NavigateToTargetGoal(this, speedModifier = 1.5, keepAwayDistance = 7.0, alwaysFaceTarget = true))
        goalSelector.addGoal(1, SummonMinionsGoal(this, { PazEntities.BROWN_COAT.get() }, TrackedVampires(),
            isSummoning = { summoningTime > 0 }, beginSummoning = { summoningTime = 1 },
            configureMinion = {
                if (it is BrownCoat) {
                    it.variant = BrownCoatVariant.VAMPIRE
                    if (it.getItemBySlot(EquipmentSlot.CHEST).isEmpty && random.nextFloat() < 0.2f) {
                        it.setItemSlot(EquipmentSlot.CHEST, ZombieEquipment.COFFIN())
                        it.setDropChance(EquipmentSlot.CHEST, 0f)
                    }
                }
            },
            canSummon = { teleportTime <= 0 && transformDelay <= 0 && beamAttackTime <= 0 && !isTransformed }))
        goalSelector.addGoal(1, TeleportAwayFromTargetGoal())
        goalSelector.addGoal(2, StaffBeamAttackGoal())
    }
    /** registerGoals runs before this class's own fields exist, so the goal gets a view that looks the set up later. */
    private inner class TrackedVampires : AbstractMutableSet<UUID>() {
        override val size: Int get() = trackedVampireIds.size
        override fun add(element: UUID): Boolean = trackedVampireIds.add(element)
        override fun iterator(): MutableIterator<UUID> = trackedVampireIds.iterator()
    }
    override fun addBehaviourGoals() = addBehaviourGoalsNoMelee()
    override fun handleAttributes(difficulty: Float) {}

    private fun updateBehavior() {
        isInvisible = isTransformed
        isNoGravity = isTransformed
        isSilent = isTransformed
    }

    override fun hurt(source: DamageSource, amount: Float): Boolean = !isTransformed && super.hurt(source, amount)
    fun hurtAsBaronBat(source: DamageSource, amount: Float): Boolean = super.hurt(source, amount)

    override fun tick() {
        super.tick()
        updateBehavior()
        (level() as? ServerLevel)?.let { level ->
            if (isTransformed) {
                transformationTime--
                val anyLivingBats = trackedBatIds.any { (level.getEntity(it) as? Zombat)?.isAlive == true }
                if (transformationTime <= 0 || !anyLivingBats || !isAlive) returnToBaron(level)
            } else if (transformDelay > 0) {
                transformDelay--
                if (transformDelay == 0) transformIntoBats(level)
            } else {
                if (transformationCooldown > 0) transformationCooldown--
                if (beamCooldown > 0) beamCooldown--
                if (transformationCooldown <= 0 && target?.isAlive == true && teleportTime <= 0 && summoningTime <= 0 && beamAttackTime <= 0) {
                    navigation.stop()
                    transformDelay = 15
                }
            }
        }
        if (transformDelay > 0) transformAnimation.startIfStopped(tickCount) else transformAnimation.stop()
        if (summoningTime > 0) {
            actionAnimation.startIfStopped(tickCount)
            if (summoningTime++ >= 42) { actionAnimation.stop(); summoningTime = 0 }
        } else actionAnimation.stop()
        if (teleportCooldown > 0) teleportCooldown--
        if (teleportTime > 0) {
            teleportAnimation.startIfStopped(tickCount)
            if (teleportTime == TELEPORT_DURATION / 2) {
                teleportAnimation.start(tickCount)
                (level() as? ServerLevel)?.let { completeTeleport(it) }
            }
            if (teleportTime > 0 && teleportTime++ >= TELEPORT_DURATION) {
                teleportAnimation.stop()
                pendingTeleportDestination = null
                teleportTime = 0
            }
        } else teleportAnimation.stop()
    }

    private inner class StaffBeamAttackGoal : Goal() {
        init { flags = EnumSet.of(Flag.MOVE, Flag.LOOK) }
        private fun reachable() = target?.let { it.isAlive && distanceToSqr(it) <= BEAM_RANGE * BEAM_RANGE } == true
        override fun canUse(): Boolean = beamCooldown <= 0 && beamAttackTime <= 0 && !isTransformed && transformDelay <= 0 && teleportTime <= 0 && summoningTime <= 0 && reachable()
        override fun canContinueToUse(): Boolean = beamAttackTime > 0 && !isTransformed && reachable()
        override fun requiresUpdateEveryTick(): Boolean = true
        override fun start() { navigation.stop(); beamAttackTime = BEAM_DURATION; beamCooldown = BEAM_COOLDOWN }
        override fun tick() {
            lookControl.setLookAt(target ?: return, 4.0f, 30.0f)
            startUsingItem(usedItemHand)
            beamAttackTime--
        }
        override fun stop() { beamAttackTime = 0; stopUsingItem() }
    }

    private fun transformIntoBats(level: ServerLevel) {
        val target = target?.takeIf { it.isAlive } ?: run { transformationCooldown = 20; return }
        val bats = mutableListOf<Zombat>()
        repeat(random.nextInt(6, 8)) {
            val angle = random.nextDouble() * Math.PI * 2.0
            val bat = PazEntities.ZOMBAT.get().create(level) ?: return@repeat
            bat.moveTo(x + cos(angle) * 1.5, y + 0.5, z + sin(angle) * 1.5, random.nextFloat() * 360.0f, 0.0f)
            bat.finalizeSpawn(level, level.getCurrentDifficultyAt(blockPosition()), MobSpawnType.MOB_SUMMONED, joshxviii.plantz.raid.PazZombieGroupData(isFromRaid, isCountedTowardRaidHealth = false, ignoreFlag = true), null)
            bat.baronId = uuid
            bat.target = target
            bat.setPersistenceRequired()
            if (level.addFreshEntity(bat)) {
                if (bats.isEmpty()) { bat.isBaronBat = true; bat.customName = customName; startRiding(bat, true) }
                bats.add(bat)
            }
        }
        if (bats.isEmpty()) { transformationCooldown = 20; return }
        trackedBatIds.clear()
        bats.forEach { bat ->
            bat.getAttribute(Attributes.MAX_HEALTH)?.baseValue = (maxHealth / bats.size).toDouble()
            bat.getAttribute(Attributes.ATTACK_DAMAGE)?.baseValue = 2.0
            bat.health = (health / bats.size).coerceAtMost(bat.maxHealth)
            trackedBatIds.add(bat.uuid)
        }
        transformationTime = TRANSFORMATION_DURATION
        transformationCooldown = random.nextInt(TRANSFORMATION_COOLDOWN_MIN, TRANSFORMATION_COOLDOWN_MAX + 1)
        navigation.stop()
        isTransformed = true
        poof(level, 1.2f)
    }

    private fun returnToBaron(level: ServerLevel) {
        noPhysics = false
        stopRiding()
        trackedBatIds.forEach { (level.getEntity(it) as? Zombat)?.discard() }
        trackedBatIds.clear()
        transformationTime = 0
        isTransformed = false
        poof(level, 0.8f)
    }
    private fun poof(level: ServerLevel, pitch: Float) {
        level.sendParticles(ParticleTypes.LARGE_SMOKE, x, y + 1.0, z, 18, 0.5, 0.5, 0.5, 0.04)
        level.playSound(null, x, y, z, SoundEvents.ENDERMAN_TELEPORT, soundSource, 1.0f, pitch) // he is silent himself while he is bats
    }

    private fun completeTeleport(level: ServerLevel) {
        val to = pendingTeleportDestination ?: run { teleportTime = 0; return }
        pendingTeleportDestination = null
        val from = position()
        teleportTo(to.x, to.y, to.z)
        for (p in listOf(from, to)) {
            level.sendParticles(ParticleTypes.PORTAL, p.x, p.y + 1.0, p.z, 24, 0.4, 0.8, 0.4, 0.1)
            level.playSound(null, p.x, p.y, p.z, SoundEvents.ENDERMAN_TELEPORT, soundSource, 1.0f, 1.0f)
        }
    }

    override fun finalizeSpawn(level: ServerLevelAccessor, difficulty: DifficultyInstance, spawnReason: MobSpawnType,
                               groupData: SpawnGroupData?, tag: CompoundTag?): SpawnGroupData? {
        val data = super.finalizeSpawn(level, difficulty, spawnReason, groupData, tag)
        setItemSlot(EquipmentSlot.MAINHAND, ItemStack(PazItems.BARON_STAFF.get()))
        setDropChance(EquipmentSlot.MAINHAND, 0.0f)
        return data
    }

    private inner class TeleportAwayFromTargetGoal : Goal() {
        private var destination: Vec3? = null
        init { flags = EnumSet.of(Flag.MOVE) }
        override fun canUse(): Boolean {
            if (teleportCooldown > 0 || teleportTime > 0 || summoningTime > 0 || transformDelay > 0 || beamAttackTime > 0 || isTransformed || !isAggressive) return false
            val target = target?.takeIf { it.isAlive } ?: return false
            if (distanceToSqr(target) > ESCAPE_TRIGGER_DISTANCE * ESCAPE_TRIGGER_DISTANCE) return false
            destination = findDestination(target)
            if (destination == null) teleportCooldown = random.nextInt(20, 40)
            return destination != null
        }
        override fun canContinueToUse(): Boolean = teleportTime > 0
        override fun start() {
            navigation.stop()
            pendingTeleportDestination = destination ?: return
            teleportCooldown = TELEPORT_COOLDOWN + random.nextInt(TELEPORT_COOLDOWN_VARIANCE)
            teleportTime = 1
        }
        override fun stop() { destination = null }

        private fun findDestination(target: LivingEntity): Vec3? {
            val level = level() as? ServerLevel ?: return null
            val awayX = x - target.x; val awayZ = z - target.z
            val baseAngle = if (awayX * awayX + awayZ * awayZ < 1.0E-6) random.nextDouble() * Math.PI * 2.0 else atan2(awayZ, awayX)
            repeat(16) {
                val angle = baseAngle + (random.nextDouble() - 0.5) * (Math.PI / 2.0)
                val distance = MIN_TELEPORT_DISTANCE + random.nextDouble() * (MAX_TELEPORT_DISTANCE - MIN_TELEPORT_DISTANCE)
                val dx = target.x + cos(angle) * distance; val dz = target.z + sin(angle) * distance
                for (offset in 3 downTo -4) {
                    val feet = BlockPos(Mth.floor(dx), Mth.floor(y) + offset, Mth.floor(dz))
                    if (!level.isLoaded(feet)) continue
                    if (!level.getBlockState(feet.below()).isFaceSturdy(level, feet.below(), Direction.UP)) continue
                    if (!level.getBlockState(feet).getCollisionShape(level, feet).isEmpty) continue
                    if (!level.getBlockState(feet.above()).getCollisionShape(level, feet.above()).isEmpty) continue
                    val candidate = Vec3(dx, feet.y.toDouble(), dz)
                    if (level.noCollision(this@BaronVonBats, boundingBox.move(candidate.subtract(position())))) return candidate
                }
            }
            return null
        }
    }
}
