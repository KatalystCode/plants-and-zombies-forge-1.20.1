package joshxviii.plantz.entity.plant

import joshxviii.plantz.PazDamageTypes
import joshxviii.plantz.hasSameRootOwner
import net.minecraft.ChatFormatting
import net.minecraft.core.particles.ParticleOptions
import net.minecraft.core.particles.ParticleTypes
import net.minecraft.network.chat.Component
import net.minecraft.network.syncher.EntityDataAccessor
import net.minecraft.network.syncher.EntityDataSerializers
import net.minecraft.network.syncher.SynchedEntityData
import net.minecraft.resources.ResourceKey
import net.minecraft.server.level.ServerLevel
import net.minecraft.sounds.SoundEvent
import net.minecraft.sounds.SoundEvents
import net.minecraft.sounds.SoundSource
import net.minecraft.util.Mth
import net.minecraft.world.InteractionHand
import net.minecraft.world.InteractionResult
import net.minecraft.world.damagesource.DamageType
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.EntityType
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.entity.ai.attributes.Attributes
import net.minecraft.world.entity.player.Player
import net.minecraft.world.item.Items
import net.minecraft.world.level.Level
import net.minecraft.world.phys.AABB
import net.minecraft.world.phys.Vec3
import kotlin.math.sqrt

/**
 * Upstream's level.explode with a calculator that spares blocks: vanilla damage and knockback, a small puff and the plant's own sound.
 * Level.explode would show and play vanilla's big explosion on every client.
 */
fun Plant.hurtingExplosion(level: ServerLevel, radius: Float, sound: SoundEvent, damageType: ResourceKey<DamageType> = PazDamageTypes.PLANT_EXPLODE) {
    val credit = if (joshxviii.plantz.PazConfig.PLAYER_CREDIT_FOR_PLANT_KILLS) joshxviii.plantz.extractRootOwner(this) else this
    val explosion = net.minecraft.world.level.Explosion(level, this, PazDamageTypes.source(level, damageType, this, credit), null, x, y, z, radius, false,
        net.minecraft.world.level.Explosion.BlockInteraction.KEEP)
    if (net.minecraftforge.event.ForgeEventFactory.onExplosionStart(level, explosion)) return
    explosion.explode()
    explosion.finalizeExplosion(false)
    level.sendParticles(if (radius >= 2f) ParticleTypes.EXPLOSION else ParticleTypes.SMOKE, x, y, z, 1, 0.0, 0.0, 0.0, 0.0)
    level.playSound(null, x, y, z, sound, SoundSource.BLOCKS, 4f, (1f + (random.nextFloat() - random.nextFloat()) * 0.2f) * 0.7f)
}

/**
 * Port of upstream entity/plant/ExplosivePlant.kt: swell, flash, flint and steel, and vanilla explosions that hurt but leave blocks alone.
 */
abstract class ExplosivePlant(type: EntityType<out ExplosivePlant>, level: Level) : Plant(type, level) {
    companion object {
        val SWELL_DIR: EntityDataAccessor<Int> = SynchedEntityData.defineId(ExplosivePlant::class.java, EntityDataSerializers.INT)

        fun Entity.scaledExplosion(
            waveColor: Int = 0xBD110B, blastColor: Int = 0xF88704, smokeColor: Int = 0xB87878, scale: Float = 1.0f,
            x: Double = this.x, y: Double = this.y + this.bbHeight * 0.5, z: Double = this.z,
        ) {
            val level = level() as? ServerLevel ?: return
            fun o(t: joshxviii.plantz.particles.TintedParticleType, c: Int, s: Float) = joshxviii.plantz.particles.TintedParticleOptions(t, c, s)
            with(joshxviii.plantz.particles.PazParticleTypes) {
                level.sendParticles(ParticleTypes.LARGE_SMOKE, x, y, z, (20 * sqrt(scale).toInt()..24 * sqrt(scale).toInt()).random(), 0.5, 0.5, 0.5, 0.02)
                level.sendParticles(o(NUKE_WAVE.get(), waveColor, 2f * scale), x, y, z, 1, 0.0, 0.0, 0.0, 0.0)
                level.sendParticles(o(NUKE_BLAST.get(), blastColor, 1.5f * scale), x, y, z, 1, 0.0, 0.0, 0.0, 0.0)
                level.sendParticles(o(NUKE_SMOKE.get(), smokeColor, 0.4f * scale), x, y + 1, z, 6, 0.0, 0.5, 0.0, 0.0)
            }
        }
    }

    var swellDir: Int
        get() = this.entityData.get(SWELL_DIR)
        set(value) = this.entityData.set(SWELL_DIR, value)

    override fun defineSynchedData() {
        super.defineSynchedData()
        entityData.define(SWELL_DIR, 0)
    }

    override fun tick() {
        super.tick()
        if (swell == getMaxSwellTime() && !isRemoved) explode()
        calculateSwell()
    }

    override fun mobInteract(player: Player, hand: InteractionHand): InteractionResult {
        val itemStack = player.getItemInHand(hand)
        if (level() is ServerLevel && itemStack.`is`(Items.FLINT_AND_STEEL) && cooldown < 0) {
            if (isAsleep) {
                player.displayClientMessage(Component.translatable("message.plantz.sleeping", name.copy().withStyle(ChatFormatting.RED)).withStyle(ChatFormatting.DARK_RED), true)
                return InteractionResult.FAIL
            }
            swellDir = 2
            playSound(SoundEvents.FLINTANDSTEEL_USE)
            return InteractionResult.SUCCESS
        }
        return super.mobInteract(player, hand)
    }

    open fun getMaxSwellTime(): Int = 30
    var oldSwell = 0
    var swell = 0
    fun getSwelling(a: Float): Float = Mth.lerp(a, oldSwell.toFloat(), swell.toFloat()) / (getMaxSwellTime() - 2).toFloat()
    fun calculateSwell() {
        oldSwell = swell
        swell = (swell + swellDir.coerceIn(-1, 1)).coerceIn(0, getMaxSwellTime())
    }

    open fun discardOnExplode(): Boolean = true

    open fun explode(radius: Float = 4.0f, sound: SoundEvent = joshxviii.plantz.PazSounds.get("entity.plant_explode"), destroyBlocks: Boolean = false) {
        val level = level() as? ServerLevel ?: return
        swellDir = -1
        swell = 0
        hurtingExplosion(level, radius, sound)
        if (destroyBlocks) breakBlocks(level, radius * 0.5f)
        if (discardOnExplode()) { restorePumpkinFromArmor(); discard() }
    }

    /** true while the block-only explosion runs: PlantzForge keeps it from hurting anything */
    var breakingBlocks = false; private set
    /** Upstream: a block-only explosion with its own small particle and sound. Level.explode would show vanilla's big white cloud on every client. */
    private fun breakBlocks(level: ServerLevel, power: Float) {
        val griefing = net.minecraftforge.event.ForgeEventFactory.getMobGriefingEvent(level, this)
        val explosion = net.minecraft.world.level.Explosion(level, this, null, null, x, y, z, power, false,
            if (griefing && joshxviii.plantz.PazConfig.DOOM_SHROOM_BREAKS_BLOCKS) net.minecraft.world.level.Explosion.BlockInteraction.DESTROY_WITH_DECAY else net.minecraft.world.level.Explosion.BlockInteraction.KEEP)
        if (net.minecraftforge.event.ForgeEventFactory.onExplosionStart(level, explosion)) return
        breakingBlocks = true
        explosion.explode()
        breakingBlocks = false
        explosion.finalizeExplosion(false)
        level.sendParticles(ParticleTypes.EXPLOSION, x, y, z, 1, 0.0, 0.0, 0.0, 0.0)
    }

}
