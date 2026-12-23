package joshxviii.plantz.client.renderer

import com.mojang.blaze3d.vertex.PoseStack
import com.mojang.math.Axis
import joshxviii.plantz.block.FlagBlock
import joshxviii.plantz.block.FlagBlockEntity
import joshxviii.plantz.client.RaidClient
import joshxviii.plantz.item.PazItems
import joshxviii.plantz.pazResource
import net.minecraft.client.Minecraft
import net.minecraft.client.model.geom.ModelLayerLocation
import net.minecraft.client.model.geom.PartPose
import net.minecraft.client.model.geom.builders.CubeListBuilder
import net.minecraft.client.model.geom.builders.LayerDefinition
import net.minecraft.client.model.geom.builders.MeshDefinition
import net.minecraft.client.renderer.MultiBufferSource
import net.minecraft.client.renderer.RenderType
import net.minecraft.client.renderer.blockentity.BeaconRenderer
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider
import net.minecraft.world.level.block.state.properties.RotationSegment
import net.minecraft.world.phys.Vec3
import kotlin.math.pow

/** Port of upstream client/renderer/FlagRenderer.kt + model/FlagBlockModel.java: the cloth, and a green beam over the flag during raids. */
class FlagRenderer(context: BlockEntityRendererProvider.Context) : BlockEntityRenderer<FlagBlockEntity> {
    companion object {
        val LAYER = ModelLayerLocation(pazResource("flag"), "main")
        private val PLANTZ = pazResource("textures/block/plantz_flag.png")
        private val BRAINZ = pazResource("textures/block/brainz_flag.png")
        private const val MINIMUM_BEAM_DISTANCE = 32f
        fun createBodyLayer(): LayerDefinition {
            val mesh = MeshDefinition()
            mesh.root.addOrReplaceChild("flag", CubeListBuilder.create().texOffs(0, 0).addBox(-0.5f, -5.5f, 0f, 1f, 11f, 12f), PartPose.offsetAndRotation(0f, 17.5f, 0.5f, 0f, 0f, -3.1416f))
            return LayerDefinition.create(mesh, 32, 32)
        }
    }
    private val flag = context.bakeLayer(LAYER)

    override fun render(be: FlagBlockEntity, partialTick: Float, pose: PoseStack, buffers: MultiBufferSource, light: Int, overlay: Int) {
        val state = be.blockState
        if (RaidClient.isActive() && be.maxHealth > 100) {
            val c = Minecraft.getInstance().gameRenderer.mainCamera.position.subtract(Vec3.atCenterOf(be.blockPos)).horizontalDistance().toFloat()
            if (c > MINIMUM_BEAM_DISTANCE) { // wider the further away you are
                val s = (c - MINIMUM_BEAM_DISTANCE).pow(.8f) / c
                BeaconRenderer.renderBeaconBeam(pose, buffers, BeaconRenderer.BEAM_LOCATION, partialTick, 1f, be.level!!.gameTime, 0, 1024, floatArrayOf(0x11 / 255f, 0xEE / 255f, 0x22 / 255f), s, s * 1.5f)
            }
        }
        pose.pushPose()
        pose.translate(0.5f, 0f, 0.5f)
        pose.mulPose(Axis.YP.rotationDegrees(-RotationSegment.convertToDegrees(state.getValue(FlagBlock.ROTATION)) + 90f))
        flag.render(pose, buffers.getBuffer(RenderType.entitySolid(if (state.`is`(PazItems.PLANTZ_FLAG.get())) PLANTZ else BRAINZ)), light, overlay)
        pose.popPose()
    }
    override fun shouldRenderOffScreen(be: FlagBlockEntity): Boolean = true
    override fun getViewDistance(): Int = Minecraft.getInstance().options.effectiveRenderDistance * 16
    override fun shouldRender(be: FlagBlockEntity, camera: Vec3): Boolean = Vec3.atCenterOf(be.blockPos).multiply(1.0, 0.0, 1.0).closerThan(camera.multiply(1.0, 0.0, 1.0), viewDistance.toDouble())
}
