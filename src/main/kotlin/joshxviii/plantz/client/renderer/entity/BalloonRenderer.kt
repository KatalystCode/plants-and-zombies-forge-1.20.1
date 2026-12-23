package joshxviii.plantz.client.renderer.entity

import com.mojang.blaze3d.vertex.PoseStack
import com.mojang.math.Axis
import joshxviii.plantz.entity.Balloon
import joshxviii.plantz.model.BalloonModel
import joshxviii.plantz.pazResource
import net.minecraft.client.Minecraft
import net.minecraft.client.renderer.MultiBufferSource
import net.minecraft.client.renderer.RenderType
import net.minecraft.client.renderer.entity.EntityRenderer
import net.minecraft.client.renderer.entity.EntityRendererProvider
import net.minecraft.client.renderer.texture.OverlayTexture
import net.minecraft.resources.ResourceLocation
import net.minecraft.util.Mth
import net.minecraft.world.phys.Vec3
import kotlin.math.sqrt

/** Port of upstream BalloonRenderer. The string is drawn here (26.x draws it as an ordinary leash). */
class BalloonRenderer(context: EntityRendererProvider.Context) : EntityRenderer<Balloon>(context) {
    private val model = BalloonModel(context.bakeLayer(BalloonModel.LAYER_LOCATION))

    override fun render(entity: Balloon, yaw: Float, partialTick: Float, poseStack: PoseStack, buffers: MultiBufferSource, light: Int) {
        if (!Minecraft.getInstance().isPaused) tilt(entity)
        poseStack.pushPose()
        poseStack.mulPose(Axis.YP.rotationDegrees(180f))
        poseStack.mulPose(Axis.XP.rotationDegrees(-entity.clientTiltX))
        poseStack.mulPose(Axis.ZP.rotationDegrees(-entity.clientTiltZ))
        poseStack.scale(-1f, -1f, 1f)
        poseStack.translate(0f, -1.501f, 0f)
        val tex = getTextureLocation(entity)
        model.renderToBuffer(poseStack, buffers.getBuffer(model.renderType(tex)), light, OverlayTexture.NO_OVERLAY, 1f, 1f, 1f, 1f)
        poseStack.popPose()
        entity.holder?.let { string(entity, it.getRopeHoldPosition(partialTick), partialTick, poseStack, buffers, light) }
        super.render(entity, yaw, partialTick, poseStack, buffers, light)
    }

    private fun tilt(b: Balloon) {
        val vx = (b.x - b.xo).toFloat(); val vz = (b.z - b.zo).toFloat()
        val speed = sqrt(vx * vx + vz * vz)
        val strength = (speed * 150f).coerceIn(0f, 86f)
        val tx = if (speed > 1e-4f) -vz / speed * strength else 0f
        val tz = if (speed > 1e-4f) vx / speed * strength else 0f
        b.clientTiltX = Mth.lerp(0.9f, tx, b.clientTiltX)
        b.clientTiltZ = Mth.lerp(0.9f, tz, b.clientTiltZ)
    }

    private fun string(b: Balloon, to: Vec3, partialTick: Float, poseStack: PoseStack, buffers: MultiBufferSource, light: Int) {
        val from = b.getPosition(partialTick)
        val dx = (to.x - from.x).toFloat(); val dy = (to.y - from.y).toFloat(); val dz = (to.z - from.z).toFloat()
        val pose = poseStack.last()
        val buf = buffers.getBuffer(RenderType.leash())
        val flat = sqrt(dx * dx + dz * dz)
        // half-width sideways to the string; straight up/down strings just use x
        val w = 0.0125f
        val sx = if (flat < 1e-3f) w else dz / flat * w
        val sz = if (flat < 1e-3f) 0f else -dx / flat * w
        for (i in 0..24) {
            val t = i / 24f
            val sag = -0.15f * Mth.sin(t * Mth.PI)
            val x = dx * t; val y = dy * t + sag; val z = dz * t
            buf.vertex(pose.pose(), x - sx, y - w, z - sz).color(0.9f, 0.9f, 0.9f, 1f).uv2(light).endVertex()
            buf.vertex(pose.pose(), x + sx, y + w, z + sz).color(0.9f, 0.9f, 0.9f, 1f).uv2(light).endVertex()
        }
    }

    override fun getTextureLocation(entity: Balloon): ResourceLocation = pazResource("textures/entity/balloon/${entity.dyeColor.serializedName}.png")
}
