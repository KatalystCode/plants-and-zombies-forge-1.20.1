package joshxviii.plantz.client.renderer

import com.mojang.blaze3d.vertex.PoseStack
import com.mojang.math.Axis
import joshxviii.plantz.entity.zombie.NewspaperZombie
import joshxviii.plantz.item.DoorShieldItem
import joshxviii.plantz.item.PazItems
import joshxviii.plantz.pazResource
import net.minecraft.client.Minecraft
import net.minecraft.client.model.HumanoidModel
import net.minecraft.client.model.geom.ModelPart
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer
import net.minecraft.client.renderer.MultiBufferSource
import net.minecraft.client.renderer.entity.RenderLayerParent
import net.minecraft.client.renderer.entity.layers.RenderLayer
import net.minecraft.client.renderer.texture.OverlayTexture
import net.minecraft.world.entity.EquipmentSlot
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.entity.player.Player
import net.minecraft.world.item.ItemDisplayContext
import net.minecraft.world.item.ItemStack
import net.minecraft.world.level.block.DoorBlock
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf

/**
 * Port of upstream client/renderer/BodyItemAttachmentRenderLayer.kt (DuckyTubeRenderLayer, BodyBlockerRenderLayer,
 * RollerSkateRenderLayer): worn items drawn with their "head" display model on the body / legs of humanoid models.
 */
class GearAttachmentLayer<T : LivingEntity, M : HumanoidModel<T>>(parent: RenderLayerParent<T, M>) : RenderLayer<T, M>(parent) {
    companion object {
        val SKATE_LEFT = pazResource("block/roller_skate_left")
        val SKATE_RIGHT = pazResource("block/roller_skate_right")
    }

    override fun render(poseStack: PoseStack, buffers: MultiBufferSource, light: Int, entity: T, limbSwing: Float, limbSwingAmount: Float,
                        partialTick: Float, ageInTicks: Float, netHeadYaw: Float, headPitch: Float) {
        if (entity.isInvisible) return
        val mc = Minecraft.getInstance()
        for (slot in listOf(EquipmentSlot.LEGS, EquipmentSlot.CHEST)) {
            val stack = entity.getItemBySlot(slot)
            if (!(stack.`is`(PazItems.DUCKY_TUBE.get()) || stack.`is`(PazItems.COFFIN.get()))) continue
            poseStack.pushPose()
            parentModel.body.translateAndRotate(poseStack)
            if (stack.`is`(PazItems.COFFIN.get())) parentModel.head.y -= 3f // upstream: headgear sits a bit higher, on the coffin
            poseStack.mulPose(Axis.ZP.rotationDegrees(180f))
            if (entity.isBaby) { poseStack.scale(0.5f, 0.5f, 0.5f); poseStack.translate(0.0, 0.5, 0.0) }
            mc.itemRenderer.renderStatic(entity, stack, ItemDisplayContext.HEAD, false, poseStack, buffers, entity.level(), light,
                OverlayTexture.NO_OVERLAY, entity.id + slot.ordinal)
            poseStack.popPose()
        }
        // upstream DyeVatRenderLayer: the paint tank on the back of whoever holds a dye blaster ("head" display = the tank)
        listOf(entity.mainHandItem, entity.offhandItem).firstOrNull { it.`is`(PazItems.DYE_BLASTER.get()) }?.let { stack ->
            poseStack.pushPose()
            parentModel.body.translateAndRotate(poseStack)
            poseStack.mulPose(Axis.ZP.rotationDegrees(180f))
            mc.itemRenderer.renderStatic(entity, stack, ItemDisplayContext.HEAD, false, poseStack, buffers, entity.level(), light,
                OverlayTexture.NO_OVERLAY, entity.id)
            poseStack.popPose()
        }
        val feet = entity.getItemBySlot(EquipmentSlot.FEET)
        if (feet.`is`(PazItems.ROLLER_SKATES.get()) && feet.tag?.getBoolean(joshxviii.plantz.entity.zombie.ElectricSlide.HIDDEN_TAG) != true) {
            renderSkate(poseStack, buffers, light, feet, parentModel.leftLeg, SKATE_LEFT)
            renderSkate(poseStack, buffers, light, feet, parentModel.rightLeg, SKATE_RIGHT)
        }
    }

    private fun renderSkate(poseStack: PoseStack, buffers: MultiBufferSource, light: Int, stack: ItemStack, leg: ModelPart,
                            model: net.minecraft.resources.ResourceLocation) {
        val mc = Minecraft.getInstance()
        val baked = mc.modelManager.getModel(model)
        poseStack.pushPose()
        leg.translateAndRotate(poseStack)
        poseStack.mulPose(Axis.ZP.rotationDegrees(180f))
        mc.itemRenderer.render(stack, ItemDisplayContext.HEAD, false, poseStack, buffers, light, OverlayTexture.NO_OVERLAY, baked)
        poseStack.popPose()
    }
}

/** Upstream DoorShieldItemModel: draws the stored door's two block halves (1.20.1: a BEWLR on a builtin/entity model). */
class DoorShieldRenderer : BlockEntityWithoutLevelRenderer(
    Minecraft.getInstance().blockEntityRenderDispatcher, Minecraft.getInstance().entityModels) {
    companion object { val INSTANCE: DoorShieldRenderer by lazy { DoorShieldRenderer() } }

    override fun renderByItem(stack: ItemStack, context: ItemDisplayContext, poseStack: PoseStack, buffers: MultiBufferSource, light: Int, overlay: Int) {
        val door = DoorShieldItem.doorOf(stack)
        val lower = door.defaultBlockState().setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER)
        val upper = lower.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER)
        val br = Minecraft.getInstance().blockRenderer
        poseStack.pushPose()
        poseStack.translate(0.0, 0.0, -8 / 16.0)
        br.renderSingleBlock(lower, poseStack, buffers, light, overlay)
        poseStack.translate(0.0, 1.0, 0.0)
        br.renderSingleBlock(upper, poseStack, buffers, light, overlay)
        poseStack.popPose()
    }
}

/** Item properties standing in for upstream's 26.x item-model selects. */
object GearItemProperties {
    fun register() {
        // door_shield.json: players show the lowered door unless blocking; everyone else always holds it up
        net.minecraft.client.renderer.item.ItemProperties.register(PazItems.DOOR_SHIELD.get(), pazResource("blocking")) { stack, _, entity, _ ->
            if (entity == null) 0f
            else if (entity !is Player || (entity.isUsingItem && entity.useItem == stack)) 1f else 0f
        }
        // a letter that was written on but not sealed yet
        net.minecraft.client.renderer.item.ItemProperties.register(PazItems.LETTER.get(), pazResource("opened")) { stack, _, _, _ ->
            if (joshxviii.plantz.mail.LetterData.isOpen(stack)) 1f else 0f
        }
        net.minecraft.client.renderer.item.ItemProperties.register(PazItems.DYE_BLASTER.get(), pazResource("loaded")) { stack, _, _, _ ->
            if (joshxviii.plantz.item.DyeBlasterItem.loadedColor(stack) != null) 1f else 0f
        }
        for (staff in listOf(PazItems.BARON_STAFF.get(), PazItems.SUN_STAFF.get()))
            net.minecraft.client.renderer.item.ItemProperties.register(staff, pazResource("using")) { stack, _, entity, _ -> if (entity != null && entity.isUsingItem && entity.useItem == stack) 1f else 0f }
        net.minecraft.client.renderer.item.ItemProperties.register(PazItems.BLUEPRINT.get(), pazResource("machine")) { stack, _, _, _ -> joshxviii.plantz.item.BlueprintItem.modelIndex(stack) }
        // newspaper.json: Newspaper Zombies hold the big open paper; a reader sees tonight's article (moon phase)
        net.minecraft.client.renderer.item.ItemProperties.register(PazItems.NEWSPAPER.get(), pazResource("newspaper")) { stack, level, entity, _ ->
            when {
                entity is NewspaperZombie -> 1f
                entity != null && entity.isUsingItem && entity.useItem == stack ->
                    0.1f + 0.1f * ((level ?: entity.level()).moonPhase % 8)
                else -> 0f
            }
        }
    }
}
