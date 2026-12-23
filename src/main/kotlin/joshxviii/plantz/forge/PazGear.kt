package joshxviii.plantz.forge

import joshxviii.plantz.PazSounds
import joshxviii.plantz.entity.projectile.PazProjectile
import joshxviii.plantz.item.PazItems
import joshxviii.plantz.pazResource
import net.minecraft.core.BlockPos
import net.minecraft.core.particles.BlockParticleOption
import net.minecraft.core.particles.ParticleTypes
import net.minecraft.core.registries.Registries
import net.minecraft.server.level.ServerLevel
import net.minecraft.sounds.SoundEvent
import net.minecraft.sounds.SoundEvents
import net.minecraft.sounds.SoundSource
import net.minecraft.tags.DamageTypeTags
import net.minecraft.tags.FluidTags
import net.minecraft.tags.TagKey
import net.minecraft.world.damagesource.DamageSource
import net.minecraft.world.damagesource.DamageType
import net.minecraft.world.entity.EquipmentSlot
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.entity.ai.attributes.Attribute
import net.minecraft.world.entity.ai.attributes.AttributeModifier
import net.minecraft.world.entity.ai.attributes.Attributes
import net.minecraft.world.entity.player.Player
import net.minecraft.world.entity.projectile.AbstractArrow
import net.minecraft.world.item.ItemStack
import net.minecraft.world.level.material.Fluids
import net.minecraft.world.phys.AABB
import net.minecraft.world.phys.Vec3
import net.minecraftforge.common.ForgeMod
import net.minecraftforge.event.ItemAttributeModifierEvent
import net.minecraftforge.event.entity.living.LivingEvent
import net.minecraftforge.event.entity.living.LivingHurtEvent
import java.util.UUID
import kotlin.math.acos
import kotlin.math.sqrt

/**
 * Behaviour of P&Z wearables and blocking items, ported from the 26.x components and mixins they use upstream:
 *  - ATTRIBUTE_MODIFIERS (PazItems / PazBlocks / bucketHeadItem)                -> [onAttributes]
 *  - PROTECTS_HEAD + LivingEntityProtectsHeadMixin (cone, bucket, football)       -> [blockWithHeadgear]
 *  - BLOCKS_ATTACKS + BLOCK_BREAK_CHANCE (newspaper, door shield)                 -> [blockWithHeldItem]
 *  - DuckTubeItem.floatOnWater (LivingEntityMixin.aiStep), roller skates, football helmet charge -> [onTick]
 *  - WORN_BODY_BLOCKER (coffin)                                                   -> [blockWithCoffin]
 * Rail grinding and the skates' missing friction: item/RailGrinding.kt + LivingEntityMixin.
 */
object PazGear {
    private val BYPASSES_HEAD_PROTECTION: TagKey<DamageType> = TagKey.create(Registries.DAMAGE_TYPE, pazResource("bypasses_head_protection"))
    private const val BELOW_EYE_LEVEL_TOLERANCE = 0.25

    // region attribute modifiers (fixed UUIDs, one per item+slot, so they stack with vanilla armour like 26.x ids do)
    private fun uuid(name: String) = UUID.nameUUIDFromBytes("plantz:$name".toByteArray())
    private class Mod(val attribute: () -> Attribute, val amount: Double, val op: AttributeModifier.Operation)
    private fun armor(v: Double) = Mod({ Attributes.ARMOR }, v, AttributeModifier.Operation.ADDITION)
    private fun toughness(v: Double) = Mod({ Attributes.ARMOR_TOUGHNESS }, v, AttributeModifier.Operation.ADDITION)
    private fun kbRes(v: Double) = Mod({ Attributes.KNOCKBACK_RESISTANCE }, v, AttributeModifier.Operation.MULTIPLY_TOTAL)

    private fun modsFor(stack: ItemStack, slot: EquipmentSlot): Pair<String, List<Mod>>? = when {
        slot == EquipmentSlot.HEAD && stack.`is`(PazItems.CONE.get()) -> "cone" to listOf(armor(8.0), toughness(4.0), kbRes(0.08))
        slot == EquipmentSlot.HEAD && stack.`is`(PazItems.BUCKET_WEARABLE) -> "bucket" to listOf(armor(15.0), toughness(8.0), kbRes(0.15))
        slot == EquipmentSlot.HEAD && stack.`is`(PazItems.PARTY_HAT.get()) -> "party_hat" to listOf(armor(1.0))
        (slot == EquipmentSlot.MAINHAND || slot == EquipmentSlot.OFFHAND) && stack.`is`(PazItems.BRAINZ_FLAG_ITEM.get()) ->
            "zombie_leader_flag" to listOf(Mod({ Attributes.SPAWN_REINFORCEMENTS_CHANCE }, 0.5, AttributeModifier.Operation.MULTIPLY_BASE), Mod({ Attributes.FOLLOW_RANGE }, 0.2, AttributeModifier.Operation.MULTIPLY_BASE))
        (slot == EquipmentSlot.MAINHAND || slot == EquipmentSlot.OFFHAND) && stack.`is`(PazItems.PLANTZ_FLAG_ITEM.get()) ->
            "plantz_flag" to listOf(Mod({ Attributes.MOVEMENT_SPEED }, 0.2, AttributeModifier.Operation.MULTIPLY_BASE), Mod({ Attributes.ATTACK_SPEED }, 0.2, AttributeModifier.Operation.MULTIPLY_BASE))
        slot == EquipmentSlot.HEAD && stack.`is`(PazItems.FOOTBALL_HELMET.get()) -> "football_helmet" to listOf(armor(2.0))
        (slot == EquipmentSlot.MAINHAND || slot == EquipmentSlot.OFFHAND) && stack.`is`(PazItems.DOOR_SHIELD.get()) ->
            "door_shield" to listOf(armor(2.0))
        // ducky tube (26.x WATER_MOVEMENT_EFFICIENCY +1.5): see EnchantmentHelperMixin
        slot == EquipmentSlot.FEET && stack.`is`(PazItems.ROLLER_SKATES.get()) ->
            "roller_skates" to listOf(Mod({ Attributes.MOVEMENT_SPEED }, 0.75, AttributeModifier.Operation.MULTIPLY_BASE))
        else -> null
    }

    fun onAttributes(event: ItemAttributeModifierEvent) {
        val (name, mods) = modsFor(event.itemStack, event.slotType) ?: return
        mods.forEachIndexed { i, m ->
            event.addModifier(m.attribute(), AttributeModifier(uuid("$name/${event.slotType.getName()}/$i"), "plantz:$name", m.amount, m.op))
        }
    }
    // endregion

    // region damage blocking
    private class HeadSpec(val breakChance: Float, val sound: () -> SoundEvent?)
    /** 26.x BLOCK_BREAK_CHANCE and WORN_BODY_BLOCKER tooltips */
    fun tooltip(stack: ItemStack): List<net.minecraft.network.chat.Component> = buildList {
        val chance = headSpec(stack)?.breakChance ?: heldSpec(stack)?.breakChance ?: 0f
        if (stack.`is`(PazItems.BUCKET_WEARABLE)) add(net.minecraft.network.chat.Component.translatable("component.plantz.protects_head").withStyle(net.minecraft.ChatFormatting.DARK_GRAY, net.minecraft.ChatFormatting.ITALIC))
        if (chance > 0f) add(net.minecraft.network.chat.Component.translatable("component.plantz.block_break_chance", java.text.DecimalFormat("0.#", java.text.DecimalFormatSymbols.getInstance(java.util.Locale.ROOT)).format(chance * 100f)).withStyle(net.minecraft.ChatFormatting.DARK_GRAY))
        if (stack.`is`(PazItems.COFFIN.get())) add(net.minecraft.network.chat.Component.translatable("component.plantz.worn_body_blocker").withStyle(net.minecraft.ChatFormatting.DARK_GRAY, net.minecraft.ChatFormatting.ITALIC))
    }
    private fun headSpec(stack: ItemStack): HeadSpec? = when {
        stack.`is`(PazItems.CONE.get()) -> HeadSpec(0.1f) { PazSounds.get("entity.projectile.hit_cone") }
        stack.`is`(PazItems.BUCKET_WEARABLE) -> HeadSpec(0.05f) { PazSounds.get("entity.projectile.hit_bucket") }
        stack.`is`(PazItems.FOOTBALL_HELMET.get()) -> HeadSpec(0f) { null }
        else -> null
    }

    private class HeldSpec(val factor: Float, val breakChance: Float, val blockSound: () -> SoundEvent, val breakSound: SoundEvent)
    private fun heldSpec(stack: ItemStack): HeldSpec? = when {
        stack.`is`(PazItems.NEWSPAPER.get()) -> HeldSpec(0.5f, 0.08f, { PazSounds.get("entity.projectile.hit_paper") }, SoundEvents.SHIELD_BREAK)
        stack.`is`(PazItems.DOOR_SHIELD.get()) -> HeldSpec(1.0f, 0f, { SoundEvents.SHIELD_BLOCK }, SoundEvents.SHIELD_BREAK)
        else -> null
    }

    /** upstream ZombieMixin.zombieAoeIgnore: a Gargantuar's smash doesn't hurt zombies */
    fun onAttack(event: net.minecraftforge.event.entity.living.LivingAttackEvent) {
        if (event.entity.level() is ServerLevel) {
            val source = event.source; val target = event.entity
            if (source.`is`(net.minecraft.world.damagesource.DamageTypes.LIGHTNING_BOLT))
                target.addEffect(net.minecraft.world.effect.MobEffectInstance(joshxviii.plantz.PazEffects.ELECTRIFIED.get(), 300, 1))
            // upstream LivingEntityMixin.ownerIgnorePlantAttacks
            val plant = source.entity as? joshxviii.plantz.entity.plant.Plant ?: source.directEntity as? joshxviii.plantz.entity.plant.Plant
            if ((source.`is`(joshxviii.plantz.effect.ElectrifyMobEffect.IS_ELECTRIC) && target.type.`is`(IMMUNE_TO_ELECTRICITY)) || plant?.hasSameOwner(target) == true) {
                event.isCanceled = true
                return
            }
        }
        if (event.entity is net.minecraft.world.entity.monster.Zombie && event.source.`is`(joshxviii.plantz.PazDamageTypes.ZOMBIE_SMASH) &&
            !event.entity.hasEffect(joshxviii.plantz.PazEffects.HYPNOTIZE.get())) event.isCanceled = true
        else if (blockWithCoffin(event.entity, event.source, event.amount)) event.isCanceled = true
    }

    /** 26.x WORN_BODY_BLOCKER: a worn coffin takes every hit a shield could take, from any side, until it breaks. A shield in the hand goes first. */
    private fun blockWithCoffin(user: LivingEntity, source: DamageSource, amount: Float): Boolean {
        val level = user.level() as? ServerLevel ?: return false
        val coffin = user.getItemBySlot(EquipmentSlot.CHEST)
        if (!coffin.`is`(PazItems.COFFIN.get()) || amount <= 0f || user.isDeadOrDying || user.isInvulnerableTo(source) || source.`is`(DamageTypeTags.BYPASSES_SHIELD)) return false
        if (user is Player && (user.abilities.invulnerable || user.isCreative)) return false
        if ((source.directEntity as? AbstractArrow)?.let { it.pierceLevel > 0 } == true || (source.directEntity as? PazProjectile)?.let { it.getPierceLevel() > 0 } == true) return false
        if (user.isDamageSourceBlocked(source)) return false
        val left = amount - blockWithHeldItem(level, user, source, amount)
        if (left > 0f) {
            level.playSound(null, user.x, user.y, user.z, SoundEvents.SHIELD_BLOCK, user.soundSource, 1f, 0.8f + user.random.nextFloat() * 0.4f)
            if (left >= 1f) hurtCoffin(level, user, coffin, left.toInt())
        }
        // the hit still counts as an attack: mobs turn on whoever dealt it
        val attacker = source.entity
        if (attacker is LivingEntity && !source.`is`(DamageTypeTags.NO_ANGER)) user.setLastHurtByMob(attacker)
        return true
    }

    fun onHurt(event: LivingHurtEvent) {
        val user = event.entity
        val level = user.level() as? ServerLevel ?: return
        var damage = event.amount
        if (damage <= 0f) return
        if (user is net.minecraft.world.entity.monster.Zombie && event.source.`is`(joshxviii.plantz.PazDamageTypes.PLANT_EXPLODE)) damage *= 3f // upstream ZombieMixin.updateDamage
        damage -= blockWithHeldItem(level, user, event.source, damage)
        if (damage > 0f) damage -= blockWithHeadgear(level, user, event.source, damage)
        event.amount = damage.coerceAtLeast(0f)
    }

    private val IMMUNE_TO_ELECTRICITY = TagKey.create(Registries.ENTITY_TYPE, pazResource("immune_to_electricity"))

    /** the hand holding a raised newspaper or door shield; mobs always hold theirs up */
    private fun blockingHand(user: LivingEntity): net.minecraft.world.InteractionHand? = when {
        user is Player -> if (user.isUsingItem && user.ticksUsingItem >= 5 && heldSpec(user.useItem) != null) user.usedItemHand else null
        heldSpec(user.offhandItem) != null -> net.minecraft.world.InteractionHand.OFF_HAND
        heldSpec(user.mainHandItem) != null -> net.minecraft.world.InteractionHand.MAIN_HAND
        else -> null
    }

    /** upstream EntityMixin.deflectProjectilesWhileBlocking: a raised newspaper or door throws projectiles back from the front, a coffin from all sides */
    fun deflects(target: net.minecraft.world.entity.Entity, projectile: net.minecraft.world.entity.projectile.Projectile): Boolean {
        val user = target as? LivingEntity ?: return false
        val to = Vec3(projectile.x - user.x, 0.0, projectile.z - user.z); val look = Vec3.directionFromRotation(0f, user.yHeadRot)
        val inFront = to.lengthSqr() < 1.0e-6 || to.normalize().dot(look) >= 0.0
        val hand = blockingHand(user)?.takeIf { inFront }
        val coffin = user.getItemBySlot(EquipmentSlot.CHEST).takeIf { it.`is`(PazItems.COFFIN.get()) }
        if (hand == null && coffin == null) return false
        (user.level() as? ServerLevel)?.let { level ->
            if (hand != null) {
                val stack = user.getItemInHand(hand); val spec = heldSpec(stack)!!
                level.playSound(null, user.x, user.y, user.z, spec.blockSound(), user.soundSource, 1f, 1f)
                hurtBlockingItem(level, user, stack, if (hand == net.minecraft.world.InteractionHand.MAIN_HAND) EquipmentSlot.MAINHAND else EquipmentSlot.OFFHAND, 1f, spec.breakChance, spec.breakSound)
            } else {
                level.playSound(null, user.x, user.y, user.z, SoundEvents.SHIELD_BLOCK, user.soundSource, 1f, 1f)
                hurtCoffin(level, user, coffin!!, 1)
            }
        }
        // 26.x ProjectileDeflection.REVERSE
        projectile.deltaMovement = projectile.deltaMovement.scale(-0.5)
        projectile.yRot += 170f + projectile.level().random.nextFloat() * 20f
        projectile.hasImpulse = true
        return true
    }
    private fun hurtCoffin(level: ServerLevel, user: LivingEntity, coffin: ItemStack, damage: Int) = coffin.hurtAndBreak(damage, user) {
        it.broadcastBreakEvent(EquipmentSlot.CHEST)
        level.playSound(null, it.x, it.y, it.z, SoundEvents.ZOMBIE_BREAK_WOODEN_DOOR, it.soundSource, 0.8f, 0.8f + it.random.nextFloat() * 0.4f)
    }
    /** arrows, tridents, snowballs...; P&Z's own projectiles ask [deflects] themselves */
    fun onProjectileImpact(event: net.minecraftforge.event.entity.ProjectileImpactEvent) {
        val hit = event.rayTraceResult as? net.minecraft.world.phys.EntityHitResult ?: return
        if (deflects(hit.entity, event.projectile)) event.setImpactResult(net.minecraftforge.event.entity.ProjectileImpactEvent.ImpactResult.SKIP_ENTITY)
    }

    /** 26.x BlocksAttacks (horizontal angle 90, factor 0.5 newspaper / 1.0 door, block delay 0.25 s for players). */
    private fun blockWithHeldItem(level: ServerLevel, user: LivingEntity, source: DamageSource, damage: Float): Float {
        if (source.`is`(DamageTypeTags.BYPASSES_SHIELD)) return 0f
        val hand = blockingHand(user) ?: return 0f
        val stack = user.getItemInHand(hand)
        val spec = heldSpec(stack) ?: return 0f
        val from = source.sourcePosition ?: return 0f
        val toSource = Vec3(from.x - user.x, 0.0, from.z - user.z)
        val look = user.getViewVector(1f).let { Vec3(it.x, 0.0, it.z) }
        if (toSource.lengthSqr() < 1.0e-6 || look.lengthSqr() < 1.0e-6) return 0f
        val angle = Math.toDegrees(acos((toSource.normalize().dot(look.normalize())).coerceIn(-1.0, 1.0)))
        if (angle > 90.0) return 0f
        val blocked = damage * spec.factor
        level.playSound(null, user.x, user.y, user.z, spec.blockSound(), user.soundSource, 1f, 0.8f + user.random.nextFloat() * 0.4f)
        hurtBlockingItem(level, user, stack, if (hand == net.minecraft.world.InteractionHand.MAIN_HAND) EquipmentSlot.MAINHAND else EquipmentSlot.OFFHAND,
            blocked, spec.breakChance, spec.breakSound)
        return blocked
    }

    /** LivingEntityProtectsHeadMixin: every hit wears the headgear; only hits from above eye level are blocked. */
    private fun blockWithHeadgear(level: ServerLevel, user: LivingEntity, source: DamageSource, damage: Float): Float {
        val direct = source.directEntity
        if (direct is AbstractArrow && direct.pierceLevel > 0) return 0f
        if (direct is PazProjectile && direct.getPierceLevel() > 0) return 0f
        val stack = user.getItemBySlot(EquipmentSlot.HEAD)
        val spec = headSpec(stack) ?: return 0f
        if (!(source.`is`(DamageTypeTags.DAMAGES_HELMET) || !source.`is`(BYPASSES_HEAD_PROTECTION))) return 0f
        hurtBlockingItem(level, user, stack, EquipmentSlot.HEAD, damage, spec.breakChance, SoundEvents.ITEM_BREAK)
        spec.sound()?.let { level.playSound(null, user.x, user.eyeY, user.z, it, user.soundSource, 1f, 0.9f + user.random.nextFloat() * 0.2f) }
        val pos = direct?.boundingBox?.center ?: source.sourcePosition ?: return 0f
        return if (pos.y >= user.eyeY - BELOW_EYE_LEVEL_TOLERANCE) damage else 0f
    }

    /** upstream BlockingItemBreakChance.handle */
    private fun hurtBlockingItem(level: ServerLevel, user: LivingEntity, stack: ItemStack, slot: EquipmentSlot, damage: Float,
                                 breakChance: Float, breakSound: SoundEvent) {
        if (stack.isEmpty || damage <= 0f) return
        if (stack.isDamageableItem && damage >= 1f) stack.hurtAndBreak(damage.toInt(), user) { it.broadcastBreakEvent(slot) }
        if (breakChance > 0f && user.random.nextFloat() < breakChance) {
            stack.shrink(1)
            if (!user.isSilent) level.playSound(null, user.x, user.y, user.z, breakSound, user.soundSource, 0.8f, 0.8f + user.random.nextFloat() * 0.4f)
        }
    }
    // endregion

    // region per-tick equipment behaviour (26.x ticks worn items through Item.inventoryTick for every living entity)
    private val SKATES_ID: UUID = uuid("roller_skates/skating")
    private val CHARGE_ID: UUID = uuid("football_helmet/charge")

    fun onTick(event: LivingEvent.LivingTickEvent) {
        val entity = event.entity
        floatOnWater(entity)
        val level = entity.level() as? ServerLevel ?: return
        rollerSkates(level, entity)
        footballCharge(level, entity)
    }

    /** upstream DuckTubeItem.floatOnWater */
    private fun floatOnWater(entity: LivingEntity) {
        val item = entity.getItemBySlot(EquipmentSlot.LEGS)
        if (!item.`is`(PazItems.DUCKY_TUBE.get())) return
        if (entity is Player && entity.abilities.flying) return
        val fluid = entity.level().getBlockState(BlockPos.containing(entity.position().add(0.0, entity.bbHeight * 0.45, 0.0))).fluidState.type
        if (fluid === Fluids.EMPTY) return
        val lava = fluid === Fluids.LAVA || fluid === Fluids.FLOWING_LAVA
        var up = if (lava) 0.1 else 0.015
        if (entity.isEyeInFluid(FluidTags.WATER)) up = 0.135
        if (entity.isEyeInFluid(FluidTags.LAVA)) up = 0.15
        if (entity.isShiftKeyDown) up *= if (lava) 0.0 else 0.2
        entity.addDeltaMovement(Vec3(0.0, up, 0.0))
        entity.resetFallDistance()
        if (!entity.level().isClientSide && entity.tickCount % 45 == 0 && entity.random.nextFloat() > 0.5f)
            item.hurtAndBreak(1, entity) { it.broadcastBreakEvent(EquipmentSlot.LEGS) }
    }

    /** upstream RollerSkatesItem.inventoryTick */
    private fun rollerSkates(level: ServerLevel, owner: LivingEntity) {
        val speed = owner.getAttribute(Attributes.MOVEMENT_SPEED) ?: return
        val step = owner.getAttribute(ForgeMod.STEP_HEIGHT_ADDITION.get())
        val skates = owner.getItemBySlot(EquipmentSlot.FEET)
        val skating = joshxviii.plantz.item.RailGrinding.isSkating(owner)
        if ((skating || joshxviii.plantz.item.RailGrinding.isGrinding(owner)) && skates.`is`(PazItems.ROLLER_SKATES.get()) && owner.tickCount % 35 == 0 && owner.random.nextFloat() > 0.5f)
            skates.hurtAndBreak(1, owner) { it.broadcastBreakEvent(EquipmentSlot.FEET) }
        if (!skating) {
            speed.removeModifier(SKATES_ID); step?.removeModifier(SKATES_ID)
            return
        }
        if (speed.getModifier(SKATES_ID) == null)
            speed.addTransientModifier(AttributeModifier(SKATES_ID, "plantz:roller_skates", 0.7, AttributeModifier.Operation.MULTIPLY_TOTAL))
        if (step != null && step.getModifier(SKATES_ID) == null)
            step.addTransientModifier(AttributeModifier(SKATES_ID, "plantz:roller_skates", 0.5, AttributeModifier.Operation.ADDITION))
    }

    /** upstream FootballHelmetItem.inventoryTick: sprinting in a football helmet charges and shoves things aside. */
    private fun footballCharge(level: ServerLevel, owner: LivingEntity) {
        val speed = owner.getAttribute(Attributes.MOVEMENT_SPEED) ?: return
        val helmet = owner.getItemBySlot(EquipmentSlot.HEAD)
        if (!helmet.`is`(PazItems.FOOTBALL_HELMET.get()) || !owner.isSprinting || !owner.onGround() || owner.isCrouching) {
            speed.removeModifier(CHARGE_ID)
            return
        }
        if (speed.getModifier(CHARGE_ID) == null) {
            level.playSound(null, owner.blockPosition(), joshxviii.plantz.PazSounds.newer("trials:wind_charge", SoundEvents.FIREWORK_ROCKET_BLAST), SoundSource.PLAYERS, 0.25f, 1.3f) // 26.x wind charge burst
            speed.addTransientModifier(AttributeModifier(CHARGE_ID, "plantz:football_charge", 0.025, AttributeModifier.Operation.ADDITION))
        }
        if (owner.tickCount % 35 == 0 && owner.random.nextFloat() > 0.5f)
            helmet.hurtAndBreak(1, owner) { it.broadcastBreakEvent(EquipmentSlot.HEAD) }
        level.sendParticles(BlockParticleOption(ParticleTypes.BLOCK, level.getBlockState(owner.blockPosition().below())),
            owner.x, owner.y + 0.05, owner.z, 1, 0.0, 0.0, 0.0, 0.6)
        if (owner.tickCount % 2 == 0) level.sendParticles(ParticleTypes.WHITE_ASH, owner.x, owner.randomY, owner.z, 2, 0.1, 0.1, 0.1, 0.05)
        val look = owner.lookAngle.let { Vec3(it.x, 0.0, it.z) }
        if (look.lengthSqr() < 0.001) return
        val box: AABB = owner.boundingBox.inflate(0.45, 0.15, 0.45).expandTowards(look.normalize().scale(0.75))
        for (target in level.getEntitiesOfClass(LivingEntity::class.java, box) { it !== owner && it.isAlive && !it.isSpectator }) {
            val ax = target.x - owner.x
            val az = target.z - owner.z
            val len = sqrt(ax * ax + az * az).coerceAtLeast(0.001)
            target.knockback(0.8, -ax / len, -az / len)
        }
    }
    // endregion
}
