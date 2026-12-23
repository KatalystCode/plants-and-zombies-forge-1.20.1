package joshxviii.plantz.entity.projectile

import joshxviii.plantz.PazDamageTypes
import joshxviii.plantz.PazEffects
import joshxviii.plantz.PazEntities
import joshxviii.plantz.entity.blastEntities
import net.minecraft.core.particles.BlockParticleOption
import net.minecraft.core.particles.ItemParticleOption
import net.minecraft.core.particles.ParticleTypes
import net.minecraft.sounds.SoundEvent
import net.minecraft.sounds.SoundEvents
import net.minecraft.world.effect.MobEffectInstance
import net.minecraft.world.entity.EntityType
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items
import net.minecraft.world.level.Level
import net.minecraft.world.level.block.Blocks
import net.minecraft.world.phys.HitResult
import net.minecraft.world.phys.Vec2
import net.minecraft.world.phys.Vec3

// Ports of upstream entity/projectile/{PeaIce,PeaFire,PeaElectric,Needle,Cabbage,Melon,FrozenMelon,Kernel,Butter}.kt.

class PeaIce : PazProjectile {
    constructor(type: EntityType<out PeaIce>, level: Level) : super(type, level)
    constructor(level: Level, owner: LivingEntity? = null, spawnOffset: Vec2 = Vec2.ZERO) :
        super(PazEntities.PEA_ICE.get(), level, owner, spawnOffset, PazDamageTypes.PLANT_FREEZE)
    override fun afterHitEntityEffect(target: LivingEntity) {
        super.afterHitEntityEffect(target)
        target.addEffect(MobEffectInstance(PazEffects.CHILLED.get(), 100, 0))
    }
    override fun onHit(hitResult: HitResult) { super.onHit(hitResult); spawnParticle(joshxviii.plantz.particles.PazParticleTypes.ICE_PEA_HIT.get()) }
}

class PeaFire : PazProjectile {
    constructor(type: EntityType<out PeaFire>, level: Level) : super(type, level)
    constructor(level: Level, owner: LivingEntity? = null, spawnOffset: Vec2 = Vec2.ZERO) :
        super(PazEntities.PEA_FIRE.get(), level, owner, spawnOffset, PazDamageTypes.PLANT_FIRE)
    override fun afterHitEntityEffect(target: LivingEntity) {
        super.afterHitEntityEffect(target)
        target.setSecondsOnFire(4) // 26.x igniteForSeconds(3.5f)
    }
    override fun onHit(hitResult: HitResult) { super.onHit(hitResult); spawnParticle(joshxviii.plantz.particles.PazParticleTypes.FIRE_PEA_HIT.get()) }
}

class PeaElectric : PazProjectile {
    constructor(type: EntityType<out PeaElectric>, level: Level) : super(type, level)
    constructor(level: Level, owner: LivingEntity? = null, spawnOffset: Vec2 = Vec2.ZERO) :
        super(PazEntities.PEA_ELECTRIC.get(), level, owner, spawnOffset, PazDamageTypes.PLANT_ELECTRIC)
    override fun tick() {
        super.tick()
        if (tickCount % 2 == 0) spawnParticle(joshxviii.plantz.particles.PazParticleTypes.ELECTRIFIED.get(), amount = 1, spread = Vec3(0.01, 0.01, 0.01), speed = 0.4)
    }
    override fun afterHitEntityEffect(target: LivingEntity) {
        super.afterHitEntityEffect(target)
        target.addEffect(MobEffectInstance(PazEffects.ELECTRIFIED.get(), 50, 0))
    }
    override fun onHit(hitResult: HitResult) { super.onHit(hitResult); spawnParticle(joshxviii.plantz.particles.PazParticleTypes.ELECTRIC_PEA_HIT.get()) }
}

class Needle : PazProjectile {
    constructor(type: EntityType<out Needle>, level: Level) : super(type, level)
    constructor(level: Level, owner: LivingEntity? = null, spawnOffset: Vec2 = Vec2.ZERO) :
        super(PazEntities.NEEDLE.get(), level, owner, spawnOffset, PazDamageTypes.PIERCING_PROJECTILE)
    override fun stickInGroundTime(): Int = 100
    override fun getPierceLevel(): Byte = 4
}

class Cabbage : PazProjectile {
    constructor(type: EntityType<out Cabbage>, level: Level) : super(type, level, knockback = 0.15)
    constructor(level: Level, owner: LivingEntity? = null, spawnOffset: Vec2 = Vec2.ZERO) :
        super(PazEntities.CABBAGE.get(), level, owner, spawnOffset, PazDamageTypes.PLANT, knockback = 0.15)
    override fun getDefaultGravity(): Double = 0.03
    override fun getHitSound(): SoundEvent = SoundEvents.BIG_DRIPLEAF_BREAK
    override fun onHit(hitResult: HitResult) {
        super.onHit(hitResult)
        knockbackNearby(0.25f)
        spawnParticle(BlockParticleOption(ParticleTypes.BLOCK, Blocks.MOSS_BLOCK.defaultBlockState()), amount = 30, speed = 0.13, spread = Vec3(0.5, 0.2, 0.5))
    }
}

class Melon : PazProjectile {
    constructor(type: EntityType<out Melon>, level: Level) : super(type, level, damage = 4.5f, knockback = 0.4)
    constructor(level: Level, owner: LivingEntity? = null, spawnOffset: Vec2 = Vec2.ZERO) :
        super(PazEntities.MELON.get(), level, owner, spawnOffset, PazDamageTypes.PLANT, damage = 4.5f, knockback = 0.4)
    override fun getDefaultGravity(): Double = 0.03
    override fun onHit(hitResult: HitResult) {
        super.onHit(hitResult)
        knockbackNearby(distance = 1.5)
        spawnParticle(ItemParticleOption(ParticleTypes.ITEM, ItemStack(Items.MELON_SLICE)), amount = 45, speed = 0.13, spread = Vec3(0.6, 0.2, 0.6))
    }
}

class FrozenMelon : PazProjectile {
    constructor(type: EntityType<out FrozenMelon>, level: Level) : super(type, level, damage = 3.0f, knockback = 0.35)
    constructor(level: Level, owner: LivingEntity? = null, spawnOffset: Vec2 = Vec2.ZERO) :
        super(PazEntities.FROZEN_MELON.get(), level, owner, spawnOffset, PazDamageTypes.PLANT_FREEZE, damage = 3.0f, knockback = 0.35)
    override fun getDefaultGravity(): Double = 0.03
    override fun afterHitEntityEffect(target: LivingEntity) {
        super.afterHitEntityEffect(target)
        target.addEffect(MobEffectInstance(PazEffects.CHILLED.get(), 150, 1))
    }
    override fun onHit(hitResult: HitResult) {
        super.onHit(hitResult)
        knockbackNearby(distance = 1.25)
        spawnParticle(ItemParticleOption(ParticleTypes.ITEM, ItemStack(Items.BLUE_ICE)), amount = 45, speed = 0.13, spread = Vec3(0.6, 0.2, 0.6))
    }
}

class Kernel : PazProjectile {
    constructor(type: EntityType<out Kernel>, level: Level) : super(type, level)
    constructor(level: Level, owner: LivingEntity? = null, spawnOffset: Vec2 = Vec2.ZERO) :
        super(PazEntities.KERNEL.get(), level, owner, spawnOffset, PazDamageTypes.PLANT)
    override fun getDefaultGravity(): Double = 0.03
    override fun onHit(hitResult: HitResult) {
        super.onHit(hitResult)
        spawnParticle(BlockParticleOption(ParticleTypes.BLOCK, Blocks.HONEYCOMB_BLOCK.defaultBlockState()), amount = 4, speed = 0.1, spread = Vec3(0.1, 0.1, 0.1))
    }
}

class Butter : PazProjectile {
    constructor(type: EntityType<out Butter>, level: Level) : super(type, level, damage = 3.5f, knockback = 0.2)
    constructor(level: Level, owner: LivingEntity? = null, spawnOffset: Vec2 = Vec2.ZERO) :
        super(PazEntities.BUTTER.get(), level, owner, spawnOffset, PazDamageTypes.PLANT, damage = 3.5f, knockback = 0.2)
    override fun getDefaultGravity(): Double = 0.03
    override fun afterHitEntityEffect(target: LivingEntity) {
        target.addEffect(MobEffectInstance(PazEffects.BUTTERED.get(), 100, 0))
    }
    override fun tick() {
        super.tick()
        if (tickCount % 3 == 0) spawnParticle(joshxviii.plantz.particles.PazParticleTypes.BUTTER_DRIP.get(), amount = 1, speed = 0.01, spread = Vec3(0.0, 0.0, 0.0))
    }
    override fun onHit(hitResult: HitResult) {
        super.onHit(hitResult)
        knockbackNearby(damage = 1.0f)
        spawnParticle(BlockParticleOption(ParticleTypes.BLOCK, Blocks.HONEY_BLOCK.defaultBlockState()), amount = 30, speed = 0.13, spread = Vec3(0.5, 0.2, 0.5))
    }
}

class Spore : PazProjectile {
    constructor(type: EntityType<out Spore>, level: Level) : super(type, level)
    constructor(level: Level, owner: LivingEntity? = null, spawnOffset: Vec2 = Vec2.ZERO) :
        super(PazEntities.SPORE.get(), level, owner, spawnOffset, PazDamageTypes.PLANT)
    override fun tick() {
        super.tick()
        spawnParticle(joshxviii.plantz.particles.PazParticleTypes.SPORE.get(), spread = Vec3(0.01, 0.01, 0.01), speed = 0.1)
    }
    override fun afterHitEntityEffect(target: LivingEntity) {
        target.addEffect(MobEffectInstance(PazEffects.TOXIC.get(), 50, 0))
    }
    override fun onHit(hitResult: HitResult) { super.onHit(hitResult); spawnParticle(joshxviii.plantz.particles.PazParticleTypes.SPORE_HIT.get(), amount = 18, speed = 0.4) }
}

/** Upstream entity/projectile/PaintBall.kt (Soldier Zombie, Dye Blaster). */
class PaintBall : PazProjectile {
    companion object {
        val COLOR: net.minecraft.network.syncher.EntityDataAccessor<Int> = net.minecraft.network.syncher.SynchedEntityData.defineId(
            PaintBall::class.java, net.minecraft.network.syncher.EntityDataSerializers.INT)
    }
    constructor(type: EntityType<out PaintBall>, level: Level) : super(type, level)
    constructor(level: Level, owner: LivingEntity? = null, spawnOffset: Vec2 = Vec2.ZERO,
                color: net.minecraft.world.item.DyeColor = net.minecraft.world.item.DyeColor.WHITE, damage: Float = 1.5f) :
        super(PazEntities.PAINT_BALL.get(), level, owner, spawnOffset, PazDamageTypes.PAINT, damage, 0.01) { dyeColor = color }

    var dyeColor: net.minecraft.world.item.DyeColor
        get() = net.minecraft.world.item.DyeColor.byId(entityData.get(COLOR))
        set(value) = entityData.set(COLOR, value.id)

    override fun defineSynchedData() { super.defineSynchedData(); entityData.define(COLOR, net.minecraft.world.item.DyeColor.WHITE.id) }
    override fun addAdditionalSaveData(tag: net.minecraft.nbt.CompoundTag) { super.addAdditionalSaveData(tag); tag.putString("dyeColor", dyeColor.serializedName) }
    override fun readAdditionalSaveData(tag: net.minecraft.nbt.CompoundTag) {
        super.readAdditionalSaveData(tag)
        dyeColor = net.minecraft.world.item.DyeColor.byName(tag.getString("dyeColor"), net.minecraft.world.item.DyeColor.WHITE)!!
    }
    private fun paint(size: Float) = joshxviii.plantz.particles.TintedParticleOptions(joshxviii.plantz.particles.PazParticleTypes.PAINT_BALL.get(), dyeColor.fireworkColor, size)
    override fun tick() { super.tick(); spawnParticle(paint(0.95f), spread = Vec3(0.01, 0.01, 0.01), speed = 0.015) }
    override fun getDefaultGravity(): Double = 0.04
    override fun onHit(hitResult: HitResult) { super.onHit(hitResult); spawnParticle(paint(1.95f), amount = 18, speed = 0.25) }
    override fun afterHitEntityEffect(target: LivingEntity) {
        super.afterHitEntityEffect(target)
        val effect = PazEffects.PAINTED.getValue(dyeColor).get()
        val amplifier = target.getEffect(effect)?.let { (it.amplifier + 1).coerceAtMost(9) } ?: 0
        target.addEffect(MobEffectInstance(effect, 220, amplifier, false, true, false))
        if (target is net.minecraft.world.entity.animal.Sheep) target.color = dyeColor
    }
}

/** Upstream entity/projectile/WaterSpore.kt (Sea-shroom). */
class WaterSpore : PazProjectile {
    constructor(type: EntityType<out WaterSpore>, level: Level) : super(type, level)
    constructor(level: Level, owner: LivingEntity? = null, spawnOffset: Vec2 = Vec2.ZERO) :
        super(PazEntities.WATER_SPORE.get(), level, owner, spawnOffset, PazDamageTypes.PLANT)
    override fun ignoreWaterDrag(): Boolean = true
    override fun tick() { super.tick(); spawnParticle(ParticleTypes.BUBBLE_POP, spread = Vec3(0.01, 0.01, 0.01), speed = 0.1) }
    override fun getHitSound(): SoundEvent = SoundEvents.AXOLOTL_SPLASH
    override fun onHit(hitResult: HitResult) { super.onHit(hitResult); spawnParticle(ParticleTypes.SPLASH, amount = 4, speed = 0.1, spread = Vec3(0.1, 0.1, 0.1)) }
}

/** Zombie Turret's shot. */
class LaserBullet : PazProjectile {
    companion object {
        const val DEFAULT_COLOR = 0xFF99EE
        val COLOR: net.minecraft.network.syncher.EntityDataAccessor<Int> = net.minecraft.network.syncher.SynchedEntityData.defineId(
            LaserBullet::class.java, net.minecraft.network.syncher.EntityDataSerializers.INT)
    }
    constructor(type: EntityType<out LaserBullet>, level: Level) : super(type, level)
    constructor(level: Level, owner: LivingEntity? = null, spawnOffset: Vec2 = Vec2.ZERO, color: Int = DEFAULT_COLOR,
                damageType: net.minecraft.resources.ResourceKey<net.minecraft.world.damagesource.DamageType> = PazDamageTypes.ENERGY, damage: Float = 0.5f) :
        super(PazEntities.LASER_BULLET.get(), level, owner, spawnOffset, damageType, damage, 0.02) { laserColor = color }

    var laserColor: Int
        get() = entityData.get(COLOR)
        set(value) = entityData.set(COLOR, value)

    override fun defineSynchedData() { super.defineSynchedData(); entityData.define(COLOR, DEFAULT_COLOR) }
    override fun addAdditionalSaveData(tag: net.minecraft.nbt.CompoundTag) { super.addAdditionalSaveData(tag); tag.putInt("laserColor", laserColor) }
    override fun readAdditionalSaveData(tag: net.minecraft.nbt.CompoundTag) {
        super.readAdditionalSaveData(tag)
        if (tag.contains("laserColor")) laserColor = tag.getInt("laserColor")
    }
    override fun lifeTime(): Int = 50
    override fun getDefaultGravity(): Double = 0.0
    override fun onHit(hitResult: HitResult) {
        super.onHit(hitResult)
        spawnParticle(joshxviii.plantz.particles.TintedParticleOptions(joshxviii.plantz.particles.PazParticleTypes.PAINT_BALL.get(), laserColor, 1.95f), amount = 18, speed = 0.25)
    }
}

/** Robo-Zombie's missile: hurts mobs around it, never breaks blocks (upstream passes explodesBlocks = false). */
class Missile : PazProjectile {
    constructor(type: EntityType<out Missile>, level: Level) : super(type, level)
    constructor(level: Level, owner: LivingEntity? = null, spawnOffset: Vec2 = Vec2.ZERO) :
        super(PazEntities.MISSILE.get(), level, owner, spawnOffset, PazDamageTypes.ZOMBIE_EXPLODE)
    override fun tick() {
        super.tick()
        if (tickCount % 2 == 0) spawnParticle(joshxviii.plantz.particles.TintedParticleOptions(joshxviii.plantz.particles.PazParticleTypes.NUKE_SMOKE.get(), 0x434343, 0.2f),
            amount = 1, spread = Vec3(0.01, 0.01, 0.01), speed = 0.4)
    }
    override fun getDefaultGravity(): Double = 0.01
    override fun onHit(hitResult: HitResult) {
        super.onHit(hitResult)
        val level = level() as? net.minecraft.server.level.ServerLevel ?: return
        with(joshxviii.plantz.entity.plant.ExplosivePlant) { this@Missile.scaledExplosion(scale = scale) }
        level.blastEntities(owner, PazDamageTypes.source(level, damageType, this, owner), position(), 2.5f * kotlin.math.sqrt(scale))
        level.playSound(null, x, y, z, joshxviii.plantz.PazSounds.get("entity.projectile.missile.explode"), net.minecraft.sounds.SoundSource.BLOCKS, 4.0f, (1.0f + (random.nextFloat() - random.nextFloat()) * 0.2f) * 0.7f)
    }
}
