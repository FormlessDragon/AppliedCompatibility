package github.formlessdragon.appcompat.common.container.mmce;

import ae2.api.inventories.InternalInventory;
import ae2.api.upgrades.IUpgradeInventory;
import ae2.api.upgrades.Upgrades;
import github.formlessdragon.appcompat.bridge.mmce.AppCompatMMCEHooks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import org.jetbrains.annotations.NotNull;

/** A live AE2S view of the MMCE cards, shared by every open container. */
public class MirroredMachineUpgradeInventory implements IUpgradeInventory {

    private final InternalInventory backing;
    private final Item machine;
    private final int slots;

    public MirroredMachineUpgradeInventory(final Item machineItem, final int slots, final InternalInventory backing) {
        AppCompatMMCEHooks.init();
        this.backing = backing;
        this.machine = machineItem;
        this.slots = Math.min(slots, backing.size());
    }

    @Override
    public Item getUpgradableItem() {
        return this.machine;
    }

    @Override
    public int getInstalledUpgrades(final Item upgradeCard) {
        final int max = getMaxInstalled(upgradeCard);
        int installed = 0;
        for (int i = 0; i < size() && installed < max; i++) {
            final ItemStack stack = getStackInSlot(i);
            if (!stack.isEmpty() && stack.getItem() == upgradeCard) {
                installed++;
            }
        }
        return installed;
    }

    @Override
    public int getMaxInstalled(final Item upgradeCard) {
        return Upgrades.getMaxInstallable(upgradeCard, this.machine);
    }

    @Override
    public void readFromNBT(final NBTTagCompound data, final String subtag) {
        throw new UnsupportedOperationException("Mirrored machine upgrades are persisted by the MMCE host");
    }

    @Override
    public void writeToNBT(final NBTTagCompound data, final String subtag) {
        throw new UnsupportedOperationException("Mirrored machine upgrades are persisted by the MMCE host");
    }

    @Override
    public int size() {
        return this.slots;
    }

    @Override
    public @NotNull ItemStack getStackInSlot(final int slot) {
        return this.backing.getStackInSlot(slot);
    }

    @Override
    public void setItemDirect(final int slot, @NotNull final ItemStack stack) {
        this.backing.setItemDirect(slot, stack);
    }

    @Override
    public int getSlotLimit(final int slot) {
        return 1;
    }

    @Override
    public boolean isItemValid(final int slot, final ItemStack stack) {
        return !stack.isEmpty() && this.backing.isItemValid(slot, stack)
            && getInstalledUpgrades(stack.getItem()) < getMaxInstalled(stack.getItem());
    }

    // Older addon containers can still call these. The live view never needs a row copy.
    @Deprecated
    public void pullFromBacking() {
    }

    @Deprecated
    public void pushToBacking() {
    }
}
