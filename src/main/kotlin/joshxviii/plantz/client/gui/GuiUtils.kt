package joshxviii.plantz.client.gui

import net.minecraft.client.Minecraft
import net.minecraft.client.gui.Font
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.components.Button
import net.minecraft.client.gui.components.EditBox
import net.minecraft.client.resources.sounds.SimpleSoundInstance
import net.minecraft.client.sounds.SoundManager
import net.minecraft.network.chat.Component
import net.minecraft.resources.ResourceLocation
import net.minecraft.sounds.SoundEvent
import net.minecraft.sounds.SoundEvents

// Port of upstream client/gui/GuiUtils.kt

/** A tooltip drawn after everything else. */
fun tip(lines: List<Component>) { Minecraft.getInstance().screen?.setTooltipForNextRenderPass(lines.map { it.visualOrderText }) }

fun addRgb(a: Int, b: Int): Int = 0xFF000000.toInt() or (minOf((a shr 16 and 255) + (b shr 16 and 255), 255) shl 16) or
    (minOf((a shr 8 and 255) + (b shr 8 and 255), 255) shl 8) or minOf((a and 255) + (b and 255), 255)
fun mulRgb(a: Int, b: Int): Int = 0xFF000000.toInt() or ((a shr 16 and 255) * (b shr 16 and 255) / 255 shl 16) or ((a shr 8 and 255) * (b shr 8 and 255) / 255 shl 8) or ((a and 255) * (b and 255) / 255)

fun GuiGraphics.outlineText(font: Font, text: Component, x: Int, y: Int, color: Int, outline: Int = mulRgb(color, 0x545454)) {
    val t = Component.literal(text.string).visualOrderText // without its own colour, or the outline gets that colour too
    for ((dx, dy) in listOf(1 to 0, -1 to 0, 0 to 1, 0 to -1)) drawString(font, t, x + dx, y + dy, outline or 0xFF000000.toInt(), false)
    drawString(font, t, x, y, color or 0xFF000000.toInt(), false)
}
/** a whole texture, optionally tinted */
fun GuiGraphics.picture(tex: ResourceLocation, x: Int, y: Int, w: Int, h: Int, texW: Int = w, texH: Int = h, color: Int = -1) {
    setColor((color shr 16 and 255) / 255f, (color shr 8 and 255) / 255f, (color and 255) / 255f, 1f)
    blit(tex, x, y, 0f, 0f, w, h, texW, texH)
    setColor(1f, 1f, 1f, 1f)
}

fun searchBox(font: Font, x: Int, y: Int, onChange: (String) -> Unit): EditBox =
    EditBox(font, x, y, 94, 12, Component.translatable("container.plantz.address_search")).also {
        it.setCanLoseFocus(true); it.setTextColor(-1); it.setTextColorUneditable(-1); it.setBordered(false); it.setMaxLength(40)
        it.setResponder(onChange)
    }

open class PazButton(
    x: Int, y: Int, w: Int, h: Int, action: OnPress,
    private val texture: ResourceLocation, private val hoverTexture: ResourceLocation = texture, private val pressedTexture: ResourceLocation = texture,
    private val enabled: () -> Boolean = { true }, private val clickable: () -> Boolean = enabled,
    private val text: Component = Component.empty(), private val color: Int = -1, private val sound: SoundEvent = SoundEvents.UI_BUTTON_CLICK.value(),
) : Button(x, y, w, h, text, action, DEFAULT_NARRATION) {
    fun isPressed() = !enabled()
    override fun playDownSound(manager: SoundManager) { manager.play(SimpleSoundInstance.forUI(sound, 1.0f)) }
    override fun renderWidget(g: GuiGraphics, mx: Int, my: Int, partial: Float) {
        val pressed = isPressed()
        g.picture(if (pressed) pressedTexture else if (isHovered) hoverTexture else texture, x, y, width, height, color = color)
        val font = Minecraft.getInstance().font
        font.split(text, width - 8).firstOrNull()?.let { g.drawString(font, it, x + if (pressed) 3 else 2, y + 3, -1, false) }
    }
    override fun mouseClicked(mx: Double, my: Double, button: Int): Boolean = clickable() && super.mouseClicked(mx, my, button)
}
