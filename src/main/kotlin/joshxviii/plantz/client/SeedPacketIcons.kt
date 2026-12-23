package joshxviii.plantz.client

import com.google.gson.JsonParser
import joshxviii.plantz.item.SeedPacketItem
import net.minecraft.client.multiplayer.ClientLevel
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.item.ItemStack
import net.minecraftforge.registries.ForgeRegistries

/**
 * 1.20.1 replacement for upstream's SeedPacketItemModel + PlantIconItemModel (26.x item model types).
 * The packet sprite and the plant icon are baked into generated item models
 * (models/item/seed_packet/<plant>.json, made by tools/gen_seed_packet_models.py); this item property picks one:
 * value = iconIndex / 1000, iconIndex from assets/plantz/seed_packet_icons.json (0 = no icon).
 */
object SeedPacketIcons {
    private val index: Map<String, Int> by lazy {
        val arr = SeedPacketIcons::class.java.getResourceAsStream("/assets/plantz/seed_packet_icons.json")!!.reader().use {
            JsonParser.parseReader(it).asJsonArray
        }
        arr.mapIndexed { i, e -> e.asString to i }.toMap()
    }

    /** Icon number of the plant in a packet or glove (0 = none). */
    fun index(stack: ItemStack): Int = SeedPacketItem.typeFromStack(stack)?.let { index[ForgeRegistries.ENTITY_TYPES.getKey(it).toString()] ?: 1 } ?: 0

    fun value(stack: ItemStack, level: ClientLevel?, entity: LivingEntity?, seed: Int): Float {
        val type = SeedPacketItem.typeFromStack(stack)
        val id = type?.let { ForgeRegistries.ENTITY_TYPES.getKey(it).toString() }
        val icon = index["$id/${stack.tag?.getCompound(SeedPacketItem.TAG)?.getString("color")}"] ?: index[id] ?: 0 // coloured marigolds have their own icons
        return icon / 1000f
    }
}
