package joshxviii.plantz.particles

import com.mojang.brigadier.StringReader
import com.mojang.serialization.Codec
import com.mojang.serialization.codecs.RecordCodecBuilder
import net.minecraft.core.particles.ParticleOptions
import net.minecraft.core.particles.ParticleType
import net.minecraft.core.particles.SimpleParticleType
import net.minecraft.network.FriendlyByteBuf
import net.minecraftforge.registries.DeferredRegister
import net.minecraftforge.registries.ForgeRegistries
import net.minecraftforge.registries.RegistryObject
import org.joml.Vector3f

/** Port of upstream PazServerParticles.kt. */
object PazParticleTypes {
    val PARTICLES: DeferredRegister<ParticleType<*>> = DeferredRegister.create(ForgeRegistries.PARTICLE_TYPES, "plantz")
    private fun simple(name: String): RegistryObject<SimpleParticleType> = PARTICLES.register(name) { object : SimpleParticleType(false) {} }
    private fun tinted(name: String): RegistryObject<TintedParticleType> = PARTICLES.register(name) { TintedParticleType() }

    val PEA_HIT = simple("pea")
    val ICE_PEA_HIT = simple("pea_ice")
    val FIRE_PEA_HIT = simple("pea_fire")
    val ELECTRIC_PEA_HIT = simple("pea_electric")
    val BUTTER_DRIP = simple("butter_drip")
    val HYPNO_SPORE = simple("hypno_spore")
    val SPORE = simple("spore")
    val SPORE_HIT = simple("spore_hit")
    val FUME_BUBBLE = simple("fume_bubble")
    val EMBER = simple("ember")
    val ELECTRIFIED = simple("electrified")
    val ENERGIZED = simple("energized")
    val CHILLED = simple("chilled")
    val POWERED_UP = simple("powered_up")
    val POP = simple("pop")
    val SLEEP = simple("sleep")
    val NOTIFY = simple("notify")
    val NEEDS_WATER = simple("needs_water")
    val NEEDS_SUN = simple("needs_sun")
    val NEEDS_TIME = simple("needs_time")
    val ZOMBIE_OMEN = simple("zombie_omen")
    val CONFETTI = simple("confetti")
    val GRIND_SPARK = simple("grind_spark")
    val NUKE_WAVE = tinted("nuke_wave")
    val NUKE_BLAST = tinted("nuke_blast")
    val NUKE_SMOKE = tinted("nuke_smoke")
    val PAINT_BALL = tinted("paint_ball")
    val PLASMA_BURST = tinted("plasma_burst")
    val ELECTRIC_ARC: RegistryObject<LineParticleType> = PARTICLES.register("electric_arc") { LineParticleType() }
    val BEAM: RegistryObject<LineParticleType> = PARTICLES.register("beam") { LineParticleType() }


    fun arc(to: net.minecraft.world.phys.Vec3, color: Int, width: Float) = LineParticleOptions(ELECTRIC_ARC.get(), to, color, width)
    fun beam(to: net.minecraft.world.phys.Vec3, color: Int, width: Float, life: Int) = LineParticleOptions(BEAM.get(), to, color, width, life)
}

/** Upstream NukeWave/NukeBlast/NukeSmoke/PaintParticleOptions: all are "colour + scale". */
class TintedParticleOptions(private val type: TintedParticleType, val color: Int, val scale: Float = 1f) : ParticleOptions {
    fun rgb() = Vector3f((color shr 16 and 255) / 255f, (color shr 8 and 255) / 255f, (color and 255) / 255f)
    override fun getType(): ParticleType<*> = type
    override fun writeToNetwork(buf: FriendlyByteBuf) { buf.writeInt(color); buf.writeFloat(scale) }
    override fun writeToString(): String = "${ForgeRegistries.PARTICLE_TYPES.getKey(type)} $color $scale"
}

@Suppress("DEPRECATION")
class TintedParticleType : ParticleType<TintedParticleOptions>(false, DESERIALIZER) {
    private val codec: Codec<TintedParticleOptions> = RecordCodecBuilder.create { i ->
        i.group(Codec.INT.fieldOf("color").forGetter { o: TintedParticleOptions -> o.color }, Codec.FLOAT.fieldOf("scale").forGetter { o: TintedParticleOptions -> o.scale })
            .apply(i) { c, s -> TintedParticleOptions(this, c, s) }
    }
    override fun codec(): Codec<TintedParticleOptions> = codec
    companion object {
        val DESERIALIZER = object : ParticleOptions.Deserializer<TintedParticleOptions> {
            override fun fromCommand(type: ParticleType<TintedParticleOptions>, r: StringReader): TintedParticleOptions {
                r.expect(' '); val c = r.readInt(); r.expect(' '); return TintedParticleOptions(type as TintedParticleType, c, r.readFloat())
            }
            override fun fromNetwork(type: ParticleType<TintedParticleOptions>, buf: FriendlyByteBuf) =
                TintedParticleOptions(type as TintedParticleType, buf.readInt(), buf.readFloat())
        }
    }
}
