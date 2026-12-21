package github.formlessdragon.appcompat.bridge.mmce;

import ae2.api.upgrades.Upgrades;
import ae2.core.definitions.AEItems;
import github.kasuminova.mmce.common.tile.MEItemInputBus;
import hellfirepvp.modularmachinery.common.lib.ItemsMM;
import hellfirepvp.modularmachinery.common.util.IOInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

public final class AppCompatMMCEHooks {

    private static boolean initialized;

    private AppCompatMMCEHooks() {
    }

    public static synchronized void init() {
        if (initialized) {
            return;
        }
        if (ItemsMM.meFluidInputBus == null || ItemsMM.meFluidOutputBus == null) {
            return;
        }
        initialized = true;
        register(ItemsMM.meFluidInputBus);
        register(ItemsMM.meFluidOutputBus);
    }

    public static void register(final Item item) {
        if (item != null) {
            Upgrades.add(AEItems.CAPACITY_CARD.item(), item, 5);
        }
    }

    public static void applyItemFilters(final MEItemInputBus bus, final NBTTagCompound data) {
        final IOInventory current = bus.getConfigInventory();
        final IOInventory incoming = IOInventory.deserialize(bus, data);
        if (incoming.getSlots() != current.getSlots()) {
            return;
        }
        // Keep open containers bound to the same inventory and run MMCE's slot
        // listener for newly configured slots and for filters removed by the card.
        for (int i = 0; i < current.getSlots(); i++) {
            final ItemStack stack = incoming.getStackInSlot(i);
            if (!ItemStack.areItemStacksEqual(current.getStackInSlot(i), stack)) {
                current.setStackInSlot(i, stack);
            }
        }
    }
}
