package joshxviii.plantz.entity.projectile

import joshxviii.plantz.PazDamageTypes
import joshxviii.plantz.entity.plant.Plant
import joshxviii.plantz.extractRootOwner
import joshxviii.plantz.hasSameRootOwner
import joshxviii.plantz.isHypnotized
import net.minecraft.core.BlockPos
import net.minecraft.core.particles.ParticleOptions
import net.minecraft.core.particles.ParticleTypes
import net.minecraft.nbt.CompoundTag
import net.minecraft.network.syncher.EntityDataAccessor
import net.minecraft.network.syncher.EntityDataSerializers
import net.minecraft.network.syncher.SynchedEntityData
import net.minecraft.resources.ResourceKey
import net.minecraft.server.level.ServerLevel
import net.minecraft.sounds.SoundEvent
import net.minecraft.sounds.SoundEvents
import net.minecraft.world.damagesource.DamageType
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.EntityType
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.entity.ai.attributes.Attributes
import net.minecraft.world.entity.monster.Enemy
import net.minecraft.world.entity.player.Player
import net.minecraft.world.entity.projectile.Projectile
import net.minecraft.world.entity.projectile.ProjectileUtil
import net.minecraft.world.level.ClipContext
import net.minecraft.world.level.Level
import net.minecraft.world.phys.*
import kotlin.math.sign

/**
 * Port of upstream entity/projectile/PazProjectile.kt to 1.20.1. Same flight model: fixed gravity, no air drag (so the
 * aim maths in ProjectileAttackGoal is exact), water drag, stick-in-ground timer, piercing, owner-aware hit rules.
 */
abstract class PazProjectile(
    type: EntityType<out PazProjectile>,
    level: Level,
    val entityOwner: LivingEntity? = null,
    val spawnOffset: Vec2 = Vec2.ZERO,
    val damageType: ResourceKey<DamageType> = PazDamageTypes.PLANT,
    var damage: Float = entityOwner?.attributes?.getValue(Attributes.ATTACK_DAMAGE)?.toFloat() ?: 1.0f,
    var knockback: Double = entityOwner?.attributes?.getValue(Attributes.ATTACK_KNOCKBACK) ?: 0.0,
) : Projectile(type, level) {

    protected var inGroundTime: Int = 0
    private val piercingIgnoreEntityIds = mutableSetOf<Int>()

    companion object {
        val IGNORE_PAZ_PROJECTILES: net.minecraft.tags.TagKey<EntityType<*>> =
            net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.ENTITY_TYPE, joshxviii.plantz.pazResource("ignore_paz_projectiles"))
        val PIERCE_LEVEL: EntityDataAccessor<Byte> = SynchedEntityData.defineId(PazProjectile::class.java, EntityDataSerializers.BYTE)
        val IN_GROUND: EntityDataAccessor<Boolean> = SynchedEntityData.defineId(PazProjectile::class.java, EntityDataSerializers.BOOLEAN)
        val SCALE: EntityDataAccessor<Float> = SynchedEntityData.defineId(PazProjectile::class.java, EntityDataSerializers.FLOAT)

        /** 26.x Entity.getGravity(); 1.20.1 has no per-entity gravity, so PazProjectile carries its own. */
        fun gravityOf(e: Entity): Double = when (e) {
            is PazProjectile -> e.getDefaultGravity()
            is net.minecraft.world.entity.projectile.FireworkRocketEntity -> 0.0 // aimed rockets fly straight
            is net.minecraft.world.entity.projectile.ThrowableProjectile -> 0.03
            else -> 0.05
        }
    }

    var scale: Float
        get() = this.entityData.get(SCALE)
        set(value) { this.entityData.set(SCALE, value) }

    init {
        if (entityOwner != null) {
            owner = entityOwner
            val direction = net.minecraft.world.phys.Vec3.directionFromRotation(entityOwner.xRot, entityOwner.yHeadRot) // 26.x headLookAngle
            setPos(
                entityOwner.x + direction.x * spawnOffset.x,
                entityOwner.y + entityOwner.eyeHeight + spawnOffset.y,
                entityOwner.z + direction.z * spawnOffset.x
            )
            setRot(entityOwner.yRot, entityOwner.xRot)
            if ((entityOwner as? joshxviii.plantz.entity.zombie.PazZombie)?.isBossified == true) scale = joshxviii.plantz.entity.zombie.PazZombie.BOSS_SCALE // 26.x SCALE attribute
        }
    }

    override fun tick() {
        val level = level()
        val blockPos: BlockPos = this.blockPosition()
        val blockState = level.getBlockState(blockPos)
        if (!blockState.isAir) {
            val shape = blockState.getCollisionShape(level, blockPos)
            if (!shape.isEmpty) {
                val position = this.position()
                for (aabb in shape.toAabbs()) {
                    if (aabb.move(blockPos).contains(position)) {
                        this.deltaMovement = Vec3.ZERO
                        this.setInGround(true)
                        break
                    }
                }
            }
        }

        if (tickCount > lifeTime()) discard()

        if (isInGround()) {
            inGroundTime++
            if (inGroundTime > stickInGroundTime()) discard()
            super.tick()
            return
        }
        inGroundTime = 0
        this.updateRotation()

        val movement = deltaMovement
        val from = this.position()
        if (!this.noPhysics) {
            val blockHit = level.clip(ClipContext(from, from.add(movement), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this))
            stepMoveAndHit(blockHit)
        } else {
            this.setPos(from.add(movement))
        }

        applyInertia()
        if (!isNoGravity) deltaMovement = deltaMovement.add(0.0, -getDefaultGravity(), 0.0)
        super.tick()
    }

    private fun stepMoveAndHit(blockHit: BlockHitResult) {
        val pierceLevel = getPierceLevel().toInt()
        while (this.isAlive) {
            val start = this.position()
            val end = blockHit.location
            val entityHit = ProjectileUtil.getEntityHitResult(level(), this, start, end,
                this.boundingBox.expandTowards(this.deltaMovement).inflate(1.0)) { canHitEntity(it) }
            // 1.20.1 EntityHitResult.location is the target's own position (26.x: the point where the box was hit). Splash damage
            // divides by the distance to the target, so using it as is means a distance of 0 = infinite damage.
            this.setPos(entityHit?.let { hit ->
                val box = hit.entity.boundingBox.inflate(0.3)
                if (box.contains(start)) start else box.clip(start, end).orElse(start)
            } ?: blockHit.location)
            if (entityHit == null) {
                if (this.isAlive && blockHit.type != HitResult.Type.MISS) {
                    onHit(blockHit)
                    this.hasImpulse = true
                }
                break
            }
            if (joshxviii.plantz.forge.PazGear.deflects(entityHit.entity, this)) break
            onHit(entityHit)
            this.hasImpulse = true
            if (pierceLevel > 0 && isAlive && !noPhysics) continue
            break
        }
    }

    override fun onHitEntity(hitResult: EntityHitResult) {
        super.onHitEntity(hitResult)
        val target = hitResult.entity
        if (level() !is ServerLevel) return
        val owner = owner as? LivingEntity
        owner?.setLastHurtMob(target)
        val source = PazDamageTypes.source(level(), damageType, this, creditFor(owner))
        if (target.hurt(source, damage)) {
            if (target is LivingEntity) {
                val dir = Vec3(deltaMovement.x, 0.0, deltaMovement.z).normalize()
                if (knockback > 0.0) target.knockback(knockback, -dir.x, -dir.z)
                playSound(getHitSound(), 0.3f, 1.8f)
                afterHitEntityEffect(target)
            }
        }
        if (getPierceLevel() > 0) {
            if (piercingIgnoreEntityIds.size >= getPierceLevel() + 1) { discard(); return }
            piercingIgnoreEntityIds.add(target.id)
        } else discard()
    }

    override fun onHitBlock(hitResult: BlockHitResult) {
        super.onHitBlock(hitResult)
        val movement = this.deltaMovement
        val offset = Vec3(sign(movement.x), sign(movement.y), sign(movement.z)).scale(0.05)
        this.setPos(this.position().subtract(offset))
        this.deltaMovement = Vec3.ZERO
        if (!isInGround()) {
            setPierceLevel(0)
            playSound(getHitSound(), 0.3f, 1.8f)
            afterHitBlockEffect(hitResult.blockPos)
            setInGround(true)
        }
    }

    /** upstream getOwner: kills count for the player only when the config says so */
    private fun creditFor(owner: Entity?): Entity? =
        if (owner is Plant && joshxviii.plantz.PazConfig.PLAYER_CREDIT_FOR_PLANT_KILLS) extractRootOwner(owner) ?: owner else owner

    open fun afterHitEntityEffect(target: LivingEntity) { if (isOnFire) target.setSecondsOnFire(2) }
    open fun afterHitBlockEffect(target: BlockPos) {}
    open fun getDefaultGravity(): Double = 0.03

    override fun defineSynchedData() {
        entityData.define(IN_GROUND, false)
        entityData.define(PIERCE_LEVEL, 0.toByte())
        entityData.define(SCALE, 1.0f)
    }

    fun setInGround(inGround: Boolean) = this.entityData.set(IN_GROUND, inGround)
    fun isInGround(): Boolean = this.entityData.get(IN_GROUND)
    private fun setPierceLevel(level: Byte) = this.entityData.set(PIERCE_LEVEL, level)
    open fun getPierceLevel(): Byte = this.entityData.get(PIERCE_LEVEL)

    open fun getHitSound(): SoundEvent = SoundEvents.HONEY_BLOCK_BREAK
    open fun stickInGroundTime(): Int = 0
    open fun lifeTime(): Int = 2400
    open fun ignoreWaterDrag(): Boolean = false

    private fun applyInertia() {
        val m = this.deltaMovement
        val p = this.position()
        val inertia = if (this.isInWater) {
            repeat(3) { level().addParticle(ParticleTypes.BUBBLE, p.x - m.x * 0.25, p.y - m.y * 0.25, p.z - m.z * 0.25, m.x, m.y, m.z) }
            if (ignoreWaterDrag()) 1.0 else 0.8
        } else 1.0 // no air drag so projectile calculations are accurate
        this.deltaMovement = m.scale(inertia)
    }

    // centered hit box (upstream makeBoundingBox)
    override fun makeBoundingBox(): AABB {
        val w = this.type.dimensions.width / 2.0
        val h = this.type.dimensions.height / 2.0
        return AABB(x - w, y - h, z - w, x + w, y + h, z + w)
    }

    override fun canHitEntity(entity: Entity): Boolean {
        if (entity is Projectile) return false
        if (entity.type.`is`(IGNORE_PAZ_PROJECTILES)) return false
        if (piercingIgnoreEntityIds.contains(entity.id)) return false
        val owner = entityOwner ?: return super.canHitEntity(entity)
        if (entity is joshxviii.plantz.entity.Balloon) {
            val holder = entity.holder
            if ((owner is Plant && holder is Plant) || (owner is Enemy && holder is Enemy)) return false
        }
        val raiders = joshxviii.plantz.entity.zombie.PazZombie.ZOMBIE_RAIDERS
        if (entity.type.`is`(raiders) && owner.type.`is`(raiders) && !owner.isHypnotized() && extractRootOwner(owner) !is Player) return false
        if (entity is Plant && owner is Plant && entity.owner !is Enemy) return false
        if (owner.hasSameRootOwner(entity)) return false
        if (extractRootOwner(owner) is Player && entity is Player) return false
        return super.canHitEntity(entity)
    }


    /** Upstream knockbackNearby: splash damage + knockback around the impact point. */
    protected fun knockbackNearby(damage: Float = this.damage, distance: Double = 1.0) {
        val serverLevel = this.level() as? ServerLevel ?: return
        serverLevel.getEntitiesOfClass(LivingEntity::class.java, this.boundingBox.inflate(distance)).forEach { nearby ->
            if (!canHitEntity(nearby)) return@forEach
            val direction = nearby.position().subtract(this.position())
            val knockbackVector = direction.normalize().scale(knockback)
            if (knockback > 0.0) {
                nearby.push(knockbackVector.x, 0.03, knockbackVector.z)
                val source = PazDamageTypes.source(serverLevel, damageType, this, creditFor(owner))
                if (nearby.hurt(source, (damage / direction.length() * distance).toFloat())) {
                    val dir = Vec3(deltaMovement.x, 0.0, deltaMovement.z).normalize()
                    nearby.knockback(knockback, -dir.x, -dir.z)
                    if (nearby is net.minecraft.server.level.ServerPlayer) nearby.connection.send(net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket(nearby))
                }
            }
        }
    }

    fun spawnParticle(particle: ParticleOptions = ParticleTypes.POOF, amount: Int = 6, spread: Vec3 = Vec3(0.3, 0.3, 0.3), speed: Double = 0.4) {
        (this.level() as? ServerLevel)?.sendParticles(particle, x, y, z, amount, spread.x, spread.y, spread.z, speed)
    }

    override fun addAdditionalSaveData(tag: CompoundTag) { super.addAdditionalSaveData(tag); tag.putBoolean("inGround", isInGround()) }
    override fun readAdditionalSaveData(tag: CompoundTag) { super.readAdditionalSaveData(tag); setInGround(tag.getBoolean("inGround")) }
}
