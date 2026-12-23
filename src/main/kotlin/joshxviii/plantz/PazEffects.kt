package joshxviii.plantz

import joshxviii.plantz.effect.ElectrifyMobEffect
import joshxviii.plantz.effect.PazMobEffect
import net.minecraft.world.effect.MobEffect
import net.minecraft.world.effect.MobEffectCategory
import net.minecraft.world.entity.ai.attributes.AttributeModifier
import net.minecraft.world.entity.ai.attributes.Attributes
import net.minecraftforge.common.ForgeMod
import net.minecraftforge.registries.DeferredRegister
import net.minecraftforge.registries.ForgeRegistries
import net.minecraftforge.registries.RegistryObject

/**
 * Port of upstream PazEffects.kt (the effects ported so far). 1.20.1: modifiers are keyed by fixed UUIDs (26.x uses
 * ResourceLocation ids), there is no mob JUMP_STRENGTH / WATER_MOVEMENT_EFFICIENCY attribute, and effect particles are
 * the vanilla coloured swirls (26.x effects take custom ParticleOptions).
 */
object PazEffects {
    val EFFECTS: DeferredRegister<MobEffect> = DeferredRegister.create(ForgeRegistries.MOB_EFFECTS, "plantz")

    private const val FROZEN_ID = "6b7f2a0e-6f0a-4c7e-9a1d-0000f402e000"
    private const val CHILLED_ID = "6b7f2a0e-6f0a-4c7e-9a1d-0000c4111ed0"
    private const val TANGLED_ID = "6b7f2a0e-6f0a-4c7e-9a1d-000074a61ed0"
    private const val BUTTERED_ID = "6b7f2a0e-6f0a-4c7e-9a1d-0000b0773200"

    val TOXIC: RegistryObject<MobEffect> = EFFECTS.register("toxic") { joshxviii.plantz.effect.ToxicMobEffect(MobEffectCategory.HARMFUL, 10762143) }
    val FROZEN: RegistryObject<MobEffect> = EFFECTS.register("frozen") {
        PazMobEffect(MobEffectCategory.HARMFUL, 0x74F0FF)
            .addAttributeModifier(Attributes.MOVEMENT_SPEED, FROZEN_ID, -99.0, AttributeModifier.Operation.MULTIPLY_BASE)
            .addAttributeModifier(Attributes.FLYING_SPEED, FROZEN_ID, -99.0, AttributeModifier.Operation.MULTIPLY_BASE)
            .addAttributeModifier(Attributes.ATTACK_DAMAGE, FROZEN_ID, -99.0, AttributeModifier.Operation.MULTIPLY_BASE)
    }
    val CHILLED: RegistryObject<MobEffect> = EFFECTS.register("chilled") {
        PazMobEffect(MobEffectCategory.HARMFUL, 0x74F0FF)
            .addAttributeModifier(Attributes.MOVEMENT_SPEED, CHILLED_ID, -0.1, AttributeModifier.Operation.MULTIPLY_TOTAL)
            .addAttributeModifier(Attributes.ATTACK_DAMAGE, CHILLED_ID, -0.05, AttributeModifier.Operation.MULTIPLY_TOTAL)
    }
    val ELECTRIFIED: RegistryObject<MobEffect> = EFFECTS.register("electrified") {
        ElectrifyMobEffect(MobEffectCategory.HARMFUL, 0x87FFFB)
    }
    val BUTTERED: RegistryObject<MobEffect> = EFFECTS.register("buttered") {
        PazMobEffect(MobEffectCategory.HARMFUL, 13416767)
            .addAttributeModifier(Attributes.MOVEMENT_SPEED, BUTTERED_ID, -99.0, AttributeModifier.Operation.MULTIPLY_BASE)
            .addAttributeModifier(Attributes.FLYING_SPEED, BUTTERED_ID, -99.0, AttributeModifier.Operation.MULTIPLY_BASE)
            .addAttributeModifier(Attributes.ATTACK_DAMAGE, BUTTERED_ID, -99.0, AttributeModifier.Operation.MULTIPLY_BASE)
            .addAttributeModifier(ForgeMod.ENTITY_REACH.get(), BUTTERED_ID, -99.0, AttributeModifier.Operation.MULTIPLY_BASE)
            .addAttributeModifier(ForgeMod.BLOCK_REACH.get(), BUTTERED_ID, -99.0, AttributeModifier.Operation.MULTIPLY_BASE)
    }
    val HYPNOTIZE: RegistryObject<MobEffect> = EFFECTS.register("hypnotize") { joshxviii.plantz.effect.HypnotizedMobEffect(MobEffectCategory.NEUTRAL, 15841255) }
    val ZOMBIE_OMEN: RegistryObject<MobEffect> = EFFECTS.register("zombie_omen") { joshxviii.plantz.effect.ZombieOmenMobEffect(MobEffectCategory.NEUTRAL, 1297708) }
    val GARDEN_HERO: RegistryObject<MobEffect> = EFFECTS.register("hero_of_the_garden") {
        joshxviii.plantz.effect.GardenHeroEffect(MobEffectCategory.BENEFICIAL, joshxviii.plantz.effect.GardenHeroEffect.EFFECT_COLOR) }
    val TANGLED: RegistryObject<MobEffect> = EFFECTS.register("tangled") {
        val e = PazMobEffect(MobEffectCategory.HARMFUL, 0x354023)
        for (a in listOf(Attributes.MOVEMENT_SPEED, Attributes.FLYING_SPEED, Attributes.ATTACK_DAMAGE, Attributes.FOLLOW_RANGE, ForgeMod.SWIM_SPEED.get(),
            ForgeMod.ENTITY_REACH.get(), ForgeMod.BLOCK_REACH.get())) e.addAttributeModifier(a, TANGLED_ID, -99.0, AttributeModifier.Operation.MULTIPLY_BASE)
        e
    }
    val PAINTED: Map<net.minecraft.world.item.DyeColor, RegistryObject<MobEffect>> = net.minecraft.world.item.DyeColor.entries.associateWith { color ->
        EFFECTS.register("painted/${color.serializedName}") { joshxviii.plantz.effect.PaintedMobEffect(MobEffectCategory.HARMFUL, color.fireworkColor) }
    }

    /** no brewing recipes upstream either: creative and commands only */
    val POTIONS: DeferredRegister<net.minecraft.world.item.alchemy.Potion> = DeferredRegister.create(ForgeRegistries.POTIONS, "plantz")
    private fun potion(name: String, ticks: Int, effect: () -> MobEffect) = POTIONS.register(name) { net.minecraft.world.item.alchemy.Potion(name, net.minecraft.world.effect.MobEffectInstance(effect(), ticks)) }
    val HYPNOTIZE_POTION = potion("hypnotize", 3600) { HYPNOTIZE.get() }
    val BUTTERED_POTION = potion("buttered", 100) { BUTTERED.get() }
    val ELECTRIFIED_POTION = potion("electrified", 200) { ELECTRIFIED.get() }
}
