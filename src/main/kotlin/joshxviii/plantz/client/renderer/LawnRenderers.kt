package joshxviii.plantz.client.renderer

import com.mojang.blaze3d.vertex.PoseStack
import com.mojang.blaze3d.vertex.VertexConsumer
import com.mojang.math.Axis
import joshxviii.plantz.block.GardenGnomeBlock
import joshxviii.plantz.block.GardenGnomeBlockEntity
import joshxviii.plantz.block.SunBatteryBlock
import joshxviii.plantz.block.SunBatteryBlockEntity
import joshxviii.plantz.entity.PlantPotMinecart
import joshxviii.plantz.model.GnomeModel
import joshxviii.plantz.pazResource
import net.minecraft.client.Minecraft
import net.minecraft.client.model.geom.ModelLayers
import net.minecraft.client.renderer.LightTexture
import net.minecraft.client.renderer.MultiBufferSource
import net.minecraft.client.renderer.RenderType
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider
import net.minecraft.client.renderer.entity.EntityRendererProvider
import net.minecraft.client.renderer.entity.MinecartRenderer
import net.minecraft.world.level.block.state.BlockState
import kotlin.math.sqrt

/** Upstream client/renderer/GardenGnomeBlockRenderer.kt. */
class GardenGnomeBlockRenderer(ctx: BlockEntityRendererProvider.Context) : BlockEntityRenderer<GardenGnomeBlockEntity> {
    private val model = GnomeModel(ctx.bakeLayer(GnomeModel.LAYER_LOCATION))
    override fun render(be: GardenGnomeBlockEntity, partial: Float, pose: PoseStack, buffers: MultiBufferSource, light: Int, overlay: Int) {
        val state = be.blockState
        pose.pushPose()
        pose.translate(0.5, 1.5, 0.5)
        pose.mulPose(Axis.XP.rotationDegrees(180f))
        pose.mulPose(Axis.YP.rotationDegrees(state.getValue(net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING).toYRot()))
        model.setPose(state.getValue(GardenGnomeBlock.POSE))
        val texture = pazResource("textures/block/garden_gnome/${state.getValue(GardenGnomeBlock.COLOR).serializedName}.png")
        model.renderToBuffer(pose, buffers.getBuffer(model.renderType(texture)), light, overlay, 1f, 1f, 1f, 1f)
        pose.popPose()
    }
}

/** Upstream client/renderer/SunBatteryRenderer.kt: a little sun inside, growing with the charge. */
class SunBatteryRenderer : BlockEntityRenderer<SunBatteryBlockEntity> {
    override fun render(be: SunBatteryBlockEntity, partial: Float, pose: PoseStack, buffers: MultiBufferSource, light: Int, overlay: Int) {
        val charge = be.blockState.getValue(SunBatteryBlock.LEVEL) / 15f
        if (charge <= 0f) return
        val out = SunBatteryBlock.connectedDirection(be.blockState)
        val at = 0.33 - 0.5 // from the middle of the block, towards the side it hangs on
        BatterySun.render(be.level, partial, pose, buffers, charge, 0.5 + out.stepX * at, 0.5 + out.stepY * at, 0.5 + out.stepZ * at)
    }
}

/** Upstream client/renderer/TimeMachineRenderer.kt: the same little sun, in the battery on the machine. */
class TimeMachineRenderer : BlockEntityRenderer<joshxviii.plantz.timemachine.TimeMachineBlockEntity> {
    override fun render(be: joshxviii.plantz.timemachine.TimeMachineBlockEntity, partial: Float, pose: PoseStack, buffers: MultiBufferSource, light: Int, overlay: Int) {
        val charge = be.blockState.getValue(joshxviii.plantz.timemachine.TimeMachineBlock.LEVEL) / 15f
        if (charge <= 0f) return
        val facing = be.blockState.getValue(joshxviii.plantz.timemachine.TimeMachineBlock.FACING)
        BatterySun.render(be.level, partial, pose, buffers, charge, 0.5 + facing.stepX * 0.25, 0.45, 0.5 + facing.stepZ * 0.25)
    }
}

object BatterySun {
    private val texture = pazResource("textures/block/solar_battery_sun.png")
    fun render(level: net.minecraft.world.level.Level?, partial: Float, pose: PoseStack, buffers: MultiBufferSource, charge: Float, x: Double, y: Double, z: Double) {
        val time = ((level?.gameTime ?: 0L) % 24000) + partial
        val scale = sqrt(charge) * 0.9f
        pose.pushPose()
        pose.translate(x, y, z)
        pose.scale(scale, scale, scale)
        pose.mulPose(Minecraft.getInstance().entityRenderDispatcher.cameraOrientation())
        pose.mulPose(Axis.YP.rotation(time * 0.04f))
        val buffer = buffers.getBuffer(RenderType.beaconBeam(texture, true))
        disc(buffer, pose.last())
        pose.mulPose(Axis.YP.rotation(Math.PI.toFloat() * 0.5f))
        disc(buffer, pose.last())
        pose.popPose()
    }
    private fun disc(buffer: VertexConsumer, p: PoseStack.Pose) {
        fun v(x: Float, y: Float, u: Float, v: Float) = buffer.vertex(p.pose(), x, y, 0f).color(255, 255, 0, 220).uv(u, v)
            .uv2(LightTexture.FULL_BRIGHT).normal(p.normal(), 0f, 1f, 0f).endVertex()
        v(-.5f, -.5f, 0f, 0f); v(.5f, -.5f, 1f, 0f); v(.5f, .5f, 1f, 1f); v(-.5f, .5f, 0f, 1f)
        v(-.5f, -.5f, 0f, 0f); v(-.5f, .5f, 0f, 1f); v(.5f, .5f, 1f, 1f); v(.5f, -.5f, 1f, 0f)
    }
}

/** Upstream client/renderer/PlantPotMinecartRenderer.kt: the pot, a bit bigger so it fills the cart. */
class PlantPotMinecartRenderer(ctx: EntityRendererProvider.Context) : MinecartRenderer<PlantPotMinecart>(ctx, ModelLayers.MINECART) {
    override fun renderMinecartContents(cart: PlantPotMinecart, partial: Float, state: BlockState, pose: PoseStack, buffers: MultiBufferSource, light: Int) {
        pose.translate(-0.5 / 3, 0.15, -0.5 / 3)
        pose.scale(4 / 3f, 4 / 3f, 4 / 3f)
        super.renderMinecartContents(cart, partial, state, pose, buffers, light)
    }
}
