package joshxviii.plantz.almanac

import joshxviii.plantz.item.PazItems
import joshxviii.plantz.item.SeedPacketItem
import joshxviii.plantz.mail.LetterMenu
import joshxviii.plantz.mail.PazMenus
import joshxviii.plantz.pazResource
import net.minecraft.ChatFormatting
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.core.registries.Registries
import net.minecraft.nbt.CompoundTag
import net.minecraft.nbt.ListTag
import net.minecraft.network.chat.Component
import net.minecraft.resources.ResourceLocation
import net.minecraft.server.MinecraftServer
import net.minecraft.server.level.ServerPlayer
import net.minecraft.sounds.SoundEvents
import net.minecraft.stats.Stats
import net.minecraft.tags.TagKey
import net.minecraft.world.InteractionHand
import net.minecraft.world.InteractionResultHolder
import net.minecraft.world.SimpleContainer
import net.minecraft.world.SimpleMenuProvider
import net.minecraft.world.entity.EntityType
import net.minecraft.world.entity.player.Inventory
import net.minecraft.world.entity.player.Player
import net.minecraft.world.inventory.AbstractContainerMenu
import net.minecraft.world.inventory.DataSlot
import net.minecraft.world.inventory.Slot
import net.minecraft.world.item.Item
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.TooltipFlag
import net.minecraft.world.level.Level
import net.minecraft.world.level.saveddata.SavedData
import net.minecraftforge.network.NetworkHooks
import java.util.UUID

enum class AlmanacTab(icon: String) {
    SEED_PACKETS("plant"), ZOMBIES("zombie"), INFO("info"); // the last two are still empty in 1.5.2
    val icon: ResourceLocation = pazResource("textures/gui/almanac/tab_icon_$icon.png")
}

/** Port of upstream api/AlmanacManager.kt: every player's collection is kept with the world, not in the book. */
class AlmanacManager : SavedData() {
    private val players = HashMap<UUID, List<ItemStack>>()
    fun get(player: UUID): List<ItemStack> = players[player] ?: emptyList()
    fun set(player: UUID, packets: List<ItemStack>) { players[player] = packets; setDirty() }
    override fun save(tag: CompoundTag): CompoundTag = tag.also { t ->
        t.put("almanacs", ListTag().also { l -> players.forEach { (id, packets) -> l.add(CompoundTag().also { c ->
            c.putUUID("player", id)
            c.put("seed_packets", ListTag().also { s -> packets.forEach { p -> s.add(p.save(CompoundTag())) } })
        }) } })
    }
    companion object {
        fun of(server: MinecraftServer): AlmanacManager = server.overworld().dataStorage.computeIfAbsent({ t -> AlmanacManager().also { m ->
            t.getList("almanacs", 10).forEach { c -> c as CompoundTag
                m.players[c.getUUID("player")] = c.getList("seed_packets", 10).map { ItemStack.of(it as CompoundTag) }.filter { !it.isEmpty } }
        } }, ::AlmanacManager, "plantz_almanacs")
    }
}

/** Upstream AlmanacDataComponent, kept in the stack's NBT under "plantz:almanac". */
data class AlmanacData(val tab: Int = 0, val page: Int = 0, val owner: UUID? = null, val ownerName: String = "") {
    fun writeTo(stack: ItemStack) = stack.orCreateTag.put(TAG, CompoundTag().also { t ->
        t.putInt("tab", tab); t.putInt("page", page); owner?.let { t.putUUID("owner", it) }; t.putString("owner_name", ownerName) })
    companion object {
        const val TAG = "plantz:almanac"
        fun of(stack: ItemStack): AlmanacData {
            val t = stack.tag?.takeIf { it.contains(TAG) }?.getCompound(TAG) ?: return AlmanacData()
            return AlmanacData(t.getInt("tab"), t.getInt("page"), if (t.hasUUID("owner")) t.getUUID("owner") else null, t.getString("owner_name"))
        }
    }
}

/** Port of upstream item/AlmanacItem.kt */
class AlmanacItem(properties: Properties) : Item(properties) {
    override fun use(level: Level, player: Player, hand: InteractionHand): InteractionResultHolder<ItemStack> {
        val stack = player.getItemInHand(hand)
        if (player is ServerPlayer) {
            val data = AlmanacData.of(stack)
            if (data.owner == null || (data.owner == player.uuid && data.ownerName != player.gameProfile.name)) data.copy(owner = player.uuid, ownerName = player.gameProfile.name).writeTo(stack)
            val index = if (hand == InteractionHand.MAIN_HAND) 0 else 1
            NetworkHooks.openScreen(player, SimpleMenuProvider({ id, inv, _ -> AlmanacMenu(id, inv, index) }, Component.translatable("gui.plantz.almanac"))) { it.writeVarInt(index) }
        }
        player.playSound(SoundEvents.BOOK_PAGE_TURN, 1f, 1f)
        player.awardStat(Stats.ITEM_USED.get(this))
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide)
    }
    override fun onCraftedBy(stack: ItemStack, level: Level, player: Player) {
        super.onCraftedBy(stack, level, player)
        AlmanacData.of(stack).copy(owner = player.uuid, ownerName = player.gameProfile.name).writeTo(stack)
    }
    override fun appendHoverText(stack: ItemStack, level: Level?, lines: MutableList<Component>, flag: TooltipFlag) {
        val d = AlmanacData.of(stack)
        if (d.owner != null && d.ownerName.isNotEmpty()) lines.add(Component.translatable("component.plantz.almanac", d.ownerName).withStyle(ChatFormatting.DARK_GRAY))
    }
}

/** Port of upstream inventory/AlmanacMenu.kt */
class AlmanacMenu(id: Int, private val inventory: Inventory, handIndex: Int) : AbstractContainerMenu(PazMenus.ALMANAC.get(), id) {
    companion object {
        const val COLUMNS = 3; const val ROWS = 5; const val SLOTS_PER_PAGE = COLUMNS * ROWS
        const val SELECT_BASE = 1 shl 16; const val TAKE_BASE = 1 shl 17
        const val INVENTORY_X = 20; const val INVENTORY_Y = 153
        val ENTRIES: TagKey<EntityType<*>> = TagKey.create(Registries.ENTITY_TYPE, pazResource("almanac_entries"))
        private const val MASK_BITS = 0x7FFF
        fun pageCount(tab: Int, plants: Int): Int = if (tab == AlmanacTab.SEED_PACKETS.ordinal) maxOf(1, (plants + SLOTS_PER_PAGE - 1) / SLOTS_PER_PAGE) else 1
        fun navigationId(tab: Int, page: Int): Int = tab * 256 + page
        fun slotX(i: Int): Int = 17 + i % SLOTS_PER_PAGE % COLUMNS * 27
        fun slotY(i: Int): Int = 15 + i % SLOTS_PER_PAGE / COLUMNS * 24
    }
    var detailedView = false
    private val hand = LetterMenu.handOf(handIndex)
    private val heldSlot = if (hand == InteractionHand.MAIN_HAND) inventory.selected else 40
    val plantTypes: List<EntityType<*>> = BuiltInRegistries.ENTITY_TYPE.getTagOrEmpty(ENTRIES).map { it.value() }
    val plantCount: Int = plantTypes.size
    private val stack: ItemStack get() = inventory.player.getItemInHand(hand).takeIf { it.`is`(PazItems.ALMANAC.get()) } ?: ItemStack.EMPTY
    private val ownerId: UUID = AlmanacData.of(stack).owner ?: inventory.player.uuid
    val readOnly: Boolean = ownerId != inventory.player.uuid
    private val serverPlayer = inventory.player as? ServerPlayer

    // region data shared with the screen
    private val tabData = addDataSlot(DataSlot.standalone())
    private val pageData = addDataSlot(DataSlot.standalone())
    private val selectedData = addDataSlot(DataSlot.standalone())
    val tab: Int get() = tabData.get()
    val page: Int get() = pageData.get()
    val selected: Int get() = selectedData.get()
    val pageCount: Int get() = pageCount(tab, plantCount)

    // endregion

    private var loading = true
    private val collection = object : SimpleContainer(plantCount) { override fun setChanged() { super.setChanged(); if (!loading) save() } }
    inner class PlantSlot(private val plant: Int) : Slot(collection, plant, slotX(plant), slotY(plant)) {
        override fun mayPlace(stack: ItemStack): Boolean = !readOnly && plantTypes.getOrNull(plant) == typeOf(stack)
        override fun mayPickup(player: Player): Boolean = !readOnly
        override fun set(stack: ItemStack) { super.set(stack); if (!stack.isEmpty && !loading) selectedData.set(plant) }
        override fun getMaxStackSize(): Int = 1
        override fun isActive(): Boolean = tab == AlmanacTab.SEED_PACKETS.ordinal && plant / SLOTS_PER_PAGE == page
    }
    init {
        val data = AlmanacData.of(stack)
        tabData.set(data.tab.coerceIn(0, AlmanacTab.entries.lastIndex))
        pageData.set(data.page.coerceIn(0, pageCount - 1))
        for (i in 0 until plantCount) addSlot(PlantSlot(i))
        PazMenus.standardSlots(inventory, INVENTORY_X, INVENTORY_Y) { i, x, y -> addSlot(object : Slot(inventory, i, x, y) {
            override fun mayPlace(stack: ItemStack): Boolean = i != heldSlot
            override fun mayPickup(player: Player): Boolean = i != heldSlot
        }) }
        serverPlayer?.let { p ->
            for (packet in AlmanacManager.of(p.server).get(ownerId)) plantTypes.indexOf(typeOf(packet)).let { if (it >= 0) collection.setItem(it, packet.copy()) }
        }
        loading = false
    }
    override fun canTakeItemForPickAll(stack: ItemStack, slot: Slot): Boolean = slot !is PlantSlot
    private fun typeOf(stack: ItemStack): EntityType<*>? = if (stack.`is`(PazItems.SEED_PACKET.get())) SeedPacketItem.typeFromStack(stack) else null
    fun selectedType(): EntityType<*>? = plantTypes.getOrNull(selected)
    fun selectedItem(): ItemStack = if (selected in 0 until plantCount) collection.getItem(selected) else ItemStack.EMPTY

    private fun save() {
        val player = serverPlayer ?: return
        AlmanacManager.of(player.server).set(ownerId, (0 until plantCount).map { collection.getItem(it).copy() }.filter { !it.isEmpty })
    }
    private fun setTabAndPage(newTab: Int, newPage: Int) {
        val t = newTab.coerceIn(0, AlmanacTab.entries.lastIndex); val p = newPage.coerceIn(0, pageCount(t, plantCount) - 1)
        tabData.set(t); pageData.set(p)
        if (stack.isEmpty || serverPlayer == null) return
        val data = AlmanacData.of(stack)
        if (data.tab != t || data.page != p) { data.copy(tab = t, page = p).writeTo(stack); inventory.setChanged() }
    }
    /** Sent by the screen (own packet: vanilla's button packet only carries a byte in 1.20.1). */
    fun onButton(id: Int) {
        when {
            id < 0 -> return
            id >= TAKE_BASE -> {
                val slot = slots.getOrNull(id - TAKE_BASE) as? PlantSlot ?: return
                if (readOnly || !carried.isEmpty || !slot.hasItem() || !slot.isActive) return
                carried = slot.item.copy(); slot.set(ItemStack.EMPTY)
            }
            id >= SELECT_BASE -> if (id - SELECT_BASE in 0 until plantCount) selectedData.set(id - SELECT_BASE)
            else -> setTabAndPage(id / 256, id % 256)
        }
        broadcastChanges()
    }
    override fun stillValid(player: Player): Boolean = !stack.isEmpty

    /** Shift-click puts a packet in its slot, if that is still empty. */
    private fun tryInsert(stack: ItemStack): Boolean {
        val index = plantTypes.indexOf(typeOf(stack) ?: return false)
        if (index < 0 || !collection.getItem(index).isEmpty) return false
        collection.setItem(index, stack.copyWithCount(1))
        stack.shrink(1)
        selectedData.set(index)
        setTabAndPage(AlmanacTab.SEED_PACKETS.ordinal, index / SLOTS_PER_PAGE)
        return true
    }
    override fun quickMoveStack(player: Player, index: Int): ItemStack {
        val slot = slots.getOrNull(index)?.takeIf { it.hasItem() && it.mayPickup(player) } ?: return ItemStack.EMPTY
        val stack = slot.item; val before = stack.copy()
        val moved = when {
            index < plantCount -> moveItemStackTo(stack, plantCount, slots.size, true)
            !readOnly && tryInsert(stack) -> { // one packet per click
                if (stack.isEmpty) slot.setByPlayer(ItemStack.EMPTY) else slot.setChanged()
                return ItemStack.EMPTY
            }
            index < plantCount + 27 -> moveItemStackTo(stack, plantCount + 27, slots.size, false)
            else -> moveItemStackTo(stack, plantCount, plantCount + 27, false)
        }
        if (!moved) return ItemStack.EMPTY
        if (stack.isEmpty) slot.setByPlayer(ItemStack.EMPTY) else slot.setChanged()
        return before
    }
}
