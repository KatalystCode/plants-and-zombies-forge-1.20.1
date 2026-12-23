package joshxviii.plantz.client.renderer

import com.mojang.blaze3d.systems.RenderSystem
import com.mojang.blaze3d.vertex.DefaultVertexFormat
import com.mojang.blaze3d.vertex.PoseStack
import com.mojang.blaze3d.vertex.VertexFormat
import com.mojang.math.Axis
import joshxviii.plantz.pazResource
import joshxviii.plantz.timemachine.TimePortalBlock
import joshxviii.plantz.timemachine.TimePortalBlockEntity
import net.minecraft.client.renderer.MultiBufferSource
import net.minecraft.client.renderer.RenderStateShard
import net.minecraft.client.renderer.RenderType
import net.minecraft.client.renderer.ShaderInstance
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer
import net.minecraftforge.client.event.RegisterShadersEvent
import kotlin.math.cos
import kotlin.math.pow

/** Port of upstream client/renderer/TimePortalRenderer.kt: a swirling disc three blocks wide that opens in a second. */
class TimePortalRenderer : BlockEntityRenderer<TimePortalBlockEntity> {
    companion object {
        private var shader: ShaderInstance? = null
        fun registerShader(ev: RegisterShadersEvent) = ev.registerShader(ShaderInstance(ev.resourceProvider, pazResource("time_portal"), DefaultVertexFormat.POSITION_TEX_COLOR)) { shader = it }
    }
    private object Type : RenderStateShard("plantz_time_portal", Runnable {}, Runnable {}) {
        private val back = pazResource("textures/block/time_machine/portal0.png")
        private val front = pazResource("textures/block/time_machine/portal1.png")
        private class Two : EmptyTextureStateShard({ RenderSystem.setShaderTexture(0, back); RenderSystem.setShaderTexture(1, front) }, {})
        val PORTAL: RenderType = RenderType.create("plantz_time_portal", DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS, 256, false, true,
            RenderType.CompositeState.builder().setShaderState(ShaderStateShard { shader }).setTextureState(Two()).setTransparencyState(TRANSLUCENT_TRANSPARENCY).createCompositeState(false))
    }
    override fun render(be: TimePortalBlockEntity, partial: Float, pose: PoseStack, buffers: MultiBufferSource, light: Int, overlay: Int) {
        if (be.tickCount <= 0 || shader == null) return
        val alpha = ((be.tickCount / 20.0).coerceIn(0.0, 1.0).pow(0.6) * 255).toInt()
        pose.pushPose()
        pose.translate(0.5f, 0.5f, 0.5f)
        pose.mulPose(Axis.YP.rotationDegrees(be.blockState.getValue(TimePortalBlock.FACING).toYRot()))
        pose.scale(3f, 3f, 3f)
        pose.mulPose(Axis.YP.rotation(cos(Math.PI * be.tickCount / 40f).toFloat() * 0.01f))
        val buffer = buffers.getBuffer(Type.PORTAL)
        repeat(2) { // both sides
            val m = pose.last().pose()
            for ((x, y, uv) in listOf(Triple(-.5f, -.5f, 0f to 1f), Triple(.5f, -.5f, 1f to 1f), Triple(.5f, .5f, 1f to 0f), Triple(-.5f, .5f, 0f to 0f)))
                buffer.vertex(m, x, y, 0f).uv(uv.first, uv.second).color(0x00, 0xDA, 0xF5, alpha).endVertex()
            pose.mulPose(Axis.YP.rotationDegrees(180f))
        }
        pose.popPose()
    }
    override fun shouldRenderOffScreen(be: TimePortalBlockEntity): Boolean = true
}
