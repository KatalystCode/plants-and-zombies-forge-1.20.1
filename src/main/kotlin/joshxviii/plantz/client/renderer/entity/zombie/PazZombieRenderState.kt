package joshxviii.plantz.client.renderer.entity.zombie

import joshxviii.plantz.entity.zombie.*
import net.minecraft.util.Mth
import net.minecraft.world.entity.AnimationState
import net.minecraft.world.entity.EquipmentSlot

/** 1.20.1 stand-in for upstream's PazZombieRenderState, filled from the entity each frame. */
open class PazZombieRenderState {
    @JvmField var ageInTicks: Float = 0f
    @JvmField var xRot: Float = 0f
    @JvmField var yRot: Float = 0f
    @JvmField var walkAnimationPos: Float = 0f
    @JvmField var walkAnimationSpeed: Float = 0f
    @JvmField var isBaby: Boolean = false

    var headOnly: Boolean = false
    var isFlying: Boolean = false
    /** upstream: headItem.isEmpty() && headEquipment.isEmpty() */
    var headEmpty: Boolean = true
    var emergeAnimationState: AnimationState = AnimationState(); private set
    var retreatAnimationState: AnimationState = AnimationState(); private set
    var floatAnimationState: AnimationState = AnimationState(); private set
    /** upstream: the species' own action animation (Disco summon, All-Star charge, Yeti bash, ...) */
    var actionAnimationState: AnimationState = AnimationState(); private set
    @JvmField var attackTime: Float = 0f
    var isAngry: Boolean = false
    @JvmField var isAggressive: Boolean = false
    @JvmField var speedValue: Float = 1f
    var ticksUsingItem: Int = 0
    var entity: PazZombie? = null; private set
    // Digger Zombie
    var tunnelAnimationState: AnimationState = AnimationState(); private set
    var isTunnelingUp: Boolean = true

    // Batch F
    var capeFlap = 0f; var capeLean = 0f; var capeLean2 = 0f
    @get:JvmName("isMainArmRight") var isMainArmRight = true
    var punchAnimationState = AnimationState(); private set
    var smashAnimationState = AnimationState(); private set
    var throwImpAnimationState = AnimationState(); private set
    var laserAttackAnimationState = AnimationState(); private set
    var rightPunchAnimationState = AnimationState(); private set
    var leftPunchAnimationState = AnimationState(); private set
    var transformAnimationState = AnimationState(); private set
    var idleAnimationState = AnimationState(); private set
    var shootAnimationState = AnimationState(); private set
    var teleportAnimationState = AnimationState(); private set
    var isAppearing = false
    var isTankTransformation = false
    var treadYaw = 0f; var treadPitch = 0f

    private fun extractCape(e: PazZombie, pt: Float) {
        val dx = Mth.lerp(pt.toDouble(), e.xCapeO, e.xCape) - Mth.lerp(pt.toDouble(), e.xo, e.x)
        val dy = Mth.lerp(pt.toDouble(), e.yCapeO, e.yCape) - Mth.lerp(pt.toDouble(), e.yo, e.y)
        val dz = Mth.lerp(pt.toDouble(), e.zCapeO, e.zCape) - Mth.lerp(pt.toDouble(), e.zo, e.z)
        val yaw = Mth.rotLerp(pt, e.yBodyRotO, e.yBodyRot) * Mth.DEG_TO_RAD
        val fx = Mth.sin(yaw).toDouble(); val fz = -Mth.cos(yaw).toDouble()
        capeLean = ((dx * fx + dz * fz) * 200).toFloat().coerceIn(0f, 150f)
        capeLean2 = ((dx * fz - dz * fx) * 200).toFloat().coerceIn(-20f, 20f)
        capeFlap = (dy * 20).toFloat().coerceIn(-6f, 32f) + Mth.sin(Mth.lerp(pt, e.walkDistO, e.walkDist) * 2f) * 32f * 0.3f * Mth.clamp(walkAnimationSpeed, 0f, 1f)
    }

    private fun extractTreads(e: RoboZombie, pt: Float) {
        if (!e.isTransformed) { e.treadYaw = 0f; e.treadPitch = 0f; return }
        val yaw = Mth.rotLerp(pt, e.yBodyRotO, e.yBodyRot)
        val dx = e.x - e.xo; val dy = e.y - e.yo; val dz = e.z - e.zo
        val distance = kotlin.math.sqrt(dx * dx + dy * dy + dz * dz)
        val moving = distance > 0.0
        val toward = (if (moving) Mth.wrapDegrees(-yaw + (kotlin.math.atan2(dz, dx) * Mth.RAD_TO_DEG).toFloat() - 90f) else (yaw - e.yBodyRotO) * 2) * Mth.DEG_TO_RAD
        fun turn(t: Float, from: Float, to: Float) = from + t * (Mth.wrapDegrees((to - from) * Mth.RAD_TO_DEG) * Mth.DEG_TO_RAD)
        e.treadYaw = turn(pt * if (moving) 0.095f else 0.05f, e.treadYaw, toward)
        e.treadPitch = turn(pt * 0.085f, e.treadPitch, if (moving) -Mth.sin((dy / distance).toFloat()) else 0f)
    }

    fun extract(entity: PazZombie, limbSwing: Float, limbSwingAmount: Float, ageInTicks: Float, netHeadYaw: Float, headPitch: Float) {
        this.ageInTicks = ageInTicks
        this.xRot = headPitch
        this.yRot = netHeadYaw
        this.walkAnimationPos = limbSwing
        this.walkAnimationSpeed = limbSwingAmount
        this.isBaby = entity.isBaby
        this.isFlying = entity.isFlying
        this.headEmpty = entity.getItemBySlot(EquipmentSlot.HEAD).isEmpty
        emergeAnimationState = entity.emergeAnimation
        retreatAnimationState = entity.retreatAnimation
        floatAnimationState = entity.floatAnimation
        actionAnimationState = entity.actionAnimation
        this.entity = entity
        isAggressive = entity.isAggressive
        ticksUsingItem = entity.ticksUsingItem
        speedValue = if (entity.fallFlyingTicks > 4) (entity.deltaMovement.lengthSqr() / 0.2).toFloat().let { it * it * it }.coerceAtLeast(1f) else 1f
        if (entity is joshxviii.plantz.entity.zombie.DiggerZombie) {
            tunnelAnimationState = entity.tunnelAnimation
            isTunnelingUp = entity.tunnelTime > joshxviii.plantz.entity.zombie.DiggerZombie.TUNNELING_DURATION * 0.5
        }
        val pt = net.minecraft.client.Minecraft.getInstance().frameTime
        isMainArmRight = entity.mainArm == net.minecraft.world.entity.HumanoidArm.RIGHT
        when (entity) {
            is Gargantuar -> { punchAnimationState = entity.punchAttackAnimation; smashAnimationState = entity.smashAttackAnimation; throwImpAnimationState = entity.throwImpAnimation }
            is SuperBrainz -> { extractCape(entity, pt); laserAttackAnimationState = entity.laserAttackAnimation; rightPunchAnimationState = entity.rightPunchAnimation; leftPunchAnimationState = entity.leftPunchAnimation }
            is ElectricSlide -> extractCape(entity, pt)
            is RoboZombie -> {
                extractTreads(entity, pt); treadYaw = entity.treadYaw; treadPitch = entity.treadPitch
                isTankTransformation = entity.isTransformed
                transformAnimationState = entity.transformAnimation; idleAnimationState = entity.idleAnimation; shootAnimationState = entity.shootAnimation
            }
            is BaronVonBats -> {
                teleportAnimationState = entity.teleportAnimation; transformAnimationState = entity.transformAnimation
                isAppearing = entity.teleportTime > BaronVonBats.TELEPORT_DURATION / 2
            }
            else -> {}
        }
        attackTime = entity.getAttackAnim(net.minecraft.client.Minecraft.getInstance().frameTime)
        isAngry = (entity as? joshxviii.plantz.entity.zombie.NewspaperZombie)?.isAngry() ?: false
    }
}
