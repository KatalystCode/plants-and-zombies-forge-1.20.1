package joshxviii.plantz.particles

import com.mojang.brigadier.StringReader
import com.mojang.serialization.Codec
import com.mojang.serialization.codecs.RecordCodecBuilder
import net.minecraft.core.particles.ParticleOptions
import net.minecraft.core.particles.ParticleType
import net.minecraft.network.FriendlyByteBuf
import net.minecraft.world.phys.Vec3
import net.minecraftforge.registries.ForgeRegistries

/** Upstream ElectricArc/BeamParticleOptions: a line from the particle's position to [target]. */
class LineParticleOptions(private val type: LineParticleType, val target: Vec3, val color: Int = 0xAACCFF, val width: Float = 0.075f, val life: Int = 1) : ParticleOptions {
    override fun getType(): ParticleType<*> = type
    override fun writeToNetwork(buf: FriendlyByteBuf) {
        buf.writeDouble(target.x); buf.writeDouble(target.y); buf.writeDouble(target.z); buf.writeInt(color); buf.writeFloat(width); buf.writeVarInt(life)
    }
    override fun writeToString(): String = "${ForgeRegistries.PARTICLE_TYPES.getKey(type)} ${target.x} ${target.y} ${target.z} $color $width $life"
}

@Suppress("DEPRECATION")
class LineParticleType : ParticleType<LineParticleOptions>(true, DESERIALIZER) {
    private val codec: Codec<LineParticleOptions> = RecordCodecBuilder.create { i ->
        i.group(Vec3.CODEC.fieldOf("target").forGetter { o: LineParticleOptions -> o.target }, Codec.INT.fieldOf("color").forGetter { o: LineParticleOptions -> o.color },
            Codec.FLOAT.fieldOf("width").forGetter { o: LineParticleOptions -> o.width }, Codec.INT.fieldOf("life").forGetter { o: LineParticleOptions -> o.life })
            .apply(i) { t, c, w, l -> LineParticleOptions(this, t, c, w, l) }
    }
    override fun codec(): Codec<LineParticleOptions> = codec
    companion object {
        val DESERIALIZER = object : ParticleOptions.Deserializer<LineParticleOptions> {
            override fun fromCommand(type: ParticleType<LineParticleOptions>, r: StringReader): LineParticleOptions {
                fun d(): Double { r.expect(' '); return r.readDouble() }
                val t = Vec3(d(), d(), d()); r.expect(' '); val c = r.readInt(); r.expect(' '); val w = r.readFloat(); r.expect(' ')
                return LineParticleOptions(type as LineParticleType, t, c, w, r.readInt())
            }
            override fun fromNetwork(type: ParticleType<LineParticleOptions>, buf: FriendlyByteBuf) =
                LineParticleOptions(type as LineParticleType, Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble()), buf.readInt(), buf.readFloat(), buf.readVarInt())
        }
    }
}
