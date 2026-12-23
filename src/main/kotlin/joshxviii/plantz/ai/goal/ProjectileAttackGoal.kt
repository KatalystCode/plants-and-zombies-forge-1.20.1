package joshxviii.plantz.ai.goal

import joshxviii.plantz.PazSounds
import joshxviii.plantz.entity.plant.Plant
import joshxviii.plantz.entity.projectile.PazProjectile
import net.minecraft.server.level.ServerLevel
import net.minecraft.sounds.SoundEvent
import net.minecraft.util.Mth
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.PathfinderMob
import net.minecraft.world.entity.ai.attributes.Attributes
import net.minecraft.world.entity.projectile.Projectile
import net.minecraft.world.phys.Vec3
import java.util.function.Predicate
import joshxviii.plantz.entity.getHeldBalloons
import kotlin.math.atan
import kotlin.math.sqrt

/**
 * Upstream ai/goal/ProjectileAttackGoal.kt. 1.20.1 changes: Projectile.spawnProjectile -> addFreshEntity,
 * entity.gravity -> PazProjectile.gravityOf, knownSpeed -> deltaMovement.
 */
class ProjectileAttackGoal(
    usingEntity: PathfinderMob,
    cooldownTime: Int = 20,
    actionDelay: Int = 0,
    actionStartEffect: () -> Unit = {},
    actionSuccessEffect: () -> Unit = {},
    actionEndEffect: () -> Unit = {},
    actionPredicate: Predicate<PathfinderMob> = Predicate { true },
    delayedEffectDelay: Int = 0,
    delayedEffect: () -> Unit = {},
    val usePredicate: Predicate<PathfinderMob> = Predicate { true },
    val projectileFactory: () -> Entity,
    val velocity: Double = 0.9,
    val inaccuracy: Float = 0.8f,
    val attackRadius: Float = usingEntity.attributes.getValue(Attributes.FOLLOW_RANGE).toFloat(),
    val useHighArc: Boolean = false,
    val soundEvent: (() -> SoundEvent)? = { PazSounds.PROJECTILE_SHOOT },
    val leadShots: Boolean = true,
    val aimAtBalloons: Boolean = false,
) : ActionGoal(usingEntity, cooldownTime, actionDelay, actionStartEffect, actionSuccessEffect, actionEndEffect, actionPredicate, delayedEffectDelay, delayedEffect) {
    var distanceSqr: Double = 0.0

    override fun canUse(): Boolean = (
        usingEntity.target?.isAlive == true
            && !(usingEntity is Plant && (usingEntity.isAsleep || usingEntity.isGrowingSeeds))
    )

    override fun stop() {
        super.stop()
        usingEntity.isAggressive = false
        usingEntity.target = null
        usingEntity.releaseUsingItem()
        usingEntity.stopUsingItem()
    }

    override fun canDoAction(): Boolean {
        val target = usingEntity.target ?: return false
        if (!target.isAlive) return false
        if (!usePredicate.test(usingEntity)) return false
        distanceSqr = usingEntity.distanceToSqr(target)
        usingEntity.lookControl.setLookAt(target, 30f, 30f)
        usingEntity.isAggressive = true
        return distanceSqr <= (attackRadius * attackRadius)
    }

    override fun tick() {
        super.tick()
        usingEntity.target?.let { usingEntity.lookControl.setLookAt(it, 30.0f, 30.0f) }
    }

    override fun doAction(): Boolean {
        var target: Entity = usingEntity.target ?: return false
        if (aimAtBalloons) target.getHeldBalloons().firstOrNull()?.let { target = it }
        val level = usingEntity.level() as ServerLevel
        val projectile = projectileFactory()

        val targetPosNow = Vec3(target.x - projectile.x, target.boundingBox.minY + (target.bbHeight * 0.5) - projectile.y, target.z - projectile.z)
        val distanceRatio = (targetPosNow.horizontalDistance() / attackRadius).coerceIn(0.0, 1.0)
        val finalVel = if (useHighArc) Mth.lerp(distanceRatio, velocity * 0.45, velocity) else velocity
        val g = PazProjectile.gravityOf(projectile)

        val targetPos = calculateMovingTargetPosition(target, projectile, finalVel, g)
        val arcs = calculateMotionArcs(targetPos, g, finalVel)
        if (arcs == null) { // lose target if unreachable (projectile was never added to the world)
            usingEntity.target = null
            return false
        }
        val finalAngle = if (useHighArc) arcs.first else arcs.second
        val horizDist = targetPos.horizontalDistance()
        val horizComp = Mth.cos(finalAngle.toFloat())
        val shootX = (targetPos.x / horizDist * horizComp)
        val shootY = Mth.sin(finalAngle.toFloat()).toDouble()
        val shootZ = (targetPos.z / horizDist * horizComp)

        if (projectile is Projectile) projectile.shoot(shootX, shootY, shootZ, finalVel.toFloat(), inaccuracy)
        else projectile.deltaMovement = Vec3(shootX, shootY, shootZ).normalize().scale(finalVel)
        // 1.20.1: addFreshEntity sends the spawn packet right away, so velocity must already be set (26.x
        // Projectile.spawnProjectile shoots first, then adds). Adding first = client copy sits still -> invisible.
        level.addFreshEntity(projectile)

        soundEvent?.let { usingEntity.playSound(it(), 0.7f, 0.4f / (usingEntity.random.nextFloat() * 0.4f + 0.8f)) }
        return true
    }

    private fun calculateMovingTargetPosition(target: Entity, projectile: Entity, v: Double, gravity: Double): Vec3 {
        val basePos = Vec3(target.x - projectile.x, target.boundingBox.minY + (target.bbHeight * 0.5) - projectile.y, target.z - projectile.z)
        val targetVel = Vec3(target.x - target.xo, 0.0, target.z - target.zo) // 26.x knownSpeed
        if (!leadShots || targetVel.lengthSqr() <= 0.000001) return basePos
        val g = gravity.coerceAtLeast(0.000001)
        var predicted = basePos
        repeat(4) {
            val arcs = calculateMotionArcs(predicted, g, v) ?: return predicted
            val angle = if (useHighArc) arcs.first else arcs.second
            val horizontalSpeed = v * Mth.cos(angle.toFloat())
            if (horizontalSpeed <= 0.000001) return predicted
            val flightTime = predicted.horizontalDistance() / horizontalSpeed
            predicted = basePos.add(targetVel.scale(flightTime))
        }
        return predicted
    }

    companion object {
        /** High-arc (steeper) and low-arc (flatter) elevation angles (radians) to hit targetPos. Verbatim from upstream. */
        fun calculateMotionArcs(targetPos: Vec3, grav: Double, velocity: Double): Pair<Double, Double>? {
            val g = grav.coerceAtLeast(0.000001)
            val horizDist = sqrt(targetPos.x * targetPos.x + targetPos.z * targetPos.z)
            if (horizDist <= 0f) return null
            val v2 = velocity * velocity
            var discriminant = v2 * v2 - g * (g * horizDist * horizDist + 2.0 * v2 * targetPos.y)
            if (discriminant < 0.0) discriminant = 0.0
            val sqrtDisc = sqrt(discriminant)
            val denom = g * horizDist
            return atan((v2 + sqrtDisc) / denom) to atan((v2 - sqrtDisc) / denom)
        }
    }
}
