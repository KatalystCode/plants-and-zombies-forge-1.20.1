package joshxviii.plantz.effect

import joshxviii.plantz.raid.getZombieRaids
import net.minecraft.server.TickTask
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.effect.MobEffect
import net.minecraft.world.effect.MobEffectCategory
import net.minecraft.world.entity.LivingEntity

/** Port of upstream effect/ZombieOmenMobEffect.kt: when it runs out near a Plantz Flag, a zombie raid starts. */
class ZombieOmenMobEffect(category: MobEffectCategory, color: Int) : MobEffect(category, color) {
    override fun isDurationEffectTick(duration: Int, amplifier: Int): Boolean = duration == 1
    override fun applyEffectTick(entity: LivingEntity, amplifier: Int) {
        if (entity !is ServerPlayer || entity.isSpectator) return
        // next tick: the effect list is being walked right now
        entity.server.tell(TickTask(entity.server.tickCount + 1) { entity.serverLevel().getZombieRaids().createOrExtendZombieRaid(entity, omen = amplifier + 1f) })
    }
}

/** Hero of the Garden: right-click a mailbox to get the raid's rewards. */
class GardenHeroEffect(category: MobEffectCategory, color: Int) : PazMobEffect(category, color) {
    companion object { const val EFFECT_COLOR = 0x8100AB }
}
