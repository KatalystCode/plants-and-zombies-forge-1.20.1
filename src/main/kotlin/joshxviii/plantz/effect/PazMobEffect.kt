package joshxviii.plantz.effect

import net.minecraft.world.effect.MobEffect
import net.minecraft.world.effect.MobEffectCategory

/** Upstream effect/PazMobEffect.kt (base class; the added/started/removed hooks come later with effects that use them). */
open class PazMobEffect(category: MobEffectCategory, color: Int) : MobEffect(category, color)
