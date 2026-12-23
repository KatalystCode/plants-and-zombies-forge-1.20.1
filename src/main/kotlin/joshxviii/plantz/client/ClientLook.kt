package joshxviii.plantz.client

import net.minecraft.client.Minecraft
import net.minecraft.world.entity.Entity

/** Client-only helper (only ever called behind a level().isClientSide check). */
object ClientLook {
    fun isHero(): Boolean = Minecraft.getInstance().player?.hasEffect(joshxviii.plantz.PazEffects.GARDEN_HERO.get()) == true
    fun setEffectLook(message: joshxviii.plantz.forge.EffectLookMessage) {
        (Minecraft.getInstance().level?.getEntity(message.entityId) as? joshxviii.plantz.forge.EffectLookHolder)?.let { it.`plantz$effectLook` = message.look; it.`plantz$paint` = message.paint }
    }
}
