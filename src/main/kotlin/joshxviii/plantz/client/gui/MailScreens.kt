package joshxviii.plantz.client.gui

import joshxviii.plantz.forge.PazNetwork
import joshxviii.plantz.mail.*
import joshxviii.plantz.pazResource
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.Font
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.components.AbstractWidget
import net.minecraft.client.gui.components.Button
import net.minecraft.client.gui.components.EditBox
import net.minecraft.client.gui.components.MultilineTextField
import net.minecraft.client.gui.components.Tooltip
import net.minecraft.client.gui.components.Whence
import net.minecraft.client.gui.narration.NarrationElementOutput
import net.minecraft.client.gui.screens.ConfirmScreen
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen
import net.minecraft.network.chat.CommonComponents
import net.minecraft.network.chat.Component
import net.minecraft.util.Mth
import net.minecraft.world.entity.player.Inventory

private val SCROLLER = pazResource("textures/gui/mailbox/scroller.png")
private val SCROLLER_DISABLED = pazResource("textures/gui/mailbox/scroller_disabled.png")
private fun coords(m: MailboxData) = Component.translatable("container.plantz.mailbox_coords", m.pos.x, m.pos.y, m.pos.z)

/** Shared by the mailbox and the collection box: search field, address list, scroll bar. */
abstract class AddressListScreen<M : AbstractMailboxMenu>(menu: M, inventory: Inventory, title: Component, private val visibleRows: Int,
    private val barTop: Int, private val barTravel: Int) : AbstractContainerScreen<M>(menu, inventory, title) {
    protected lateinit var search: EditBox
    private val rows = mutableListOf<AbstractWidget>()
    private var scroll = 0f
    private var dragging = false
    private var first = 0
    init { imageWidth = 176; imageHeight = 180 }
    protected abstract fun row(box: MailboxData, i: Int): AbstractWidget
    protected abstract fun searchPos(): Pair<Int, Int>
    private val hidden get() = (menu.filtered.size - visibleRows).coerceAtLeast(0)
    protected val noRows get() = rows.isEmpty()

    override fun init() {
        super.init()
        val old = if (::search.isInitialized) search.value else menu.search
        val (x, y) = searchPos()
        search = addRenderableWidget(searchBox(font, leftPos + x, topPos + y) { menu.search = it; scroll = 0f; first = 0; rebuild() })
        menu.onChanged = { showSelected(); rebuild() }
        if (old.isNotEmpty()) search.value = old
        showSelected(); rebuild()
    }
    protected fun rebuild() {
        first = first.coerceIn(0, hidden)
        rows.forEach { removeWidget(it) }; rows.clear()
        menu.filtered.drop(first).take(visibleRows).forEachIndexed { i, box -> rows += addRenderableWidget(row(box, i)) }
    }
    protected fun toggle(box: MailboxData) { menu.selected = if (menu.selected == box.pos) null else box.pos; onSelected(); rebuild() }
    protected open fun onSelected() {}
    protected fun showSelected() {
        val i = menu.filtered.indexOfFirst { it.pos == menu.selected }
        if (i < 0 || i in first until first + visibleRows) return
        first = i.coerceIn(0, hidden); scroll = if (hidden > 0) first.toFloat() / hidden else 0f
    }
    private fun scrollTo(v: Float) { scroll = Mth.clamp(v, 0f, 1f); val f = (scroll * hidden + 0.5f).toInt(); if (f != first) { first = f; rebuild() } }

    override fun render(g: GuiGraphics, mx: Int, my: Int, partial: Float) { renderBackground(g); super.render(g, mx, my, partial); renderTooltip(g, mx, my) }
    protected fun drawScroller(g: GuiGraphics) = g.picture(if (hidden > 0) SCROLLER else SCROLLER_DISABLED, leftPos + 152, topPos + barTop + (barTravel * scroll).toInt(), 12, 15)
    override fun mouseClicked(mx: Double, my: Double, button: Int): Boolean {
        if (hidden > 0 && mx >= leftPos + 152 && mx < leftPos + 164 && my >= topPos + barTop && my < topPos + barTop + barTravel + 15) {
            dragging = true; scrollTo(((my - topPos - barTop - 7.5) / barTravel).toFloat()); return true }
        return super.mouseClicked(mx, my, button)
    }
    override fun mouseDragged(mx: Double, my: Double, button: Int, dx: Double, dy: Double): Boolean {
        if (!dragging) return super.mouseDragged(mx, my, button, dx, dy)
        scrollTo(((my - topPos - barTop - 7.5) / barTravel).toFloat()); return true
    }
    override fun mouseReleased(mx: Double, my: Double, button: Int): Boolean { dragging = false; return super.mouseReleased(mx, my, button) }
    override fun mouseScrolled(mx: Double, my: Double, delta: Double): Boolean { if (hidden > 0) scrollTo(scroll - delta.toFloat() / hidden); return true }
    override fun keyPressed(key: Int, scan: Int, mods: Int): Boolean = when {
        key == 256 -> { minecraft!!.player!!.closeContainer(); true }
        search.keyPressed(key, scan, mods) || search.canConsumeInput() -> true
        else -> super.keyPressed(key, scan, mods)
    }
    override fun containerTick() { super.containerTick(); search.tick(); if (menu.responseTime > 0) menu.responseTime-- }
}

/** Port of upstream client/gui/MailboxScreen.kt */
class MailboxScreen(menu: MailboxMenu, inventory: Inventory, title: Component) : AddressListScreen<MailboxMenu>(menu, inventory, title, 4, 28, 41) {
    companion object {
        private val BACKGROUND = pazResource("textures/gui/mailbox/background.png")
        private fun t(n: String) = pazResource("textures/gui/mailbox/$n.png")
        private val ADDRESS = t("address"); private val ADDRESS_HOVER = t("address_highlighted"); private val ADDRESS_SELECTED = t("address_selected")
        private val SEND = t("send_button"); private val SEND_HOVER = t("send_button_hover"); private val SEND_PRESS = t("send_button_press")
        private const val LABEL = 0x88000000.toInt()
    }
    private val color get() = menu.data.color
    override fun searchPos() = 54 to 17
    private class AddressButton(private val box: MailboxData, x: Int, y: Int, tint: Int, action: OnPress, enabled: () -> Boolean) :
        PazButton(x, y, 97, 14, action, ADDRESS, ADDRESS_HOVER, ADDRESS_SELECTED, enabled, { true }, box.name, addRgb(tint, 0x333333)) {
        init { tooltip = Tooltip.create(coords(box)) }
        override fun renderWidget(g: GuiGraphics, mx: Int, my: Int, partial: Float) {
            super.renderWidget(g, mx, my, partial)
            g.outlineText(Minecraft.getInstance().font, Component.literal("●"), x + width - 8 + if (isPressed()) 1 else 0, y + 3, box.color, mulRgb(box.color, 0x444444))
        }
    }
    override fun row(box: MailboxData, i: Int): AbstractWidget = AddressButton(box, leftPos + 52, topPos + 28 + i * 14, color, { toggle(box) }) { menu.selected != box.pos }
    override fun init() {
        super.init()
        val ready = { menu.mailSlot.hasItem() && menu.selected != null }
        addRenderableWidget(PazButton(leftPos + 18, topPos + 55, 20, 14, { menu.selected?.let { PazNetwork.toServer(PazNetwork.SendMail(it)) } }, SEND, SEND_HOVER, SEND_PRESS, ready, color = color))
    }
    override fun renderLabels(g: GuiGraphics, mx: Int, my: Int) {
        g.drawString(font, title, titleLabelX, titleLabelY, LABEL, false)
        g.drawString(font, playerInventoryTitle, inventoryLabelX, imageHeight - 94, LABEL, false)
    }
    override fun renderBg(g: GuiGraphics, partial: Float, mx: Int, my: Int) {
        g.picture(BACKGROUND, leftPos, topPos, imageWidth, imageHeight, 256, 256, color)
        drawScroller(g)
        if (noRows) g.drawWordWrap(font, Component.translatable("container.plantz.no_address"), leftPos + 53, topPos + 29, 96, 0x777777)
    }
    override fun render(g: GuiGraphics, mx: Int, my: Int, partial: Float) {
        super.render(g, mx, my, partial)
        if (menu.responseTime <= 0) return
        g.fill(leftPos - 1, topPos - 17, leftPos + 177, topPos, mulRgb(color, 0x555555))
        g.outlineText(font, menu.response, leftPos + 88 - font.width(menu.response) / 2, topPos - 12, menu.response.style.color?.value ?: 0xFFFFFF)
    }
}

/** Port of upstream client/gui/MailCollectionBoxScreen.kt */
class MailCollectionBoxScreen(menu: MailCollectionBoxMenu, inventory: Inventory, title: Component) : AddressListScreen<MailCollectionBoxMenu>(menu, inventory, title, 8, 17, 52) {
    companion object {
        private fun t(n: String) = pazResource("textures/gui/mail_collection_box/$n.png")
        private val BACKGROUND = t("background"); private val TITLE = t("title_selected")
        private val OFF = t("unselected"); private val HOVER = t("highlighted"); private val ON = t("selected")
    }
    override fun searchPos() = 28 to 59
    private class MiniButton(private val box: MailboxData, x: Int, y: Int, action: OnPress, enabled: () -> Boolean) : PazButton(x, y, 8, 8, action, OFF, HOVER, ON, enabled, { true }) {
        init { tooltip = Tooltip.create(Component.translatable("container.plantz.mailbox_coords_mini", box.name.copy().withStyle { it.withColor(box.color and 0xFFFFFF) }, coords(box))) }
        override fun renderWidget(g: GuiGraphics, mx: Int, my: Int, partial: Float) {
            super.renderWidget(g, mx, my, partial)
            g.outlineText(Minecraft.getInstance().font, Component.literal("•"), x + width - 5, y, box.color, mulRgb(box.color, 0x444444))
        }
    }
    override fun row(box: MailboxData, i: Int): AbstractWidget = MiniButton(box, leftPos + 140, topPos + 19 + i * 8, { toggle(box) }) { menu.selected != box.pos }
    override fun onSelected() { PazNetwork.toServer(PazNetwork.SelectMailbox(menu.selected)) }
    override fun renderLabels(g: GuiGraphics, mx: Int, my: Int) {
        g.drawString(font, title, titleLabelX, titleLabelY, 0x404040, false)
        g.drawString(font, playerInventoryTitle, inventoryLabelX, imageHeight - 94, 0x404040, false)
    }
    override fun renderBg(g: GuiGraphics, partial: Float, mx: Int, my: Int) {
        g.picture(BACKGROUND, leftPos, topPos, imageWidth, imageHeight, 256, 256)
        drawScroller(g)
        val chosen = menu.available.find { it.pos == menu.selected }
        if (chosen != null) {
            val c = addRgb(chosen.color, 0x333333)
            g.picture(TITLE, leftPos + 24, topPos + 70, 101, 14, color = c)
            val line = Component.translatable("chat.square_brackets", coords(chosen))
            g.drawString(font, line, leftPos + 75 - font.width(line) / 2, topPos + 73, mulRgb(c, 0x777777), false)
        } else if (menu.available.isEmpty()) Component.translatable("container.plantz.no_address").let { g.drawString(font, it, leftPos + 75 - font.width(it) / 2, topPos + 73, 0x777777, false) }
    }
}

/** A plain multi-line text field (1.20.1's MultiLineEditBox can't do dark text without a frame). */
private class PageEditor(private val font: Font, x: Int, y: Int, w: Int, h: Int, private val maxLines: Int, text: String, private val onChange: (String) -> Unit) :
    AbstractWidget(x, y, w, h, CommonComponents.EMPTY) {
    private class Field(font: Font, w: Int) : MultilineTextField(font, w) {
        fun lines(): List<IntRange> = iterateLines().map { it.beginIndex() until it.endIndex() }
        fun selection(): IntRange? = if (hasSelection()) selected.let { it.beginIndex() until it.endIndex() } else null
    }
    private val field = Field(font, w - 8)
    private var good = text
    private var ticks = 0
    init {
        field.setCharacterLimit(LetterData.MAX_LENGTH)
        field.setValue(text)
        field.setValueListener { v -> if (field.lines().size > maxLines) { val back = good; field.setValue(back) } else { good = v; onChange(v) } }
    }
    fun tick() { ticks++ }
    override fun renderWidget(g: GuiGraphics, mx: Int, my: Int, partial: Float) {
        val value = field.value(); val left = x + 4; val sel = field.selection()
        field.lines().forEachIndexed { i, r ->
            val ly = y + 4 + i * 9
            if (sel != null) {
                val a = maxOf(sel.first, r.first); val b = minOf(sel.last + 1, r.last + 1)
                if (a < b) g.fill(left + font.width(value.substring(r.first, a)), ly - 1, left + font.width(value.substring(r.first, b)), ly + 9, 0x603A6EA5)
            }
            g.drawString(font, value.substring(r.first, r.last + 1), left, ly, 0xFF000000.toInt(), false)
            if (isFocused && ticks / 6 % 2 == 0 && i == field.lineAtCursor) {
                val cx = left + font.width(value.substring(r.first, field.cursor().coerceIn(r.first, r.last + 1)))
                g.fill(cx, ly - 1, cx + 1, ly + 9, 0xFF000000.toInt())
            }
        }
    }
    private fun seek(mx: Double, my: Double) = field.seekCursorToPoint(mx - x - 4, my - y - 4)
    override fun mouseClicked(mx: Double, my: Double, button: Int): Boolean {
        if (button != 0 || !isMouseOver(mx, my)) return false
        field.setSelecting(Screen.hasShiftDown()); seek(mx, my); return true
    }
    override fun mouseDragged(mx: Double, my: Double, button: Int, dx: Double, dy: Double): Boolean {
        if (button != 0 || !isMouseOver(mx, my)) return false
        field.setSelecting(true); seek(mx, my); field.setSelecting(Screen.hasShiftDown()); return true
    }
    override fun keyPressed(key: Int, scan: Int, mods: Int): Boolean = field.keyPressed(key)
    override fun charTyped(c: Char, mods: Int): Boolean {
        if (!isFocused || !net.minecraft.SharedConstants.isAllowedChatCharacter(c)) return false
        field.insertText(c.toString()); return true
    }
    fun toEnd() = field.seekCursor(Whence.END, 0)
    override fun updateWidgetNarration(out: NarrationElementOutput) {}
}

/** Port of upstream client/gui/LetterScreen.kt */
class LetterScreen(menu: LetterMenu, inventory: Inventory, title: Component) : AbstractContainerScreen<LetterMenu>(menu, inventory, title) {
    companion object {
        private const val W = 185; private const val H = 133; private const val TEXT_W = 148; private const val TEXT_H = 102; private const val LINES = TEXT_H / 10
        private val INVENTORY = pazResource("textures/gui/letter/inventory.png")
        private val SLOT = pazResource("textures/gui/letter/attachment_slot.png")
        private val CYCLE = pazResource("textures/gui/letter/cycle_background.png")
        private const val ACTION_TOP = H + 1 + 89
    }
    private val original = menu.data
    private val editable = menu.editable
    private var text = original.pages.firstOrNull() ?: ""
    private var background = original.background
    private var saved = false
    private var editor: PageEditor? = null
    init { imageWidth = 279; imageHeight = 249 }
    private val paperLeft get() = (width - W) / 2
    private val textLeft get() = paperLeft + (W - TEXT_W) / 2
    private val textTop get() = topPos + 11

    override fun init() {
        super.init()
        if (!editable) {
            addRenderableWidget(Button.builder(CommonComponents.GUI_DONE) { onClose() }.pos(leftPos + (imageWidth - 200) / 2, topPos + ACTION_TOP).width(200).build())
            return
        }
        editor = addRenderableWidget(PageEditor(font, textLeft, textTop, TEXT_W, TEXT_H, LINES, text) { text = it }).also { it.toEnd(); setInitialFocus(it) }
        addRenderableWidget(PazButton(paperLeft + W - 14, topPos + 2, 12, 12, { background = background.next() }, CYCLE))
        addRenderableWidget(Button.builder(Component.translatable("gui.plantz.letter.sign")) {
            val me = this
            minecraft!!.setScreen(ConfirmScreen({ yes -> if (yes) { save(true); minecraft!!.setScreen(me); onClose() } else minecraft!!.setScreen(me) }, Component.translatable("gui.plantz.letter.confirm_title"),
                Component.translatable("gui.plantz.letter.confirm_message"), Component.translatable("gui.plantz.letter.confirm_sign"), CommonComponents.GUI_CANCEL))
        }.pos(leftPos + (imageWidth - 188) / 2, topPos + ACTION_TOP).width(92).build())
        addRenderableWidget(Button.builder(CommonComponents.GUI_DONE) { onClose() }.pos(leftPos + imageWidth / 2 + 2, topPos + ACTION_TOP).width(92).build())
    }
    private fun save(sign: Boolean) {
        if (saved || !editable || menu.letter.isEmpty) return
        val data = menu.data.copy(background = background, pages = if (text.isEmpty()) emptyList() else listOf(text), signed = sign, author = if (sign) minecraft!!.player!!.scoreboardName else original.author)
        data.writeTo(menu.letter)
        PazNetwork.toServer(PazNetwork.UpdateLetter(menu.handIndex, data))
        saved = true
    }
    override fun onClose() { save(false); super.onClose() }
    override fun containerTick() { super.containerTick(); editor?.tick() }
    override fun renderLabels(g: GuiGraphics, mx: Int, my: Int) {}
    override fun keyPressed(key: Int, scan: Int, mods: Int): Boolean {
        if (key == 256) { onClose(); return true }
        val ed = editor ?: return super.keyPressed(key, scan, mods)
        if (ed.isFocused) { ed.keyPressed(key, scan, mods); return true } // letters belong to the text, not to hotkeys
        return super.keyPressed(key, scan, mods)
    }
    override fun mouseDragged(mx: Double, my: Double, button: Int, dx: Double, dy: Double): Boolean = editor?.mouseDragged(mx, my, button, dx, dy) == true || super.mouseDragged(mx, my, button, dx, dy)
    override fun render(g: GuiGraphics, mx: Int, my: Int, partial: Float) {
        renderBackground(g); super.render(g, mx, my, partial)
        if (!editable) font.split(Component.literal(text), TEXT_W - 8).take(LINES).forEachIndexed { i, l -> g.drawString(font, l, textLeft + 4, textTop + 4 + i * 9, 0xFF000000.toInt(), false) }
        renderTooltip(g, mx, my)
    }
    override fun renderBg(g: GuiGraphics, partial: Float, mx: Int, my: Int) {
        g.picture(background.texture, paperLeft, topPos, W, H, 256, 256)
        if (editable || menu.attachment.hasItem()) g.picture(SLOT, leftPos + menu.attachment.x - 1, topPos + menu.attachment.y - 1, 18, 18)
        g.picture(INVENTORY, leftPos + (imageWidth - 176) / 2, topPos + H + 1, 176, 89)
    }
}
