package joshxviii.plantz.entity.zombie

import joshxviii.plantz.isHypnotized
import joshxviii.plantz.raid.ZombieRaid
import joshxviii.plantz.raid.getZombieRaids
import joshxviii.plantz.ai.control.PazFlyingMoveControl
import joshxviii.plantz.ai.control.PazMoveControl
import joshxviii.plantz.ai.goal.FlyingPathfindingGoal
import joshxviii.plantz.ai.pathfinding.PazFlyingPathNavigation
import joshxviii.plantz.ai.pathfinding.PazGroundPathNavigation
import net.minecraft.world.entity.ai.control.MoveControl
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal
import net.minecraft.world.entity.ai.navigation.PathNavigation
import net.minecraft.world.entity.ai.navigation.WallClimberNavigation
import net.minecraft.world.entity.EquipmentSlot
import joshxviii.plantz.PazSounds
import joshxviii.plantz.ai.ZombieState
import net.minecraft.core.particles.BlockParticleOption
import net.minecraft.core.particles.ParticleTypes
import net.minecraft.nbt.CompoundTag
import net.minecraft.network.syncher.EntityDataAccessor
import net.minecraft.network.syncher.EntityDataSerializers
import net.minecraft.network.syncher.SynchedEntityData
import net.minecraft.server.level.ServerLevel
import net.minecraft.sounds.SoundEvent
import net.minecraft.sounds.SoundEvents
import net.minecraft.util.RandomSource
import net.minecraft.world.DifficultyInstance
import net.minecraft.world.damagesource.DamageSource
import net.minecraft.world.entity.*
import net.minecraft.world.entity.ai.attributes.AttributeSupplier
import net.minecraft.world.entity.ai.attributes.Attributes
import net.minecraft.world.entity.monster.Monster
import net.minecraft.world.entity.monster.Zombie
import net.minecraft.world.level.Level
import net.minecraft.world.level.ServerLevelAccessor
import net.minecraftforge.event.entity.living.ZombieEvent
import net.minecraft.world.Difficulty
import net.minecraft.world.level.GameRules
import net.minecraftforge.eventbus.api.Event

/**
 * Port of upstream entity/zombie/PazZombie.kt (MPL-2.0), IN PROGRESS.
 * Ported: synced state (IDLE/EMERGING/RETREATING), emerge/retreat state machine with dirt particles + sounds, custom
 * voice sounds, no sun burning, no drowning conversion, zombies don't fight zombies, emerge on reinforcement/event spawns,
 * same-type reinforcements (onSummonAid).
 * Batch C: item use (newspaper/door/shield), ducky tube in water, brain drops, step height.
 * Batch D: flying (balloons, bats, ghost), wall climbing, ranged-zombie goals, zombie friendly-fire rules, spawn table.
 * TODO: raids/flags/leaders, hypnosis, item use, brain drops, group spawning,
 * custom navigation/move controls, cape physics.
 */
abstract class PazZombie(type: EntityType<out PazZombie>, level: Level) : Zombie(type, level) {

    val emergeAnimation: AnimationState = AnimationState()
    val retreatAnimation: AnimationState = AnimationState()
    val floatAnimation: AnimationState = AnimationState()
    /** The species' own action animation (upstream: summonAnimation, chargeAnimation, bashAnimation, ...). */
    val actionAnimation: AnimationState = AnimationState()

    companion object {
        const val ZOMBIE_SPEED = 0.23

        data class PazZombieAttributes(
            val maxHealth: Double = 20.0,
            val attackDamage: Double = 2.0,
            val attackKnockback: Double = 0.4,
            val attackRange: Double = 1.5,
            val movementSpeed: Double = ZOMBIE_SPEED,
            val flyingSpeed: Double = ZOMBIE_SPEED,
            val jumpStrength: Double = 0.42,
            val followRange: Double = 50.0,
            val armor: Double = 0.0,
            val armorToughness: Double = 0.0,
            val spawnReinforcementsChance: Double = 0.0,
            val knockbackResistance: Double = 0.2,
            val stepHeight: Double = 0.6,
            val scale: Double = 1.0,
        ) {
            // stepHeight: Forge's STEP_HEIGHT_ADDITION on top of the 0.6 mob default. scale: renderer + hitbox (registration).
            // 1.20.1 lacks JUMP_STRENGTH (mobs), STEP_HEIGHT, ENTITY_INTERACTION_RANGE, SCALE, EXPLOSION_KNOCKBACK_RESISTANCE,
            // WATER_MOVEMENT_EFFICIENCY; step height 0.6 is the 1.20.1 mob default anyway.
            fun apply(builder: AttributeSupplier.Builder): AttributeSupplier.Builder = builder
                .add(Attributes.MAX_HEALTH, maxHealth)
                .add(Attributes.FOLLOW_RANGE, followRange)
                .add(Attributes.ATTACK_DAMAGE, attackDamage)
                .add(Attributes.ATTACK_KNOCKBACK, attackKnockback)
                .add(Attributes.MOVEMENT_SPEED, movementSpeed)
                .add(Attributes.SPAWN_REINFORCEMENTS_CHANCE, spawnReinforcementsChance)
                .add(Attributes.ARMOR, armor)
                .add(Attributes.ARMOR_TOUGHNESS, armorToughness)
                .add(Attributes.KNOCKBACK_RESISTANCE, knockbackResistance)
                .add(Attributes.FLYING_SPEED, flyingSpeed)
                .add(net.minecraftforge.common.ForgeMod.STEP_HEIGHT_ADDITION.get(), (stepHeight - 0.6).coerceAtLeast(0.0))

            fun build(): AttributeSupplier = apply(Monster.createMonsterAttributes()).build()
        }

        /**
         * Reinforcements. 26.x vanilla Zombie.hurtServer creates `getType()` (a hurt Browncoat calls Browncoats);
         * 1.20.1 hard-codes EntityType.ZOMBIE. Forge's SummonAidEvent lets us hand over the same type instead, which
         * restores the 26.x behaviour for every P&Z zombie. Vanilla then runs finalizeSpawn(REINFORCEMENT) -> EMERGING.
         */
        fun onSummonAid(event: ZombieEvent.SummonAidEvent) {
            val zombie = event.entity as? PazZombie ?: return
            val level = event.level
            // Forge's ALLOW skips vanilla's own checks, so roll exactly like vanilla here: attacker present, Hard,
            // random < SPAWN_REINFORCEMENTS_CHANCE, doMobSpawning. DENY otherwise (also stops a vanilla ZOMBIE roll).
            val roll = event.attacker != null
                && level.difficulty == Difficulty.HARD
                && zombie.random.nextFloat().toDouble() < event.summonChance
                && level.gameRules.getBoolean(GameRules.RULE_DOMOBSPAWNING)
            val aid = if (roll) zombie.type.create(level) as? Zombie else null
            if (aid == null) { event.result = Event.Result.DENY; return }
            event.customSummonedAid = aid
            event.result = Event.Result.ALLOW
        }

        /** upstream PazZombie.brainDropChance (LivingEntityMixin.dropAllDeathLoot): 1.5 %. */
        fun onDrops(event: net.minecraftforge.event.entity.living.LivingDropsEvent) {
            val zombie = event.entity
            val level = zombie.level() as? ServerLevel ?: return
            if (!level.gameRules.getBoolean(GameRules.RULE_DOMOBLOOT)) return
            if (zombie !is Zombie || zombie.type.`is`(CANNOT_DROP_BRAINS)) return
            if (level.random.nextFloat() < 0.015f && event.source.entity?.type?.`is`(DROP_LOOT_WHEN_KILLED_BY) == true)
                event.drops.add(net.minecraft.world.entity.item.ItemEntity(level, zombie.x, zombie.y, zombie.z,
                    joshxviii.plantz.item.PazItems.BRAIN.get().defaultInstance))
        }
        val IGNORED_BY_ZOMBIES: net.minecraft.tags.TagKey<net.minecraft.world.damagesource.DamageType> =
            net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.DAMAGE_TYPE, joshxviii.plantz.pazResource("ignored_by_zombies"))
        val ZOMBIE_RAIDERS: net.minecraft.tags.TagKey<EntityType<*>> =
            net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.ENTITY_TYPE, joshxviii.plantz.pazResource("zombie_raider"))

        /** upstream SPAWN_TABLE_WEIGHTS: gravestones and group spawns */
        fun rollZombieType(random: RandomSource): EntityType<out Zombie> {
            val table: List<Pair<EntityType<out Zombie>, Int>> = with(joshxviii.plantz.PazEntities) {
                listOf(BROWN_COAT.get() to 40, NEWSPAPER_ZOMBIE.get() to 8, DIGGER_ZOMBIE.get() to 2, DISCO_ZOMBIE.get() to 2, ALL_STAR.get() to 1)
            }
            var roll = random.nextInt(table.sumOf { it.second })
            for ((type, weight) in table) { if (roll < weight) return type; roll -= weight }
            return table.first().first
        }

        fun findSpawnPosition(level: ServerLevel, center: net.minecraft.core.BlockPos): net.minecraft.core.BlockPos? {
            val random = level.random
            repeat(8) {
                val at = center.offset(net.minecraft.util.Mth.randomBetweenInclusive(random, -3, 3), 0, net.minecraft.util.Mth.randomBetweenInclusive(random, -3, 3))
                var y = at.y
                while (y > level.minBuildHeight && level.isEmptyBlock(at.atY(y - 1))) y--
                while (y < level.maxBuildHeight && !level.isEmptyBlock(at.atY(y))) y++
                val pos = at.atY(y)
                if (level.isEmptyBlock(pos) && level.isEmptyBlock(pos.above())) return pos
            }
            return null
        }

        private val CANNOT_DROP_BRAINS = net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.ENTITY_TYPE,
            joshxviii.plantz.pazResource("cannot_drop_brains"))
        private val DROP_LOOT_WHEN_KILLED_BY = net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.ENTITY_TYPE,
            joshxviii.plantz.pazResource("drop_loot_when_killed_by"))

        val ZOMBIE_STATE: EntityDataAccessor<Int> = SynchedEntityData.defineId(PazZombie::class.java, EntityDataSerializers.INT)
        val FLYING: EntityDataAccessor<Boolean> = SynchedEntityData.defineId(PazZombie::class.java, EntityDataSerializers.BOOLEAN)
        val BOSSIFIED: EntityDataAccessor<Boolean> = SynchedEntityData.defineId(PazZombie::class.java, EntityDataSerializers.BOOLEAN)
        private val RAID_FLAGS: EntityDataAccessor<Byte> = SynchedEntityData.defineId(PazZombie::class.java, EntityDataSerializers.BYTE)
        private val BOSSIFY_ID: java.util.UUID = java.util.UUID.nameUUIDFromBytes("plantz:bossify".toByteArray())
        /** 26.x BOSS_SCALE adds 0.33 to the SCALE attribute (1.0 for every zombie that can become a boss). */
        const val BOSS_SCALE = 1.33f
    }

    override fun getAmbientSound(): SoundEvent = PazSounds.get("entity.browncoat.ambient")
    override fun getHurtSound(source: DamageSource): SoundEvent = PazSounds.get("entity.browncoat.hurt")
    override fun getDeathSound(): SoundEvent = PazSounds.get("entity.browncoat.death")
    override fun getStepSound(): SoundEvent = SoundEvents.ZOMBIE_STEP

    var state: ZombieState
        get() = ZombieState.byId(this.entityData.get(ZOMBIE_STATE))
        set(value) = this.entityData.set(ZOMBIE_STATE, value.ordinal)

    var isFlying: Boolean
        get() = this.entityData.get(FLYING)
        set(value) {
            this.entityData.set(FLYING, value)
            updateNavigation()
        }

    // region bosses (upstream raid/BossType.bossify; 1.20.1 has no SCALE attribute, so the size is a synced flag)
    var isBossified: Boolean
        get() = entityData.get(BOSSIFIED)
        private set(value) = entityData.set(BOSSIFIED, value)

    // upstream ZombieRaider / ZombieRaidData (raid membership; synced for the markers on the screen)
    private fun raidFlag(bit: Int) = entityData.get(RAID_FLAGS).toInt() and bit != 0
    private fun setRaidFlag(bit: Int, on: Boolean) = entityData.set(RAID_FLAGS, entityData.get(RAID_FLAGS).toInt().let { if (on) it or bit else it and bit.inv() }.toByte())
    var isFromRaid: Boolean get() = raidFlag(1); set(v) = setRaidFlag(1, v)
    var isRaidLeader: Boolean get() = raidFlag(2); set(v) = setRaidFlag(2, v)
    var isRaidBoss: Boolean get() = raidFlag(4); set(v) = setRaidFlag(4, v)
    var addsHealthToRaid: Boolean get() = !raidFlag(8); set(v) = setRaidFlag(8, !v)
    /** never walks to a Plantz Flag (summoned minions, goats) */
    var ignoresFlag: Boolean get() = raidFlag(16); set(v) = setRaidFlag(16, v)
    override fun getVoicePitch(): Float = if (isBossified) super.getVoicePitch() * 0.65f else super.getVoicePitch()

    fun bossify() {
        isBossified = true
        fun boost(attribute: net.minecraft.world.entity.ai.attributes.Attribute, amount: Double, op: net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation) {
            val a = getAttribute(attribute) ?: return
            if (a.getModifier(BOSSIFY_ID) == null) a.addPermanentModifier(net.minecraft.world.entity.ai.attributes.AttributeModifier(BOSSIFY_ID, "plantz:bossify", amount, op))
        }
        boost(Attributes.MAX_HEALTH, 2.25, net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.MULTIPLY_TOTAL)
        boost(Attributes.ATTACK_DAMAGE, 2.0, net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.MULTIPLY_BASE)
        // step height is an addition on top of 0.6 here: +50 % of the full height
        boost(net.minecraftforge.common.ForgeMod.STEP_HEIGHT_ADDITION.get(), 0.3, net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADDITION)
        health = maxHealth
        onBossified()
    }
    protected open fun onBossified() {}
    override fun getScale(): Float = if (isBossified) super.getScale() * BOSS_SCALE else super.getScale()
    override fun onSyncedDataUpdated(accessor: EntityDataAccessor<*>) {
        super.onSyncedDataUpdated(accessor)
        if (accessor == BOSSIFIED) refreshDimensions()
    }
    // endregion

    // region cape physics (upstream moveCape, same as the player's cloak)
    var xCape = 0.0; var yCape = 0.0; var zCape = 0.0
    var xCapeO = 0.0; var yCapeO = 0.0; var zCapeO = 0.0
    private fun moveCape() {
        xCapeO = xCape; yCapeO = yCape; zCapeO = zCape
        val dx = x - xCape; val dy = y - yCape; val dz = z - zCape
        if (kotlin.math.abs(dx) > 10 || kotlin.math.abs(dy) > 10 || kotlin.math.abs(dz) > 10) {
            xCape = x; yCape = y; zCape = z; xCapeO = x; yCapeO = y; zCapeO = z
        } else { xCape += dx * 0.25; yCape += dy * 0.25; zCape += dz * 0.25 }
    }
    // endregion

    /** Upstream getMoveControl overrides: while true (smashing, summoning, building, ...) the zombie doesn't walk. 1.20.1 ticks the field directly. */
    protected open val holdsStill: Boolean get() = false
    override fun customServerAiStep() {
        super.customServerAiStep()
        val wanted = if (holdsStill) noMoveControl else if (isFlying) flyingMoveControl else groundMoveControl
        if (moveControl !== wanted) moveControl = wanted
    }

    /** Upstream updateControlFlags on the zombies that can be ridden: a zombie rider doesn't take over. */
    protected fun updateRiddenControlFlags() {
        val rider = controllingPassenger
        val free = rider !is net.minecraft.world.entity.Mob || rider.type.`is`(ZOMBIE_RAIDERS)
        val f = net.minecraft.world.entity.ai.goal.Goal.Flag.MOVE
        goalSelector.setControlFlag(f, free)
        goalSelector.setControlFlag(net.minecraft.world.entity.ai.goal.Goal.Flag.JUMP, free && vehicle !is net.minecraft.world.entity.vehicle.Boat)
        goalSelector.setControlFlag(net.minecraft.world.entity.ai.goal.Goal.Flag.LOOK, free)
        goalSelector.setControlFlag(net.minecraft.world.entity.ai.goal.Goal.Flag.TARGET, free)
    }

    /** Set by every balloon tied to this zombie, each tick (upstream looks its leashed balloons up instead). */
    var lastBalloonTick = -100

    // region navigation (upstream updateNavigation): walking, wall climbing, or flying
    protected val groundNavigation: PathNavigation = navigation
    protected val climbingNavigation: WallClimberNavigation by lazy { joshxviii.plantz.ai.pathfinding.PazWallClimberNavigation(this, level()) }
    protected val flyingNavigation: PazFlyingPathNavigation by lazy {
        PazFlyingPathNavigation(this, level()).also { it.setCanOpenDoors(false); it.setCanFloat(true) }
    }
    protected val groundMoveControl: MoveControl by lazy { PazMoveControl(this) }
    protected val flyingMoveControl: MoveControl by lazy { PazFlyingMoveControl(this, 20, true) }
    protected val noMoveControl: MoveControl by lazy { object : MoveControl(this) { override fun tick() { mob.zza = 0f } } }

    fun updateNavigation() {
        val wanted: PathNavigation = if (isFlying) flyingNavigation else if (canClimbWalls()) climbingNavigation else groundNavigation
        if (this.navigation !== wanted) {
            this.navigation.stop()
            this.navigation = wanted
        }
        this.moveControl = if (isFlying) flyingMoveControl else if (isImmobile) noMoveControl else groundMoveControl
        if (isFlying) this.isNoGravity = true
        else if (keepsNoGravity().not()) this.isNoGravity = false
    }
    /** upstream: robots and the Pirate Captain's ghost manage gravity themselves */
    protected open fun keepsNoGravity(): Boolean = false

    override fun createNavigation(level: Level): PathNavigation = PazGroundPathNavigation(this, level)
    override fun onEquipItem(slot: EquipmentSlot, oldStack: net.minecraft.world.item.ItemStack, stack: net.minecraft.world.item.ItemStack) {
        super.onEquipItem(slot, oldStack, stack)
        if (slot != EquipmentSlot.LEGS) return
        val tube = joshxviii.plantz.item.PazItems.DUCKY_TUBE.get()
        if (stack.`is`(tube)) { groundNavigation.setCanFloat(true); getNavigation().recomputePath() }
        else if (oldStack.`is`(tube)) { groundNavigation.setCanFloat(false); getNavigation().recomputePath() }
    }

    override fun registerGoals() {
        super.registerGoals()
        this.goalSelector.addGoal(7, FlyingPathfindingGoal(this, hoverGroundHeight = 1.5))
    }

    /** Zombie.addBehaviourGoals without the melee goal, for zombies that fight at range. */
    fun addBehaviourGoalsNoMelee() {
        this.goalSelector.addGoal(6, net.minecraft.world.entity.ai.goal.MoveThroughVillageGoal(this, 1.0, true, 4) { this.canBreakDoors() })
        this.goalSelector.addGoal(7, net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal(this, 1.0))
        this.targetSelector.addGoal(1, HurtByTargetGoal(this).setAlertOthers(net.minecraft.world.entity.monster.ZombifiedPiglin::class.java))
        this.targetSelector.addGoal(2, NearestAttackableTargetGoal(this, net.minecraft.world.entity.player.Player::class.java, true))
        this.targetSelector.addGoal(3, NearestAttackableTargetGoal(this, net.minecraft.world.entity.npc.AbstractVillager::class.java, false))
        this.targetSelector.addGoal(3, NearestAttackableTargetGoal(this, net.minecraft.world.entity.animal.IronGolem::class.java, true))
        this.targetSelector.addGoal(5, NearestAttackableTargetGoal(this, net.minecraft.world.entity.animal.Turtle::class.java, 10, true, false,
            net.minecraft.world.entity.animal.Turtle.BABY_ON_LAND_SELECTOR))
    }

    override fun travel(travelVector: net.minecraft.world.phys.Vec3) {
        if (isFlying && this.isEffectiveAi) {
            val fly = attributes.getValue(Attributes.FLYING_SPEED).toFloat() * this.speed * 0.25f
            val (accel, drag) = if (isInWater) fly * 0.8f to 0.8 else if (isInLava) fly * 0.5f to 0.5 else fly to 0.91
            val input = if (!isInWater && !isInLava && travelVector.lengthSqr() > 1.0E-5) travelVector.normalize() else travelVector
            this.moveRelative(accel, input)
            this.move(MoverType.SELF, this.deltaMovement)
            this.deltaMovement = this.deltaMovement.scale(drag)
            this.calculateEntityAnimation(true)
            return
        }
        super.travel(travelVector)
    }
    open fun canClimbWalls(): Boolean = false
    override fun onClimbable(): Boolean = if (canClimbWalls() && !level().isClientSide) this.horizontalCollision else super.onClimbable()
    // endregion

    private var pendingBalloons: Pair<Int, List<net.minecraft.world.item.DyeColor>>? = null
    /** upstream spawnBalloons */
    fun spawnBalloons(count: Int, colors: List<net.minecraft.world.item.DyeColor>) {
        val level = level() as? ServerLevel ?: return
        if (!isAddedToWorld) { pendingBalloons = count to colors; return } // still being set up: tie them on once it's in the world
        repeat(count) {
            val balloon = joshxviii.plantz.PazEntities.BALLOON.get().create(level) ?: return
            balloon.dyeColor = colors.random()
            balloon.moveTo((random.nextDouble() - 0.5) * 2 + x, eyeY + 1.0, (random.nextDouble() - 0.5) * 2 + z)
            balloon.holder = this
            level.addFreshEntity(balloon)
        }
        lastBalloonTick = tickCount
    }

    protected open fun ignoreZombieDamage(): Boolean = true
    /** Zombies' own attacks (and fireworks fired by zombies) don't hurt other zombies. */
    override fun hurt(source: DamageSource, amount: Float): Boolean {
        if (ignoreZombieDamage() && !source.directEntity.isHypnotized() && (source.`is`(IGNORED_BY_ZOMBIES) || (source.`is`(net.minecraft.world.damagesource.DamageTypes.FIREWORKS) &&
                source.entity?.type?.`is`(ZOMBIE_RAIDERS) == true && !source.entity.isHypnotized()))) return false
        return super.hurt(source, amount)
    }

    private var spawnedFromItem = false
    /** Runs on the first tick after a spawn egg, when the egg's variant NBT has been applied. */
    protected open fun onSpawnedFromItem() {}

    var retreatTime = -1
    var emergeTime = -1

    var waterTime = -1

    /** upstream useItems: zombies hold up newspapers, doors and shields (#plantz:zombie_can_use) */
    fun useItems() {
        if (isUsingItem) return
        val hand = when {
            getItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND).`is`(joshxviii.plantz.item.PazItems.ZOMBIE_CAN_USE) -> net.minecraft.world.InteractionHand.MAIN_HAND
            getItemInHand(net.minecraft.world.InteractionHand.OFF_HAND).`is`(joshxviii.plantz.item.PazItems.ZOMBIE_CAN_USE) -> net.minecraft.world.InteractionHand.OFF_HAND
            else -> return
        }
        startUsingItem(hand)
    }

    override fun tick() {
        super.tick()
        val serverLevel = level() as? ServerLevel
        if (spawnedFromItem && serverLevel != null) { spawnedFromItem = false; onSpawnedFromItem() }
        if (serverLevel != null) pendingBalloons?.let { (n, c) -> pendingBalloons = null; spawnBalloons(n, c) }
        useItems()
        if (serverLevel == null) moveCape()
        if (serverLevel != null && canEquipBalloons()) isFlying = tickCount - lastBalloonTick in 0..10
        if (isEyeInFluid(net.minecraft.tags.FluidTags.WATER)) {
            waterTime++
            if (waterTime >= 250 && canEquipDuckyInWater() && serverLevel != null &&
                !getItemBySlot(EquipmentSlot.LEGS).`is`(joshxviii.plantz.item.PazItems.DUCKY_TUBE.get())) {
                val legs = getItemBySlot(EquipmentSlot.LEGS)
                if (!legs.isEmpty && kotlin.math.max(random.nextFloat() - 0.1f, 0.0f) < getEquipmentDropChance(EquipmentSlot.LEGS))
                    spawnAtLocation(legs)
                setItemSlot(EquipmentSlot.LEGS, joshxviii.plantz.item.PazItems.DUCKY_TUBE.get().defaultInstance)
                setDropChance(EquipmentSlot.LEGS, 0.0f)
            }
        } else waterTime = -1
        if (state != ZombieState.RETREATING) retreatTime = -1
        when (state) {
            ZombieState.IDLE -> {
                emergeAnimation.stop(); retreatAnimation.stop(); floatAnimation.stop()
                if (isFlying) state = ZombieState.FLYING
            }
            ZombieState.FLYING -> {
                floatAnimation.startIfStopped(tickCount)
                if (!isFlying) state = ZombieState.IDLE
            }
            ZombieState.EMERGING -> {
                emergeAnimation.startIfStopped(tickCount)
                retreatAnimation.stop(); floatAnimation.stop()
                if (emergeTime++ > emergingTime()) { state = ZombieState.IDLE; emergeTime = -1 }
                if (emergeTime < 15) {
                    if (emergeTime % 8 == 0) playSound(SoundEvents.ROOTED_DIRT_HIT, 1.0f, 0.2f)
                    serverLevel?.sendParticles(BlockParticleOption(ParticleTypes.BLOCK, serverLevel.getBlockState(blockPosition().below())),
                        x, y + 0.05, z, 8, 0.25, 0.0, 0.25, 0.4)
                }
            }
            ZombieState.RETREATING -> {
                retreatAnimation.startIfStopped(tickCount)
                emergeAnimation.stop(); floatAnimation.stop()
                if (retreatTime++ > 28) {
                    serverLevel?.sendParticles(ParticleTypes.LARGE_SMOKE, x, y, z, 10, 0.5, 0.5, 0.5, 0.02)
                    discard()
                }
                if (retreatTime % 8 == 0) playSound(SoundEvents.ROOTED_DIRT_HIT, 1.0f, 0.2f)
                serverLevel?.sendParticles(BlockParticleOption(ParticleTypes.BLOCK, serverLevel.getBlockState(blockPosition().below())),
                    x, y + 0.05, z, 4, 0.25, 0.0, 0.25, 0.4)
            }
        }
    }

    override fun isImmobile(): Boolean = state == ZombieState.EMERGING || state == ZombieState.RETREATING || super.isImmobile()

    override fun defineSynchedData() {
        super.defineSynchedData()
        entityData.define(ZOMBIE_STATE, ZombieState.IDLE.ordinal)
        entityData.define(FLYING, false)
        entityData.define(BOSSIFIED, false)
        entityData.define(RAID_FLAGS, 0.toByte())
    }

    override fun addAdditionalSaveData(tag: CompoundTag) {
        super.addAdditionalSaveData(tag)
        tag.putInt("plantz:State", state.ordinal)
        tag.putBoolean("plantz:IsFlying", isFlying)
        if (isBossified) tag.putBoolean("plantz:Bossified", true)
        tag.putByte("plantz:RaidFlags", entityData.get(RAID_FLAGS))
    }

    override fun readAdditionalSaveData(tag: CompoundTag) {
        super.readAdditionalSaveData(tag)
        isFlying = tag.getBoolean("plantz:IsFlying")
        isBossified = tag.getBoolean("plantz:Bossified")
        entityData.set(RAID_FLAGS, tag.getByte("plantz:RaidFlags"))
        state = ZombieState.byId(tag.getInt("plantz:State"))
        // equipment read from NBT doesn't go through onEquipItem (upstream LivingEntityMixin.loadCustomFlags)
        if (getItemBySlot(EquipmentSlot.LEGS).`is`(joshxviii.plantz.item.PazItems.DUCKY_TUBE.get())) {
            groundNavigation.setCanFloat(true)
            setPathfindingMalus(net.minecraft.world.level.pathfinder.BlockPathTypes.WATER, 0.0F)
        }
    }

    open fun emergingTime(): Int = 40
    open fun canEquipDuckyInWater() = true
    open fun canEquipBalloons() = true
    override fun isWithinMeleeAttackRange(target: LivingEntity): Boolean = !isImmobile && super.isWithinMeleeAttackRange(target)
    override fun checkSpawnObstruction(level: net.minecraft.world.level.LevelReader): Boolean =
        if (canEquipDuckyInWater()) level.isUnobstructed(this) else super.checkSpawnObstruction(level)
    override fun wantsToPickUp(stack: net.minecraft.world.item.ItemStack): Boolean =
        stack.`is`(joshxviii.plantz.item.PazItems.BRAIN.get()) || (!stack.`is`(joshxviii.plantz.item.PazItems.PLANTZ_FLAG_ITEM.get()) && super.wantsToPickUp(stack))

    /** Upstream forgets the hypnotized attacker here (its effect, damage and projectile code all expect it to fight zombies). Fixed here. */
    override fun canAttack(target: LivingEntity): Boolean =
        if (!isHypnotized() && !target.isHypnotized() && target is Zombie) false else super.canAttack(target)
    override fun maxUpStep(): Float = if (isInWater) 0.5f else super.maxUpStep()
    override fun isSunSensitive(): Boolean = false
    override fun convertsInWater(): Boolean = false
    override fun isBaby(): Boolean = false
    override fun populateDefaultEquipmentSlots(random: RandomSource, difficulty: DifficultyInstance) {}
    fun isBabyZombie() = super.isBaby()
    fun randomEquip(random: RandomSource, difficulty: DifficultyInstance) = super.populateDefaultEquipmentSlots(random, difficulty)

    override fun finalizeSpawn(level: ServerLevelAccessor, difficulty: DifficultyInstance, spawnReason: MobSpawnType,
                               groupData: SpawnGroupData?, tag: CompoundTag?): SpawnGroupData? {
        (groupData as? joshxviii.plantz.raid.PazZombieGroupData)?.let { g ->
            if (g.isRaider) {
                addsHealthToRaid = g.isCountedTowardRaidHealth
                level.level.getZombieRaids().getNearbyRaid(blockPosition(), ZombieRaid.RAID_DISTANCE)?.joinRaid(level.level, this, true, joinAsBoss = g.isBoss)
            }
            ignoresFlag = g.ignoreFlag
        }
        val data = super.finalizeSpawn(level, difficulty, spawnReason, groupData, tag)
        if (spawnReason == MobSpawnType.REINFORCEMENT || spawnReason == MobSpawnType.EVENT) state = ZombieState.EMERGING
        if (canEquipDuckyInWater() && level.getBlockState(blockPosition()).fluidState.type == net.minecraft.world.level.material.Fluids.WATER) {
            setItemSlot(EquipmentSlot.LEGS, joshxviii.plantz.item.PazItems.DUCKY_TUBE.get().defaultInstance)
            setDropChance(EquipmentSlot.LEGS, if (spawnReason != MobSpawnType.NATURAL) 0.0f else 0.15f)
        }
        useItems()
        spawnedFromItem = spawnReason == MobSpawnType.SPAWN_EGG
        return data
    }
}
