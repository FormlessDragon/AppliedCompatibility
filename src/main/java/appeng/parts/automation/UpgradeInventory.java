package appeng.parts.automation;

import ae2.core.definitions.AEItems;
import ae2.util.Platform;
import appeng.api.config.Upgrades;
import appeng.helpers.ItemStackHelper;
import appeng.util.inv.IAEAppEngInventory;
import appeng.util.inv.InvOperation;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.items.IItemHandlerModifiable;
import org.jspecify.annotations.NonNull;

import java.util.Arrays;
import java.util.Iterator;

public class UpgradeInventory implements IItemHandlerModifiable, Iterable<ItemStack> {

    protected final ItemStack[] stacks;
    private final IAEAppEngInventory host;

    public UpgradeInventory() {
        this(5);
    }

    public UpgradeInventory(final int slots) {
        this(null, slots);
    }

    protected UpgradeInventory(final IAEAppEngInventory host, final int slots) {
        this.host = host;
        this.stacks = new ItemStack[slots];
        Arrays.fill(this.stacks, ItemStack.EMPTY);
    }

    @Override
    public Iterator<ItemStack> iterator() {
        return Arrays.asList(this.stacks).iterator();
    }

    public int getInstalledUpgrades(final Upgrades u) {
        // MMCE restores tank capacity from this inventory before a GUI exists.
        final var card = switch (u) {
            case CAPACITY -> AEItems.CAPACITY_CARD;
            case REDSTONE -> AEItems.REDSTONE_CARD;
            case SPEED -> AEItems.SPEED_CARD;
            case FUZZY -> AEItems.FUZZY_CARD;
            case INVERTER -> AEItems.INVERTER_CARD;
            case CRAFTING -> AEItems.CRAFTING_CARD;
            case PATTERN_CAPACITY -> AEItems.PATTERN_EXPANSION_CARD;
        };
        int installed = 0;
        for (final ItemStack stack : this.stacks) {
            if (!stack.isEmpty() && card.is(stack)) {
                installed++;
            }
        }
        return installed;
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
        updateSlot(slot, stack == null ? ItemStack.EMPTY : stack, InvOperation.SET);
    }

    private void updateSlot(final int slot, final ItemStack stack, final InvOperation operation) {
        final ItemStack previous = this.stacks[slot];
        this.stacks[slot] = stack;
        if (this.host != null && Platform.isServer() && !ItemStack.areItemStacksEqual(previous, stack)) {
            this.host.onChangeInventory(this, slot, operation, previous, stack);
            this.host.saveChanges();
        }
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
            updateSlot(slot, toStore, InvOperation.INSERT);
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
            updateSlot(slot, ItemStack.EMPTY, InvOperation.EXTRACT);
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
