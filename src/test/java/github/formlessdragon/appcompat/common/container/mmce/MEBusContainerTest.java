package github.formlessdragon.appcompat.common.container.mmce;

import ae2.api.inventories.PlatformInventoryWrapper;
import ae2.api.stacks.AEFluidKey;
import ae2.api.stacks.AEKeyTypes;
import ae2.api.stacks.GenericStack;
import ae2.container.guisync.DataSynchronization;
import ae2.container.slot.FakeSlot;
import ae2.core.definitions.AEItems;
import ae2.helpers.InventoryAction;
import appeng.api.config.Upgrades;
import appeng.fluids.util.AEFluidStack;
import github.formlessdragon.appcompat.AE2TestBootstrap;
import github.formlessdragon.appcompat.bridge.mmce.AppCompatMMCEHooks;
import github.kasuminova.mmce.common.tile.MEFluidInputBus;
import github.kasuminova.mmce.common.tile.MEGasInputBus;
import github.kasuminova.mmce.common.tile.MEItemInputBus;
import github.kasuminova.mmce.common.tile.MEItemOutputBus;
import github.kasuminova.mmce.common.util.AEFluidInventoryUpgradeable;
import io.netty.buffer.Unpooled;
import me.ramidzkh.mekae2.ae2.AEGasKey;
import me.ramidzkh.mekae2.ae2.AEGasKeyType;
import mekanism.api.gas.Gas;
import mekanism.api.gas.GasRegistry;
import mekanism.api.gas.GasStack;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.init.Items;
import net.minecraft.inventory.ClickType;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.IContainerListener;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;
import net.minecraft.network.play.server.SPacketSetSlot;
import net.minecraft.network.play.server.SPacketWindowItems;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.NonNullList;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fml.common.thread.SidedThreadGroups;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import sun.misc.Unsafe;

import java.io.IOException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

class MEBusContainerTest {
    private static Gas gasA;
    private static Gas gasB;
    private TestWorld world;
    private EntityPlayerMP player;

    @BeforeAll
    static void initializeMinecraft() throws Exception {
        AE2TestBootstrap.initialize();
        if (!AEKeyTypes.getAll().contains(AEGasKeyType.TYPE)) {
            AEKeyTypes.register(AEGasKeyType.TYPE);
        }
        gasA = GasRegistry.register(new Gas("appcompat_test_a", 0x999999));
        gasB = GasRegistry.register(new Gas("appcompat_test_b", 0x555555));
    }

    @BeforeEach
    void setUp() throws Exception {
        // Keep real MMCE tiles, AE2S slots and container synchronization without starting a game.
        final var field = Unsafe.class.getDeclaredField("theUnsafe");
        field.setAccessible(true);
        final Unsafe unsafe = (Unsafe) field.get(null);
        world = (TestWorld) unsafe.allocateInstance(TestWorld.class);
        player = (EntityPlayerMP) unsafe.allocateInstance(EntityPlayerMP.class);
        player.world = world;
        player.inventory = new InventoryPlayer(player);
    }

    @Test
    void reopeningAndLoadingPreserveEveryFilterAndTheIndependentTankContents() throws Exception {
        onServer(() -> {
            final FluidBus bus = world.place(new FluidBus());
            final var first = new ContainerMEFluidInputBus(bus, player);
            first.broadcastChanges();
            final var water = AEFluidKey.of(FluidRegistry.WATER);
            final var lava = AEFluidKey.of(FluidRegistry.LAVA);
            first.setFilter(0, GenericStack.wrapInItemStack(water, 1000));
            ((FakeSlot) first.getSlot(1)).setGenericFilter(new GenericStack(lava, 1000));
            first.receiveClientAction("setConfigFluid", "\"8:water\"");
            first.onContainerClosed(player);
            assertSame(FluidRegistry.LAVA, bus.getConfig().getFluidInSlot(1).getFluid());
            assertSame(FluidRegistry.WATER, bus.getConfig().getFluidInSlot(8).getFluid());
            bus.getTanks().setFluidInSlot(8, AEFluidStack.fromKey(lava, 761));
            final NBTTagCompound original = bus.downloadSettings();
            bus.updates = 0;
            for (int i = 0; i < 3; i++) {
                final var reopened = new ContainerMEFluidInputBus(bus, player);
                reopened.broadcastChanges();
                reopened.broadcastChanges();
                assertEquals(original, bus.downloadSettings());
                assertEquals(water, ((FakeSlot) reopened.getSlot(0)).getGenericDisplayKey());
                assertEquals(lava, ((FakeSlot) reopened.getSlot(1)).getGenericDisplayKey());
                assertTrue(reopened.getSlot(2).getStack().isEmpty());
                assertEquals(water, ((FakeSlot) reopened.getSlot(8)).getGenericDisplayKey());
                assertEquals(lava, reopened.tankFluids.keyAt(8));
                assertEquals(761, reopened.tankFluids.amountAt(8));
                reopened.onContainerClosed(player);
            }
            assertEquals(0, bus.updates, "Viewing a bus should not mark its tanks dirty");
            final NBTTagCompound saved = new NBTTagCompound();
            bus.writeCustomNBT(saved);
            final FluidBus loaded = world.place(new FluidBus());
            loaded.readCustomNBT(saved);
            new ContainerMEFluidInputBus(loaded, player).broadcastChanges();
            assertEquals(original, loaded.downloadSettings());
            assertEquals(761, loaded.getTanks().getFluidInSlot(8).getStackSize());
        });
    }

    @Test
    void sparseAndTaggedFiltersSurviveStaleViewersReplacingAndClearingOtherSlots() throws Exception {
        onServer(() -> {
            final FluidBus bus = world.place(new FluidBus());
            final var a = new ContainerMEFluidInputBus(bus, player);
            final var b = new ContainerMEFluidInputBus(bus, player);
            final var tagged = new FluidStack(FluidRegistry.WATER, 37, new NBTTagCompound());
            tagged.tag.setString("variant", "hot");
            bus.getConfig().setFluidInSlot(7, AEFluidStack.fromFluidStack(tagged));
            a.broadcastChanges();
            b.broadcastChanges();
            a.receiveClientAction("setConfigFluid", "\"4:lava\"");
            b.receiveClientAction("setConfigFluid", "\"2:water\"");
            b.broadcastChanges();
            assertSame(FluidRegistry.LAVA, bus.getConfig().getFluidInSlot(4).getFluid());
            assertSame(FluidRegistry.WATER, bus.getConfig().getFluidInSlot(2).getFluid());
            a.setFilter(4, GenericStack.wrapInItemStack(AEFluidKey.of(FluidRegistry.WATER), 1));
            assertSame(FluidRegistry.WATER, bus.getConfig().getFluidInSlot(4).getFluid());
            ((FakeSlot) b.getSlot(2)).decrease(ItemStack.EMPTY);
            assertNull(bus.getConfig().getFluidInSlot(2));
            assertSame(FluidRegistry.WATER, bus.getConfig().getFluidInSlot(4).getFluid());
            a.receiveClientAction("setConfigFluid", "\"4:\"");
            assertNull(bus.getConfig().getFluidInSlot(4));
            for (String invalid : new String[]{"-1:lava", "9:lava", "7:missing_fluid", "x:lava", "7"}) {
                a.receiveClientAction("setConfigFluid", "\"" + invalid + "\"");
            }
            a.getSlot(7).putStack(GenericStack.wrapInItemStack(AEGasKey.of(gasA), 100));
            a.broadcastChanges();
            assertEquals(37, bus.getConfig().getFluidInSlot(7).getStackSize());
            assertEquals(tagged.tag, bus.getConfig().getFluidInSlot(7).getFluidStack().tag);
            assertEquals(AEFluidKey.of(tagged), a.configFluids.keyAt(7));
            assertNull(a.configFluids.keyAt(0));
        });
    }

    @Test
    void allNineSlotsReachTheClientWithoutWritingBackToItsTile() {
        final FluidBus bus = world.place(new FluidBus());
        final var server = new ContainerMEFluidInputBus(bus, player);
        final FluidBus clientBus = new FluidBus();
        final var client = new ContainerMEFluidInputBus(clientBus, player) {
            @Override public boolean isClientSide() { return true; }
        };
        for (int i = 8; i >= 0; i--) {
            final FluidStack variant = new FluidStack(FluidRegistry.WATER, 1, new NBTTagCompound());
            variant.tag.setInteger("variant", i);
            server.setFilter(i, GenericStack.wrapInItemStack(AEFluidKey.of(variant), 5));
        }
        final var reopened = new ContainerMEFluidInputBus(bus, player);
        reopened.broadcastChanges();
        final var data = Unpooled.buffer();
        try {
            new DataSynchronization(reopened).writeFull(data);
            client.receiveServerSyncData(data);
            assertFalse(data.isReadable());
        } finally {
            data.release();
        }
        for (int i = 0; i < 9; i++) {
            client.putStackInSlot(i, reopened.getSlot(i).getStack().copy());
            final var key = ((FakeSlot) client.getSlot(i)).getGenericDisplayKey();
            assertEquals(i, assertInstanceOf(AEFluidKey.class, key).toStack(1).tag.getInteger("variant"));
            assertEquals(key, client.configFluids.keyAt(i));
            assertNull(clientBus.getConfig().getFluidInSlot(i));
        }
    }

    @Test
    void gasSlotsAlsoPreserveHolesAndIndependentEditsAcrossReopenAndReload() {
        final GasBus bus = world.place(new GasBus());
        final var first = new ContainerMEGasInputBus(bus, player);
        first.setFilter(7, GenericStack.wrapInItemStack(AEGasKey.of(gasA), 40));
        first.receiveClientAction("setConfigGas", "\"3:appcompat_test_b\"");
        first.onContainerClosed(player);
        final var reopened = new ContainerMEGasInputBus(bus, player);
        reopened.broadcastChanges();
        assertSame(gasB, bus.getConfig().getGasStack(3).getGas());
        assertSame(gasA, bus.getConfig().getGasStack(7).getGas());
        assertNull(reopened.configGases.keyAt(0));
        assertEquals(AEGasKey.of(gasA), ((FakeSlot) reopened.getSlot(7)).getGenericDisplayKey());
        bus.getConfig().setGas(8, new GasStack(gasB, 41));
        ((FakeSlot) reopened.getSlot(3)).clearStack();
        final NBTTagCompound saved = new NBTTagCompound();
        bus.writeCustomNBT(saved);
        final GasBus loaded = world.place(new GasBus());
        loaded.readCustomNBT(saved);
        new ContainerMEGasInputBus(loaded, player).broadcastChanges();
        assertNull(loaded.getConfig().getGasStack(3));
        assertSame(gasA, loaded.getConfig().getGasStack(7).getGas());
        assertEquals(41, loaded.getConfig().getGasStack(8).amount);
    }

    @Test
    void largeStackCountsSurviveBothVanillaWindowPacketsWithoutChangingSlotInteractions() throws Exception {
        final var wrapped = AEItems.WRAPPED_GENERIC_STACK.item();
        if (!ForgeRegistries.ITEMS.containsKey(wrapped.getRegistryName())) {
            ForgeRegistries.ITEMS.register(wrapped);
        }
        final var bus = world.place(new ItemBus());
        final var server = new ContainerMEItemInputBus(bus, player);
        final var client = new ContainerMEItemInputBus(new ItemBus(), player) {
            @Override public boolean isClientSide() { return true; }
        };
        final ItemStack stack = new ItemStack(Items.DYE, 512, 4);
        stack.getOrCreateSubCompound("test").setBoolean("blue", true);
        server.setFilter(15, stack);
        bus.getInternalInventory().setStackInSlot(0, stack.copy());
        final var data = new PacketBuffer(Unpooled.buffer());
        try {
            new SPacketWindowItems(1, server.getInventory()).writePacketData(data);
            final var window = new SPacketWindowItems();
            window.readPacketData(data);
            client.setAll(window.getItemStacks());
            assertTrue(ItemStack.areItemStacksEqual(stack, client.getSlot(15).getStack()));
            assertTrue(ItemStack.areItemStacksEqual(stack, client.getSlot(16).getStack()));
            assertTrue(ItemStack.areItemStacksEqual(stack, server.getSlot(16).getStack()));
            server.addListener(new IContainerListener() {
                @Override public void sendAllContents(Container c, NonNullList<ItemStack> contents) { }
                @Override public void sendWindowProperty(Container c, int id, int value) { }
                @Override public void sendAllWindowProperties(Container c, IInventory inventory) { }
                @Override public void sendSlotContents(Container c, int slot, ItemStack value) {
                    try {
                        new SPacketSetSlot(1, slot, value).writePacketData(data);
                        final var update = new SPacketSetSlot();
                        update.readPacketData(data);
                        client.putStackInSlot(update.getSlot(), update.getStack());
                    } catch (IOException e) {
                        throw new AssertionError(e);
                    }
                }
            });
            for (int count : new int[]{127, 128, 256, 4096, Integer.MAX_VALUE, 1, 0}) {
                final var next = stack.copy();
                next.setCount(count);
                server.setFilter(15, next);
                bus.getInternalInventory().setStackInSlot(0, next.copy());
                server.broadcastChanges();
                assertEquals(count, client.getSlot(15).getStack().getCount());
                assertEquals(count, client.getSlot(16).getStack().getCount());
                assertTrue(ItemStack.areItemStacksEqual(next, server.getSlot(16).getStack()));
            }
            assertFalse(data.isReadable());
        } finally {
            data.release();
        }
    }

    @Test
    void pastingAnItemCardKeepsOpenSlotsConnectedToTheBus() {
        final var source = world.place(new ItemBus());
        final var first = new ItemStack(Items.DYE, 512, 4);
        first.getOrCreateSubCompound("batch").setInteger("id", 7);
        source.getConfigInventory().setStackInSlot(7, first);
        source.getConfigInventory().setStackInSlot(14, new ItemStack(Items.APPLE, 16));
        final var target = world.place(new ItemBus());
        final var ui = new ContainerMEItemInputBus(target, player);
        ui.setFilter(3, new ItemStack(Items.DIAMOND));
        AppCompatMMCEHooks.applyItemFilters(target, source.downloadSettings().getCompoundTag("configInventory"));
        ui.broadcastChanges();
        assertTrue(ui.getSlot(3).getStack().isEmpty());
        assertTrue(ItemStack.areItemStacksEqual(first, ui.getSlot(7).getStack()));
        assertEquals(16, ui.getSlot(14).getStack().getCount());
        ui.receiveClientAction("setConfigCount", "\"7:256\"");
        assertEquals(256, target.getConfigInventory().getStackInSlot(7).getCount());
        assertEquals(512, first.getCount());
        AppCompatMMCEHooks.applyItemFilters(target, new NBTTagCompound());
        assertEquals(256, target.getConfigInventory().getStackInSlot(7).getCount());
    }

    @Test
    void largeOutputStacksStayWithinPlayerLimitsWhenPickedUpOrMoved() {
        final var bus = world.place(new OutputBus());
        final var ui = new ContainerMEItemOutputBus(bus, player);
        final var inventory = bus.getInternalInventory();
        final var batch = new ItemStack(Items.DIAMOND, 512);
        batch.getOrCreateSubCompound("batch").setInteger("id", 1);
        inventory.setStackInSlot(0, batch.copy());
        assertTrue(ui.getSlot(0).canTakeStack(player));
        ui.slotClick(0, 0, ClickType.PICKUP, player);
        assertEquals(64, player.inventory.getItemStack().getCount());
        assertTrue(ItemStack.areItemStackTagsEqual(batch, player.inventory.getItemStack()));
        assertEquals(448, inventory.getStackInSlot(0).getCount());
        ui.slotClick(0, 1, ClickType.SWAP, player);
        assertEquals(64, player.inventory.getStackInSlot(1).getCount());
        assertEquals(384, inventory.getStackInSlot(0).getCount());
        ui.slotClick(0, 0, ClickType.QUICK_MOVE, player);
        assertTrue(inventory.getStackInSlot(0).isEmpty());
        assertEquals(448, player.inventory.mainInventory.stream().mapToInt(ItemStack::getCount).sum());
        assertTrue(player.inventory.mainInventory.stream().allMatch(s -> s.getCount() <= 64));
        player.inventory.setItemStack(ItemStack.EMPTY);
        inventory.setStackInSlot(35, new ItemStack(Items.ENDER_PEARL, Integer.MAX_VALUE));
        ui.slotClick(35, 1, ClickType.PICKUP, player);
        assertEquals(8, player.inventory.getItemStack().getCount());
        assertEquals(Integer.MAX_VALUE - 8, inventory.getStackInSlot(35).getCount());
        for (int i = 0; i < player.inventory.mainInventory.size(); i++) {
            player.inventory.setInventorySlotContents(i, new ItemStack(Items.DIAMOND, 64));
        }
        player.inventory.setInventorySlotContents(9, new ItemStack(Items.ENDER_PEARL, 15));
        ui.slotClick(35, 0, ClickType.QUICK_MOVE, player);
        assertEquals(16, player.inventory.getStackInSlot(9).getCount());
        assertEquals(Integer.MAX_VALUE - 9, inventory.getStackInSlot(35).getCount());
    }

    @Test
    void changingAnItemFilterCannotConsumeTheCarriedStackOrOverflowTheCount() {
        final var bus = world.place(new ItemBus());
        final var ui = new ContainerMEItemInputBus(bus, player);
        ui.setFilter(15, new ItemStack(Items.DIAMOND, 12));
        final var held = new ItemStack(Items.DYE, 48, 4);
        held.getOrCreateSubCompound("filter").setString("variant", "blue");
        player.inventory.setItemStack(held);
        ui.doAction(player, InventoryAction.SPLIT_OR_PLACE_SINGLE, 15, 0);
        assertEquals(48, player.inventory.getItemStack().getCount());
        final var filter = bus.getConfigInventory().getStackInSlot(15);
        assertEquals(1, filter.getCount());
        assertTrue(ItemStack.areItemsEqual(held, filter));
        assertTrue(ItemStack.areItemStackTagsEqual(held, filter));
        ui.receiveClientAction("setConfigCount", "\"15:2147483647\"");
        ui.doAction(player, InventoryAction.SPLIT_OR_PLACE_SINGLE, 15, 0);
        assertEquals(Integer.MAX_VALUE, bus.getConfigInventory().getStackInSlot(15).getCount());
        assertEquals(48, held.getCount());
    }

    @Test
    void closingAnotherViewCannotUndoTheOutputStackSize() {
        final var bus = world.place(new OutputBus());
        final var first = new ContainerMEItemOutputBusStackSize(player.inventory, bus);
        final var second = new ContainerMEItemOutputBusStackSize(player.inventory, bus);
        final var client = new ContainerMEItemOutputBusStackSize(player.inventory, new OutputBus()) {
            @Override public boolean isClientSide() { return true; }
        };
        final var sync = new DataSynchronization(second);
        final var buffer = Unpooled.buffer();
        try {
            sync.writeFull(buffer);
            client.receiveServerSyncData(buffer);
            first.setStackSize(2048);
            second.broadcastChanges();
            sync.writeUpdate(buffer);
            client.receiveServerSyncData(buffer);
            assertEquals(2048, client.getStackSize());
            assertFalse(buffer.isReadable());
        } finally {
            buffer.release();
        }
        first.setStackSize(1234);
        second.onContainerClosed(player);
        assertEquals(1234, bus.getConfiguredStackSize());
        first.setStackSize(0);
        assertEquals(1, bus.getConfiguredStackSize());
    }

    @Test
    void upgradesFollowTheLiveInventoryEvenBetweenBroadcasts() throws Exception {
        onServer(() -> {
            final var bus = world.place(new FluidBus());
            final var backing = new PlatformInventoryWrapper(bus.getInventoryByName("upgrades"));
            final Item machine = new Item().setRegistryName("appcompat", "test_bus");
            AppCompatMMCEHooks.register(machine);
            final var a = new MirroredMachineUpgradeInventory(machine, 5, backing);
            final var b = new MirroredMachineUpgradeInventory(machine, 5, backing);
            final var card = AEItems.CAPACITY_CARD.item();
            assertEquals(5, a.getMaxInstalled(card));
            assertFalse(a.isItemValid(0, new ItemStack(Items.DIAMOND)));
            assertEquals(2, a.insertItem(0, new ItemStack(card, 3), true).getCount());
            assertTrue(b.isEmpty());
            assertEquals(2, a.insertItem(0, new ItemStack(card, 3), false).getCount());
            assertEquals(1, b.getInstalledUpgrades(card));
            assertTrue(b.insertItem(4, new ItemStack(card), false).isEmpty());
            assertEquals(2, a.getInstalledUpgrades(card));
            assertEquals(1, a.extractItem(4, 1, false).getCount());
            assertEquals(1, b.getInstalledUpgrades(card));
            assertTrue(b.extractItem(4, 1, false).isEmpty());
            assertEquals(32000, ((AEFluidInventoryUpgradeable) bus.getTanks()).getCapacity());
        });
    }

    @Test
    void twoOpenUpgradeViewsCannotRemoveOrDuplicateEachOthersCards() throws Exception {
        onServer(() -> {
            final FluidBus bus = world.place(new FluidBus());
            final var a = new ContainerMEFluidInputBus(bus, player);
            final var b = new ContainerMEFluidInputBus(bus, player);
            a.getSlot(9).putStack(new ItemStack(AEItems.CAPACITY_CARD.item()));
            b.getSlot(13).putStack(new ItemStack(AEItems.CAPACITY_CARD.item()));
            assertEquals(2, bus.getInstalledUpgrades(Upgrades.CAPACITY));
            a.broadcastChanges();
            b.broadcastChanges();
            assertEquals(128000, a.capacity);
            assertEquals(1, a.getSlot(9).decrStackSize(1).getCount());
            assertTrue(b.getSlot(9).decrStackSize(1).isEmpty());
            assertEquals(1, bus.getInstalledUpgrades(Upgrades.CAPACITY));
        });
    }

    @Test
    void capacityFollowsRealUpgradeChangesWithoutAnOpenContainer() throws Exception {
        onServer(() -> {
            final FluidBus bus = world.place(new FluidBus());
            final var upgrades = bus.getInventoryByName("upgrades");
            final var tanks = (AEFluidInventoryUpgradeable) bus.getTanks();
            final var card = new ItemStack(AEItems.CAPACITY_CARD.item());
            assertTrue(upgrades.insertItem(4, card, true).isEmpty());
            assertEquals(8000, tanks.getCapacity());
            assertTrue(upgrades.insertItem(4, card, false).isEmpty());
            assertEquals(1, bus.getInstalledUpgrades(Upgrades.CAPACITY));
            assertEquals(32000, tanks.getCapacity());
            final var ui = new ContainerMEFluidInputBus(bus, player);
            ui.broadcastChanges();
            assertEquals(32000, ui.capacity);
            ui.onContainerClosed(player);
            upgrades.setStackInSlot(1, card.copy());
            assertEquals(128000, tanks.getCapacity());
            upgrades.extractItem(4, 1, true);
            assertEquals(128000, tanks.getCapacity());
            upgrades.extractItem(4, 1, false);
            assertEquals(32000, tanks.getCapacity());
            upgrades.setStackInSlot(1, ItemStack.EMPTY);
            assertEquals(8000, tanks.getCapacity());
        });
    }

    @Test
    void gasSurplusSurvivesDowngradePartialReturnAndSaveWithoutAcceptingMore() {
        final GasBus bus = world.place(new GasBus());
        final var tanks = bus.getTanks();
        tanks.setCap(32000);
        tanks.setGas(0, new GasStack(gasA, 23000));
        tanks.setCap(8000);
        assertEquals(23000, tanks.getGasStack(0).amount);
        assertEquals(0, tanks.addGas(0, new GasStack(gasA, 100), true));
        assertEquals(0, tanks.addGas(0, new GasStack(gasA, 100), false));
        assertEquals(23000, tanks.getGasStack(0).amount);
        tanks.setGas(0, new GasStack(gasA, 12000));
        final NBTTagCompound saved = new NBTTagCompound();
        bus.writeCustomNBT(saved);
        final GasBus loaded = world.place(new GasBus());
        loaded.readCustomNBT(saved);
        assertEquals(12000, loaded.getTanks().getGasStack(0).amount);
        assertEquals(8000, loaded.getTanks().tanks()[0].getMaxGas());
        assertEquals(5000, loaded.getTanks().removeGas(0, 5000, false).amount);
        assertEquals(1000, loaded.getTanks().addGas(0, new GasStack(gasA, Integer.MAX_VALUE), false));
        assertEquals(8000, loaded.getTanks().getGasStack(0).amount);
    }

    private static void onServer(final Runnable assertions) throws Exception {
        final FutureTask<Void> task = new FutureTask<>(assertions, null);
        SidedThreadGroups.SERVER.newThread(task).start();
        task.get(15, TimeUnit.SECONDS);
    }

    private static final class TestWorld extends WorldServer {
        private TileEntity tile;
        private TestWorld() { super(null, null, null, 0, null); }
        @Override public TileEntity getTileEntity(final BlockPos pos) { return tile; }
        private <T extends TileEntity> T place(final T bus) {
            tile = bus;
            bus.setWorld(this);
            return bus;
        }
    }

    private static final class FluidBus extends MEFluidInputBus {
        private int updates;
        @Override public void markNoUpdateSync() { updates++; }
        @Override public ItemStack getVisualItemStack() { return new ItemStack(Items.DIAMOND); }
    }

    private static final class GasBus extends MEGasInputBus {
        @Override public void markNoUpdateSync() { }
        @Override public ItemStack getVisualItemStack() { return new ItemStack(Items.EMERALD); }
    }

    private static final class ItemBus extends MEItemInputBus {
        @Override public void markNoUpdateSync() { }
        @Override public ItemStack getVisualItemStack() { return new ItemStack(Items.DIAMOND); }
    }

    private static final class OutputBus extends MEItemOutputBus {
        @Override public void markForUpdate() { }
        @Override public void markNoUpdateSync() { }
        @Override public ItemStack getVisualItemStack() { return new ItemStack(Items.DIAMOND); }
    }
}
