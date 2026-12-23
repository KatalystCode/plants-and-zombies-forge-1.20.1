package joshxviii.plantz.entity.gnome

import joshxviii.plantz.PazSounds
import joshxviii.plantz.ai.goal.ProjectileAttackGoal
import joshxviii.plantz.entity.plant.Plant
import joshxviii.plantz.isHypnotized
import joshxviii.plantz.pazResource
import net.minecraft.core.BlockPos
import net.minecraft.core.registries.Registries
import net.minecraft.nbt.CompoundTag
import net.minecraft.network.syncher.EntityDataAccessor
import net.minecraft.network.syncher.EntityDataSerializers
import net.minecraft.network.syncher.SynchedEntityData
import net.minecraft.resources.ResourceLocation
import net.minecraft.sounds.SoundEvent
import net.minecraft.sounds.SoundEvents
import net.minecraft.tags.TagKey
import net.minecraft.util.Mth
import net.minecraft.util.RandomSource
import net.minecraft.world.Difficulty
import net.minecraft.world.DifficultyInstance
import net.minecraft.world.damagesource.DamageSource
import net.minecraft.world.entity.*
import net.minecraft.world.entity.ai.control.JumpControl
import net.minecraft.world.entity.ai.control.MoveControl
import net.minecraft.world.entity.ai.goal.*
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal
import net.minecraft.world.entity.ai.targeting.TargetingConditions
import net.minecraft.world.entity.monster.Monster
import net.minecraft.world.entity.monster.Zombie
import net.minecraft.world.entity.player.Player
import net.minecraft.world.entity.projectile.AbstractArrow
import net.minecraft.world.entity.projectile.ProjectileUtil
import net.minecraft.world.item.BowItem
import net.minecraft.world.item.Item
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items
import net.minecraft.world.level.Level
import net.minecraft.world.level.ServerLevelAccessor
import net.minecraft.world.level.block.state.BlockState
import net.minecraft.world.phys.Vec3
import net.minecraftforge.registries.ForgeRegistries

/** upstream entity/gnome/GnomeVariant.kt; the golden one is never picked at random */
enum class GnomeVariant {
    BLUE, RED, GREEN, YELLOW, GOLDEN;
    val id: String get() = name.lowercase()
    val texture: ResourceLocation get() = pazResource("textures/entity/gnome/$id.png")
    companion object { fun byName(s: String): GnomeVariant? = entries.firstOrNull { it.id == s } }
}

/** Port of upstream entity/gnome/Gnome.kt: hops about like a rabbit, rides small animals, fights plants, zombies and players. Spawn egg only (experimental), as upstream. */
class Gnome(type: EntityType<out Gnome>, level: Level) : Monster(type, level) {
    companion object {
        private val DATA_VARIANT: EntityDataAccessor<Int> = SynchedEntityData.defineId(Gnome::class.java, EntityDataSerializers.INT)
        private val DATA_VOICE: EntityDataAccessor<Int> = SynchedEntityData.defineId(Gnome::class.java, EntityDataSerializers.INT)
        val RIDEABLE: TagKey<EntityType<*>> = TagKey.create(Registries.ENTITY_TYPE, pazResource("gnome_rideable"))
        val PREFERRED_WEAPONS: TagKey<Item> = TagKey.create(Registries.ITEM, pazResource("gnome_preferred_weapons"))
        /** a newer Minecraft item if a backport mod brings it, else the 1.20.1 stand-in */
        private fun newer(id: String, standIn: Item): ItemStack = ItemStack(ForgeRegistries.ITEMS.getValue(ResourceLocation(id)).takeIf { it != null && it != Items.AIR } ?: standIn)
    }
    private var jumpTicks = 0
    private var jumpDuration = 0
    private var wasOnGround = false
    private var jumpDelayTicks = 0
    private val bowGoal = ProjectileAttackGoal(this, projectileFactory = { arrow() }, velocity = 1.4, actionDelay = 40)
    private val meleeGoal = MeleeAttackGoal(this, 1.2, false)

    var variant: GnomeVariant
        get() = GnomeVariant.entries.getOrElse(entityData.get(DATA_VARIANT)) { GnomeVariant.BLUE }
        set(value) = entityData.set(DATA_VARIANT, value.ordinal)
    /** upstream GnomeSoundVariant: 1 or 2 */
    var voice: Int
        get() = entityData.get(DATA_VOICE)
        set(value) = entityData.set(DATA_VOICE, value.coerceIn(1, 2))

    init {
        jumpControl = GnomeJumpControl(this)
        moveControl = GnomeMoveControl(this)
        setSpeedModifier(0.0)
    }

    private fun arrow(): AbstractArrow {
        val bow = getItemInHand(ProjectileUtil.getWeaponHoldingHand(this) { it is BowItem })
        return ProjectileUtil.getMobArrow(this, getProjectile(bow), 1.0f)
    }

    override fun registerGoals() { // 26.x also has a spear goal; 1.20.1 has no spears
        goalSelector.addGoal(2, RandomLookAroundGoal(this))
        goalSelector.addGoal(2, LookAtPlayerGoal(this, Player::class.java, 8.0f))
        goalSelector.addGoal(3, WaterAvoidingRandomStrollGoal(this, 0.6))
        goalSelector.addGoal(4, FindAndRideAnimalGoal(this))
        targetSelector.addGoal(1, HurtByTargetGoal(this).setAlertOthers())
        targetSelector.addGoal(2, NearestAttackableTargetGoal(this, LivingEntity::class.java, true) { target -> target is Plant || target is Zombie || target is Player })
    }
    private fun reassessWeaponGoal() {
        if (level().isClientSide) return
        goalSelector.removeGoal(meleeGoal)
        goalSelector.removeGoal(bowGoal)
        goalSelector.addGoal(1, if (getItemInHand(ProjectileUtil.getWeaponHoldingHand(this) { it is BowItem }).item is BowItem) bowGoal else meleeGoal)
    }
    override fun setItemSlot(slot: EquipmentSlot, stack: ItemStack) {
        super.setItemSlot(slot, stack)
        if (slot.type == EquipmentSlot.Type.HAND) reassessWeaponGoal()
    }

    override fun defineSynchedData() {
        super.defineSynchedData()
        entityData.define(DATA_VARIANT, 0)
        entityData.define(DATA_VOICE, 1)
    }
    override fun addAdditionalSaveData(tag: CompoundTag) {
        super.addAdditionalSaveData(tag)
        tag.putString("color_variant", variant.id)
        tag.putString("sound_variant", "voice_$voice")
    }
    override fun readAdditionalSaveData(tag: CompoundTag) {
        super.readAdditionalSaveData(tag)
        GnomeVariant.byName(tag.getString("color_variant"))?.let { variant = it }
        tag.getString("sound_variant").removePrefix("voice_").toIntOrNull()?.let { voice = it }
        reassessWeaponGoal()
    }
    override fun finalizeSpawn(level: ServerLevelAccessor, difficulty: DifficultyInstance, reason: MobSpawnType, data: SpawnGroupData?, tag: CompoundTag?): SpawnGroupData? {
        setCanPickUpLoot(true)
        populateDefaultEquipmentSlots(random, difficulty)
        variant = GnomeVariant.entries.filter { it != GnomeVariant.GOLDEN }.random()
        voice = (1..2).random()
        reassessWeaponGoal()
        return data
    }

    override fun getAmbientSound(): SoundEvent = PazSounds.get("entity.gnome.voice_$voice.ambient")
    override fun getHurtSound(source: DamageSource): SoundEvent = PazSounds.get("entity.gnome.voice_$voice.hurt")
    override fun getDeathSound(): SoundEvent = PazSounds.get("entity.gnome.voice_$voice.death")
    override fun playStepSound(pos: BlockPos, state: BlockState) = playSound(SoundEvents.WOLF_STEP, 0.15f, 1.0f)
    override fun canReplaceCurrentItem(new: ItemStack, current: ItemStack): Boolean =
        joshxviii.plantz.entity.preferredWeapon(PREFERRED_WEAPONS, new, current) ?: super.canReplaceCurrentItem(new, current)
    override fun maxUpStep(): Float = 1.0f
    /** 26.x seats riders at the animal's full height, 1.20.1 at three quarters of it */
    override fun getMyRidingOffset(): Double = (vehicle?.let { if (it.type == EntityType.CHICKEN) 0.35 else it.bbHeight * 0.25 } ?: 0.0) - 0.15

    override fun populateDefaultEquipmentSlots(random: RandomSource, difficulty: DifficultyInstance) {
        var armorType = random.nextInt(2)
        if (random.nextFloat() < 0.1) armorType++
        for ((slot, piece) in listOf(EquipmentSlot.HEAD to "helmet", EquipmentSlot.CHEST to "chestplate", EquipmentSlot.LEGS to "leggings", EquipmentSlot.FEET to "boots")) {
            if (!getItemBySlot(slot).isEmpty) continue
            // 26.x: leather, copper, gold. Without copper armor (Vanilla Backport) gold takes its place.
            val gold = Mob.getEquipmentForSlot(slot, 1) ?: continue
            val equip = when (armorType) { 0 -> ItemStack(Mob.getEquipmentForSlot(slot, 0)!!); 1 -> newer("minecraft:copper_$piece", gold); else -> ItemStack(gold) }
            if (random.nextFloat() < 0.25f) setItemSlot(slot, equip)
        }
        if (random.nextFloat() < (if (level().difficulty == Difficulty.HARD) 0.5f else 0.33f)) setItemSlot(EquipmentSlot.MAINHAND, when (random.nextInt(5)) {
            0 -> newer("minecraft:copper_axe", Items.STONE_AXE)
            1 -> newer("minecraft:copper_spear", Items.STONE_SWORD)
            2 -> ItemStack(Items.BOW)
            else -> newer("minecraft:copper_pickaxe", Items.STONE_PICKAXE)
        })
    }

    // region hopping, as rabbits do
    public override fun customServerAiStep() {
        if (jumpDelayTicks > 0) jumpDelayTicks--
        if (onGround()) {
            if (!wasOnGround) {
                setJumping(false)
                jumpDelayTicks = if (moveControl.speedModifier < 2.2) 5 else 0
                (jumpControl as GnomeJumpControl).canJump = false
            }
            val jumps = jumpControl as GnomeJumpControl
            if (!jumps.wantJump()) {
                if (moveControl.hasWanted() && jumpDelayTicks == 0) {
                    val path = navigation.path
                    var pos = Vec3(moveControl.wantedX, moveControl.wantedY, moveControl.wantedZ)
                    if (path != null && !path.isDone) pos = path.getNextEntityPos(this)
                    yRot = (Mth.atan2(pos.z - z, pos.x - x) * 180.0f / Math.PI.toFloat()).toFloat() - 90.0f
                    startJumping()
                }
            } else if (!jumps.canJump) jumps.canJump = true
        }
        wasOnGround = onGround()
    }
    override fun aiStep() {
        super.aiStep()
        if (jumpTicks != jumpDuration) jumpTicks++
        else if (jumpDuration != 0) {
            jumpTicks = 0
            jumpDuration = 0
            setJumping(false)
        }
    }
    override fun getJumpPower(): Float {
        var power = 0.4f
        if (moveControl.speedModifier <= 0.6) power = 0.2f
        val path = navigation.path
        if (path != null && !path.isDone && path.getNextEntityPos(this).y > y + 1) power = 0.8f
        if (horizontalCollision || jumping && moveControl.wantedY > y + 1) power = 0.8f
        return power / 0.42f * 0.4f * blockJumpFactor + jumpBoostPower // 0.4: upstream's JUMP_STRENGTH attribute
    }
    override fun jumpFromGround() {
        super.jumpFromGround()
        if (moveControl.speedModifier > 0.0 && deltaMovement.horizontalDistanceSqr() < 0.01) moveRelative(0.1f, Vec3(0.0, 1.5, 1.0))
        if (!level().isClientSide) level().broadcastEntityEvent(this, 1.toByte())
    }
    fun setSpeedModifier(speed: Double) {
        navigation.setSpeedModifier(speed)
        moveControl.setWantedPosition(moveControl.wantedX, moveControl.wantedY, moveControl.wantedZ, speed)
    }
    override fun setJumping(jump: Boolean) {
        super.setJumping(jump)
        if (jump) playSound(PazSounds.get("entity.gnome.jump"), soundVolume, ((random.nextFloat() - random.nextFloat()) * 0.2f + 1.0f) * 0.8f)
    }
    fun startJumping() {
        setJumping(true)
        jumpDuration = 15
        jumpTicks = 0
    }
    private val isHopping: Boolean get() = jumping

    class GnomeJumpControl(private val gnome: Gnome) : JumpControl(gnome) {
        var canJump = false
        fun wantJump(): Boolean = jump
        override fun tick() {
            if (jump) { gnome.startJumping(); jump = false }
        }
    }
    private class GnomeMoveControl(private val gnome: Gnome) : MoveControl(gnome) {
        private var nextJumpSpeed = 0.0
        override fun tick() {
            if (gnome.onGround() && !gnome.isHopping && !(gnome.jumpControl as GnomeJumpControl).wantJump()) gnome.setSpeedModifier(0.0)
            else if (hasWanted() || operation == Operation.JUMPING) gnome.setSpeedModifier(nextJumpSpeed)
            super.tick()
        }
        override fun setWantedPosition(x: Double, y: Double, z: Double, speedModifier: Double) {
            val speed = if (gnome.isInWater) 1.5 else speedModifier
            super.setWantedPosition(x, y, z, speed)
            if (speed > 0.0) nextJumpSpeed = speed
        }
    }
    // endregion

    private class FindAndRideAnimalGoal(val gnome: Gnome, val searchDistance: Double = 8.0) : Goal() {
        private var animal: LivingEntity? = null
        private var pathTick = 0
        private val targeting = TargetingConditions.forCombat().range(searchDistance).selector { it.passengers.isEmpty() && !(it is AgeableMob && it.age < 0) }
        override fun canUse(): Boolean {
            if (gnome.isPassenger || gnome.isDeadOrDying) return false
            animal = gnome.level().getNearestEntity(gnome.level().getEntitiesOfClass(LivingEntity::class.java, gnome.boundingBox.inflate(searchDistance, 3.5, searchDistance)) { it.type.`is`(RIDEABLE) },
                targeting, gnome, gnome.x, gnome.y, gnome.z)
            return animal != null
        }
        override fun canContinueToUse(): Boolean = !gnome.isPassenger && animal?.let { it.isAlive && it.passengers.isEmpty() } == true
        override fun stop() { animal = null }
        override fun tick() {
            val a = animal ?: return
            if (--pathTick > 0) return
            pathTick = adjustedTickDelay(6)
            gnome.navigation.moveTo(a, 0.8)
            if (gnome.isWithinMeleeAttackRange(a) && gnome.sensing.hasLineOfSight(a)) gnome.startRiding(a)
        }
    }
}
