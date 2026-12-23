package joshxviii.plantz.client

import joshxviii.plantz.PazWorldGen
import net.minecraft.client.Minecraft
import org.joml.Vector3f

/** How deep in the Graveyard the camera is, faded over two seconds. The sky, fog and water colours come from the biome itself. */
object GraveyardMood {
    private var amount = 0f
    fun tick() {
        val mc = Minecraft.getInstance()
        val level = mc.level
        if (level == null) { amount = 0f; return }
        val inside = PazWorldGen.isGraveyard(level.getBiome(mc.gameRenderer.mainCamera.blockPosition))
        amount = (amount + if (inside) 0.025f else -0.025f).coerceIn(0f, 1f)
    }
    /** [block] and [sky] are the light levels 0..15 of this lightmap pixel; lamps keep their colour */
    @JvmStatic fun tint(colors: Vector3f, block: Int, sky: Int) {
        if (amount <= 0f) return
        val k = amount * (sky / 15f) * (1f - block / 15f)
        colors.mul(1f + (0.7f * 0xB6 / 255f - 1f) * k, 1f + (0.7f * 0x94 / 255f - 1f) * k, 1f + (0.7f * 0xD1 / 255f - 1f) * k)
    }
}
