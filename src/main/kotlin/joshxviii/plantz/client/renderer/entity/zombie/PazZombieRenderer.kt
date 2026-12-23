package joshxviii.plantz.client.renderer.entity.zombie

import joshxviii.plantz.client.renderer.entity.plant.PlantRenderer
import joshxviii.plantz.entity.zombie.BrownCoat
import joshxviii.plantz.entity.zombie.BrownCoatVariant
import joshxviii.plantz.entity.zombie.PazZombie
import joshxviii.plantz.model.zombies.PazZombieModel
import net.minecraft.client.model.HumanoidModel
import net.minecraft.client.model.geom.ModelLayers
import net.minecraft.client.renderer.entity.EntityRendererProvider
import net.minecraft.client.renderer.entity.HumanoidMobRenderer
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer
import net.minecraft.resources.ResourceLocation
import net.minecraftforge.registries.ForgeRegistries

/**
 * Port of upstream PazZombieRenderer onto 1.20.1 HumanoidMobRenderer: held items + armor (vanilla zombie armor layers),
 * texture = textures/entity/zombie/<type>/<type>[_variant][_baby | magic name].png with the same fallback rule as plants.
 * Babies use PazZombieBabyModel (26.x baby zombie geometry). Gear + emissive layers.
 */
open class PazZombieRenderer<T : PazZombie>(
    context: EntityRendererProvider.Context,
    private val adultModel: PazZombieModel<T>,
    private val babyModel: PazZombieModel<T>? = null,
) : HumanoidMobRenderer<T, PazZombieModel<T>>(context, adultModel, 0.5f) {

    /** Upstream renders babies with a separate baby model (their *_baby textures are made for it). */
    override fun render(entity: T, yaw: Float, partialTick: Float, poseStack: com.mojang.blaze3d.vertex.PoseStack,
                        buffers: net.minecraft.client.renderer.MultiBufferSource, light: Int) {
        if (entity.state == joshxviii.plantz.ai.ZombieState.EMERGING && entity.tickCount < 1) return // upstream: not before the dig-out animation runs
        if (entity is joshxviii.plantz.entity.zombie.BaronVonBats) {
            if (entity.isTransformed) return
            shadowRadius = if (entity.teleportTime > 0) 0.5f * kotlin.math.abs(entity.teleportTime / (joshxviii.plantz.entity.zombie.BaronVonBats.TELEPORT_DURATION * 0.5f) - 1f) else 0.5f
        }
        (this as joshxviii.plantz.forge.mixin.client.LivingEntityRendererAccessor)
            .`plantz$setModel`(if (entity.isBaby && babyModel != null) babyModel else adultModel)
        super.render(entity, yaw, partialTick, poseStack, buffers, light)
    }

    /** the Pirate Captain's ghost is see-through */
    override fun getRenderType(entity: T, bodyVisible: Boolean, translucent: Boolean, glowing: Boolean): net.minecraft.client.renderer.RenderType? =
        super.getRenderType(entity, bodyVisible, translucent || entity is joshxviii.plantz.entity.zombie.PirateCaptainGhost, glowing)

    /** 26.x SCALE attribute stand-in (Zombie Yeti 1.25). */
    override fun scale(entity: T, poseStack: com.mojang.blaze3d.vertex.PoseStack, partialTick: Float) {
        super.scale(entity, poseStack, partialTick)
        if (entity is joshxviii.plantz.entity.zombie.ZombieYeti) poseStack.scale(joshxviii.plantz.entity.zombie.ZombieYeti.SCALE,
            joshxviii.plantz.entity.zombie.ZombieYeti.SCALE, joshxviii.plantz.entity.zombie.ZombieYeti.SCALE)
        if (entity is joshxviii.plantz.entity.zombie.Gargantuar) joshxviii.plantz.entity.zombie.Gargantuar.SCALE.let { poseStack.scale(it, it, it) }
        if (entity.isBossified) PazZombie.BOSS_SCALE.let { poseStack.scale(it, it, it) }
    }

    init {
        // Order matters. Layers that draw the parent model itself (which applies the model's "root" part) come first, then
        // RootPoseLayer moves the pose to that root for everything after it: head item, held items, gear, armor. 26.x does
        // this inside each layer (root().translateAndRotate); 1.20.1's vanilla layers ignore the root.
        layers.add(0, EmissiveZombieLayer(this))
        layers.add(1, RootPoseLayer(this))
        layers.add(2, joshxviii.plantz.client.renderer.GearAttachmentLayer(this)) // before the head item: a coffin moves it
        addLayer(SizedArmorLayer(this,
            HumanoidModel(context.bakeLayer(ModelLayers.ZOMBIE_INNER_ARMOR)),
            HumanoidModel(context.bakeLayer(ModelLayers.ZOMBIE_OUTER_ARMOR)),
            context.modelManager))
    }

    override fun getTextureLocation(entity: T): ResourceLocation = PlantRenderer.resolveTexture(baseFor(entity), suffixesFor(entity))

    companion object {
        fun baseFor(entity: PazZombie): String {
            val name = ForgeRegistries.ENTITY_TYPES.getKey(entity.type)?.path ?: "browncoat"
            return "textures/entity/zombie/$name/$name"
        }
        /** upstream textureExtra + getSuffixes (a magic name replaces the other suffixes) */
        fun suffixesFor(entity: PazZombie): List<String> {
            val magic = entity.customName?.string?.lowercase()
            if (magic == "tugboat" || magic == "mustache") return listOf(magic)
            return buildList {
                when (entity) {
                    is BrownCoat -> add(entity.variant.suffix)
                    is joshxviii.plantz.entity.zombie.NewspaperZombie -> if (entity.isAngry()) add("angry")
                    is joshxviii.plantz.entity.zombie.AllStar -> add(entity.variant.suffix)
                    is joshxviii.plantz.entity.zombie.Gargantuar -> { add(entity.variant.suffix); if (entity.hasImp) add("imp") }
                    is joshxviii.plantz.entity.zombie.RoboZombie -> add(entity.variant.suffix)
                    is joshxviii.plantz.entity.zombie.SuperBrainz -> add(entity.variant.suffix)
                    is joshxviii.plantz.entity.zombie.ElectricSlide -> add(entity.variant.suffix)
                    is joshxviii.plantz.entity.zombie.DiggerZombie -> add(entity.variant.suffix)
                    is joshxviii.plantz.entity.zombie.Imp -> { add(entity.variant.suffix); if (entity.primed) add("primed") }
                    else -> {}
                }
                if (entity.isBaby) add("baby")
            }.filter { it.isNotEmpty() }
        }
    }
}

/** 26.x has separate armor models for its small baby zombies; here the adult armor is shrunk onto each part of the baby. */
private class SizedArmorLayer<T : PazZombie>(parent: net.minecraft.client.renderer.entity.RenderLayerParent<T, PazZombieModel<T>>, inner: HumanoidModel<T>, outer: HumanoidModel<T>, models: net.minecraft.client.resources.model.ModelManager) :
    HumanoidArmorLayer<T, PazZombieModel<T>, HumanoidModel<T>>(parent, inner, outer, models) {
    override fun setPartVisibility(armor: HumanoidModel<T>, slot: net.minecraft.world.entity.EquipmentSlot) {
        super.setPartVisibility(armor, slot)
        if (parentModel !is joshxviii.plantz.model.zombies.PazZombieBabyModel<*>) return
        armor.young = false
        fun fit(p: net.minecraft.client.model.geom.ModelPart, xz: Float, y: Float, dx: Float = 0f, dy: Float = 0f) { p.xScale = xz; p.yScale = y; p.zScale = xz; p.x += dx; p.y += dy }
        fit(armor.head, 0.75f, 0.75f, dy = -0.25f); fit(armor.hat, 0.75f, 0.75f, dy = -0.25f)
        fit(armor.body, 0.5f, 5 / 12f, dy = -2.5f)
        fit(armor.rightArm, 0.5f, 5 / 12f, dx = 0.5f, dy = 0.33f); fit(armor.leftArm, 0.5f, 5 / 12f, dx = -0.5f, dy = 0.33f)
        fit(armor.rightLeg, 0.5f, 1 / 3f); fit(armor.leftLeg, 0.5f, 1 / 3f)
    }
}

/** Upstream EmissiveZombieLayer: <texture>_emissive full-bright (angry Newspaper Zombie eyes, Giga All-Star). */
class EmissiveZombieLayer<T : PazZombie, M : PazZombieModel<T>>(parent: net.minecraft.client.renderer.entity.RenderLayerParent<T, M>) :
    net.minecraft.client.renderer.entity.layers.RenderLayer<T, M>(parent) {
    override fun render(poseStack: com.mojang.blaze3d.vertex.PoseStack, buffers: net.minecraft.client.renderer.MultiBufferSource, light: Int,
                        entity: T, limbSwing: Float, limbSwingAmount: Float, partialTick: Float, ageInTicks: Float, netHeadYaw: Float, headPitch: Float) {
        if (entity.isInvisible) return
        val tex = PlantRenderer.resolveOptional(PazZombieRenderer.baseFor(entity), PazZombieRenderer.suffixesFor(entity), "emissive") ?: return
        parentModel.renderToBuffer(poseStack, buffers.getBuffer(joshxviii.plantz.client.renderer.PazRenderTypes.glow(tex)), 0xF000F0,
            net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY, 1f, 1f, 1f, 1f)
    }
}

/** Leaves the pose stack at the model's root part for the layers after it (LivingEntityRenderer pops the whole pose at the end). */
class RootPoseLayer<T : PazZombie, M : PazZombieModel<T>>(parent: net.minecraft.client.renderer.entity.RenderLayerParent<T, M>) :
    net.minecraft.client.renderer.entity.layers.RenderLayer<T, M>(parent) {
    override fun render(poseStack: com.mojang.blaze3d.vertex.PoseStack, buffers: net.minecraft.client.renderer.MultiBufferSource, light: Int,
                        entity: T, limbSwing: Float, limbSwingAmount: Float, partialTick: Float, ageInTicks: Float, netHeadYaw: Float, headPitch: Float) {
        parentModel.applyRootPose(poseStack)
    }
}

/** Port of upstream ZombieGoatRenderer. */
class ZombieGoatRenderer(context: EntityRendererProvider.Context) :
    net.minecraft.client.renderer.entity.MobRenderer<joshxviii.plantz.entity.zombie.ZombieGoat, joshxviii.plantz.model.zombies.ZombieGoatModel>(context,
        joshxviii.plantz.model.zombies.ZombieGoatModel(context.bakeLayer(joshxviii.plantz.model.zombies.ZombieGoatModel.LAYER_LOCATION)), 0.4f) {
    override fun getTextureLocation(entity: joshxviii.plantz.entity.zombie.ZombieGoat): ResourceLocation = joshxviii.plantz.pazResource("textures/entity/zombie/zombie_goat/zombie_goat.png")
}
