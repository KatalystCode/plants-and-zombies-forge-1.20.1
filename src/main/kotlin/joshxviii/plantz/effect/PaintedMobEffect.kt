package joshxviii.plantz.effect

import net.minecraft.tags.FluidTags
import net.minecraft.world.effect.MobEffectCategory
import net.minecraft.world.entity.LivingEntity

/** Upstream effect/PaintedMobEffect.kt: a cosmetic splat, washed off by water. Drawn by PaintLayer (mobs) and PaintHud (your screen). */
class PaintedMobEffect(category: MobEffectCategory, color: Int) : PazMobEffect(category, color) {
    override fun isDurationEffectTick(duration: Int, amplifier: Int): Boolean = duration % 5 == 0
    override fun applyEffectTick(mob: LivingEntity, amplifier: Int) {
        if (!mob.level().isClientSide && mob.isEyeInFluid(FluidTags.WATER)) mob.server?.let { it.tell(net.minecraft.server.TickTask(it.tickCount) { mob.removeEffect(this) }) }
    }
}
