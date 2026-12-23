package joshxviii.plantz.client.renderer.entity

import com.mojang.blaze3d.vertex.PoseStack
import joshxviii.plantz.PazSounds
import joshxviii.plantz.entity.blueprint_machines.LawnMower
import joshxviii.plantz.model.blueprint_machines.LawnMowerModel
import joshxviii.plantz.pazResource
import net.minecraft.client.Minecraft
import net.minecraft.client.renderer.MultiBufferSource
import net.minecraft.client.renderer.entity.EntityRendererProvider
import net.minecraft.client.renderer.entity.LivingEntityRenderer
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance
import net.minecraft.client.resources.sounds.SoundInstance
import net.minecraft.resources.ResourceLocation
import net.minecraft.sounds.SoundSource

/** The Lawn Mower's part of upstream BlueprintMachineRenderer. */
class LawnMowerRenderer(ctx: EntityRendererProvider.Context) : LivingEntityRenderer<LawnMower, LawnMowerModel>(ctx, LawnMowerModel(ctx.bakeLayer(LawnMowerModel.LAYER_LOCATION)), 0.5f) {
    private val texture = pazResource("textures/entity/blueprint_machine/lawn_mower/lawn_mower.png")
    override fun getTextureLocation(mower: LawnMower): ResourceLocation = texture
    override fun getFlipDegrees(mower: LawnMower): Float = 0f
    override fun shouldShowName(mower: LawnMower): Boolean = false
    override fun render(mower: LawnMower, yaw: Float, partial: Float, pose: PoseStack, buffers: MultiBufferSource, light: Int) {
        if (mower.tickCount + partial > 1) super.render(mower, yaw, partial, pose, buffers, light)
    }
}
