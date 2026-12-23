package joshxviii.plantz.client

import joshxviii.plantz.forge.EffectLook

/** Upstream LivingEntityRendererMixin tint colours, multiplied together when a mob has several of the effects. */
object EffectTint {
    private const val HYPNO = 0xD036FF
    private const val FREEZE = 0x0098DC
    private const val BUTTER = 0xDBDC8C

    /** [shift]: 16 red, 8 green, 0 blue. */
    @JvmStatic fun part(look: Int, shift: Int): Float {
        if (look == 0) return 1f
        var f = 1f
        if (look and EffectLook.HYPNO != 0) f *= (HYPNO shr shift and 255) / 255f
        if (look and EffectLook.COLD != 0) f *= (FREEZE shr shift and 255) / 255f
        if (look and EffectLook.BUTTER != 0) f *= (BUTTER shr shift and 255) / 255f
        return f
    }
}
