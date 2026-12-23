package joshxviii.plantz.entity

import joshxviii.plantz.PazCriteria
import joshxviii.plantz.PazEntities
import joshxviii.plantz.entity.plant.Plant
import joshxviii.plantz.item.GardeningGloveItem
import joshxviii.plantz.item.PazItems
import joshxviii.plantz.item.SeedPacketItem
import joshxviii.plantz.overlayData
import net.minecraft.core.BlockPos
import net.minecraft.core.BlockSource
import net.minecraft.core.Direction
import net.minecraft.core.dispenser.DefaultDispenseItemBehavior
import net.minecraft.server.level.ServerLevel
import net.minecraft.sounds.SoundEvents
import net.minecraft.tags.BlockTags
import net.minecraft.world.InteractionHand
import net.minecraft.world.InteractionResult
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.EntityType
import net.minecraft.world.entity.MobSpawnType
import net.minecraft.world.entity.player.Player
import net.minecraft.world.entity.vehicle.AbstractMinecart
import net.minecraft.world.item.Item
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.context.UseOnContext
import net.minecraft.world.level.Level
import net.minecraft.world.level.block.BaseRailBlock
import net.minecraft.world.level.block.DispenserBlock
import net.minecraft.world.level.block.HorizontalDirectionalBlock
import net.minecraft.world.level.block.state.BlockState
import net.minecraft.world.level.gameevent.GameEvent

/** Upstream entity/PlantPotMinecart.kt: click it with a seed packet or a loaded gardening glove to plant in it. */
class PlantPotMinecart(type: EntityType<out PlantPotMinecart>, level: Level) : AbstractMinecart(type, level) {
    override fun interact(player: Player, hand: InteractionHand): InteractionResult {
        val stack = player.getItemInHand(hand)
        if (passengers.isNotEmpty()) return InteractionResult.PASS
        val plantType = SeedPacketItem.typeFromStack(stack) ?: return InteractionResult.PASS
        val level = level() as? ServerLevel ?: return InteractionResult.SUCCESS
        val entity = plantType.create(level, null, null, blockPosition(), MobSpawnType.SPAWN_EGG, true, false) ?: return InteractionResult.FAIL
        // upstream leaves the packet's data out here, so gloved plants would be reset; its dispenser code does apply it
        val data = SeedPacketItem.dataOf(stack)
        entity.overlayData(data)
        if (entity is Plant && !data.contains("Health")) entity.health = entity.maxHealth
        addPlant(entity)
        if (!level.addFreshEntity(entity)) { entity.discard(); return InteractionResult.FAIL }
        if (stack.`is`(PazItems.GARDENING_GLOVE.get())) GardeningGloveItem.removePlant(stack, player, hand)
        else if (!player.abilities.instabuild) stack.shrink(1)
        entity.playSound(SoundEvents.BIG_DRIPLEAF_PLACE, 1.0f, 1.0f)
        (entity as? Plant)?.tame(player)
        level.gameEvent(player, GameEvent.ENTITY_PLACE, position())
        if (hasPassenger(entity)) PazCriteria.PLANT_POT_MINECART.trigger(player)
        return InteractionResult.CONSUME
    }

    fun addPlant(entity: Entity?) {
        if (entity !is Plant) return
        entity.moveTo(x, y, z, yRot, 0f)
        entity.startRiding(this, true)
        entity.yHeadRot = yRot; entity.yBodyRot = yRot
    }

    override fun getPassengersRidingOffset(): Double = 0.75
    override fun getMinecartType(): Type = Type.CHEST // only tells 1.20.1 that this cart is not the kind mobs climb into
    override fun canBeRidden(): Boolean = false
    override fun getPickResult(): ItemStack = ItemStack(PazItems.PLANT_POT_MINECART.get())
    override fun getDropItem(): Item = PazItems.PLANT_POT_MINECART.get()
    override fun getDefaultDisplayBlockState(): BlockState = PazItems.PLANT_POT.get().defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, Direction.NORTH)
}

/** 1.20.1's MinecartItem only knows the vanilla carts, so placing and dispensing are done here the same way. */
class PlantPotMinecartItem(properties: Properties) : Item(properties) {
    init { DispenserBlock.registerBehavior(this, DISPENSE) }
    override fun useOn(context: UseOnContext): InteractionResult {
        val level = context.level; val pos = context.clickedPos
        if (!level.getBlockState(pos).`is`(BlockTags.RAILS)) return InteractionResult.FAIL
        if (level is ServerLevel) {
            place(level, pos, 0.0, context.itemInHand)
            level.gameEvent(GameEvent.ENTITY_PLACE, pos, GameEvent.Context.of(context.player, level.getBlockState(pos.below())))
        }
        context.itemInHand.shrink(1)
        return InteractionResult.sidedSuccess(level.isClientSide)
    }
    companion object {
        private fun slope(level: Level, pos: BlockPos): Double {
            val state = level.getBlockState(pos)
            return if ((state.block as? BaseRailBlock)?.getRailDirection(state, level, pos, null)?.isAscending == true) 0.5 else 0.0
        }
        private fun place(level: ServerLevel, rail: BlockPos, down: Double, stack: ItemStack) {
            val cart = PazEntities.PLANT_POT_MINECART.get().create(level) ?: return
            val y = rail.y + 0.0625 + slope(level, rail) + down
            cart.setPos(rail.x + 0.5, y, rail.z + 0.5)
            cart.xo = cart.x; cart.yo = y; cart.zo = cart.z
            if (stack.hasCustomHoverName()) cart.customName = stack.hoverName
            level.addFreshEntity(cart)
        }
        private val DISPENSE = object : DefaultDispenseItemBehavior() {
            override fun execute(source: BlockSource, stack: ItemStack): ItemStack {
                val level = source.level
                val front = source.pos.relative(source.blockState.getValue(DispenserBlock.FACING))
                val rail = when {
                    level.getBlockState(front).`is`(BlockTags.RAILS) -> front
                    level.getBlockState(front).isAir && level.getBlockState(front.below()).`is`(BlockTags.RAILS) -> front.below()
                    else -> return super.execute(source, stack)
                }
                place(level, rail, 0.0, stack)
                stack.shrink(1)
                return stack
            }
        }
    }
}
