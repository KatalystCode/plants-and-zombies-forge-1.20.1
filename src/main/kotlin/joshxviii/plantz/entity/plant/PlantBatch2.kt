package joshxviii.plantz.entity.plant

import joshxviii.plantz.PazDamageTypes
import joshxviii.plantz.PazEffects
import joshxviii.plantz.PazSounds
import joshxviii.plantz.ai.PlantState
import joshxviii.plantz.ai.goal.BeamAttackGoal
import joshxviii.plantz.ai.goal.ExplodeGoal
import joshxviii.plantz.ai.goal.GenerateSunGoal
import joshxviii.plantz.ai.goal.MeleeAttackActionGoal
import joshxviii.plantz.ai.goal.ProjectileAttackGoal
import joshxviii.plantz.ai.goal.WakeUpSleepingPlantsGoal
import joshxviii.plantz.applyImpulse
import joshxviii.plantz.entity.plant.ExplosivePlant.Companion.scaledExplosion
import joshxviii.plantz.entity.projectile.Spore
import joshxviii.plantz.hasSameRootOwner
import joshxviii.plantz.pazResource
import net.minecraft.core.particles.BlockParticleOption
import net.minecraft.core.particles.DustParticleOptions
import net.minecraft.core.particles.ParticleTypes
import net.minecraft.core.registries.Registries
import net.minecraft.nbt.CompoundTag
import net.minecraft.network.syncher.EntityDataAccessor
import net.minecraft.network.syncher.EntityDataSerializers
import net.minecraft.network.syncher.SynchedEntityData
import net.minecraft.server.level.ServerLevel
import net.minecraft.sounds.SoundEvents
import net.minecraft.sounds.SoundSource
import net.minecraft.tags.BlockTags
import net.minecraft.tags.TagKey
import net.minecraft.util.Mth
import net.minecraft.world.DifficultyInstance
import net.minecraft.world.effect.MobEffectInstance
import net.minecraft.world.entity.*
import net.minecraft.world.entity.ai.attributes.AttributeModifier
import net.minecraft.world.entity.ai.attributes.Attributes
import net.minecraft.world.entity.ai.control.LookControl
import net.minecraft.world.entity.ai.goal.Goal
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal
import net.minecraft.world.entity.ai.targeting.TargetingConditions
import net.minecraft.world.entity.animal.AbstractFish
import net.minecraft.world.entity.animal.Chicken
import net.minecraft.world.entity.monster.Creeper
import net.minecraft.world.entity.monster.Enemy
import net.minecraft.world.entity.monster.Zombie
import net.minecraft.world.entity.player.Player
import net.minecraft.world.level.Level
import net.minecraft.world.level.ServerLevelAccessor
import net.minecraft.world.level.block.Blocks
import net.minecraft.world.level.block.state.BlockState
import net.minecraft.world.phys.AABB
import net.minecraft.world.phys.Vec3
import org.joml.Vector3f
import java.util.UUID

// Ports of upstream entity/plant/{ExplodeONut, Chomper, LightningReed, BonkChoy, SunShroom, PuffShroom, FumeShroom,
// ScaredyShroom, IceShroom, DoomShroom, CoffeeBean, Squash}.kt. Custom particles (PazServerParticles) use vanilla
// stand-ins until the particle system is ported; natural-spawn rules come with world spawning.

/** Upstream PazTags.BlockTags.CAVE_SPAWNABLE_ON. */
val CAVE_SPAWNABLE_ON: TagKey<net.minecraft.world.level.block.Block> = TagKey.create(Registries.BLOCK, pazResource("can_survive_on/cave"))
/** Upstream PazTags.EntityTypes.CANNOT_CHOMP. */
val CANNOT_CHOMP: TagKey<EntityType<*>> = TagKey.create(Registries.ENTITY_TYPE, pazResource("cannot_be_chomped"))

/** Upstream target rule used by most of this batch. */
private fun Plant.targeting(noCreepers: Boolean = true, wildPlayers: Boolean = true, extra: (LivingEntity) -> Boolean = { false }) =
    NearestAttackableTargetGoal(this, LivingEntity::class.java, 5, true, false) { target ->
        target !is Plant && !(noCreepers && target is Creeper) &&
            (target is Zombie || extra(target) || (target is Enemy && isTame) || (wildPlayers && target is Player && !isTame))
    }

class ExplodeONut(type: EntityType<out Plant>, level: Level) : WallNut(type, level) {
    override fun tickDeath() {
        if (lastDamageSource?.directEntity != null && deathTime == 0) explode()
        else super.tickDeath()
    }
    override fun doPush(entity: net.minecraft.world.entity.Entity) {
        super.doPush(entity)
        if (rolling && entity !is Plant) explode()
    }
    override fun causeFallDamage(fallDistance: Float, multiplier: Float, source: net.minecraft.world.damagesource.DamageSource): Boolean {
        val result = super.causeFallDamage(fallDistance, multiplier, source)
        if (rolling && fallDistance > 12.0f) explode()
        return result
    }

    fun explode(radius: Float = 4.0f) {
        val level = level() as? ServerLevel ?: return
        hurtingExplosion(level, radius, PazSounds.get("entity.plant_explode"))
        scaledExplosion()
        restorePumpkinFromArmor()
        discard()
    }
}

class Chomper(type: EntityType<out Plant>, level: Level) : Plant(type, level) {
    companion object {
        private val CHOMP_ATTACK_MODIFIER = AttributeModifier(
            UUID.fromString("8f3c6c1e-2b7d-4c55-9a3e-0000c40e9001"), "plantz:chomp_attack", 100.0, AttributeModifier.Operation.MULTIPLY_BASE)
        val CHEW_TIME_ID: EntityDataAccessor<Boolean> = SynchedEntityData.defineId(Chomper::class.java, EntityDataSerializers.BOOLEAN)
    }
    var isChewing: Boolean
        get() = this.entityData.get(CHEW_TIME_ID)
        set(value) = this.entityData.set(CHEW_TIME_ID, value)

    override fun defineSynchedData() { super.defineSynchedData(); entityData.define(CHEW_TIME_ID, false) }
    override fun addAdditionalSaveData(tag: CompoundTag) { super.addAdditionalSaveData(tag); tag.putBoolean("plantz:IsChewing", isChewing) }
    override fun readAdditionalSaveData(tag: CompoundTag) { super.readAdditionalSaveData(tag); isChewing = tag.getBoolean("plantz:IsChewing") }

    override fun registerGoals() {
        super.registerGoals()
        this.goalSelector.addGoal(1, ChompAttackGoal(this))
        this.targetSelector.addGoal(4, targeting(noCreepers = false) { it is AbstractFish || it is Chicken })
    }

    override fun tick() {
        super.tick()
        if (isChewing) {
            if (tickCount % 24 == 0) playSound(SoundEvents.CAMEL_EAT, 0.15f, 0.9f)
            if (level().isClientSide && random.nextInt(12) == 0) {
                val direction = Vec3.directionFromRotation(xRot, yHeadRot).scale(1.5)
                repeat(7) {
                    level().addParticle(joshxviii.plantz.particles.PazParticleTypes.SPORE_HIT.get(),
                        direction.x * .3 + getRandomX(0.9), y + eyeHeight - 0.2, direction.z * .3 + getRandomZ(0.9),
                        direction.x * 0.01 + random.nextGaussian() * 0.1, direction.y * 0.01 + random.nextGaussian() * 0.1,
                        direction.z * 0.01 + random.nextGaussian() * 0.1)
                }
            }
            if (cooldown <= 0) isChewing = false
        }
    }

    class ChompAttackGoal(val chomperEntity: Chomper) : MeleeAttackActionGoal(
        usingEntity = chomperEntity,
        cooldownTime = 60,
        actionDelay = 10,
        damageType = PazDamageTypes.PLANT_CHOMP,
        actionStartEffect = { chomperEntity.playSound(PazSounds.get("entity.chomper.attack")) },
        actionPredicate = { !chomperEntity.isChewing },
        actionEndEffect = { if (chomperEntity.isChewing) chomperEntity.cooldown = CHEW_TIME },
    ) {
        companion object { const val CHEW_TIME = 700 }
        override fun doAction(): Boolean {
            val target = usingEntity.target ?: return false
            val attack = usingEntity.getAttribute(Attributes.ATTACK_DAMAGE)
            if (!(target.type.`is`(CANNOT_CHOMP) || target.maxHealth > 100) && attack?.hasModifier(CHOMP_ATTACK_MODIFIER) == false)
                attack.addTransientModifier(CHOMP_ATTACK_MODIFIER)
            super.doAction()
            attack?.removeModifier(CHOMP_ATTACK_MODIFIER)
            if (!target.isAlive) {
                (usingEntity.level() as ServerLevel).sendParticles(joshxviii.plantz.particles.PazParticleTypes.SPORE_HIT.get(),
                    target.x, target.y + target.eyeHeight, target.z, 30, 0.2, 0.2, 0.2, 0.32)
                target.remove(RemovalReason.KILLED)
                chomperEntity.isChewing = true
            }
            return true
        }
    }
}

class LightningReed(type: EntityType<out Plant>, level: Level) : Plant(type, level) {
    override fun registerGoals() {
        super.registerGoals()
        this.goalSelector.addGoal(2, MeleeAttackActionGoal(
            usingEntity = this,
            actionDelay = 6,
            damageType = PazDamageTypes.PLANT_ELECTRIC,
            beforeHitEntityEffect = {
                it.addEffect(MobEffectInstance(PazEffects.ELECTRIFIED.get(), 100, 1), this)
                playSound(PazSounds.get("entity.projectile.electric_zap"))
                (level() as? ServerLevel)?.let { lvl ->
                    val from = Vec3(x, y + eyeHeight, z).add(Vec3.directionFromRotation(xRot, yHeadRot).scale(0.5))
                    val to = Vec3(it.getRandomX(0.2), it.randomY, it.getRandomZ(0.2))
                    lvl.sendParticles(joshxviii.plantz.particles.PazParticleTypes.arc(to, 0xBDFDF5, 0.15f), from.x, from.y, from.z, 1, 0.0, 0.0, 0.0, 0.0)
                }
            }
        ))
        this.targetSelector.addGoal(4, targeting())
    }

    override fun tick() {
        super.tick()
        if (level().isClientSide && tickCount % 3 == 0 && tickCount > 18 && isAlive) {
            val direction = calculateUpVector(this.xRot - 50, this.yHeadRot).scale(0.3)
            level().addParticle(ParticleTypes.ELECTRIC_SPARK,
                direction.x + getRandomX(0.2), direction.y + y + eyeHeight - 0.1, direction.z + getRandomZ(0.2), 0.0, 0.0, 0.0)
        }
    }
}

class BonkChoy(type: EntityType<out Plant>, level: Level) : Plant(type, level) {
    companion object {
        val USE_UPPERCUT: EntityDataAccessor<Boolean> = SynchedEntityData.defineId(BonkChoy::class.java, EntityDataSerializers.BOOLEAN)
    }
    private val punchGoal = MeleeAttackActionGoal(
        usingEntity = this,
        actionDelay = 7,
        cooldownTime = 16,
        actionSuccessEffect = { playSound(PazSounds.get("entity.bonkchoy.lightpunch"), 1.0f, 1.0f) },
    )
    private val uppercutGoal = MeleeAttackActionGoal(
        usingEntity = this,
        actionDelay = 18,
        cooldownTime = 40,
        damageMultiplier = 2.0f,
        actionStartEffect = { playSound(PazSounds.get("entity.bonkchoy.windup"), 1.0f, 1.0f) },
        actionSuccessEffect = { playSound(PazSounds.get("entity.bonkchoy.hardpunch"), 1.2f, 1.0f) },
        afterHitEntityEffect = {
            val lookDirection = uppercutDirection()
            it.applyImpulse(lookDirection.x, lookDirection.y, lookDirection.z, 1.25f, 0.5f)
        },
    )
    private fun uppercutDirection(): Vec3 = calculateViewVector(-45f, yHeadRot)

    var useUppercut: Boolean
        get() = this.entityData.get(USE_UPPERCUT)
        set(value) = this.entityData.set(USE_UPPERCUT, value)

    init { reassessAttack() }

    override fun defineSynchedData() { super.defineSynchedData(); entityData.define(USE_UPPERCUT, false) }
    override fun registerGoals() {
        super.registerGoals()
        this.targetSelector.addGoal(4, targeting())
    }

    fun reassessAttack() {
        goalSelector.removeGoal(punchGoal)
        goalSelector.removeGoal(uppercutGoal)
        goalSelector.addGoal(1, if (useUppercut) uppercutGoal else punchGoal)
    }

    override fun finalizeSpawn(level: ServerLevelAccessor, difficulty: DifficultyInstance, spawnReason: MobSpawnType,
                               groupData: SpawnGroupData?, tag: CompoundTag?): SpawnGroupData? {
        reassessAttack()
        return super.finalizeSpawn(level, difficulty, spawnReason, groupData, tag)
    }

    override fun cooldownFinished() {
        useUppercut = random.nextFloat() < 0.45f
        reassessAttack()
    }
}

class SunShroom(type: EntityType<out Plant>, level: Level) : Plant(type, level) {
    override fun attackGoals() {}
    override fun registerGoals() {
        super.registerGoals()
        this.goalSelector.addGoal(1, GenerateSunGoal(usingEntity = this, cooldownTime = 1300, actionDelay = 10, generatesAtNight = true, sunAmount = 2))
    }
    override fun stateUpdated(state: PlantState) {
        if (state == PlantState.INIT) {
            isBaby = true
            age = -3400
        }
        super.stateUpdated(state)
    }
    override fun canSurviveOn(block: BlockState): Boolean = super.canSurviveOn(block) || block.`is`(CAVE_SPAWNABLE_ON)
    override fun canPlaceOn(block: BlockState): Boolean = super.canSurviveOn(block)
}

class PuffShroom(type: EntityType<out Plant>, level: Level) : Plant(type, level) {
    override fun registerGoals() {
        super.registerGoals()
        this.goalSelector.addGoal(2, ProjectileAttackGoal(usingEntity = this, projectileFactory = { Spore(level(), this) }))
        this.targetSelector.addGoal(4, targeting(wildPlayers = false))
    }
    override fun canSurviveOn(block: BlockState): Boolean = super.canSurviveOn(block) || block.`is`(CAVE_SPAWNABLE_ON)
    override fun canPlaceOn(block: BlockState): Boolean = super.canSurviveOn(block)
}

class FumeShroom(type: EntityType<out Plant>, level: Level) : Plant(type, level) {
    companion object {
        val SPRAY_TIME_ID: EntityDataAccessor<Int> = SynchedEntityData.defineId(FumeShroom::class.java, EntityDataSerializers.INT)
    }
    var sprayTime: Int
        get() = this.entityData.get(SPRAY_TIME_ID)
        set(value) = this.entityData.set(SPRAY_TIME_ID, value)

    override fun defineSynchedData() { super.defineSynchedData(); entityData.define(SPRAY_TIME_ID, -1) }

    override fun registerGoals() {
        super.registerGoals()
        this.goalSelector.addGoal(2, BeamAttackGoal(
            usingEntity = this,
            beamRange = 8.0,
            beamWidth = 2.0,
            damageType = PazDamageTypes.PLANT_FUME,
            cooldownTime = 35,
            actionDelay = 12,
            afterHitEntityEffect = { it.addEffect(MobEffectInstance(PazEffects.TOXIC.get(), 100, 1)) },
        ))
        this.targetSelector.addGoal(4, targeting(noCreepers = false, wildPlayers = false))
    }

    override fun tick() {
        super.tick()
        if (sprayTime >= 0 || cooldown == -1) sprayTime++
        if (sprayTime in 7..19 && isAlive) {
            if (level().isClientSide) {
                val direction = Vec3.directionFromRotation(xRot, yHeadRot).scale(2.0)
                val speed = 0.4
                repeat(5) {
                    val spread = 0.07
                    level().addParticle(joshxviii.plantz.particles.PazParticleTypes.FUME_BUBBLE.get(),
                        direction.x * .3 + getRandomX(0.2), y + eyeHeight - 0.1, direction.z * .3 + getRandomZ(0.2),
                        direction.x * speed + random.nextGaussian() * spread, direction.y * speed + random.nextGaussian() * spread,
                        direction.z * speed + random.nextGaussian() * spread)
                }
            }
        } else if (sprayTime > 20) sprayTime = -1
    }

    override fun canSurviveOn(block: BlockState): Boolean = super.canSurviveOn(block) || block.`is`(CAVE_SPAWNABLE_ON)
    override fun canPlaceOn(block: BlockState): Boolean = super.canSurviveOn(block)
}

class ScaredyShroom(type: EntityType<out Plant>, level: Level) : Plant(type, level) {
    companion object {
        val HIDING_FLAG: EntityDataAccessor<Boolean> = SynchedEntityData.defineId(ScaredyShroom::class.java, EntityDataSerializers.BOOLEAN)
    }
    var isHiding: Boolean
        get() = this.entityData.get(HIDING_FLAG)
        set(value) = this.entityData.set(HIDING_FLAG, value)

    override fun getLookControl(): LookControl = if (isHiding) noLookControl else super.getLookControl()
    override fun defineSynchedData() { super.defineSynchedData(); entityData.define(HIDING_FLAG, false) }

    override fun tick() {
        super.tick()
        if (level().isClientSide) {
            if (isHiding) specialAnimation.startIfStopped(0) else specialAnimation.stop()
        }
    }

    override fun registerGoals() {
        super.registerGoals()
        this.goalSelector.addGoal(2, ProjectileAttackGoal(
            usingEntity = this, projectileFactory = { Spore(level(), this) }, actionDelay = 6, actionPredicate = { !isHiding }))
        this.goalSelector.addGoal(3, HideGoal(this) { target -> (!isTame && target is Player) || target is Enemy })
        this.targetSelector.addGoal(4, targeting(wildPlayers = false))
    }

    class HideGoal(val shroom: ScaredyShroom, selector: (LivingEntity) -> Boolean) : Goal() {
        companion object { const val HIDE_DISTANCE: Double = 3.5 }
        private val targetConditions: TargetingConditions = TargetingConditions.forCombat().range(HIDE_DISTANCE).selector(selector)
        var target: LivingEntity? = null

        override fun start() {
            shroom.playSound(PazSounds.get("entity.scaredyshroom.hide"))
            shroom.isHiding = true
        }
        override fun stop() {
            if (shroom.isHiding) shroom.playSound(PazSounds.get("entity.scaredyshroom.peek"))
            shroom.isHiding = false
        }
        override fun canUse(): Boolean {
            val area = shroom.boundingBox.inflate(HIDE_DISTANCE, HIDE_DISTANCE, HIDE_DISTANCE)
            target = shroom.level().getNearestEntity(shroom.level().getEntitiesOfClass(LivingEntity::class.java, area) { true },
                targetConditions, shroom, shroom.x, shroom.eyeY, shroom.z)
            return target != null && shroom.isAlive && !shroom.isAsleep
        }
    }

    override fun canSurviveOn(block: BlockState): Boolean = super.canSurviveOn(block) || block.`is`(CAVE_SPAWNABLE_ON)
    override fun canPlaceOn(block: BlockState): Boolean = super.canSurviveOn(block)
}

class IceShroom(type: EntityType<out ExplosivePlant>, level: Level) : ExplosivePlant(type, level) {
    override fun registerGoals() {
        super.registerGoals()
        this.goalSelector.addGoal(1, ExplodeGoal(
            explosiveEntity = this,
            explosionRadius = 6f,
            activateRange = 4.0,
            startSound = null,
            actionEndEffect = { cooldown = 480 },
            actionPredicate = { cooldown <= 0 },
        ))
        this.targetSelector.addGoal(4, targeting(noCreepers = false))
    }

    override fun getMaxSwellTime(): Int = 28
    override fun discardOnExplode(): Boolean = false

    override fun explode(radius: Float, sound: net.minecraft.sounds.SoundEvent, destroyBlocks: Boolean) {
        val level = level() as? ServerLevel ?: return
        swellDir = -1
        swell = 0
        playSound(SoundEvents.PLAYER_HURT_FREEZE, 1.0f, 0.5f)
        addParticlesAroundSelf(joshxviii.plantz.particles.PazParticleTypes.ICE_PEA_HIT.get(), amount = 60..80, horizontalSpreadScale = 1.6, verticalSpreadScale = 0.6,
            height = 0.6f, speed = 1.4)
        level.getEntitiesOfClass(LivingEntity::class.java, boundingBox.inflate(radius.toDouble())) { it.isAlive && it != this && it != owner && !it.hasSameRootOwner(this) }.forEach {
            if (!it.hurt(PazDamageTypes.source(level, PazDamageTypes.PLANT_FREEZE, null, null), getAttributeValue(Attributes.ATTACK_DAMAGE).toFloat())) return@forEach
            it.addEffect(MobEffectInstance(PazEffects.FROZEN.get(), 260, 0))
            val away = it.position().subtract(position()).normalize()
            it.applyImpulse(away.x, away.y + 0.2, away.z, pow = 1.0f)
        }
    }

    override fun canSurviveOn(block: BlockState): Boolean = super.canSurviveOn(block) || block.`is`(BlockTags.SNOW)
}

class DoomShroom(type: EntityType<out ExplosivePlant>, level: Level) : ExplosivePlant(type, level) {
    override fun getMaxSwellTime(): Int = 48

    override fun registerGoals() {
        super.registerGoals()
        this.goalSelector.addGoal(1, ExplodeGoal(explosiveEntity = this, explosionRadius = 7f, activateRange = 4.0, destroyBlocks = true, actionEndEffect = {
            playSound(SoundEvents.DRAGON_FIREBALL_EXPLODE, 2f, 0.0f)
            playSound(SoundEvents.ENDER_DRAGON_SHOOT, 2f, 0.0f)
            scaledExplosion(waveColor = 0xCAACF6, blastColor = 0xC093FF, smokeColor = 0x7425A3)
        }))
        this.targetSelector.addGoal(4, targeting(noCreepers = false))
    }

    override fun canSurviveOn(block: BlockState): Boolean =
        super.canSurviveOn(block) || block.`is`(Blocks.GRAVEL) || block.`is`(Blocks.BASALT)
}

class CoffeeBean(type: EntityType<out Plant>, level: Level) : Plant(type, level) {
    override fun registerGoals() {
        super.registerGoals()
        this.goalSelector.addGoal(1, WakeUpSleepingPlantsGoal(
            this,
            actionDelay = 9,
            actionSuccessEffect = {
                addParticlesAroundSelf(DustParticleOptions(Vector3f(0x83 / 255f, 0x54 / 255f, 0x32 / 255f), 1f),
                    amount = 12..14, horizontalSpreadScale = 0.1, verticalSpreadScale = 0.3, height = 0.25f, speed = 0.02)
                discard()
            }
        ))
    }
    override fun attackGoals() {}
    override fun canSurviveOn(block: BlockState): Boolean = true
}

class Squash(type: EntityType<out Plant>, level: Level) : Plant(type, level) {
    companion object {
        val SQUASH_TIME_ID: EntityDataAccessor<Int> = SynchedEntityData.defineId(Squash::class.java, EntityDataSerializers.INT)
        /** 26.x Entity.getGravity() for mobs; 1.20.1 LivingEntity uses the same 0.08 (ForgeMod.ENTITY_GRAVITY default). */
        private const val GRAVITY = 0.08
    }
    var squashTime: Int
        get() = this.entityData.get(SQUASH_TIME_ID)
        set(value) = this.entityData.set(SQUASH_TIME_ID, value)

    override fun tick() {
        super.tick()
        if (squashTime > 0) {
            squashTime++
            if (squashTime > 10 && onGround()) {
                squashTime = 0
                squash()
            }
        }
    }

    private fun squash() {
        playSound(SoundEvents.SLIME_BLOCK_BREAK, 1.5f, 0.8f)
        val level = level() as? ServerLevel ?: return
        level.sendParticles(BlockParticleOption(ParticleTypes.BLOCK, level.getBlockState(blockPosition().below())),
            x, y, z, 50, 1.2, 0.4, 1.2, 0.2)
        val range = 3.0
        val candidates = level.getEntitiesOfClass(LivingEntity::class.java, boundingBox.inflate(range)) {
            it.isAlive && !it.hasSameRootOwner(this) && owner != it
        }
        for (entity in candidates) {
            val damage = attributes.getValue(Attributes.ATTACK_DAMAGE).toFloat()
            val drop = (1.0 - (entity.distanceToSqr(this) / (range * range))).toFloat()
            if (entity.hurt(PazDamageTypes.source(level, PazDamageTypes.PLANT, this, this), damage * drop))
                entity.knockback(0.5, x - entity.x, z - entity.z)
        }
        moveTo(x, y, z, joshxviii.plantz.clampYRot(yRot), xRot)
    }

    override fun registerGoals() {
        super.registerGoals()
        goalSelector.addGoal(2, SquashGoal(this))
        this.targetSelector.addGoal(4, targeting(noCreepers = false))
    }

    override fun defineSynchedData() { super.defineSynchedData(); entityData.define(SQUASH_TIME_ID, 0) }
    override fun attackGoals() {}
    override fun canLookAround(): Boolean = false
    override fun canSurviveOn(block: BlockState): Boolean = true
    override fun clampToGrid(): Boolean = squashTime == 0 && super.clampToGrid()

    class SquashGoal(val squash: Squash) : MeleeAttackActionGoal(
        usingEntity = squash,
        cooldownTime = 75,
        actionDelay = 0,
        damageType = PazDamageTypes.PLANT,
        actionStartEffect = {
            squash.target?.let { target ->
                val targetPos = target.position().subtract(squash.position())
                val vel = 1.9f
                ProjectileAttackGoal.calculateMotionArcs(targetPos, GRAVITY, vel.toDouble())?.let {
                    squash.lookAt(target, 360f, 0f)
                    val horizDist = targetPos.horizontalDistance()
                    val horizComp = Mth.cos(it.first.toFloat()) * 5
                    val shootX = targetPos.x / horizDist * horizComp
                    val shootY = Mth.sin(it.first.toFloat()).toDouble()
                    val shootZ = targetPos.z / horizDist * horizComp
                    squash.squashTime = 1
                    squash.playSound(joshxviii.plantz.PazSounds.newer("minecraft:entity.sulfur_cube.jump", SoundEvents.SLIME_JUMP)) // upstream: 26.x sulfur cube jump
                    squash.applyImpulse(shootX, shootY * 0.5, shootZ, vel)
                }
            }
        },
        actionPredicate = { squash.squashTime <= 0 },
    ) {
        override fun doAction(): Boolean = true
    }
}
