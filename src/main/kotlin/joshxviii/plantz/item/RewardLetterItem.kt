package joshxviii.plantz.item

import joshxviii.plantz.raid.RaidLoot
import joshxviii.plantz.raid.WaveType
import net.minecraft.nbt.ListTag
import net.minecraft.nbt.StringTag
import net.minecraft.network.chat.Component
import net.minecraft.resources.ResourceLocation
import net.minecraft.server.level.ServerLevel
import net.minecraft.sounds.SoundEvents
import net.minecraft.stats.Stats
import net.minecraft.world.InteractionHand
import net.minecraft.world.InteractionResultHolder
import net.minecraft.world.entity.item.ItemEntity
import net.minecraft.world.entity.player.Player
import net.minecraft.world.item.Item
import net.minecraft.world.item.ItemStack
import net.minecraft.world.level.Level
import net.minecraft.world.level.storage.loot.LootParams
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets
import net.minecraft.world.level.storage.loot.parameters.LootContextParams
import net.minecraft.world.phys.Vec3

/** Port of upstream item/RewardLetterItem.kt: mail for beating a special raid wave; right-click to open. */
class RewardLetterItem(properties: Properties) : Item(properties) {
    companion object {
        private const val WAVE = "plantz:wave"
        private const val TABLES = "plantz:loot_tables"
        fun create(wave: WaveType, index: Int = 0): ItemStack = ItemStack(PazItems.REWARD_LETTER.get()).also {
            it.orCreateTag.putString(WAVE, wave.serializedName)
            it.orCreateTag.put(TABLES, ListTag().also { l -> l.add(StringTag.valueOf(wave.lootTableFn(index).toString())) })
        }
        fun waveOf(stack: ItemStack): WaveType? = stack.tag?.getString(WAVE)?.let { WaveType.byName(it) }
        fun color(stack: ItemStack): Int = waveOf(stack)?.color ?: 0xCA3D32
        fun rollLoot(level: ServerLevel, origin: Vec3, table: ResourceLocation, brains: Int): List<ItemStack> =
            level.server.lootData.getLootTable(table).getRandomItems(LootParams.Builder(level).withParameter(LootContextParams.ORIGIN, origin).create(LootContextParamSets.CHEST)) +
                listOf(ItemStack(PazItems.BRAIN.get(), brains)).filter { !it.isEmpty }
    }
    private fun tables(stack: ItemStack): List<ResourceLocation> = stack.tag?.getList(TABLES, 8)?.mapNotNull { ResourceLocation.tryParse(it.asString) } ?: emptyList()

    override fun isFoil(stack: ItemStack): Boolean = true
    override fun getName(stack: ItemStack): Component {
        val wave = waveOf(stack) ?: return super.getName(stack)
        val key = if (wave == WaveType.DEFAULT) (if (RaidLoot.MAIL_REWARD_DEFAULT_HARD in tables(stack)) "default_hard" else "default_easy") else wave.serializedName
        return Component.translatable("item.plantz.reward_letter", Component.translatable("event.plantz.zombie_raid.wave.$key"))
    }
    override fun use(level: Level, player: Player, hand: InteractionHand): InteractionResultHolder<ItemStack> {
        val stack = player.getItemInHand(hand)
        val tables = tables(stack)
        if (tables.isEmpty()) return InteractionResultHolder.pass(stack)
        if (level is ServerLevel) {
            for (t in tables) rollLoot(level, player.position(), t, waveOf(stack)?.brains?.random() ?: 0).forEach { level.addFreshEntity(ItemEntity(level, player.x, player.y, player.z, it)) }
            stack.shrink(1)
        }
        player.playSound(SoundEvents.UI_LOOM_SELECT_PATTERN, 1f, 1f)
        player.awardStat(Stats.ITEM_USED.get(this))
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide)
    }
}
