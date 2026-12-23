package joshxviii.plantz.client.renderer.entity.plant

import com.mojang.blaze3d.vertex.PoseStack
import joshxviii.plantz.entity.plant.ExplosivePlant
import joshxviii.plantz.entity.plant.KernelPult
import joshxviii.plantz.entity.plant.Plant
import joshxviii.plantz.entity.plant.WallNut
import joshxviii.plantz.model.plants.PlantModel
import joshxviii.plantz.pazResource
import net.minecraft.client.Minecraft
import net.minecraft.client.renderer.MultiBufferSource
import net.minecraft.client.renderer.entity.EntityRendererProvider
import net.minecraft.client.renderer.entity.MobRenderer
import net.minecraft.resources.ResourceLocation
import net.minecraftforge.registries.ForgeRegistries
import kotlin.math.pow

/**
 * Port of upstream PlantRenderer (26.x submit/render-state pipeline -> 1.20.1 MobRenderer.render).
 * A plant worn on a head is drawn by WornPlantLayer instead, through renderOnHead. The tier outline is in Plant.isCurrentlyGlowing/getTeamColor.
 */
open class PlantRenderer(context: EntityRendererProvider.Context, model: PlantModel, private val babyModel: PlantModel? = null) :
    MobRenderer<Plant, PlantModel>(context, model, 0.5f * 0.9f) {
    private val defaultModel = model

    init {
        addLayer(EmissivePlantLayer(this))
        addLayer(SunGlowLayer(this))
        addLayer(PumpkinArmorLayer(context, this))
    }

    override fun getFlipDegrees(entity: Plant): Float = 0f

    override fun scale(entity: Plant, poseStack: PoseStack, partialTick: Float) {
        super.scale(entity, poseStack, partialTick)
        if (entity is ExplosivePlant) { // upstream swell wobble (creeper-like)
            var g = entity.getSwelling(partialTick)
            val wobble = 1.0f + net.minecraft.util.Mth.sin(g * 100.0f) * g * 0.01f
            g = g.coerceIn(0.0f, 1.0f)
            val s = (1.0f + g.pow(6) * 0.4f) * wobble
            val hs = (1.0f + g.pow(6) * 0.1f) / wobble
            poseStack.scale(s, hs, s)
        }
        if (entity is joshxviii.plantz.entity.plant.TangleKelp) joshxviii.plantz.entity.plant.TangleKelp.SCALE.let { poseStack.scale(it, it, it) }
        if (entity is joshxviii.plantz.entity.plant.RoyalSunflower) poseStack.scale(1.5f, 1.5f, 1.5f) // upstream RoyalSunflowerRenderer
        val deathScale = (1f - entity.deathTime / 20f).coerceIn(0f, 1f).pow(0.3f)
        poseStack.scale(deathScale, deathScale, deathScale)
    }

    override fun getWhiteOverlayProgress(entity: Plant, partialTick: Float): Float {
        if (entity !is ExplosivePlant) return 0f
        val step = entity.getSwelling(partialTick)
        return if ((step * 10.0f).toInt() % 2 == 0) 0.0f else step.coerceIn(0.5f, 1.0f)
    }

    override fun render(entity: Plant, yaw: Float, partialTick: Float, poseStack: PoseStack, buffers: MultiBufferSource, light: Int) {
        if (babyModel != null) (this as joshxviii.plantz.forge.mixin.client.LivingEntityRendererAccessor)
            .`plantz$setModel`(if (entity.isBaby) babyModel else defaultModel)
        updateClientRoll(entity)
        super.render(entity, yaw, partialTick, poseStack, buffers, light)
    }

    private var onHead = false
    override fun shouldRender(entity: Plant, frustum: net.minecraft.client.renderer.culling.Frustum, x: Double, y: Double, z: Double): Boolean =
        entity.attachedEntity !is net.minecraft.world.entity.player.Player && super.shouldRender(entity, frustum, x, y, z)
    override fun shouldShowName(entity: Plant): Boolean = !onHead && super.shouldShowName(entity)

    /** Draws the plant with the given turn instead of its own (upstream copies its render state for this). */
    fun renderOnHead(e: Plant, body: Float, head: Float, pitch: Float, partialTick: Float, pose: PoseStack, buffers: MultiBufferSource, light: Int) {
        val old = floatArrayOf(e.yBodyRot, e.yBodyRotO, e.yHeadRot, e.yHeadRotO, e.xRot, e.xRotO)
        e.yBodyRot = body; e.yBodyRotO = body; e.yHeadRot = head; e.yHeadRotO = head; e.xRot = pitch; e.xRotO = pitch
        onHead = true
        try { render(e, body, partialTick, pose, buffers, light) } finally {
            onHead = false
            e.yBodyRot = old[0]; e.yBodyRotO = old[1]; e.yHeadRot = old[2]; e.yHeadRotO = old[3]; e.xRot = old[4]; e.xRotO = old[5]
        }
    }

    override fun getTextureLocation(entity: Plant): ResourceLocation = resolveTexture(baseFor(entity), suffixesFor(entity))

    companion object {
        const val TEXTURE_PATH = PlantRenderState.TEXTURE_PATH
        private val cache = HashMap<String, ResourceLocation?>()
        /** Set while the almanac draws a plant you haven't found yet: only its shape, no glow or pumpkin. */
        var silhouette = false

        fun baseFor(entity: Plant): String {
            val name = ForgeRegistries.ENTITY_TYPES.getKey(entity.type)?.path ?: "peashooter"
            return "$TEXTURE_PATH/$name/$name"
        }

        fun suffixesFor(entity: Plant): List<String> = buildList {
            when (entity) { // upstream textureExtra
                is WallNut -> when {
                    entity.damagedPercent >= 0.75f -> add("damage_medium")
                    entity.damagedPercent >= 0.5f -> add("damage_low")
                }
                is KernelPult -> if (entity.hasButterShot) add("butter")
                is joshxviii.plantz.entity.plant.Marigold -> if (entity.color != joshxviii.plantz.entity.plant.MarigoldColor.NONE) add(entity.color.title)
                else -> {}
            }
            if (entity.isBaby) add("baby")
            if (entity.isAsleep || entity.deathTime > 0) add("sleep")
        }

        /** Upstream glowPercent: sun producers glow while cooling down after making sun. */
        fun glowPercent(entity: Plant): Float = when (entity) {
            is joshxviii.plantz.entity.plant.Sunflower, is joshxviii.plantz.entity.plant.SunShroom ->
                if (entity.state != joshxviii.plantz.ai.PlantState.COOLDOWN || entity.isAsleep || entity.isGrowingSeeds) 0f
                else 1f - (entity.cooldown.coerceIn(0, 100) / 100f)
            is joshxviii.plantz.entity.plant.Marigold ->
                if (!entity.isGrowingSeeds) 0f else (entity.receivedSun / entity.sunRequiredForSeeds().toFloat()).coerceAtMost(1f)
            is ExplosivePlant -> entity.getSwelling(Minecraft.getInstance().frameTime).coerceIn(0f, 1f)
            else -> 0f
        }

        /** Upstream updateClientRoll; upstream turns the full tick distance on every drawn frame, here it is scaled to the frame time. */
        private fun updateClientRoll(entity: Plant) {
            val mc = Minecraft.getInstance()
            if (mc.isPaused) return
            if (!entity.rolling) { entity.rollRotation.identity(); return }
            val dx = (entity.x - entity.xo).toFloat(); val dz = (entity.z - entity.zo).toFloat()
            val distance = kotlin.math.sqrt(dx * dx + dz * dz)
            if (distance < 1e-4f) return
            val yaw = net.minecraft.util.Mth.DEG_TO_RAD * (180.0f - entity.yRot)
            val cos = net.minecraft.util.Mth.cos(yaw); val sin = net.minecraft.util.Mth.sin(-yaw)
            val localDx = dx * cos + dz * sin; val localDz = dx * sin - dz * cos
            var ax = localDz; var az = -localDx
            val len = kotlin.math.sqrt(ax * ax + az * az)
            if (len < 1e-4f) return
            ax /= len; az /= len
            val angle = distance * mc.deltaFrameTime / 0.5f // half a block radius
            org.joml.Quaternionf().fromAxisAngleRad(ax, 0f, az, angle).mul(entity.rollRotation, entity.rollRotation)
            entity.rollRotation.normalize()
        }

        /** Like resolveTexture with an extra last suffix ("emissive"/"glow"), but null when no such texture exists. */
        fun resolveOptional(base: String, suffixes: List<String>, extra: String): ResourceLocation? {
            val key = base + "|" + suffixes.joinToString(",") + "|" + extra
            if (cache.containsKey(key)) return cache[key]
            return run {
                val rm = Minecraft.getInstance().resourceManager
                val n = suffixes.size
                val subsets = (0 until (1 shl n)).map { mask -> suffixes.filterIndexed { i, _ -> mask and (1 shl i) != 0 } }
                    .sortedByDescending { it.size }
                for (sub in subsets) {
                    val candidate = pazResource("${base}_${(sub + extra).joinToString("_")}.png")
                    if (rm.getResource(candidate).isPresent) return@run candidate
                }
                null
            }.also { cache[key] = it }
        }

        /** Same rule as upstream RenderingUtils.resolveTextureLocation: longest existing suffix combo wins, else base. */
        fun resolveTexture(base: String, suffixes: List<String>): ResourceLocation {
            val key = base + "|" + suffixes.joinToString(",")
            return cache.getOrPut(key) {
                val rm = Minecraft.getInstance().resourceManager
                // every order-preserving subset of the suffixes, largest first (upstream permutation rule)
                val n = suffixes.size
                val subsets = (1 until (1 shl n)).map { mask -> suffixes.filterIndexed { i, _ -> mask and (1 shl i) != 0 } }
                    .sortedByDescending { it.size }
                for (sub in subsets) {
                    val candidate = pazResource("${base}_${sub.joinToString("_")}.png")
                    if (rm.getResource(candidate).isPresent) return@getOrPut candidate
                }
                pazResource("$base.png")
            }!!
        }
    }
}

/** Upstream EmissivePlantLayer: <texture>_emissive drawn full-bright (Lightning Reed). */
class EmissivePlantLayer(parent: net.minecraft.client.renderer.entity.RenderLayerParent<Plant, PlantModel>) :
    net.minecraft.client.renderer.entity.layers.RenderLayer<Plant, PlantModel>(parent) {
    override fun render(poseStack: PoseStack, buffers: MultiBufferSource, light: Int, entity: Plant, limbSwing: Float, limbSwingAmount: Float,
                        partialTick: Float, ageInTicks: Float, netHeadYaw: Float, headPitch: Float) {
        if (entity.isInvisible || PlantRenderer.silhouette) return
        val tex = PlantRenderer.resolveOptional(PlantRenderer.baseFor(entity), PlantRenderer.suffixesFor(entity), "emissive") ?: return
        parentModel.renderToBuffer(poseStack, buffers.getBuffer(joshxviii.plantz.client.renderer.PazRenderTypes.glow(tex)), 0xF000F0,
            net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY, 1f, 1f, 1f, 1f)
    }
}

/** Upstream SunGlowLayer: <texture>_glow faded in by glowPercent (Sunflower, Sun-shroom). */
class SunGlowLayer(parent: net.minecraft.client.renderer.entity.RenderLayerParent<Plant, PlantModel>) :
    net.minecraft.client.renderer.entity.layers.RenderLayer<Plant, PlantModel>(parent) {
    override fun render(poseStack: PoseStack, buffers: MultiBufferSource, light: Int, entity: Plant, limbSwing: Float, limbSwingAmount: Float,
                        partialTick: Float, ageInTicks: Float, netHeadYaw: Float, headPitch: Float) {
        if (entity.isInvisible || PlantRenderer.silhouette) return
        val alpha = PlantRenderer.glowPercent(entity)
        if (alpha <= 0f) return
        val tex = PlantRenderer.resolveOptional(PlantRenderer.baseFor(entity), PlantRenderer.suffixesFor(entity), "glow") ?: return
        parentModel.renderToBuffer(poseStack, buffers.getBuffer(net.minecraft.client.renderer.RenderType.entityTranslucentEmissive(tex)), 0xF000F0,
            net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY, 1f, 1f, 1f, alpha)
    }
}

/** Upstream PumpkinArmorLayer: a Pumpkin worn by another plant, as a hat where the model has a locator_hat, else around its foot. */
class PumpkinArmorLayer(context: EntityRendererProvider.Context, parent: net.minecraft.client.renderer.entity.RenderLayerParent<Plant, PlantModel>) :
    net.minecraft.client.renderer.entity.layers.RenderLayer<Plant, PlantModel>(parent) {
    private val pot = joshxviii.plantz.model.plants.PumpkinModel(context.bakeLayer(joshxviii.plantz.model.plants.PumpkinModel.LAYER_LOCATION))
    private val hat = joshxviii.plantz.model.plants.PumpkinHelmetModel(context.bakeLayer(joshxviii.plantz.model.plants.PumpkinHelmetModel.LAYER_LOCATION))
    private val state = PlantRenderState()
    override fun render(poseStack: PoseStack, buffers: MultiBufferSource, light: Int, entity: Plant, limbSwing: Float, limbSwingAmount: Float,
                        partialTick: Float, ageInTicks: Float, netHeadYaw: Float, headPitch: Float) {
        if (!entity.hasPumpkinArmor() || entity.isInvisible || PlantRenderer.silhouette) return
        poseStack.pushPose()
        val onHat = parentModel.applyLocatorHat(poseStack)
        if (onHat) poseStack.translate(0.0f, -1.501f, 0.0f)
        val model: PlantModel = if (onHat) hat else pot
        state.extractPumpkin(entity, ageInTicks)
        model.setupAnim(state)
        val tex = PlantRenderer.resolveTexture("${PlantRenderer.TEXTURE_PATH}/pumpkin/pumpkin",
            if (onHat) listOf("helmet") else if (entity.isAsleep) listOf("sleep") else emptyList()) // the hat has no sleeping texture
        model.renderToBuffer(poseStack, buffers.getBuffer(net.minecraft.client.renderer.RenderType.entityCutoutNoCull(tex)), light,
            net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY, 1f, 1f, 1f, 1f)
        poseStack.popPose()
    }
}
