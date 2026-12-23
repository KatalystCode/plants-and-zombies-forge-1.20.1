package joshxviii.plantz.forge.mixin.client;

import net.minecraft.client.gui.Gui;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** The sun cost of a held seed packet fades with the item name. */
@Mixin(Gui.class)
public interface GuiAccessor {
    @Accessor("toolHighlightTimer")
    int plantz$toolHighlightTimer();
    @Accessor("lastToolHighlight")
    ItemStack plantz$lastToolHighlight();
}
