package joshxviii.plantz.entity.blueprint_machines

import joshxviii.plantz.PazDamageTypes
import joshxviii.plantz.PazEffects
import joshxviii.plantz.PazSounds
import joshxviii.plantz.ai.goal.MeleeAttackActionGoal
import joshxviii.plantz.ai.goal.NavigateToTargetGoal
import joshxviii.plantz.ai.goal.ProjectileAttackGoal
import joshxviii.plantz.entity.PazOwnableZombie
import joshxviii.plantz.entity.plant.ExplosivePlant.Companion.scaledExplosion
import joshxviii.plantz.entity.plant.Plant
import joshxviii.plantz.entity.projectile.LaserBullet
import joshxviii.plantz.isHypnotized
import joshxviii.plantz.item.BlueprintItem
import joshxviii.plantz.particles.PazParticleTypes
import net.minecraft.core.BlockPos
import net.minecraft.nbt.CompoundTag
import net.minecraft.network.syncher.EntityDataAccessor
import net.minecraft.network.syncher.EntityDataSerializers
import net.minecraft.network.syncher.SynchedEntityData
import net.minecraft.server.level.ServerLevel
import net.minecraft.sounds.SoundEvent
import net.minecraft.sounds.SoundSource
import net.minecraft.util.Mth
import net.minecraft.world.DifficultyInstance
import net.minecraft.world.damagesource.DamageSource
import net.minecraft.world.effect.MobEffectInstance
import net.minecraft.world.entity.*
import net.minecraft.world.entity.ai.control.BodyRotationControl
import net.minecraft.world.entity.ai.control.LookControl
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal
import net.minecraft.world.entity.player.Player
import net.minecraft.world.item.ItemStack
import net.minecraft.world.level.Level
import net.minecraft.world.level.ServerLevelAccessor
import net.minecraft.world.level.block.state.BlockState
import net.minecraft.world.phys.Vec2
import net.minecraft.world.phys.Vec3
import java.util.Optional
import java.util.UUID

// Ports of upstream entity/zombie/ZombieRobot.kt and entity/blueprint_machines/{ZombieTurret, ElectroTurret, ZombieDrone}.kt.

/** A machine built by an Engineer. Turrets stand still on their block; the drone flies. */
abstract class ZombieRobot(type: EntityType<out ZombieRobot>, level: Level) : PazOwnableZombie(type, level) {
    companion object {
        val DATA_OWNERUUID_ID: EntityDataAccessor<Optional<UUID>> = SynchedEntityData.defineId(ZombieRobot::class.java, EntityDataSerializers.OPTIONAL_UUID)
        val ACTION_TIME_ID: EntityDataAccessor<Int> = SynchedEntityData.defineId(ZombieRobot::class.java, EntityDataSerializers.INT)
    }
    val initAnimation = AnimationState()
    val idleAnimation = AnimationState()
    val robotActionAnimation = AnimationState()
    var actionTime: Int
        get() = entityData.get(ACTION_TIME_ID)
        set(value) = entityData.set(ACTION_TIME_ID, value)
    protected abstract val actionLength: Int

    init {
        xpReward = 2
        if (clampToGrid()) lookControl = object : LookControl(this) { override fun clampHeadRotationToBody() {} }
    }

    open fun clampToGrid(): Boolean = true
    override fun setPos(x: Double, y: Double, z: Double) {
        if (!clampToGrid() || isPassenger || !onGround()) super.setPos(x, y, z)
        else super.setPos(Mth.floor(x) + 0.5, y, Mth.floor(z) + 0.5)
    }
    override fun createBodyControl(): BodyRotationControl = object : BodyRotationControl(this) { override fun clientTick() {} }
    override fun getDeltaMovement(): Vec3 = if (clampToGrid()) Vec3(0.0, super.getDeltaMovement().y, 0.0) else super.getDeltaMovement()
    override fun setDeltaMovement(motion: Vec3) { if (!clampToGrid() || !onGround() || isInWater) super.setDeltaMovement(motion) }

    override fun getOwnerUUID(): UUID? = entityData.get(DATA_OWNERUUID_ID).orElse(null)
    /** 1.20.1's OwnableEntity only looks for players; robots belong to an Engineer. */
    override fun getOwner(): LivingEntity? = ownerUUID?.let { id -> level().getPlayerByUUID(id) ?: (level() as? ServerLevel)?.getEntity(id) as? LivingEntity }
    fun setRobotOwner(owner: LivingEntity?) = entityData.set(DATA_OWNERUUID_ID, Optional.ofNullable(owner?.uuid))

    override fun defineSynchedData() {
        super.defineSynchedData()
        entityData.define(DATA_OWNERUUID_ID, Optional.empty())
        entityData.define(ACTION_TIME_ID, 0)
    }
    override fun addAdditionalSaveData(tag: CompoundTag) { super.addAdditionalSaveData(tag); ownerUUID?.let { tag.putUUID("Owner", it) } }
    override fun readAdditionalSaveData(tag: CompoundTag) {
        super.readAdditionalSaveData(tag)
        entityData.set(DATA_OWNERUUID_ID, if (tag.hasUUID("Owner")) Optional.of(tag.getUUID("Owner")) else Optional.empty())
    }

    override fun doPush(entity: Entity) { if (!clampToGrid()) super.doPush(entity) }
    override fun tick() {
        super.tick()
        if (tickCount < 20) initAnimation.startIfStopped(tickCount)
        idleAnimation.startIfStopped(tickCount)
        if (actionTime > 0) {
            robotActionAnimation.startIfStopped(tickCount)
            if (actionTime++ > actionLength) { robotActionAnimation.stop(); actionTime = 0 }
        }
    }
    override fun tickDeath() {
        super.tickDeath()
        if (deathTime == 19 && level() is ServerLevel) {
            scaledExplosion(scale = 0.5f)
            level().playSound(null, x, y, z, PazSounds.get("entity.projectile.missile.explode"), SoundSource.BLOCKS, 0.5f, 2.0f)
        }
    }

    override fun getAmbientSound(): SoundEvent = PazSounds.get("entity.robo_zombie.ambient")
    override fun getHurtSound(source: DamageSource): SoundEvent = PazSounds.get("entity.robo_zombie.hurt")
    override fun getDeathSound(): SoundEvent = PazSounds.get("entity.robo_zombie.death")
    override fun playStepSound(pos: BlockPos, state: BlockState) {}
    override fun getVoicePitch(): Float = 1.75f
    override fun getSoundVolume(): Float = 0.7f
    override fun getPickResult(): ItemStack = BlueprintItem.stackFor(type)
    override fun canEquipBalloons(): Boolean = false
    override fun canEquipDuckyInWater(): Boolean = false
    override fun canPickUpLoot(): Boolean = false
    override fun canBreakDoors(): Boolean = false
    override fun canHoldItem(stack: ItemStack): Boolean = false
    override fun ignoreZombieDamage(): Boolean = owner !is Player

    override fun registerGoals() {
        goalSelector.addGoal(3, RandomLookAroundGoal(this))
        goalSelector.addGoal(3, LookAtPlayerGoal(this, Player::class.java, 8.0f))
        targetSelector.addGoal(2, NearestAttackableTargetGoal(this, LivingEntity::class.java, true) { it is Player || it is Plant })
    }
}

class ZombieTurret(type: EntityType<out ZombieTurret>, level: Level) : ZombieRobot(type, level) {
    override val actionLength get() = 14
    override fun registerGoals() {
        super.registerGoals()
        goalSelector.addGoal(1, ProjectileAttackGoal(this, velocity = 1.1, actionDelay = 9, inaccuracy = 5.2f, leadShots = false,
            soundEvent = { PazSounds.get("entity.zombie_turret.shoot") },
            projectileFactory = { LaserBullet(level(), this, Vec2(0.2f, 0.4f), damageType = if (owner is Player) PazDamageTypes.ENERGY else PazDamageTypes.ZOMBIE_ENERGY) },
            usePredicate = { actionTime <= 0 }, actionStartEffect = { actionTime = 1 }))
    }
}

class ElectroTurret(type: EntityType<out ElectroTurret>, level: Level) : ZombieRobot(type, level) {
    override val actionLength get() = 30
    override fun registerGoals() {
        super.registerGoals()
        goalSelector.addGoal(1, MeleeAttackActionGoal(this, actionDelay = 9, damageType = PazDamageTypes.ZAP,
            usePredicate = { actionTime <= 0 }, actionStartEffect = { actionTime = 1 },
            beforeHitEntityEffect = {
                it.addEffect(MobEffectInstance(PazEffects.ELECTRIFIED.get(), 180, 0), this)
                val dir = Vec3.directionFromRotation(xRot, yHeadRot).scale(0.5)
                playSound(PazSounds.get("entity.projectile.electric_zap"))
                (level() as? ServerLevel)?.sendParticles(PazParticleTypes.arc(Vec3(it.getRandomX(0.2), it.randomY, it.getRandomZ(0.2)), 0x65EBD8, 0.19f),
                    x + dir.x, y + 0.4, z + dir.z, 1, 0.0, 0.0, 0.0, 0.0)
            }))
    }
}

class ZombieDrone(type: EntityType<out ZombieDrone>, level: Level) : ZombieRobot(type, level) {
    override val actionLength get() = 20
    override fun clampToGrid(): Boolean = false
    override fun registerGoals() {
        super.registerGoals()
        goalSelector.addGoal(1, NavigateToTargetGoal(this))
        goalSelector.addGoal(2, MeleeAttackActionGoal(this, actionDelay = 10, usePredicate = { actionTime <= 0 }, actionStartEffect = { actionTime = 1 }))
        goalSelector.addGoal(7, joshxviii.plantz.ai.goal.FlyingPathfindingGoal(this, hoverGroundHeight = 2.5))
    }
    override fun createBodyControl(): BodyRotationControl = object : BodyRotationControl(this) {
        override fun clientTick() { yBodyRot = Mth.rotLerp(0.25f, yBodyRot, yHeadRot) }
    }
    override fun checkFallDamage(y: Double, onGround: Boolean, state: BlockState, pos: BlockPos) {}
    override fun finalizeSpawn(level: ServerLevelAccessor, difficulty: DifficultyInstance, spawnReason: MobSpawnType,
                               groupData: SpawnGroupData?, tag: CompoundTag?): SpawnGroupData? {
        isFlying = true
        return super.finalizeSpawn(level, difficulty, spawnReason, groupData, tag)
    }
}
