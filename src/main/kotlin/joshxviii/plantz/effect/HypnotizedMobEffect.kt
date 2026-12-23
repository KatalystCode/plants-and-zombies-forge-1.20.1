package joshxviii.plantz.effect

import joshxviii.plantz.entity.plant.Plant
import joshxviii.plantz.forge.mixin.MobAccessor
import net.minecraft.world.effect.MobEffectCategory
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.entity.Mob
import net.minecraft.world.entity.ai.attributes.AttributeMap
import net.minecraft.world.entity.ai.goal.Goal
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal
import net.minecraft.world.entity.monster.Enemy
import java.util.WeakHashMap

/** Upstream effect/HypnotizedMobEffect.kt: the mob attacks its own kind (and any mob of its kind hits back). */
class HypnotizedMobEffect(category: MobEffectCategory, color: Int) : PazMobEffect(category, color) {
    companion object {
        private const val CHECK_INTERVAL = 100
        private val GOALS = WeakHashMap<Mob, Goal>() // upstream: an entity attachment
    }
    override fun isDurationEffectTick(duration: Int, amplifier: Int): Boolean {
        val interval = CHECK_INTERVAL shr amplifier
        return interval <= 0 || duration % interval == 0
    }
    override fun applyEffectTick(entity: LivingEntity, amplifier: Int) = tryAddGoal(entity)
    override fun addAttributeModifiers(entity: LivingEntity, map: AttributeMap, amplifier: Int) {
        super.addAttributeModifiers(entity, map, amplifier)
        tryAddGoal(entity)
    }
    override fun removeAttributeModifiers(entity: LivingEntity, map: AttributeMap, amplifier: Int) {
        super.removeAttributeModifiers(entity, map, amplifier)
        if (entity is Mob) {
            GOALS.remove(entity)?.let { (entity as MobAccessor).targetSelector.removeGoal(it) }
        }
    }
    private fun tryAddGoal(entity: LivingEntity) {
        if (entity is Plant || entity !is Mob || entity.level().isClientSide || GOALS.containsKey(entity)) return
        val goal = NearestAttackableTargetGoal(entity, LivingEntity::class.java, true) { target -> target.type == entity.type || (entity is Enemy && target is Enemy) }
        (entity as MobAccessor).targetSelector.addGoal(0, goal)
        GOALS[entity] = goal
    }
}
