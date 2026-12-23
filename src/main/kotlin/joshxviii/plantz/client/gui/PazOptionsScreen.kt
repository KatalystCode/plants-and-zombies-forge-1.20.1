package joshxviii.plantz.client.gui

import joshxviii.plantz.PazConfig
import joshxviii.plantz.client.RaidMusic
import joshxviii.plantz.forge.PazCreativeTabs
import net.minecraft.ChatFormatting
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.components.Button
import net.minecraft.client.gui.screens.Screen
import net.minecraft.network.chat.CommonComponents
import net.minecraft.network.chat.Component

/** Port of upstream client/gui/PazOptionsScreen.kt: /pz options, and the Config button in Forge's mod list. */
class PazOptionsScreen(private val parent: Screen? = null) : Screen(Component.translatable("options.plantz.title")) {
    companion object { fun open() = Minecraft.getInstance().setScreen(PazOptionsScreen(Minecraft.getInstance().screen)) }

    private class Option(val key: String, val value: () -> Component, val click: () -> Unit) { fun label(): Component = Component.translatable(key, value()) }
    private fun toggle(key: String, get: () -> Boolean, set: (Boolean) -> Unit) = Option(key,
        { if (get()) CommonComponents.OPTION_ON.copy().withStyle(ChatFormatting.GREEN) else CommonComponents.OPTION_OFF.copy().withStyle(ChatFormatting.RED) }, { set(!get()) })

    private val channels = listOf("MUSIC", "AMBIENT") // upstream also has "UI"; 1.20.1 has no such sound slider
    private val options = listOf(
        toggle("options.plantz.show_sun_info", { PazConfig.client.showSunInfo }) { PazConfig.client.showSunInfo = it },
        toggle("options.plantz.show_raid_ui", { PazConfig.client.showRaidUi }) { PazConfig.client.showRaidUi = it },
        Option("options.plantz.raid_music_channel", { (if (PazConfig.client.raidMusicChannel == "AMBIENT") Component.translatable("options.plantz.raid_music_channel.ambient") else Component.translatable("options.plantz.raid_music_channel.music")).withStyle(ChatFormatting.YELLOW) }) {
            PazConfig.client.raidMusicChannel = channels[(channels.indexOf(PazConfig.client.raidMusicChannel) + 1) % channels.size]
            RaidMusic.onChannelChanged()
        },
        toggle("options.plantz.music_toast", { PazConfig.client.showMusicToast }) { PazConfig.client.showMusicToast = it },
        toggle("options.plantz.split_item_tabs", { PazConfig.client.splitItemTabs }) { PazConfig.client.splitItemTabs = it; PazCreativeTabs.rebuild() },
    )

    override fun init() {
        val w = (width * 0.5).toInt().coerceIn(180, 320).coerceAtMost(width) - 24
        options.forEachIndexed { i, o ->
            addRenderableWidget(Button.builder(o.label()) { b -> o.click(); b.message = o.label(); PazConfig.saveClient() }.bounds(12, 36 + i * 26, w, 20).build())
        }
        addRenderableWidget(Button.builder(CommonComponents.GUI_DONE) { onClose() }.bounds(width - 110, height - 28, 100, 20).build())
    }
    override fun render(g: GuiGraphics, mouseX: Int, mouseY: Int, partialTick: Float) {
        renderBackground(g)
        super.render(g, mouseX, mouseY, partialTick)
        g.drawString(font, title, 10, (32 - font.lineHeight) / 2, -1, true)
    }
    override fun onClose() { minecraft!!.setScreen(parent) }
}
