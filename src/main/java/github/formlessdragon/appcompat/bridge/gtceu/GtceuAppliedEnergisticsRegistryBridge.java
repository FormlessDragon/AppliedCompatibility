package github.formlessdragon.appcompat.bridge.gtceu;

import ae2.core.definitions.AEBlocks;
import ae2.core.definitions.AEItems;
import github.formlessdragon.appcompat.bridge.ae.LegacyAeItemMappings;
import gregtech.api.util.Mods;
import net.minecraft.item.ItemStack;

public final class GtceuAppliedEnergisticsRegistryBridge {

    private GtceuAppliedEnergisticsRegistryBridge() {
    }

    public static ItemStack resolve(final Mods mod, final String name, final int meta, final int amount, final String nbt) {
        if (mod != Mods.AppliedEnergistics2 || amount <= 0) {
            return ItemStack.EMPTY;
        }
        final ItemStack stack;
        if ("interface".equals(name) || "fluid_interface".equals(name)) {
            stack = AEBlocks.INTERFACE.stack(amount);
        } else if ("material".equals(name) && meta == 30) {
            stack = AEItems.SPEED_CARD.stack(amount);
        } else {
            return ItemStack.EMPTY;
        }
        LegacyAeItemMappings.applyNbt(stack, nbt);
        return stack;
    }
}
