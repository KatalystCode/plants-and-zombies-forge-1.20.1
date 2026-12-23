package joshxviii.plantz.forge

import joshxviii.plantz.PazConfig
import joshxviii.plantz.item.PazItems
import joshxviii.plantz.item.SeedPacketItem
import joshxviii.plantz.item.ZombieSpawnEggs
import net.minecraft.client.Minecraft
import net.minecraft.core.registries.Registries
import net.minecraft.network.chat.Component
import net.minecraft.world.item.CreativeModeTab
import net.minecraft.world.item.ItemStack
import net.minecraftforge.api.distmarker.Dist
import net.minecraftforge.fml.loading.FMLEnvironment
import net.minecraftforge.registries.DeferredRegister
import net.minecraftforge.registries.RegistryObject

/** Port of upstream PazCreativeTabs.kt: three tabs (items, seed packets, zombies), or one with the "Split Item Tabs" option off. Empty tabs hide themselves. */
object PazCreativeTabs {
    val TABS: DeferredRegister<CreativeModeTab> = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, PlantzForge.MOD_ID)
    private val split: Boolean get() = FMLEnvironment.dist != Dist.CLIENT || PazConfig.client.splitItemTabs

    val PAZ_TAB: RegistryObject<CreativeModeTab> = tab("plantz_tab", "item_tab", { ItemStack(PlantzForge.SUN.get()) }) { out ->
        if (!split) { plants(out); zombies(out) }
        out.accept(PlantzForge.SUN.get())
        PazItems.gearTab(split).forEach { out.accept(it) }
    }
    val PLANT_TAB: RegistryObject<CreativeModeTab> = tab("seed_packet_tab", "seed_packet_tab", { SeedPacketItem.stackFor(PlantzForge.PORTED_PLANTS.first()) }, "plantz_tab") { out -> if (split) plants(out) }
    val ZOMBIE_TAB: RegistryObject<CreativeModeTab> = tab("zombie_tab", "zombie_tab", { ItemStack(PlantzForge.BROWN_COAT_SPAWN_EGG.get()) }, "seed_packet_tab") { out -> if (split) zombies(out) }

    private fun tab(id: String, name: String, icon: () -> ItemStack, after: String? = null, fill: (CreativeModeTab.Output) -> Unit): RegistryObject<CreativeModeTab> = TABS.register(id) {
        CreativeModeTab.builder().title(Component.translatable("itemGroup.plantz.$name")).icon(icon).displayItems { _, out -> fill(out) }
            .also { if (after != null) it.withTabsBefore(joshxviii.plantz.pazResource(after)) }.build()
    }
    private fun plants(out: CreativeModeTab.Output) {
        PlantzForge.PORTED_PLANTS.forEach { out.accept(SeedPacketItem.stackFor(it)) }
        if (split) joshxviii.plantz.entity.plant.MarigoldColor.seedPackets().forEach { out.accept(it) }
        if (PazConfig.EXPERIMENTAL_FEATURES_ENABLED) listOf(joshxviii.plantz.PazEntities.CITRON.get(), joshxviii.plantz.PazEntities.ROYAL_SUNFLOWER.get()).forEach { out.accept(SeedPacketItem.stackFor(it)) }
    }
    private fun zombies(out: CreativeModeTab.Output) = ZombieSpawnEggs.tabEggs(split).forEach { out.accept(it) }

    /** the option was changed: client only */
    fun rebuild() {
        val mc = Minecraft.getInstance(); val level = mc.level ?: return; val player = mc.player ?: return
        val p = CreativeModeTab.ItemDisplayParameters(level.enabledFeatures(), player.canUseGameMasterBlocks(), level.registryAccess())
        listOf(PAZ_TAB, PLANT_TAB, ZOMBIE_TAB).forEach { it.get().buildContents(p) }
    }
}
