package joshxviii.plantz.item

import com.google.common.collect.ImmutableMultimap
import com.google.common.collect.Multimap
import joshxviii.plantz.PazConfig
import joshxviii.plantz.entity.projectile.ThrownSunBottle
import net.minecraft.ChatFormatting
import net.minecraft.network.chat.Component
import net.minecraft.sounds.SoundEvents
import net.minecraft.sounds.SoundSource
import net.minecraft.stats.Stats
import net.minecraft.util.Mth
import net.minecraft.world.InteractionHand
import net.minecraft.world.InteractionResult
import net.minecraft.world.InteractionResultHolder
import net.minecraft.world.entity.EquipmentSlot
import net.minecraft.world.entity.SlotAccess
import net.minecraft.world.entity.ai.attributes.Attribute
import net.minecraft.world.entity.ai.attributes.AttributeModifier
import net.minecraft.world.entity.ai.attributes.Attributes
import net.minecraft.world.entity.player.Player
import net.minecraft.world.inventory.ClickAction
import net.minecraft.world.inventory.Slot
import net.minecraft.world.item.BlockItem
import net.minecraft.world.item.BoneMealItem
import net.minecraft.world.item.Item
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.TooltipFlag
import net.minecraft.world.item.context.UseOnContext
import net.minecraft.world.level.Level
import net.minecraft.world.level.block.Block
import net.minecraft.world.level.block.LevelEvent

/** Upstream item/component/StoredSun.kt as item NBT: {"plantz:stored_sun": {stored_sun, capacity}}; no tag = empty. */
object SunStorage {
    private const val TAG = "plantz:stored_sun"
    fun holds(stack: ItemStack): Boolean = stack.`is`(PazItems.SUN_BATTERY.get())
    fun capacity(stack: ItemStack): Int = stack.getTagElement(TAG)?.takeIf { it.contains("capacity") }?.getInt("capacity") ?: PazConfig.SUN_BATTERY_MAX
    fun stored(stack: ItemStack): Int = if (holds(stack)) (stack.getTagElement(TAG)?.getInt("stored_sun") ?: 0).coerceIn(0, capacity(stack)) else 0
    fun room(stack: ItemStack): Int = if (holds(stack)) capacity(stack) - stored(stack) else 0
    fun fraction(stack: ItemStack): Float = if (capacity(stack) <= 0) 0f else stored(stack) / capacity(stack).toFloat()
    fun set(stack: ItemStack, amount: Int) {
        if (!holds(stack)) return
        val v = amount.coerceIn(0, capacity(stack))
        val t = stack.getOrCreateTagElement(TAG)
        if (v > 0 || t.contains("capacity")) t.putInt("stored_sun", v) else stack.removeTagKey(TAG)
    }
    /** light level and redstone signal */
    fun level(stack: ItemStack): Int = if (stored(stack) > 0) maxOf(1, Mth.floor(fraction(stack) * 15f)) else 0

    private fun Player.stacks() = (0 until inventory.containerSize).asSequence().map { inventory.getItem(it) }
    /** everything a player can spend: loose Sun plus what their batteries hold */
    fun total(player: Player): Int = player.stacks().sumOf { if (it.`is`(PazItems.SUN.get())) it.count else stored(it) }
    fun spend(player: Player, amount: Int) {
        var left = amount
        for (s in player.stacks()) { if (left <= 0) return; val n = minOf(left, stored(s)); if (n > 0) { set(s, stored(s) - n); left -= n } }
        for (s in player.stacks()) { if (left <= 0) return; if (s.`is`(PazItems.SUN.get())) { val n = minOf(left, s.count); s.shrink(n); left -= n } }
    }
    fun tryAdd(player: Player): Boolean { val s = player.stacks().firstOrNull { room(it) > 0 } ?: return false; set(s, stored(s) + 1); return true }
    fun hasRoom(player: Player): Boolean = player.stacks().any { room(it) > 0 }
}

/** Upstream item/SunItem.kt: works on crops and in water like bone meal. */
class SunItem(properties: Properties) : Item(properties) {
    override fun getBurnTime(stack: ItemStack, recipeType: net.minecraft.world.item.crafting.RecipeType<*>?): Int = 50 // as bamboo
    override fun useOn(context: UseOnContext): InteractionResult {
        val level = context.level; val pos = context.clickedPos; val stack = context.itemInHand
        val beside = pos.relative(context.clickedFace)
        val grown = when {
            BoneMealItem.applyBonemeal(stack, level, pos, context.player ?: return InteractionResult.PASS) -> pos
            level.getBlockState(pos).isFaceSturdy(level, pos, context.clickedFace) && BoneMealItem.growWaterPlant(stack, level, beside, context.clickedFace) -> beside
            else -> return InteractionResult.PASS
        }
        if (!level.isClientSide) level.levelEvent(LevelEvent.PARTICLES_AND_SOUND_PLANT_GROWTH, grown, 0)
        return InteractionResult.sidedSuccess(level.isClientSide)
    }
}

/** Upstream item/SunBatteryItem.kt: carried, it soaks up collected Sun and pays for planting; sneak-click to put it down. */
class SunBatteryItem(block: Block, properties: Properties) : BlockItem(block, properties) {
    override fun getDescriptionId(): String = orCreateDescriptionId // item.plantz.sun_battery, like upstream
    override fun useOn(context: UseOnContext): InteractionResult {
        val machine = context.level.getBlockEntity(context.clickedPos) as? joshxviii.plantz.timemachine.TimeMachineBlockEntity
        if (machine != null) { // goes into its battery slot
            if (context.level.isClientSide) return InteractionResult.SUCCESS
            if (!machine.isEmpty) return InteractionResult.FAIL
            machine.setItem(0, context.itemInHand.copyWithCount(1))
            context.itemInHand.shrink(1)
            return InteractionResult.CONSUME
        }
        return if (context.player?.isShiftKeyDown == true) super.useOn(context) else InteractionResult.PASS
    }
    override fun isBarVisible(stack: ItemStack): Boolean = SunStorage.stored(stack) > 0
    override fun getBarColor(stack: ItemStack): Int = if (SunStorage.room(stack) == 0) 0xDB4230 else 0xFFDF66
    override fun getBarWidth(stack: ItemStack): Int = Mth.ceil(SunStorage.fraction(stack) * 13)
    override fun appendHoverText(stack: ItemStack, level: Level?, lines: MutableList<Component>, flag: TooltipFlag) {
        lines.add(Component.translatable("component.plantz.stored_sun.description").withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC))
        lines.add(Component.empty())
        lines.add(Component.translatable("component.plantz.stored_sun", SunStorage.stored(stack), SunStorage.capacity(stack)).withStyle(ChatFormatting.YELLOW))
    }

    // inventory: left-click Sun onto it to store, right-click an empty slot (or with an empty cursor) to take up to a stack out
    override fun overrideOtherStackedOnMe(self: ItemStack, other: ItemStack, slot: Slot, action: ClickAction, player: Player, carried: SlotAccess): Boolean =
        interact(self, other, slot, action, player) { carried.set(it) }
    override fun overrideStackedOnOther(self: ItemStack, slot: Slot, action: ClickAction, player: Player): Boolean =
        interact(self, slot.item, slot, action, player) { slot.set(it) }
    private fun interact(battery: ItemStack, source: ItemStack, slot: Slot, action: ClickAction, player: Player, give: (ItemStack) -> Unit): Boolean {
        when {
            action == ClickAction.PRIMARY && source.`is`(PazItems.SUN.get()) -> if (slot.allowModification(player)) {
                val n = minOf(source.count, SunStorage.room(battery))
                source.shrink(n); SunStorage.set(battery, SunStorage.stored(battery) + n); slot.setChanged()
            }
            action == ClickAction.SECONDARY && source.isEmpty -> if (slot.allowModification(player)) {
                val n = minOf(64, SunStorage.stored(battery))
                if (n > 0) { SunStorage.set(battery, SunStorage.stored(battery) - n); give(ItemStack(PazItems.SUN.get(), n)) }
            }
            else -> return false
        }
        return true
    }
}

/** Upstream item/SunBottleItem.kt: thrown, it bursts into 8 Sun. */
class SunBottleItem(properties: Properties) : Item(properties) {
    override fun use(level: Level, player: Player, hand: InteractionHand): InteractionResultHolder<ItemStack> {
        val stack = player.getItemInHand(hand)
        level.playSound(null, player.x, player.y, player.z, SoundEvents.SPLASH_POTION_THROW, SoundSource.NEUTRAL, 0.5f, 0.4f / (level.random.nextFloat() * 0.4f + 0.8f))
        if (!level.isClientSide) {
            val bottle = ThrownSunBottle(level, player)
            bottle.item = stack
            bottle.shootFromRotation(player, player.xRot, player.yRot, -20.0f, 0.7f, 1.0f)
            level.addFreshEntity(bottle)
        }
        player.awardStat(Stats.ITEM_USED.get(this))
        if (!player.abilities.instabuild) stack.shrink(1)
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide)
    }
}

/** The lawn flamingo is also a (weak) weapon. */
class LawnFlamingoItem(block: Block, properties: Properties) : BlockItem(block, properties) {
    private val modifiers: Multimap<Attribute, AttributeModifier> = ImmutableMultimap.of(
        Attributes.ATTACK_DAMAGE, AttributeModifier(BASE_ATTACK_DAMAGE_UUID, "Weapon modifier", 2.0, AttributeModifier.Operation.ADDITION),
        Attributes.ATTACK_SPEED, AttributeModifier(BASE_ATTACK_SPEED_UUID, "Weapon modifier", -2.5, AttributeModifier.Operation.ADDITION))
    override fun getAttributeModifiers(slot: EquipmentSlot, stack: ItemStack): Multimap<Attribute, AttributeModifier> =
        if (slot == EquipmentSlot.MAINHAND) modifiers else super.getAttributeModifiers(slot, stack)
}
