package joshxviii.plantz.client.renderer

import com.mojang.blaze3d.vertex.PoseStack
import com.mojang.math.Axis
import joshxviii.plantz.WornPlants
import joshxviii.plantz.client.renderer.entity.plant.PlantRenderer
import net.minecraft.client.Minecraft
import net.minecraft.client.model.HumanoidModel
import net.minecraft.client.renderer.MultiBufferSource
import net.minecraft.client.renderer.entity.RenderLayerParent
import net.minecraft.client.renderer.entity.layers.RenderLayer
import net.minecraft.util.Mth
import net.minecraft.world.entity.LivingEntity

/** Upstream PlantHeadAttachmentRenderLayer: draws the worn plant fixed to the wearer's head, so it doesn't lag behind. */
class WornPlantLayer<T : LivingEntity, M : HumanoidModel<T>>(parent: RenderLayerParent<T, M>) : RenderLayer<T, M>(parent) {
    override fun render(pose: PoseStack, buffers: MultiBufferSource, light: Int, wearer: T, limbSwing: Float, limbSwingAmount: Float,
                        partial: Float, age: Float, netHeadYaw: Float, headPitch: Float) {
        val plant = WornPlants.wornPlant(wearer) ?: return
        val renderer = Minecraft.getInstance().entityRenderDispatcher.getRenderer(plant) as? PlantRenderer ?: return
        if (!parentModel.head.visible || wearer.isInvisible) return
        val wearerYaw = Mth.rotLerp(partial, wearer.yBodyRotO, wearer.yBodyRot) + netHeadYaw
        val look = Mth.wrapDegrees(Mth.rotLerp(partial, plant.yHeadRotO, plant.yHeadRot) - wearerYaw).coerceIn(-75f, 75f)
        val pitch = (Mth.lerp(partial, plant.xRotO, plant.xRot) - headPitch).coerceIn(-45f, 45f)
        pose.pushPose()
        parentModel.head.translateAndRotate(pose)
        pose.translate(0f, -0.42f, 0f)
        pose.mulPose(Axis.ZP.rotationDegrees(180f))
        renderer.renderOnHead(plant, 180f, 180f + look, pitch, partial, pose, buffers, light)
        pose.popPose()
    }
}
