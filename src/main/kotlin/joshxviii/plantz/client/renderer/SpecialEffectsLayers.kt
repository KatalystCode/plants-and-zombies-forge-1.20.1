package joshxviii.plantz.client.renderer

import com.mojang.blaze3d.vertex.DefaultVertexFormat
import com.mojang.blaze3d.vertex.PoseStack
import com.mojang.math.Axis
import joshxviii.plantz.forge.EffectLook
import joshxviii.plantz.forge.EffectLookHolder
import joshxviii.plantz.model.projectiles.ButterModel
import joshxviii.plantz.pazResource
import net.minecraft.client.Minecraft
import net.minecraft.client.model.EntityModel
import net.minecraft.client.model.HumanoidModel
import net.minecraft.client.renderer.MultiBufferSource
import net.minecraft.client.renderer.RenderType
import net.minecraft.client.renderer.ShaderInstance
import net.minecraft.client.renderer.entity.RenderLayerParent
import net.minecraft.client.renderer.entity.layers.RenderLayer
import net.minecraft.client.renderer.texture.OverlayTexture
import net.minecraft.world.entity.LivingEntity
import net.minecraftforge.client.event.RegisterShadersEvent

/** Upstream SpecialEffectsLayer.submitPaintLayer: paint splats all over a painted mob, thicker with every hit. */
class PaintLayer<T : LivingEntity, M : EntityModel<T>>(parent: RenderLayerParent<T, M>) : RenderLayer<T, M>(parent) {
    companion object {
        var shader: ShaderInstance? = null
        fun registerShader(ev: RegisterShadersEvent) = ev.registerShader(ShaderInstance(ev.resourceProvider, pazResource("paint_overlay"), DefaultVertexFormat.NEW_ENTITY)) { shader = it }
    }
    override fun render(pose: PoseStack, buffers: MultiBufferSource, light: Int, entity: T, limbSwing: Float, limbSwingAmount: Float, partial: Float, age: Float, yaw: Float, pitch: Float) {
        val paint = (entity as EffectLookHolder).`plantz$paint`
        if (paint == 0 || entity.isInvisible || shader == null) return
        parentModel.renderToBuffer(pose, buffers.getBuffer(PazRenderTypes.paint(getTextureLocation(entity))), light, OverlayTexture.NO_OVERLAY,
            (paint shr 16 and 255) / 255f, (paint shr 8 and 255) / 255f, (paint and 255) / 255f, (paint ushr 24) / 255f)
    }
}

/** Upstream SpecialEffectsLayer.submitButterLayer: a pat of butter on the head of a buttered humanoid. */
class ButterLayer<T : LivingEntity, M : HumanoidModel<T>>(parent: RenderLayerParent<T, M>) : RenderLayer<T, M>(parent) {
    private val butter by lazy { ButterModel(Minecraft.getInstance().entityModels.bakeLayer(ButterModel.LAYER_LOCATION)) }
    private val texture = pazResource("textures/entity/projectile/butter.png")
    override fun render(pose: PoseStack, buffers: MultiBufferSource, light: Int, entity: T, limbSwing: Float, limbSwingAmount: Float, partial: Float, age: Float, yaw: Float, pitch: Float) {
        if ((entity as EffectLookHolder).`plantz$effectLook` and EffectLook.BUTTER == 0 || entity.isInvisible) return
        pose.pushPose()
        parentModel.head.translateAndRotate(pose)
        pose.mulPose(Axis.YP.rotationDegrees(90f)); pose.mulPose(Axis.XP.rotationDegrees(25f)); pose.mulPose(Axis.ZP.rotationDegrees(90f))
        pose.translate(-0.6, -1.4, 0.2)
        butter.renderToBuffer(pose, buffers.getBuffer(RenderType.entityCutout(texture)), light, OverlayTexture.NO_OVERLAY, 1f, 1f, 1f, 1f)
        pose.popPose()
    }
}
