package appeng.core.features;

import appeng.api.definitions.IItemDefinition;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import java.util.Optional;

public final class DamagedItemDefinition extends ItemDefinition {

    private final int damage;
    private final IItemDefinition mapped;

    public DamagedItemDefinition(final String identifier, final Item item, final int damage) {
        super(identifier, item);
        this.damage = damage;
        this.mapped = null;
    }

    // Mapped parts can become different AE2S items. Resolve them only after registration.
    public DamagedItemDefinition(final IItemDefinition mapped) {
        super(mapped.identifier(), (Item) null);
        this.damage = 0;
        this.mapped = mapped;
    }

    @Override
    public Optional<Item> maybeItem() {
        return this.mapped == null ? super.maybeItem() : this.mapped.maybeItem();
    }

    @Override
    public boolean isEnabled() {
        return this.mapped == null ? super.isEnabled() : this.mapped.isEnabled();
    }

    @Override
    public Optional<ItemStack> maybeStack(final int stackSize) {
        if (this.mapped != null) {
            return this.mapped.maybeStack(stackSize);
        }
        if (stackSize <= 0) {
            throw new IllegalArgumentException("Stack size must be positive");
        }
        return this.maybeItem().map(item -> new ItemStack(item, stackSize, this.damage));
    }

    @Override
    public boolean isSameAs(final ItemStack comparableStack) {
        if (this.mapped != null) {
            return this.mapped.isSameAs(comparableStack);
        }
        return comparableStack != null
            && !comparableStack.isEmpty()
            && this.maybeItem().filter(item -> comparableStack.getItem() == item).isPresent()
            && comparableStack.getItemDamage() == this.damage;
    }
}
