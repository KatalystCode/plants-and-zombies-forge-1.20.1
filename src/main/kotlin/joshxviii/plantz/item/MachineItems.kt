package joshxviii.plantz.item

import joshxviii.plantz.PazConfig
import joshxviii.plantz.PazDamageTypes
import joshxviii.plantz.PazSounds
import joshxviii.plantz.particles.PazParticleTypes
import joshxviii.plantz.particles.TintedParticleOptions
import net.minecraft.ChatFormatting
import net.minecraft.core.BlockPos
import net.minecraft.core.particles.ParticleTypes
import net.minecraft.nbt.CompoundTag
import net.minecraft.network.chat.Component
import net.minecraft.server.level.ServerLevel
import net.minecraft.sounds.SoundEvents
import net.minecraft.world.InteractionHand
import net.minecraft.world.InteractionResult
import net.minecraft.world.InteractionResultHolder
import net.minecraft.world.entity.EntityType
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.entity.Mob
import net.minecraft.world.entity.MobSpawnType
import net.minecraft.world.entity.player.Player
import net.minecraft.world.item.Item
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.TooltipFlag
import net.minecraft.world.item.UseAnim
import net.minecraft.world.item.context.UseOnContext
import net.minecraft.world.level.ClipContext
import net.minecraft.world.level.Level
import net.minecraft.world.level.gameevent.GameEvent
import net.minecraft.world.phys.AABB
import net.minecraft.world.phys.HitResult
import net.minecraft.world.phys.Vec3
import net.minecraftforge.registries.ForgeRegistries

// Ports of upstream item/{BlueprintItem, BaronStaffItem, SunStaffItem}.kt.

/** Builds the machine named in its EntityTag for some Brainz Alloy (26.x ENTITY_DATA + BRAINZ_ALLOY_COST components). */
class BlueprintItem(properties: Properties) : Item(properties) {
    companion object {
        fun stackFor(type: EntityType<*>): ItemStack = ItemStack(PazItems.BLUEPRINT.get()).also { s ->
            s.orCreateTag.put("EntityTag", CompoundTag().apply { putString("id", EntityType.getKey(type).toString()) })
        }
        fun typeFromStack(stack: ItemStack): EntityType<*>? =
            stack.tag?.getCompound("EntityTag")?.getString("id")?.takeIf { it.isNotEmpty() }?.let { ForgeRegistries.ENTITY_TYPES.getValue(net.minecraft.resources.ResourceLocation(it)) }
        /** Order of the plantz:machine item property. */
        val MODELS = listOf("zombie_turret", "zombie_drone", "electro_turret", "lawn_mower")
        fun modelIndex(stack: ItemStack): Float = (MODELS.indexOf(typeFromStack(stack)?.let { EntityType.getKey(it).path }) + 1) / 10f
    }
    override fun getName(stack: ItemStack): Component =
        typeFromStack(stack)?.let { Component.translatable("item.plantz.blueprint.entity", it.description) } ?: super.getName(stack)
    override fun appendHoverText(stack: ItemStack, level: Level?, lines: MutableList<Component>, flag: TooltipFlag) {
        lines.add(Component.translatable("component.plantz.item_cost", PazItems.BRAINZ_ALLOY.get().description, PazConfig.getAlloyCost(typeFromStack(stack))).withStyle { it.withColor(0x7B44A3) })
    }

    override fun useOn(context: UseOnContext): InteractionResult {
        val level = context.level as? ServerLevel ?: return InteractionResult.SUCCESS
        val player = context.player ?: return InteractionResult.PASS
        val stack = context.itemInHand
        val type = typeFromStack(stack) ?: return InteractionResult.FAIL
        val clicked = context.clickedPos
        val pos: BlockPos = if (level.getBlockState(clicked).getCollisionShape(level, clicked).isEmpty) clicked else clicked.relative(context.clickedFace)
        val free = player.abilities.instabuild
        val cost = PazConfig.getAlloyCost(type)
        val available = player.inventory.countItem(PazItems.BRAINZ_ALLOY.get())
        fun refuse(text: Component): InteractionResult { player.displayClientMessage(text, true); return InteractionResult.FAIL }
        if (cost > available && !free) return refuse(Component.translatable("message.plantz.not_enough_item", PazItems.BRAINZ_ALLOY.get().description, available, cost).withStyle(ChatFormatting.RED))
        val entity = type.create(level) ?: return InteractionResult.FAIL
        val yaw = context.horizontalDirection.toYRot()
        entity.moveTo(pos.x + 0.5, pos.y.toDouble(), pos.z + 0.5, yaw, 0f)
        if (!level.noCollision(entity) || level.getEntitiesOfClass(LivingEntity::class.java, AABB(pos)).isNotEmpty())
            return refuse(Component.translatable("message.plantz.cannot_place", type.description.copy().withStyle(ChatFormatting.RED)).withStyle(ChatFormatting.DARK_RED))
        if (entity is Mob) {
            entity.finalizeSpawn(level, level.getCurrentDifficultyAt(pos), MobSpawnType.SPAWN_EGG, null, null)
            entity.yHeadRot = yaw; entity.yBodyRot = yaw
        }
        if (stack.hasCustomHoverName()) entity.customName = stack.hoverName
        if (!level.addFreshEntity(entity)) return InteractionResult.FAIL
        stack.hurtAndBreak(1, player) { it.broadcastBreakEvent(context.hand) }
        if (!free) player.inventory.clearOrCountMatchingItems({ it.`is`(PazItems.BRAINZ_ALLOY.get()) }, cost, player.inventoryMenu.craftSlots)
        entity.playSound(SoundEvents.COPPER_PLACE)
        level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, entity.x, entity.y, entity.z, 6, 0.2, 0.2, 0.2, 0.01)
        level.gameEvent(player, GameEvent.ENTITY_PLACE, pos)
        return InteractionResult.SUCCESS
    }
}

open class StaffItem(properties: Properties, private val cooldownTicks: Int) : Item(properties) {
    companion object { const val USE_DURATION = 8 }
    override fun use(level: Level, player: Player, hand: InteractionHand): InteractionResultHolder<ItemStack> {
        player.startUsingItem(hand)
        return InteractionResultHolder.consume(player.getItemInHand(hand))
    }
    /** 26.x USE_COOLDOWN component: starts when the use finishes. */
    override fun finishUsingItem(stack: ItemStack, level: Level, user: LivingEntity): ItemStack {
        (user as? Player)?.cooldowns?.addCooldown(this, cooldownTicks)
        return stack
    }
    override fun getUseDuration(stack: ItemStack): Int = USE_DURATION
    override fun getUseAnimation(stack: ItemStack): UseAnim = UseAnim.NONE // 26.x SPEAR; the "using" model holds the staff forward
    override fun getEnchantmentValue(): Int = 1
}

/** Unfinished upstream: the healing beam does nothing yet. */
class SunStaffItem(properties: Properties) : StaffItem(properties, 40) {
    override fun onUseTick(level: Level, user: LivingEntity, stack: ItemStack, remaining: Int) {
        if (remaining == USE_DURATION && !level.isClientSide) level.playSound(null, user.blockPosition(), PazSounds.PLANT_GENERATE_SUN, user.soundSource, 1.0f, 0.5f)
    }
}

class BaronStaffItem(properties: Properties) : StaffItem(properties, 20) {
    companion object {
        private const val BEAM_RANGE = 14.0
        private const val BEAM_WIDTH = 0.1
        private const val BEAM_DAMAGE = 7.0f
        private const val BEAM_COLOR = 0xaf5dfa
    }
    override fun onUseTick(level: Level, user: LivingEntity, stack: ItemStack, remaining: Int) {
        val server = level as? ServerLevel ?: return
        if (remaining == USE_DURATION) level.playSound(null, user.blockPosition(), PazSounds.get("entity.projectile.electric_zap"), user.soundSource, 0.3f, 2.0f)
        if (remaining == 1) shootBeam(server, user, stack)
    }
    private fun shootBeam(level: ServerLevel, user: LivingEntity, stack: ItemStack) {
        level.playSound(null, user.blockPosition(), PazSounds.get("entity.super_brainz.lazer"), user.soundSource, 0.6f, 1.2f)
        val start = user.eyePosition.add(user.lookAngle.subtract(0.0, 1.0, 0.0).scale(0.05))
        val maxEnd = start.add(Vec3.directionFromRotation(user.xRot, user.yHeadRot).scale(BEAM_RANGE))
        val hit = level.clip(ClipContext(start, maxEnd, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, user))
        val end = if (hit.type == HitResult.Type.MISS) maxEnd else hit.location
        val reach = BEAM_WIDTH + 0.5 / 2.0
        level.sendParticles(PazParticleTypes.arc(end.offsetRandom(user.random, 0.02f), BEAM_COLOR, BEAM_WIDTH.toFloat()), start.x, start.y, start.z, 1, 0.0, 0.0, 0.0, 0.0)
        level.sendParticles(TintedParticleOptions(PazParticleTypes.PLASMA_BURST.get(), BEAM_COLOR, 1.2f), end.x, end.y, end.z, 2, 0.0, 0.0, 0.0, 0.0)
        val source = PazDamageTypes.source(level, PazDamageTypes.ENERGY, user, user)
        level.getEntities(user, AABB(start, end).inflate(reach)) {
            it.isAlive && it.boundingBox.inflate(reach).clip(start, end).isPresent && (user !is Mob || it !is LivingEntity || user.canAttack(it))
        }.sortedBy { it.distanceToSqr(start) }.forEach { it.hurt(source, BEAM_DAMAGE) }
        stack.hurtAndBreak(1, user) { it.broadcastBreakEvent(user.usedItemHand) }
    }
}
