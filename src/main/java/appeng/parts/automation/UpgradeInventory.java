package appeng.parts.automation;

import appeng.api.config.Upgrades;
import appeng.helpers.ItemStackHelper;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.items.IItemHandlerModifiable;
import org.jspecify.annotations.NonNull;

import java.util.Arrays;
import java.util.Iterator;

public class UpgradeInventory implements IItemHandlerModifiable, Iterable<ItemStack> {

    protected final ItemStack[] stacks;

    public UpgradeInventory() {
        this(5);
    }

    public UpgradeInventory(final int slots) {
        this.stacks = new ItemStack[slots];
        Arrays.fill(this.stacks, ItemStack.EMPTY);
    }

    @Override
    public Iterator<ItemStack> iterator() {
        return Arrays.asList(this.stacks).iterator();
    }

    public int getInstalledUpgrades(final Upgrades u) {
        return 0;
    }

    @Override
    public int getSlots() {
        return this.stacks.length;
    }

    @Override
    public @NonNull ItemStack getStackInSlot(final int slot) {
        return this.stacks[slot];
    }

    @Override
    public void setStackInSlot(final int slot, final @NonNull ItemStack stack) {
        this.stacks[slot] = stack == null ? ItemStack.EMPTY : stack;
    }

    @Override
    public int getSlotLimit(final int slot) {
        return 1;
    }

    @Override
    public @NonNull ItemStack insertItem(final int slot, final @NonNull ItemStack stack, final boolean simulate) {
        if (stack == null || stack.isEmpty()) {
            return ItemStack.EMPTY;
        }
        if (!this.stacks[slot].isEmpty()) {
            return stack;
        }
        if (!simulate) {
            final ItemStack toStore = stack.copy();
            toStore.setCount(1);
            this.stacks[slot] = toStore;
        }
        if (stack.getCount() <= 1) {
            return ItemStack.EMPTY;
        }
        final ItemStack remainder = stack.copy();
        remainder.shrink(1);
        return remainder;
    }

    @Override
    public @NonNull ItemStack extractItem(final int slot, final int amount, final boolean simulate) {
        if (amount <= 0 || this.stacks[slot].isEmpty()) {
            return ItemStack.EMPTY;
        }
        final ItemStack existing = this.stacks[slot];
        if (!simulate) {
            this.stacks[slot] = ItemStack.EMPTY;
        }
        return existing.copy();
    }

    public void readFromNBT(final NBTTagCompound data) {
        ItemStackHelper.readInventory(this.stacks, data, "Items");
    }

    public void readFromNBT(final NBTTagCompound data, final String name) {
        ItemStackHelper.readInventory(this.stacks, data, name);
    }

    public void writeToNBT(final NBTTagCompound data, final String name) {
        ItemStackHelper.writeInventory(this.stacks, data, name);
    }
}
