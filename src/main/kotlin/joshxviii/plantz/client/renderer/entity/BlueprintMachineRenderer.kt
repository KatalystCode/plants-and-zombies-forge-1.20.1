package joshxviii.plantz.client.renderer.entity

import com.mojang.blaze3d.vertex.PoseStack
import joshxviii.plantz.client.renderer.PazRenderTypes
import joshxviii.plantz.entity.blueprint_machines.ZombieRobot
import joshxviii.plantz.model.blueprint_machines.RobotModel
import joshxviii.plantz.pazResource
import net.minecraft.client.renderer.MultiBufferSource
import net.minecraft.client.renderer.entity.EntityRendererProvider
import net.minecraft.client.renderer.entity.MobRenderer
import net.minecraft.client.renderer.entity.layers.RenderLayer
import net.minecraft.client.renderer.texture.OverlayTexture
import net.minecraft.resources.ResourceLocation
import net.minecraftforge.registries.ForgeRegistries

/** Port of upstream BlueprintMachineRenderer (the Engineer's robots). */
class BlueprintMachineRenderer(context: EntityRendererProvider.Context, model: RobotModel) : MobRenderer<ZombieRobot, RobotModel>(context, model, 0.5f) {
    init {
        addLayer(object : RenderLayer<ZombieRobot, RobotModel>(this) {
            override fun render(poseStack: PoseStack, buffers: MultiBufferSource, light: Int, entity: ZombieRobot, limbSwing: Float, limbSwingAmount: Float,
                                partialTick: Float, ageInTicks: Float, netHeadYaw: Float, headPitch: Float) {
                if (entity.isInvisible) return
                parentModel.renderToBuffer(poseStack, buffers.getBuffer(PazRenderTypes.glow(texture(entity, "_emissive"))), 0xF000F0, OverlayTexture.NO_OVERLAY, 1f, 1f, 1f, 1f)
            }
        })
    }
    override fun render(entity: ZombieRobot, yaw: Float, partialTick: Float, poseStack: PoseStack, buffers: MultiBufferSource, light: Int) {
        if (entity.tickCount + partialTick > 1) super.render(entity, yaw, partialTick, poseStack, buffers, light)
    }
    override fun getFlipDegrees(entity: ZombieRobot): Float = 0f
    override fun getTextureLocation(entity: ZombieRobot): ResourceLocation = texture(entity, "")
    private fun texture(entity: ZombieRobot, suffix: String): ResourceLocation {
        val name = ForgeRegistries.ENTITY_TYPES.getKey(entity.type)!!.path
        return pazResource("textures/entity/blueprint_machine/$name/$name$suffix.png")
    }
}
