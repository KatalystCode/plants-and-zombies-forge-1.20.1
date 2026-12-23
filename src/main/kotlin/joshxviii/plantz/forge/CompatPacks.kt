package joshxviii.plantz.forge

import net.minecraft.network.chat.Component
import net.minecraft.server.packs.PackType
import net.minecraft.server.packs.repository.Pack
import net.minecraft.server.packs.repository.PackSource
import net.minecraftforge.event.AddPackFindersEvent
import net.minecraftforge.fml.ModList
import net.minecraftforge.resource.PathPackResources
import org.slf4j.LoggerFactory

/**
 * Built-in data packs that put the original blocks and items back when a mod brings them to 1.20.1. Without the mod the plain data with stand-ins is used.
 * Each pack is only switched on if the installed version really has the things it needs (a missing one would stop worlds from loading).
 */
object CompatPacks {
    private val LOG = LoggerFactory.getLogger("plantz")
    private const val WG = "data/minecraft/worldgen/configured_feature"
    private val PACKS = mapOf(
        "vanillabackport" to listOf("$WG/pale_moss_patch.json", "$WG/patch_firefly_bush.json", "$WG/pale_oak.json") +
            listOf("pale_oak_wood", "leaf_litter", "tuff_bricks", "polished_tuff_wall", "waxed_exposed_copper_bars", "waxed_exposed_copper_lantern", "stripped_poplar_wood", "poplar_door", "dark_oak_shelf")
                .map { "assets/minecraft/blockstates/$it.json" },
        "trials" to listOf("assets/trials/models/item/wind_charge.json", "assets/trials/models/item/ominous_bottle.json"),
    )

    fun add(event: AddPackFindersEvent) {
        if (event.packType != PackType.SERVER_DATA) return
        val ours = ModList.get().getModFileById("plantz").file
        // Unfinished upstream dimensions: only with the experimental switch, because any extra dimension makes Minecraft warn about every new world.
        joshxviii.plantz.PazConfig.load() // may have been edited, or be a server's, since the last world
        if (joshxviii.plantz.PazConfig.EXPERIMENTAL_FEATURES_ENABLED) Pack.readMetaAndCreate("plantz/experimental", Component.literal("Plants & Zombies: unfinished features"), true,
            { id -> PathPackResources(id, true, ours.findResource("compat", "experimental")) }, PackType.SERVER_DATA, Pack.Position.TOP, PackSource.BUILT_IN)?.let { pack -> event.addRepositorySource { it.accept(pack) } }
        for ((mod, needs) in PACKS) {
            val theirs = ModList.get().getModFileById(mod)?.file ?: continue
            val missing = needs.filter { !java.nio.file.Files.exists(theirs.findResource(*it.split('/').toTypedArray())) }
            if (missing.isNotEmpty()) { LOG.warn("{} is installed but lacks {}: using stand-ins", mod, missing); continue }
            val pack = Pack.readMetaAndCreate("plantz/compat_$mod", Component.literal("Plants & Zombies + $mod"), true,
                { id -> PathPackResources(id, true, ours.findResource("compat", mod)) }, PackType.SERVER_DATA, Pack.Position.TOP, PackSource.BUILT_IN) ?: continue
            event.addRepositorySource { it.accept(pack) }
            LOG.info("Using the original blocks and items from {}", mod)
        }
    }
}
