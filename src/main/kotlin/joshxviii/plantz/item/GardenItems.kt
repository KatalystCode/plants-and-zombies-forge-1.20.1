package joshxviii.plantz.item

import com.google.common.collect.ImmutableMultimap
import com.google.common.collect.Multimap
import joshxviii.plantz.PazSounds
import joshxviii.plantz.applyImpulse
import joshxviii.plantz.entity.plant.Plant
import joshxviii.plantz.entity.plant.WallNut
import joshxviii.plantz.overlayData
import net.minecraft.ChatFormatting
import net.minecraft.core.Direction
import net.minecraft.core.particles.ParticleTypes
import net.minecraft.nbt.CompoundTag
import net.minecraft.network.chat.Component
import net.minecraft.server.level.ServerLevel
import net.minecraft.sounds.SoundEvents
import net.minecraft.sounds.SoundSource
import net.minecraft.tags.BlockTags
import net.minecraft.tags.FluidTags
import net.minecraft.util.Mth
import net.minecraft.world.InteractionHand
import net.minecraft.world.InteractionResult
import net.minecraft.world.InteractionResultHolder
import net.minecraft.world.entity.EquipmentSlot
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.entity.ai.attributes.Attribute
import net.minecraft.world.entity.ai.attributes.AttributeModifier
import net.minecraft.world.entity.ai.attributes.Attributes
import net.minecraft.world.entity.item.ItemEntity
import net.minecraft.world.entity.player.Player
import net.minecraft.world.item.BlockItem
import net.minecraft.world.item.Item
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items
import net.minecraft.world.item.TooltipFlag
import net.minecraft.world.item.UseAnim
import net.minecraft.world.item.context.UseOnContext
import net.minecraft.world.item.enchantment.Enchantment
import net.minecraft.world.item.enchantment.EnchantmentCategory
import net.minecraft.world.level.ClipContext
import net.minecraft.world.level.Level
import net.minecraft.world.level.block.Block
import net.minecraft.world.level.block.Blocks
import net.minecraft.world.level.block.CropBlock
import net.minecraft.world.level.block.state.BlockState
import net.minecraft.world.level.block.state.properties.BlockStateProperties
import net.minecraft.world.level.gameevent.GameEvent
import net.minecraft.world.phys.HitResult
import net.minecraftforge.common.ForgeMod
import java.util.UUID

/** Upstream item/WateringCanItem.kt; the 26.x STORED_WATER component is NBT "plantz:water". */
class WateringCanItem(block: Block, properties: Properties) : BlockItem(block, properties) {
    companion object {
        const val CAPACITY = 32
        private const val TAG = "plantz:water"
        fun water(stack: ItemStack): Int = (stack.tag?.getInt(TAG) ?: 0).coerceIn(0, CAPACITY)
        fun setWater(stack: ItemStack, amount: Int) {
            val v = amount.coerceIn(0, CAPACITY)
            if (v > 0) stack.orCreateTag.putInt(TAG, v) else stack.removeTagKey(TAG)
        }
    }

    override fun getDescriptionId(): String = orCreateDescriptionId // item.plantz.watering_can, like upstream (no block name)

    override fun use(level: Level, player: Player, hand: InteractionHand): InteractionResultHolder<ItemStack> {
        val stack = player.getItemInHand(hand)
        val hit = getPlayerPOVHitResult(level, player, ClipContext.Fluid.SOURCE_ONLY)
        if (hit.type != HitResult.Type.BLOCK) return InteractionResultHolder.pass(stack)
        val pos = hit.blockPos
        if (!level.mayInteract(player, pos)) return InteractionResultHolder.pass(stack)
        val fluid = level.getFluidState(pos)
        if (fluid.`is`(FluidTags.WATER)) {
            if (water(stack) >= CAPACITY) return InteractionResultHolder.pass(stack)
            setWater(stack, water(stack) + 4)
            level.gameEvent(player, GameEvent.FLUID_PICKUP, pos)
            level.playSound(null, pos, SoundEvents.BOTTLE_FILL, SoundSource.NEUTRAL, 1.0f, 0.9f)
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide)
        }
        if (fluid.`is`(FluidTags.LAVA)) {
            if (water(stack) <= 0) return InteractionResultHolder.pass(stack)
            setWater(stack, water(stack) - 2)
            level.setBlockAndUpdate(pos, Blocks.OBSIDIAN.defaultBlockState())
            level.gameEvent(player, GameEvent.FLUID_PLACE, pos)
            level.playSound(null, pos, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 1.0f, 0.9f)
            repeat(7) { level.addParticle(ParticleTypes.LARGE_SMOKE, pos.x + player.random.nextDouble(), pos.y + player.random.nextDouble(), pos.z + player.random.nextDouble(), 0.0, 0.0, 0.0) }
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide)
        }
        return InteractionResultHolder.pass(stack)
    }

    override fun useOn(context: UseOnContext): InteractionResult {
        val level = context.level
        val pos = context.clickedPos
        val stack = context.itemInHand
        val state = level.getBlockState(pos)
        if (context.player?.isShiftKeyDown == true) { // sneaking: take from a cauldron, else put the can down
            if (water(stack) < CAPACITY && state.`is`(Blocks.WATER_CAULDRON)) {
                val lvl = state.getValue(BlockStateProperties.LEVEL_CAULDRON)
                level.setBlockAndUpdate(pos, if (lvl > 1) state.setValue(BlockStateProperties.LEVEL_CAULDRON, lvl - 1) else Blocks.CAULDRON.defaultBlockState())
                setWater(stack, water(stack) + 2)
                level.playSound(null, pos, SoundEvents.BOTTLE_FILL, SoundSource.BLOCKS, 1.0f, 0.9f)
                return InteractionResult.sidedSuccess(level.isClientSide)
            }
            return super.useOn(context)
        }
        if (water(stack) <= 0 || context.clickedFace == Direction.DOWN) return InteractionResult.PASS
        val watered: BlockState? = when {
            state.`is`(BlockTags.FIRE) -> { level.playSound(null, pos, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.2f, 1.0f); Blocks.AIR.defaultBlockState() }
            state.`is`(BlockTags.CONVERTABLE_TO_MUD) -> {
                level.playSound(null, pos, SoundEvents.GENERIC_SPLASH, SoundSource.BLOCKS, 1.0f, 1.0f)
                level.gameEvent(null, GameEvent.FLUID_PLACE, pos)
                Blocks.MUD.defaultBlockState()
            }
            state.hasProperty(BlockStateProperties.MOISTURE) && state.getValue(BlockStateProperties.MOISTURE) < 7 -> state.setValue(BlockStateProperties.MOISTURE, 7)
            state.`is`(Blocks.CAULDRON) -> Blocks.WATER_CAULDRON.defaultBlockState()
            state.`is`(Blocks.WATER_CAULDRON) && state.getValue(BlockStateProperties.LEVEL_CAULDRON) < 3 ->
                state.setValue(BlockStateProperties.LEVEL_CAULDRON, state.getValue(BlockStateProperties.LEVEL_CAULDRON) + 1)
            else -> null
        }
        if (watered == null) return InteractionResult.PASS
        level.setBlockAndUpdate(pos, watered)
        setWater(stack, water(stack) - 2)
        if (level is ServerLevel) {
            level.playSound(null, pos, PazSounds.get("item.watering_can"), SoundSource.BLOCKS, 1f, 1f)
            repeat(5) { level.sendParticles(ParticleTypes.SPLASH, pos.x + level.random.nextDouble(), pos.y + 1.0, pos.z + level.random.nextDouble(), 1, 0.0, 0.0, 0.0, 1.0) }
        }
        return InteractionResult.sidedSuccess(level.isClientSide)
    }

    override fun isBarVisible(stack: ItemStack): Boolean = water(stack) > 0
    override fun getBarColor(stack: ItemStack): Int = 3847130
    override fun getBarWidth(stack: ItemStack): Int = Mth.ceil(water(stack).toFloat() / CAPACITY * 13)
    override fun appendHoverText(stack: ItemStack, level: Level?, lines: MutableList<Component>, flag: TooltipFlag) {
        lines.add(Component.translatable("component.plantz.stored_water.description").withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC))
    }
}

/**
 * Upstream item/GardeningGloveItem.kt: sneak-click picks up one of your plants with everything it has, click the ground to put it
 * down; punching a plant with it bounces (or bowls) it; harvests and replants ripe crops. The held plant is the same NBT a seed packet uses.
 */
class GardeningGloveItem(properties: Properties) : Item(properties) {
    companion object {
        fun setPlant(stack: ItemStack, plant: Plant) {
            val data = plant.saveWithoutId(CompoundTag())
            for (k in listOf("Pos", Plant.PUMPKIN_KEY, "plantz:IsAsleep", "Motion", "Leash", "UUID", "Passengers")) data.remove(k)
            data.putString("id", net.minecraftforge.registries.ForgeRegistries.ENTITY_TYPES.getKey(plant.type).toString())
            stack.orCreateTag.put(SeedPacketItem.TAG, data)
        }
        /** One use; if that breaks the glove, the plant inside drops as a seed packet. */
        fun hurtAndDropPlant(stack: ItemStack, owner: LivingEntity, hand: InteractionHand) {
            val held = SeedPacketItem.typeFromStack(stack)
            if (held != null && stack.damageValue + 1 >= stack.maxDamage)
                owner.level().addFreshEntity(ItemEntity(owner.level(), owner.x, owner.eyeY, owner.z, SeedPacketItem.stackFor(held)))
            stack.hurtAndBreak(1, owner) { it.broadcastBreakEvent(hand) }
        }
        fun removePlant(stack: ItemStack, owner: LivingEntity?, hand: InteractionHand) {
            stack.removeTagKey(SeedPacketItem.TAG)
            owner?.let { hurtAndDropPlant(stack, it, hand) }
        }
        private val REACH_ID = UUID.nameUUIDFromBytes("plantz:gardening_glove".toByteArray())
    }

    override fun getAttributeModifiers(slot: EquipmentSlot, stack: ItemStack): Multimap<Attribute, AttributeModifier> {
        if (slot != EquipmentSlot.MAINHAND && slot != EquipmentSlot.OFFHAND) return super.getAttributeModifiers(slot, stack)
        return ImmutableMultimap.builder<Attribute, AttributeModifier>()
            .put(ForgeMod.ENTITY_REACH.get(), AttributeModifier(REACH_ID, "Glove reach", 1.5, AttributeModifier.Operation.ADDITION))
            .put(Attributes.ATTACK_SPEED, AttributeModifier(BASE_ATTACK_SPEED_UUID, "Glove attack speed", -0.1, AttributeModifier.Operation.ADDITION))
            .build()
    }
    override fun getDestroySpeed(stack: ItemStack, state: BlockState): Float = if (state.`is`(BlockTags.CROPS)) 15.0f else 1.0f
    override fun mineBlock(stack: ItemStack, level: Level, state: BlockState, pos: net.minecraft.core.BlockPos, miner: LivingEntity): Boolean {
        if (!level.isClientSide && state.getDestroySpeed(level, pos) != 0.0f) stack.hurtAndBreak(1, miner) { it.broadcastBreakEvent(EquipmentSlot.MAINHAND) }
        return true
    }
    override fun isValidRepairItem(stack: ItemStack, candidate: ItemStack): Boolean = candidate.`is`(Items.LEATHER)
    override fun getEnchantmentValue(): Int = 10

    override fun useOn(context: UseOnContext): InteractionResult {
        val stack = context.itemInHand
        val level = context.level
        val player = context.player
        val holding = SeedPacketItem.typeFromStack(stack) != null
        val pos = context.clickedPos
        val state = level.getBlockState(pos)
        if (player != null && state.hasProperty(CropBlock.AGE) && state.getValue(CropBlock.AGE) >= 7) {
            if (holding) {
                player.displayClientMessage(Component.translatable("message.plantz.glove_full").withStyle(ChatFormatting.RED), true)
                return InteractionResult.PASS
            }
            val seed = state.block.getCloneItemStack(level, pos, state).item
            if (!level.isClientSide && level.destroyBlock(pos, true, player)) {
                hurtAndDropPlant(stack, player, context.hand)
                if (player.abilities.instabuild || player.inventory.clearOrCountMatchingItems({ it.`is`(seed) }, 1, player.inventoryMenu.craftSlots) > 0)
                    level.setBlockAndUpdate(pos, state.setValue(CropBlock.AGE, 0))
            }
            return InteractionResult.sidedSuccess(level.isClientSide)
        }
        if (!holding) return player?.let { joshxviii.plantz.WornPlants.place(it, level, pos, context.clickedFace) } ?: InteractionResult.PASS
        if (level !is ServerLevel) return InteractionResult.SUCCESS
        val result = SeedPacketItem.tryPlant(level, player, stack, SeedPacketItem.plantPos(context), SeedPacketItem.plantFace(context), context.horizontalDirection, fromGlove = true)
        if (result == InteractionResult.SUCCESS) removePlant(stack, player, context.hand)
        return result
    }

    // Lobbing: hold use to throw the plant you are carrying
    override fun use(level: Level, player: Player, hand: InteractionHand): InteractionResultHolder<ItemStack> {
        val stack = player.getItemInHand(hand)
        if (SeedPacketItem.typeFromStack(stack) != null && stack.getEnchantmentLevel(PazItems.LOBBING.get()) > 0) {
            if (level is ServerLevel) lob(level, player, stack, hand)
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide)
        }
        return super.use(level, player, hand)
    }
    override fun getUseAnimation(stack: ItemStack): UseAnim = UseAnim.BRUSH

    private fun lob(level: ServerLevel, player: Player, stack: ItemStack, hand: InteractionHand) {
        val power = stack.getEnchantmentLevel(PazItems.LOBBING.get())
        val type = SeedPacketItem.typeFromStack(stack) ?: return
        val look = player.lookAngle
        val at = player.eyePosition.add(look)
        val plant = type.create(level) ?: return
        plant.overlayData(SeedPacketItem.dataOf(stack))
        plant.moveTo(at.x, at.y, at.z, player.yRot, 0f)
        plant.playSound(SoundEvents.SNOWBALL_THROW, 0.4f, 0.6f)
        // 1.20.1: velocity first, then add (the spawn packet is sent at once)
        if (plant is WallNut) plant.roll(look, power = 0.7f * power) else { val v = look.scale(0.65 + 0.5 * power); plant.applyImpulse(v.x, v.y, v.z) }
        if (!level.addFreshEntity(plant)) { plant.discard(); return }
        removePlant(stack, player, hand)
    }

    override fun appendHoverText(stack: ItemStack, level: Level?, lines: MutableList<Component>, flag: TooltipFlag) {
        val type = SeedPacketItem.typeFromStack(stack)
        lines.add(if (type == null) Component.translatable("item.plantz.gardening_glove.description").withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC)
            else Component.translatable("item.plantz.gardening_glove.entity", type.description.copy().withStyle(ChatFormatting.DARK_GREEN)).withStyle(ChatFormatting.GRAY))
    }
}

/** Upstream data/plantz/enchantment/lobbing.json. */
class LobbingEnchantment : Enchantment(Rarity.RARE, EnchantmentCategory.BREAKABLE, arrayOf(EquipmentSlot.MAINHAND)) {
    override fun getMinCost(level: Int): Int = 15 + 16 * (level - 1)
    override fun getMaxCost(level: Int): Int = 45 + 14 * (level - 1)
    override fun getMaxLevel(): Int = 2
    override fun canEnchant(stack: ItemStack): Boolean = stack.item is GardeningGloveItem
    override fun canApplyAtEnchantingTable(stack: ItemStack): Boolean = stack.item is GardeningGloveItem
}
