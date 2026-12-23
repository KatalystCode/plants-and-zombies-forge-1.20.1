package joshxviii.plantz.client.gui

import com.mojang.blaze3d.systems.RenderSystem
import joshxviii.plantz.PazConfig
import joshxviii.plantz.forge.mixin.client.GuiAccessor
import joshxviii.plantz.item.PazItems
import joshxviii.plantz.item.SeedPacketItem
import joshxviii.plantz.item.SunStorage
import joshxviii.plantz.pazResource
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.Gui
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.network.chat.Component
import net.minecraft.world.item.ItemStack
import net.minecraft.world.level.GameType

/** Upstream client/gui/SunInfoHud.kt: how much Sun you carry (left of the hotbar) and what the selected seed packet costs. */
object SunInfoHud {
    private val SUN_SMALL = pazResource("textures/gui/hud/sun_small.png")

    fun render(gui: Gui, g: GuiGraphics, width: Int, height: Int) {
        val mc = Minecraft.getInstance()
        if (!PazConfig.SHOW_SUN_INFO || mc.options.hideGui || mc.gameMode?.playerMode == GameType.SPECTATOR) return
        val player = mc.player ?: return
        val total = SunStorage.total(player)
        if (total > 0) {
            val text = Component.literal("$total")
            val x = width / 2 - 93 - mc.font.width(text) - if (player.offhandItem.isEmpty) 0 else 29
            g.outlineText(mc.font, text, x, height - 14, 0xFFF000)
            g.renderItem(ItemStack(PazItems.SUN.get()), x - 19, height - 18)
        }
        val tool = gui as GuiAccessor
        val packet = tool.`plantz$lastToolHighlight`()
        val alpha = (tool.`plantz$toolHighlightTimer`() * 255 / 10).coerceAtMost(255)
        if (alpha < 8 || packet == null || !packet.`is`(PazItems.SEED_PACKET.get())) return
        val cost = "${SeedPacketItem.sunCost(SeedPacketItem.typeFromStack(packet))}"
        val w = mc.font.width(cost)
        val x = width / 2 - (w + 11) / 2
        val y = height - 34 - if (mc.gameMode?.canHurtPlayer() == true) 14 else 0
        RenderSystem.enableBlend()
        g.drawString(mc.font, cost, x, y, (alpha shl 24) or 0xFFE330)
        g.setColor(1f, 1f, 1f, alpha / 255f)
        g.blit(SUN_SMALL, x + w + 1, y - 1, 0f, 0f, 10, 10, 10, 10)
        g.setColor(1f, 1f, 1f, 1f)
        RenderSystem.disableBlend()
    }
}
