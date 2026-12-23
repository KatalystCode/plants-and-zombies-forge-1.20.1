package joshxviii.plantz.entity.plant

import joshxviii.plantz.PazDamageTypes
import joshxviii.plantz.PazSounds
import joshxviii.plantz.ai.goal.BeamAttackGoal
import joshxviii.plantz.ai.goal.NavigateToTargetGoal
import joshxviii.plantz.applyImpulse
import joshxviii.plantz.item.GardeningGloveItem
import joshxviii.plantz.particles.PazParticleTypes
import joshxviii.plantz.particles.TintedParticleOptions
import net.minecraft.nbt.CompoundTag
import net.minecraft.network.syncher.EntityDataAccessor
import net.minecraft.network.syncher.EntityDataSerializers
import net.minecraft.network.syncher.SynchedEntityData
import net.minecraft.server.level.ServerLevel
import net.minecraft.world.InteractionHand
import net.minecraft.world.entity.AnimationState
import net.minecraft.world.entity.EntityType
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.entity.ai.attributes.AttributeModifier
import net.minecraft.world.entity.ai.attributes.Attributes
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal
import net.minecraft.world.entity.monster.Enemy
import net.minecraft.world.entity.monster.Zombie
import net.minecraft.world.entity.player.Player
import net.minecraft.world.item.ItemStack
import net.minecraft.world.level.Level
import net.minecraft.world.phys.Vec3
import java.util.UUID

// Ports of upstream entity/plant/{Citron, RoyalSunflower}.kt. Both are only in the creative tab with experimental features on, as upstream.

/** Both walk around and shoot a beam from the side of their head. */
abstract class BeamPlant(type: EntityType<out Plant>, level: Level) : Plant(type, level) {
    override fun canWalk(): Boolean = true
    protected fun beamGoal(delay: Int, color: Int, width: Float, sound: Boolean) = BeamAttackGoal(this, beamRange = 32.0, beamWidth = 1.5, actionDelay = delay,
        damageType = PazDamageTypes.ENERGY, particleFactory = { startPos, endPos ->
            if (sound) playSound(PazSounds.get("entity.super_brainz.lazer"))
            val level = level() as? ServerLevel
            if (level != null) {
                val from: Vec3 = calculateUpVector(xRot + 95, yHeadRot + 25).scale(0.9).add(startPos)
                level.sendParticles(PazParticleTypes.beam(endPos.offsetRandom(random, .25f), color, width, 12), from.x, from.y, from.z, 1, 0.0, 0.0, 0.0, 0.0)
                level.sendParticles(TintedParticleOptions(PazParticleTypes.NUKE_SMOKE.get(), color, 0.1f), endPos.x, endPos.y, endPos.z, 3, 0.0, 0.0, 0.0, 0.0)
                level.sendParticles(PazParticleTypes.POP.get(), endPos.x, endPos.y, endPos.z, 6, 0.1, 0.1, 0.1, 0.0)
            }
        })
    protected fun beamTargets() = NearestAttackableTargetGoal(this, LivingEntity::class.java, 5, true, false) { target ->
        target !is Plant && (target is Zombie || (target is Enemy && isTame) || (target is Player && !isTame))
    }
}

/** Walks on its legs, or rolls as a ball once hit with the gardening glove. */
class Citron(type: EntityType<out Plant>, level: Level) : BeamPlant(type, level) {
    companion object {
        val BALL_TRANSFORMATION: EntityDataAccessor<Boolean> = SynchedEntityData.defineId(Citron::class.java, EntityDataSerializers.BOOLEAN)
        private val SPEED_MODIFIER = AttributeModifier(UUID.nameUUIDFromBytes("plantz:transformed".toByteArray()), "plantz:transformed", 0.1, AttributeModifier.Operation.ADDITION)
        const val BEAM_COLOR = 0xEE9933
    }
    val transformAnimation = AnimationState()
    private val walkGoal = NavigateToTargetGoal(this)
    private val ballGoal = NavigateToTargetGoal(this, keepAwayDistance = 8.0, alwaysFaceTarget = false)
    private var transformed = false

    override fun attackedWithGlove(attacker: LivingEntity, item: ItemStack, hand: InteractionHand) {
        rolling = true
        val look = attacker.lookAngle
        applyImpulse(look.x, 0.0, look.z, pow = 0.35f, uncertainty = 0.1f, ignoreResistance = true)
        GardeningGloveItem.hurtAndDropPlant(item, attacker, hand)
    }
    override fun registerGoals() {
        super.registerGoals()
        goalSelector.addGoal(4, beamGoal(13, BEAM_COLOR, 0.2f, sound = true))
        targetSelector.addGoal(4, beamTargets())
    }
    override fun defineSynchedData() {
        super.defineSynchedData()
        entityData.define(BALL_TRANSFORMATION, false)
    }
    override fun readAdditionalSaveData(tag: CompoundTag) {
        super.readAdditionalSaveData(tag)
        reassessNavigation()
    }
    /** 26.x STEP_HEIGHT modifier of +1 while transformed */
    override fun maxUpStep(): Float = super.maxUpStep() + if (transformed) 1f else 0f
    fun reassessNavigation() {
        transformAnimation.start(tickCount)
        goalSelector.removeGoal(walkGoal)
        goalSelector.removeGoal(ballGoal)
        transformed = rolling
        val speed = getAttribute(Attributes.MOVEMENT_SPEED)!!
        if (rolling) {
            if (!speed.hasModifier(SPEED_MODIFIER)) speed.addTransientModifier(SPEED_MODIFIER)
            goalSelector.addGoal(3, ballGoal)
        } else {
            speed.removeModifier(SPEED_MODIFIER)
            goalSelector.addGoal(3, walkGoal)
        }
    }
    override fun onSyncedDataUpdated(accessor: EntityDataAccessor<*>) {
        super.onSyncedDataUpdated(accessor)
        if (accessor == BALL_TRANSFORMATION) reassessNavigation()
    }
}

/** Four blocks tall, 450 health. */
class RoyalSunflower(type: EntityType<out Plant>, level: Level) : BeamPlant(type, level) {
    companion object { const val BEAM_COLOR = 0xFFFF00 }
    override fun registerGoals() {
        super.registerGoals()
        goalSelector.addGoal(4, beamGoal(10, BEAM_COLOR, 1.2f, sound = false))
        goalSelector.addGoal(3, NavigateToTargetGoal(this, keepAwayDistance = 8.0, alwaysFaceTarget = false))
        targetSelector.addGoal(4, beamTargets())
    }
}
