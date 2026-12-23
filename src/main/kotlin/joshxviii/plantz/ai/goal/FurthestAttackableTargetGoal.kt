package joshxviii.plantz.ai.goal

import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.entity.PathfinderMob
import net.minecraft.world.entity.ai.goal.Goal
import net.minecraft.world.entity.ai.goal.target.TargetGoal
import net.minecraft.world.entity.ai.targeting.TargetingConditions
import java.util.EnumSet
import java.util.function.Predicate

/** Upstream ai/goal/FurthestAttackableTargetGoal.kt (Cactus): like NearestAttackableTargetGoal but picks the furthest. */
open class FurthestAttackableTargetGoal<T : LivingEntity>(
    usingEntity: PathfinderMob,
    protected val targetType: Class<T>,
    randomInterval: Int,
    mustSee: Boolean,
    mustReach: Boolean,
    selector: Predicate<LivingEntity>?
) : TargetGoal(usingEntity, mustSee, mustReach) {
    protected val randomInterval: Int = reducedTickDelay(randomInterval)
    protected var foundTarget: LivingEntity? = null
    protected val targetConditions: TargetingConditions = TargetingConditions.forCombat().range(this.followDistance).selector(selector)

    init { setFlags(EnumSet.of(Goal.Flag.TARGET)) }

    override fun canUse(): Boolean {
        if (randomInterval > 0 && mob.random.nextInt(randomInterval) != 0) return false
        val d = followDistance
        foundTarget = mob.level().getEntitiesOfClass(targetType, mob.boundingBox.inflate(d, d, d)) { true }
            .filter { targetConditions.test(mob, it) }
            .maxByOrNull { it.distanceToSqr(mob.x, mob.eyeY, mob.z) }
        return foundTarget != null
    }

    override fun start() {
        mob.target = foundTarget
        super.start()
    }
}
