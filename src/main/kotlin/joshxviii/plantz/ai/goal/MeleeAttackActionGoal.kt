package joshxviii.plantz.ai.goal

import joshxviii.plantz.PazDamageTypes
import joshxviii.plantz.attackRange
import joshxviii.plantz.entity.plant.Plant
import net.minecraft.resources.ResourceKey
import net.minecraft.world.damagesource.DamageType
import net.minecraft.world.damagesource.DamageTypes
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.entity.OwnableEntity
import net.minecraft.world.entity.PathfinderMob
import net.minecraft.world.entity.ai.attributes.Attributes
import java.util.EnumSet
import java.util.function.Predicate

/** Upstream ai/goal/MeleeAttackActionGoal.kt . */
open class MeleeAttackActionGoal(
    usingEntity: PathfinderMob,
    cooldownTime: Int = 20,
    actionDelay: Int = 0,
    actionStartEffect: () -> Unit = {},
    actionSuccessEffect: () -> Unit = {},
    actionEndEffect: () -> Unit = {},
    actionPredicate: Predicate<PathfinderMob> = Predicate { true },
    delayedEffectDelay: Int = 0,
    delayedEffect: () -> Unit = {},
    val usePredicate: Predicate<PathfinderMob> = actionPredicate,
    val rangeMultiplier: Float = 1.0f,
    val damageMultiplier: Float = 1.0f,
    val damageType: ResourceKey<DamageType> = DamageTypes.MOB_ATTACK,
    val beforeHitEntityEffect: (target: LivingEntity) -> Unit = {},
    val afterHitEntityEffect: (target: LivingEntity) -> Unit = {},
) : ActionGoal(usingEntity, cooldownTime, actionDelay, actionStartEffect, actionSuccessEffect, actionEndEffect, actionPredicate, delayedEffectDelay, delayedEffect) {
    init { flags = EnumSet.of(Flag.LOOK) }

    private fun inRange(target: LivingEntity) = target.distanceToSqr(usingEntity) <= Math.pow(usingEntity.attackRange(), 2.0)

    override fun canUse(): Boolean = actionPredicate.test(usingEntity) && usingEntity.target?.isAlive == true &&
        !(usingEntity is Plant && (usingEntity.isAsleep || usingEntity.isGrowingSeeds))

    override fun canDoAction(): Boolean {
        val target = usingEntity.target ?: return false
        usingEntity.lookControl.setLookAt(target, 30f, 30f)
        return inRange(target) && usePredicate.test(usingEntity)
    }

    override fun doAction(): Boolean {
        val target = usingEntity.target ?: return false
        usingEntity.lookControl.setLookAt(target, 30.0f, 30.0f)
        if (!inRange(target)) return false
        val damage = usingEntity.attributes.getValue(Attributes.ATTACK_DAMAGE).toFloat() * damageMultiplier
        val knockback = usingEntity.attributes.getValue(Attributes.ATTACK_KNOCKBACK)
        val credit = if (joshxviii.plantz.PazConfig.PLAYER_CREDIT_FOR_PLANT_KILLS && usingEntity is OwnableEntity) (joshxviii.plantz.extractRootOwner(usingEntity) ?: usingEntity) else usingEntity
        val source = PazDamageTypes.source(usingEntity.level(), damageType, usingEntity, credit)
        beforeHitEntityEffect(target)
        if (target.hurt(source, damage)) {
            target.knockback(knockback, usingEntity.x - target.x, usingEntity.z - target.z)
            afterHitEntityEffect(target)
            return true
        }
        return false
    }
}
