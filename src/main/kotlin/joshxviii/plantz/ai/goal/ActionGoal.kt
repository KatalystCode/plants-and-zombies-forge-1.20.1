package joshxviii.plantz.ai.goal

import joshxviii.plantz.entity.plant.Plant
import net.minecraft.world.entity.PathfinderMob
import net.minecraft.world.entity.ai.goal.Goal
import java.util.function.Predicate

/**
 * Upstream ai/goal/ActionGoal.kt, verbatim apart from the powered-up config constant (1.0 until flags are ported).
 * @param cooldownTime ticks between actions
 * @param actionDelay ticks before [doAction] is called from when the action started.
 */
abstract class ActionGoal(
    val usingEntity: PathfinderMob,
    val cooldownTime: Int = 20,
    val actionDelay: Int = 0,
    val actionStartEffect: () -> Unit = {},
    val actionSuccessEffect: () -> Unit = {},
    val actionEndEffect: () -> Unit = {},
    val actionPredicate: Predicate<PathfinderMob> = Predicate { true },
    val delayedEffectDelay: Int = 0,
    val delayedEffect: () -> Unit = {},
    val cooldownVariationRange: IntRange = 0..0
) : Goal() {

    var isDoingAction = false
    var actionTimer = -1

    init {
        (usingEntity as? Plant)?.cooldown = if (startOnCooldown()) cooldownTime else 0
    }

    override fun start() {}

    override fun stop() {
        isDoingAction = false
        actionTimer = -1
    }

    final override fun requiresUpdateEveryTick(): Boolean = true
    final override fun canContinueToUse(): Boolean = actionTimer > 0 || canUse()

    override fun tick() {
        if (canDoAction() && !(usingEntity is Plant && usingEntity.cooldown > 0) && actionTimer == -1) {
            actionTimer = actionDelay.coerceAtLeast(2)
            actionStartEffect()
            isDoingAction = true
            (usingEntity as? Plant)?.cooldown = -1 // set -1 for action animation state
        }

        if (actionTimer > 0) --actionTimer
        if (actionTimer == delayedEffectDelay) delayedEffect()
        if (actionTimer == 0) { // do action
            if (actionPredicate.test(usingEntity)) if (doAction()) actionSuccessEffect()
            (usingEntity as? Plant)?.let {
                it.cooldown = net.minecraft.util.Mth.floor((cooldownTime + cooldownVariationRange.random()) *
                    if (it.poweredUp) joshxviii.plantz.PazConfig.POWERED_UP_COOLDOWN_REDUCTION else 1.0).coerceAtLeast(actionDelay)
            }
            isDoingAction = false
            actionTimer = -1
            actionEndEffect()
        }
    }

    open fun startOnCooldown(): Boolean = true
    abstract fun canDoAction(): Boolean
    abstract fun doAction(): Boolean
}
