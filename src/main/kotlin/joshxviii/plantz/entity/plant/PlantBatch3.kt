package joshxviii.plantz.entity.plant

import joshxviii.plantz.PazDamageTypes
import joshxviii.plantz.PazEffects
import joshxviii.plantz.PazEntities
import joshxviii.plantz.PazSounds
import joshxviii.plantz.ai.goal.ActionGoal
import joshxviii.plantz.ai.goal.MeleeAttackActionGoal
import joshxviii.plantz.ai.goal.ProjectileAttackGoal
import joshxviii.plantz.entity.projectile.WaterSpore
import joshxviii.plantz.hasSameRootOwner
import joshxviii.plantz.item.PazItems
import joshxviii.plantz.particles.PazParticleTypes
import joshxviii.plantz.pazResource
import net.minecraft.core.particles.BlockParticleOption
import net.minecraft.core.particles.DustParticleOptions
import net.minecraft.core.particles.ParticleTypes
import net.minecraft.nbt.CompoundTag
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket
import net.minecraft.network.syncher.EntityDataAccessor
import net.minecraft.network.syncher.EntityDataSerializers
import net.minecraft.network.syncher.SynchedEntityData
import net.minecraft.server.level.ServerLevel
import net.minecraft.server.level.ServerPlayer
import net.minecraft.sounds.SoundEvents
import net.minecraft.tags.FluidTags
import net.minecraft.util.Mth
import net.minecraft.world.damagesource.DamageSource
import net.minecraft.world.effect.MobEffectInstance
import net.minecraft.world.entity.AreaEffectCloud
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.EntityType
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.entity.ai.attributes.Attributes
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal
import net.minecraft.world.entity.item.ItemEntity
import net.minecraft.world.entity.monster.Creeper
import net.minecraft.world.entity.monster.Enemy
import net.minecraft.world.entity.monster.Zombie
import net.minecraft.world.entity.player.Player
import net.minecraft.world.level.Level
import net.minecraft.world.level.block.state.BlockState
import net.minecraft.world.level.storage.loot.LootParams
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets
import net.minecraft.world.level.storage.loot.parameters.LootContextParams
import net.minecraft.world.phys.Vec3
import org.joml.Vector3f
import kotlin.math.sqrt

/** Batch E plants. Ports of upstream entity/plant/{Marigold,HypnoShroom,SeaShroom,TangleKelp,GraveBuster,Pumpkin}.kt. */

enum class MarigoldColor {
    NONE, ORANGE, MAGENTA, LIGHT_BLUE, YELLOW, LIME, PINK, GRAY, LIGHT_GRAY, CYAN, PURPLE, BLUE, BROWN, GREEN, RED, BLACK, WHITE, RAINBOW;
    val title: String get() = name.lowercase()
    companion object { fun fromName(name: String?): MarigoldColor = entries.firstOrNull { it.title == name } ?: NONE
        fun seedPackets(): List<net.minecraft.world.item.ItemStack> = entries.drop(1).map { c -> joshxviii.plantz.item.SeedPacketItem.stackFor(joshxviii.plantz.PazEntities.MARIGOLD.get(), CompoundTag().also { it.putString("color", c.title) }) }
    }
}

class Marigold(type: EntityType<out Plant>, level: Level) : Plant(type, level) {
    companion object {
        const val REQUIRED_SUN = 32
        val MARIGOLD_COLOR: EntityDataAccessor<Int> = SynchedEntityData.defineId(Marigold::class.java, EntityDataSerializers.INT)
    }
    var color: MarigoldColor
        get() = MarigoldColor.entries.getOrElse(entityData.get(MARIGOLD_COLOR)) { MarigoldColor.NONE }
        set(value) = entityData.set(MARIGOLD_COLOR, value.ordinal)

    override fun defineSynchedData() { super.defineSynchedData(); entityData.define(MARIGOLD_COLOR, 0) }
    override fun addAdditionalSaveData(tag: CompoundTag) { super.addAdditionalSaveData(tag); tag.putString("color", color.title) }
    override fun readAdditionalSaveData(tag: CompoundTag) { super.readAdditionalSaveData(tag); color = MarigoldColor.fromName(tag.getString("color")) }
    override fun saveRetainedData(tag: CompoundTag) {
        super.saveRetainedData(tag)
        if (color != MarigoldColor.NONE) tag.putString("color", color.title)
    }
    override fun attackGoals() {}
    override fun getTypeName(): net.minecraft.network.chat.Component =
        if (color != MarigoldColor.NONE) net.minecraft.network.chat.Component.translatable("entity.plantz.marigold.color.${color.title}") else super.getTypeName()
    override fun sunRequiredForSeeds(): Int = REQUIRED_SUN
    override fun tick() {
        super.tick()
        if (tickCount % 25 == 0 && isGrowingSeeds) {
            val amount = Mth.floor(receivedSun / REQUIRED_SUN.toFloat() * 10)
            if (amount > 0) addParticlesAroundSelf(ParticleTypes.FIREWORK, amount = amount - 1..amount + 1, horizontalSpreadScale = 0.1, height = 0f, speed = 0.05)
        }
    }
}

class HypnoShroom(type: EntityType<out Plant>, level: Level) : Plant(type, level) {
    override fun attackGoals() {}
    override fun actuallyHurt(source: DamageSource, amount: Float) {
        super.actuallyHurt(source, amount)
        val attacker = source.entity
        if (isAsleep || attacker !is LivingEntity || attacker.isInvulnerable) return
        addParticlesAroundSelf(PazParticleTypes.HYPNO_SPORE.get(), amount = 45..50, horizontalSpreadScale = 0.6, verticalSpreadScale = 0.6, height = 0.6f)
        attacker.addEffect(MobEffectInstance(PazEffects.HYPNOTIZE.get(), 800, 0))
        if (attacker.type == joshxviii.plantz.PazEntities.DISCO_ZOMBIE.get()) joshxviii.plantz.PazCriteria.DISCO_HYPNO.trigger(owner)
        playSound(PazSounds.get("event.mob_effect.hypnotized"))
    }
    override fun die(source: DamageSource) {
        super.die(source)
        if (!isAsleep && !level().isClientSide) spawnHypnosisCloud()
    }
    private fun spawnHypnosisCloud() {
        val cloud = AreaEffectCloud(level(), x, y + 0.1, z)
        cloud.radius = 2.5f
        cloud.setRadiusOnUse(-0.5f)
        cloud.setWaitTime(10)
        cloud.duration = 300
        cloud.particle = PazParticleTypes.HYPNO_SPORE.get()
        cloud.setRadiusPerTick(-cloud.radius / cloud.duration.toFloat())
        // 26.x setPotionDurationScale(0.25): 1.20.1 clouds apply added effects at full length
        cloud.addEffect(MobEffectInstance(PazEffects.HYPNOTIZE.get(), 250, 0))
        level().addFreshEntity(cloud)
    }
}

class SeaShroom(type: EntityType<out Plant>, level: Level) : Plant(type, level) {
    override fun registerGoals() {
        super.registerGoals()
        this.goalSelector.addGoal(2, ProjectileAttackGoal(usingEntity = this, projectileFactory = { WaterSpore(level(), this) }))
        this.targetSelector.addGoal(4, NearestAttackableTargetGoal(this, LivingEntity::class.java, 5, true, false) { target ->
            target !is Plant && target !is Creeper && (target is Zombie || (target is Enemy && isTame))
        })
    }
    override fun canSurviveOn(block: BlockState): Boolean = block.`is`(FARMABLE) || safeGetBlockState(blockPosition()).fluidState.`is`(FluidTags.WATER)
}

class TangleKelp(type: EntityType<out Plant>, level: Level) : Plant(type, level) {
    companion object {
        const val SCALE = 1.25f
        val TANGLE_TIME_ID: EntityDataAccessor<Int> = SynchedEntityData.defineId(TangleKelp::class.java, EntityDataSerializers.INT)
    }
    var tangleTime: Int
        get() = this.entityData.get(TANGLE_TIME_ID)
        set(value) = this.entityData.set(TANGLE_TIME_ID, value)

    override fun defineSynchedData() { super.defineSynchedData(); entityData.define(TANGLE_TIME_ID, 0) }
    override fun isPushable(): Boolean = false
    override fun canSurviveOn(block: BlockState): Boolean = block.`is`(FARMABLE) || safeGetBlockState(blockPosition()).fluidState.`is`(FluidTags.WATER)

    override fun tick() {
        super.tick()
        if (level() !is ServerLevel || tangleTime <= 0) return
        tangleTime--
        val target = target ?: return
        if (target.isAlive && canTargetBePulled(target)) applyTanglePull(target)
    }

    /** Thorny: hurts whatever swims into it, once a second. */
    override fun doPush(entity: Entity) {
        if (isGrowingSeeds || entity is Plant || (entity is Player && isTame) || this.hasSameRootOwner(entity)) return
        if (level().isClientSide || tickCount % 20 != 0) return
        entity.hurt(PazDamageTypes.source(level(), PazDamageTypes.PLANT, this, this), getAttributeValue(Attributes.ATTACK_DAMAGE).toFloat())
    }

    override fun registerGoals() {
        super.registerGoals()
        this.goalSelector.addGoal(1, TangleKelpAttackGoal(this))
        this.targetSelector.addGoal(4, NearestAttackableTargetGoal(this, LivingEntity::class.java, 5, true, false) { target ->
            target !is Plant && (target is Zombie || (target is Enemy && isTame) || (target is Player && !isTame))
        })
    }

    private fun canTargetBePulled(target: LivingEntity): Boolean {
        if (hurtTime > 0 || target is Plant || (target is Player && isTame) || hasSameRootOwner(target)) return false
        val other = target.lastHurtByMob
        if (other is TangleKelp && other != this) { this.target = null; return false }
        val range = getAttributeValue(Attributes.FOLLOW_RANGE)
        return distanceToSqr(target) <= range * range && distanceToSqr(target) > 1
    }

    private fun applyTanglePull(target: LivingEntity) {
        val level = level() as? ServerLevel ?: return
        val pull = Vec3(x, y + bbHeight * 0.5, z).subtract(target.x, target.y + target.bbHeight * 0.5, target.z)
        val distSqr = pull.lengthSqr()
        if (distSqr <= 1.0E-4) return
        val direction = pull.scale(1.0 / sqrt(distSqr)).scale(Mth.clamp(0.35 / distSqr, 0.005, 0.03))
        target.addDeltaMovement(direction)
        if (target is ServerPlayer) target.connection.send(ClientboundSetEntityMotionPacket(target))
        target.hasImpulse = true
        target.checkSlowFallDistance()
        if (tickCount % 4 == 0) level.sendParticles(joshxviii.plantz.particles.PazParticleTypes.arc(
            Vec3(target.getRandomX(0.2), target.randomY, target.getRandomZ(0.2)), 0x354023, 0.12f), x + direction.x, eyeY, z + direction.z, 1, 0.0, 0.0, 0.0, 0.0)
    }

    class TangleKelpAttackGoal(private val kelp: TangleKelp) : MeleeAttackActionGoal(
        usingEntity = kelp, cooldownTime = 60, actionDelay = 10, damageType = PazDamageTypes.PLANT_CHOMP, actionPredicate = { kelp.tangleTime <= 0 },
    ) {
        override fun doAction(): Boolean {
            val success = super.doAction()
            if (success) {
                kelp.playSound(joshxviii.plantz.PazSounds.newer("minecraft:entity.creaking.activate", SoundEvents.CAVE_VINES_PLACE), 1f, 0.6f) // 26.x CREAKING_ACTIVATE
                kelp.tangleTime = 140 + kelp.random.nextInt(-10, 20)
                kelp.target?.addEffect(MobEffectInstance(PazEffects.TANGLED.get(), 80, 0), kelp)
            }
            return success
        }
    }
}

class GraveBuster(type: EntityType<out Plant>, level: Level) : Plant(type, level) {
    override fun registerGoals() {
        super.registerGoals()
        this.goalSelector.addGoal(1, BustGraveGoal(this))
    }
    override fun attackGoals() {}
    override fun canSurviveOn(block: BlockState): Boolean = super.canSurviveOn(block) || block.`is`(PazItems.GRAVESTONE.get())
    override fun tick() {
        super.tick()
        val level = level() as? ServerLevel ?: return
        if (cooldown != -1) return
        if (tickCount % 9 == 0) playSound(SoundEvents.DEEPSLATE_BRICKS_HIT)
        if (tickCount % 2 == 0) level.sendParticles(BlockParticleOption(ParticleTypes.BLOCK, level.getBlockState(blockPosition().below())),
            x, y, z, 10, 0.2, 0.0, 0.2, 0.4)
    }

    class BustGraveGoal(private val buster: GraveBuster) : ActionGoal(buster, actionDelay = 37) {
        override fun canUse(): Boolean = buster.isAlive && buster.isTame && !(buster.isAsleep || buster.isGrowingSeeds)
        override fun canDoAction(): Boolean = buster.getBlockBelow().`is`(PazItems.GRAVESTONE.get())
        override fun doAction(): Boolean {
            val level = buster.level() as? ServerLevel ?: return false
            val below = buster.blockPosition().below()
            buster.discard()
            if (!level.getBlockState(below).`is`(PazItems.GRAVESTONE.get())) return false
            level.destroyBlock(below, false, buster)
            val params = LootParams.Builder(level).withParameter(LootContextParams.ORIGIN, buster.position()).create(LootContextParamSets.CHEST)
            val table = level.server.lootData.getLootTable(pazResource("chests/gravestone_treasure"))
            table.getRandomItems(params).forEach { level.addFreshEntity(ItemEntity(level, buster.x, buster.y - 1.0, buster.z, it)) }
            joshxviii.plantz.PazCriteria.GRAVE_BUSTER_BUST.trigger(buster.owner)
            return true
        }
    }
}

class Pumpkin(type: EntityType<out Plant>, level: Level) : Plant(type, level) {
    override fun attackGoals() {}
    override fun canLookAround(): Boolean = false
    override fun canSurviveOn(block: BlockState): Boolean = true
    override fun isPickable(): Boolean = super.isPickable() && !isAttached()
}
