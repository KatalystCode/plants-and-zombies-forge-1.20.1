package joshxviii.plantz.client.renderer.entity

import com.mojang.blaze3d.vertex.PoseStack
import com.mojang.blaze3d.vertex.VertexConsumer
import com.mojang.math.Axis
import joshxviii.plantz.entity.Sun
import joshxviii.plantz.pazResource
import net.minecraft.client.renderer.LightTexture
import net.minecraft.client.renderer.MultiBufferSource
import net.minecraft.client.renderer.RenderType
import net.minecraft.client.renderer.entity.EntityRenderer
import net.minecraft.client.renderer.entity.EntityRendererProvider
import net.minecraft.client.renderer.texture.OverlayTexture
import net.minecraft.core.BlockPos
import net.minecraft.resources.ResourceLocation
import org.joml.Matrix3f
import org.joml.Matrix4f

/** Port of upstream SunRenderer: full-bright camera-facing sun sprite that blinks when about to expire. */
class SunRenderer(context: EntityRendererProvider.Context) : EntityRenderer<Sun>(context) {
    init {
        shadowRadius = 0.15f
        shadowStrength = 0.75f
    }

    override fun getBlockLightLevel(entity: Sun, pos: BlockPos): Int = 15

    override fun render(entity: Sun, yaw: Float, partialTick: Float, poseStack: PoseStack, buffers: MultiBufferSource, light: Int) {
        val blinkedOut = entity.isExpiring && entity.tickCount % 2 == 0
        if (!blinkedOut) {
            val scale = Sun.scaleForValue(entity.value)
            poseStack.pushPose()
            poseStack.translate(0.0f, entity.bbHeight * 0.5f, 0.0f)
            poseStack.mulPose(entityRenderDispatcher.cameraOrientation())
            poseStack.mulPose(Axis.YP.rotationDegrees(180.0f))
            poseStack.scale(scale, scale, scale)
            val vc = buffers.getBuffer(RenderType.entityTranslucentEmissive(SUN_LOCATION))
            val pose = poseStack.last()
            val m = pose.pose(); val n = pose.normal()
            val full = LightTexture.FULL_BRIGHT
            vertex(vc, m, n, -HALF, -HALF, 0f, 1f, full); vertex(vc, m, n, HALF, -HALF, 1f, 1f, full)
            vertex(vc, m, n, HALF, HALF, 1f, 0f, full); vertex(vc, m, n, -HALF, HALF, 0f, 0f, full)
            vertex(vc, m, n, -HALF, -HALF, 0f, 1f, full); vertex(vc, m, n, -HALF, HALF, 0f, 0f, full)
            vertex(vc, m, n, HALF, HALF, 1f, 0f, full); vertex(vc, m, n, HALF, -HALF, 1f, 1f, full)
            poseStack.popPose()
        }
        super.render(entity, yaw, partialTick, poseStack, buffers, light)
    }

    override fun getTextureLocation(entity: Sun): ResourceLocation = SUN_LOCATION

    companion object {
        private val SUN_LOCATION = pazResource("textures/entity/sun.png")
        private const val HALF = 0.5f
        private fun vertex(vc: VertexConsumer, m: Matrix4f, n: Matrix3f, x: Float, y: Float, u: Float, v: Float, light: Int) {
            vc.vertex(m, x, y, 0.0f).color(255, 255, 255, 200).uv(u, v).overlayCoords(OverlayTexture.NO_OVERLAY)
                .uv2(light).normal(n, 0.0f, 1.0f, 0.0f).endVertex()
        }
    }
}
