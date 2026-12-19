package github.formlessdragon.appcompat.bridge.ae;

import appeng.api.storage.data.IAEFluidStack;
import appeng.api.storage.data.IAEItemStack;
import appeng.api.storage.data.IAEStack;
import appeng.fluids.util.AEFluidInventory;
import appeng.fluids.util.AEFluidStack;
import appeng.util.item.AEItemStack;
import github.kasuminova.mmce.common.util.AEFluidInventoryUpgradeable;
import gregtech.common.inventory.appeng.SerializableFluidList;
import gregtech.common.inventory.appeng.SerializableItemList;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class LegacyStackPersistenceTest {
    private static final long AMOUNT = (1L << 32) + 17;

    @BeforeAll
    static void initializeMinecraft() {
        Bootstrap.register();
    }

    @Test
    void mmceLoadsOccupiedTanksBeforeTheInputBusFilter() {
        // MMCE's precompiled tank reader invokes fromNBT with the original interface descriptor.
        final AEFluidInventoryUpgradeable tanks = new AEFluidInventoryUpgradeable(null, 9);
        final AEFluidInventory config = new AEFluidInventory(null, 9);
        tanks.setFluidInSlot(0, water(750));
        config.setFluidInSlot(2, AEFluidStack.fromFluidStack(new FluidStack(FluidRegistry.LAVA, 1)));
        final NBTTagCompound saved = new NBTTagCompound();
        tanks.writeToNBT(saved, "tanks");
        config.writeToNBT(saved, "config");

        final AEFluidInventoryUpgradeable loadedTanks = new AEFluidInventoryUpgradeable(null, 9);
        final AEFluidInventory loadedConfig = new AEFluidInventory(null, 9);
        loadedTanks.readFromNBT(saved, "tanks");
        loadedConfig.readFromNBT(saved, "config");
        assertEquals(750, loadedTanks.getFluidInSlot(0).getStackSize());
        assertSame(FluidRegistry.LAVA, loadedConfig.getFluidInSlot(2).getFluid());
        assertEquals(1, loadedConfig.getFluidInSlot(2).getStackSize());
        assertNull(loadedConfig.getFluidInSlot(0));
    }

    @Test
    void zeroAmountIdentifiesTheFluidWithoutChangingTheSourceOrCreatingStock() {
        final FluidStack sample = new FluidStack(FluidRegistry.WATER, 0);
        final IAEFluidStack record = AEFluidStack.fromFluidStack(sample);
        assertNotNull(record);
        assertSame(FluidRegistry.WATER, record.getFluid());
        assertEquals(0, sample.amount);
        assertEquals(0, record.getStackSize());
        assertFalse(record.isMeaningful());
        assertNull(AEFluidStack.fromFluidStack(new FluidStack(FluidRegistry.WATER, -1)));
    }

    @Test
    void unknownLegacyFluidLeavesOnlyItsOwnSlotEmpty() {
        final NBTTagCompound saved = new NBTTagCompound();
        final NBTTagCompound first = new NBTTagCompound();
        first.setString("FluidName", "appcompat_missing_fluid");
        setLegacyCounts(first);
        final NBTTagCompound last = first.copy();
        last.setString("FluidName", FluidRegistry.LAVA.getName());
        final NBTTagCompound slots = new NBTTagCompound();
        slots.setTag("#0", first);
        slots.setTag("#8", last);
        saved.setTag("config", slots);
        final AEFluidInventory config = new AEFluidInventory(null, 9);
        config.setFluidInSlot(0, water(1));
        config.readFromNBT(saved, "config");
        assertNull(config.getFluidInSlot(0));
        assertSame(FluidRegistry.LAVA, config.getFluidInSlot(8).getFluid());
        assertStack(config.getFluidInSlot(8));
    }

    @Test
    void gregTechDeserializesFluidListWithTheLegacyFactory() {
        final SerializableFluidList original = new SerializableFluidList();
        // GTCEu creates its first record from a zero-amount FluidStack, then adds the amount.
        original.add(water(1).setStackSize(AMOUNT).setCountRequestable(9).setCraftable(true));
        final SerializableFluidList restored = new SerializableFluidList();
        restored.deserializeNBT(original.serializeNBT());
        assertStack(restored.getFirstItem());
        assertSame(FluidRegistry.WATER, restored.getFirstItem().getFluid());
    }

    @Test
    void gregTechDeserializesItemListWithTheLegacyFactory() {
        final SerializableItemList original = new SerializableItemList();
        original.add(AEItemStack.fromItemStack(new ItemStack(Items.DIAMOND))
            .setStackSize(AMOUNT).setCountRequestable(9).setCraftable(true));
        final SerializableItemList restored = new SerializableItemList();
        restored.deserializeNBT(original.serializeNBT());
        assertStack(restored.getFirstItem());
        assertSame(Items.DIAMOND, restored.getFirstItem().getItem());
    }

    @Test
    void readsFlatUelFluidTagsWithoutAnAmountFieldOrMutatingTheSave() {
        final NBTTagCompound tag = new NBTTagCompound();
        tag.setString("FluidName", FluidRegistry.WATER.getName());
        tag.setByte("Count", (byte) 0);
        final NBTTagCompound variant = new NBTTagCompound();
        variant.setString("variant", "filtered");
        tag.setTag("Tag", variant);
        setLegacyCounts(tag);
        final NBTTagCompound before = tag.copy();
        final IAEFluidStack stack = AEFluidStack.fromNBT(tag);
        assertStack(stack);
        assertEquals(variant, stack.getFluidStack().tag);
        assertEquals(before, tag);
        final NBTTagCompound saved = new NBTTagCompound();
        stack.writeToNBT(saved);
        assertStack(AEFluidStack.fromNBT(saved));
    }

    @Test
    void readsFlatUelItemTagsIncludingMetadata() {
        final ItemStack item = new ItemStack(Items.DYE, 1, 4);
        final NBTTagCompound tag = item.writeToNBT(new NBTTagCompound());
        setLegacyCounts(tag);
        final IAEItemStack stack = AEItemStack.fromNBT(tag);
        assertStack(stack);
        assertTrue(stack.isSameType(item));
        final NBTTagCompound saved = new NBTTagCompound();
        stack.writeToNBT(saved);
        assertStack(AEItemStack.fromNBT(saved));
    }

    @Test
    void fluidPacketRoundTripPreservesCountsAndCraftability() {
        final ByteBuf data = Unpooled.buffer();
        try {
            water(1).setStackSize(AMOUNT).setCountRequestable(9).setCraftable(true).writeToPacket(data);
            assertStack(AEFluidStack.fromPacket(data));
            assertFalse(data.isReadable());
        } finally {
            data.release();
        }
    }

    private static IAEFluidStack water(final int amount) {
        return AEFluidStack.fromFluidStack(new FluidStack(FluidRegistry.WATER, amount));
    }

    private static void setLegacyCounts(final NBTTagCompound tag) {
        tag.setLong("Cnt", AMOUNT);
        tag.setLong("Req", 9);
        tag.setBoolean("Craft", true);
    }

    private static void assertStack(final IAEStack<?> stack) {
        assertNotNull(stack);
        assertEquals(AMOUNT, stack.getStackSize());
        assertEquals(9, stack.getCountRequestable());
        assertTrue(stack.isCraftable());
    }
}
