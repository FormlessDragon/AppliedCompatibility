package github.formlessdragon.appcompat.common.container.mmce;

import ae2.api.inventories.PlatformInventoryWrapper;
import ae2.api.stacks.AEItemKey;
import ae2.api.stacks.GenericStack;
import ae2.container.SlotSemantics;
import ae2.container.slot.FakeSlot;
import github.kasuminova.mmce.common.tile.MEItemInputBus;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.Slot;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import java.util.List;

public class ContainerMEItemInputBus extends ContainerMEItemBus {

    private final MEItemInputBus owner;

    public ContainerMEItemInputBus(final MEItemInputBus owner, final EntityPlayer player) {
        super(player.inventory, owner);
        this.owner = owner;

        final PlatformInventoryWrapper config = busInventory(owner.getConfigInventory());
        for (int y = 0; y < 4; y++) {
            for (int x = 0; x < 4; x++) {
                this.addSlot(new ItemConfigSlot(config, y * 4 + x, 8 + 18 * x, 35 + 18 * y), SlotSemantics.CONFIG);
            }
        }

        final PlatformInventoryWrapper internal = busInventory(owner.getInternalInventory());
        for (int y = 0; y < 4; y++) {
            for (int x = 0; x < 4; x++) {
                this.addSlot(new CachedItemSlot(internal, y * 4 + x, 98 + 18 * x, 35 + 18 * y), SlotSemantics.STORAGE);
            }
        }

        this.addPlayerInventorySlots(8, 195 - 72);

        this.registerClientAction("setConfigCount", String.class, this::setConfigCount);
        this.registerClientAction("setConfigStack", String.class, this::setConfigStack);
    }

    // Older clients sent only the registry name and metadata.
    private void setConfigStack(final String payload) {
        final int sep = payload.indexOf(':');
        if (sep <= 0) {
            return;
        }
        final int slotNumber;
        try {
            slotNumber = Integer.parseInt(payload.substring(0, sep));
        } catch (final NumberFormatException e) {
            return;
        }
        final String itemId = payload.substring(sep + 1);
        if (slotNumber < 0 || slotNumber >= this.inventorySlots.size()) {
            return;
        }
        final Slot slot = this.inventorySlots.get(slotNumber);
        if (!(slot instanceof ItemConfigSlot)) {
            return;
        }
        if (itemId.isEmpty()) {
            slot.putStack(ItemStack.EMPTY);
            return;
        }
        final int hash = itemId.indexOf('#');
        final int meta;
        try {
            meta = hash >= 0 ? Integer.parseInt(itemId.substring(hash + 1)) : 0;
        } catch (final NumberFormatException e) {
            return;
        }
        final Item item = Item.getByNameOrId(hash >= 0 ? itemId.substring(0, hash) : itemId);
        if (item != null) {
            slot.putStack(new ItemStack(item, 1, meta));
        }
    }

    public void fillRecipe(final List<ItemStack> inputs) {
        int cursor = 0;
        for (final Slot slot : this.inventorySlots) {
            if (cursor >= inputs.size()) {
                break;
            }
            if (slot instanceof ItemConfigSlot filter && slot.getStack().isEmpty()) {
                final ItemStack input = inputs.get(cursor++);
                if (input != null && !input.isEmpty()) {
                    filter.setFilterTo(input);
                }
            }
        }
    }

    public void setConfigStackClient(final int slotNumber, final ItemStack stack) {
        if (slotNumber >= 0 && slotNumber < this.inventorySlots.size() && getSlot(slotNumber) instanceof ItemConfigSlot filter) {
            filter.setFilterTo(stack);
        }
    }

    private void setConfigCount(final String payload) {
        final int sep = payload.indexOf(':');
        if (sep <= 0) {
            return;
        }
        final int slotNumber;
        final int amount;
        try {
            slotNumber = Integer.parseInt(payload.substring(0, sep));
            amount = Integer.parseInt(payload.substring(sep + 1));
        } catch (final NumberFormatException e) {
            return;
        }
        if (amount <= 0 || slotNumber < 0 || slotNumber >= this.inventorySlots.size()) {
            return;
        }
        final Slot slot = this.inventorySlots.get(slotNumber);
        if (!(slot instanceof ItemConfigSlot)) {
            return;
        }
        final ItemStack stack = slot.getStack();
        if (stack.isEmpty()) {
            return;
        }
        final ItemStack updated = stack.copy();
        updated.setCount(amount);
        slot.putStack(updated);
    }

    public void sendSetConfigCount(final int slotNumber, final int amount) {
        sendClientAction("setConfigCount", slotNumber + ":" + amount);
    }

    public MEItemInputBus getOwner() {
        return this.owner;
    }

    public static final class ItemConfigSlot extends FakeSlot {

        private ItemConfigSlot(final PlatformInventoryWrapper inventory, final int slotIndex, final int x, final int y) {
            super(inventory, slotIndex, x, y);
            setNotDraggable();
        }

        public static boolean isItemFilterStack(final ItemStack stack) {
            return toItemFilterStack(stack).isEmpty() == stack.isEmpty();
        }

        public static ItemStack getItemFilterStack(final ItemStack stack) {
            final ItemStack filterStack = toItemFilterStack(stack);
            return filterStack.isEmpty() ? ItemStack.EMPTY : filterStack.copy();
        }

        private static int saturatingAmount(final long amount) {
            if (amount < 1) {
                return 1;
            }
            if (amount > Integer.MAX_VALUE) {
                return Integer.MAX_VALUE;
            }
            return (int) amount;
        }

        private static ItemStack toItemFilterStack(final ItemStack stack) {
            if (stack.isEmpty()) {
                return ItemStack.EMPTY;
            }
            final GenericStack genericStack = GenericStack.unwrapItemStack(stack);
            if (genericStack != null) {
                if (genericStack.what() instanceof AEItemKey itemKey) {
                    return itemKey.toStack(saturatingAmount(genericStack.amount()));
                }
                return ItemStack.EMPTY;
            }
            return AEItemKey.of(stack) == null ? ItemStack.EMPTY : stack;
        }

        @Override
        public boolean canSetFilterTo(final ItemStack stack) {
            if (stack.isEmpty()) {
                return super.canSetFilterTo(stack);
            }
            final ItemStack filterStack = toItemFilterStack(stack);
            return !filterStack.isEmpty() && super.canSetFilterTo(filterStack);
        }

        @Override
        public void putStack(final ItemStack stack) {
            if (stack.isEmpty()) {
                super.putStack(ItemStack.EMPTY);
                return;
            }
            final ItemStack filterStack = toItemFilterStack(stack);
            if (!filterStack.isEmpty()) {
                super.putStack(filterStack.copy());
            }
        }

        @Override
        public void setFilterTo(final ItemStack stack) {
            // AE2's wrapped stack carries the tag and the full count even above 127.
            if (stack.isEmpty()) {
                super.setFilterTo(ItemStack.EMPTY);
                return;
            }
            final GenericStack filter = GenericStack.fromItemStack(stack);
            if (filter != null && filter.what() instanceof AEItemKey) {
                super.setFilterTo(GenericStack.wrapInItemStack(filter));
            }
        }

        @Override
        public void increase(final ItemStack stack) {
            putStack(stack);
        }

        @Override
        public void decrease(final ItemStack stack) {
            if (stack.isEmpty()) {
                final ItemStack current = getStack();
                if (current.isEmpty()) {
                    return;
                }
                final ItemStack updated = current.copy();
                updated.shrink(1);
                putStack(updated);
                return;
            }
            final ItemStack filterStack = toItemFilterStack(stack);
            if (!filterStack.isEmpty()) {
                final ItemStack current = getStack();
                if (ItemStack.areItemsEqual(current, filterStack) && ItemStack.areItemStackTagsEqual(current, filterStack)) {
                    final ItemStack updated = current.copy();
                    updated.setCount(saturatingAmount((long) current.getCount() + 1));
                    putStack(updated);
                } else {
                    // The click may pass the player's actual carried stack.
                    final ItemStack single = filterStack.copy();
                    single.setCount(1);
                    putStack(single);
                }
            }
        }

        @Override
        public void setGenericFilter(final GenericStack stack) {
            if (stack != null && stack.what() instanceof AEItemKey itemKey) {
                putStack(itemKey.toStack(saturatingAmount(stack.amount())));
            }
        }
    }
}
