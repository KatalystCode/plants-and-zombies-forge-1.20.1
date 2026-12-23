package joshxviii.plantz.entity.plant

import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.ai.attributes.Attributes
import joshxviii.plantz.applyImpulse
import joshxviii.plantz.PazSounds
import joshxviii.plantz.ai.goal.ExplodeGoal
import joshxviii.plantz.ai.goal.FurthestAttackableTargetGoal
import joshxviii.plantz.ai.goal.ProjectileAttackGoal
import joshxviii.plantz.entity.projectile.*
import joshxviii.plantz.hasSameRootOwner
import net.minecraft.core.particles.ItemParticleOption
import net.minecraft.core.particles.ParticleTypes
import net.minecraft.nbt.CompoundTag
import net.minecraft.network.syncher.EntityDataAccessor
import net.minecraft.network.syncher.EntityDataSerializers
import net.minecraft.network.syncher.SynchedEntityData
import net.minecraft.server.level.ServerLevel
import net.minecraft.sounds.SoundEvent
import net.minecraft.tags.BlockTags
import net.minecraft.world.DifficultyInstance
import net.minecraft.world.damagesource.DamageSource
import net.minecraft.world.entity.*
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal
import net.minecraft.world.entity.monster.Creeper
import net.minecraft.world.entity.monster.Enemy
import net.minecraft.world.entity.monster.Zombie
import net.minecraft.world.entity.player.Player
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items
import net.minecraft.world.level.Level
import net.minecraft.world.level.ServerLevelAccessor
import net.minecraft.world.level.block.Blocks
import net.minecraft.world.level.block.state.BlockState
import net.minecraft.world.phys.Vec2
import net.minecraft.world.phys.Vec3

// Ports of upstream entity/plant/{Repeater, IcePeaShooter, FirePeaShooter, ElectricPeaShooter, Cactus, CabbagePult,
// MelonPult, WinterMelon, KernelPult, WallNut, PotatoMine, CherryBomb}.kt. Natural-spawn rules come with world spawning.

/** Shared upstream target rule for shooters: zombies always; other monsters once tamed; never plants or creepers. */
private fun Plant.zombieTargeting(mustSee: Boolean = true, alsoWildPlayers: Boolean = false) =
    NearestAttackableTargetGoal(this, LivingEntity::class.java, 5, mustSee, false) { target ->
        target !is Plant && target !is Creeper &&
            (target is Zombie || (target is Enemy && isTame) || (alsoWildPlayers && target is Player && !isTame))
    }

class Repeater(type: EntityType<out Plant>, level: Level) : Plant(type, level) {
    companion object { val ACTION_COUNT: EntityDataAccessor<Int> = SynchedEntityData.defineId(Repeater::class.java, EntityDataSerializers.INT) }
    var actionCount: Int
        get() = this.entityData.get(ACTION_COUNT)
        set(value) = this.entityData.set(ACTION_COUNT, value)
    override fun defineSynchedData() { super.defineSynchedData(); entityData.define(ACTION_COUNT, 0) }
    override fun registerGoals() {
        super.registerGoals()
        this.goalSelector.addGoal(2, ProjectileAttackGoal(
            usingEntity = this, projectileFactory = { Pea(level(), this) }, actionDelay = 3, cooldownTime = 4,
            actionEndEffect = {
                actionCount++
                if (actionCount >= 2) { actionCount = 0; cooldown = 10 }
            }))
        this.targetSelector.addGoal(4, zombieTargeting())
    }
}

class IcePeaShooter(type: EntityType<out Plant>, level: Level) : Plant(type, level) {
    override fun registerGoals() {
        super.registerGoals()
        this.goalSelector.addGoal(2, ProjectileAttackGoal(usingEntity = this, projectileFactory = { PeaIce(level(), this) }, actionDelay = 3))
        this.targetSelector.addGoal(4, zombieTargeting())
    }
    override fun canSurviveOn(block: BlockState): Boolean = super.canSurviveOn(block) || block.`is`(BlockTags.SNOW)
}

/** Ember/spark particles drifting from the mouth (upstream: custom EMBER/ELECTRIFIED particles). */
private fun Plant.mouthParticles(particle: net.minecraft.core.particles.ParticleOptions) {
    if (tickCount % 3 == 0 && tickCount > 18 && isAlive) {
        val yaw = Math.toRadians(yHeadRot.toDouble())
        val d = Vec3(-Math.sin(yaw), 0.4, Math.cos(yaw)).scale(0.3)
        level().addParticle(particle, d.x + getRandomX(0.2), d.y + y + eyeHeight - 0.1, d.z + getRandomZ(0.2), 0.0, 0.0, 0.0)
    }
}

class FirePeaShooter(type: EntityType<out Plant>, level: Level) : Plant(type, level) {
    override fun registerGoals() {
        super.registerGoals()
        this.goalSelector.addGoal(2, ProjectileAttackGoal(usingEntity = this, projectileFactory = { PeaFire(level(), this) }, actionDelay = 3))
        this.targetSelector.addGoal(4, zombieTargeting(alsoWildPlayers = true))
    }
    override fun tick() { super.tick(); mouthParticles(joshxviii.plantz.particles.PazParticleTypes.EMBER.get()) }
}

class ElectricPeaShooter(type: EntityType<out Plant>, level: Level) : Plant(type, level) {
    override fun registerGoals() {
        super.registerGoals()
        this.goalSelector.addGoal(2, ProjectileAttackGoal(usingEntity = this, projectileFactory = { PeaElectric(level(), this) }, cooldownTime = 22, actionDelay = 3))
        this.targetSelector.addGoal(4, zombieTargeting(alsoWildPlayers = true))
    }
    override fun tick() { super.tick(); mouthParticles(joshxviii.plantz.particles.PazParticleTypes.ELECTRIFIED.get()) }
}

class Cactus(type: EntityType<out Plant>, level: Level) : Plant(type, level) {
    override fun registerGoals() {
        super.registerGoals()
        this.goalSelector.addGoal(2, ProjectileAttackGoal(usingEntity = this, aimAtBalloons = true, projectileFactory = { Needle(level(), this) }, velocity = 1.5, cooldownTime = 40, actionDelay = 6))
        this.targetSelector.addGoal(4, FurthestAttackableTargetGoal(this, LivingEntity::class.java, 5, mustSee = true, mustReach = false) { target ->
            target !is Plant && target !is Creeper && (target is Zombie || (target is Enemy && isTame))
        })
    }
    override fun canSurviveOn(block: BlockState): Boolean =
        super.canSurviveOn(block) || block.`is`(BlockTags.SAND) || block.`is`(Blocks.SOUL_SAND) || block.`is`(Blocks.CACTUS)
}

class CabbagePult(type: EntityType<out Plant>, level: Level) : Plant(type, level) {
    override fun registerGoals() {
        super.registerGoals()
        this.goalSelector.addGoal(2, ProjectileAttackGoal(usingEntity = this,
            projectileFactory = { Cabbage(level(), this, spawnOffset = Vec2(-1f, 1f)) }, useHighArc = true, velocity = 0.85, cooldownTime = 30, actionDelay = 9))
        this.targetSelector.addGoal(4, zombieTargeting(mustSee = false))
    }
}

class MelonPult(type: EntityType<out Plant>, level: Level) : Plant(type, level) {
    override fun registerGoals() {
        super.registerGoals()
        this.goalSelector.addGoal(2, ProjectileAttackGoal(usingEntity = this,
            projectileFactory = { Melon(level(), this, spawnOffset = Vec2(-1f, 1f)) }, useHighArc = true, velocity = 1.0, cooldownTime = 65, actionDelay = 12))
        this.targetSelector.addGoal(4, zombieTargeting(mustSee = false))
    }
}

class WinterMelon(type: EntityType<out Plant>, level: Level) : Plant(type, level) {
    override fun registerGoals() {
        super.registerGoals()
        this.goalSelector.addGoal(2, ProjectileAttackGoal(usingEntity = this,
            projectileFactory = { FrozenMelon(level(), this, spawnOffset = Vec2(-1f, 1f)) }, useHighArc = true, velocity = 1.0, cooldownTime = 80, actionDelay = 12))
        this.targetSelector.addGoal(4, zombieTargeting(mustSee = false))
    }
}

class KernelPult(type: EntityType<out Plant>, level: Level) : Plant(type, level) {
    companion object { val HAS_BUTTER: EntityDataAccessor<Boolean> = SynchedEntityData.defineId(KernelPult::class.java, EntityDataSerializers.BOOLEAN) }
    var hasButterShot: Boolean
        get() = this.entityData.get(HAS_BUTTER)
        set(value) = this.entityData.set(HAS_BUTTER, value)
    override fun defineSynchedData() { super.defineSynchedData(); entityData.define(HAS_BUTTER, false) }
    override fun registerGoals() {
        super.registerGoals()
        this.goalSelector.addGoal(2, ProjectileAttackGoal(usingEntity = this,
            projectileFactory = {
                if (hasButterShot) Butter(level(), this, spawnOffset = Vec2(-1f, 1f)) else Kernel(level(), this, spawnOffset = Vec2(-1f, 1f))
            },
            velocity = 0.92, useHighArc = true, cooldownTime = 26, actionDelay = 12,
            actionEndEffect = { hasButterShot = random.nextFloat() < 0.25 }))
        this.targetSelector.addGoal(4, zombieTargeting(mustSee = false))
    }
}

/**
 * Upstream WallNut: a high-armour wall zombies stop to chew on (#plantz:zombie_attack_on_collide). It shows cracked
 * textures as it takes damage. TODO: bowling roll (gardening glove / pistons) + WALLNUT_DEFLECTABLE projectiles.
 */
open class WallNut(type: EntityType<out Plant>, level: Level) : Plant(type, level) {
    private val rolledOverEntities = mutableSetOf<Int>()
    fun roll(direction: Vec3 = Vec3.directionFromRotation(0f, yRot), power: Float = 0.51f) {
        rolling = true
        applyImpulse(direction.x, direction.y, direction.z, pow = power, uncertainty = 0.1f, ignoreResistance = true)
    }
    override fun stopRoll() {
        super.stopRoll()
        applyGridClamp()
        rolledOverEntities.clear()
    }
    override fun canLookAround(): Boolean = false
    override fun attackGoals() {}
    override fun canSurviveOn(block: BlockState): Boolean = true
    override fun limitPistonMovement(vec: Vec3): Vec3 {
        val result = super.limitPistonMovement(vec)
        if (result.length() > 0.25) roll(result.normalize())
        return result
    }
    override fun isInvulnerableTo(source: net.minecraft.world.damagesource.DamageSource): Boolean =
        (rolling && source.`is`(IGNORED_BY_ROLLING_NUT)) || super.isInvulnerableTo(source)
    override fun attackedWithGlove(attacker: LivingEntity, item: ItemStack, hand: net.minecraft.world.InteractionHand) {
        super.attackedWithGlove(attacker, item, hand)
        val look = attacker.lookAngle
        roll(Vec3(look.x, 0.0, look.z), power = 0.35f)
        joshxviii.plantz.item.GardeningGloveItem.hurtAndDropPlant(item, attacker, hand)
    }
    override fun doPush(entity: Entity) {
        super.doPush(entity)
        if (!rolling || entity !is LivingEntity || entity is Plant) return
        val level = level() as? ServerLevel ?: return
        val credit = if (joshxviii.plantz.PazConfig.PLAYER_CREDIT_FOR_PLANT_KILLS) joshxviii.plantz.extractRootOwner(this) else this
        val source = joshxviii.plantz.PazDamageTypes.source(level, joshxviii.plantz.PazDamageTypes.WALLNUT_BOWLING, this, credit)
        val speed = Vec3(x - xo, y - yo, z - zo).length().toFloat() // 26.x knownSpeed
        if (entity.hurt(source, speed * 7f * PLANT_DAMAGE.toFloat())) {
            val away = entity.position().subtract(position()).normalize()
            entity.applyImpulse(away.x, away.y, away.z, pow = 1.25f, uncertainty = 0.3f)
            rolledOverEntities.add(entity.id)
            (owner as? net.minecraft.server.level.ServerPlayer)?.let { joshxviii.plantz.PazCriteria.BOWLING.trigger(it, rolledOverEntities.size) }
        }
    }
    /** Solid like a block while standing. */
    override fun canBeCollidedWith(): Boolean = isAlive && !rolling && !isAttached()
    override fun hurt(source: net.minecraft.world.damagesource.DamageSource, damage: Float): Boolean {
        if (source.directEntity?.type?.`is`(WALLNUT_DEFLECTABLE) == true) return false
        return super.hurt(source, damage)
    }
    companion object {
        @JvmField val IGNORE_COLLISION: net.minecraft.tags.TagKey<EntityType<*>> = net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.ENTITY_TYPE, joshxviii.plantz.pazResource("ignore_wallnut_collision"))
        private val IGNORED_BY_ROLLING_NUT = net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.DAMAGE_TYPE, joshxviii.plantz.pazResource("ignored_by_rolling_nut"))
        private val WALLNUT_DEFLECTABLE = net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.ENTITY_TYPE, joshxviii.plantz.pazResource("wallnut_deflectable"))
    }
}

class PotatoMine(type: EntityType<out ExplosivePlant>, level: Level) : ExplosivePlant(type, level) {
    override fun finalizeSpawn(level: ServerLevelAccessor, difficulty: DifficultyInstance, spawnReason: MobSpawnType,
                               groupData: SpawnGroupData?, tag: CompoundTag?): SpawnGroupData? {
        cooldown = 190 + random.nextInt(-20, 20) // arming time
        return super.finalizeSpawn(level, difficulty, spawnReason, groupData, tag)
    }
    override fun tick() {
        super.tick()
        if (cooldown > 0) coolDownAnimationState.startIfStopped(tickCount)
    }
    override fun getMaxSwellTime(): Int = 4
    override fun explode(radius: Float, sound: SoundEvent, destroyBlocks: Boolean) {
        super.explode(1f, PazSounds.get("entity.potatomine.explode"), destroyBlocks)
        addParticlesAroundSelf(ItemParticleOption(ParticleTypes.ITEM, ItemStack(Items.POTATO)), 22..24, speed = 0.2)
        addParticlesAroundSelf(ParticleTypes.LARGE_SMOKE, 3..3, speed = 0.1)
    }
    override fun doPush(entity: Entity) {
        if (isGrowingSeeds || cooldown > 0) return
        if (entity is Plant || (entity is Player && isTame) || this.hasSameRootOwner(entity)) return
        explode()
    }
    override fun canSurviveOn(block: BlockState): Boolean = super.canSurviveOn(block) || block.`is`(POTATOMINE_SPAWNABLE_ON)
    companion object {
        val POTATOMINE_SPAWNABLE_ON: net.minecraft.tags.TagKey<net.minecraft.world.level.block.Block> =
            net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.BLOCK, joshxviii.plantz.pazResource("can_survive_on/potatomine"))
    }
}

class CherryBomb(type: EntityType<out ExplosivePlant>, level: Level) : ExplosivePlant(type, level) {
    override fun registerGoals() {
        super.registerGoals()
        this.goalSelector.addGoal(1, ExplodeGoal(explosiveEntity = this, actionEndEffect = { scaledExplosion() }))
        this.targetSelector.addGoal(4, NearestAttackableTargetGoal(this, LivingEntity::class.java, 5, true, false) { target ->
            target !is Plant && (target is Zombie || (target is Enemy && isTame) || (target is Player && !isTame))
        })
    }
    override fun canSurviveOn(block: BlockState): Boolean = true
}
