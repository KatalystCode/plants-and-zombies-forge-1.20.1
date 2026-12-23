package joshxviii.plantz.entity.blueprint_machines

import joshxviii.plantz.PazConfig
import joshxviii.plantz.PazDamageTypes
import joshxviii.plantz.PazEntities
import joshxviii.plantz.PazSounds
import joshxviii.plantz.clampYRot
import joshxviii.plantz.entity.plant.ExplosivePlant.Companion.scaledExplosion
import joshxviii.plantz.item.BlueprintItem
import joshxviii.plantz.item.PazItems
import joshxviii.plantz.pazResource
import net.minecraft.core.BlockPos
import net.minecraft.core.Direction
import net.minecraft.core.particles.ParticleTypes
import net.minecraft.core.registries.Registries
import net.minecraft.nbt.CompoundTag
import net.minecraft.network.syncher.EntityDataAccessor
import net.minecraft.network.syncher.EntityDataSerializers
import net.minecraft.network.syncher.SynchedEntityData
import net.minecraft.server.level.ServerLevel
import net.minecraft.sounds.SoundSource
import net.minecraft.tags.TagKey
import net.minecraft.util.Mth
import net.minecraft.world.InteractionHand
import net.minecraft.world.InteractionResult
import net.minecraft.world.damagesource.DamageSource
import net.minecraft.world.damagesource.DamageTypes
import net.minecraft.world.entity.*
import net.minecraft.world.entity.player.Player
import net.minecraft.world.item.ItemStack
import net.minecraft.world.level.GameRules
import net.minecraft.world.level.Level
import net.minecraft.world.level.block.Block
import net.minecraft.world.level.gameevent.GameEvent
import net.minecraft.world.phys.Vec3
import net.minecraftforge.event.entity.player.PlayerInteractEvent
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/**
 * Port of upstream entity/blueprint_machines/LawnMower.kt. Hold the use key on its handle to push it; redstone makes it mow by itself for 8 seconds.
 * Only its blueprint is in the creative tab, with experimental features on, as upstream.
 */
class LawnMower(type: EntityType<out LawnMower>, level: Level) : LivingEntity(type, level) {
    companion object {
        private val DATA_GRABBER_ID: EntityDataAccessor<Int> = SynchedEntityData.defineId(LawnMower::class.java, EntityDataSerializers.INT)
        private val AUTO_MOW_TIME_ID: EntityDataAccessor<Int> = SynchedEntityData.defineId(LawnMower::class.java, EntityDataSerializers.INT)
        val MOWABLE: TagKey<Block> = TagKey.create(Registries.BLOCK, pazResource("lawn_mowable"))
        const val MAX_HEALTH = 40f
        const val COLLISION_DAMAGE = 4f
        const val MAX_GRAB_RANGE = 8.0
        const val MIN_GRAB_DISTANCE = 0.9
        const val MAX_GRAB_DISTANCE = 1.1
        const val AUTO_MOW_TIME = 160
        /** client only: lets go when the use key is up */
        var clientGrabHook: ((LawnMower) -> Unit)? = null

        fun isGrabbedBy(player: Player): Boolean =
            player.level().getEntitiesOfClass(LawnMower::class.java, player.boundingBox.inflate(MAX_GRAB_RANGE)) { it.grabberId == player.id }.isNotEmpty()

        /** your hands are full while you push it */
        fun onInteract(event: PlayerInteractEvent) {
            if (!event.isCancelable || !isGrabbedBy(event.entity)) return
            event.isCanceled = true
            event.cancellationResult = InteractionResult.FAIL
        }
    }

    val actionAnimation = AnimationState()
    private var handle: LawnMowerHandle? = null
    private var damageTaken = 0f
    private var grabDistance = 2.0
    var grabberId: Int
        get() = entityData.get(DATA_GRABBER_ID)
        private set(value) = entityData.set(DATA_GRABBER_ID, value)
    var autoMowTime: Int
        get() = entityData.get(AUTO_MOW_TIME_ID)
        private set(value) = entityData.set(AUTO_MOW_TIME_ID, value)
    var mowDamage: Float = COLLISION_DAMAGE
    val isGrabbed: Boolean get() = grabberId != -1
    val isAutoMowing: Boolean get() = autoMowTime > 0
    val isMowing: Boolean get() = isAutoMowing || isGrabbed

    override fun defineSynchedData() {
        super.defineSynchedData()
        entityData.define(DATA_GRABBER_ID, -1)
        entityData.define(AUTO_MOW_TIME_ID, 0)
    }
    override fun addAdditionalSaveData(tag: CompoundTag) {
        super.addAdditionalSaveData(tag)
        tag.putInt("auto_mow_time", autoMowTime)
        tag.putFloat("mow_damage", mowDamage)
    }
    override fun readAdditionalSaveData(tag: CompoundTag) {
        super.readAdditionalSaveData(tag)
        autoMowTime = tag.getInt("auto_mow_time")
        mowDamage = if (tag.contains("mow_damage")) tag.getFloat("mow_damage") else COLLISION_DAMAGE
    }
    override fun onSyncedDataUpdated(accessor: EntityDataAccessor<*>) {
        super.onSyncedDataUpdated(accessor)
        if ((accessor == DATA_GRABBER_ID || accessor == AUTO_MOW_TIME_ID) && level().isClientSide) {
            if (isMowing) actionAnimation.startIfStopped(tickCount) else actionAnimation.stop()
        }
    }

    // it wears and holds nothing
    override fun getArmorSlots(): Iterable<ItemStack> = emptyList()
    override fun getItemBySlot(slot: EquipmentSlot): ItemStack = ItemStack.EMPTY
    override fun setItemSlot(slot: EquipmentSlot, stack: ItemStack) {}
    override fun getMainArm(): HumanoidArm = HumanoidArm.RIGHT
    override fun getPickResult(): ItemStack = BlueprintItem.stackFor(type)
    override fun canBeSeenAsEnemy(): Boolean = false
    override fun maxUpStep(): Float = max(super.maxUpStep(), 1.0f)

    fun startGrab(player: Player): InteractionResult {
        if (level().isClientSide) return InteractionResult.SUCCESS
        if (!isGrabbed) {
            val handleCenter = handle?.boundingBox?.center ?: position()
            grabDistance = player.eyePosition.distanceTo(handleCenter).coerceIn(MIN_GRAB_DISTANCE, MAX_GRAB_DISTANCE)
            grabberId = player.id
        }
        return InteractionResult.SUCCESS
    }
    fun release() {
        setRotation(clampYRot(yRot))
        autoMowTime = 0
        grabberId = -1
    }
    private fun grabber(): Player? = level().getEntity(grabberId) as? Player

    override fun tick() {
        val level = level() as? ServerLevel
        if (level == null) {
            super.tick()
            if (isGrabbed) clientGrabHook?.invoke(this)
            return
        }
        ensureHandle()
        if (damageTaken > 0f) damageTaken -= 1f
        var player = grabber()
        if (isGrabbed && (player == null || !player.isAlive || player.isSpectator || player.level() !== level || player.distanceToSqr(this) > MAX_GRAB_RANGE * MAX_GRAB_RANGE)) {
            release()
            player = null
        }
        if (player != null && isGrabbed) pullToward(player)
        super.tick()
        if (isRemoved) return
        autoMowWhenPowered(level)
        if (isMowing) {
            if (isInWater && tickCount % 5 == 0) hurt(damageSources().drown(), 1.5f)
            if (tickCount % 20 == 0) level.sendParticles(ParticleTypes.SMOKE, x, y + 0.6, z, 1, 0.0, 0.0, 0.0, 0.0)
            player?.let { setRotation(Mth.rotLerp(0.3f, yRot, it.yRot)) }
            damageNearby(level, player)
            if (level.getBlockState(blockPosition()).`is`(MOWABLE)) level.destroyBlock(blockPosition(), true, player)
            if (isAutoMowing) {
                if (onGround()) deltaMovement = deltaMovement.add(lookAngle.scale(0.075))
                autoMowTime--
            }
        }
        handle?.followMower(this)
    }
    override fun doPush(entity: Entity) { if (!isMowing) super.doPush(entity) }
    private fun pullToward(player: Player) {
        val handleCenter = handle?.boundingBox?.center ?: return
        val target = player.eyePosition.add(player.lookAngle.scale(grabDistance).add(0.0, -0.68, 0.0))
        var velocity = target.subtract(handleCenter).scale(0.5)
        if (velocity.lengthSqr() > 0.8 * 0.8) velocity = velocity.normalize().scale(0.8)
        deltaMovement = Vec3(velocity.x, velocity.y.coerceIn(-0.5, 0.5), velocity.z)
        hasImpulse = true
    }
    private fun setRotation(yaw: Float) { yRot = yaw; yBodyRot = yaw; yHeadRot = yaw }
    private fun autoMowWhenPowered(level: ServerLevel) {
        val here = BlockPos.containing(position())
        val state = level.getBlockState(here) // 26.x getBestOwnOrNeighbourSignal
        if (level.hasNeighborSignal(here) || Direction.values().any { state.getSignal(level, here, it) > 0 }) autoMowTime = AUTO_MOW_TIME
    }
    private fun damageNearby(level: ServerLevel, player: Player?) {
        val source = PazDamageTypes.source(level, PazDamageTypes.MOWED, player ?: this, player ?: this)
        for (target in level.getEntitiesOfClass(LivingEntity::class.java, boundingBox.inflate(0.1)) {
            it !== this && it !== player && it !is LawnMower && it.isAlive && !(player != null && it.isAlliedTo(player)) }) target.hurt(source, mowDamage)
    }
    private fun ensureHandle() {
        if (handle?.isRemoved == false) return
        val created = LawnMowerHandle(PazEntities.LAWN_MOWER_HANDLE.get(), level())
        created.attachTo(this)
        created.followMower(this)
        level().addFreshEntity(created)
        handle = created
    }

    override fun hurt(source: DamageSource, amount: Float): Boolean {
        val level = level() as? ServerLevel ?: return false
        if (isRemoved) return true
        if (isInvulnerableTo(source)) return false
        hurtTime = 10
        hurtDuration = 10
        level.broadcastEntityEvent(this, 2.toByte())
        markHurt()
        damageTaken += amount * 10f
        gameEvent(GameEvent.ENTITY_DAMAGE, source.entity)
        val creative = (source.entity as? Player)?.abilities?.instabuild == true
        if (creative || damageTaken > MAX_HEALTH) {
            destroy(level, drop = !creative)
            if (source.`is`(DamageTypes.DROWN)) {
                scaledExplosion(scale = 0.5f)
                level.playSound(null, x, y, z, net.minecraft.sounds.SoundEvents.GENERIC_EXPLODE, SoundSource.BLOCKS, 1f, 1f)
            }
        }
        return true
    }
    override fun kill() { release(); super.kill(); discard() } // damage never kills it, /kill should
    private fun destroy(level: ServerLevel, drop: Boolean) {
        release()
        discard()
        if (drop && level.gameRules.getBoolean(GameRules.RULE_DOENTITYDROPS)) PazConfig.getAlloyCost(type).takeIf { it > 0 }?.let { spawnAtLocation(ItemStack(PazItems.BRAINZ_ALLOY.get(), it)) }
    }
    override fun remove(reason: RemovalReason) {
        handle?.discard()
        handle = null
        super.remove(reason)
    }
}

/** Port of upstream LawnMowerHandle.kt: the invisible thing behind the mower that you grab. */
class LawnMowerHandle(type: EntityType<out LawnMowerHandle>, level: Level) : Entity(type, level) {
    companion object {
        private val DATA_PARENT_ID: EntityDataAccessor<Int> = SynchedEntityData.defineId(LawnMowerHandle::class.java, EntityDataSerializers.INT)
        const val BACK_OFFSET = 0.85
        const val HEIGHT_OFFSET = 0.5
    }
    init { noPhysics = true }
    private var parentRef: LawnMower? = null
    val parent: LawnMower?
        get() = parentRef?.takeIf { !it.isRemoved } ?: (level().getEntity(entityData.get(DATA_PARENT_ID)) as? LawnMower).also { parentRef = it }
    fun attachTo(mower: LawnMower) {
        parentRef = mower
        entityData.set(DATA_PARENT_ID, mower.id)
    }
    fun followMower(mower: LawnMower) {
        val yaw = Math.toRadians(mower.yRot.toDouble())
        setPos(mower.x + sin(yaw) * BACK_OFFSET, mower.y + HEIGHT_OFFSET, mower.z - cos(yaw) * BACK_OFFSET)
    }
    override fun tick() {
        super.tick()
        if (!level().isClientSide && parentRef?.isRemoved != false) discard()
    }
    override fun defineSynchedData() { entityData.define(DATA_PARENT_ID, -1) }
    override fun interact(player: Player, hand: InteractionHand): InteractionResult = parent?.startGrab(player) ?: InteractionResult.PASS
    override fun hurt(source: DamageSource, amount: Float): Boolean = !isInvulnerableTo(source) && parentRef?.hurt(source, amount) == true
    override fun getPickResult(): ItemStack? = parent?.pickResult
    override fun `is`(other: Entity): Boolean = this === other || parent === other
    override fun isPickable(): Boolean = true
    override fun isPushable(): Boolean = false
    override fun canBeCollidedWith(): Boolean = false
    override fun isNoGravity(): Boolean = true
    override fun shouldBeSaved(): Boolean = false
    override fun readAdditionalSaveData(tag: CompoundTag) {}
    override fun addAdditionalSaveData(tag: CompoundTag) {}
}
