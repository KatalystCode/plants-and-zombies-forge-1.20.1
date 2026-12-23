package joshxviii.plantz.compat.jade

import joshxviii.plantz.block.SunBatteryBlock
import joshxviii.plantz.block.SunBatteryBlockEntity
import joshxviii.plantz.client.RaidClient
import joshxviii.plantz.entity.plant.Plant
import joshxviii.plantz.item.SunStorage
import joshxviii.plantz.pazResource
import net.minecraft.ChatFormatting
import net.minecraft.nbt.CompoundTag
import net.minecraft.network.chat.Component
import net.minecraft.resources.ResourceLocation
import net.minecraft.server.level.ServerLevel
import net.minecraft.server.level.ServerPlayer
import snownee.jade.api.Accessor
import snownee.jade.api.EntityAccessor
import snownee.jade.api.IEntityComponentProvider
import snownee.jade.api.ITooltip
import snownee.jade.api.IWailaClientRegistration
import snownee.jade.api.IWailaCommonRegistration
import snownee.jade.api.IWailaPlugin
import snownee.jade.api.WailaPlugin
import snownee.jade.api.config.IPluginConfig
import snownee.jade.api.view.ClientViewGroup
import snownee.jade.api.view.IClientExtensionProvider
import snownee.jade.api.view.IServerExtensionProvider
import snownee.jade.api.view.ProgressView
import snownee.jade.api.view.ViewGroup

/** Port of upstream compat/jade: only loaded by Jade itself. A Solar Battery's Sun, and Jade's box moves below the raid bar. */
@WailaPlugin
class PazJadePlugin : IWailaPlugin {
    override fun register(registration: IWailaCommonRegistration) = registration.registerProgress(SunBatteryProgress, SunBatteryBlockEntity::class.java)
    override fun registerClient(registration: IWailaClientRegistration) {
        registration.registerProgressClient(SunBatteryProgress)
        registration.addBeforeRenderCallback { _, rect, _, _, _ ->
            RaidClient.hudBottom()?.let { if (rect.y < it) rect.y = it }
            false
        }
    }
}


object SunBatteryProgress : IServerExtensionProvider<SunBatteryBlockEntity, CompoundTag>, IClientExtensionProvider<CompoundTag, ProgressView> {
    override fun getUid(): ResourceLocation = pazResource("sun_battery")
    override fun getGroups(player: ServerPlayer, level: ServerLevel, target: SunBatteryBlockEntity, showDetails: Boolean): List<ViewGroup<CompoundTag>> {
        val group = ViewGroup(listOf(ProgressView.create(SunStorage.fraction(target.batteryItem))))
        group.getExtraData().putInt("Sun", target.storedSun)
        group.getExtraData().putInt("Max", SunStorage.capacity(target.batteryItem))
        return listOf(group)
    }
    override fun getClientGroups(accessor: Accessor<*>, groups: List<ViewGroup<CompoundTag>>): List<ClientViewGroup<ProgressView>> =
        ClientViewGroup.map(groups, ProgressView::read) { group, client ->
            client.views.forEach { it.style.color(0xFFE8B417.toInt()); it.text = Component.translatable("component.plantz.stored_sun", group.getExtraData().getInt("Sun"), group.getExtraData().getInt("Max")).withStyle(ChatFormatting.YELLOW) }
        }
}
