package joshxviii.plantz.mail

import joshxviii.plantz.PazCriteria
import joshxviii.plantz.block.MailCollectionBoxEntity
import joshxviii.plantz.block.MailboxBlock
import joshxviii.plantz.block.MailboxBlockEntity
import joshxviii.plantz.block.MailboxState
import joshxviii.plantz.forge.PazNetwork
import net.minecraft.core.BlockPos
import net.minecraft.network.FriendlyByteBuf
import net.minecraft.network.chat.Component
import net.minecraft.resources.ResourceKey
import net.minecraft.server.level.ServerLevel
import net.minecraft.server.level.ServerPlayer
import net.minecraft.sounds.SoundEvents
import net.minecraft.sounds.SoundSource
import net.minecraft.world.Container
import net.minecraft.world.item.ItemStack
import net.minecraft.world.level.Level
import net.minecraftforge.network.NetworkHooks
import java.util.Locale

/** Upstream MailboxData: what the address list shows. */
class MailboxData(val pos: BlockPos, val color: Int, val name: Component) {
    fun write(b: FriendlyByteBuf) { b.writeBlockPos(pos); b.writeInt(color); b.writeComponent(name) }
    companion object { fun read(b: FriendlyByteBuf) = MailboxData(b.readBlockPos(), b.readInt(), b.readComponent()) }
}

enum class MailResult { SUCCESS, FAIL, FULL, DISCARDED }

/**
 * Port of upstream api/MailboxManager.kt: every mailbox whose chunk has been loaded since the server started, per dimension.
 * Upstream's mail queue for far-away boxes is left out: looking a box up loads its chunk, so upstream never gets to queue anything.
 */
object MailboxManager {
    private val boxes = HashMap<ResourceKey<Level>, MutableSet<BlockPos>>()
    fun clear() = boxes.clear()
    fun register(level: Level, pos: BlockPos) { if (!level.isClientSide) boxes.getOrPut(level.dimension()) { LinkedHashSet() }.add(pos.immutable()) }
    fun unregister(level: Level, pos: BlockPos) { if (!level.isClientSide) boxes[level.dimension()]?.remove(pos) }

    fun list(level: ServerLevel, near: BlockPos, except: BlockPos? = null): List<MailboxData> =
        boxes[level.dimension()].orEmpty().toList().filter { it != except }
            .mapNotNull { (level.getBlockEntity(it) as? MailboxBlockEntity)?.asData() }.sortedBy { it.pos.distSqr(near) }

    fun search(all: List<MailboxData>, text: String): List<MailboxData> =
        if (text.isEmpty()) all else text.lowercase(Locale.getDefault()).let { t -> all.filter { t in it.name.string.lowercase(Locale.getDefault()) } }

    /** upstream trySendStack; [stack] itself is left alone. */
    fun send(level: ServerLevel, stack: ItemStack, target: BlockPos): MailResult {
        if (stack.isEmpty) return MailResult.FAIL
        val box = level.getBlockEntity(target) as? MailboxBlockEntity ?: run { unregister(level, target); return MailResult.DISCARDED }
        if (!insert(box, stack.copy())) return MailResult.FULL
        box.setChanged()
        box.updateState(MailboxState.HAS_MAIL)
        return MailResult.SUCCESS
    }
    private fun insert(box: Container, stack: ItemStack): Boolean {
        val slots = 0 until box.containerSize
        val space = slots.sumOf { i -> box.getItem(i).let { if (it.isEmpty) stack.maxStackSize else if (ItemStack.isSameItemSameTags(it, stack)) it.maxStackSize - it.count else 0 } }
        if (space < stack.count) return false
        for (i in slots) {
            if (stack.isEmpty) break
            val there = box.getItem(i)
            if (there.isEmpty) box.setItem(i, stack.split(stack.maxStackSize))
            else if (ItemStack.isSameItemSameTags(there, stack)) { val n = minOf(there.maxStackSize - there.count, stack.count); there.grow(n); stack.shrink(n) }
        }
        return true
    }
}

class MailboxListMessage(val boxes: List<MailboxData>) {
    fun write(b: FriendlyByteBuf) = b.writeCollection(boxes) { buf, m -> m.write(buf) }
    companion object { fun read(b: FriendlyByteBuf) = MailboxListMessage(b.readList { MailboxData.read(it) }) }
}
class MailResponseMessage(val message: Component)

/** Upstream networking/{SendMailRequest, UpdateCollectionBox, UpdateLetter}Payload handlers. */
object MailNetwork {
    fun openMailbox(level: ServerLevel, player: ServerPlayer, box: MailboxBlockEntity) {
        val data = box.asData()
        NetworkHooks.openScreen(player, box) { data.write(it) }
        sendList(player, MailboxManager.list(level, box.blockPos, except = box.blockPos))
    }
    fun openCollectionBox(level: ServerLevel, player: ServerPlayer, box: MailCollectionBoxEntity) {
        NetworkHooks.openScreen(player, box) { box.openingData().write(it) }
        sendList(player, MailboxManager.list(level, box.blockPos))
    }
    private fun sendList(player: ServerPlayer, list: List<MailboxData>) {
        val menu = player.containerMenu as? AbstractMailboxMenu ?: return
        menu.available = list
        PazNetwork.sendTo(player, MailboxListMessage(list))
    }

    fun onSend(player: ServerPlayer, target: BlockPos) {
        val level = player.serverLevel()
        val menu = player.containerMenu as? MailboxMenu ?: return
        if (!menu.stillValid(player) || menu.available.none { it.pos == target } || level.getBlockEntity(menu.data.pos) !is MailboxBlockEntity) return
        val targetName = (level.getBlockEntity(target) as? MailboxBlockEntity)?.displayName
        val sent = MailboxManager.send(level, menu.mailSlot.item, target) == MailResult.SUCCESS
        if (sent) { menu.mailSlot.set(ItemStack.EMPTY); menu.broadcastChanges(); PazCriteria.SEND_MAIL.trigger(player) }
        level.playSound(null, menu.data.pos, if (sent) SoundEvents.UI_LOOM_SELECT_PATTERN else SoundEvents.BARREL_CLOSE, SoundSource.BLOCKS, 0.3f, 1.2f)
        val text = if (sent) Component.translatable("container.plantz.mailbox_success") else Component.translatable("container.plantz.mailbox_full", targetName ?: Component.translatable("item.plantz.mailbox"))
        PazNetwork.sendTo(player, MailResponseMessage(text.withStyle { it.withColor(if (sent) 0x00FF00 else 0xFF0000) }))
    }
    fun onSelect(player: ServerPlayer, target: BlockPos?) {
        val menu = player.containerMenu as? MailCollectionBoxMenu ?: return
        if (!menu.stillValid(player) || (target != null && menu.available.none { it.pos == target })) return
        val box = player.serverLevel().getBlockEntity(menu.data.pos) as? MailCollectionBoxEntity ?: return
        box.selectedMailbox = target
        box.setChanged()
    }
    fun onLetter(player: ServerPlayer, handIndex: Int, data: LetterData) {
        val menu = player.containerMenu
        if (menu is LetterMenu) { if (menu.handIndex != handIndex || !menu.stillValid(player)) return } else if (menu !== player.inventoryMenu) return
        val letter = player.getItemInHand(LetterMenu.handOf(handIndex))
        if (letter.item !is LetterItem) return
        val current = LetterData.of(letter)
        if (current.signed || data.pages.size > LetterData.MAX_PAGES || data.pages.any { it.length > LetterData.MAX_LENGTH }) return
        data.copy(item = current.item.copy(), author = if (data.signed) player.scoreboardName else current.author).writeTo(letter)
        player.inventory.setChanged()
        menu.broadcastChanges()
        if (menu !== player.inventoryMenu) player.inventoryMenu.broadcastChanges()
    }
}
