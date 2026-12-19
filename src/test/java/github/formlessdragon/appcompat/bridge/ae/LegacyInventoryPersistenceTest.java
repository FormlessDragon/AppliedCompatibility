package github.formlessdragon.appcompat.bridge.ae;

import appeng.helpers.ItemStackHelper;
import appeng.parts.automation.UpgradeInventory;
import appeng.tile.inventory.AppEngInternalInventory;
import appeng.util.Platform;
import appeng.util.inv.filter.IAEItemFilter;
import com.mekeng.github.common.me.inventory.IGasInventory;
import com.mekeng.github.common.me.inventory.impl.GasInventory;
import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraftforge.items.IItemHandler;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class LegacyInventoryPersistenceTest {
    @BeforeAll
    static void initializeMinecraft() {
        Bootstrap.register();
    }

    @Test
    void uelInventoryCompoundRestoresNamedAndStandaloneInventories() {
        final NBTTagCompound entry = new ItemStack(Items.DYE, 1, 4).writeToNBT(new NBTTagCompound());
        entry.setInteger("Slot", 1);
        entry.setInteger("stackSize", 512);
        final NBTTagList entries = new NBTTagList();
        entries.appendTag(entry);
        final NBTTagCompound inventory = new NBTTagCompound();
        inventory.setInteger("Size", 2);
        inventory.setTag("Items", entries);
        final NBTTagCompound tile = new NBTTagCompound();
        tile.setTag("patterns", inventory);
        final AppEngInternalInventory patterns = new AppEngInternalInventory(null, 2, 1);
        assertEquals(1, patterns.getSlotLimit(0));
        patterns.setStackInSlot(0, new ItemStack(Items.APPLE));
        patterns.readFromNBT(tile, "patterns");
        assertTrue(patterns.getStackInSlot(0).isEmpty());
        assertEquals(512, patterns.getStackInSlot(1).getCount());
        assertEquals(4, patterns.getStackInSlot(1).getMetadata());
        patterns.readFromNBT(inventory);
        assertEquals(512, patterns.getStackInSlot(1).getCount());

        entry.removeTag("stackSize");
        final UpgradeInventory upgrades = new UpgradeInventory(2);
        upgrades.readFromNBT(inventory);
        assertSame(Items.DYE, upgrades.getStackInSlot(1).getItem());
        final NBTTagCompound saved = new NBTTagCompound();
        upgrades.writeToNBT(saved, "upgrades");
        final UpgradeInventory reloaded = new UpgradeInventory(2);
        reloaded.readFromNBT(saved, "upgrades");
        assertSame(Items.DYE, reloaded.getStackInSlot(1).getItem());
    }

    @Test
    void legacyFiltersAndIteratorsRespectInventorySlots() {
        final AppEngInternalInventory inventory = new AppEngInternalInventory(null, 2);
        assertNull(inventory.getTileEntity());
        final ItemStack item = new ItemStack(Items.APPLE);
        inventory.setFilter(new IAEItemFilter() {
            @Override
            public boolean allowExtract(final IItemHandler inv, final int slot, final int amount) {
                return false;
            }

            @Override
            public boolean allowInsert(final IItemHandler inv, final int slot, final ItemStack stack) {
                return slot == 1;
            }
        });
        assertSame(item, inventory.insertItem(0, item, false));
        assertTrue(inventory.insertItem(1, item, false).isEmpty());
        assertTrue(inventory.extractItem(1, 1, false).isEmpty());
        final var slots = inventory.iterator();
        assertTrue(slots.next().isEmpty());
        assertSame(Items.APPLE, slots.next().getItem());
        assertThrows(UnsupportedOperationException.class, slots::remove);
        inventory.setFilter(null);
        assertSame(Items.APPLE, inventory.extractItem(1, 1, false).getItem());
        final UpgradeInventory upgrades = new UpgradeInventory(1);
        upgrades.setStackInSlot(0, item);
        assertSame(item, upgrades.iterator().next());
    }

    @Test
    void subclassesCanLimitEachSlotWithoutAffectingItsNeighbors() {
        final AppEngInternalInventory inventory = new AppEngInternalInventory(null, 3, 8) {
            {
                this.maxStack[0] = 1;
                this.maxStack[1] = 0;
            }
        };
        final ItemStack input = new ItemStack(Items.APPLE, 10);
        assertEquals(9, inventory.insertItem(0, input, true).getCount());
        assertTrue(inventory.getStackInSlot(0).isEmpty());
        assertEquals(9, inventory.insertItem(0, input, false).getCount());
        assertEquals(10, inventory.insertItem(1, input, false).getCount());
        assertEquals(2, inventory.insertItem(2, input, false).getCount());
        assertEquals(1, inventory.getStackInSlot(0).getCount());
        assertTrue(inventory.getStackInSlot(1).isEmpty());
        assertEquals(8, inventory.getStackInSlot(2).getCount());
    }

    @Test
    void directListPreservesUnsignedByteSlotsAndLargeCountsWithoutAliasing() {
        final AppEngInternalInventory source = new AppEngInternalInventory(null, 300);
        source.setStackInSlot(200, new ItemStack(Items.APPLE, 128));
        source.setStackInSlot(257, new ItemStack(Items.DIAMOND, 1024));
        final NBTTagCompound data = new NBTTagCompound();
        source.writeToNBT(data, "items");
        final AppEngInternalInventory restored = new AppEngInternalInventory(null, 300);
        restored.readFromNBT(data, "items");
        assertTrue(restored.getStackInSlot(1).isEmpty());
        assertEquals(128, restored.getStackInSlot(200).getCount());
        assertSame(Items.DIAMOND, restored.getStackInSlot(257).getItem());
        assertEquals(1024, restored.getStackInSlot(257).getCount());
    }

    @Test
    void itemHelpersPreserveAttachedDataAndClearStaleLargeCounts() {
        final ItemStack stack = new ItemStack(Items.DIAMOND, 512);
        final NBTTagCompound attached = Platform.openNbtData(stack);
        attached.setString("filter", "test");
        assertSame(attached, Platform.openNbtData(stack));
        final NBTTagCompound saved = ItemStackHelper.stackToNBT(stack);
        assertTrue(ItemStack.areItemStacksEqual(stack, ItemStackHelper.stackFromNBT(saved)));
        stack.setCount(2);
        ItemStackHelper.stackWriteToNBT(stack, saved);
        assertFalse(saved.hasKey("stackSize"));
        assertEquals(2, ItemStackHelper.stackFromNBT(saved).getCount());
        saved.setInteger("Slot", 6);
        ItemStackHelper.stackWriteToNBT(new ItemStack(Items.APPLE), saved);
        assertFalse(saved.hasKey("tag"));
        assertEquals(6, saved.getInteger("Slot"));
        assertSame(Items.APPLE, ItemStackHelper.stackFromNBT(saved).getItem());
    }

    @Test
    void gasBusSeesTheSameTanksThroughBothAccessors() {
        final GasInventory inventory = new GasInventory(2, 8000);
        final IGasInventory legacyView = inventory;
        assertSame(inventory.tanks(), inventory.getTanks());
        assertSame(inventory.tanks(), legacyView.getTanks());
        inventory.setCap(16000);
        assertEquals(16000, inventory.getTanks()[0].getMaxGas());
    }
}
