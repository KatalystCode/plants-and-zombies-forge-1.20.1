package joshxviii.plantz.forge

import joshxviii.plantz.mail.LetterData
import joshxviii.plantz.mail.MailNetwork
import joshxviii.plantz.mail.MailResponseMessage
import joshxviii.plantz.mail.MailboxListMessage
import net.minecraft.core.BlockPos
import net.minecraft.network.FriendlyByteBuf
import net.minecraft.resources.ResourceLocation
import net.minecraft.server.level.ServerPlayer
import net.minecraftforge.network.NetworkRegistry
import net.minecraftforge.network.PacketDistributor
import net.minecraftforge.network.simple.SimpleChannel

/** Forge SimpleChannel replacing upstream's CustomPacketPayload registrations (PazNetwork.kt). Messages are added as ported. */
object PazNetwork {
    private const val VERSION = "6"
    val CHANNEL: SimpleChannel = NetworkRegistry.newSimpleChannel(
        ResourceLocation(PlantzForge.MOD_ID, "main"), { VERSION }, { it == VERSION }, { it == VERSION })
    private var registered = false

    fun register() {
        if (registered) return
        registered = true
        CHANNEL.registerMessage(0, EffectLookMessage::class.java,
            { m, b -> b.writeVarInt(m.entityId); b.writeVarInt(m.look); b.writeInt(m.paint) }, { EffectLookMessage(it.readVarInt(), it.readVarInt(), it.readInt()) },
            { m, ctx -> ctx.get().enqueueWork { joshxviii.plantz.client.ClientLook.setEffectLook(m) }; ctx.get().packetHandled = true },
            java.util.Optional.of(net.minecraftforge.network.NetworkDirection.PLAY_TO_CLIENT))
        CHANNEL.registerMessage(1, joshxviii.plantz.raid.ZombieRaidClientData::class.java, { m, b -> m.write(b) }, { joshxviii.plantz.raid.ZombieRaidClientData.read(it) },
            { m, ctx -> ctx.get().enqueueWork { joshxviii.plantz.client.RaidClient.receive(m) }; ctx.get().packetHandled = true },
            java.util.Optional.of(net.minecraftforge.network.NetworkDirection.PLAY_TO_CLIENT))
        toClient(2, MailboxListMessage::class.java, { m, b -> m.write(b) }, { MailboxListMessage.read(it) }) { joshxviii.plantz.client.gui.MailClient.onList(it) }
        toClient(3, MailResponseMessage::class.java, { m, b -> b.writeComponent(m.message) }, { MailResponseMessage(it.readComponent()) }) { joshxviii.plantz.client.gui.MailClient.onResponse(it) }
        toServer(4, SendMail::class.java, { m, b -> b.writeBlockPos(m.target) }, { SendMail(it.readBlockPos()) }) { p, m -> MailNetwork.onSend(p, m.target) }
        toServer(5, SelectMailbox::class.java, { m, b -> b.writeNullable(m.target) { buf, t -> buf.writeBlockPos(t) } }, { SelectMailbox(it.readNullable { b -> b.readBlockPos() }) }) { p, m -> MailNetwork.onSelect(p, m.target) }
        toServer(6, UpdateLetter::class.java, { m, b -> b.writeVarInt(m.hand); m.data.write(b) }, { UpdateLetter(it.readVarInt(), LetterData.read(it)) }) { p, m -> MailNetwork.onLetter(p, m.hand, m.data) }
        toServer(7, AlmanacButton::class.java, { m, b -> b.writeVarInt(m.containerId); b.writeVarInt(m.button) }, { AlmanacButton(it.readVarInt(), it.readVarInt()) }) { p, m ->
            (p.containerMenu as? joshxviii.plantz.almanac.AlmanacMenu)?.takeIf { it.containerId == m.containerId && it.stillValid(p) }?.onButton(m.button) }
        toClient(8, OpenOptions::class.java, { _, _ -> }, { OpenOptions }) { joshxviii.plantz.client.gui.PazOptionsScreen.open() }
        toClient(9, ServerConfigSync::class.java, { m, b -> b.writeUtf(m.json, 262144) }, { ServerConfigSync(it.readUtf(262144)) }) { joshxviii.plantz.PazConfig.sync(it.json) }
        toServer(10, ReleaseLawnMower::class.java, { m, b -> b.writeVarInt(m.id) }, { ReleaseLawnMower(it.readVarInt()) }) { p, m ->
            (p.level().getEntity(m.id) as? joshxviii.plantz.entity.blueprint_machines.LawnMower)?.takeIf { it.grabberId == p.id }?.release() }
    }

    class ReleaseLawnMower(val id: Int)
    object OpenOptions
    class ServerConfigSync(val json: String)
    class SendMail(val target: BlockPos)
    class SelectMailbox(val target: BlockPos?)
    class UpdateLetter(val hand: Int, val data: LetterData)
    class AlmanacButton(val containerId: Int, val button: Int)

    private fun <T : Any> toClient(id: Int, type: Class<T>, write: (T, FriendlyByteBuf) -> Unit, read: (FriendlyByteBuf) -> T, handle: (T) -> Unit) =
        CHANNEL.registerMessage(id, type, write, read, { m, ctx -> ctx.get().enqueueWork { handle(m) }; ctx.get().packetHandled = true }, java.util.Optional.of(net.minecraftforge.network.NetworkDirection.PLAY_TO_CLIENT))
    private fun <T : Any> toServer(id: Int, type: Class<T>, write: (T, FriendlyByteBuf) -> Unit, read: (FriendlyByteBuf) -> T, handle: (ServerPlayer, T) -> Unit) =
        CHANNEL.registerMessage(id, type, write, read, { m, ctx -> val c = ctx.get(); c.enqueueWork { c.sender?.let { handle(it, m) } }; c.packetHandled = true }, java.util.Optional.of(net.minecraftforge.network.NetworkDirection.PLAY_TO_SERVER))

    fun toServer(msg: Any) = CHANNEL.sendToServer(msg)
    fun sendTo(player: ServerPlayer, msg: Any) = CHANNEL.send(PacketDistributor.PLAYER.with { player }, msg)
}
