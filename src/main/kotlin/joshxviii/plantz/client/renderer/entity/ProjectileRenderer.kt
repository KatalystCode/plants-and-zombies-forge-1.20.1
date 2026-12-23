package joshxviii.plantz.client.renderer.entity

import com.mojang.blaze3d.vertex.PoseStack
import com.mojang.math.Axis
import joshxviii.plantz.entity.projectile.PazProjectile
import joshxviii.plantz.pazResource
import net.minecraft.client.Minecraft
import net.minecraft.client.model.Model
import net.minecraft.client.renderer.MultiBufferSource
import net.minecraft.client.renderer.RenderType
import net.minecraft.client.renderer.entity.EntityRenderer
import net.minecraft.client.renderer.entity.EntityRendererProvider
import net.minecraft.client.renderer.texture.OverlayTexture
import net.minecraft.resources.ResourceLocation
import net.minecraft.util.Mth
import net.minecraftforge.registries.ForgeRegistries

/**
 * Port of upstream ProjectileRenderer + EmissiveProjectileLayer: body texture `<name>.png` if it exists, plus a
 * full-bright "eyes" pass with `<name>_emissive.png` if that exists (fire/electric peas only ship the emissive one).
 * Paint balls and laser bullets are tinted.
 */
class ProjectileRenderer<T : PazProjectile>(context: EntityRendererProvider.Context, private val model: Model) : EntityRenderer<T>(context) {
    override fun render(entity: T, yaw: Float, partialTick: Float, poseStack: PoseStack, buffers: MultiBufferSource, light: Int) {
        poseStack.pushPose()
        val s = entity.scale
        poseStack.scale(s, s, s)
        poseStack.mulPose(Axis.YP.rotationDegrees(Mth.lerp(partialTick, entity.yRotO, entity.yRot) - 90.0f))
        poseStack.mulPose(Axis.ZP.rotationDegrees(Mth.lerp(partialTick, entity.xRotO, entity.xRot)))
        poseStack.translate(0.0, -1.5, 0.0)
        val name = nameOf(entity)
        val c = (entity as? joshxviii.plantz.entity.projectile.PaintBall)?.dyeColor?.fireworkColor ?: (entity as? joshxviii.plantz.entity.projectile.LaserBullet)?.laserColor ?: 0xFFFFFF
        val r = (c shr 16 and 255) / 255f; val g = (c shr 8 and 255) / 255f; val b = (c and 255) / 255f
        texture(name, emissive = false)?.let {
            model.renderToBuffer(poseStack, buffers.getBuffer(model.renderType(it)), light, OverlayTexture.NO_OVERLAY, r, g, b, 1f)
        }
        texture(name, emissive = true)?.let {
            model.renderToBuffer(poseStack, buffers.getBuffer(joshxviii.plantz.client.renderer.PazRenderTypes.glow(it)), 0xF000F0, OverlayTexture.NO_OVERLAY, r, g, b, 1f)
        }
        poseStack.popPose()
        super.render(entity, yaw, partialTick, poseStack, buffers, light)
    }

    override fun getTextureLocation(entity: T): ResourceLocation =
        texture(nameOf(entity), false) ?: texture(nameOf(entity), true) ?: pazResource("textures/entity/projectile/pea.png")

    private fun nameOf(entity: T) = ForgeRegistries.ENTITY_TYPES.getKey(entity.type)?.path ?: "pea"

    companion object {
        private val cache = HashMap<String, ResourceLocation?>()
        fun texture(name: String, emissive: Boolean): ResourceLocation? = cache.getOrPut("$name|$emissive") {
            val loc = pazResource("textures/entity/projectile/$name${if (emissive) "_emissive" else ""}.png")
            if (Minecraft.getInstance().resourceManager.getResource(loc).isPresent) loc else null
        }
    }
}
