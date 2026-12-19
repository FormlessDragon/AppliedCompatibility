package appeng.tile.inventory;

import appeng.helpers.ItemStackHelper;
import appeng.util.inv.IAEAppEngInventory;
import appeng.util.inv.InvOperation;
import appeng.util.inv.filter.IAEItemFilter;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.items.IItemHandlerModifiable;
import org.jspecify.annotations.NonNull;

import java.util.Arrays;
import java.util.Iterator;

public class AppEngInternalInventory implements IItemHandlerModifiable, Iterable<ItemStack> {

    private final IAEAppEngInventory host;
    private final ItemStack[] stacks;
    protected final int[] maxStack;
    protected IAEItemFilter filter;

    public AppEngInternalInventory(final IAEAppEngInventory inventory, final int size) {
        this(inventory, size, 64, null);
    }

    public AppEngInternalInventory(final IAEAppEngInventory host, final int slots, final int maxStack) {
        this(host, slots, maxStack, null);
    }

    public AppEngInternalInventory(final IAEAppEngInventory host, final int slots, final int maxStack, final IAEItemFilter filter) {
        this.host = host;
        this.stacks = new ItemStack[slots];
        Arrays.fill(this.stacks, ItemStack.EMPTY);
        this.maxStack = new int[slots];
        Arrays.fill(this.maxStack, maxStack);
        this.filter = filter;
    }

    @Override
    public Iterator<ItemStack> iterator() {
        return Arrays.asList(this.stacks).iterator();
    }

    public IAEAppEngInventory getTileEntity() {
        return this.host;
    }

    public void setFilter(final IAEItemFilter filter) {
        this.filter = filter;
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
        final ItemStack old = this.stacks[slot];
        this.stacks[slot] = stack == null ? ItemStack.EMPTY : stack;
        if (this.host != null) {
            this.host.onChangeInventory(this, slot, InvOperation.insert, old, this.stacks[slot]);
            this.host.saveChanges();
        }
    }

    @Override
    public int getSlotLimit(final int slot) {
        return this.maxStack[slot];
    }

    @Override
    public @NonNull ItemStack insertItem(final int slot, final @NonNull ItemStack stack, final boolean simulate) {
        if (stack == null || stack.isEmpty()) {
            return ItemStack.EMPTY;
        }
        if (this.filter != null && !this.filter.allowInsert(this, slot, stack)) {
            return stack;
        }
        final ItemStack existing = this.stacks[slot];
        final int limit = Math.min(getSlotLimit(slot), stack.getMaxStackSize());
        if (limit <= 0) {
            return stack;
        }
        if (!existing.isEmpty()) {
            if (!ItemStack.areItemsEqual(existing, stack) || !ItemStack.areItemStackTagsEqual(existing, stack)) {
                return stack;
            }
            final int space = limit - existing.getCount();
            if (space <= 0) {
                return stack;
            }
            final int toAdd = Math.min(space, stack.getCount());
            if (!simulate) {
                final ItemStack newStack = existing.copy();
                newStack.grow(toAdd);
                setStackInSlot(slot, newStack);
            }
            if (stack.getCount() <= toAdd) {
                return ItemStack.EMPTY;
            }
            final ItemStack remainder = stack.copy();
            remainder.shrink(toAdd);
            return remainder;
        }
        final int toAdd = Math.min(limit, stack.getCount());
        if (!simulate) {
            final ItemStack newStack = stack.copy();
            newStack.setCount(toAdd);
            setStackInSlot(slot, newStack);
        }
        if (stack.getCount() <= toAdd) {
            return ItemStack.EMPTY;
        }
        final ItemStack remainder = stack.copy();
        remainder.shrink(toAdd);
        return remainder;
    }

    @Override
    public @NonNull ItemStack extractItem(final int slot, final int amount, final boolean simulate) {
        if (amount <= 0) {
            return ItemStack.EMPTY;
        }
        if (this.filter != null && !this.filter.allowExtract(this, slot, amount)) {
            return ItemStack.EMPTY;
        }
        final ItemStack existing = this.stacks[slot];
        if (existing.isEmpty()) {
            return ItemStack.EMPTY;
        }
        final int toExtract = Math.min(amount, existing.getCount());
        final ItemStack extracted = existing.copy();
        extracted.setCount(toExtract);
        if (!simulate) {
            if (existing.getCount() <= toExtract) {
                setStackInSlot(slot, ItemStack.EMPTY);
            } else {
                final ItemStack newStack = existing.copy();
                newStack.shrink(toExtract);
                setStackInSlot(slot, newStack);
            }
        }
        return extracted;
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
