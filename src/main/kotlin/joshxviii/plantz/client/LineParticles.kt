package joshxviii.plantz.client

import com.mojang.blaze3d.platform.GlStateManager
import com.mojang.blaze3d.systems.RenderSystem
import com.mojang.blaze3d.vertex.BufferBuilder
import com.mojang.blaze3d.vertex.DefaultVertexFormat
import com.mojang.blaze3d.vertex.Tesselator
import com.mojang.blaze3d.vertex.VertexConsumer
import com.mojang.blaze3d.vertex.VertexFormat
import joshxviii.plantz.pazResource
import net.minecraft.client.Camera
import net.minecraft.client.Minecraft
import net.minecraft.client.multiplayer.ClientLevel
import net.minecraft.client.particle.Particle
import net.minecraft.client.particle.ParticleRenderType
import net.minecraft.client.renderer.GameRenderer
import net.minecraft.client.renderer.texture.TextureManager
import net.minecraft.util.Mth
import net.minecraft.util.RandomSource
import net.minecraft.world.phys.Vec3
import kotlin.math.sin

/**
 * Port of upstream particles/{ElectricArc, Beam}Particle(Group).kt. 26.x draws particle groups with their own RenderType
 * (beacon beam, translucent); here each texture is a ParticleRenderType. Culling is off, so every quad is drawn once.
 */
private class LineRenderType(private val name: String) : ParticleRenderType {
    private val texture = pazResource("textures/particle/$name.png")
    override fun begin(buffer: BufferBuilder, textures: TextureManager) {
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader)
        RenderSystem.setShaderTexture(0, texture)
        RenderSystem.enableBlend()
        RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA, GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA)
        RenderSystem.disableCull()
        RenderSystem.depthMask(false)
        buffer.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR)
    }
    override fun end(tesselator: Tesselator) { tesselator.end(); RenderSystem.enableCull(); RenderSystem.depthMask(true) }
    override fun toString() = "plantz:$name"
}
private val ARC = LineRenderType("electric_arc")
private val BEAM = LineRenderType("beam")
private val BEAM_OUTER = LineRenderType("beam_outer")

abstract class LineParticle(level: ClientLevel, x: Double, y: Double, z: Double, protected val target: Vec3, protected val width: Float, color: Int, life: Int) :
    Particle(level, x, y, z) {
    protected val start = Vec3(x, y, z)
    init {
        lifetime = life; hasPhysics = false; gravity = 0f; xd = 0.0; yd = 0.0; zd = 0.0
        rCol = (color shr 16 and 255) / 255f; gCol = (color shr 8 and 255) / 255f; bCol = (color and 255) / 255f
    }
    override fun shouldCull(): Boolean = false // the line leaves the particle's own small box
    protected fun VertexConsumer.v(p: Vec3, a: Float, u: Float, v: Float) =
        vertex(p.x, p.y, p.z).uv(u, v).color(rCol, gCol, bCol, a.coerceIn(0f, 1f)).endVertex()
    protected fun VertexConsumer.quad(from: Vec3, to: Vec3, side0: Vec3, side1: Vec3, a: Float, v0: Float, v1: Float) {
        v(from.add(side0), a, 0f, v0); v(from.add(side1), a, 1f, v0); v(to.add(side1), a, 1f, v1); v(to.add(side0), a, 0f, v1)
    }
}

class ElectricArcParticle(level: ClientLevel, x: Double, y: Double, z: Double, target: Vec3, width: Float, color: Int) :
    LineParticle(level, x, y, z, target, width, color, 6 + level.random.nextInt(4)) {
    private val seed = hashCode().toLong()
    override fun getRenderType(): ParticleRenderType = ARC
    override fun render(buffer: VertexConsumer, camera: Camera, partialTick: Float) {
        val cam = camera.position; val from = start.subtract(cam); val to = target.subtract(cam); val rnd = RandomSource.create(seed)
        val f = 1 - age.toFloat() / lifetime
        arc(buffer, from, to, width * f, f, 10, 1.05, 0.0, rnd.nextFloat())
        if (f < 0.75f) arc(buffer, from, to, width * f * 0.55f, f, 8, 1.35, 0.08, rnd.nextFloat())
        if (f < 0.74f) arc(buffer, from, to, width * f * 0.35f, f, 7, 1.6, -0.10, rnd.nextFloat())
    }
    private fun arc(buffer: VertexConsumer, from: Vec3, to: Vec3, w: Float, alpha: Float, segments: Int, jitter: Double, yOffset: Double, turn: Float) {
        var current = from
        val dir = to.subtract(from)
        for (i in 0 until segments) {
            var next = from.add(dir.scale((i + 1.0) / segments))
            if (i in 1 until segments - 1) {
                val j = 0.42 * jitter * (1.0 - i.toDouble() / segments * 0.4) * (1.0 - age.toDouble() / lifetime)
                val r = RandomSource.create((age * 31 + i * 19).toLong())
                next = next.add(r.nextDouble() * j - j * 0.5, r.nextDouble() * j * 0.8 - j * 0.35 + yOffset, r.nextDouble() * j - j * 0.5)
            }
            val d = next.subtract(current).normalize()
            val side = Vec3(-d.z, 0.0, d.x).normalize().zRot(Mth.TWO_PI * turn).scale(w * 0.5)
            buffer.quad(current, next, side, side.reverse(), alpha, 0f, 0f)
            current = next
        }
    }
}

class BeamParticle(level: ClientLevel, x: Double, y: Double, z: Double, target: Vec3, width: Float, color: Int, life: Int, private val outer: Boolean) :
    LineParticle(level, x, y, z, target, width, color, life) {
    override fun getRenderType(): ParticleRenderType = if (outer) BEAM_OUTER else BEAM
    override fun render(buffer: VertexConsumer, camera: Camera, partialTick: Float) {
        val cam = camera.position; val from = start.subtract(cam); val to = target.subtract(cam)
        val dir = to.subtract(from); val length = dir.length()
        if (length < 1.0E-4) return
        val time = level.gameTime
        val wave = sin((time % 100000L).toFloat()) * 0.2f + 0.8f
        val f = 1f - age.toFloat() / lifetime
        val w = width * wave * f
        if (w <= 0f) return
        val n = dir.scale(1.0 / length)
        var right = n.cross(Vec3(0.0, 1.0, 0.0)); if (right.lengthSqr() < 1.0E-6) right = n.cross(Vec3(1.0, 0.0, 0.0))
        right = right.normalize(); val up = right.cross(n).normalize()
        val v0 = (time % 1000L * .2f) % 2f; val v1 = v0 + (length / w).toFloat()
        val alpha = wave * f
        if (outer) for (axis in listOf(right, up)) buffer.quad(from, to, axis.scale(w.toDouble()), axis.scale(-w.toDouble()), alpha, v0, v1)
        else {
            val h = w * 0.5; val r = right.scale(h); val u = up.scale(h)
            val c = listOf(r.add(u), r.subtract(u), r.reverse().subtract(u), r.reverse().add(u))
            for (i in 0..3) buffer.quad(from, to, c[i], c[(i + 1) % 4], alpha, v0, v1)
        }
    }
    companion object {
        /** Upstream draws both parts from one particle; the outer glow is added as a second one here. */
        fun create(level: ClientLevel, x: Double, y: Double, z: Double, target: Vec3, width: Float, color: Int, life: Int): Particle {
            Minecraft.getInstance().particleEngine.add(BeamParticle(level, x, y, z, target, width, color, life, true))
            return BeamParticle(level, x, y, z, target, width, color, life, false)
        }
    }
}
