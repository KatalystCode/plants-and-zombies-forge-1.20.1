package joshxviii.plantz.ai.goal

import joshxviii.plantz.PazDamageTypes
import joshxviii.plantz.entity.plant.Plant
import net.minecraft.resources.ResourceKey
import net.minecraft.util.Mth
import net.minecraft.world.damagesource.DamageType
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.entity.OwnableEntity
import net.minecraft.world.entity.PathfinderMob
import net.minecraft.world.entity.ai.attributes.Attributes
import net.minecraft.world.phys.AABB
import net.minecraft.world.phys.Vec3
import java.util.function.Predicate

/** Upstream ai/goal/BeamAttackGoal.kt (Fume-shroom). Same maths. */
class BeamAttackGoal(
    usingEntity: PathfinderMob,
    cooldownTime: Int = 20,
    actionDelay: Int = 0,
    actionStartEffect: () -> Unit = {},
    actionSuccessEffect: () -> Unit = {},
    actionEndEffect: () -> Unit = {},
    actionPredicate: Predicate<PathfinderMob> = Predicate { true },
    val doNotExtendPastTarget: Boolean = false,
    val beamRange: Double = 10.0,
    val beamWidth: Double = 3.25,
    val damageMultiplier: Float = 1.0f,
    val damageType: ResourceKey<DamageType> = PazDamageTypes.PLANT,
    val particleFactory: (startPos: Vec3, targetPos: Vec3) -> Unit = { _, _ -> },
    val afterHitEntityEffect: (target: LivingEntity) -> Unit = {},
) : ActionGoal(usingEntity, cooldownTime, actionDelay, actionStartEffect, actionSuccessEffect, actionEndEffect, actionPredicate) {
    override fun canUse(): Boolean = usingEntity.target?.isAlive == true && !(usingEntity is Plant && (usingEntity.isAsleep || usingEntity.isGrowingSeeds))
    override fun canDoAction(): Boolean = usingEntity.target?.let { isInReach(it) } ?: false

    override fun doAction(): Boolean {
        val target = usingEntity.target ?: return false
        if (!target.isAlive) return false
        val pierced = mutableListOf<Entity>()
        val start = usingEntity.position().add(0.0, usingEntity.eyeHeight.toDouble(), 0.0)
        val vector = target.eyePosition.subtract(start)
        val direction = vector.normalize()
        val end = if (doNotExtendPastTarget && vector.length() < beamRange) start.add(vector) else start.add(direction.scale(beamRange))
        val beamAABB = AABB(start, end).inflate(beamWidth / 2.0 + 1.0)
        val candidates = usingEntity.level().getEntities(usingEntity, beamAABB) { it is LivingEntity && it.isAlive }
        for (hit in candidates) {
            if (!usingEntity.canAttack(hit as LivingEntity)) continue
            val distToRay = distanceToLineSegment(hit.eyePosition, start, end)
            if (distToRay <= beamWidth / 2.0 + hit.boundingBox.size / 2.0) {
                val damage = usingEntity.attributes.getValue(Attributes.ATTACK_DAMAGE).toFloat() * damageMultiplier
                val knockback = usingEntity.attributes.getValue(Attributes.ATTACK_KNOCKBACK)
                val credit = if (joshxviii.plantz.PazConfig.PLAYER_CREDIT_FOR_PLANT_KILLS && usingEntity is OwnableEntity) joshxviii.plantz.extractRootOwner(usingEntity) else null
                if (hit.hurt(PazDamageTypes.source(usingEntity.level(), damageType, usingEntity, credit), damage)) {
                    afterHitEntityEffect(hit)
                    hit.knockback(knockback, start.x - hit.x, start.z - hit.z)
                }
                pierced.add(hit)
            }
        }
        particleFactory(start, end)
        return pierced.isNotEmpty()
    }

    private fun isInReach(target: LivingEntity): Boolean =
        usingEntity.boundingBox.inflate(beamRange).intersects(target.boundingBox) && usingEntity.sensing.hasLineOfSight(target)

    private fun distanceToLineSegment(point: Vec3, lineStart: Vec3, lineEnd: Vec3): Double {
        val lineDir = lineEnd.subtract(lineStart)
        val lenSqr = lineDir.lengthSqr()
        if (lenSqr == 0.0) return point.distanceTo(lineStart)
        val t = Mth.clamp(point.subtract(lineStart).dot(lineDir) / lenSqr, 0.0, 1.0)
        return point.distanceTo(lineStart.add(lineDir.scale(t)))
    }
}
