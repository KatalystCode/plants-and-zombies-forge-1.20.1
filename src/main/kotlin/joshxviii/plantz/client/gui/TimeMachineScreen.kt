package joshxviii.plantz.client.gui

import joshxviii.plantz.item.SunStorage
import joshxviii.plantz.pazResource
import joshxviii.plantz.timemachine.TimeMachineMenu
import net.minecraft.ChatFormatting
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen
import net.minecraft.client.resources.sounds.SimpleSoundInstance
import net.minecraft.network.chat.Component
import net.minecraft.sounds.SoundEvents
import net.minecraft.world.entity.player.Inventory

/** Port of upstream gui/TimeMachineScreen.kt: a battery slot, and a display with running text while the battery has Sun. */
class TimeMachineScreen(menu: TimeMachineMenu, inventory: Inventory, title: Component) : AbstractContainerScreen<TimeMachineMenu>(menu, inventory, title) {
    companion object {
        private val BACKGROUND = pazResource("textures/gui/time_machine/background.png")
        private val BATTERY_SLOT = pazResource("textures/gui/time_machine/sun_battery_slot.png")
        private val DOT_DISPLAY = pazResource("dot_display")
        private const val DISPLAY_WIDTH = 68
        private const val GAP = 20
    }
    private var activeTime = 0
    init { imageWidth = 208; imageHeight = 183 }
    private val hasPower: Boolean get() = SunStorage.stored(menu.batterySlot.item) > 0

    override fun containerTick() {
        super.containerTick()
        if (!hasPower) activeTime = 0
        else if (++activeTime == 1) minecraft!!.soundManager.play(SimpleSoundInstance.forUI(SoundEvents.COPPER_PLACE, 1.0f)) // 26.x copper bulb
    }
    override fun renderLabels(g: GuiGraphics, mx: Int, my: Int) {}
    override fun renderBg(g: GuiGraphics, partial: Float, mx: Int, my: Int) {
        g.blit(BACKGROUND, leftPos, topPos, 0f, 0f, imageWidth, imageHeight, 256, 256)
        val slot = menu.batterySlot
        if (!slot.hasItem()) g.blit(BATTERY_SLOT, leftPos + slot.x, topPos + slot.y, 0f, 0f, 16, 16, 16, 16)
        if (hasPower) drawDisplay(g, leftPos + 119, topPos + 20)
    }
    private fun drawDisplay(g: GuiGraphics, x: Int, y: Int) {
        val dimension = Component.literal(minecraft!!.level?.dimensionTypeId()?.location()?.toString() ?: "").withStyle(ChatFormatting.GREEN)
        val text = Component.translatable("container.plantz.time_machine.display", dimension).withStyle { it.withColor(ChatFormatting.RED).withFont(DOT_DISPLAY) }
        val width = font.width(text)
        if (width <= DISPLAY_WIDTH) { g.drawString(font, text, x, y, -1, false); return }
        val scroll = ((activeTime * 0.75f * 2) % (width + GAP) / 2).toInt() * 2 // two pixels at a time, like upstream
        g.enableScissor(x, y - 1, x + DISPLAY_WIDTH, y + font.lineHeight + 1)
        g.drawString(font, text, x - scroll, y, -1, false)
        g.drawString(font, text, x - scroll + width + GAP, y, -1, false)
        g.disableScissor()
    }
    override fun render(g: GuiGraphics, mx: Int, my: Int, partial: Float) {
        renderBackground(g)
        super.render(g, mx, my, partial)
        renderTooltip(g, mx, my)
    }
}
