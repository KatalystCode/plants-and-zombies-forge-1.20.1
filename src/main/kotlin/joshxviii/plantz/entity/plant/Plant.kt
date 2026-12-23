package joshxviii.plantz.entity.plant

import net.minecraft.sounds.SoundEvents
import joshxviii.plantz.PazConfig
import joshxviii.plantz.PazDamageTypes
import joshxviii.plantz.PazSounds
import joshxviii.plantz.ai.PlantState
import joshxviii.plantz.ai.goal.SleepGoal
import joshxviii.plantz.hasSameRootOwner
import joshxviii.plantz.item.SeedPacketItem
import net.minecraft.core.registries.Registries
import net.minecraft.tags.TagKey
import net.minecraft.world.level.block.Block
import net.minecraft.world.level.block.state.BlockState
import net.minecraft.core.BlockPos
import net.minecraft.core.particles.ParticleTypes
import net.minecraft.sounds.SoundEvent
import net.minecraft.world.damagesource.DamageSource
import net.minecraft.world.damagesource.DamageTypes
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal
import net.minecraft.world.entity.ai.goal.target.OwnerHurtByTargetGoal
import net.minecraft.world.entity.ai.goal.target.OwnerHurtTargetGoal
import net.minecraft.world.entity.monster.Zombie
import net.minecraft.world.level.LightLayer
import net.minecraft.nbt.CompoundTag
import net.minecraft.network.syncher.EntityDataAccessor
import net.minecraft.network.syncher.EntityDataSerializers
import net.minecraft.network.syncher.SynchedEntityData
import net.minecraft.server.level.ServerLevel
import net.minecraft.util.Mth
import net.minecraft.world.DifficultyInstance
import net.minecraft.world.entity.*
import net.minecraft.world.entity.ai.attributes.AttributeSupplier
import net.minecraft.world.entity.ai.attributes.Attributes
import net.minecraft.world.entity.ai.control.BodyRotationControl
import net.minecraft.world.entity.ai.control.LookControl
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal
import net.minecraft.world.entity.player.Player
import net.minecraft.world.item.ItemStack
import net.minecraft.world.level.Level
import net.minecraft.world.level.ServerLevelAccessor
import net.minecraft.world.phys.AABB
import net.minecraft.world.phys.Vec3

/**
 * Base class for all the other plant entities. Port of upstream entity/plant/Plant.kt (MPL-2.0), IN PROGRESS.
 *
 * Left for later (see PORT_PLAN.md): powered-up flags, plants worn on the head (pot helmet), plant pot minecart.
 */
abstract class Plant(type: EntityType<out Plant>, level: Level) : TamableAnimal(type, level) {
    companion object {
        // 26.x uses a custom PlantState serializer; ordinal INT works the same over the wire.
        val PLANT_STATE: EntityDataAccessor<Int> = SynchedEntityData.defineId(Plant::class.java, EntityDataSerializers.INT)
        val COOLDOWN: EntityDataAccessor<Int> = SynchedEntityData.defineId(Plant::class.java, EntityDataSerializers.INT)
        val SLEEPING: EntityDataAccessor<Boolean> = SynchedEntityData.defineId(Plant::class.java, EntityDataSerializers.BOOLEAN)
        val COFFEE_BUFF: EntityDataAccessor<Int> = SynchedEntityData.defineId(Plant::class.java, EntityDataSerializers.INT)
        val PUMPKIN_ARMOR: EntityDataAccessor<Float> = SynchedEntityData.defineId(Plant::class.java, EntityDataSerializers.FLOAT)
        val RECEIVED_SUN: EntityDataAccessor<Int> = SynchedEntityData.defineId(Plant::class.java, EntityDataSerializers.INT)
        val RECEIVED_WATER: EntityDataAccessor<Int> = SynchedEntityData.defineId(Plant::class.java, EntityDataSerializers.INT)
        val SEED_GROW_COOLDOWN: EntityDataAccessor<Int> = SynchedEntityData.defineId(Plant::class.java, EntityDataSerializers.INT)
        val ROLLING: EntityDataAccessor<Boolean> = SynchedEntityData.defineId(Plant::class.java, EntityDataSerializers.BOOLEAN)
        val POWERED: EntityDataAccessor<Boolean> = SynchedEntityData.defineId(Plant::class.java, EntityDataSerializers.BOOLEAN)
        /** worn on a head: entity id + 1 of the wearer, else 0 */
        val WEARER_ID: EntityDataAccessor<Int> = SynchedEntityData.defineId(Plant::class.java, EntityDataSerializers.INT)
        const val PUMPKIN_KEY = "plantz:Pumpkin"
        private const val NUTRIENT_SUPPLY_MAX = 160 // ticks before suffocating when on invalid ground
        private const val ROLL_FRICTION = 0.99
        private const val ROLL_BOUNCINESS = 0.5     // 26.x BOUNCINESS attribute modifier
        private const val ROLL_STEP_HEIGHT = 0.75f  // 26.x STEP_HEIGHT attribute modifier
        private val ROLL_KNOCKBACK = net.minecraft.world.entity.ai.attributes.AttributeModifier(
            java.util.UUID.nameUUIDFromBytes("plantz:rolling".toByteArray()), "plantz:rolling", 99.0,
            net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADDITION)

        private fun blockTag(name: String): TagKey<Block> = TagKey.create(Registries.BLOCK, joshxviii.plantz.pazResource(name))
        private fun damageTag(name: String) = TagKey.create(Registries.DAMAGE_TYPE, joshxviii.plantz.pazResource(name))
        val FARMABLE = blockTag("farmable")
        val PLANT_POT = blockTag("gives_plant_pot_protection")
        val PLANTABLE_ON_WATER: TagKey<EntityType<*>> = TagKey.create(Registries.ENTITY_TYPE, joshxviii.plantz.pazResource("plantable_on_water"))
        val IGNORED_BY_PLANTS = damageTag("ignored_by_plants")
        val BYPASSES_PUMPKIN_ARMOR = damageTag("bypasses_pumpkin_armor")

        const val PLANT_DAMAGE = 1.25
        /** 26.x EntityType.Builder.eyeHeight -> filled by PazEntities.registerPlant, read in getStandingEyeHeight. */
        val EYE_HEIGHTS = HashMap<EntityType<*>, Float>()
        /** 26.x ENTITY_INTERACTION_RANGE attribute (PlantAttributes.attackRange) -> filled by PazEntities.registerPlant. */
        val ATTACK_RANGES = HashMap<EntityType<*>, Double>()
        val MUSHROOM: TagKey<EntityType<*>> = TagKey.create(Registries.ENTITY_TYPE, joshxviii.plantz.pazResource("mushroom"))
        val PLANTABLE: TagKey<Block> = TagKey.create(Registries.BLOCK, joshxviii.plantz.pazResource("plantable"))

        /** Upstream Utils.kt AABB.clampSize. */
        fun AABB.clampSize(maxX: Double = 1.0, maxY: Double = 1.0, maxZ: Double = 1.0): AABB {
            if (xsize <= maxX && ysize <= maxY && zsize <= maxZ) return this
            return AABB.ofSize(center, xsize.coerceAtMost(maxX), ysize.coerceAtMost(maxY), zsize.coerceAtMost(maxZ))
        }
        data class PlantAttributes(
            val maxHealth: Double = 20.0,
            val attackDamage: Double = PLANT_DAMAGE,
            val attackKnockback: Double = 0.001,
            val knockbackResistance: Double = 0.0,
            val attackRange: Double = 2.5,
            val movementSpeed: Double = 0.0,
            val stepHeight: Double = 0.0,
            val followRange: Double = 14.0,
            val armor: Double = 0.0,
            val armorToughness: Double = 0.0,
            val scale: Double = 1.0,
        ) {
            // 1.20.1 has no SCALE / ENTITY_INTERACTION_RANGE / STEP_HEIGHT attributes. Range + step height are read from
            // these fields by the port where needed; scale is applied in the renderer when a plant needs it.
            fun apply(builder: AttributeSupplier.Builder): AttributeSupplier.Builder {
                return builder
                    .add(Attributes.MAX_HEALTH, maxHealth)
                    .add(Attributes.FOLLOW_RANGE, followRange)
                    .add(Attributes.ATTACK_DAMAGE, attackDamage)
                    .add(Attributes.ATTACK_KNOCKBACK, attackKnockback)
                    .add(Attributes.KNOCKBACK_RESISTANCE, knockbackResistance)
                    .add(Attributes.MOVEMENT_SPEED, movementSpeed)
                    .add(Attributes.ARMOR, armor)
                    .add(Attributes.ARMOR_TOUGHNESS, armorToughness)
            }
        }
    }

    var isAsleep: Boolean
        get() = this.entityData.get(SLEEPING)
        set(value) = this.entityData.set(SLEEPING, value)

    val damagedPercent: Float
        get() = 1.0f - (this.health / this.maxHealth)

    var state: PlantState
        get() = PlantState.byId(this.entityData.get(PLANT_STATE))
        set(value) {
            stateUpdated(value)
            this.entityData.set(PLANT_STATE, value.ordinal)
        }

    var coffeeBuff: Int
        get() = this.entityData.get(COFFEE_BUFF)
        private set(value) = this.entityData.set(COFFEE_BUFF, value.coerceAtLeast(0))

    var cooldown: Int
        get() = this.entityData.get(COOLDOWN)
        set(value) = this.entityData.set(COOLDOWN, value.coerceAtLeast(-1))

    /** near a Plantz Flag: attacks recharge faster */
    var poweredUp: Boolean
        get() = this.entityData.get(POWERED)
        private set(value) = this.entityData.set(POWERED, value)
    fun updatePlantPower(nearFlag: Boolean) {
        if (nearFlag == poweredUp) return
        poweredUp = nearFlag
        if (nearFlag) addParticlesAroundSelf(joshxviii.plantz.particles.PazParticleTypes.POWERED_UP.get())
    }
    private fun hasNearbyPlantzFlag(level: ServerLevel): Boolean = joshxviii.plantz.raid.ZombieRaids.findFlag(level, blockPosition(), joshxviii.plantz.block.FlagBlockEntity.FLAG_POWER_RANGE.toInt())
        ?.let { level.getBlockState(it).`is`(joshxviii.plantz.item.PazItems.PLANTZ_FLAG.get()) } == true
    /** wild plants give way to a raid (upstream) */
    fun vanish(level: ServerLevel) {
        level.sendParticles(joshxviii.plantz.particles.PazParticleTypes.ZOMBIE_OMEN.get(), x, y, z, 10, 0.5, 0.5, 0.5, 0.02)
        discard()
    }
    private var loadedFromSave = false
    // region worn in a Plant Pot Helmet (see WornPlants)
    private var wearer: LivingEntity? = null // server side
    val attachedEntity: LivingEntity? get() = if (!isAttached()) null
        else (if (level().isClientSide) level().getEntity(entityData.get(WEARER_ID) - 1) as? LivingEntity else wearer)?.takeIf { it.level() === level() }
    fun isAttached(): Boolean = entityData.get(WEARER_ID) != 0
    fun isAttachedTo(entity: Entity): Boolean = entityData.get(WEARER_ID) == entity.id + 1

    fun attachToEntity(entity: LivingEntity): Boolean {
        if (level().isClientSide || isRemoved || isAttached()) return false
        if (entity.level() !== level() || !joshxviii.plantz.WornPlants.canWear(entity) || joshxviii.plantz.WornPlants.hasWornPlant(entity)) return false
        stopRiding()
        restoreAttachment(entity)
        joshxviii.plantz.WornPlants.position(entity, this)
        return true
    }
    fun restoreAttachment(entity: LivingEntity) {
        wearer = entity
        entityData.set(WEARER_ID, entity.id + 1)
        noPhysics = true
        joshxviii.plantz.WornPlants.link(entity, this)
    }
    fun detachFromEntity() {
        if (level().isClientSide || !isAttached()) return
        wearer?.let { if (joshxviii.plantz.WornPlants.wornPlant(it) === this) joshxviii.plantz.WornPlants.link(it, null) }
        wearer = null
        entityData.set(WEARER_ID, 0)
        noPhysics = false
        yRot = joshxviii.plantz.clampYRot(yRot); yHeadRot = yRot; yBodyRot = yRot
    }
    fun dropFromHead() {
        detachFromEntity()
        if (dropAsSeedPacketItem(force = true, dropPumpkin = true)) playSound(net.minecraft.sounds.SoundEvents.ROOTED_DIRT_BREAK)
    }
    override fun shouldBeSaved(): Boolean = !isAttached() && super.shouldBeSaved()
    override fun canChangeDimensions(): Boolean = !isAttached() && super.canChangeDimensions()
    override fun remove(reason: RemovalReason) {
        super.remove(reason)
        if (reason != RemovalReason.UNLOADED_WITH_PLAYER) detachFromEntity()
    }
    /** false = no longer here */
    private fun tickAttachment(): Boolean {
        val w = wearer
        if (w == null || joshxviii.plantz.WornPlants.wornPlant(w) !== this) { remove(RemovalReason.UNLOADED_WITH_PLAYER); return false }
        if (w.level() !== level()) { joshxviii.plantz.WornPlants.stash(w); return false }
        if (!joshxviii.plantz.WornPlants.canWear(w)) { dropFromHead(); return false }
        return true
    }
    // endregion

    private var nutrientSupply = NUTRIENT_SUPPLY_MAX
    val rollRotation = org.joml.Quaternionf() // client only

    var rolling: Boolean
        get() = this.entityData.get(ROLLING)
        set(value) {
            this.entityData.set(ROLLING, value)
            getAttribute(Attributes.KNOCKBACK_RESISTANCE)?.let {
                it.removeModifier(ROLL_KNOCKBACK.id)
                if (value) it.addTransientModifier(ROLL_KNOCKBACK)
            }
        }

    // region growing seeds
    var receivedSun: Int
        get() = this.entityData.get(RECEIVED_SUN)
        set(value) = this.entityData.set(RECEIVED_SUN, value.coerceAtLeast(0))
    var receivedWater: Int
        get() = this.entityData.get(RECEIVED_WATER)
        set(value) {
            if (value > 0) seedGrowCooldown = timeRequiredForSeeds()
            this.entityData.set(RECEIVED_WATER, value.coerceAtLeast(0))
        }
    var seedGrowCooldown: Int
        get() = this.entityData.get(SEED_GROW_COOLDOWN)
        set(value) = this.entityData.set(SEED_GROW_COOLDOWN, value.coerceAtLeast(0))

    val isGrowingSeeds: Boolean get() = testGrowConditions() != PlantGrowNeeds.SOIL

    open fun canProduceSeeds(): Boolean = true
    fun exposedToRain(): Boolean = level().isRainingAt(blockPosition().above())
    open fun sunRequiredForSeeds(): Int = Mth.floor(Mth.floor(PazConfig.getSunCost(type) * 2f).coerceAtLeast(4) *
        if (receivedWater > 1) PazConfig.HYDRATION_SUN_REDUCTION.toFloat() else 1f) // larger water sources halve the sun needed
    open fun timeRequiredForSeeds(): Int =
        PazConfig.getGrowTime(PazConfig.getSunCost(type), getBlockBelow().`is`(joshxviii.plantz.item.PazItems.ZEN_PLANT_POT.get()))

    /** Upstream, verbatim: also counts the grow timer down, so asking more often makes seeds ready sooner. */
    fun testGrowConditions(): PlantGrowNeeds {
        if (!canProduceSeeds()) return PlantGrowNeeds.CANNOT_GROW
        if (!isTame || !getBlockBelow().`is`(FARMABLE)) return PlantGrowNeeds.SOIL
        if (receivedWater <= 0) {
            if (exposedToRain()) receivedWater += 1
            return PlantGrowNeeds.WATER
        }
        if (seedGrowCooldown > 0) {
            --seedGrowCooldown
            if (coffeeBuff > 0) coffeeBuff = 0
            return PlantGrowNeeds.TIME
        }
        return PlantGrowNeeds.SUN
    }

    fun awardSeedPacket(player: Player) {
        val level = level() as? ServerLevel ?: return
        receivedSun = 0
        receivedWater = 0
        joshxviii.plantz.api.SeedMutationManager.resolve(this).forEach { stack ->
            level.addFreshEntity(net.minecraft.world.entity.item.ItemEntity(level, x, y + 0.5, z, stack))
        }
        playSound(net.minecraft.sounds.SoundEvents.ROOTED_DIRT_BREAK)
        joshxviii.plantz.PazCriteria.GROW_SEEDS.trigger(player)
    }
    // endregion

    // region pumpkin armor
    private var pumpkin: PumpkinArmor? = null
        set(value) { field = value; entityData.set(PUMPKIN_ARMOR, value?.health ?: 0f) }
    val pumpkinArmor: Float get() = entityData.get(PUMPKIN_ARMOR)
    fun hasPumpkinArmor(): Boolean = pumpkinArmor > 0
    private fun canPumpkinProtect(source: DamageSource): Boolean = hasPumpkinArmor() && !source.`is`(BYPASSES_PUMPKIN_ARMOR)

    fun applyPumpkinArmor(armor: PumpkinArmor) {
        pumpkin = armor
        playSound(joshxviii.plantz.PazSounds.newer("minecraft:item.wolf_armor.repair", net.minecraft.sounds.SoundEvents.ARMOR_EQUIP_TURTLE), 0.5f, 1f) // 26.x WOLF_ARMOR_REPAIR
        funnyBounce()
    }

    fun restorePumpkinFromArmor(asItem: Boolean = false) {
        val armor = pumpkin ?: return
        pumpkin = null
        val level = level() as? ServerLevel ?: return
        val restored = if (asItem) null else armor.toEntity(level)
        if (restored != null) {
            restored.moveTo(x, y, z, yRot, xRot)
            restored.yHeadRot = yHeadRot
            restored.yBodyRot = yBodyRot
            copyOwnerTo(restored)
            if (level.addFreshEntity(restored)) return
        }
        level.addFreshEntity(net.minecraft.world.entity.item.ItemEntity(level, x, y + 0.5, z, armor.toSeedPacket()))
    }

    fun copyOwnerTo(other: Plant) { other.ownerUUID = ownerUUID; other.isTame = isTame }

    override fun actuallyHurt(source: DamageSource, amount: Float) {
        val armor = pumpkin
        if (armor == null || !canPumpkinProtect(source)) return super.actuallyHurt(source, amount)
        pumpkin = armor.damaged(amount)
        val bits = net.minecraft.core.particles.BlockParticleOption(ParticleTypes.BLOCK, net.minecraft.world.level.block.Blocks.PUMPKIN.defaultBlockState())
        playSound(if (pumpkin == null) net.minecraft.sounds.SoundEvents.WOOD_BREAK else net.minecraft.sounds.SoundEvents.WOOD_HIT, 0.5f, 1.0f)
        addParticlesAroundSelf(bits, amount = if (pumpkin == null) 16..20 else 8..9, height = 0.0f, verticalSpreadScale = 0.1)
    }
    // endregion

    // region ground rules
    /** Never loads chunks, so it is safe while saving or generating. */
    fun safeGetBlockState(pos: BlockPos): BlockState {
        @Suppress("USELESS_CAST") val source = level().chunkSource as net.minecraft.world.level.chunk.ChunkSource?
        return source?.getChunkNow(pos.x shr 4, pos.z shr 4)?.getBlockState(pos) ?: net.minecraft.world.level.block.Blocks.AIR.defaultBlockState()
    }
    fun getBlockBelow(): BlockState = safeGetBlockState(BlockPos.containing(x, y - 0.001, z))
    /** On invalid ground a plant slowly dries out. */
    fun onValidGround(): Boolean = canWalk() || hasPumpkinArmor() || isAttached() || vehicle is joshxviii.plantz.entity.PlantPotMinecart ||
        ((if (canBreatheUnderwater()) isInWater || onGround() else onGround()) && canSurviveOn(getBlockBelow()))
    fun hasPlantPotProtection(): Boolean = isAttached() || getBlockBelow().`is`(PLANT_POT)
    // 26.x: entity tag minecraft:can_breathe_under_water
    override fun canBreatheUnderwater(): Boolean = this is CoffeeBean || this is Squash || type.`is`(PLANTABLE_ON_WATER)

    fun isOverEntityLimit(): Boolean {
        val level = level() as? ServerLevel ?: return false
        val limit = PazConfig.getEntityLimit(type)
        if (limit <= -1) return false
        return level.allEntities.count {
            it is Plant && it.type == type && it.isAlive && (PazConfig.COOP_PLANTING || it.owner == this.owner) &&
                blockPosition().distToCenterSqr(it.position()) < 32.0 * 32.0
        } >= limit
    }
    // endregion

    // region rolling (Wall-nut bowling)
    private fun calculateRollFriction() {
        val motion = deltaMovement
        if (motion.horizontalDistance() > 1.0e-4) setDeltaMovement(motion.x * ROLL_FRICTION, motion.y, motion.z * ROLL_FRICTION)
        if (deltaMovement.length() < 0.085 && leashHolder == null) stopRoll()
    }
    open fun stopRoll() {
        rolling = false
        deltaMovement = Vec3.ZERO
    }
    override fun shouldDiscardFriction(): Boolean = rolling || super.shouldDiscardFriction()
    override fun maxUpStep(): Float = if (rolling) ROLL_STEP_HEIGHT else super.maxUpStep()
    /** 1.20.1 has no bounciness: while rolling, half of the speed comes back from walls and floors. */
    override fun move(type: MoverType, motion: Vec3) {
        val before = deltaMovement
        super.move(type, motion)
        if (!rolling || level().isClientSide) return
        val after = deltaMovement
        val bx = if (horizontalCollision && after.x == 0.0 && kotlin.math.abs(before.x) > 0.02) -before.x * ROLL_BOUNCINESS else after.x
        val bz = if (horizontalCollision && after.z == 0.0 && kotlin.math.abs(before.z) > 0.02) -before.z * ROLL_BOUNCINESS else after.z
        val by = if (verticalCollision && kotlin.math.abs(before.y) > 0.2) -before.y * ROLL_BOUNCINESS else after.y
        if (bx != after.x || bz != after.z || by != after.y) deltaMovement = Vec3(bx, by, bz)
    }
    // endregion

    override fun doPush(entity: Entity) { if ((canWalk() || isOverlappingWithOther()) && !isAttached()) super.doPush(entity) }

    fun sunIsVisible(): Boolean =
        level().isDay && level().getBrightness(LightLayer.SKY, BlockPos.containing(x, eyeY, z)) >= 7

    fun sunHeal(sunAmount: Int = 1): Boolean {
        val success = health < maxHealth
        if (success) addParticlesAroundSelf(ParticleTypes.HAPPY_VILLAGER)
        heal(sunAmount * 4f) // upstream healing multiplier
        return success
    }

    fun hasSameOwner(target: Entity): Boolean = this.hasSameRootOwner(target)

    // --- placement (upstream) ---
    open fun canSurviveOn(block: BlockState): Boolean = canWalk() || block.`is`(PLANTABLE)
    open fun canPlaceOn(block: BlockState): Boolean = canSurviveOn(block)

    /** Whether another plant is in the same block space as this one (upstream, verbatim). */
    fun isOverlappingWithOther(): Boolean {
        if (canWalk() || rolling) return false
        val others = level().getEntitiesOfClass(Plant::class.java, AABB(blockPosition())) { it != this }
        return others.any { !(it.canWalk() || it.rolling) && it.isAlive && !it.isDeadOrDying && boundingBox.clampSize().intersects(it.boundingBox.clampSize()) }
    }

    /** Data that survives being dug up into a seed packet; loaded back when the packet is planted. */
    open fun saveRetainedData(tag: CompoundTag) {}

    override fun getPickResult(): ItemStack = SeedPacketItem.stackFor(this.type, CompoundTag().also { saveRetainedData(it) })

    var idleAnimationStartTick: Int = 0
    val initAnimationState = AnimationState()
    val idleAnimationState = AnimationState()
    val actionAnimationState = AnimationState()
    val coolDownAnimationState = AnimationState()
    val sleepAnimationState = AnimationState()
    val specialAnimation = AnimationState()
    val bounceAnimation = AnimationState()

    init {
        idleAnimationStartTick = this.random.nextInt(200, 240)
    }

    open fun canWalk(): Boolean = false
    open fun canLookAround(): Boolean = !rolling
    open fun clampToGrid(): Boolean = !canWalk() && !rolling && onValidGround() && !isOverlappingWithOther()
    open fun sleepsDuringDay(): Boolean = this.type.`is`(MUSHROOM)
    open fun sleepsDuringNight(): Boolean = false
    open fun stateUpdated(state: PlantState) {}
    open fun cooldownFinished() {}

    // disables body control
    protected val noLookControl = object : LookControl(this) {}
    override fun getLookControl(): LookControl {
        if (isImmobile || !canLookAround() || isAsleep) return noLookControl
        return super.getLookControl()
    }
    override fun createBodyControl(): BodyRotationControl =
        if (canWalk()) super.createBodyControl() else object : BodyRotationControl(this) { override fun clientTick() {} }

    override fun setYBodyRot(yBodyRot: Float) {
        if (canWalk()) super.setYBodyRot(yBodyRot)
        else {
            this.yRotO = yHeadRot
            this.yBodyRotO = yRotO
            this.yHeadRot = yHeadRot
            this.yHeadRotO = yHeadRot
        }
    }
    override fun setYHeadRot(yHeadRot: Float) {
        if (canWalk()) super.setYHeadRot(yHeadRot)
        else {
            this.yRotO = yHeadRot
            this.yBodyRotO = this.yRotO
            this.yHeadRot = yHeadRot
            this.yHeadRotO = this.yHeadRot
        }
    }
    override fun tickHeadTurn(yBodyRotT: Float, walkDist: Float): Float {
        if (canWalk()) return super.tickHeadTurn(yBodyRotT, walkDist)
        this.yBodyRotO = this.yRotO
        this.yBodyRot = this.yRot
        return walkDist
    }

    override fun defineSynchedData() {
        super.defineSynchedData()
        entityData.define(PLANT_STATE, PlantState.IDLE.ordinal)
        entityData.define(COOLDOWN, 0)
        entityData.define(SLEEPING, false)
        entityData.define(COFFEE_BUFF, 0)
        entityData.define(PUMPKIN_ARMOR, 0f)
        entityData.define(RECEIVED_SUN, 0)
        entityData.define(RECEIVED_WATER, 0)
        entityData.define(SEED_GROW_COOLDOWN, 0)
        entityData.define(ROLLING, false)
        entityData.define(POWERED, false)
        entityData.define(WEARER_ID, 0)
    }

    override fun onSyncedDataUpdated(accessor: EntityDataAccessor<*>) {
        super.onSyncedDataUpdated(accessor)
        if (state == PlantState.INIT) initAnimationState.startIfStopped(tickCount)
    }

    override fun addAdditionalSaveData(tag: CompoundTag) {
        super.addAdditionalSaveData(tag)
        tag.putInt("plantz:Cooldown", cooldown)
        tag.putInt("plantz:State", state.ordinal)
        tag.putBoolean("plantz:IsAsleep", isAsleep)
        tag.putInt("plantz:CoffeeBuff", coffeeBuff)
        tag.putInt("plantz:ReceivedSun", receivedSun)
        tag.putInt("plantz:ReceivedWater", receivedWater)
        tag.putInt("plantz:SeedGrowTime", seedGrowCooldown)
        pumpkin?.let { tag.put(PUMPKIN_KEY, it.save()) }
        tag.putBoolean("plantz:IsRolling", rolling)
        tag.putBoolean("plantz:IsPoweredUp", poweredUp)
    }

    override fun readAdditionalSaveData(tag: CompoundTag) {
        super.readAdditionalSaveData(tag)
        if (tag.contains("plantz:Cooldown")) cooldown = tag.getInt("plantz:Cooldown").coerceAtLeast(0)
        state = (if (tag.contains("plantz:State")) PlantState.byId(tag.getInt("plantz:State")) else PlantState.IDLE)
            .takeIf { it != PlantState.ACTION } ?: PlantState.IDLE
        isAsleep = tag.getBoolean("plantz:IsAsleep")
        coffeeBuff = tag.getInt("plantz:CoffeeBuff")
        receivedSun = tag.getInt("plantz:ReceivedSun")
        receivedWater = tag.getInt("plantz:ReceivedWater")
        seedGrowCooldown = tag.getInt("plantz:SeedGrowTime")
        pumpkin = if (tag.contains(PUMPKIN_KEY, 10)) PumpkinArmor.load(tag.getCompound(PUMPKIN_KEY)) else null
        rolling = tag.getBoolean("plantz:IsRolling")
        poweredUp = tag.getBoolean("plantz:IsPoweredUp")
        loadedFromSave = true
    }

    override fun registerGoals() {
        this.goalSelector.addGoal(1, SleepGoal(this, sleepDuringDay = sleepsDuringDay(), sleepDuringNight = sleepsDuringNight()))
        if (canLookAround()) {
            this.goalSelector.addGoal(3, RandomLookAroundGoal(this))
            this.goalSelector.addGoal(3, LookAtPlayerGoal(this, Player::class.java, 8.0f))
        }
        attackGoals()
    }
    open fun attackGoals() {
        this.targetSelector.addGoal(1, HurtByTargetGoal(this, Plant::class.java).setAlertOthers())
        this.targetSelector.addGoal(1, OwnerHurtByTargetGoal(this))
        this.targetSelector.addGoal(2, OwnerHurtTargetGoal(this))
    }

    override fun wantsToAttack(target: LivingEntity, owner: LivingEntity): Boolean =
        if (this.hasSameOwner(target)) false else (target !is Plant && super.wantsToAttack(target, owner))
    override fun canAttack(target: LivingEntity): Boolean = super.canAttack(target) && !this.hasSameOwner(target)

    override fun hurt(source: DamageSource, damage: Float): Boolean {
        if (level().isClientSide) return super.hurt(source, damage)
        if (source.`is`(IGNORED_BY_PLANTS)) return false
        if (isAttached() && source.entity === attachedEntity) return false
        if (source.directEntity != owner) source.entity?.let { if (hasSameOwner(it)) return false }
        val amount = if (hasPlantPotProtection() && source.entity is net.minecraft.world.entity.monster.Enemy)
            damage * PazConfig.PLANT_POT_DAMAGE_REDUCTION.toFloat() else damage
        if (amount <= 0) return false
        // zombie bites count as "zombie eat" damage (own sound + death message)
        val src = if (source.entity is Zombie && source.`is`(DamageTypes.MOB_ATTACK))
            PazDamageTypes.source(level(), PazDamageTypes.ZOMBIE_EAT, source.directEntity, source.entity) else source
        return super.hurt(src, amount)
    }

    override fun getHurtSound(source: DamageSource): SoundEvent? =
        if (source.`is`(PazDamageTypes.ZOMBIE_EAT)) PazSounds.ZOMBIE_EATS else if (canPumpkinProtect(source)) null else PazSounds.PLANT_HURT
    override fun getDeathSound(): SoundEvent? = PazSounds.PLANT_HURT

    override fun getStandingEyeHeight(pose: Pose, dimensions: EntityDimensions): Float =
        EYE_HEIGHTS[type] ?: (dimensions.height * 0.85f)

    override fun getBreedOffspring(level: ServerLevel, partner: AgeableMob): AgeableMob? = null
    override fun canRide(vehicle: Entity): Boolean = false
    override fun getMyRidingOffset(): Double = 0.0 // not the 0.14 of 1.20.1 animals: sits right in the pot cart
    override fun isFood(itemStack: ItemStack): Boolean = false
    override fun removeWhenFarAway(distanceToClosestPlayer: Double): Boolean = false

    override fun isImmobile(): Boolean = state == PlantState.INIT || super.isImmobile()

    // only up/down movement while planted
    override fun getDeltaMovement(): Vec3 = if (clampToGrid()) Vec3(0.0, super.getDeltaMovement().y, 0.0) else super.getDeltaMovement()
    override fun setDeltaMovement(motion: Vec3) {
        super.setDeltaMovement(if (clampToGrid() && !isInWater) Vec3(0.0, if (onGround()) 0.0 else motion.y, 0.0) else motion)
    }
    override fun travel(input: Vec3) {
        if (isAttached()) return
        if (!clampToGrid() || isInWater) return super.travel(input)
        if (tickCount % 20 != 0) return
        val oldY = y
        super.travel(input)
        // 1.20.1 calls a mob that did not move down "in the air" for a tick; a planted plant could be pushed off its spot in that tick
        if (y == oldY && canSurviveOn(getBlockBelow())) setOnGround(true)
    }
    fun applyGridClamp() {
        val gx = Mth.floor(x) + 0.5
        val gz = Mth.floor(z) + 0.5
        if (x != gx || z != gz) moveTo(gx, y, gz)
        hasImpulse = true
    }

    override fun setPos(x: Double, y: Double, z: Double) {
        if (clampToGrid() && !isPassenger && !isAttached()) super.setPos(Mth.floor(x) + 0.5, y, Mth.floor(z) + 0.5)
        else super.setPos(x, y, z)
    }

    override fun tick() {
        super.tick()
        val level = this.level()
        if (isAttached()) {
            if (!level.isClientSide && !tickAttachment()) return
            attachedEntity?.let {
                if (level.isClientSide) joshxviii.plantz.WornPlants.link(it, this)
                joshxviii.plantz.WornPlants.position(it, this)
            }
        }
        if (level.isClientSide && poweredUp && random.nextInt(16) == 0) addParticlesAroundSelf(joshxviii.plantz.particles.PazParticleTypes.POWERED_UP.get(), amount = 1..1)
        if (level is ServerLevel) {
            if (loadedFromSave) {
                loadedFromSave = false
                if (!isTame && joshxviii.plantz.raid.ZombieRaids.isNearActiveRaid(level.dimension(), blockPosition())) { vanish(level); return }
            }
            if (tickCount % 20 == 0) updatePlantPower(hasNearbyPlantzFlag(level))
            if (cooldown > 0 && !isAsleep) cooldown--
            if (cooldown == 0) cooldownFinished()
            if (!onValidGround() || isOverlappingWithOther()) {
                if (--nutrientSupply <= 0 && tickCount % 20 == 0) hurt(damageSources().dryOut(), 2.0f)
                if (nutrientSupply < 100 && random.nextInt(10) == 0) addParticlesAroundSelf(ParticleTypes.SPLASH, amount = 8..9)
            } else nutrientSupply = NUTRIENT_SUPPLY_MAX
            if (rolling) calculateRollFriction()
            // a plant that got off its spot anyway goes back to it; otherwise client and server disagree and it twitches
            else if (!isPassenger && !isAttached() && tickCount % 5 == 0 && clampToGrid() && (x != Mth.floor(x) + 0.5 || z != Mth.floor(z) + 0.5)) applyGridClamp()
        }
        if (!this.isNoAi) updateAnimationState()

        if (coffeeBuff > 0) {
            coffeeBuff--
            if (level.isClientSide && random.nextInt(35) == 0)
                addParticlesAroundSelf(joshxviii.plantz.particles.PazParticleTypes.ENERGIZED.get(), amount = 1..2, horizontalSpreadScale = 0.0)
        }

        val target = this.target
        if (target != null) getLookControl().setLookAt(target, 180.0f, 180.0f)

        if (level.isClientSide) {
            if (isAsleep && tickCount % 12 == 0 && random.nextFloat() > 0.7 && tickCount > 18 && isAlive) {
                val d = Vec3.directionFromRotation(xRot, yHeadRot).scale(boundingBox.xsize * 0.6) // upstream: a full width, which is above the next block
                level.addParticle(joshxviii.plantz.particles.PazParticleTypes.SLEEP.get(), d.x + getRandomX(0.2), d.y + eyeY - 0.1, d.z + getRandomZ(0.2), 0.0, 0.0, 0.0)
            }
        }
        val needs = testGrowConditions()
        if (level.isClientSide && tickCount % 25 == 0) when (needs) {
            PlantGrowNeeds.SUN -> joshxviii.plantz.particles.PazParticleTypes.NEEDS_SUN.get()
            PlantGrowNeeds.WATER -> joshxviii.plantz.particles.PazParticleTypes.NEEDS_WATER.get()
            else -> null
        }?.let { level.addParticle(it, x, y + eyeHeight + 0.55, z, 0.0, 0.0, 0.0) }

        if (clampToGrid() && !isAttached()) level.getEntitiesOfClass(Plant::class.java, AABB(blockPosition())) { it != this }
            .forEach { push(it) }
    }

    /** State machine for plant animations (verbatim from upstream). */
    private fun updateAnimationState() {
        if (state != PlantState.INIT && tickCount == 1) funnyBounce()
        when (state) {
            PlantState.INIT -> {
                initAnimationState.startIfStopped(tickCount)
                idleAnimationState.stop()
                if (tickCount >= 19) {
                    idleAnimationStartTick = 0
                    initAnimationState.stop()
                    idleAnimationState.startIfStopped(tickCount - idleAnimationStartTick)
                    state = if (cooldown > 0) PlantState.COOLDOWN else PlantState.IDLE
                }
            }
            PlantState.IDLE -> {
                idleAnimationState.startIfStopped(tickCount - idleAnimationStartTick)
                initAnimationState.stop()
                actionAnimationState.stop()
                coolDownAnimationState.stop()
                specialAnimation.stop()
                sleepAnimationState.stop()
                if (isAsleep) state = PlantState.SLEEP
                if (cooldown < 0) state = PlantState.ACTION
            }
            PlantState.ACTION -> {
                actionAnimationState.startIfStopped(tickCount)
                if (cooldown >= 0) state = PlantState.COOLDOWN
            }
            PlantState.COOLDOWN -> {
                idleAnimationState.startIfStopped(tickCount)
                sleepAnimationState.stop()
                if (cooldown == 0) state = PlantState.IDLE
                if (isAsleep) state = PlantState.SLEEP
            }
            PlantState.RECHARGE -> state = PlantState.IDLE
            PlantState.SLEEP -> {
                sleepAnimationState.startIfStopped(tickCount)
                idleAnimationState.stop()
                actionAnimationState.stop()
                coolDownAnimationState.stop()
                specialAnimation.stop()
                if (!isAsleep) state = PlantState.COOLDOWN
            }
            PlantState.GROWING -> {}
        }
    }

    fun applyCoffeeBuff(amount: Int = PazConfig.COFFEE_BUFF_DURATION) {
        coffeeBuff = amount
        playSound(net.minecraft.sounds.SoundEvents.WITCH_DRINK, 1f, 1.5f)
        addParticlesAroundSelf(joshxviii.plantz.particles.PazParticleTypes.ENERGIZED.get(), amount = 16..18)
        funnyBounce()
    }

    fun convertToPlantType(type: EntityType<out Plant>) {
        convertTo(type, true)?.let { plant ->
            (owner as? Player)?.let { plant.tame(it) } ?: plant.setOwnerUUID(ownerUUID)
            plant.health = plant.maxHealth
            plant.playSound(SoundEvents.ZOMBIE_VILLAGER_CONVERTED)
        }
    }

    /** Upstream Utils.kt Entity.addParticlesAroundSelf; server sends a particle packet, client spawns locally. */
    fun addParticlesAroundSelf(
        particle: net.minecraft.core.particles.ParticleOptions,
        amount: IntRange = 8..9,
        horizontalSpreadScale: Double = 1.0,
        verticalSpreadScale: Double = 1.0,
        height: Float = 0.2f,
        speed: Double = 0.0,
    ) {
        val lvl = level()
        if (lvl is ServerLevel) lvl.sendParticles(particle, x, y + height + bbHeight * 0.5, z, amount.random(), horizontalSpreadScale / 4, verticalSpreadScale / 2, horizontalSpreadScale / 4, speed)
        else repeat(amount.random()) {
            lvl.addParticle(particle, getRandomX(horizontalSpreadScale), y + height + random.nextDouble() * bbHeight * verticalSpreadScale, getRandomZ(horizontalSpreadScale),
                random.nextGaussian() * 0.02, random.nextGaussian() * 0.02, random.nextGaussian() * 0.02)
        }
    }

    fun funnyBounce() {
        bounceAnimation.stop()
        bounceAnimation.startIfStopped(tickCount)
    }

    // region players: digging up, sun, water, seed packets, glove
    fun verifyOwner(player: Player): Boolean {
        if (isTame && (player == owner || PazConfig.COOP_PLANTING)) return true
        if (!level().isClientSide) player.displayClientMessage(net.minecraft.network.chat.Component.translatable("message.plantz.not_yours",
            name.copy().withStyle(net.minecraft.ChatFormatting.BOLD)).withStyle(net.minecraft.ChatFormatting.RED), true)
        return false
    }

    fun dropAsSeedPacketItem(force: Boolean = false, dropPumpkin: Boolean = false): Boolean {
        val level = level() as? ServerLevel ?: return false
        if (force || customName != null) {
            val drop = pickResult
            customName?.let { drop.hoverName = it }
            level.addFreshEntity(net.minecraft.world.entity.item.ItemEntity(level, x, y + 0.5, z, drop))
        }
        restorePumpkinFromArmor(asItem = dropPumpkin)
        discard()
        return true
    }

    open fun attackedWithGlove(attacker: LivingEntity, item: ItemStack, hand: net.minecraft.world.InteractionHand) { funnyBounce() }
    override fun skipAttackInteraction(source: Entity): Boolean {
        if (source is Player && this.hasSameRootOwner(source) && source.mainHandItem.`is`(joshxviii.plantz.item.PazItems.GARDENING_GLOVE.get())) {
            source.playSound(net.minecraft.sounds.SoundEvents.PLAYER_ATTACK_NODAMAGE)
            if (!level().isClientSide && !isAttached()) attackedWithGlove(source, source.mainHandItem, net.minecraft.world.InteractionHand.MAIN_HAND)
            return true
        }
        return super.skipAttackInteraction(source)
    }

    override fun mobInteract(player: Player, hand: net.minecraft.world.InteractionHand): net.minecraft.world.InteractionResult =
        plantInteract(player, hand) ?: super.mobInteract(player, hand)

    override fun die(source: DamageSource) {
        super.die(source)
        val level = level() as? ServerLevel ?: return
        if (source.entity is Player) joshxviii.plantz.entity.Sun.award(level, position(), PazConfig.getSunCost(type) / 2)
    }

    // endregion

    override fun finalizeSpawn(
        level: ServerLevelAccessor,
        difficulty: DifficultyInstance,
        spawnReason: MobSpawnType,
        groupData: SpawnGroupData?,
        tag: CompoundTag?
    ): SpawnGroupData? {
        // 26.x SPAWN_ITEM_USE (seed packet) -> 1.20.1 SPAWN_EGG for now; seed packets come later in the slice.
        if (spawnReason == MobSpawnType.SPAWN_EGG) state = PlantState.INIT
        if (spawnReason == MobSpawnType.NATURAL) yRot = net.minecraft.core.Direction.getRandom(random).toYRot()
        return groupData
    }
}
