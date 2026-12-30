package github.formlessdragon.appcompat.bridge.mmce;

import ae2.api.crafting.PatternDetailsHelper;
import appeng.util.inv.filter.IAEItemFilter;
import net.minecraft.item.ItemStack;
import net.minecraftforge.items.IItemHandler;

public final class PatternProviderItemFilter implements IAEItemFilter {

    public static final PatternProviderItemFilter INSTANCE = new PatternProviderItemFilter();

    private PatternProviderItemFilter() {
    }

    @Override
    public boolean allowInsert(final IItemHandler inventory, final int slot, final ItemStack stack) {
        return !stack.isEmpty() && PatternDetailsHelper.isEncodedPattern(stack);
    }

    @Override
    public boolean allowExtract(final IItemHandler inventory, final int slot, final int amount) {
        return true;
    }
}
