package joshxviii.plantz.client.gui

import joshxviii.plantz.mail.*
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.screens.MenuScreens

/** Client side of mail, and the screens (upstream PazClientNetwork, PazScreens). */
object MailClient {
    private val menu get() = Minecraft.getInstance().player?.containerMenu as? AbstractMailboxMenu
    fun onList(m: MailboxListMessage) { menu?.available = m.boxes }
    fun onResponse(m: MailResponseMessage) { menu?.let { it.response = m.message; it.responseTime = 30 } }
    fun registerScreens() {
        MenuScreens.register(PazMenus.LETTER.get(), ::LetterScreen)
        MenuScreens.register(PazMenus.ALMANAC.get(), ::AlmanacScreen)
        MenuScreens.register(PazMenus.TIME_MACHINE.get(), ::TimeMachineScreen)
        MenuScreens.register(PazMenus.MAILBOX.get(), ::MailboxScreen)
        MenuScreens.register(PazMenus.COLLECTION_BOX.get(), ::MailCollectionBoxScreen)
    }
}
