package joshxviii.plantz.client.gui

import joshxviii.plantz.almanac.AlmanacMenu
import joshxviii.plantz.almanac.AlmanacTab
import joshxviii.plantz.forge.PazNetwork
import joshxviii.plantz.pazResource
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.components.Tooltip
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen
import net.minecraft.network.chat.Component
import net.minecraft.sounds.SoundEvents
import net.minecraft.world.entity.player.Inventory

/** Port of upstream client/gui/almanac/{AlmanacMainScreen, AlmanacTabButton}.kt */
class AlmanacScreen(menu: AlmanacMenu, inventory: Inventory, title: Component) : AbstractContainerScreen<AlmanacMenu>(menu, inventory, title) {
    companion object {
        private const val W = 201; private const val H = 145
        private fun t(n: String) = pazResource("textures/gui/almanac/$n.png")
        private val BACKGROUND = t("background"); private val PAPER = t("paper_background"); private val PAPER_DETAILS = t("paper_details_background")
        private val INVENTORY = pazResource("textures/gui/letter/inventory.png")
        private val SLOT = t("plant_slot"); private val SLOT_SELECTED = t("plant_slot_selected")
        private val BACK = t("page_back"); private val FORWARD = t("page_forward")
        private val DETAILS = t("details_button"); private val DETAILS_HOVER = t("details_button_hover")
        private val TAB_ON = t("tab_selected"); private val TAB_OFF = t("tab_unselected")
    }
    private class TabButton(private val tab: AlmanacTab, x: Int, y: Int, action: OnPress, enabled: () -> Boolean) :
        PazButton(x + 8 + tab.ordinal * 18, y - 6, 16, 14, action, TAB_OFF, TAB_OFF, TAB_ON, enabled, sound = SoundEvents.BOOK_PAGE_TURN) {
        init { tooltip = Tooltip.create(Component.translatable("gui.plantz.almanac.tab.${tab.name.lowercase()}")) }
        override fun renderWidget(g: GuiGraphics, mx: Int, my: Int, partial: Float) { super.renderWidget(g, mx, my, partial); g.picture(tab.icon, x, y + if (isPressed()) 0 else 2, width, height) }
    }
    private lateinit var back: PazButton
    private lateinit var forward: PazButton
    private lateinit var details: PazButton
    private var lastSelected = -1
    private var skipRelease = false
    private var dragDetails = false
    private val seedTab get() = menu.tab == AlmanacTab.SEED_PACKETS.ordinal
    init { imageWidth = W; imageHeight = AlmanacMenu.INVENTORY_Y - 7 + 89 }

    private fun send(id: Int) = PazNetwork.toServer(PazNetwork.AlmanacButton(menu.containerId, id))
    private fun go(tab: Int, page: Int) = send(AlmanacMenu.navigationId(tab, page.coerceAtLeast(0)))
    override fun init() {
        super.init()
        AlmanacTab.entries.forEach { tab -> addRenderableWidget(TabButton(tab, leftPos, topPos, { go(tab.ordinal, 0) }) { tab.ordinal != menu.tab }) }
        fun page(x: Int, tex: net.minecraft.resources.ResourceLocation, action: () -> Unit) = addRenderableWidget(PazButton(x, topPos + H - 10, 18, 11, { action() }, tex, sound = SoundEvents.BOOK_PAGE_TURN))
        back = page(leftPos - 10, BACK) { go(menu.tab, menu.page - 1) }
        forward = page(leftPos + W - 8, FORWARD) { go(menu.tab, menu.page + 1) }
        details = addRenderableWidget(PazButton(leftPos + W - 21, topPos + 23, 12, 10, { menu.detailedView = !menu.detailedView; PlantProfile.scroll = 0f }, DETAILS, DETAILS_HOVER))
    }
    override fun removed() { super.removed(); PlantProfile.clear() }
    override fun containerTick() { super.containerTick(); if (menu.selected != lastSelected) { lastSelected = menu.selected; PlantProfile.scroll = 0f } }
    override fun renderLabels(g: GuiGraphics, mx: Int, my: Int) {}

    override fun mouseReleased(mx: Double, my: Double, button: Int): Boolean {
        dragDetails = false
        if (skipRelease) { skipRelease = false; return true }
        return super.mouseReleased(mx, my, button)
    }
    override fun mouseScrolled(mx: Double, my: Double, delta: Double): Boolean {
        if (menu.detailedView && seedTab && mx >= leftPos + W / 2) { PlantProfile.scrollBy((-delta * 9).toFloat()); return true }
        return super.mouseScrolled(mx, my, delta)
    }
    override fun mouseDragged(mx: Double, my: Double, button: Int, dx: Double, dy: Double): Boolean {
        if (dragDetails) { PlantProfile.scrollToMouse(my); return true }
        return super.mouseDragged(mx, my, button, dx, dy)
    }
    private var lastClick = 0L
    private var lastSlot = -1
    override fun mouseClicked(mx: Double, my: Double, button: Int): Boolean {
        if (menu.detailedView && seedTab && PlantProfile.overScrollTrack(mx, my)) { dragDetails = true; PlantProfile.scrollToMouse(my); return true }
        val slot = slotUnderMouse
        if (slot != null && slot.index < menu.plantCount && slot.isActive && menu.carried.isEmpty && !Screen.hasShiftDown()) {
            val now = net.minecraft.Util.getMillis()
            val double = slot.index == lastSlot && now - lastClick < 250
            lastClick = now; lastSlot = slot.index; skipRelease = true
            send((if (double && slot.hasItem()) AlmanacMenu.TAKE_BASE else AlmanacMenu.SELECT_BASE) + slot.index)
            return true
        }
        return super.mouseClicked(mx, my, button)
    }
    override fun render(g: GuiGraphics, mx: Int, my: Int, partial: Float) {
        back.visible = seedTab && menu.page > 0
        forward.visible = seedTab && menu.page < menu.pageCount - 1
        details.visible = seedTab
        renderBackground(g); super.render(g, mx, my, partial); renderTooltip(g, mx, my)
    }
    override fun renderBg(g: GuiGraphics, partial: Float, mx: Int, my: Int) {
        g.picture(BACKGROUND, leftPos, topPos, W, H)
        g.picture(if (menu.detailedView && seedTab) PAPER_DETAILS else PAPER, leftPos, topPos, W, H)
        g.picture(INVENTORY, leftPos + AlmanacMenu.INVENTORY_X - 8, topPos + AlmanacMenu.INVENTORY_Y - 7, 176, 89)
        if (!seedTab) return
        menu.slots.take(menu.plantCount).filter { it.isActive }.forEach { g.picture(if (it.index == menu.selected) SLOT_SELECTED else SLOT, leftPos + it.x - 2, topPos + it.y - 2, 20, 20) }
        menu.selectedType()?.let { PlantProfile.extractProfile(g, it, menu.selectedItem(), leftPos, topPos, W, H, menu.detailedView) }
    }
}
