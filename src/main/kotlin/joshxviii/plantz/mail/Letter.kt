package joshxviii.plantz.mail

import joshxviii.plantz.pazResource
import net.minecraft.ChatFormatting
import net.minecraft.nbt.CompoundTag
import net.minecraft.nbt.ListTag
import net.minecraft.nbt.StringTag
import net.minecraft.network.FriendlyByteBuf
import net.minecraft.network.chat.Component
import net.minecraft.resources.ResourceLocation
import net.minecraft.server.level.ServerPlayer
import net.minecraft.stats.Stats
import net.minecraft.world.InteractionHand
import net.minecraft.world.InteractionResultHolder
import net.minecraft.world.SimpleMenuProvider
import net.minecraft.world.entity.player.Player
import net.minecraft.world.item.Item
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.TooltipFlag
import net.minecraft.world.level.Level
import net.minecraftforge.network.NetworkHooks

enum class LetterBackground {
    DEFAULT, HEARTS, FANCY, TORN;
    val texture: ResourceLocation by lazy { pazResource("textures/gui/letter/background_${name.lowercase()}.png") }
    fun next() = entries[(ordinal + 1) % entries.size]
    companion object { fun of(i: Int) = entries.getOrElse(i) { DEFAULT } }
}

/** Upstream LetterDataComponent, kept in the stack's NBT under "plantz:letter". (Fonts are unused upstream so far.) */
data class LetterData(val background: LetterBackground = LetterBackground.DEFAULT, val item: ItemStack = ItemStack.EMPTY,
                      val pages: List<String> = emptyList(), val signed: Boolean = false, val author: String = "") {
    fun writeTo(stack: ItemStack) {
        stack.orCreateTag.put(TAG, CompoundTag().also { t ->
            t.putInt("background", background.ordinal); t.putBoolean("sealed", signed); t.putString("author", author)
            if (!item.isEmpty) t.put("item", item.save(CompoundTag()))
            t.put("pages", ListTag().also { l -> pages.forEach { l.add(StringTag.valueOf(it)) } })
        })
    }
    /** The attached item stays out: the server keeps its own. */
    fun write(b: FriendlyByteBuf) { b.writeVarInt(background.ordinal); b.writeBoolean(signed); b.writeCollection(pages) { buf, s -> buf.writeUtf(s, MAX_LENGTH) } }
    companion object {
        /** written on but not sealed yet */
        fun isOpen(stack: ItemStack): Boolean = stack.tag?.contains(TAG) == true && !of(stack).signed
        const val TAG = "plantz:letter"; const val MAX_PAGES = 100; const val MAX_LENGTH = 1024
        fun of(stack: ItemStack): LetterData {
            val t = stack.tag?.takeIf { it.contains(TAG) }?.getCompound(TAG) ?: return LetterData()
            return LetterData(LetterBackground.of(t.getInt("background")), if (t.contains("item")) ItemStack.of(t.getCompound("item")) else ItemStack.EMPTY,
                t.getList("pages", 8).map { it.asString }, t.getBoolean("sealed"), t.getString("author"))
        }
        fun read(b: FriendlyByteBuf): LetterData {
            val bg = LetterBackground.of(b.readVarInt()); val signed = b.readBoolean()
            val n = b.readVarInt(); if (n !in 0..MAX_PAGES) throw io.netty.handler.codec.DecoderException("Letter has too many pages: $n")
            return LetterData(bg, pages = List(n) { b.readUtf(MAX_LENGTH) }, signed = signed)
        }
    }
}

/** Port of upstream item/LetterItem.kt */
class LetterItem(properties: Properties) : Item(properties) {
    override fun use(level: Level, player: Player, hand: InteractionHand): InteractionResultHolder<ItemStack> {
        if (player is ServerPlayer) {
            val index = if (hand == InteractionHand.MAIN_HAND) 0 else 1
            NetworkHooks.openScreen(player, SimpleMenuProvider({ id, inv, _ -> LetterMenu(id, inv, index) }, Component.translatable("gui.plantz.letter"))) { it.writeVarInt(index) }
        }
        player.awardStat(Stats.ITEM_USED.get(this))
        return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide)
    }
    override fun appendHoverText(stack: ItemStack, level: Level?, lines: MutableList<Component>, flag: TooltipFlag) {
        val d = LetterData.of(stack)
        if (d.signed) lines.add(Component.translatable("component.plantz.letter.signed", d.author).withStyle(ChatFormatting.GRAY))
        if (!d.item.isEmpty) lines.add(Component.translatable("component.plantz.letter.item", d.item.hoverName, d.item.count).withStyle(ChatFormatting.GRAY))
    }
}
