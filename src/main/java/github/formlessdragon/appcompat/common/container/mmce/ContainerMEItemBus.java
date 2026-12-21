package github.formlessdragon.appcompat.common.container.mmce;

import ae2.api.inventories.PlatformInventoryWrapper;
import ae2.api.stacks.AEItemKey;
import ae2.api.stacks.GenericStack;
import ae2.container.AEBaseContainer;
import ae2.container.slot.OutputSlot;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.ClickType;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.NonNullList;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraftforge.items.IItemHandler;
import org.jetbrains.annotations.NotNull;

import java.text.NumberFormat;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

abstract class ContainerMEItemBus extends AEBaseContainer {
    private boolean sendingStacks;
    private ClickType singleStackClick;

    ContainerMEItemBus(final InventoryPlayer inventory, final TileEntity owner) {
        super(inventory, owner);
    }

    // Both vanilla window packets write stack counts as signed bytes. Only wrap
    // bus slots during synchronization so clicks and extraction see real items.
    @Override
    public NonNullList<ItemStack> getInventory() {
        final boolean previous = this.sendingStacks;
        this.sendingStacks = isServerSide();
        try {
            return super.getInventory();
        } finally {
            this.sendingStacks = previous;
        }
    }

    @Override
    public void broadcastChanges() {
        final boolean previous = this.sendingStacks;
        this.sendingStacks = isServerSide();
        try {
            super.broadcastChanges();
        } finally {
            this.sendingStacks = previous;
        }
    }

    @Override
    public ItemStack slotClick(final int slotId, final int button, final ClickType type, final EntityPlayer player) {
        // Vanilla moves a whole visible slot onto the cursor, hotbar or ground.
        // Keep quick-move free to distribute a batch over several inventory slots.
        final ClickType previous = this.singleStackClick;
        this.singleStackClick = switch (type) {
            case PICKUP, SWAP, THROW -> type;
            default -> null;
        };
        try {
            return super.slotClick(slotId, button, type, player);
        } finally {
            this.singleStackClick = previous;
        }
    }

    protected final PlatformInventoryWrapper busInventory(final IItemHandler inventory) {
        return new PlatformInventoryWrapper(inventory) {
            @Override
            public @NotNull ItemStack getStackInSlot(final int slot) {
                final ItemStack stack = super.getStackInSlot(slot);
                if (sendingStacks && stack.getCount() > Byte.MAX_VALUE) {
                    return GenericStack.wrapInItemStack(GenericStack.fromItemStack(stack));
                }
                return stack;
            }

            @Override
            public void setItemDirect(final int slot, final ItemStack stack) {
                if (isClientSide()) {
                    final GenericStack wrapped = GenericStack.unwrapItemStack(stack);
                    if (wrapped != null && wrapped.what() instanceof AEItemKey key && wrapped.amount() > Byte.MAX_VALUE) {
                        super.setItemDirect(slot, key.toStack((int) Math.min(Integer.MAX_VALUE, wrapped.amount())));
                        return;
                    }
                }
                super.setItemDirect(slot, stack);
            }
        };
    }

    protected final class CachedItemSlot extends OutputSlot {
        CachedItemSlot(final PlatformInventoryWrapper inventory, final int slotIndex, final int x, final int y) {
            super(inventory, slotIndex, x, y);
        }

        @Override
        public ItemStack getStack() {
            final ItemStack stack = super.getStack();
            if (singleStackClick != null && !sendingStacks && !stack.isEmpty()) {
                final int limit = Math.min(stack.getMaxStackSize(), getPlayerInventory().getInventoryStackLimit());
                if (stack.getCount() > limit) {
                    final ItemStack portion = stack.copy();
                    portion.setCount(limit);
                    return portion;
                }
            }
            return stack;
        }

        @Override
        public void putStack(final ItemStack stack) {
            if (singleStackClick == ClickType.SWAP && stack.isEmpty()) {
                // Number keys clear the source instead of calling decrStackSize.
                decrStackSize(getStack().getCount());
                onSlotChanged();
                return;
            }
            super.putStack(stack);
        }

        @Override
        public List<ITextComponent> getCustomTooltip(final ItemStack carriedItem) {
            final ItemStack stack = getRawStack();
            if (stack.isEmpty()) {
                return super.getCustomTooltip(carriedItem);
            }
            final String amount = NumberFormat.getIntegerInstance(Locale.US).format(stack.getCount());
            return Collections.singletonList(new TextComponentTranslation("gui.meitembus.item_cached", amount));
        }
    }
}
