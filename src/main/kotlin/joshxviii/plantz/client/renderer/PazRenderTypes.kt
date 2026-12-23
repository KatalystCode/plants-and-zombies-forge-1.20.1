package joshxviii.plantz.client.renderer

import com.mojang.blaze3d.vertex.DefaultVertexFormat
import com.mojang.blaze3d.vertex.VertexFormat
import net.minecraft.client.renderer.RenderStateShard
import net.minecraft.client.renderer.RenderType
import net.minecraft.resources.ResourceLocation

/**
 * 26.x RenderTypes.eyes blends TRANSLUCENT; 1.20.1 RenderType.eyes blends ADDITIVE, which washes glow textures drawn over a
 * lit body out to white. Same unlit shader, normal alpha blending.
 */
object PazRenderTypes : RenderStateShard("plantz_glow", Runnable {}, Runnable {}) {
    private val cache = HashMap<ResourceLocation, RenderType>()
    private val paint = HashMap<ResourceLocation, RenderType>()
    private val SPLATS = joshxviii.plantz.pazResource("textures/entity/paint_overlay.png")
    private class MobAndSplats(mob: ResourceLocation) : EmptyTextureStateShard({
        for ((slot, texture) in listOf(0 to mob, 3 to SPLATS)) com.mojang.blaze3d.systems.RenderSystem.setShaderTexture(slot, texture)
    }, {})
    fun paint(texture: ResourceLocation): RenderType = paint.getOrPut(texture) {
        RenderType.create("plantz_paint", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 256, false, true,
            RenderType.CompositeState.builder()
                .setShaderState(ShaderStateShard { PaintLayer.shader })
                .setTextureState(MobAndSplats(texture))
                .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                .setCullState(NO_CULL).setLightmapState(LIGHTMAP).setOverlayState(OVERLAY)
                .setLayeringState(VIEW_OFFSET_Z_LAYERING)
                .createCompositeState(false))
    }
    private val outlines = HashMap<ResourceLocation, RenderType>()
    /** one flat colour wherever the texture is solid (raid markers) */
    fun outline(texture: ResourceLocation): RenderType = outlines.getOrPut(texture) {
        RenderType.create("plantz_outline", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 256, false, false,
            RenderType.CompositeState.builder().setShaderState(ShaderStateShard { outlineShader }).setTextureState(TextureStateShard(texture, false, false)).setCullState(NO_CULL).createCompositeState(false))
    }
    private var outlineShader: net.minecraft.client.renderer.ShaderInstance? = null
    fun registerShader(ev: net.minecraftforge.client.event.RegisterShadersEvent) =
        ev.registerShader(net.minecraft.client.renderer.ShaderInstance(ev.resourceProvider, joshxviii.plantz.pazResource("head_marker_outline"), DefaultVertexFormat.NEW_ENTITY)) { outlineShader = it }
    fun glow(texture: ResourceLocation): RenderType = cache.getOrPut(texture) {
        RenderType.create("plantz_glow", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 256, false, true,
            RenderType.CompositeState.builder()
                .setShaderState(RENDERTYPE_EYES_SHADER)
                .setTextureState(TextureStateShard(texture, false, false))
                .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                .setWriteMaskState(COLOR_WRITE)
                .createCompositeState(false))
    }
}
