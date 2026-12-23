package joshxviii.plantz.entity.zombie

import joshxviii.plantz.PazDamageTypes
import joshxviii.plantz.PazEffects
import joshxviii.plantz.PazEntities
import joshxviii.plantz.PazSounds
import joshxviii.plantz.ai.ZombieState
import joshxviii.plantz.ai.goal.BeamAttackGoal
import joshxviii.plantz.ai.goal.MeleeAttackActionGoal
import joshxviii.plantz.ai.goal.NavigateToTargetGoal
import joshxviii.plantz.ai.goal.ProjectileAttackGoal
import joshxviii.plantz.applyImpulse
import joshxviii.plantz.entity.blastEntities
import joshxviii.plantz.entity.blueprint_machines.ZombieRobot
import joshxviii.plantz.entity.plant.Plant
import joshxviii.plantz.entity.projectile.Missile
import joshxviii.plantz.item.PazItems
import joshxviii.plantz.particles.PazParticleTypes
import joshxviii.plantz.particles.TintedParticleOptions
import net.minecraft.core.BlockPos
import net.minecraft.core.particles.BlockParticleOption
import net.minecraft.core.particles.ParticleOptions
import net.minecraft.core.particles.ParticleTypes
import net.minecraft.nbt.CompoundTag
import net.minecraft.network.chat.Component
import net.minecraft.network.syncher.EntityDataAccessor
import net.minecraft.network.syncher.EntityDataSerializers
import net.minecraft.network.syncher.SynchedEntityData
import net.minecraft.server.level.ServerLevel
import net.minecraft.sounds.SoundEvent
import net.minecraft.sounds.SoundEvents
import net.minecraft.tags.FluidTags
import net.minecraft.util.Mth
import net.minecraft.util.StringRepresentable
import net.minecraft.world.DifficultyInstance
import net.minecraft.world.damagesource.DamageSource
import net.minecraft.world.effect.MobEffectInstance
import net.minecraft.world.effect.MobEffects
import net.minecraft.world.entity.*
import net.minecraft.world.entity.ai.attributes.AttributeModifier
import net.minecraft.world.entity.ai.attributes.Attributes
import net.minecraft.world.entity.ai.goal.AvoidEntityGoal
import net.minecraft.world.entity.ai.goal.FloatGoal
import net.minecraft.world.entity.ai.goal.Goal
import net.minecraft.world.entity.monster.Zombie
import net.minecraft.world.entity.player.Player
import net.minecraft.world.item.ItemStack
import net.minecraft.world.level.Level
import net.minecraft.world.level.ServerLevelAccessor
import net.minecraft.world.level.block.state.BlockState
import net.minecraft.world.level.gameevent.GameEvent
import net.minecraft.world.level.levelgen.Heightmap
import net.minecraft.world.phys.AABB
import net.minecraft.world.phys.Vec3
import java.util.UUID
import kotlin.math.cos
import kotlin.math.sin

// Ports of upstream entity/zombie/{Gargantuar, SuperBrainz, ElectricSlide, RoboZombie, EngineerZombie, RaZombie, ZombieGoat}.kt.
// 26.x sounds without a 1.20.1 counterpart use the closest vanilla one (noted where it happens).

private fun uuid(name: String): UUID = UUID.nameUUIDFromBytes("plantz:$name".toByteArray())
private fun plasma(color: Int, scale: Float) = TintedParticleOptions(PazParticleTypes.PLASMA_BURST.get(), color, scale)
private fun ServerLevel.particle(p: ParticleOptions, at: Vec3, count: Int = 1, dx: Double = 0.0, dy: Double = 0.0, dz: Double = 0.0, speed: Double = 0.0) =
    sendParticles(p, at.x, at.y, at.z, count, dx, dy, dz, speed)

// region Gargantuar
enum class GargantuarVariant(val suffix: String) : StringRepresentable {
    GARG(""), PIRATE("pirate");
    override fun getSerializedName(): String = suffix
    companion object {
        fun byName(name: String) = entries.firstOrNull { it.suffix == name } ?: GARG
        fun byId(id: Int) = entries.getOrElse(id) { GARG }
    }
}

class Gargantuar(type: EntityType<out Gargantuar>, level: Level) : PazZombie(type, level) {
    companion object {
        /** 26.x SCALE attribute: the hitbox is registered pre-scaled, the renderer scales the model. */
        const val SCALE = 1.33f
        const val SMASH_COOLDOWN_TIME = 190
        val DATA_VARIANT_ID = SynchedEntityData.defineId(Gargantuar::class.java, EntityDataSerializers.INT)
        val SMASH_ATTACK_TIME_ID = SynchedEntityData.defineId(Gargantuar::class.java, EntityDataSerializers.INT)
        val PUNCH_ATTACK_TIME_ID = SynchedEntityData.defineId(Gargantuar::class.java, EntityDataSerializers.INT)
        val THROW_TIME_ID = SynchedEntityData.defineId(Gargantuar::class.java, EntityDataSerializers.INT)
        val HAS_IMP_ID = SynchedEntityData.defineId(Gargantuar::class.java, EntityDataSerializers.BOOLEAN)
    }
    init { xpReward = 120 }
    val smashAttackAnimation = AnimationState()
    val punchAttackAnimation = AnimationState()
    val throwImpAnimation = AnimationState()
    var smashCooldown = SMASH_COOLDOWN_TIME
    var variant: GargantuarVariant
        get() = GargantuarVariant.byId(entityData.get(DATA_VARIANT_ID))
        set(value) = entityData.set(DATA_VARIANT_ID, value.ordinal)
    var smashAttackTime: Int
        get() = entityData.get(SMASH_ATTACK_TIME_ID)
        set(value) = entityData.set(SMASH_ATTACK_TIME_ID, value)
    var punchAttackTime: Int
        get() = entityData.get(PUNCH_ATTACK_TIME_ID)
        set(value) = entityData.set(PUNCH_ATTACK_TIME_ID, value)
    var throwTime: Int
        get() = entityData.get(THROW_TIME_ID)
        set(value) = entityData.set(THROW_TIME_ID, value)
    var hasImp: Boolean
        get() = entityData.get(HAS_IMP_ID)
        set(value) = entityData.set(HAS_IMP_ID, value)

    override fun defineSynchedData() {
        super.defineSynchedData()
        entityData.define(DATA_VARIANT_ID, 0)
        entityData.define(SMASH_ATTACK_TIME_ID, 0)
        entityData.define(PUNCH_ATTACK_TIME_ID, 0)
        entityData.define(THROW_TIME_ID, 0)
        entityData.define(HAS_IMP_ID, true)
    }
    override fun addAdditionalSaveData(tag: CompoundTag) {
        super.addAdditionalSaveData(tag)
        tag.putString("variant", variant.serializedName); tag.putBoolean("hasImp", hasImp)
    }
    override fun readAdditionalSaveData(tag: CompoundTag) {
        super.readAdditionalSaveData(tag)
        variant = GargantuarVariant.byName(tag.getString("variant"))
        hasImp = !tag.contains("hasImp") || tag.getBoolean("hasImp")
    }
    override fun getTypeName(): Component =
        if (variant != GargantuarVariant.GARG) Component.translatable("entity.plantz.gargantuar.variant.${variant.suffix}") else super.getTypeName()

    override fun registerGoals() {
        super.registerGoals()
        goalSelector.addGoal(1, FloatGoal(this))
        goalSelector.addGoal(3, NavigateToTargetGoal(this))
        goalSelector.addGoal(2, ThrowImpGoal(this))
        goalSelector.addGoal(1, MeleeAttackActionGoal(this, actionDelay = 15, // punch
            usePredicate = { punchAttackTime <= 0 && throwTime <= 0 && smashCooldown > 0 },
            actionPredicate = { smashCooldown > 0 },
            actionStartEffect = { punchAttackTime = 1 }))
        goalSelector.addGoal(2, MeleeAttackActionGoal(this, actionDelay = 16,
            usePredicate = { smashAttackTime <= 0 && throwTime <= 0 && punchAttackTime <= 0 && smashCooldown <= 0 },
            actionStartEffect = { smashAttackTime = 1 },
            actionEndEffect = { smash() }))
    }

    private fun smash() {
        smashCooldown = SMASH_COOLDOWN_TIME + random.nextInt(10)
        val level = level() as? ServerLevel ?: return
        val direction = calculateViewVector(0f, yBodyRotO - 20).scale(3.5)
        val pos = Vec3(direction.x + x, direction.y + (target?.y?.coerceIn(y, y + 5) ?: y), direction.z + z)
        level.blastEntities(this, PazDamageTypes.source(level, PazDamageTypes.ZOMBIE_SMASH, this, this), pos, 3.0f, knockback = 2.5)
        level.particle(BlockParticleOption(ParticleTypes.BLOCK, level.getBlockState(BlockPos.containing(pos).below())), pos, 50, 1.2, 0.4, 1.2, 0.2)
        level.particle(ParticleTypes.CLOUD, pos.add(0.0, 0.2, 0.0), 45, 1.0, 0.4, 1.0, 0.01) // 26.x dust plume
        level.particle(TintedParticleOptions(PazParticleTypes.NUKE_WAVE.get(), 0xD8E7E8, 3.5f), Vec3(pos.x, y + 0.2, pos.z))
        playSound(joshxviii.plantz.PazSounds.newer("trials:mace_smash_ground", SoundEvents.GENERIC_EXPLODE), 1.0f, 0.7f) // 26.x mace smash
        playSound(SoundEvents.ANVIL_LAND, 0.6f, 0.5f)
    }

    override fun addBehaviourGoals() = addBehaviourGoalsNoMelee()
    override fun updateControlFlags() = updateRiddenControlFlags()
    override val holdsStill: Boolean get() = smashAttackTime > 0

    override fun tick() {
        super.tick()
        val level = level()
        if (state == ZombieState.EMERGING) {
            if (tickCount < 26) {
                if (tickCount % 9 == 1) playSound(SoundEvents.ROOTED_DIRT_BREAK, 1.0f, 0.4f)
                (level as? ServerLevel)?.sendParticles(BlockParticleOption(ParticleTypes.BLOCK, level.getBlockState(blockPosition().below())), x, y + 0.05, z, 10, 0.6, 0.0, 0.6, 0.4)
            }
            if (tickCount in 43..<55) {
                if (tickCount == 46) playSound(SoundEvents.ROOTED_DIRT_BREAK, 1.0f, 0.7f)
                val pos = calculateViewVector(0f, yBodyRot - 35).scale(2.5).add(position())
                (level as? ServerLevel)?.particle(BlockParticleOption(ParticleTypes.BLOCK, level.getBlockState(BlockPos.containing(pos).below())), pos, 5, 0.3, 0.0, 0.3)
            }
        }
        if (smashCooldown > 0) --smashCooldown
        if (smashAttackTime > 0) {
            smashAttackAnimation.startIfStopped(tickCount)
            if (smashAttackTime++ > 40) { smashAttackAnimation.stop(); smashAttackTime = 0 }
        }
        if (punchAttackTime > 0 || swinging) {
            punchAttackAnimation.startIfStopped(tickCount)
            if (punchAttackTime++ > 30) { punchAttackAnimation.stop(); punchAttackTime = 0 }
        }
        if (throwTime > 0) {
            throwImpAnimation.startIfStopped(tickCount)
            if (throwTime++ > 60) { throwImpAnimation.stop(); throwTime = 0 }
        }
    }

    override fun emergingTime(): Int = 80
    override fun canEquipBalloons(): Boolean = false
    override fun canEquipDuckyInWater(): Boolean = false
    override fun canPickUpLoot(): Boolean = false
    override fun getSoundVolume(): Float = 2.5f
    override fun doPush(entity: Entity) {
        super.doPush(entity)
        if (isPathFinding && target != null && entity is LivingEntity && entity !is Zombie && level() is ServerLevel) {
            entity.hurt(PazDamageTypes.source(level(), PazDamageTypes.ZOMBIE_TRAMPLE, this, this), 2.5f)
            entity.knockback(0.2, x - entity.x, z - entity.z)
        }
    }
    override fun getAmbientSound(): SoundEvent = PazSounds.get("entity.gargantuar.ambient")
    override fun getHurtSound(source: DamageSource): SoundEvent = PazSounds.get("entity.gargantuar.hurt")
    override fun getDeathSound(): SoundEvent = PazSounds.get("entity.gargantuar.death")
    override fun playStepSound(pos: BlockPos, state: BlockState) = playSound(SoundEvents.WARDEN_STEP, 6.0f, 0.9f)
    override fun randomizeReinforcementsChance() { getAttribute(Attributes.SPAWN_REINFORCEMENTS_CHANCE)!!.baseValue = 0.0 }
    /** A rider sits on its back (26.x passenger attachment 2.0 blocks up, scaled). */
    override fun positionRider(passenger: Entity, move: Entity.MoveFunction) {
        if (!hasPassenger(passenger)) return
        val back = calculateViewVector(0f, yBodyRot - 180).scale(0.8)
        move.accept(passenger, x + back.x, y + 2.0 * SCALE + passenger.myRidingOffset, z + back.z)
    }

    override fun finalizeSpawn(level: ServerLevelAccessor, difficulty: DifficultyInstance, spawnReason: MobSpawnType,
                               groupData: SpawnGroupData?, tag: CompoundTag?): SpawnGroupData? {
        state = ZombieState.EMERGING
        return super.finalizeSpawn(level, difficulty, spawnReason, groupData, tag)
    }

    private class ThrowImpGoal(val gargantuar: Gargantuar) : Goal() {
        companion object { const val THROW_DELAY_TIME = 60 }
        var throwTime = THROW_DELAY_TIME + gargantuar.random.nextInt(20, 30)
        override fun canUse(): Boolean {
            if (!gargantuar.hasImp) return false
            if (throwTime <= 0) return true
            return gargantuar.health <= gargantuar.maxHealth * .75 && gargantuar.isAggressive && !gargantuar.isDeadOrDying &&
                gargantuar.target?.let { it.distanceTo(gargantuar) > 4.5f } == true
        }
        override fun tick() {
            if (--throwTime == 0) {
                gargantuar.target?.let { gargantuar.lookAt(it, 10f, 10f) }
                gargantuar.throwTime = 1
            }
            if (throwTime < -17) throwImp()
        }
        fun throwImp() {
            throwTime = THROW_DELAY_TIME + gargantuar.random.nextInt(10)
            gargantuar.hasImp = false
            val level = gargantuar.level() as? ServerLevel ?: return
            // upstream passes the angle to getViewVector as a partial tick; this is the hand position it is after
            val at = Vec3.directionFromRotation(0f, gargantuar.yBodyRot + 35).scale(2.4).add(gargantuar.x, gargantuar.y + 2.5, gargantuar.z)
            val imp = PazEntities.IMP.get().create(level) ?: return
            val look = gargantuar.getViewVector(1f)
            imp.moveTo(at.x, at.y, at.z, gargantuar.yRot, 0.0f)
            imp.finalizeSpawn(level, level.getCurrentDifficultyAt(BlockPos.containing(at)), MobSpawnType.REINFORCEMENT, joshxviii.plantz.raid.PazZombieGroupData(gargantuar.isFromRaid), null)
            imp.applyImpulse(look.x, look.y, look.z, 1.0f, 0f)
            if (gargantuar.variant == GargantuarVariant.PIRATE) imp.variant = ImpVariant.PIRATE
            gargantuar.target?.let { imp.target = it }
            level.addFreshEntity(imp)
            level.gameEvent(GameEvent.ENTITY_PLACE, at, GameEvent.Context.of(gargantuar))
        }
    }
}
// endregion

// region Super Brainz
enum class SuperBrainzVariant(val suffix: String, val beamColor: Int) : StringRepresentable {
    SUPER("", 0xFF79E1), TOXIC("toxic", 0x9CD62E), ELECTRO("electro", 0xBDFDF5);
    override fun getSerializedName(): String = suffix
    companion object {
        fun byName(name: String) = entries.firstOrNull { it.suffix == name } ?: SUPER
        fun byId(id: Int) = entries.getOrElse(id) { SUPER }
        fun pickRandomVariant() = entries.random()
    }
}

class SuperBrainz(type: EntityType<out SuperBrainz>, level: Level) : PazZombie(type, level) {
    companion object {
        val DATA_VARIANT_ID = SynchedEntityData.defineId(SuperBrainz::class.java, EntityDataSerializers.INT)
        val BEAM_TIME_ID = SynchedEntityData.defineId(SuperBrainz::class.java, EntityDataSerializers.INT)
        val BEAM_COOLDOWN_ID = SynchedEntityData.defineId(SuperBrainz::class.java, EntityDataSerializers.INT)
        val PUNCH_TIME_ID = SynchedEntityData.defineId(SuperBrainz::class.java, EntityDataSerializers.INT)
        val USE_LEFT_ID = SynchedEntityData.defineId(SuperBrainz::class.java, EntityDataSerializers.BOOLEAN)
        private val BEAM_MODE_SPEED = AttributeModifier(uuid("beam_mode"), "plantz:beam_mode", -0.3, AttributeModifier.Operation.MULTIPLY_TOTAL)
        const val BEAM_COOLDOWN = 280
        const val BEAM_MODE_TIME = 80
    }
    init { xpReward = 40 }
    val laserAttackAnimation = AnimationState()
    val rightPunchAnimation = AnimationState()
    val leftPunchAnimation = AnimationState()
    var variant: SuperBrainzVariant
        get() = SuperBrainzVariant.byId(entityData.get(DATA_VARIANT_ID))
        set(value) = entityData.set(DATA_VARIANT_ID, value.ordinal)
    var beamAttackTime: Int
        get() = entityData.get(BEAM_TIME_ID)
        set(value) = entityData.set(BEAM_TIME_ID, value)
    var punchTime: Int
        get() = entityData.get(PUNCH_TIME_ID)
        set(value) = entityData.set(PUNCH_TIME_ID, value)
    var useLeft: Boolean
        get() = entityData.get(USE_LEFT_ID)
        set(value) = entityData.set(USE_LEFT_ID, value)
    var beamCooldown: Int
        get() = entityData.get(BEAM_COOLDOWN_ID)
        set(value) = entityData.set(BEAM_COOLDOWN_ID, value)

    override fun getTypeName(): Component =
        if (variant != SuperBrainzVariant.SUPER) Component.translatable("entity.plantz.super_brainz.variant.${variant.suffix}") else super.getTypeName()

    override fun tick() {
        super.tick()
        if (beamCooldown > 0) beamCooldown--
        val speed = getAttribute(Attributes.MOVEMENT_SPEED)!!
        if (beamAttackTime > 0) {
            if (beamAttackTime == 1 && !level().isClientSide && !speed.hasModifier(BEAM_MODE_SPEED)) speed.addTransientModifier(BEAM_MODE_SPEED)
            laserAttackAnimation.startIfStopped(tickCount)
            if (beamAttackTime++ > BEAM_MODE_TIME) {
                laserAttackAnimation.stop()
                beamAttackTime = 0
                beamCooldown = BEAM_COOLDOWN + random.nextInt(20)
                if (!level().isClientSide) speed.removeModifier(BEAM_MODE_SPEED.id)
            }
        } else laserAttackAnimation.stop()
        if (punchTime > 0) {
            (if (useLeft) leftPunchAnimation else rightPunchAnimation).startIfStopped(tickCount)
            if (punchTime++ > 14) {
                rightPunchAnimation.stop(); leftPunchAnimation.stop()
                punchTime = 0
                useLeft = !useLeft
            }
        }
        val level = level() as? ServerLevel ?: return
        if (tickCount % 60 == 0) {
            val target = target
            if (isFlying) {
                val floorHeight = y - level.getHeight(Heightmap.Types.WORLD_SURFACE, blockX, blockZ)
                if (floorHeight < 2.0 && (target == null || target.y <= y + 1.5)) isFlying = false
            } else if ((target != null && target.y > y + 3.5) || moveControl.wantedY > y + 3.5) isFlying = true
        }
        if (isFlying && tickCount % 2 == 0) level.sendParticles(ParticleTypes.CLOUD, x, boundingBox.ysize * 0.5 + y, z, 2, 0.1, 0.2, 0.1, 0.05) // 26.x white smoke
    }

    override fun defineSynchedData() {
        super.defineSynchedData()
        entityData.define(DATA_VARIANT_ID, 0)
        entityData.define(BEAM_TIME_ID, 0)
        entityData.define(BEAM_COOLDOWN_ID, BEAM_COOLDOWN)
        entityData.define(PUNCH_TIME_ID, 0)
        entityData.define(USE_LEFT_ID, false)
    }
    override fun addAdditionalSaveData(tag: CompoundTag) {
        super.addAdditionalSaveData(tag)
        tag.putString("variant", variant.serializedName); tag.putInt("beam_cooldown", beamCooldown)
    }
    override fun readAdditionalSaveData(tag: CompoundTag) {
        super.readAdditionalSaveData(tag)
        variant = SuperBrainzVariant.byName(tag.getString("variant"))
        beamCooldown = if (tag.contains("beam_cooldown")) tag.getInt("beam_cooldown") else BEAM_COOLDOWN
    }

    private fun variantEffect(target: LivingEntity, poison: Int, electric: Int) = when (variant) {
        SuperBrainzVariant.SUPER -> {}
        SuperBrainzVariant.TOXIC -> { target.addEffect(MobEffectInstance(MobEffects.POISON, poison, 0)); Unit }
        SuperBrainzVariant.ELECTRO -> { target.addEffect(MobEffectInstance(PazEffects.ELECTRIFIED.get(), electric, 0)); Unit }
    }

    override fun registerGoals() {
        super.registerGoals()
        goalSelector.addGoal(3, NavigateToTargetGoal(this))
        goalSelector.addGoal(4, MeleeAttackActionGoal(this, actionDelay = 8,
            beforeHitEntityEffect = { playSound(PazSounds.get("entity.super_brainz.punch")) },
            usePredicate = { punchTime <= 0 && beamAttackTime <= 0 },
            actionStartEffect = { punchTime = 1 },
            afterHitEntityEffect = {
                variantEffect(it, 45, 30)
                (level() as? ServerLevel)?.sendParticles(PazParticleTypes.POP.get(), it.getRandomX(0.2), it.randomY, it.getRandomZ(0.2), 1, 0.0, 0.0, 0.0, 0.0)
            }))
        goalSelector.addGoal(4, BeamAttackGoal(this, beamRange = 12.0, beamWidth = 1.0, actionDelay = 25, doNotExtendPastTarget = true,
            damageType = PazDamageTypes.ZOMBIE_ENERGY, damageMultiplier = 0.25f,
            actionSuccessEffect = { if (beamAttackTime <= 0) beamAttackTime = 1 },
            actionPredicate = { !isFlying && beamCooldown <= 0 && punchTime <= 0 },
            particleFactory = { startPos, endPos -> laser(startPos, endPos) },
            afterHitEntityEffect = { variantEffect(it, 100, 100) }))
    }

    private fun laser(startPos: Vec3, endPos: Vec3) {
        val level = level() as? ServerLevel ?: return
        val from = calculateUpVector(xRot + 95, yHeadRot + 25).scale(0.9).add(startPos)
        val color = variant.beamColor
        val to = endPos.offsetRandom(random, .25f)
        level.particle(plasma(color, 1.25f), from)
        level.particle(ParticleTypes.ELECTRIC_SPARK, from, 20, speed = 0.525)
        if (variant == SuperBrainzVariant.ELECTRO) {
            playSound(PazSounds.get("entity.projectile.electric_zap"))
            level.particle(PazParticleTypes.arc(to, color, 0.17f), from)
        } else {
            playSound(PazSounds.get("entity.super_brainz.lazer"))
            level.particle(PazParticleTypes.beam(to, color, 0.3f, 10), from)
        }
        level.particle(TintedParticleOptions(PazParticleTypes.NUKE_SMOKE.get(), color, 0.1f), endPos, 3)
        level.particle(PazParticleTypes.POP.get(), endPos, 2)
        level.particle(plasma(color, 1.5f), endPos)
    }

    override fun getAmbientSound(): SoundEvent = PazSounds.get("entity.super_brainz.ambient")
    override fun getHurtSound(source: DamageSource): SoundEvent = PazSounds.get("entity.super_brainz.hurt")
    override fun getDeathSound(): SoundEvent = PazSounds.get("entity.super_brainz.death")
    override fun canEquipBalloons(): Boolean = false
    override fun addBehaviourGoals() = addBehaviourGoalsNoMelee()
    override fun finalizeSpawn(level: ServerLevelAccessor, difficulty: DifficultyInstance, spawnReason: MobSpawnType,
                               groupData: SpawnGroupData?, tag: CompoundTag?): SpawnGroupData? {
        val data = super.finalizeSpawn(level, difficulty, spawnReason, groupData, tag)
        beamCooldown = BEAM_COOLDOWN
        if (spawnReason != MobSpawnType.CONVERSION) setCanBreakDoors(true)
        return data
    }
}
// endregion

// region Electric Slide
enum class ElectricSlideVariant(val suffix: String, val color: Int) : StringRepresentable {
    SLIDE("", 0xBDFDF5), BOOGALOO("boogaloo", 0xE9C52C);
    override fun getSerializedName(): String = suffix
    companion object {
        fun byName(name: String) = entries.firstOrNull { it.suffix == name } ?: SLIDE
        fun byId(id: Int) = entries.getOrElse(id) { SLIDE }
    }
}

class ElectricSlide(type: EntityType<out ElectricSlide>, level: Level) : PazZombie(type, level) {
    companion object {
        val DATA_VARIANT_ID = SynchedEntityData.defineId(ElectricSlide::class.java, EntityDataSerializers.INT)
        private val TORNADO_TIME_ID = SynchedEntityData.defineId(ElectricSlide::class.java, EntityDataSerializers.INT)
        private val TORNADO_COOLDOWN_ID = SynchedEntityData.defineId(ElectricSlide::class.java, EntityDataSerializers.INT)
        private val ZAP_TIME_ID = SynchedEntityData.defineId(ElectricSlide::class.java, EntityDataSerializers.INT)
        private val ZAP_COOLDOWN_ID = SynchedEntityData.defineId(ElectricSlide::class.java, EntityDataSerializers.INT)
        private val MELEE_TIME_ID = SynchedEntityData.defineId(ElectricSlide::class.java, EntityDataSerializers.INT)
        private const val TORNADO_DURATION = 80
        private const val TORNADO_COOLDOWN = 380
        private const val ZAP_DURATION = 4
        private const val ZAP_COOLDOWN = 150
        private const val ZAP_RANGE = 8.0
        /** Upstream gives the Boogaloo's skates the "air" item model: his own model has skates painted on. */
        const val HIDDEN_TAG = "plantz:hidden"
    }
    init { xpReward = 90 }
    var variant: ElectricSlideVariant
        get() = ElectricSlideVariant.byId(entityData.get(DATA_VARIANT_ID))
        set(value) = entityData.set(DATA_VARIANT_ID, value.ordinal)
    private var tornadoTime: Int
        get() = entityData.get(TORNADO_TIME_ID)
        set(value) = entityData.set(TORNADO_TIME_ID, value)
    private var tornadoCooldown: Int
        get() = entityData.get(TORNADO_COOLDOWN_ID)
        set(value) = entityData.set(TORNADO_COOLDOWN_ID, value)
    private var zapTime: Int
        get() = entityData.get(ZAP_TIME_ID)
        set(value) = entityData.set(ZAP_TIME_ID, value)
    private var zapCooldown: Int
        get() = entityData.get(ZAP_COOLDOWN_ID)
        set(value) = entityData.set(ZAP_COOLDOWN_ID, value)
    private var meleeTime: Int
        get() = entityData.get(MELEE_TIME_ID)
        set(value) = entityData.set(MELEE_TIME_ID, value)

    override fun getAmbientSound(): SoundEvent = PazSounds.get("entity.disco_zombie.ambient")
    override fun getHurtSound(source: DamageSource): SoundEvent = PazSounds.get("entity.disco_zombie.hurt")
    override fun getDeathSound(): SoundEvent = PazSounds.get("entity.disco_zombie.death")

    override fun defineSynchedData() {
        super.defineSynchedData()
        entityData.define(DATA_VARIANT_ID, 0)
        entityData.define(TORNADO_TIME_ID, 0)
        entityData.define(TORNADO_COOLDOWN_ID, TORNADO_COOLDOWN)
        entityData.define(ZAP_TIME_ID, 0)
        entityData.define(ZAP_COOLDOWN_ID, ZAP_COOLDOWN)
        entityData.define(MELEE_TIME_ID, 0)
    }
    override fun addAdditionalSaveData(tag: CompoundTag) {
        super.addAdditionalSaveData(tag)
        tag.putString("variant", variant.serializedName); tag.putInt("zap_cooldown", zapCooldown); tag.putInt("tornado_cooldown", tornadoCooldown)
    }
    override fun readAdditionalSaveData(tag: CompoundTag) {
        super.readAdditionalSaveData(tag)
        variant = ElectricSlideVariant.byName(tag.getString("variant"))
        zapCooldown = if (tag.contains("zap_cooldown")) tag.getInt("zap_cooldown") else ZAP_COOLDOWN
        tornadoCooldown = if (tag.contains("tornado_cooldown")) tag.getInt("tornado_cooldown") else TORNADO_COOLDOWN
    }
    override val holdsStill: Boolean get() = tornadoTime > 0

    override fun tick() {
        super.tick()
        if (tornadoCooldown > 0) tornadoCooldown--
        if (tornadoTime > 0) {
            if (tornadoTime == 1) playSound(PazSounds.get("entity.disco_zombie.boogie"), 1.0f, 1.0f)
            actionAnimation.startIfStopped(tickCount)
            if (tornadoTime++ > TORNADO_DURATION) {
                actionAnimation.stop()
                tornadoTime = 0
                tornadoCooldown = TORNADO_COOLDOWN + random.nextInt(20)
            }
        }
        if (zapCooldown > 0) zapCooldown--
        if (zapTime > 0 && zapTime++ > ZAP_DURATION) { zapTime = 0; zapCooldown = ZAP_COOLDOWN + random.nextInt(20) }
        if (meleeTime > 0 && meleeTime++ > 22) meleeTime = 0
    }

    private val arcWidth get() = if (variant == ElectricSlideVariant.BOOGALOO) 0.45f else 0.3f

    override fun registerGoals() {
        super.registerGoals()
        goalSelector.addGoal(3, NavigateToTargetGoal(this, keepAwayDistance = 2.5))
        goalSelector.addGoal(4, MeleeAttackActionGoal(this, damageMultiplier = 0.5f, actionDelay = 4,
            usePredicate = { meleeTime <= 0 },
            actionStartEffect = { meleeTime = 1; swing(usedItemHand) },
            afterHitEntityEffect = { it.addEffect(MobEffectInstance(PazEffects.ELECTRIFIED.get(), 140, 1), this) }))
        goalSelector.addGoal(4, BeamAttackGoal(this, beamRange = 12.0, beamWidth = 1.0, actionDelay = 5, doNotExtendPastTarget = true,
            damageType = PazDamageTypes.ZOMBIE_ELECTRIC, damageMultiplier = 0.75f,
            actionSuccessEffect = { if (zapTime <= 0) zapTime = 1 },
            actionPredicate = { zapCooldown <= 0 && tornadoTime <= 0 },
            particleFactory = { startPos, endPos ->
                (level() as? ServerLevel)?.let { level ->
                    val from = calculateUpVector(xRot + 95, yHeadRot + 25).scale(0.9).add(startPos)
                    level.particle(plasma(variant.color, 1.25f), from)
                    level.particle(ParticleTypes.ELECTRIC_SPARK, from, 20, speed = 0.525)
                    playSound(PazSounds.get("entity.projectile.electric_zap"))
                    level.particle(PazParticleTypes.arc(endPos.offsetRandom(random, .25f), variant.color, arcWidth), from)
                    level.particle(plasma(variant.color, 1.5f), endPos)
                }
            },
            afterHitEntityEffect = { it.addEffect(MobEffectInstance(PazEffects.ELECTRIFIED.get(), 100, 0)) }))
        goalSelector.addGoal(3, ElectricTornadoGoal())
    }

    override fun canSpawnSprintParticle(): Boolean =
        (getItemBySlot(EquipmentSlot.FEET).`is`(PazItems.ROLLER_SKATES.get()) && Vec3(x - xo, 0.0, z - zo).horizontalDistance() > 0.1) || super.canSpawnSprintParticle()
    override fun addBehaviourGoals() = addBehaviourGoalsNoMelee()
    override fun getTypeName(): Component =
        if (variant != ElectricSlideVariant.SLIDE) Component.translatable("entity.plantz.electric_slide.variant.${variant.suffix}") else super.getTypeName()
    override fun onSpawnedFromItem() { if (variant == ElectricSlideVariant.BOOGALOO) bossify() }
    override fun onBossified() {
        variant = ElectricSlideVariant.BOOGALOO
        getItemBySlot(EquipmentSlot.FEET).takeIf { it.`is`(PazItems.ROLLER_SKATES.get()) }?.orCreateTag?.putBoolean(HIDDEN_TAG, true)
    }
    override fun finalizeSpawn(level: ServerLevelAccessor, difficulty: DifficultyInstance, spawnReason: MobSpawnType,
                               groupData: SpawnGroupData?, tag: CompoundTag?): SpawnGroupData? {
        val data = super.finalizeSpawn(level, difficulty, spawnReason, groupData, tag)
        setItemSlot(EquipmentSlot.FEET, ItemStack(PazItems.ROLLER_SKATES.get()).also { it.orCreateTag.putBoolean("Unbreakable", true) })
        setDropChance(EquipmentSlot.FEET, 0f)
        return data
    }

    private inner class ElectricTornadoGoal : Goal() {
        override fun canUse(): Boolean {
            if (tornadoTime > 0) return true
            if (tornadoCooldown > 0 || zapTime > 0 || !isAggressive) return false
            val target = target?.takeIf { it.isAlive } ?: return false
            return distanceToSqr(target) <= ZAP_RANGE * ZAP_RANGE
        }
        override fun requiresUpdateEveryTick(): Boolean = true
        override fun start() { tornadoTime = 1 }
        override fun tick() {
            if (tornadoTime !in 11..60) return
            val level = level() as? ServerLevel ?: return
            if (tickCount % 4 == 0) zapRandomTarget(level)
            if (tornadoTime % 2 == 0) level.sendParticles(ParticleTypes.ELECTRIC_SPARK, getRandomX(0.8), randomY, getRandomZ(0.8), 6, 0.0, 0.0, 0.0, 0.6)
            if (tornadoTime % 3 == 0) level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, getRandomX(0.2), y, getRandomZ(0.2), 1, 0.0, 0.0, 0.0, 0.1)
        }
        private fun zapRandomTarget(level: ServerLevel) {
            val entity = level.getEntities(this@ElectricSlide, boundingBox.inflate(ZAP_RANGE)) { it is LivingEntity && it.isAlive && this@ElectricSlide.canAttack(it) }
                .randomOrNull() as? LivingEntity ?: return
            playSound(PazSounds.get("entity.projectile.electric_zap"))
            if (!entity.hurt(PazDamageTypes.source(level, PazDamageTypes.ZOMBIE_ELECTRIC, this@ElectricSlide, this@ElectricSlide), getAttributeValue(Attributes.ATTACK_DAMAGE).toFloat() * .5f)) return
            entity.addEffect(MobEffectInstance(PazEffects.ELECTRIFIED.get(), 260, 0))
            level.particle(PazParticleTypes.arc(Vec3(entity.getRandomX(0.2), entity.randomY, entity.getRandomZ(0.2)), variant.color, arcWidth), Vec3(getRandomX(0.5), randomY, getRandomZ(0.5)))
        }
    }
}
// endregion

// region Robo-Zombie
enum class RoboZombieVariant(val suffix: String) : StringRepresentable {
    ROBO(""), GENERAL("general");
    override fun getSerializedName(): String = suffix
    companion object {
        fun byName(name: String) = entries.firstOrNull { it.suffix == name } ?: ROBO
        fun byId(id: Int) = entries.getOrElse(id) { ROBO }
    }
}

class RoboZombie(type: EntityType<out RoboZombie>, level: Level) : PazZombie(type, level) {
    companion object {
        const val MISSILE_COOLDOWN_TIME = 320
        val TANK_TRANSFORMATION = SynchedEntityData.defineId(RoboZombie::class.java, EntityDataSerializers.BOOLEAN)
        val MISSILE_TIME_ID = SynchedEntityData.defineId(RoboZombie::class.java, EntityDataSerializers.INT)
        val MISSILE_COOLDOWN_ID = SynchedEntityData.defineId(RoboZombie::class.java, EntityDataSerializers.INT)
        val BASH_TIME_ID = SynchedEntityData.defineId(RoboZombie::class.java, EntityDataSerializers.INT)
        val DATA_VARIANT_ID = SynchedEntityData.defineId(RoboZombie::class.java, EntityDataSerializers.INT)
        private val SPEED_MODIFIER = AttributeModifier(uuid("transformed"), "plantz:transformed", 0.15, AttributeModifier.Operation.ADDITION)
    }
    val idleAnimation = AnimationState()
    val shootAnimation = AnimationState()
    val transformAnimation = AnimationState()
    private val walkGoal = NavigateToTargetGoal(this)
    private val tankGoal = NavigateToTargetGoal(this, keepAwayDistance = 3.0, alwaysFaceTarget = true)
    /** client side: where the treads point */
    var treadYaw = 0.0f
    var treadPitch = 0.0f
    private var ready = false
    var missileCooldown: Int
        get() = entityData.get(MISSILE_COOLDOWN_ID)
        set(value) = entityData.set(MISSILE_COOLDOWN_ID, value)
    /** At half health it turns into a tank. */
    var isTransformed: Boolean
        get() = entityData.get(TANK_TRANSFORMATION)
        set(value) { entityData.set(TANK_TRANSFORMATION, value); reassessNavigation() }
    var variant: RoboZombieVariant
        get() = RoboZombieVariant.byId(entityData.get(DATA_VARIANT_ID))
        set(value) = entityData.set(DATA_VARIANT_ID, value.ordinal)
    var missileTime: Int
        get() = entityData.get(MISSILE_TIME_ID)
        set(value) = entityData.set(MISSILE_TIME_ID, value)
    var bashTime: Int
        get() = entityData.get(BASH_TIME_ID)
        set(value) = entityData.set(BASH_TIME_ID, value)

    init {
        transformAnimation.start(-40) // starts at its end, so a fresh robot is already "transformed" to idle
        xpReward = 30
        ready = true
    }

    override fun getAmbientSound(): SoundEvent = PazSounds.get("entity.robo_zombie.ambient")
    override fun getHurtSound(source: DamageSource): SoundEvent = PazSounds.get("entity.robo_zombie.hurt")
    override fun getDeathSound(): SoundEvent = PazSounds.get("entity.robo_zombie.death")
    override fun getStepSound(): SoundEvent = joshxviii.plantz.PazSounds.newer("minecraft:entity.copper_golem.step", SoundEvents.COPPER_STEP) // 26.x copper golem step

    override fun defineSynchedData() {
        super.defineSynchedData()
        entityData.define(TANK_TRANSFORMATION, false)
        entityData.define(MISSILE_COOLDOWN_ID, MISSILE_COOLDOWN_TIME)
        entityData.define(MISSILE_TIME_ID, 0)
        entityData.define(BASH_TIME_ID, 0)
        entityData.define(DATA_VARIANT_ID, 0)
    }
    override fun addAdditionalSaveData(tag: CompoundTag) {
        super.addAdditionalSaveData(tag)
        tag.putBoolean("is_transformed", isTransformed); tag.putInt("missile_cooldown", missileCooldown); tag.putString("variant", variant.serializedName)
    }
    override fun readAdditionalSaveData(tag: CompoundTag) {
        super.readAdditionalSaveData(tag)
        isTransformed = tag.getBoolean("is_transformed")
        missileCooldown = if (tag.contains("missile_cooldown")) tag.getInt("missile_cooldown") else MISSILE_COOLDOWN_TIME
        variant = RoboZombieVariant.byName(tag.getString("variant"))
    }

    private fun reassessNavigation() {
        if (!ready) return
        transformAnimation.start(tickCount)
        if (level().isClientSide) return
        goalSelector.removeGoal(walkGoal)
        goalSelector.removeGoal(tankGoal)
        val speed = getAttribute(Attributes.MOVEMENT_SPEED)!!
        speed.removeModifier(SPEED_MODIFIER.id)
        if (isTransformed) speed.addTransientModifier(SPEED_MODIFIER)
        goalSelector.addGoal(3, if (isTransformed) tankGoal else walkGoal)
        updateNavigation()
    }
    override fun onSyncedDataUpdated(accessor: EntityDataAccessor<*>) {
        super.onSyncedDataUpdated(accessor)
        if (accessor == TANK_TRANSFORMATION && level().isClientSide) reassessNavigation()
    }

    override fun registerGoals() {
        super.registerGoals()
        goalSelector.addGoal(4, MeleeAttackActionGoal(this, actionDelay = 10,
            usePredicate = { bashTime <= 0 && missileTime <= 0 }, actionStartEffect = { bashTime = 1 }))
        goalSelector.addGoal(4, ProjectileAttackGoal(this,
            projectileFactory = { Missile(level(), this) },
            velocity = 0.9, attackRadius = 30f, leadShots = false, actionDelay = 19,
            soundEvent = { PazSounds.get("entity.robo_zombie.shoot") },
            usePredicate = { missileTime <= 0 && missileCooldown <= 0 },
            actionStartEffect = { missileTime = 1 },
            actionSuccessEffect = { missileCooldown = MISSILE_COOLDOWN_TIME + random.nextIntBetweenInclusive(10, 50) }))
    }
    override fun addBehaviourGoals() = addBehaviourGoalsNoMelee()
    override fun canEquipBalloons(): Boolean = false
    override fun canEquipDuckyInWater(): Boolean = false
    override fun canPickUpLoot(): Boolean = false
    override fun canClimbWalls(): Boolean = isTransformed
    override val holdsStill: Boolean get() = missileTime > 0
    override fun positionRider(passenger: Entity, move: Entity.MoveFunction) {
        if (!isTransformed) return super.positionRider(passenger, move)
        if (!hasPassenger(passenger)) return
        val a = (yBodyRot - 90) * Mth.DEG_TO_RAD
        move.accept(passenger, x + cos(a) * 0.25, y + passengersRidingOffset + passenger.myRidingOffset - 0.45, z + sin(a) * 0.25)
    }

    override fun tick() {
        super.tick()
        if (!level().isClientSide && health <= maxHealth * .5 && !isTransformed) isTransformed = true
        if (!isNoAi) updateAnimationState()
        if (missileCooldown > 0) --missileCooldown
    }
    private fun updateAnimationState() {
        idleAnimation.startIfStopped(0)
        if (missileTime > 0) {
            shootAnimation.startIfStopped(tickCount)
            if (missileTime++ > 60) { shootAnimation.stop(); missileTime = 0 }
        }
        if (bashTime > 0 || swinging) {
            actionAnimation.startIfStopped(tickCount)
            if (bashTime++ > 20) { actionAnimation.stop(); bashTime = 0 }
        }
    }
    override fun getTypeName(): Component =
        if (variant != RoboZombieVariant.ROBO) Component.translatable("entity.plantz.robo_zombie.variant.${variant.suffix}") else super.getTypeName()
    override fun onSpawnedFromItem() { if (variant == RoboZombieVariant.GENERAL) bossify() }
    override fun onBossified() { isTransformed = true; variant = RoboZombieVariant.GENERAL }
    override fun finalizeSpawn(level: ServerLevelAccessor, difficulty: DifficultyInstance, spawnReason: MobSpawnType,
                               groupData: SpawnGroupData?, tag: CompoundTag?): SpawnGroupData? {
        reassessNavigation()
        val data = super.finalizeSpawn(level, difficulty, spawnReason, groupData, tag)
        missileCooldown = MISSILE_COOLDOWN_TIME
        if (spawnReason != MobSpawnType.CONVERSION) setCanBreakDoors(true)
        return data
    }
}
// endregion

// region Engineer
class EngineerZombie(type: EntityType<out EngineerZombie>, level: Level) : PazZombie(type, level) {
    companion object {
        val BUILD_TIME_ID = SynchedEntityData.defineId(EngineerZombie::class.java, EntityDataSerializers.INT)
        const val BUILD_TIME = 60
    }
    var buildingTime: Int
        get() = entityData.get(BUILD_TIME_ID)
        set(value) = entityData.set(BUILD_TIME_ID, value)
    override fun defineSynchedData() { super.defineSynchedData(); entityData.define(BUILD_TIME_ID, 0) }
    override val holdsStill: Boolean get() = buildingTime > 0

    override fun registerGoals() {
        super.registerGoals()
        goalSelector.addGoal(1, AvoidEntityGoal(this, LivingEntity::class.java, 2f, 0.8, 1.0) { it is Player || it is Plant })
        goalSelector.addGoal(2, BuildBotGoal(this))
    }
    override fun addBehaviourGoals() = addBehaviourGoalsNoMelee()

    override fun tick() {
        super.tick()
        if (buildingTime > 0) {
            val at = calculateUpVector(90f, yRot).add(position())
            if (buildingTime < BUILD_TIME * .5) (level() as? ServerLevel)?.particle(ParticleTypes.CAMPFIRE_COSY_SMOKE, at, 1, 0.2, 0.2, 0.2, 0.01)
            actionAnimation.startIfStopped(tickCount)
            if (buildingTime++ > BUILD_TIME) { actionAnimation.stop(); buildingTime = 0 }
        } else actionAnimation.stop()
    }

    override fun getAmbientSound(): SoundEvent = PazSounds.get("entity.digger_zombie.ambient")
    override fun getHurtSound(source: DamageSource): SoundEvent = PazSounds.get("entity.digger_zombie.hurt")
    override fun getDeathSound(): SoundEvent = PazSounds.get("entity.digger_zombie.death")
    override fun finalizeSpawn(level: ServerLevelAccessor, difficulty: DifficultyInstance, spawnReason: MobSpawnType,
                               groupData: SpawnGroupData?, tag: CompoundTag?): SpawnGroupData? {
        val data = super.finalizeSpawn(level, difficulty, spawnReason, groupData, tag)
        setCanBreakDoors(true)
        setItemSlot(EquipmentSlot.OFFHAND, ItemStack(PazItems.BLUEPRINT.get()))
        setDropChance(EquipmentSlot.OFFHAND, 0.0f)
        return data
    }

    private class BuildBotGoal(val engineer: EngineerZombie) : Goal() {
        companion object { const val BUILD_DELAY_TIME = 75; const val MAX_BOTS = 2 }
        var buildTime = engineer.random.nextInt(20, 60)
        override fun canUse(): Boolean {
            if (engineer.buildingTime > 0) return true
            if (engineer.target?.isAlive != true || engineer.isDeadOrDying) return false
            // upstream: forNonCombat().range(16) over a box of 28
            return engineer.level().getEntitiesOfClass(ZombieRobot::class.java, engineer.boundingBox.inflate(28.0)) { it.isAlive && it.distanceTo(engineer) <= 16f }.size < MAX_BOTS
        }
        override fun tick() {
            if (--buildTime == 0) engineer.buildingTime = 1
            if (buildTime < -28) tryCreateBot()
        }
        private fun buildPos(): BlockPos {
            val a = (engineer.yRot + 90) * Mth.DEG_TO_RAD
            return BlockPos.containing(engineer.x + Mth.cos(a), engineer.y, engineer.z + Mth.sin(a))
        }
        private fun tryCreateBot() {
            val level = engineer.level() as? ServerLevel ?: return
            val pos = buildPos()
            val state = level.getBlockState(pos)
            if (!state.getCollisionShape(level, pos).isEmpty || state.fluidState.`is`(FluidTags.WATER) || level.getEntitiesOfClass(ZombieRobot::class.java, AABB(pos)).isNotEmpty()) return
            buildTime = BUILD_DELAY_TIME + engineer.random.nextInt(40)
            val type = listOf(PazEntities.ZOMBIE_TURRET, PazEntities.ELECTRO_TURRET, PazEntities.ZOMBIE_DRONE).random().get()
            val bot = type.create(level) as? ZombieRobot ?: return
            bot.moveTo(pos, engineer.yRot, 0.0f)
            bot.finalizeSpawn(level, level.getCurrentDifficultyAt(pos), MobSpawnType.REINFORCEMENT, joshxviii.plantz.raid.PazZombieGroupData(engineer.isFromRaid, isCountedTowardRaidHealth = false), null)
            bot.setRobotOwner(engineer)
            level.addFreshEntity(bot)
            level.gameEvent(GameEvent.ENTITY_PLACE, Vec3.atCenterOf(pos), GameEvent.Context.of(engineer))
        }
    }
}
// endregion

/** Unfinished upstream (experimental, eggs hidden unless enableExperimentalFeatures): holds a Sun Staff but has no attack yet. */
class RaZombie(type: EntityType<out RaZombie>, level: Level) : PazZombie(type, level) {
    init { xpReward = 20 }
    override fun addBehaviourGoals() = addBehaviourGoalsNoMelee()
    override fun finalizeSpawn(level: ServerLevelAccessor, difficulty: DifficultyInstance, spawnReason: MobSpawnType,
                               groupData: SpawnGroupData?, tag: CompoundTag?): SpawnGroupData? {
        val data = super.finalizeSpawn(level, difficulty, spawnReason, groupData, tag)
        setItemSlot(EquipmentSlot.MAINHAND, ItemStack(PazItems.SUN_STAFF.get()))
        setDropChance(EquipmentSlot.MAINHAND, 0.0f)
        return data
    }
}

/** Experimental upstream too: a rideable zombie goat. */
class ZombieGoat(type: EntityType<out ZombieGoat>, level: Level) : PazZombie(type, level) {
    init { xpReward = 0; ignoresFlag = true }
    override fun getAmbientSound(): SoundEvent = SoundEvents.GOAT_AMBIENT
    override fun getHurtSound(source: DamageSource): SoundEvent = SoundEvents.GOAT_HURT
    override fun getDeathSound(): SoundEvent = SoundEvents.GOAT_DEATH
    override fun getStepSound(): SoundEvent = SoundEvents.GOAT_STEP
    override fun updateControlFlags() = updateRiddenControlFlags()
    override fun handleAttributes(difficulty: Float) {}
    override fun canEquipBalloons(): Boolean = false
    override fun canEquipDuckyInWater(): Boolean = false
    override fun canPickUpLoot(): Boolean = false
    override fun canBreakDoors(): Boolean = false
    override fun canHoldItem(stack: ItemStack): Boolean = false
}
