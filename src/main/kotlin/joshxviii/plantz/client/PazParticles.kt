package joshxviii.plantz.client

import com.mojang.blaze3d.vertex.VertexConsumer
import joshxviii.plantz.particles.PazParticleTypes
import joshxviii.plantz.particles.TintedParticleOptions
import joshxviii.plantz.particles.TintedParticleType
import net.minecraft.client.Camera
import net.minecraft.client.multiplayer.ClientLevel
import net.minecraft.client.particle.*
import net.minecraft.core.particles.SimpleParticleType
import net.minecraft.util.Mth
import net.minecraftforge.client.event.RegisterParticleProvidersEvent
import net.minecraftforge.registries.RegistryObject
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.pow

private const val FULL_BRIGHT = 0xF000F0

/** Port of upstream client/PazParticles.kt + the sprite particle classes in particles/ (26.x SingleQuadParticle -> TextureSheetParticle). */
object PazParticles {
    private fun simple(ev: RegisterParticleProvidersEvent, type: RegistryObject<SimpleParticleType>,
                       make: (ClientLevel, Double, Double, Double, Double, Double, Double, SpriteSet) -> Particle) =
        ev.registerSpriteSet(type.get()) { sprites -> ParticleProvider { _, level, x, y, z, xa, ya, za -> make(level, x, y, z, xa, ya, za, sprites) } }

    private fun tinted(ev: RegisterParticleProvidersEvent, type: RegistryObject<TintedParticleType>,
                       make: (ClientLevel, Double, Double, Double, Double, Double, Double, Float, SpriteSet) -> TextureSheetParticle) =
        ev.registerSpriteSet(type.get()) { sprites -> ParticleProvider<TintedParticleOptions> { o, level, x, y, z, xa, ya, za ->
            make(level, x, y, z, xa, ya, za, o.scale, sprites).also { p -> val c = o.rgb(); p.setColor(c.x, c.y, c.z) } } }

    fun register(ev: RegisterParticleProvidersEvent) = with(PazParticleTypes) {
        for (t in listOf(PEA_HIT, ICE_PEA_HIT, FIRE_PEA_HIT, ELECTRIC_PEA_HIT)) simple(ev, t, ::PeaParticle)
        ev.registerSpriteSet(BUTTER_DRIP.get()) { SplashParticle.Provider(it) }
        ev.registerSpriteSet(CHILLED.get()) { SplashParticle.Provider(it) }
        ev.registerSpriteSet(SPORE_HIT.get()) { CritParticle.Provider(it) }
        simple(ev, HYPNO_SPORE) { l, x, y, z, a, b, c, s -> PuffParticle(l, x, y, z, a, b, c, s, 0.1f, 8.0, 0.6f) }
        simple(ev, SPORE) { l, x, y, z, a, b, c, s -> PuffParticle(l, x, y, z, a, b, c, s, 0.5f, 2.0, 0.5f) }
        simple(ev, FUME_BUBBLE, ::FumeBubbleParticle)
        simple(ev, EMBER, ::EmberParticle)
        simple(ev, GRIND_SPARK, ::EmberParticle)
        simple(ev, ELECTRIFIED) { l, x, y, z, _, _, _, s -> ElectrifiedParticle(l, x, y, z, s) }
        simple(ev, ENERGIZED, ::EnergizedParticle)
        simple(ev, POWERED_UP, ::PoweredUpParticle)
        simple(ev, POP, ::PopParticle)
        simple(ev, SLEEP, ::SleepParticle)
        for (t in listOf(NOTIFY, NEEDS_SUN, NEEDS_WATER, NEEDS_TIME)) simple(ev, t, ::NotifyParticle)
        simple(ev, CONFETTI, ::ConfettiParticle)
        ev.registerSpriteSet(ZOMBIE_OMEN.get()) { net.minecraft.client.particle.SpellParticle.Provider(it) }
        tinted(ev, NUKE_WAVE, ::NukeWaveParticle)
        tinted(ev, NUKE_BLAST, ::NukeBlastParticle)
        tinted(ev, NUKE_SMOKE, ::NukeSmokeParticle)
        tinted(ev, PLASMA_BURST, ::PlasmaBurstParticle)
        ev.registerSpecial(ELECTRIC_ARC.get()) { o, level, x, y, z, _, _, _ -> ElectricArcParticle(level, x, y, z, o.target, o.width, o.color) }
        ev.registerSpecial(BEAM.get()) { o, level, x, y, z, _, _, _ -> BeamParticle.create(level, x, y, z, o.target, o.width, o.color, o.life) }
        tinted(ev, PAINT_BALL) { l, x, y, z, a, b, c, _, s -> PaintPuffParticle(l, x, y, z, a, b, c, s) }
    }
}

/** upstream HypnoSporeParticle / SporeParticle */
private class PuffParticle(level: ClientLevel, x: Double, y: Double, z: Double, xa: Double, ya: Double, za: Double, sprites: SpriteSet,
                           g: Float, life: Double, size: Float) : ExplodeParticle(level, x, y, z, xa, ya, za, sprites) {
    init { gravity = g; lifetime = (life / (random.nextFloat() * 0.8 + 0.2)).toInt(); scale(size) }
}
private class PaintPuffParticle(level: ClientLevel, x: Double, y: Double, z: Double, xa: Double, ya: Double, za: Double, sprites: SpriteSet) :
    ExplodeParticle(level, x, y, z, xa, ya, za, sprites) {
    init { gravity = 0.5f; lifetime = (2.0 / (random.nextFloat() * 0.8 + 0.2)).toInt(); scale(0.5f) }
}

private class EmberParticle(level: ClientLevel, x: Double, y: Double, z: Double, xa: Double, ya: Double, za: Double, val sprites: SpriteSet) :
    RisingParticle(level, x, y, z, xa, ya, za) {
    init { lifetime = 8; setSpriteFromAge(sprites) }
    override fun tick() {
        xo = x; yo = y; zo = z
        if (age++ >= lifetime) remove() else { move(xd, yd * 60, zd); setSpriteFromAge(sprites) }
    }
    override fun getRenderType(): ParticleRenderType = ParticleRenderType.PARTICLE_SHEET_OPAQUE
    override fun move(xa: Double, ya: Double, za: Double) { boundingBox = boundingBox.move(xa, ya, za); setLocationFromBoundingbox() }
    override fun getQuadSize(a: Float): Float { val s = 1.0f - (age + a) / lifetime; return quadSize * (1.25f + s * s * 0.5f) }
    override fun getLightColor(a: Float): Int = FULL_BRIGHT
}

private class EnergizedParticle(level: ClientLevel, x: Double, y: Double, z: Double, xa: Double, ya: Double, za: Double, val sprites: SpriteSet) :
    RisingParticle(level, x, y, z, xa, ya, za) {
    init { lifetime = 10; setSpriteFromAge(sprites) }
    override fun tick() {
        xo = x; yo = y; zo = z
        if (age++ >= lifetime) remove()
        else {
            val a = 1f - (age.toFloat() / lifetime)
            val p = 0.8f + a * a * 4.9f
            move(xd * p, yd * 1.14f, zd * p)
            alpha = (a + 0.4f).coerceAtMost(1f)
            setSpriteFromAge(sprites)
        }
    }
    override fun getRenderType(): ParticleRenderType = ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT
    override fun move(xa: Double, ya: Double, za: Double) { boundingBox = boundingBox.move(xa, ya, za); setLocationFromBoundingbox() }
    override fun getQuadSize(a: Float): Float { val s = 1.3f - (age + a) / lifetime; return quadSize * (0.5f + s * s * 0.1f) }
    override fun getLightColor(a: Float): Int = FULL_BRIGHT
}

private class PoweredUpParticle(level: ClientLevel, x: Double, y: Double, z: Double, xa: Double, ya: Double, za: Double, val sprites: SpriteSet) :
    RisingParticle(level, x, y, z, xa, ya, za) {
    init { quadSize = 0.2f; alpha = 0.5f; lifetime = random.nextInt(4, 9); setSpriteFromAge(sprites) }
    override fun tick() {
        xo = x; yo = y; zo = z
        xd = 0.0; zd = 0.0; yd += 0.001
        move(xd, yd, zd)
        setSpriteFromAge(sprites)
        if (age++ >= lifetime) remove()
    }
    override fun getRenderType(): ParticleRenderType = ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT
    override fun move(xa: Double, ya: Double, za: Double) { boundingBox = boundingBox.move(xa, ya, za); setLocationFromBoundingbox() }
    override fun getLightColor(a: Float): Int = FULL_BRIGHT
}

private class SleepParticle(level: ClientLevel, x: Double, y: Double, z: Double, xa: Double, ya: Double, za: Double, sprites: SpriteSet) :
    RisingParticle(level, x, y, z, xa, ya, za) {
    init { lifetime = 32; gravity = -0.08f; pickSprite(sprites) }
    override fun tick() {
        xo = x; yo = y; zo = z
        if (age++ >= lifetime) remove() else move(xd, yd * 30, zd)
    }
    override fun getRenderType(): ParticleRenderType = ParticleRenderType.PARTICLE_SHEET_OPAQUE
    override fun move(xa: Double, ya: Double, za: Double) { boundingBox = boundingBox.move(xa, ya, za); setLocationFromBoundingbox() }
    override fun getQuadSize(a: Float): Float {
        val half = lifetime / 2
        val s = if (age < half) ((age + a) / half).pow(0.1f) else 1 - (age + a - half) / (lifetime - half)
        return quadSize * s.coerceAtLeast(0f)
    }
}

private class NotifyParticle(level: ClientLevel, x: Double, y: Double, z: Double, xa: Double, ya: Double, za: Double, sprites: SpriteSet) :
    TextureSheetParticle(level, x, y, z, xa, ya, za) {
    init {
        lifetime = 14; gravity = 0f; quadSize = 0.1f; hasPhysics = false
        xd = xa * 0.02 + (random.nextFloat() - 0.5f) * 0.03
        yd = 0.12 + (random.nextFloat() - 0.5f) * 0.04
        zd = za * 0.02 + (random.nextFloat() - 0.5f) * 0.03
        pickSprite(sprites)
    }
    override fun tick() {
        xo = x; yo = y; zo = z
        if (age++ >= lifetime) { remove(); return }
        // upstream moves inside getQuadSize (once per drawn frame, so it depends on the frame rate); done per tick here
        move(0.0, yd * 1.5 * (if (age < lifetime * .2f) .6f else -.6f), 0.0)
        xd *= 0.5; yd *= 0.5; zd *= 0.5
    }
    override fun getRenderType(): ParticleRenderType = ParticleRenderType.PARTICLE_SHEET_OPAQUE
    override fun getQuadSize(a: Float): Float {
        val half = lifetime * .2f
        val s = if (age < half) (age + a) / half else 1 - ((age + a - half) / (lifetime - half)).pow(20.0f)
        return quadSize * s.coerceIn(0.0f, 1.0f) * 2f
    }
    override fun getLightColor(a: Float): Int = FULL_BRIGHT
}

private class PeaParticle(level: ClientLevel, x: Double, y: Double, z: Double, xa: Double, ya: Double, za: Double, sprites: SpriteSet) :
    TextureSheetParticle(level, x, y, z, 0.0, 0.0, 0.0) {
    init {
        friction = 0.7f; gravity = 0.5f
        xd = xd * 0.1 + xa * 0.4; yd = yd * 0.1 + ya * 0.4; zd = zd * 0.1 + za * 0.4
        val c = random.nextFloat() * 0.3f + 0.6f
        rCol = c; gCol = c; bCol = c
        quadSize *= 0.75f
        lifetime = max((6.0 / (random.nextFloat() * 0.8 + 0.9)).toInt(), 1)
        hasPhysics = true
        roll = random.nextFloat() * Mth.TWO_PI; oRoll = roll
        pickSprite(sprites)
        tick()
    }
    override fun getQuadSize(a: Float): Float = quadSize * Mth.clamp((age + a) / lifetime * 32.0f, 0.0f, 1.0f)
    override fun getRenderType(): ParticleRenderType = ParticleRenderType.PARTICLE_SHEET_OPAQUE
}

private class FumeBubbleParticle(level: ClientLevel, x: Double, y: Double, z: Double, xa: Double, ya: Double, za: Double, val sprites: SpriteSet) :
    TextureSheetParticle(level, x, y, z) {
    init { lifetime = 8; gravity = 0.008f; xd = xa; yd = ya; zd = za; setSpriteFromAge(sprites) }
    override fun tick() {
        xo = x; yo = y; zo = z
        if (age++ >= lifetime) remove()
        else {
            yd -= gravity
            move(xd, yd, zd)
            if (!removed) setSprite(sprites.get(((age.toFloat() / lifetime).pow(3.7f) * (lifetime - 1)).toInt().coerceIn(0, lifetime - 1), lifetime))
        }
    }
    override fun getRenderType(): ParticleRenderType = ParticleRenderType.PARTICLE_SHEET_OPAQUE
}

private class PopParticle(level: ClientLevel, x: Double, y: Double, z: Double, xa: Double, ya: Double, za: Double, val sprites: SpriteSet) :
    TextureSheetParticle(level, x, y, z, xa, ya, za) {
    init { lifetime = 2; gravity = 0f; quadSize = 0.75f; hasPhysics = false; setSpriteFromAge(sprites) }
    override fun tick() { xo = x; yo = y; zo = z; if (age++ >= lifetime) remove() else setSpriteFromAge(sprites) }
    override fun getRenderType(): ParticleRenderType = ParticleRenderType.PARTICLE_SHEET_OPAQUE
    override fun getLightColor(a: Float): Int = FULL_BRIGHT
}

private class ElectrifiedParticle(level: ClientLevel, x: Double, y: Double, z: Double, val sprites: SpriteSet) : TextureSheetParticle(level, x, y, z) {
    init {
        lifetime = 6 + random.nextInt(3); setParticleSpeed(0.0, 0.0, 0.0); scale(1.25f)
        roll = random.nextFloat() * Mth.TWO_PI; oRoll = roll
        pickSprite(sprites)
    }
    override fun tick() { if (age++ >= lifetime) remove() else pickSprite(sprites) }
    override fun getRenderType(): ParticleRenderType = ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT
    override fun getLightColor(a: Float): Int = FULL_BRIGHT
}

private class NukeWaveParticle(level: ClientLevel, x: Double, y: Double, z: Double, xa: Double, ya: Double, za: Double, size: Float, val sprites: SpriteSet) :
    TextureSheetParticle(level, x, y, z, 0.0, 0.0, 0.0) {
    init { quadSize = size; lifetime = (10 + floor(size / 5)).toInt(); setParticleSpeed(xa, ya, za); setSpriteFromAge(sprites) }
    override fun tick() { super.tick(); if (!removed) setSpriteFromAge(sprites) }
    /** a flat ring lying on the ground, visible from above and below */
    override fun render(buf: VertexConsumer, camera: Camera, partial: Float) {
        val c = camera.position
        val px = (Mth.lerp(partial.toDouble(), xo, x) - c.x).toFloat(); val py = (Mth.lerp(partial.toDouble(), yo, y) - c.y).toFloat()
        val pz = (Mth.lerp(partial.toDouble(), zo, z) - c.z).toFloat(); val s = getQuadSize(partial)
        fun v(dx: Float, dz: Float, u: Float, w: Float) = buf.vertex((px + dx * s).toDouble(), py.toDouble(), (pz + dz * s).toDouble())
            .uv(u, w).color(rCol, gCol, bCol, alpha).uv2(FULL_BRIGHT).endVertex()
        v(-1f, -1f, u0, v0); v(-1f, 1f, u0, v1); v(1f, 1f, u1, v1); v(1f, -1f, u1, v0)
        v(1f, -1f, u1, v0); v(1f, 1f, u1, v1); v(-1f, 1f, u0, v1); v(-1f, -1f, u0, v0)
    }
    override fun getRenderType(): ParticleRenderType = ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT
    override fun getLightColor(a: Float): Int = FULL_BRIGHT
}

private class NukeBlastParticle(level: ClientLevel, x: Double, y: Double, z: Double, xa: Double, ya: Double, za: Double, size: Float, val sprites: SpriteSet) :
    TextureSheetParticle(level, x, y, z, 0.0, 0.0, 0.0) {
    init { quadSize = size; lifetime = (12 + floor(size / 5)).toInt(); setParticleSpeed(xa, ya, za); setSpriteFromAge(sprites) }
    override fun tick() { super.tick(); if (!removed) setSpriteFromAge(sprites) }
    override fun getRenderType(): ParticleRenderType = ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT
    override fun getLightColor(a: Float): Int = FULL_BRIGHT
}

private class NukeSmokeParticle(level: ClientLevel, x: Double, y: Double, z: Double, xa: Double, ya: Double, za: Double, size: Float, val sprites: SpriteSet) :
    TextureSheetParticle(level, x, y, z, 0.0, 0.0, 0.0) {
    private val rotSpeed = Math.toRadians(if (random.nextBoolean()) -30.0 else 30.0).toFloat()
    init { quadSize = random.nextFloat() * size + size / 2.0f; lifetime = (25 + floor(quadSize / 5)).toInt(); setSpriteFromAge(sprites) }
    override fun tick() {
        super.tick()
        if (removed) return
        setSpriteFromAge(sprites)
        alpha = (1.0f - age / lifetime.toFloat()).coerceAtLeast(0f)
        oRoll = roll; roll += rotSpeed / 10.0f
    }
    override fun getRenderType(): ParticleRenderType = ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT
}

private class PlasmaBurstParticle(level: ClientLevel, x: Double, y: Double, z: Double, xa: Double, ya: Double, za: Double, size: Float, val sprites: SpriteSet) :
    TextureSheetParticle(level, x, y, z, 0.0, 0.0, 0.0) {
    init {
        quadSize = size / 2.0f; lifetime = 6
        roll = random.nextFloat() * Mth.TWO_PI; oRoll = roll
        setParticleSpeed(xa, ya, za); setSpriteFromAge(sprites)
    }
    override fun tick() { super.tick(); alpha = 1.0f - age / lifetime.toFloat(); if (!removed) setSpriteFromAge(sprites) }
    override fun getRenderType(): ParticleRenderType = ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT
    override fun getLightColor(a: Float): Int = FULL_BRIGHT
}

/** upstream ConfettiParticle */
private class ConfettiParticle(level: ClientLevel, x: Double, y: Double, z: Double, xa: Double, ya: Double, za: Double, private val confetti: SpriteSet) :
    ExplodeParticle(level, x, y, z, xa, ya, za, confetti) {
    private val phase = random.nextFloat() * Mth.TWO_PI
    init {
        gravity = random.nextFloat() * 0.3f + 0.15f
        lifetime = 64 + random.nextInt(16)
        val c = listOf(0xFF254A, 0xFFE804, 0x0053FF, 0x00FF00, 0xE522FF, 0xFF8120).random()
        setColor((c shr 16 and 255) / 255f, (c shr 8 and 255) / 255f, (c and 255) / 255f)
    }
    override fun tick() {
        super.tick()
        val progress = age.toFloat() / lifetime
        alpha = 1f - progress.pow(3.7f)
        yd *= 0.5
        setSprite(confetti.get(floor((Mth.cos(1.5f * progress * Mth.TWO_PI + phase) * 0.5 + 0.5) * lifetime).toInt().coerceIn(0, lifetime - 1), lifetime))
    }
    override fun getRenderType(): ParticleRenderType = ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT
    override fun getQuadSize(partial: Float): Float = 0.15f
}
