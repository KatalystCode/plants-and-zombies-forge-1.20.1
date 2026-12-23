package joshxviii.plantz.entity

import joshxviii.plantz.PazSounds
import joshxviii.plantz.entity.zombie.PazZombie
import joshxviii.plantz.item.BalloonItem
import net.minecraft.core.particles.ParticleTypes
import net.minecraft.nbt.CompoundTag
import net.minecraft.network.syncher.EntityDataAccessor
import net.minecraft.network.syncher.EntityDataSerializers
import net.minecraft.network.syncher.SynchedEntityData
import net.minecraft.server.level.ServerLevel
import net.minecraft.util.Mth
import net.minecraft.world.InteractionHand
import net.minecraft.world.InteractionResult
import net.minecraft.world.damagesource.DamageSource
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.EntityType
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.entity.MoverType
import net.minecraft.world.entity.decoration.LeashFenceKnotEntity
import net.minecraft.world.entity.player.Player
import net.minecraft.world.item.DyeColor
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items
import net.minecraft.world.level.Level
import net.minecraft.world.level.levelgen.Heightmap
import net.minecraft.world.phys.Vec3
import java.util.UUID
import kotlin.math.atan2
import kotlin.math.sqrt

/**
 * Port of upstream entity/Balloon.kt. 26.x lets any entity be leashed (Leashable); 1.20.1 only mobs, so the balloon keeps
 * its own string: a synced holder id, the holder's UUID in the save, and upstream's 3-block elastic length.
 * A held balloon lifts its holder: gently for flying zombies, up to 32 blocks above ground for players.
 * Note for a dedicated server: floating players can be kicked unless allow-flight=true (same open TODO upstream).
 */
class Balloon(type: EntityType<out Balloon>, level: Level) : Entity(type, level) {
    companion object {
        val DYE_COLOR: EntityDataAccessor<Int> = SynchedEntityData.defineId(Balloon::class.java, EntityDataSerializers.INT)
        /** entity id + 1 of whoever holds the string, 0 = loose */
        val HOLDER_ID: EntityDataAccessor<Int> = SynchedEntityData.defineId(Balloon::class.java, EntityDataSerializers.INT)
        private const val ELASTIC_DISTANCE = 3.0
        private const val SNAP_DISTANCE = 12.0
        private const val BUOYANCY = 0.005
        private const val HOLDER_GRAVITY = 0.08
        private const val HOLDER_GRAVITY_LIFT_MULTIPLIER = 0.25
        private const val HOLDER_PULL_STIFFNESS = 0.004
        private const val MAX_HOLDER_PULL_FORCE = 0.08
        private const val MAX_HOLDER_UPWARD_VELOCITY = 0.08
        private const val POPPING_HEIGHT = 96
    }

    // smoothed tilt, client only
    var clientTiltX = 0f
    var clientTiltZ = 0f

    var dyeColor: DyeColor
        get() = DyeColor.byId(entityData.get(DYE_COLOR))
        set(value) = entityData.set(DYE_COLOR, value.id)

    private var holderUuid: UUID? = null
    var holder: Entity?
        get() = entityData.get(HOLDER_ID).takeIf { it > 0 }?.let { level().getEntity(it - 1) }
        set(value) {
            entityData.set(HOLDER_ID, if (value == null) 0 else value.id + 1)
            holderUuid = value?.uuid
        }
    private var missingHolderTicks = 0
    var timeUnleashed = 0

    // simple client interpolation (like boats)
    private var lerpSteps = 0
    private var lerpX = 0.0; private var lerpY = 0.0; private var lerpZ = 0.0

    override fun defineSynchedData() {
        entityData.define(DYE_COLOR, DyeColor.WHITE.id)
        entityData.define(HOLDER_ID, 0)
    }

    override fun addAdditionalSaveData(tag: CompoundTag) {
        tag.putString("plantz:Color", dyeColor.serializedName)
        tag.putInt("unleash_time", timeUnleashed)
        holderUuid?.let { tag.putUUID("plantz:Holder", it) }
    }

    override fun readAdditionalSaveData(tag: CompoundTag) {
        dyeColor = DyeColor.byName(tag.getString("plantz:Color"), DyeColor.WHITE)!!
        timeUnleashed = tag.getInt("unleash_time")
        holderUuid = if (tag.hasUUID("plantz:Holder")) tag.getUUID("plantz:Holder") else null
    }

    fun pop() {
        val level = level() as? ServerLevel ?: return
        level.playSound(null, x, y, z, PazSounds.get("item.balloon.pop"), soundSource, 1f, 1f)
        level.sendParticles(joshxviii.plantz.particles.PazParticleTypes.POP.get(), x, y + bbHeight * 0.5, z, 1, 0.0, 0.0, 0.0, 0.0)
        discard()
    }

    /** After a reload the holder is only known by UUID; it may load a little later than the balloon. */
    private fun resolveHolder(level: ServerLevel): Entity? {
        val uuid = holderUuid ?: return null
        val found = level.getEntity(uuid)
        if (found == null || !found.isAlive) {
            if (found != null || ++missingHolderTicks > 100) { missingHolderTicks = 0; holder = null }
            return null
        }
        missingHolderTicks = 0
        if (entityData.get(HOLDER_ID) != found.id + 1) holder = found
        if (found.distanceTo(this) > SNAP_DISTANCE) { holder = null; return null }
        return found
    }

    override fun tick() {
        super.tick()
        val level = level()
        if (level.isClientSide) {
            if (lerpSteps > 0) {
                setPos(x + (lerpX - x) / lerpSteps, y + (lerpY - y) / lerpSteps, z + (lerpZ - z) / lerpSteps)
                lerpSteps--
            }
            // a player's own movement is simulated on their client, so the lift has to be applied there
            (holder as? Player)?.takeIf { it.isLocalPlayer }?.let { lift(it) }
            return
        }
        level as ServerLevel
        if (tickCount > 200) {
            val floor = y - level.getHeight(Heightmap.Types.WORLD_SURFACE, blockX, blockZ)
            if (floor > POPPING_HEIGHT * (if (holderUuid != null) 1f else 0.5f)) return pop()
        }
        val holder = resolveHolder(level)
        if (holderUuid == null) timeUnleashed++ else timeUnleashed = 0
        if (timeUnleashed > 2400) return pop()

        val speed = sqrt(deltaMovement.x * deltaMovement.x + deltaMovement.z * deltaMovement.z).toFloat()
        if (speed > 0.001f) yRot += Mth.wrapDegrees((atan2(deltaMovement.z, deltaMovement.x) * Mth.RAD_TO_DEG).toFloat() - 90f - yRot) * 0.5f * speed

        for (e in level.getEntities(this, boundingBox.inflate(0.25)) { it.isPushable }) push(e)

        if (holder != null) { // the string: pull back towards the holder once it is stretched
            val to = holder.position().add(0.0, holder.bbHeight * 0.6, 0.0).subtract(position())
            val stretch = to.length() - ELASTIC_DISTANCE
            if (stretch > 0) deltaMovement = deltaMovement.add(to.normalize().scale((stretch * 0.12).coerceAtMost(0.6)))
        }
        move(MoverType.SELF, deltaMovement)
        deltaMovement = deltaMovement.add(0.0, BUOYANCY, 0.0).scale(0.98)

        if (holder is PazZombie) holder.lastBalloonTick = holder.tickCount
        if (holder is Player) {
            // the server only sees the player's position: soften falls the way 26.x checkFallDistanceAccumulation does
            if (y >= holder.y && holder.y - holder.yo > -0.5 && holder.fallDistance > 1f) holder.fallDistance = 1f
        } else if (holder is LivingEntity) lift(holder)
    }

    private fun lift(holder: LivingEntity) {
        if ((holder as? Player)?.abilities?.flying == true || y < holder.y) return
        val flyingMob = holder is PazZombie && holder.isFlying
        val stretch = y - holder.y - 2.0
        if (stretch <= 0.0) return
        val height = (holder.y - level().getHeight(Heightmap.Types.WORLD_SURFACE, holder.blockX, holder.blockZ)).coerceAtLeast(0.0)
        val maxHeight = if (flyingMob) 1.0 else 32.0
        val limit = (height / maxHeight).coerceIn(0.0, 1.0)
        val total = ((HOLDER_GRAVITY * HOLDER_GRAVITY_LIFT_MULTIPLIER + stretch * HOLDER_PULL_STIFFNESS) * (1.0 - limit)).coerceAtMost(MAX_HOLDER_PULL_FORCE)
        val v = holder.deltaMovement
        val applied = total.coerceAtMost((MAX_HOLDER_UPWARD_VELOCITY - v.y).coerceAtLeast(0.0)) * (if (flyingMob) 0.15 else 1.0)
        when {
            holder.isCrouching -> holder.deltaMovement = Vec3(v.x, v.y * 0.9, v.z)
            applied > 0.0 -> holder.deltaMovement = v.add(0.0, applied, 0.0)
            height >= maxHeight && v.y > 0.02 -> holder.deltaMovement = Vec3(v.x, v.y * 0.75, v.z)
        }
        if (holder.deltaMovement.y > -0.5 && holder.fallDistance > 1f) holder.fallDistance = 1f
    }

    override fun push(entity: Entity) {
        if (level().isClientSide || entity.noPhysics || noPhysics) return
        var xa = entity.x - x
        var za = entity.z - z
        val d2 = xa * xa + za * za
        if (d2 < 1.0E-4) return
        val d = sqrt(d2)
        val strength = (1.0 / d).coerceAtMost(1.0) * 0.05 / d
        xa *= strength; za *= strength
        if (entity is Balloon) entity.push(xa * 0.075, 0.0, za * 0.075)
        else { push(-xa * 2, 0.0, -za * 2); if (entity !is Player) entity.push(xa, 0.0, za) }
    }

    /** Right-click: let go of your own balloon, or tie a loose one to yourself with a lead (26.x leash behaviour). */
    override fun interact(player: Player, hand: InteractionHand): InteractionResult {
        val stack = player.getItemInHand(hand)
        if (holder === player) {
            if (!level().isClientSide) holder = null
            return InteractionResult.sidedSuccess(level().isClientSide)
        }
        if (stack.`is`(Items.LEAD) && holder == null) {
            if (!level().isClientSide) { holder = player; if (!player.abilities.instabuild) stack.shrink(1) }
            return InteractionResult.sidedSuccess(level().isClientSide)
        }
        return InteractionResult.PASS
    }

    fun tieToFence(level: Level, pos: net.minecraft.core.BlockPos) { holder = LeashFenceKnotEntity.getOrCreateKnot(level, pos).also { it.playPlacementSound() } }

    override fun hurt(source: DamageSource, amount: Float): Boolean {
        if (level().isClientSide || isRemoved) return true
        if (isInvulnerableTo(source)) return false
        pop()
        return true
    }

    override fun lerpTo(x: Double, y: Double, z: Double, yRot: Float, xRot: Float, steps: Int, teleport: Boolean) {
        lerpX = x; lerpY = y; lerpZ = z; lerpSteps = steps.coerceAtLeast(1)
        setRot(yRot, xRot)
    }
    override fun getPickResult(): ItemStack = BalloonItem.stackFor(dyeColor)
    override fun isPushable(): Boolean = true
    override fun isPickable(): Boolean = !isRemoved
    override fun getMovementEmission(): MovementEmission = MovementEmission.NONE
}

/** Upstream Utils.getHeldBalloons (there: leashableLeashedTo). */
fun Entity.getHeldBalloons(): List<Balloon> =
    level().getEntitiesOfClass(Balloon::class.java, boundingBox.inflate(12.0)) { it.holder === this }
