package joshxviii.plantz.entity.zombie

import joshxviii.plantz.PazEffects
import joshxviii.plantz.PazEntities
import joshxviii.plantz.PazSounds
import joshxviii.plantz.ai.ZombieState
import joshxviii.plantz.ai.goal.NavigateToTargetGoal
import joshxviii.plantz.ai.goal.ProjectileAttackGoal
import joshxviii.plantz.applyImpulse
import joshxviii.plantz.block.GravestoneBlock
import joshxviii.plantz.entity.plant.ExplosivePlant.Companion.scaledExplosion
import joshxviii.plantz.entity.projectile.PaintBall
import joshxviii.plantz.item.DyeBlasterItem
import joshxviii.plantz.item.PazItems
import joshxviii.plantz.newFallingBlock
import joshxviii.plantz.pazResource
import joshxviii.plantz.toAngle
import net.minecraft.core.BlockPos
import net.minecraft.core.Direction
import net.minecraft.core.particles.BlockParticleOption
import net.minecraft.core.particles.ParticleTypes
import net.minecraft.nbt.CompoundTag
import net.minecraft.nbt.ListTag
import net.minecraft.network.chat.Component
import net.minecraft.network.syncher.EntityDataAccessor
import net.minecraft.network.syncher.EntityDataSerializers
import net.minecraft.network.syncher.SynchedEntityData
import net.minecraft.server.level.ServerLevel
import net.minecraft.sounds.SoundEvent
import net.minecraft.sounds.SoundEvents
import net.minecraft.tags.DamageTypeTags
import net.minecraft.tags.ItemTags
import net.minecraft.util.Mth
import net.minecraft.util.StringRepresentable
import net.minecraft.world.Difficulty
import net.minecraft.world.DifficultyInstance
import net.minecraft.world.damagesource.DamageSource
import net.minecraft.world.effect.MobEffectInstance
import net.minecraft.world.effect.MobEffects
import net.minecraft.world.entity.*
import net.minecraft.world.entity.ai.control.MoveControl
import net.minecraft.world.entity.ai.goal.Goal
import net.minecraft.world.entity.projectile.FireworkRocketEntity
import net.minecraft.world.entity.projectile.ProjectileUtil
import net.minecraft.world.item.CrossbowItem
import net.minecraft.world.item.DyeColor
import net.minecraft.world.item.FireworkRocketItem
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items
import net.minecraft.world.item.ArmorItem
import net.minecraft.world.level.GameRules
import net.minecraft.world.level.Level
import net.minecraft.world.level.ServerLevelAccessor
import net.minecraft.world.level.block.state.BlockState
import net.minecraft.world.phys.Vec3
import net.minecraftforge.common.Tags

// Ports of upstream entity/zombie/{Imp, DiggerZombie, GraveDigger, SoldierZombie, Zombat, PirateCaptain, PirateCaptainGhost}.kt

private fun wasPlaced(reason: MobSpawnType) = reason == MobSpawnType.EVENT || reason == MobSpawnType.SPAWN_EGG || reason == MobSpawnType.COMMAND

// region Imp
enum class ImpVariant(val suffix: String) : StringRepresentable {
    IMP(""), YETI("yeti"), MUMMY("mummy"), DISCO_BALL("disco_ball"), PIRATE("pirate");
    override fun getSerializedName(): String = suffix
    fun explodable() = this == PIRATE || this == DISCO_BALL
    companion object {
        fun byName(name: String) = entries.firstOrNull { it.suffix == name } ?: IMP
        fun byId(id: Int) = entries.getOrElse(id) { IMP }
    }
}

class Imp(type: EntityType<out Imp>, level: Level) : PazZombie(type, level) {
    companion object {
        val DATA_VARIANT_ID: EntityDataAccessor<Int> = SynchedEntityData.defineId(Imp::class.java, EntityDataSerializers.INT)
        val PRIMED: EntityDataAccessor<Boolean> = SynchedEntityData.defineId(Imp::class.java, EntityDataSerializers.BOOLEAN)
    }
    init { xpReward = 3 }
    var variant: ImpVariant
        get() = ImpVariant.byId(entityData.get(DATA_VARIANT_ID))
        set(value) = entityData.set(DATA_VARIANT_ID, value.ordinal)
    /** Carries a barrel / disco ball that blows up on contact or death. */
    var primed: Boolean
        get() = entityData.get(PRIMED) && variant.explodable()
        set(value) = entityData.set(PRIMED, value)

    override fun defineSynchedData() {
        super.defineSynchedData()
        entityData.define(PRIMED, true)
        entityData.define(DATA_VARIANT_ID, ImpVariant.IMP.ordinal)
    }
    override fun addAdditionalSaveData(tag: CompoundTag) {
        super.addAdditionalSaveData(tag)
        tag.putString("variant", variant.serializedName)
        tag.putBoolean("primed", entityData.get(PRIMED)) // raw flag: a variant spawn egg is merged over a plain (non-explosive) imp
    }
    override fun readAdditionalSaveData(tag: CompoundTag) {
        super.readAdditionalSaveData(tag)
        variant = ImpVariant.byName(tag.getString("variant"))
        primed = !tag.contains("primed") || tag.getBoolean("primed")
    }

    override fun getAmbientSound(): SoundEvent = PazSounds.get("entity.imp.ambient")
    override fun getHurtSound(source: DamageSource): SoundEvent = PazSounds.get("entity.imp.hurt")
    override fun getDeathSound(): SoundEvent = PazSounds.get("entity.imp.death")
    override fun getTypeName(): Component =
        if (variant != ImpVariant.IMP) Component.translatable("entity.plantz.imp.variant.${variant.suffix}") else super.getTypeName()

    override fun tick() {
        super.tick()
        if (primed) target?.let { if (distanceToSqr(it) < 1.0) explode() }
    }

    fun explode() {
        val level = level() as? ServerLevel ?: return
        primed = false
        applyImpulse(0.0, 1.0, 0.0, 1f, 0.5f)
        // upstream calculator: hurts entities, never breaks blocks
        level.explode(this, x, y + 0.5, z, 1.5f, Level.ExplosionInteraction.NONE)
        if (variant == ImpVariant.DISCO_BALL) {
            level.sendParticles(joshxviii.plantz.particles.PazParticleTypes.CONFETTI.get(), x, y + eyeHeight, z, 25, 0.2, 0.2, 0.2, 0.15)
            playSound(PazSounds.get("entity.disco_zombie.summon"), 1f, 0.75f)
        }
        scaledExplosion()
    }

    override fun canPickUpLoot(): Boolean = false
    override fun canFreeze(): Boolean = variant != ImpVariant.YETI && super.canFreeze()
    override fun tickDeath() {
        if (lastDamageSource?.directEntity != null && deathTime == 0 && primed) explode()
        super.tickDeath()
    }

    override fun doHurtTarget(target: Entity): Boolean {
        val hurt = super.doHurtTarget(target)
        if (hurt && target is LivingEntity) {
            val time = when (level().difficulty) { Difficulty.NORMAL -> 5; Difficulty.HARD -> 12; else -> 0 }
            val chance = random.nextFloat()
            when (variant) {
                ImpVariant.IMP -> if (chance < 0.2f) target.addEffect(MobEffectInstance(PazEffects.TOXIC.get(), time * 20, 0), this)
                ImpVariant.MUMMY -> if (chance < 0.33f) target.addEffect(MobEffectInstance(MobEffects.WITHER, (time * 10).coerceAtLeast(10), 1), this)
                ImpVariant.YETI -> if (chance < 0.5f) target.addEffect(MobEffectInstance(PazEffects.CHILLED.get(), (time * 30).coerceAtLeast(20), 1), this)
                else -> {}
            }
        }
        return hurt
    }

    fun spawnWithBalloons() = spawnBalloons(1, when (variant) {
        ImpVariant.YETI -> listOf(DyeColor.LIGHT_BLUE, DyeColor.WHITE)
        ImpVariant.PIRATE -> listOf(DyeColor.BLACK, DyeColor.RED)
        else -> listOf(DyeColor.RED, DyeColor.YELLOW, DyeColor.BLUE)
    })
    private var balloonsNextTick = false
    override fun aiStep() {
        super.aiStep()
        if (balloonsNextTick && !level().isClientSide) {
            balloonsNextTick = false
            spawnWithBalloons()
        }
    }

    override fun finalizeSpawn(level: ServerLevelAccessor, difficulty: DifficultyInstance, spawnReason: MobSpawnType,
                               groupData: SpawnGroupData?, tag: CompoundTag?): SpawnGroupData? {
        val data = super.finalizeSpawn(level, difficulty, spawnReason, groupData, tag)
        if (!wasPlaced(spawnReason)) {
            setCanPickUpLoot(false)
            setCanBreakDoors(true)
            val biome = level.getBiome(blockPosition())
            variant = if (biome.`is`(Tags.Biomes.IS_SNOWY)) ImpVariant.YETI else if (biome.`is`(Tags.Biomes.IS_DESERT)) ImpVariant.MUMMY else ImpVariant.IMP
            if (getItemBySlot(EquipmentSlot.HEAD).isEmpty) {
                if (level.random.nextFloat() < 0.05f) setItemSlot(EquipmentSlot.HEAD, ItemStack(PazItems.CONE.get()))
                else if (level.random.nextFloat() < 0.01f) setItemSlot(EquipmentSlot.HEAD, ItemStack(Items.BUCKET))
            }
            if (spawnReason != MobSpawnType.REINFORCEMENT && y > level.seaLevel && level.random.nextFloat() < 0.08f) balloonsNextTick = true
        }
        return data
    }
}
// endregion

// region Digger Zombie
enum class DiggerVariant(val suffix: String) : StringRepresentable {
    DIGGER(""), EXPLORER("explorer");
    override fun getSerializedName(): String = suffix
    companion object {
        fun byName(name: String) = entries.firstOrNull { it.suffix == name } ?: DIGGER
        fun byId(id: Int) = entries.getOrElse(id) { DIGGER }
    }
}

/** Tunnels towards its target and pops up close to it. It never breaks blocks (upstream's mining goal is unused there too). */
class DiggerZombie(type: EntityType<out DiggerZombie>, level: Level) : PazZombie(type, level) {
    override fun canReplaceCurrentItem(new: net.minecraft.world.item.ItemStack, current: net.minecraft.world.item.ItemStack): Boolean =
        joshxviii.plantz.entity.preferredWeapon(PREFERRED_WEAPONS, new, current) ?: super.canReplaceCurrentItem(new, current)
    companion object {
        val PREFERRED_WEAPONS: net.minecraft.tags.TagKey<net.minecraft.world.item.Item> = net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.ITEM, joshxviii.plantz.pazResource("digger_preferred_weapons"))
        val TUNNEL_COOLDOWN_ID: EntityDataAccessor<Int> = SynchedEntityData.defineId(DiggerZombie::class.java, EntityDataSerializers.INT)
        val TUNNEL_TIME_ID: EntityDataAccessor<Int> = SynchedEntityData.defineId(DiggerZombie::class.java, EntityDataSerializers.INT)
        val DATA_VARIANT_ID: EntityDataAccessor<Int> = SynchedEntityData.defineId(DiggerZombie::class.java, EntityDataSerializers.INT)
        const val TUNNELING_DURATION = 82
        const val TUNNELING_COOLDOWN = 300
    }
    /** actionAnimation = upstream mineBlockAnimation (pickaxe swing) */
    val tunnelAnimation = AnimationState()
    private var swingTime = 0
    private var tunnelExitPos: BlockPos? = null

    var variant: DiggerVariant
        get() = DiggerVariant.byId(entityData.get(DATA_VARIANT_ID))
        set(value) = entityData.set(DATA_VARIANT_ID, value.ordinal)
    var tunnelTime: Int
        get() = entityData.get(TUNNEL_TIME_ID)
        set(value) = entityData.set(TUNNEL_TIME_ID, value)
    var tunnelCooldown: Int
        get() = entityData.get(TUNNEL_COOLDOWN_ID)
        set(value) = entityData.set(TUNNEL_COOLDOWN_ID, value)

    override fun defineSynchedData() {
        super.defineSynchedData()
        entityData.define(TUNNEL_TIME_ID, 0)
        entityData.define(TUNNEL_COOLDOWN_ID, 0)
        entityData.define(DATA_VARIANT_ID, DiggerVariant.DIGGER.ordinal)
    }
    override fun addAdditionalSaveData(tag: CompoundTag) {
        super.addAdditionalSaveData(tag)
        tag.putInt("tunnelCooldown", tunnelCooldown)
        tag.putString("variant", variant.serializedName)
    }
    override fun readAdditionalSaveData(tag: CompoundTag) {
        super.readAdditionalSaveData(tag)
        tunnelCooldown = if (tag.contains("tunnelCooldown")) tag.getInt("tunnelCooldown") else TUNNELING_COOLDOWN
        variant = DiggerVariant.byName(tag.getString("variant"))
    }
    override fun registerGoals() { super.registerGoals(); goalSelector.addGoal(1, TunnelNearTargetGoal(this)) }

    override fun getAmbientSound(): SoundEvent = PazSounds.get("entity.digger_zombie.ambient")
    override fun getHurtSound(source: DamageSource): SoundEvent = PazSounds.get("entity.digger_zombie.hurt")
    override fun getDeathSound(): SoundEvent = PazSounds.get("entity.digger_zombie.death")
    override fun getTypeName(): Component =
        if (variant != DiggerVariant.DIGGER) Component.translatable("entity.plantz.digger_zombie.variant.${variant.suffix}") else super.getTypeName()
    override fun isImmobile(): Boolean = super.isImmobile() || tunnelTime > 0

    override fun tick() {
        super.tick()
        if (swingTime > 0 || swinging) {
            actionAnimation.startIfStopped(tickCount)
            if (swingTime++ > 20) { actionAnimation.stop(); swingTime = 0 }
        }
        val server = level() as? ServerLevel
        if (server != null && tunnelCooldown > 0) tunnelCooldown--
        if (tunnelTime <= 0) { tunnelAnimation.stop(); return }
        tunnelAnimation.startIfStopped(tickCount)
        if (tickCount % 6 == 0) playSound(SoundEvents.ROOTED_DIRT_HIT, 0.7f, 0.2f)
        if (tickCount % 3 == 0) server?.sendParticles(BlockParticleOption(ParticleTypes.BLOCK, server.getBlockState(blockPosition().below())),
            x, y + 0.05, z, 8, 0.25, 0.0, 0.25, 0.4)
        if (tunnelTime == TUNNELING_DURATION / 2) {
            tunnelAnimation.start(tickCount) // same clock, now playing the "up" half
            if (server != null) tunnelExitPos?.let {
                teleportTo(it.x + 0.5, it.y.toDouble(), it.z + 0.5)
                tunnelCooldown = TUNNELING_COOLDOWN + random.nextInt(20, 100)
            }
        }
        if (server != null && ++tunnelTime >= TUNNELING_DURATION) { tunnelExitPos = null; tunnelTime = 0 }
    }

    override fun isLeftHanded(): Boolean = false
    override fun wantsToPickUp(stack: ItemStack): Boolean = stack.item !is ArmorItem && super.wantsToPickUp(stack)

    override fun finalizeSpawn(level: ServerLevelAccessor, difficulty: DifficultyInstance, spawnReason: MobSpawnType,
                               groupData: SpawnGroupData?, tag: CompoundTag?): SpawnGroupData? {
        val data = super.finalizeSpawn(level, difficulty, spawnReason, groupData, tag)
        tunnelCooldown = TUNNELING_COOLDOWN + random.nextInt(20, 100)
        variant = if (level.getBiome(blockPosition()).`is`(Tags.Biomes.IS_DESERT)) DiggerVariant.EXPLORER else DiggerVariant.DIGGER
        setCanBreakDoors(true)
        setItemSlot(EquipmentSlot.MAINHAND, ItemStack(Items.IRON_PICKAXE))
        setDropChance(EquipmentSlot.MAINHAND, 0.0f)
        return data
    }

    private class TunnelNearTargetGoal(val digger: DiggerZombie) : Goal() {
        private var exitPos: BlockPos? = null
        override fun canUse(): Boolean {
            if (digger.tunnelTime > 0 || digger.tunnelCooldown > 0 || digger.isInWater) return false
            val target = digger.target?.takeIf { it.isAlive }?.blockPosition()
                ?: joshxviii.plantz.raid.ZombieRaids.raidCenterNear(digger.level() as? ServerLevel ?: return false, digger.blockPosition()) ?: return false
            val dist = target.distSqr(digger.blockPosition())
            if (dist <= 16.0 * 16.0 || dist >= 40.0 * 40.0) return false
            exitPos = findExit(target) ?: return false
            return true
        }
        override fun canContinueToUse(): Boolean = digger.tunnelTime > 0
        override fun start() {
            digger.tunnelExitPos = exitPos
            digger.tunnelTime = 1
            digger.navigation.stop()
        }
        override fun requiresUpdateEveryTick(): Boolean = true

        private fun findExit(target: BlockPos): BlockPos? {
            val from = digger.blockPosition()
            val random = digger.random
            repeat(10) {
                val t = 0.78 + random.nextDouble() * 0.15
                val feet = BlockPos.containing(
                    from.x + (target.x - from.x) * t + random.nextInt(5) - 2,
                    from.y + (target.y - from.y) * t + random.nextInt(3) - 1,
                    from.z + (target.z - from.z) * t + random.nextInt(5) - 2)
                if (valid(feet)) return feet
                if (valid(feet.below())) return feet.below()
            }
            return null
        }
        private fun valid(feet: BlockPos): Boolean {
            val level = digger.level()
            return level.isLoaded(feet) && level.getBlockState(feet.below()).isFaceSturdy(level, feet.below(), Direction.UP) &&
                level.getBlockState(feet).getCollisionShape(level, feet).isEmpty &&
                level.getBlockState(feet.above()).getCollisionShape(level, feet.above()).isEmpty
        }
    }
}
// endregion

// region Grave Digger
class GraveDigger(type: EntityType<out GraveDigger>, level: Level) : PazZombie(type, level) {
    companion object {
        val DIG_TIME_ID: EntityDataAccessor<Int> = SynchedEntityData.defineId(GraveDigger::class.java, EntityDataSerializers.INT)
        const val DIG_TIME = 80
    }
    var digTime: Int
        get() = entityData.get(DIG_TIME_ID)
        set(value) = entityData.set(DIG_TIME_ID, value)
    var dugGraves = 0
    var maxGraves = 0
    private var retreatDelay = -1

    override fun defineSynchedData() { super.defineSynchedData(); entityData.define(DIG_TIME_ID, 0) }
    override fun addAdditionalSaveData(tag: CompoundTag) { super.addAdditionalSaveData(tag); tag.putInt("max_graves", maxGraves); tag.putInt("dug_graves", dugGraves) }
    override fun readAdditionalSaveData(tag: CompoundTag) { super.readAdditionalSaveData(tag); maxGraves = tag.getInt("max_graves"); dugGraves = tag.getInt("dug_graves") }
    override val holdsStill: Boolean get() = digTime > 0
    override fun registerGoals() { super.registerGoals(); goalSelector.addGoal(2, DigGraveGoal(this)) }

    override fun tick() {
        super.tick()
        val server = level() as? ServerLevel
        // out of graves: goes back underground (only counts once it has actually been given graves to dig)
        if (server != null && maxGraves > 0 && dugGraves >= maxGraves && digTime <= 0) {
            if (retreatDelay++ > 60) state = ZombieState.RETREATING
            return
        }
        if (digTime > 0) {
            val at = calculateUpVector(90f, yRot).add(position())
            if (digTime < DIG_TIME * .9 && digTime >= 26) server?.sendParticles(
                BlockParticleOption(ParticleTypes.BLOCK, server.getBlockState(BlockPos.containing(at).below())), at.x, at.y + 0.25, at.z, 1, 0.2, 0.2, 0.2, 0.01)
            if (digTime % 28 == 0 || digTime % 42 == 0) playSound(SoundEvents.ROOTED_DIRT_BREAK, 1.0f, 0.9f)
            actionAnimation.startIfStopped(tickCount)
            if (server != null && ++digTime > DIG_TIME) digTime = 0
        } else actionAnimation.stop()
    }

    override fun isLeftHanded(): Boolean = false
    override fun finalizeSpawn(level: ServerLevelAccessor, difficulty: DifficultyInstance, spawnReason: MobSpawnType,
                               groupData: SpawnGroupData?, tag: CompoundTag?): SpawnGroupData? {
        val data = super.finalizeSpawn(level, difficulty, spawnReason, groupData, tag)
        setCanBreakDoors(true)
        setItemSlot(EquipmentSlot.MAINHAND, ItemStack(Items.STONE_SHOVEL))
        setDropChance(EquipmentSlot.MAINHAND, 0.0f)
        maxGraves = random.nextIntBetweenInclusive(2, 5)
        return data
    }

    private class DigGraveGoal(val digger: GraveDigger) : Goal() {
        var delay = 2 * digger.random.nextInt(40, 100)
        override fun canUse(): Boolean {
            val level = digger.level() as? ServerLevel ?: return false
            level.getNearestPlayer(digger, 14.0) ?: return false
            if (!level.gameRules.getBoolean(GameRules.RULE_MOBGRIEFING)) return false
            if (!digger.mainHandItem.`is`(ItemTags.SHOVELS) || digger.dugGraves >= digger.maxGraves) return false
            if (digger.digTime > 0) return true
            val t = digger.target ?: return false
            return digger.distanceToSqr(t) < 196 && !digger.isDeadOrDying && t.isAlive
        }
        override fun requiresUpdateEveryTick(): Boolean = true // counts every tick (upstream every other), so its delays are doubled
        override fun tick() {
            if (--delay == 0) digger.digTime = 1
            if (delay < -64) digGrave()
        }
        private fun digGrave() {
            digger.dugGraves++
            delay = 2 * (260 + digger.random.nextInt(160))
            val level = digger.level() as ServerLevel
            val dir = digger.target?.position()?.subtract(digger.position()) ?: digger.lookAngle
            val angle = dir.toAngle()
            val rad = angle * Mth.DEG_TO_RAD
            val xd = Mth.cos(rad).toDouble(); val zd = Mth.sin(rad).toDouble()
            val state: BlockState = PazItems.GRAVESTONE.get().defaultBlockState().setValue(GravestoneBlock.FACING, Direction.fromYRot(angle - 90.0))
            val grave = newFallingBlock(level, Vec3.atBottomCenterOf(BlockPos.containing(digger.x + xd, digger.y, digger.z + zd)), state) ?: return
            grave.setHurtsEntities(2.5f, 10)
            grave.dropItem = true
            grave.applyImpulse(xd, 2.25, zd, 0.25f, 0.1f)
            level.addFreshEntity(grave)
            digger.playSound(SoundEvents.MUDDY_MANGROVE_ROOTS_BREAK, 1.4f, 0.9f)
            grave.playSound(SoundEvents.TUFF_BREAK, 1.4f, 0.8f)
        }
    }
}
// endregion

// region Soldier Zombie
class SoldierZombie(type: EntityType<out SoldierZombie>, level: Level) : PazZombie(type, level) {
    companion object { private val DYES = listOf(DyeColor.GREEN, DyeColor.PURPLE, DyeColor.ORANGE, DyeColor.BLUE) }
    init { xpReward = 10 }
    var dyeColor: DyeColor = DyeColor.WHITE

    override fun addAdditionalSaveData(tag: CompoundTag) { super.addAdditionalSaveData(tag); tag.putString("dyeColor", dyeColor.serializedName) }
    override fun readAdditionalSaveData(tag: CompoundTag) { super.readAdditionalSaveData(tag); dyeColor = DyeColor.byName(tag.getString("dyeColor"), DyeColor.WHITE)!! }

    override fun registerGoals() {
        super.registerGoals()
        goalSelector.addGoal(3, NavigateToTargetGoal(this, keepAwayDistance = 7.0, alwaysFaceTarget = true))
        goalSelector.addGoal(4, ProjectileAttackGoal(usingEntity = this,
            projectileFactory = { PaintBall(level(), this, color = dyeColor, damage = 1f) },
            velocity = 1.1, actionDelay = 40, soundEvent = { PazSounds.get("item.dye_blaster") }))
    }
    override fun addBehaviourGoals() = addBehaviourGoalsNoMelee()

    override fun finalizeSpawn(level: ServerLevelAccessor, difficulty: DifficultyInstance, spawnReason: MobSpawnType,
                               groupData: SpawnGroupData?, tag: CompoundTag?): SpawnGroupData? {
        val data = super.finalizeSpawn(level, difficulty, spawnReason, groupData, tag)
        dyeColor = DYES.random()
        setItemSlot(EquipmentSlot.MAINHAND, ItemStack(PazItems.DYE_BLASTER.get()).also { DyeBlasterItem.setColor(it, dyeColor) })
        setDropChance(EquipmentSlot.MAINHAND, 0.0f)
        if (spawnReason != MobSpawnType.CONVERSION) setCanBreakDoors(true)
        return data
    }
}
// endregion

// region Zombat
/** Upstream Zombat; the "Baron bat" form (part of Baron von Bats) comes with that boss. */
class Zombat(type: EntityType<out Zombat>, level: Level) : PazZombie(type, level) {
    companion object { val BARON_BAT_ID: EntityDataAccessor<Boolean> = SynchedEntityData.defineId(Zombat::class.java, EntityDataSerializers.BOOLEAN) }
    /** Baron von Bats turned into a swarm: his bats carry his id, and the one with the hat passes its damage on to him. */
    var isBaronBat: Boolean
        get() = entityData.get(BARON_BAT_ID)
        set(value) = entityData.set(BARON_BAT_ID, value)
    var baronId: java.util.UUID? = null
    private fun baron() = baronId?.let { (level() as? ServerLevel)?.getEntity(it) as? BaronVonBats }
    override fun defineSynchedData() { super.defineSynchedData(); entityData.define(BARON_BAT_ID, false) }
    override fun addAdditionalSaveData(tag: CompoundTag) {
        super.addAdditionalSaveData(tag)
        baronId?.let { tag.putUUID("baron_id", it) }
        tag.putBoolean("baron_bat", isBaronBat)
    }
    override fun readAdditionalSaveData(tag: CompoundTag) {
        super.readAdditionalSaveData(tag)
        baronId = if (tag.hasUUID("baron_id")) tag.getUUID("baron_id") else null
        isBaronBat = tag.getBoolean("baron_bat")
    }
    override fun getTypeName(): Component = if (isBaronBat) PazEntities.BARON_VON_BATS.get().description else super.getTypeName()
    override fun updateControlFlags() = updateRiddenControlFlags()
    override fun hurt(source: DamageSource, amount: Float): Boolean {
        val baron = (if (isBaronBat) baron() else null) ?: return super.hurt(source, amount)
        val baronWasHurt = baron.hurtAsBaronBat(source, amount)
        return super.hurt(source, 0f) || baronWasHurt
    }
    override fun heal(amount: Float) { super.heal(amount); baron()?.heal(amount) }
    override fun handleAttributes(difficulty: Float) {}
    override fun doHurtTarget(target: Entity): Boolean {
        val hurt = super.doHurtTarget(target)
        if (hurt) heal(maxHealth * 0.1f)
        return hurt
    }
    override fun canEquipBalloons(): Boolean = false
    override fun canEquipDuckyInWater(): Boolean = false
    override fun canPickUpLoot(): Boolean = false
    override fun canBreakDoors(): Boolean = false
    override fun canHoldItem(stack: ItemStack): Boolean = false
    override fun playStepSound(pos: BlockPos, state: BlockState) {}
    override fun getVoicePitch(): Float = 1.9f
    override fun getSoundVolume(): Float = 0.7f
    override fun checkFallDamage(y: Double, onGround: Boolean, state: BlockState, pos: BlockPos) {}
    override fun getAmbientSound(): SoundEvent = PazSounds.get("entity.browncoat.ambient")
    override fun finalizeSpawn(level: ServerLevelAccessor, difficulty: DifficultyInstance, spawnReason: MobSpawnType,
                               groupData: SpawnGroupData?, tag: CompoundTag?): SpawnGroupData? {
        val data = super.finalizeSpawn(level, difficulty, spawnReason, groupData, tag)
        isFlying = true
        return data
    }
}
// endregion

// region Pirate Captain + ghost
class PirateCaptain(type: EntityType<out PirateCaptain>, level: Level) : PazZombie(type, level) {
    companion object {
        private const val FIREWORK_COOLDOWN = 180
        private class Boom(val shape: Int, val colors: IntArray, val fade: IntArray, val trail: Boolean, val twinkle: Boolean)
        private const val SMALL = 0; private const val LARGE = 1; private const val STAR = 2; private const val BURST = 4
        private val ROCKETS = listOf(
            listOf(Boom(LARGE, intArrayOf(0xFF8C00), intArrayOf(0xB22222), true, false), Boom(SMALL, intArrayOf(0xFFFFFF), intArrayOf(0xEEEEEE), false, false),
                Boom(LARGE, intArrayOf(0xFF8E00), intArrayOf(0xB22222), false, false), Boom(SMALL, intArrayOf(0xFF5F17), intArrayOf(0xB22222), true, false)),
            listOf(Boom(SMALL, intArrayOf(0xff9adb), intArrayOf(0xFFFFFF), false, false), Boom(STAR, intArrayOf(0xff00d5, 0xff9adb), intArrayOf(0xa68ab3, 0xab055a), true, false),
                Boom(SMALL, intArrayOf(0xff9adb), intArrayOf(0xFFFFFF), false, false), Boom(STAR, intArrayOf(0xb228ff), intArrayOf(0xff9adb), false, false)),
            listOf(Boom(BURST, intArrayOf(0x1cff68), intArrayOf(0xd8ff7e), false, false), Boom(BURST, intArrayOf(0xd8ff7e), intArrayOf(0xFFFFFF), true, false),
                Boom(BURST, intArrayOf(0x1cff68), intArrayOf(0xd8ff7e), false, true), Boom(BURST, intArrayOf(0xd8ff7e), intArrayOf(0xFFFFFF), true, true)),
        )
        fun firework(): ItemStack = ItemStack(Items.FIREWORK_ROCKET).also { stack ->
            val fw = stack.getOrCreateTagElement(FireworkRocketItem.TAG_FIREWORKS)
            fw.putByte(FireworkRocketItem.TAG_FLIGHT, 3)
            fw.put(FireworkRocketItem.TAG_EXPLOSIONS, ListTag().also { list ->
                ROCKETS.random().forEach { b -> list.add(CompoundTag().apply {
                    putByte("Type", b.shape.toByte()); putIntArray("Colors", b.colors); putIntArray("FadeColors", b.fade)
                    putBoolean("Trail", b.trail); putBoolean("Flicker", b.twinkle)
                }) }
            })
        }
    }
    init { xpReward = 0 }
    private var shootTime = 0

    override fun getAmbientSound(): SoundEvent = PazSounds.get("entity.pirate_captain.ambient")
    override fun getHurtSound(source: DamageSource): SoundEvent = PazSounds.get("entity.pirate_captain.hurt")
    override fun getDeathSound(): SoundEvent = PazSounds.get("entity.pirate_captain.death")

    override fun registerGoals() {
        super.registerGoals()
        goalSelector.addGoal(2, ProjectileAttackGoal(usingEntity = this, leadShots = false,
            projectileFactory = { FireworkRocketEntity(level(), firework(), this, x, y + eyeHeight, z, true) },
            velocity = 0.6, actionDelay = 60, soundEvent = { SoundEvents.CROSSBOW_SHOOT },
            usePredicate = { shootTime <= 0 },
            actionStartEffect = {
                shootTime = random.nextIntBetweenInclusive(1, 40)
                startUsingItem(ProjectileUtil.getWeaponHoldingHand(this) { it is CrossbowItem })
            },
            actionEndEffect = { if (mainHandItem.item is CrossbowItem) { CrossbowItem.setCharged(mainHandItem, false); stopUsingItem() } }))
        goalSelector.addGoal(3, NavigateToTargetGoal(this, keepAwayDistance = 6.0, alwaysFaceTarget = true))
    }
    override fun addBehaviourGoals() = addBehaviourGoalsNoMelee()
    override fun getProjectile(weapon: ItemStack): ItemStack = firework()
    override fun handleAttributes(difficulty: Float) {}
    override fun isLeftHanded(): Boolean = false
    override fun tick() {
        super.tick()
        if (shootTime > 0 && shootTime++ > FIREWORK_COOLDOWN) shootTime = 0
    }

    override fun die(source: DamageSource) {
        super.die(source)
        val level = level() as? ServerLevel ?: return
        if (!source.`is`(DamageTypeTags.BYPASSES_INVULNERABILITY)) convertTo(PazEntities.PIRATE_CAPTAIN_GHOST.get(), true)?.let {
            it.playSound(SoundEvents.ZOMBIE_VILLAGER_CONVERTED)
            it.finalizeSpawn(level, level.getCurrentDifficultyAt(blockPosition()), MobSpawnType.CONVERSION, joshxviii.plantz.raid.PazZombieGroupData(isFromRaid), null)
        }
    }

    override fun finalizeSpawn(level: ServerLevelAccessor, difficulty: DifficultyInstance, spawnReason: MobSpawnType,
                               groupData: SpawnGroupData?, tag: CompoundTag?): SpawnGroupData? {
        val data = super.finalizeSpawn(level, difficulty, spawnReason, groupData, tag)
        setItemSlot(EquipmentSlot.MAINHAND, ItemStack(Items.CROSSBOW))
        setDropChance(EquipmentSlot.MAINHAND, 0.0f)
        enchantSpawnedWeapon(random, difficulty.specialMultiplier)
        return data
    }
}

class PirateCaptainGhost(type: EntityType<out PirateCaptainGhost>, level: Level) : PazZombie(type, level) {
    init { xpReward = 90 }
    override fun getAmbientSound(): SoundEvent = PazSounds.get("entity.pirate_captain_ghost.ambient")
    override fun getHurtSound(source: DamageSource): SoundEvent = PazSounds.get("entity.pirate_captain_ghost.hurt")
    override fun playStepSound(pos: BlockPos, state: BlockState) {}
    override fun handleAttributes(difficulty: Float) {}
    override fun canEquipDuckyInWater(): Boolean = false
    override fun canEquipBalloons(): Boolean = false
    override fun canPickUpLoot(): Boolean = false
    override fun isLeftHanded(): Boolean = false
    override fun keepsNoGravity(): Boolean = true
    override fun hasLineOfSight(target: Entity): Boolean = true
    override fun checkFallDamage(y: Double, onGround: Boolean, state: BlockState, pos: BlockPos) {}
    override fun tick() {
        noPhysics = true // drifts through walls, like a vex
        super.tick()
        noPhysics = false
        if (isFlying) flyingNavigation.passThroughBlocks = true
    }
    override fun finalizeSpawn(level: ServerLevelAccessor, difficulty: DifficultyInstance, spawnReason: MobSpawnType,
                               groupData: SpawnGroupData?, tag: CompoundTag?): SpawnGroupData? {
        val data = super.finalizeSpawn(level, difficulty, spawnReason, groupData, tag)
        setItemSlot(EquipmentSlot.MAINHAND, ItemStack(Items.IRON_SWORD))
        setDropChance(EquipmentSlot.MAINHAND, 0.0f)
        isFlying = true
        return data
    }
}
// endregion
