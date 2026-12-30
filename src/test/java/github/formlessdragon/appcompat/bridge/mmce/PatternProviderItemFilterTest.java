package github.formlessdragon.appcompat.bridge.mmce;

import ae2.api.crafting.PatternDetailsHelper;
import ae2.api.inventories.PlatformInventoryWrapper;
import ae2.api.stacks.GenericStack;
import ae2.core.definitions.AEItems;
import appeng.tile.inventory.AppEngInternalInventory;
import github.formlessdragon.appcompat.AE2TestBootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class PatternProviderItemFilterTest {

    @BeforeAll
    static void initializeMinecraft() throws ReflectiveOperationException {
        AE2TestBootstrap.initialize();
    }

    @Test
    void terminalInventoryAcceptsSupergiantEncodedPatterns() {
        final var inventory = new PlatformInventoryWrapper(new AppEngInternalInventory(null, 36, 1,
            PatternProviderItemFilter.INSTANCE));
        final ItemStack pattern = PatternDetailsHelper.encodeProcessingPattern(
            List.of(GenericStack.fromItemStack(new ItemStack(Items.IRON_INGOT))),
            List.of(GenericStack.fromItemStack(new ItemStack(Items.IRON_NUGGET))));
        final var slot = inventory.getSlotInv(0);
        assertTrue(PatternDetailsHelper.isEncodedPattern(pattern));
        assertTrue(slot.addItems(pattern, true).isEmpty());
        assertTrue(inventory.getStackInSlot(0).isEmpty());
        assertTrue(slot.addItems(pattern).isEmpty());
        assertTrue(ItemStack.areItemStacksEqual(pattern, inventory.getStackInSlot(0)));
        assertSame(pattern, inventory.insertItem(0, pattern, false));
        assertTrue(ItemStack.areItemStacksEqual(pattern, inventory.extractItem(0, 1, false)));
        assertTrue(inventory.getStackInSlot(0).isEmpty());
    }

    @Test
    void terminalInventoryRejectsBlankPatternsAndOrdinaryItems() {
        final var inventory = new PlatformInventoryWrapper(new AppEngInternalInventory(null, 36, 1,
            PatternProviderItemFilter.INSTANCE));
        final ItemStack blank = AEItems.BLANK_PATTERN.stack();
        final ItemStack ordinary = new ItemStack(Items.IRON_INGOT);
        ordinary.getOrCreateSubCompound("test").setBoolean("encoded", true);
        assertSame(blank, inventory.insertItem(0, blank, false));
        assertSame(ordinary, inventory.insertItem(0, ordinary, false));
        assertTrue(inventory.getStackInSlot(0).isEmpty());
    }
}
