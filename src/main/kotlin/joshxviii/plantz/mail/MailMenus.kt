package joshxviii.plantz.mail

import joshxviii.plantz.item.PazItems
import net.minecraft.core.BlockPos
import net.minecraft.network.FriendlyByteBuf
import net.minecraft.network.chat.Component
import net.minecraft.world.Container
import net.minecraft.world.InteractionHand
import net.minecraft.world.SimpleContainer
import net.minecraft.world.entity.player.Inventory
import net.minecraft.world.entity.player.Player
import net.minecraft.world.inventory.AbstractContainerMenu
import net.minecraft.world.inventory.MenuType
import net.minecraft.world.inventory.Slot
import net.minecraft.world.item.DyeColor
import net.minecraft.world.item.ItemStack
import net.minecraftforge.common.extensions.IForgeMenuType
import net.minecraftforge.registries.DeferredRegister
import net.minecraftforge.registries.ForgeRegistries
import net.minecraftforge.registries.RegistryObject

/** Upstream PazMenus.kt. */
object PazMenus {
    val MENUS: DeferredRegister<MenuType<*>> = DeferredRegister.create(ForgeRegistries.MENU_TYPES, "plantz")
    val LETTER: RegistryObject<MenuType<LetterMenu>> = MENUS.register("letter") { menu { id, inv, b -> LetterMenu(id, inv, b.readVarInt()) } }
    val ALMANAC: RegistryObject<MenuType<joshxviii.plantz.almanac.AlmanacMenu>> = MENUS.register("almanac") {
        menu { id, inv, b -> joshxviii.plantz.almanac.AlmanacMenu(id, inv, b.readVarInt()) } }
    val MAILBOX: RegistryObject<MenuType<MailboxMenu>> = MENUS.register("mailbox") { menu { id, inv, b -> MailboxMenu(id, inv, MailboxData.read(b), SimpleContainer(5)) } }
    val COLLECTION_BOX: RegistryObject<MenuType<MailCollectionBoxMenu>> = MENUS.register("collection_box") {
        menu { id, inv, b -> MailCollectionBoxMenu(id, inv, MailCollectionBoxData.read(b), SimpleContainer(10)) } }

    val TIME_MACHINE: RegistryObject<MenuType<joshxviii.plantz.timemachine.TimeMachineMenu>> = MENUS.register("time_machine") {
        menu { id, inv, _ -> joshxviii.plantz.timemachine.TimeMachineMenu(id, inv) } }

    /** Written out as an object: a lambda for Forge's IContainerFactory gets the wrong method name in the finished jar (screens silently don't open). */
    private fun <T : AbstractContainerMenu> menu(make: (Int, Inventory, FriendlyByteBuf) -> T): MenuType<T> =
        IForgeMenuType.create(object : net.minecraftforge.network.IContainerFactory<T> { override fun create(id: Int, inv: Inventory, data: FriendlyByteBuf): T = make(id, inv, data) })

    /** 26.x addStandardInventorySlots */
    fun standardSlots(inventory: Inventory, x: Int, y: Int, slot: (Int, Int, Int) -> Unit) {
        for (row in 0..2) for (col in 0..8) slot(col + row * 9 + 9, x + col * 18, y + row * 18)
        for (col in 0..8) slot(col, x + col * 18, y + 58)
    }
}

/** upstream Utils.mailboxColor: the dye's colour, a bit brighter */
fun DyeColor.mailboxColor(): Int {
    val (r, g, b) = textureDiffuseColors.map { it }
    val v = maxOf(r, g, b).coerceAtLeast(0.001f)
    val k = (v * 1.2f).coerceIn(0.25f, 1f) / v
    fun c(f: Float) = (f * k * 255f).toInt().coerceIn(0, 255)
    return 0xFF000000.toInt() or (c(r) shl 16) or (c(g) shl 8) or c(b)
}

class MailCollectionBoxData(val pos: BlockPos, val name: Component, val selected: BlockPos?) {
    fun write(b: FriendlyByteBuf) { b.writeBlockPos(pos); b.writeComponent(name); b.writeNullable(selected) { buf, p -> buf.writeBlockPos(p) } }
    companion object { fun read(b: FriendlyByteBuf) = MailCollectionBoxData(b.readBlockPos(), b.readComponent(), b.readNullable { it.readBlockPos() }) }
}

/** Upstream inventory/AbstractMailboxMenu.kt: a menu with an address list the client can search. */
abstract class AbstractMailboxMenu(type: MenuType<*>, id: Int, protected val inventory: Inventory, val container: Container) : AbstractContainerMenu(type, id) {
    var selected: BlockPos? = null
    var onChanged: () -> Unit = {}
    var filtered: List<MailboxData> = emptyList(); private set
    var available: List<MailboxData> = emptyList(); set(v) { field = v; refilter() }
    var search: String = ""; set(v) { field = v; refilter() }
    var response: Component = Component.empty()
    var responseTime = 0
    init { container.startOpen(inventory.player) }
    private fun refilter() { filtered = MailboxManager.search(available, search); onChanged() }
    protected fun playerSlots() = PazMenus.standardSlots(inventory, 8, 98) { i, x, y -> addSlot(Slot(inventory, i, x, y)) }
    override fun stillValid(player: Player): Boolean = container.stillValid(player)
    override fun removed(player: Player) { super.removed(player); container.stopOpen(player) }
    protected fun moveBetween(own: Int, index: Int): ItemStack {
        val slot = slots.getOrNull(index)?.takeIf { it.hasItem() } ?: return ItemStack.EMPTY
        val stack = slot.item; val before = stack.copy()
        if (!(if (index < own) moveItemStackTo(stack, own, slots.size, true) else moveItemStackTo(stack, 0, own, false))) return ItemStack.EMPTY
        if (stack.isEmpty) slot.setByPlayer(ItemStack.EMPTY) else slot.setChanged()
        return before
    }
}

/** Upstream inventory/MailboxMenu.kt: one slot for what you want to send. */
class MailboxMenu(id: Int, inventory: Inventory, val data: MailboxData, box: Container) : AbstractMailboxMenu(PazMenus.MAILBOX.get(), id, inventory, box) {
    private val input = object : SimpleContainer(1) { override fun setChanged() { super.setChanged(); slotsChanged(this) } }
    val mailSlot: Slot = addSlot(Slot(input, 0, 20, 32))
    init { playerSlots() }
    override fun quickMoveStack(player: Player, index: Int): ItemStack = moveBetween(1, index)
    override fun removed(player: Player) { super.removed(player); clearContainer(player, input) }
}

/** Upstream inventory/MailCollectionBoxMenu.kt */
class MailCollectionBoxMenu(id: Int, inventory: Inventory, val data: MailCollectionBoxData, box: Container) : AbstractMailboxMenu(PazMenus.COLLECTION_BOX.get(), id, inventory, box) {
    init {
        selected = data.selected
        for (i in 0 until 10) addSlot(Slot(box, i, 31 + i % 5 * 18, 17 + i / 5 * 18))
        playerSlots()
    }
    override fun quickMoveStack(player: Player, index: Int): ItemStack = moveBetween(10, index)
}

/** Upstream inventory/LetterMenu.kt: the letter in your hand, with one attached item. */
class LetterMenu(id: Int, private val inventory: Inventory, val handIndex: Int) : AbstractContainerMenu(PazMenus.LETTER.get(), id) {
    companion object { fun handOf(i: Int): InteractionHand = if (i == 0) InteractionHand.MAIN_HAND else InteractionHand.OFF_HAND }
    val hand = handOf(handIndex)
    private val heldSlot = if (hand == InteractionHand.MAIN_HAND) inventory.selected else 40
    val letter: ItemStack get() = inventory.player.getItemInHand(hand).takeIf { it.`is`(PazItems.LETTER.get()) } ?: ItemStack.EMPTY
    val data: LetterData get() = LetterData.of(letter)
    val editable: Boolean get() = !data.signed
    private var loading = true
    private val input = object : SimpleContainer(1) { override fun setChanged() { super.setChanged(); if (!loading) store() } }
    val attachment: Slot = addSlot(object : Slot(input, 0, 197, 108) {
        override fun mayPlace(stack: ItemStack): Boolean = editable && !stack.`is`(PazItems.LETTER.get())
        override fun getMaxStackSize(): Int = 1
        override fun isActive(): Boolean = editable || hasItem()
    })
    init {
        PazMenus.standardSlots(inventory, 59, 141) { i, x, y -> addSlot(object : Slot(inventory, i, x, y) {
            override fun mayPlace(stack: ItemStack): Boolean = i != heldSlot
            override fun mayPickup(player: Player): Boolean = i != heldSlot
        }) }
        input.setItem(0, data.item.copy())
        loading = false
    }
    override fun stillValid(player: Player): Boolean = !letter.isEmpty
    private fun store() {
        val stack = letter; if (stack.isEmpty) return
        val current = data
        if (current.signed && !attachment.item.isEmpty) return
        current.copy(item = attachment.item.copy()).writeTo(stack)
        inventory.setChanged()
    }
    override fun quickMoveStack(player: Player, index: Int): ItemStack {
        val slot = slots.getOrNull(index)?.takeIf { it.hasItem() && it.mayPickup(player) } ?: return ItemStack.EMPTY
        val stack = slot.item; val before = stack.copy()
        val moved = when {
            index == 0 -> moveItemStackTo(stack, 1, slots.size, true)
            attachment.mayPlace(stack) && attachment.item.isEmpty -> moveItemStackTo(stack, 0, 1, false)
            index < 28 -> moveItemStackTo(stack, 28, 37, false)
            else -> moveItemStackTo(stack, 1, 28, false)
        }
        if (!moved) return ItemStack.EMPTY
        if (stack.isEmpty) slot.setByPlayer(ItemStack.EMPTY) else slot.setChanged()
        slot.onTake(player, stack)
        return before
    }
}
