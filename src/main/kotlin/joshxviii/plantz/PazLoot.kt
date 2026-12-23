package joshxviii.plantz

import joshxviii.plantz.loot.SetSeedPacketFunction
import net.minecraft.core.registries.Registries
import net.minecraft.world.level.storage.loot.functions.LootItemFunctionType
import net.minecraftforge.registries.DeferredRegister
import net.minecraftforge.registries.RegistryObject

/** Loot function registrations (upstream PazLootTables.kt / PazRegistries). */
object PazLoot {
    val FUNCTIONS: DeferredRegister<LootItemFunctionType> = DeferredRegister.create(Registries.LOOT_FUNCTION_TYPE, "plantz")
    val SET_SEED_PACKET: RegistryObject<LootItemFunctionType> =
        FUNCTIONS.register("set_seed_packet") { LootItemFunctionType(SetSeedPacketFunction.Serializer()) }
}
