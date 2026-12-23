package joshxviii.plantz.loot

import com.google.gson.JsonDeserializationContext
import com.google.gson.JsonObject
import com.google.gson.JsonSerializationContext
import joshxviii.plantz.PazLoot
import joshxviii.plantz.item.SeedPacketItem
import net.minecraft.nbt.CompoundTag
import net.minecraft.resources.ResourceLocation
import net.minecraft.util.GsonHelper
import net.minecraft.world.item.ItemStack
import net.minecraft.world.level.storage.loot.LootContext
import net.minecraft.world.level.storage.loot.functions.LootItemConditionalFunction
import net.minecraft.world.level.storage.loot.functions.LootItemFunctionType
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition
import net.minecraft.world.level.storage.loot.providers.number.ConstantValue
import net.minecraft.world.level.storage.loot.providers.number.NumberProvider

/**
 * Port of upstream loot/SetSeedPacketFunction.kt ("plantz:set_seed_packet": {"entity": "..."}).
 * 1.20.1 loot functions use a Gson Serializer instead of a MapCodec.
 */
class SetSeedPacketFunction(conditions: Array<LootItemCondition>, private val entity: ResourceLocation?) :
    LootItemConditionalFunction(conditions) {

    override fun getType(): LootItemFunctionType = PazLoot.SET_SEED_PACKET.get()

    override fun run(stack: ItemStack, context: LootContext): ItemStack {
        val tag: CompoundTag = stack.tag?.getCompound(SeedPacketItem.TAG)?.copy() ?: CompoundTag()
        if (entity != null) tag.putString("id", entity.toString())
        if (!tag.contains("id")) return stack
        stack.orCreateTag.put(SeedPacketItem.TAG, tag)
        return stack
    }

    class Serializer : LootItemConditionalFunction.Serializer<SetSeedPacketFunction>() {
        override fun serialize(json: JsonObject, value: SetSeedPacketFunction, ctx: JsonSerializationContext) {
            super.serialize(json, value, ctx)
            value.entity?.let { json.addProperty("entity", it.toString()) }
        }

        override fun deserialize(json: JsonObject, ctx: JsonDeserializationContext, conditions: Array<LootItemCondition>): SetSeedPacketFunction =
            SetSeedPacketFunction(conditions,
                if (json.has("entity")) ResourceLocation(GsonHelper.getAsString(json, "entity")) else null)
    }
}
