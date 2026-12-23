package joshxviii.plantz.effect

import joshxviii.plantz.PazDamageTypes
import net.minecraft.world.effect.MobEffectCategory
import net.minecraft.world.entity.LivingEntity

/** Upstream effect/ToxicMobEffect.kt: damage scaled by remaining health, faster at higher amplifier. */
class ToxicMobEffect(category: MobEffectCategory, color: Int) : PazMobEffect(category, color) {
    companion object {
        const val BASE_DAMAGE: Float = 4f
        const val DAMAGE_INTERVAL: Int = 15
    }
    override fun applyEffectTick(mob: LivingEntity, amplifier: Int) {
        if (mob.level().isClientSide || mob.health <= 0) return
        val percent = (mob.health / mob.maxHealth).coerceIn(0.1f, 1f)
        mob.hurt(PazDamageTypes.source(mob.level(), PazDamageTypes.TOXIC, null, null), percent * BASE_DAMAGE * (amplifier + 1))
    }
    override fun isDurationEffectTick(duration: Int, amplifier: Int): Boolean {
        val interval = DAMAGE_INTERVAL shr amplifier
        return if (interval > 0) duration % interval == 0 else true
    }
}
