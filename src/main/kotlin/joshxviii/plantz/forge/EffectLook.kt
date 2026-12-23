package joshxviii.plantz.forge

import joshxviii.plantz.PazEffects
import joshxviii.plantz.particles.PazParticleTypes
import net.minecraft.core.particles.BlockParticleOption
import net.minecraft.core.particles.ParticleTypes
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.item.alchemy.PotionUtils
import net.minecraft.world.level.block.Blocks
import net.minecraftforge.event.entity.living.PotionColorCalculationEvent
import net.minecraft.world.effect.MobEffect
import net.minecraft.world.entity.LivingEntity
import net.minecraftforge.event.entity.player.PlayerEvent
import net.minecraftforge.network.PacketDistributor

/** Tells clients which mobs to tint; stands in for upstream's PazSyncedData.LIVING flags (vanilla only syncs a player's own effects). */
class EffectLookMessage(val entityId: Int, val look: Int, val paint: Int)

/** Implemented by every LivingEntity (LivingEntityMixin). */
interface EffectLookHolder {
    var `plantz$effectLook`: Int
    /** paint colour, alpha = how thick; 0 = none */
    var `plantz$paint`: Int
    var `plantz$frozenPose`: FloatArray?
}

object EffectLook {
    const val HYPNO = 1
    const val COLD = 2
    const val BUTTER = 4
    const val FROZEN = 8
    // effects with particles of their own (26.x MobEffect particle option), while they show particles at all
    private const val P_COLD = 256
    private const val P_ELECTRIC = 512
    private const val P_OMEN = 1024
    private const val P_BUTTER = 2048
    private const val P_TANGLED = 4096
    private const val P_FROZEN = 8192

    private fun lookOf(entity: LivingEntity, ended: MobEffect?): Int {
        fun has(effect: MobEffect) = effect != ended && entity.hasEffect(effect)
        fun shows(effect: MobEffect, bit: Int) = if (effect != ended && entity.getEffect(effect)?.isVisible == true) bit else 0
        val particles = with(PazEffects) { shows(CHILLED.get(), P_COLD) or shows(FROZEN.get(), P_FROZEN) or shows(ELECTRIFIED.get(), P_ELECTRIC) or shows(ZOMBIE_OMEN.get(), P_OMEN) or
            shows(BUTTERED.get(), P_BUTTER) or shows(TANGLED.get(), P_TANGLED) }
        return particles or (if (has(PazEffects.HYPNOTIZE.get())) HYPNO else 0) or
            (if (has(PazEffects.CHILLED.get()) || has(PazEffects.FROZEN.get())) COLD else 0) or (if (has(PazEffects.BUTTERED.get())) BUTTER else 0) or (if (has(PazEffects.FROZEN.get())) FROZEN else 0)
    }

    /** upstream SpecialEffectsLayer: the colours mixed, thicker with every further hit (a single hit only shows on the painted player's screen) */
    private fun paintOf(entity: LivingEntity, ended: MobEffect?): Int {
        var mix = -1; var amount = 0
        for (effect in PazEffects.PAINTED.values.map { it.get() }) {
            if (effect == ended) continue
            val hit = entity.getEffect(effect) ?: continue
            amount += hit.amplifier
            val c = effect.color and 0xFFFFFF
            mix = if (mix == -1) c else ((mix and 0xFEFEFE) + (c and 0xFEFEFE)) ushr 1
        }
        if (amount == 0) return 0
        return ((kotlin.math.sqrt(amount.coerceAtMost(10) / 10f) * 255).toInt().coerceIn(50, 255) shl 24) or mix
    }

    /** [ended]: an effect that is being removed but may still be in the list. */
    @JvmStatic fun update(entity: LivingEntity, ended: MobEffect?) {
        if (entity.level().isClientSide) return
        val holder = entity as EffectLookHolder
        val look = lookOf(entity, ended)
        val paint = paintOf(entity, ended)
        if (holder.`plantz$effectLook` == look && holder.`plantz$paint` == paint) return
        holder.`plantz$effectLook` = look; holder.`plantz$paint` = paint
        PazNetwork.CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with { entity }, EffectLookMessage(entity.id, look, paint))
    }

    fun resend(entity: LivingEntity) { (entity as EffectLookHolder).`plantz$effectLook` = -1; update(entity, null) }

    /** Their coloured swirls would come on top of the particles; paint shows none at all, as upstream (its particle has no picture). */
    fun onPotionColor(event: PotionColorCalculationEvent) {
        val ours = with(PazEffects) { listOf(CHILLED, FROZEN, ELECTRIFIED, ZOMBIE_OMEN, BUTTERED, TANGLED).map { it.get() } + PAINTED.values.map { it.get() } }
        if (event.effects.none { it.effect in ours }) return
        val rest = event.effects.filter { it.effect !in ours }
        event.color = if (rest.isEmpty()) 0 else PotionUtils.getColor(rest)
    }

    /** client: 26.x shows one particle in about four ticks, of a random effect */
    @JvmStatic fun particleTick(entity: LivingEntity) {
        val look = (entity as EffectLookHolder).`plantz$effectLook`
        if (look < P_COLD || entity.random.nextInt(if (entity.isInvisible) 15 else 4) != 0) return
        val types = listOf(P_COLD to PazParticleTypes.CHILLED, P_FROZEN to PazParticleTypes.CHILLED, P_ELECTRIC to PazParticleTypes.ELECTRIFIED, P_OMEN to PazParticleTypes.ZOMBIE_OMEN, P_BUTTER to PazParticleTypes.BUTTER_DRIP, P_TANGLED to null)
            .filter { look and it.first != 0 }
        val type = types.randomOrNull() ?: return
        entity.level().addParticle(type.second?.get() ?: BlockParticleOption(ParticleTypes.BLOCK, Blocks.SWEET_BERRY_BUSH.defaultBlockState()), entity.getRandomX(0.5), entity.randomY, entity.getRandomZ(0.5), 1.0, 1.0, 1.0)
    }

    /** 26.x JUMP_STRENGTH -99: no jumping while frozen, buttered or tangled */
    @JvmStatic fun canJump(entity: LivingEntity): Boolean = with(PazEffects) { !entity.hasEffect(FROZEN.get()) && !entity.hasEffect(BUTTERED.get()) && !entity.hasEffect(TANGLED.get()) }

    fun onStartTracking(event: PlayerEvent.StartTracking) {
        val target = event.target as? LivingEntity ?: return
        val look = lookOf(target, null)
        val paint = paintOf(target, null)
        (target as EffectLookHolder).`plantz$effectLook` = look; target.`plantz$paint` = paint
        if (look != 0 || paint != 0) PazNetwork.sendTo(event.entity as? ServerPlayer ?: return, EffectLookMessage(target.id, look, paint))
    }
}
