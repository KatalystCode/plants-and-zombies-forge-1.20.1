package joshxviii.plantz.item

import joshxviii.plantz.entity.plant.Plant
import joshxviii.plantz.forge.PlantzForge
import joshxviii.plantz.overlayData
import net.minecraft.ChatFormatting
import net.minecraft.core.BlockPos
import net.minecraft.core.Direction
import net.minecraft.nbt.CompoundTag
import net.minecraft.network.chat.Component
import net.minecraft.resources.ResourceLocation
import net.minecraft.server.level.ServerLevel
import net.minecraft.sounds.SoundEvents
import net.minecraft.world.InteractionResult
import net.minecraft.world.entity.EntityType
import net.minecraft.world.entity.MobSpawnType
import net.minecraft.world.entity.player.Player
import net.minecraft.world.item.Item
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.TooltipFlag
import net.minecraft.world.item.context.UseOnContext
import net.minecraft.world.level.Level
import net.minecraft.world.level.gameevent.GameEvent
import net.minecraftforge.registries.ForgeRegistries

/**
 * Port of upstream item/SeedPacketItem.kt. 26.x stores the plant in the ENTITY_DATA data component; 1.20.1 has no
 * components, so the stack's NBT holds it: {"plantz:entity": {"id": "plantz:peashooter", ...retained data}}.
 */
class SeedPacketItem(properties: Properties) : Item(properties) {

    override fun getName(stack: ItemStack): Component {
        val type = typeFromStack(stack) ?: return super.getName(stack)
        return Component.translatable("item.plantz.seed_packet.entity", type.description)
    }

    override fun appendHoverText(stack: ItemStack, level: Level?, lines: MutableList<Component>, flag: TooltipFlag) {
        val type = typeFromStack(stack) ?: return
        lines.add(Component.translatable("component.plantz.item_cost", joshxviii.plantz.item.PazItems.SUN.get().description, sunCost(type)).withStyle(ChatFormatting.GOLD))
    }

    override fun useOn(context: UseOnContext): InteractionResult {
        val level = context.level as? ServerLevel ?: return InteractionResult.SUCCESS
        return tryPlant(level, context.player, context.itemInHand, plantPos(context), plantFace(context), context.horizontalDirection)
    }

    /** Sea-shrooms and Tangle Kelp are planted on water. */
    override fun use(level: Level, player: Player, hand: net.minecraft.world.InteractionHand): net.minecraft.world.InteractionResultHolder<ItemStack> {
        val stack = player.getItemInHand(hand)
        if (typeFromStack(stack)?.`is`(Plant.PLANTABLE_ON_WATER) != true) return net.minecraft.world.InteractionResultHolder.pass(stack)
        val hit = getPlayerPOVHitResult(level, player, net.minecraft.world.level.ClipContext.Fluid.SOURCE_ONLY)
        if (hit.type != net.minecraft.world.phys.HitResult.Type.BLOCK) return net.minecraft.world.InteractionResultHolder.pass(stack)
        if (level !is ServerLevel) return net.minecraft.world.InteractionResultHolder.success(stack)
        val pos = hit.blockPos
        if (level.getBlockState(pos).block !is net.minecraft.world.level.block.LiquidBlock) return net.minecraft.world.InteractionResultHolder.pass(stack)
        if (!level.mayInteract(player, pos) || !player.mayUseItemAt(pos, hit.direction, stack)) return net.minecraft.world.InteractionResultHolder.fail(stack)
        val result = tryPlant(level, player, stack, pos, hit.direction, player.direction, onWater = true)
        if (result == InteractionResult.SUCCESS) player.awardStat(net.minecraft.stats.Stats.ITEM_USED.get(this))
        return net.minecraft.world.InteractionResultHolder(result, stack)
    }

    companion object {
        const val TAG = "plantz:entity"

        fun sunCost(type: EntityType<*>?): Int = type?.let { joshxviii.plantz.PazConfig.getSunCost(it).coerceAtLeast(0) } ?: 0
        fun dataOf(stack: ItemStack): CompoundTag = stack.tag?.getCompound(TAG)?.copy() ?: CompoundTag()

        /** Clicking any side of a pot plants into it. */
        fun plantFace(context: UseOnContext): Direction =
            if (context.level.getBlockState(context.clickedPos).`is`(Plant.PLANT_POT)) Direction.UP else context.clickedFace
        fun plantPos(context: UseOnContext): BlockPos {
            val pos = context.clickedPos
            val state = context.level.getBlockState(pos)
            return when {
                state.getCollisionShape(context.level, pos).isEmpty -> pos
                state.`is`(PazItems.GRAVESTONE.get()) && typeFromStack(context.itemInHand) == joshxviii.plantz.PazEntities.GRAVE_BUSTER.get() -> pos.above()
                else -> pos.relative(plantFace(context))
            }
        }

        fun typeFromStack(stack: ItemStack): EntityType<*>? {
            val id = stack.tag?.getCompound(TAG)?.getString("id")?.takeIf { it.isNotEmpty() } ?: return null
            return ForgeRegistries.ENTITY_TYPES.getValue(ResourceLocation(id))
        }

        fun stackFor(type: EntityType<*>, retainedData: CompoundTag = CompoundTag()): ItemStack {
            val stack = ItemStack(joshxviii.plantz.item.PazItems.SEED_PACKET.get())
            val data = retainedData.copy()
            data.putString("id", ForgeRegistries.ENTITY_TYPES.getKey(type).toString())
            stack.orCreateTag.put(TAG, data)
            return stack
        }

        fun totalSun(player: Player): Int = SunStorage.total(player)

        fun removeSun(player: Player, amount: Int) = SunStorage.spend(player, amount)

        /** Upstream tryPlantFromDispenser: needs an attached Solar Battery with enough sun; the nearest player becomes the owner. */
        fun tryPlantFromDispenser(level: ServerLevel, stack: ItemStack, dispenser: BlockPos, pos: BlockPos, face: Direction, turn: Direction): Boolean {
            val type = typeFromStack(stack) ?: return false
            val cost = sunCost(type)
            val battery = joshxviii.plantz.block.SunBatteryBlockEntity.findAttached(level, dispenser, cost) ?: return false
            val entity = type.create(level, null, null, pos, MobSpawnType.DISPENSER, true, face == Direction.UP) ?: return false
            val data = dataOf(stack)
            entity.overlayData(data)
            if (entity is Plant && !data.contains("Health")) entity.health = entity.maxHealth
            val cart = level.getEntitiesOfClass(joshxviii.plantz.entity.PlantPotMinecart::class.java, net.minecraft.world.phys.AABB(pos)).firstOrNull()
            if (cart != null) { if (cart.passengers.isNotEmpty()) return false; cart.addPlant(entity) }
            else if (entity is Plant) {
                if (!entity.canPlaceOn(level.getBlockState(pos.below()))) return false
                if (level.getEntitiesOfClass(Plant::class.java, net.minecraft.world.phys.AABB(pos)).isNotEmpty()) return false
                val yaw = turn.toYRot()
                entity.yRot = yaw; entity.yHeadRot = yaw; entity.yBodyRot = yaw
            }
            if (!level.addFreshEntity(entity)) { entity.discard(); return false }
            entity.playSound(SoundEvents.BIG_DRIPLEAF_PLACE)
            level.gameEvent(null, GameEvent.ENTITY_PLACE, pos)
            if (cost > 0) battery.removeSun(cost)
            level.getNearestPlayer(entity, 64.0)?.let { (entity as? Plant)?.tame(it) }
            return true
        }

        /** Upstream's plant cooldown (off by default): only for planting from a glove, onto another plant. 26.x cools down per plant, 1.20.1 per item. */
        fun applyCooldown(stack: ItemStack, type: EntityType<*>, player: Player) {
            val config = joshxviii.plantz.PazConfig
            if (config.PLANT_COOLDOWN_ENABLED) player.cooldowns.addCooldown(stack.item, (config.getCooldownTime(sunCost(type)) * 20).toInt())
        }

        private fun Player.refuse(key: String, vararg args: Any): InteractionResult {
            displayClientMessage(Component.translatable(key, *args).withStyle(ChatFormatting.RED), true)
            return InteractionResult.FAIL
        }

        fun tryPlant(level: ServerLevel, player: Player?, stack: ItemStack, pos: BlockPos, face: Direction, horizontalDir: Direction,
                     onWater: Boolean = false, fromGlove: Boolean = false): InteractionResult {
            if (player == null) return InteractionResult.PASS
            val type = typeFromStack(stack) ?: return InteractionResult.FAIL
            val free = player.abilities.instabuild || fromGlove
            val cost = sunCost(type)
            val available = totalSun(player)
            if (cost > available && !free) return player.refuse("message.plantz.not_enough_item", PazItems.SUN.get().description, available, cost)

            val name = if (stack.hasCustomHoverName() && !fromGlove) stack.hoverName else null
            val entity = type.create(level, null, null, pos, MobSpawnType.SPAWN_EGG, !onWater, face == Direction.UP) ?: return InteractionResult.FAIL
            val data = dataOf(stack)
            entity.overlayData(data)
            name?.let { entity.customName = it }
            if (entity is Plant) {
                if (!data.contains("Health")) entity.health = entity.maxHealth
                if (!player.abilities.instabuild && entity.isOverEntityLimit()) return player.refuse("message.plantz.entity_limit", type.description)
                val below = level.getBlockState(pos.below())
                val collision = level.getBlockState(pos).getCollisionShape(level, pos)
                if ((!onWater && !entity.canPlaceOn(below)) || (!collision.isEmpty && entity.boundingBox.intersects(collision.bounds().move(pos))))
                    return player.refuse("message.plantz.cannot_place", entity.name)
                val facing = net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING
                val turned = (below.`is`(Plant.PLANT_POT) || (below.`is`(PazItems.GRAVESTONE.get()) && type == joshxviii.plantz.PazEntities.GRAVE_BUSTER.get())) && below.hasProperty(facing)
                val yaw = if (turned) below.getValue(facing).toYRot() else horizontalDir.opposite.toYRot()
                entity.yRot = yaw; entity.yHeadRot = yaw; entity.yBodyRot = yaw
                if (entity.isOverlappingWithOther()) return player.refuse("message.plantz.already_planted")
            }
            if (!level.addFreshEntity(entity)) { entity.discard(); return InteractionResult.FAIL }

            if (!free) { stack.shrink(1); removeSun(player, cost) }
            entity.playSound(SoundEvents.BIG_DRIPLEAF_PLACE)
            if (entity is Plant) entity.tame(player)
            level.gameEvent(player, GameEvent.ENTITY_PLACE, pos)
            return InteractionResult.SUCCESS
        }
    }
}
