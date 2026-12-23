package joshxviii.plantz.entity

import joshxviii.plantz.PazEntities
import joshxviii.plantz.PazSounds
import joshxviii.plantz.entity.plant.Plant
import joshxviii.plantz.forge.PlantzForge
import net.minecraft.nbt.CompoundTag
import net.minecraft.network.syncher.EntityDataAccessor
import net.minecraft.network.syncher.EntityDataSerializers
import net.minecraft.network.syncher.SynchedEntityData
import net.minecraft.server.level.ServerLevel
import net.minecraft.sounds.SoundEvents
import net.minecraft.sounds.SoundSource
import net.minecraft.world.damagesource.DamageSource
import net.minecraft.world.entity.*
import net.minecraft.world.entity.player.Player
import net.minecraft.world.item.ItemStack
import net.minecraft.world.level.Level
import net.minecraft.world.level.entity.EntityTypeTest
import net.minecraft.world.phys.AABB
import net.minecraft.world.phys.Vec3
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Upstream entity/Sun.kt on 1.20.1: floats up, bounces, homes in on nearby players (who get Sun items) and hurt plants
 * (healed), merges with nearby suns, blinks out when expiring. Solar Batteries draw it in too.
 */
class Sun(type: EntityType<out Sun>, level: Level) : Entity(type, level) {
    private var age = 0
    private var followingEntity: LivingEntity? = null
    private var batteryPos: Vec3? = null

    companion object {
        val DATA_VALUE: EntityDataAccessor<Int> = SynchedEntityData.defineId(Sun::class.java, EntityDataSerializers.INT)
        val DATA_EXPIRING: EntityDataAccessor<Boolean> = SynchedEntityData.defineId(Sun::class.java, EntityDataSerializers.BOOLEAN)
        private const val EXPIRING_TICKS = 40
        private const val TARGET_SCAN_PERIOD = 20
        private const val MAX_FOLLOW_DIST = 8.0
        private const val MERGE_DISTANCE = 0.6
        private const val MAX_VALUE = 64
        private const val MAX_AWARD_VALUE = 3
        private const val DEFAULT_LIFETIME = 750
        private const val GRAVITY = 0.015

        @JvmStatic fun scaleForValue(value: Int): Float = 1.2f - (8.0f / (value.coerceAtLeast(1) + 8f))

        fun award(level: ServerLevel, pos: Vec3, amount: Int) = awardWithDirection(level, pos, Vec3(0.0, 1.0, 0.0), amount)

        fun awardWithDirection(level: ServerLevel, pos: Vec3, roughDirection: Vec3, amount: Int) {
            var remaining = amount
            while (remaining > 0) {
                val chunk = remaining.coerceAtMost(MAX_AWARD_VALUE)
                remaining -= chunk
                level.addFreshEntity(Sun(level, pos, roughDirection, chunk))
            }
        }
    }

    var value: Int
        get() = entityData.get(DATA_VALUE)
        private set(value) {
            entityData.set(DATA_VALUE, value)
            if (value <= 0) discard()
        }

    val isExpiring: Boolean get() = entityData.get(DATA_EXPIRING)

    constructor(level: Level, pos: Vec3, roughly: Vec3, value: Int) : this(PazEntities.SUN.get(), level) {
        this.value = value
        setPos(pos)
        if (!level.isClientSide) {
            var randomMovement = Vec3((random.nextDouble() * 0.2 - 0.1) * 2.0, random.nextDouble() * 0.2 * 2.0, (random.nextDouble() * 0.2 - 0.1) * 2.0)
            if (roughly.lengthSqr() > 0.0 && roughly.dot(randomMovement) < 0.0) randomMovement = randomMovement.scale(-1.0)
            setPos(pos.add(roughly.normalize().scale(boundingBox.size * MERGE_DISTANCE)))
            deltaMovement = randomMovement
        }
    }

    override fun getDimensions(pose: Pose): EntityDimensions {
        val size = (scaleForValue(value) * 0.8f).coerceAtLeast(0.25f)
        return EntityDimensions.fixed(size, size)
    }

    override fun onSyncedDataUpdated(accessor: EntityDataAccessor<*>) {
        super.onSyncedDataUpdated(accessor)
        if (accessor == DATA_VALUE) refreshDimensions()
    }

    override fun defineSynchedData() {
        entityData.define(DATA_VALUE, 0)
        entityData.define(DATA_EXPIRING, false)
    }

    override fun tick() {
        super.tick()
        if (level().isClientSide) return

        val colliding = !level().noCollision(boundingBox)
        if (!colliding && !isNoGravity) deltaMovement = deltaMovement.add(0.0, -GRAVITY, 0.0)
        if (isInWater) deltaMovement = Vec3(deltaMovement.x * 0.9, (deltaMovement.y + 0.02).coerceAtMost(0.1), deltaMovement.z * 0.9)

        if (tickCount % TARGET_SCAN_PERIOD == 0) {
            batteryPos = getNearestBattery()
            followingEntity = getNearestEntity(MAX_FOLLOW_DIST)
            scanForMerges()
        }
        moveTowardsClosestTarget()
        if (isRemoved) return

        if (followingEntity == null && colliding) {
            if (!level().noCollision(boundingBox.move(deltaMovement))) moveTowardsClosestSpace(x, y + (bbHeight * 0.5), z)
        }

        val fallSpeed = deltaMovement.y
        move(MoverType.SELF, deltaMovement)
        var friction = 0.97f
        if (onGround()) friction = level().getBlockState(blockPosBelowThatAffectsMyMovement).block.friction * 0.97f
        deltaMovement = deltaMovement.scale(friction.toDouble())
        // floaty bounce
        if (verticalCollisionBelow && fallSpeed < -GRAVITY) deltaMovement = Vec3(deltaMovement.x, -fallSpeed * 0.8, deltaMovement.z)

        val expiring = DEFAULT_LIFETIME - age <= EXPIRING_TICKS
        if (expiring != isExpiring) entityData.set(DATA_EXPIRING, expiring)
        if (age++ >= DEFAULT_LIFETIME) discard()
    }

    private fun moveTowardsClosestTarget() {
        val battery = batteryPos
        val entity = followingEntity?.takeIf { it.isAlive }
        val toBattery = battery != null && (entity == null || battery.distanceToSqr(position()) < entity.distanceToSqr(position()))
        val targetPos = if (toBattery) battery!! else entity?.position() ?: return
        val delta = targetPos.subtract(position())
        val distance = delta.length()
        if (distance > MAX_FOLLOW_DIST) return
        val power = 1.0 - distance / MAX_FOLLOW_DIST
        deltaMovement = deltaMovement.add(delta.normalize().multiply(1.0, 1.5, 1.0).scale(power * power * 0.1))
        if (toBattery) { if (distanceToSqr(battery!!) < 0.5) touchedBattery(battery) }
        else if (boundingBox.inflate(0.1).intersects(entity!!.boundingBox)) touchedEntity(entity)
    }

    private fun touchedBattery(at: Vec3) {
        val battery = level().getBlockEntity(net.minecraft.core.BlockPos.containing(at)) as? joshxviii.plantz.block.SunBatteryBlockEntity ?: return
        if (battery.isFull()) return
        battery.addSun(1)
        value--
    }

    private fun getNearestBattery(): Vec3? {
        val level = level() as? ServerLevel ?: return null
        val origin = blockPosition()
        return level.poiManager.findAll({ it.value() === joshxviii.plantz.item.PazItems.SUN_BATTERY_POI.get() },
            { (level.getBlockEntity(it) as? joshxviii.plantz.block.SunBatteryBlockEntity)?.isFull() == false }, origin, MAX_FOLLOW_DIST.toInt(),
            net.minecraft.world.entity.ai.village.poi.PoiManager.Occupancy.ANY).min(compareBy { it.distSqr(origin) }).orElse(null)?.let { Vec3.atCenterOf(it) }
    }

    private fun touchedEntity(entity: LivingEntity) {
        if (level() !is ServerLevel) return
        var collected = 0
        while (value > 0) {
            val success = when (entity) {
                is Player -> tryToGiveSun(entity)
                is Plant -> entity.sunHeal()
                else -> false
            }
            if (!success) break
            collected++
            value--
        }
        if (collected > 0) playPickupSound()
    }

    fun tryToGiveSun(entity: Player): Boolean = joshxviii.plantz.item.SunStorage.tryAdd(entity) ||
        (!entity.abilities.instabuild && entity.inventory.add(ItemStack(joshxviii.plantz.item.PazItems.SUN.get()))) || entity.isCreative

    private fun hasSpaceForSun(p: Player): Boolean =
        joshxviii.plantz.item.SunStorage.hasRoom(p) || p.isCreative || p.inventory.getFreeSlot() >= 0 || p.inventory.items.any { it.`is`(joshxviii.plantz.item.PazItems.SUN.get()) && it.count < it.maxStackSize }

    fun getNearestEntity(range: Double = 3.5): LivingEntity? {
        val rangeSq = range * range
        return level().getEntitiesOfClass(LivingEntity::class.java, boundingBox.inflate(range)) {
            (it is Player && !it.isSpectator && hasSpaceForSun(it)) || (it is Plant && it.health != it.maxHealth)
        }.filter { it.distanceToSqr(x, y, z) < rangeSq }.minByOrNull { it.distanceToSqr(x, y, z) }
    }

    private fun playPickupSound() {
        val pitch = ((random.nextFloat() - random.nextFloat()) * 0.7f + 1.0f) * 2.0f
        playSound(PazSounds.SUN_PICKUP, 0.1f, pitch)
        playSound(SoundEvents.ITEM_PICKUP, 0.2f, pitch)
    }

    private fun canAbsorb(amount: Int): Boolean = !isRemoved && value + amount <= MAX_VALUE

    private fun scanForMerges() {
        if (age < 5) return
        for (other in level().getEntities(EntityTypeTest.forClass(Sun::class.java), boundingBox.inflate(MERGE_DISTANCE)) { it !== this && id > it.id }) {
            if (!canAbsorb(other.value)) continue
            value += other.value
            age = min(age, other.age)
            other.discard()
        }
    }

    override fun doWaterSplashEffect() {}
    override fun getMovementEmission(): MovementEmission = MovementEmission.NONE
    override fun isPickable(): Boolean = false
    override fun isAttackable(): Boolean = false
    override fun hurt(source: DamageSource, damage: Float): Boolean = false
    override fun getSoundSource(): SoundSource = SoundSource.AMBIENT

    override fun addAdditionalSaveData(tag: CompoundTag) {
        tag.putShort("Age", age.toShort())
        tag.putInt("Value", value)
    }

    override fun readAdditionalSaveData(tag: CompoundTag) {
        age = tag.getShort("Age").toInt()
        value = tag.getInt("Value")
    }
}
