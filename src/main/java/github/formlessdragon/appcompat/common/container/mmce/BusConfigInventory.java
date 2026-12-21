package github.formlessdragon.appcompat.common.container.mmce;

import ae2.api.stacks.AEKey;
import ae2.api.stacks.AEKeyType;
import ae2.api.stacks.GenericStack;
import ae2.util.ConfigGuiInventory;
import ae2.util.ConfigInventory;
import net.minecraft.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;
import java.util.function.BiConsumer;
import java.util.function.IntFunction;

/** The nine ghost slots shared by MMCE's fluid and gas input buses. */
final class BusConfigInventory extends ConfigGuiInventory {
    private final BiConsumer<Integer, AEKey> writeFilter;

    BusConfigInventory(final AEKeyType type, @Nullable final BiConsumer<Integer, AEKey> writeFilter) {
        super(ConfigInventory.configStacks(9).supportedType(type).allowOverstacking(true).build());
        this.writeFilter = writeFilter;
    }

    void pullFrom(final IntFunction<? extends AEKey> keyAt) {
        // Updating the display must never write an incomplete or stale row back to the bus.
        for (int i = 0; i < size(); i++) {
            final AEKey key = keyAt.apply(i);
            if (!Objects.equals(getDisplayKey(i), key)) {
                display(i, key);
            }
        }
    }

    @Override
    public void setItemDirect(final int slot, final ItemStack stack) {
        final GenericStack filter = convertToSuitableStack(stack);
        if (stack.isEmpty() || filter != null) {
            edit(slot, filter == null ? null : filter.what());
        }
    }

    void edit(final int slot, @Nullable final AEKey key) {
        if (slot < 0 || slot >= size() || key != null && !getDelegate().isAllowedIn(slot, key)) {
            return;
        }
        display(slot, key);
        if (this.writeFilter != null) {
            this.writeFilter.accept(slot, key);
        }
    }

    private void display(final int slot, @Nullable final AEKey key) {
        getDelegate().setStack(slot, key == null ? null : new GenericStack(key, 1));
    }
}
