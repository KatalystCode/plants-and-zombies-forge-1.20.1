package joshxviii.plantz.client

import com.mojang.blaze3d.systems.RenderSystem
import joshxviii.plantz.PazEffects
import joshxviii.plantz.pazResource
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.resources.ResourceLocation
import net.minecraft.util.Mth
import net.minecraft.util.RandomSource
import net.minecraft.world.effect.MobEffect

/** Upstream HudMixin.extractCameraOverlays: paint splats and frost on your own screen. */
object PaintHud {
    private val SPLATS = (1..5).map { pazResource("textures/gui/overlay/paint$it.png") }
    private val FROST = ResourceLocation("textures/misc/powder_snow_outline.png")
    /** the splats stay where they are until the paint is gone */
    private val seeds = HashMap<MobEffect, Long>()

    fun render(g: GuiGraphics, w: Int, h: Int) {
        val player = Minecraft.getInstance().player ?: return
        for (effect in PazEffects.PAINTED.values.map { it.get() }) {
            val hit = player.getEffect(effect)
            if (hit == null) { seeds.remove(effect); continue }
            val r = RandomSource.create(seeds.getOrPut(effect) { player.random.nextLong() })
            val alpha = (hit.duration / 80f).coerceIn(0f, 1f)
            RenderSystem.enableBlend()
            g.setColor((effect.color shr 16 and 255) / 255f, (effect.color shr 8 and 255) / 255f, (effect.color and 255) / 255f, alpha)
            repeat(hit.amplifier + 1) {
                val size = Mth.floor(minOf(w, h) * 0.2f * (r.nextFloat() + 1.5f) * 0.5f)
                val x = r.nextInt((w - size).coerceAtLeast(1)); val y = r.nextInt((h - size).coerceAtLeast(1))
                g.blit(SPLATS[(r.nextFloat() * 5).toInt().coerceIn(0, 4)], x, y, 0f, 0f, size, size, size, size)
            }
            g.setColor(1f, 1f, 1f, 1f); RenderSystem.disableBlend()
        }
        val frost = if (player.hasEffect(PazEffects.FROZEN.get())) 1f else if (player.hasEffect(PazEffects.CHILLED.get())) 0.15f else return
        RenderSystem.disableDepthTest(); RenderSystem.depthMask(false); RenderSystem.enableBlend()
        g.setColor(1f, 1f, 1f, frost); g.blit(FROST, 0, 0, -90, 0f, 0f, w, h, w, h)
        g.setColor(1f, 1f, 1f, 1f); RenderSystem.disableBlend(); RenderSystem.depthMask(true); RenderSystem.enableDepthTest()
    }
}
