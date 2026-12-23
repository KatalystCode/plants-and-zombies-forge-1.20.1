package joshxviii.plantz.client.renderer.entity.plant

import joshxviii.plantz.ai.PlantState
import joshxviii.plantz.entity.plant.Plant
import net.minecraft.world.entity.AnimationState
import net.minecraft.world.entity.EntityType

/**
 * 1.20.1 stand-in for upstream's PlantRenderState (26.x render states). Filled from the entity every frame, so upstream
 * model code (state.ageInTicks, state.xRot, state.getIdleAnimationState(), ...) runs unchanged.
 * Animation states point at the entity's own objects (26.x copies them; same result).
 */
open class PlantRenderState {
    companion object { const val TEXTURE_PATH = "textures/entity/plant" }

    // LivingEntityRenderState fields that upstream Java reads directly
    @JvmField var ageInTicks: Float = 0f
    @JvmField var xRot: Float = 0f          // head pitch
    @JvmField var yRot: Float = 0f          // net head yaw
    @JvmField var bodyRot: Float = 0f       // body yaw in the world
    @JvmField var walkAnimationPos: Float = 0f
    @JvmField var walkAnimationSpeed: Float = 0f
    @JvmField var isBaby: Boolean = false
    @JvmField var isInWater: Boolean = false
    @JvmField var deathTime: Float = 0f
    @JvmField var entityType: EntityType<*>? = null

    var cooldown: Int = 0
    var isAsleep: Boolean = false
    var damagedAmount: Float = 0f
    var customName: String = ""
    var plantState: PlantState = PlantState.IDLE
    var useSpecialAction: Boolean = false
    var swelling: Float = 0f
    var isRolling: Boolean = false
    val rollRotation: org.joml.Quaternionf = org.joml.Quaternionf()
    var initAnimationState: AnimationState = AnimationState(); private set
    var idleAnimationState: AnimationState = AnimationState(); private set
    var actionAnimationState: AnimationState = AnimationState(); private set
    var coolDownAnimationState: AnimationState = AnimationState(); private set
    var specialAnimation: AnimationState = AnimationState(); private set
    var sleepAnimationState: AnimationState = AnimationState(); private set
    var bounceAnimationState: AnimationState = AnimationState(); private set

    /** Upstream PumpkinArmorLayer: the worn pumpkin only shares the wearer's idle and sleep animation. */
    fun extractPumpkin(wearer: Plant, ageInTicks: Float) {
        this.ageInTicks = ageInTicks
        this.isAsleep = wearer.isAsleep
        this.plantState = PlantState.IDLE
        idleAnimationState = wearer.idleAnimationState
        sleepAnimationState = wearer.sleepAnimationState
    }

    fun extract(entity: Plant, limbSwing: Float, limbSwingAmount: Float, ageInTicks: Float, netHeadYaw: Float, headPitch: Float) {
        this.ageInTicks = ageInTicks
        this.xRot = headPitch
        this.yRot = netHeadYaw
        this.bodyRot = net.minecraft.util.Mth.rotLerp(net.minecraft.client.Minecraft.getInstance().frameTime, entity.yBodyRotO, entity.yBodyRot)
        this.walkAnimationPos = limbSwing
        this.walkAnimationSpeed = limbSwingAmount
        this.isBaby = entity.isBaby
        this.isInWater = entity.isInWater
        this.deathTime = entity.deathTime.toFloat()
        this.entityType = entity.type
        this.cooldown = entity.cooldown
        this.isAsleep = entity.isAsleep
        this.damagedAmount = entity.damagedPercent
        this.customName = entity.customName?.string ?: ""
        this.plantState = entity.state
        this.useSpecialAction = when (entity) {
            is joshxviii.plantz.entity.plant.BonkChoy -> entity.useUppercut
            is joshxviii.plantz.entity.plant.Chomper -> entity.isChewing
            is joshxviii.plantz.entity.plant.Citron -> entity.rolling
            else -> false
        }
        this.swelling = if (entity is joshxviii.plantz.entity.plant.ExplosivePlant) entity.getSwelling(net.minecraft.client.Minecraft.getInstance().frameTime) else 0f
        this.isRolling = entity.rolling
        this.rollRotation.set(entity.rollRotation)
        initAnimationState = entity.initAnimationState
        idleAnimationState = entity.idleAnimationState
        actionAnimationState = entity.actionAnimationState
        coolDownAnimationState = entity.coolDownAnimationState
        specialAnimation = entity.specialAnimation
        sleepAnimationState = entity.sleepAnimationState
        bounceAnimationState = entity.bounceAnimation
    }
}
