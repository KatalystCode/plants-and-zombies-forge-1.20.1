package joshxviii.plantz.client.renderer.entity

import com.mojang.blaze3d.vertex.PoseStack
import com.mojang.math.Axis
import joshxviii.plantz.entity.gnome.Gnome
import joshxviii.plantz.model.GnomeArmorModel
import joshxviii.plantz.model.GnomeModel
import joshxviii.plantz.pazResource
import net.minecraft.client.Minecraft
import net.minecraft.client.model.HumanoidModel.ArmPose
import net.minecraft.client.model.SkullModelBase
import net.minecraft.client.model.geom.ModelLayerLocation
import net.minecraft.client.renderer.MultiBufferSource
import net.minecraft.client.renderer.RenderType
import net.minecraft.client.renderer.Sheets
import net.minecraft.client.renderer.blockentity.SkullBlockRenderer
import net.minecraft.client.renderer.entity.EntityRendererProvider
import net.minecraft.client.renderer.entity.ItemRenderer
import net.minecraft.client.renderer.entity.MobRenderer
import net.minecraft.client.renderer.entity.RenderLayerParent
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer
import net.minecraft.client.renderer.entity.layers.RenderLayer
import net.minecraft.client.renderer.texture.OverlayTexture
import net.minecraft.nbt.NbtUtils
import net.minecraft.resources.ResourceLocation
import net.minecraft.world.entity.EquipmentSlot
import net.minecraft.world.entity.HumanoidArm
import net.minecraft.world.item.ArmorItem
import net.minecraft.world.item.BlockItem
import net.minecraft.world.item.BowItem
import net.minecraft.world.item.DyeableLeatherItem
import net.minecraft.world.item.ItemDisplayContext
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.TridentItem
import net.minecraft.world.item.armortrim.ArmorTrim
import net.minecraft.world.level.block.AbstractSkullBlock
import net.minecraft.world.level.block.SkullBlock
import net.minecraftforge.client.ForgeHooksClient

/** Port of upstream client/renderer/entity/GnomeRenderer.kt. */
class GnomeRenderer(ctx: EntityRendererProvider.Context) : MobRenderer<Gnome, GnomeModel>(ctx, GnomeModel(ctx.bakeLayer(GnomeModel.LAYER_LOCATION)), 0.2f) {
    companion object {
        private fun armor(part: String) = ModelLayerLocation(pazResource("gnome_armor"), part)
        val ARMOR = mapOf(EquipmentSlot.CHEST to armor("chest"), EquipmentSlot.LEGS to armor("legs"), EquipmentSlot.FEET to armor("boots"), EquipmentSlot.HEAD to armor("head"))
    }
    init {
        addLayer(GnomeArmorLayer(this, ctx))
        addLayer(GnomeHeadLayer(this, ctx))
        addLayer(ItemInHandLayer(this, ctx.itemInHandRenderer))
    }
    override fun getTextureLocation(gnome: Gnome): ResourceLocation = gnome.variant.texture
    override fun render(gnome: Gnome, yaw: Float, partial: Float, pose: PoseStack, buffers: MultiBufferSource, light: Int) {
        model.rightArmPose = armPose(gnome, HumanoidArm.RIGHT)
        model.leftArmPose = armPose(gnome, HumanoidArm.LEFT)
        super.render(gnome, yaw, partial, pose, buffers, light)
    }
    private fun armPose(gnome: Gnome, arm: HumanoidArm): ArmPose {
        val held = if (gnome.mainArm == arm) gnome.mainHandItem else gnome.offhandItem
        return when {
            held.item is TridentItem -> ArmPose.THROW_SPEAR
            held.item is BowItem && gnome.isAggressive -> ArmPose.BOW_AND_ARROW
            else -> ArmPose.EMPTY
        }
    }
}

private class GnomeArmorLayer(parent: RenderLayerParent<Gnome, GnomeModel>, ctx: EntityRendererProvider.Context) : RenderLayer<Gnome, GnomeModel>(parent) {
    private val models = GnomeRenderer.ARMOR.mapValues { GnomeArmorModel(ctx.bakeLayer(it.value)) }
    private val trims = ctx.modelManager.getAtlas(Sheets.ARMOR_TRIMS_SHEET)
    override fun render(pose: PoseStack, buffers: MultiBufferSource, light: Int, gnome: Gnome, limbSwing: Float, limbSwingAmount: Float, partial: Float, age: Float, headYaw: Float, headPitch: Float) {
        for ((slot, model) in models) {
            val stack = gnome.getItemBySlot(slot)
            val armor = stack.item as? ArmorItem ?: continue
            if (armor.equipmentSlot != slot) continue
            model.setupAnim(gnome, limbSwing, limbSwingAmount, age, headYaw, headPitch)
            fun draw(type: String?, r: Float, g: Float, b: Float) {
                val name = ResourceLocation(armor.material.name)
                val plain = "${name.namespace}:textures/models/armor/${name.path}_layer_${if (slot == EquipmentSlot.LEGS) 2 else 1}${type?.let { "_$it" } ?: ""}.png"
                val texture = ResourceLocation(ForgeHooksClient.getArmorTexture(gnome, stack, plain, slot, type))
                model.renderToBuffer(pose, buffers.getBuffer(RenderType.armorCutoutNoCull(texture)), light, OverlayTexture.NO_OVERLAY, r, g, b, 1f)
            }
            if (armor is DyeableLeatherItem) {
                val c = armor.getColor(stack)
                draw(null, (c shr 16 and 255) / 255f, (c shr 8 and 255) / 255f, (c and 255) / 255f)
                draw("overlay", 1f, 1f, 1f)
            } else draw(null, 1f, 1f, 1f)
            ArmorTrim.getTrim(gnome.level().registryAccess(), stack).ifPresent { trim ->
                val sprite = trims.getSprite(if (slot == EquipmentSlot.LEGS) trim.innerTexture(armor.material) else trim.outerTexture(armor.material))
                model.renderToBuffer(pose, sprite.wrap(buffers.getBuffer(Sheets.armorTrimsSheet())), light, OverlayTexture.NO_OVERLAY, 1f, 1f, 1f, 1f)
            }
            if (stack.hasFoil()) model.renderToBuffer(pose, buffers.getBuffer(RenderType.armorEntityGlint()), light, OverlayTexture.NO_OVERLAY, 1f, 1f, 1f, 1f)
        }
    }
}

/** Skulls, pumpkins, cones and whatever else sits on its head. */
private class GnomeHeadLayer(parent: RenderLayerParent<Gnome, GnomeModel>, ctx: EntityRendererProvider.Context) : RenderLayer<Gnome, GnomeModel>(parent) {
    private val skulls: Map<SkullBlock.Type, SkullModelBase> = SkullBlockRenderer.createSkullRenderers(ctx.modelSet)
    override fun render(pose: PoseStack, buffers: MultiBufferSource, light: Int, gnome: Gnome, limbSwing: Float, limbSwingAmount: Float, partial: Float, age: Float, headYaw: Float, headPitch: Float) {
        val stack: ItemStack = gnome.getItemBySlot(EquipmentSlot.HEAD)
        val item = stack.item
        if (stack.isEmpty || (item is ArmorItem && item.equipmentSlot == EquipmentSlot.HEAD)) return
        pose.pushPose()
        parentModel.translateToHead(pose)
        val skull = (item as? BlockItem)?.block as? AbstractSkullBlock
        if (skull != null) {
            pose.translate(0f, -0.07421875f, 0f)
            pose.scale(1.1875f, -1.1875f, -1.1875f)
            pose.translate(-0.5, 0.0, -0.5)
            val owner = stack.tag?.takeIf { it.contains("SkullOwner", 10) }?.let { NbtUtils.readGameProfile(it.getCompound("SkullOwner")) }
            skulls[skull.type]?.let { SkullBlockRenderer.renderSkull(null, 180f, 0f, pose, buffers, light, it, SkullBlockRenderer.getRenderType(skull.type, owner)) }
        } else {
            pose.translate(0f, -0.25f - 0.1171875f, 0f)
            pose.mulPose(Axis.YP.rotationDegrees(180f))
            pose.scale(0.625f, -0.625f, -0.625f)
            Minecraft.getInstance().itemRenderer.renderStatic(gnome, stack, ItemDisplayContext.HEAD, false, pose, buffers, gnome.level(), light, OverlayTexture.NO_OVERLAY, gnome.id)
        }
        pose.popPose()
    }
}
