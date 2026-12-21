package github.formlessdragon.appcompat.bridge.ae;

import ae2.api.networking.energy.IEnergyService;
import ae2.api.networking.storage.IStorageService;
import ae2.api.stacks.AEFluidKey;
import ae2.api.stacks.AEItemKey;
import ae2.api.stacks.AEKey;
import ae2.api.stacks.KeyCounter;
import ae2.api.storage.cells.StorageCell;
import appeng.api.AEApi;
import appeng.api.config.AccessRestriction;
import appeng.api.config.Actionable;
import appeng.api.config.PowerMultiplier;
import appeng.api.config.PowerUnits;
import appeng.api.implementations.items.IAEItemPowerStorage;
import appeng.api.storage.IMEInventory;
import appeng.api.storage.IStorageChannel;
import appeng.api.storage.channels.IFluidStorageChannel;
import appeng.api.storage.channels.IItemStorageChannel;
import appeng.api.storage.data.IAEStack;
import github.formlessdragon.appcompat.AE2TestBootstrap;
import github.formlessdragon.appcompat.bridge.gtceu.GtceuEnergyGridAdapter;
import github.formlessdragon.appcompat.bridge.gtceu.GtceuMEMonitorAdapter;
import github.formlessdragon.appcompat.bridge.packagedauto.PackagedAutoLegacyEnergyGrid;
import github.formlessdragon.appcompat.bridge.packagedauto.PackagedAutoMEMonitorAdapter;
import github.formlessdragon.appcompat.common.item.ItemLegacyAeError;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidRegistry;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class LegacyTransferTest {
    @BeforeAll
    static void initializeMinecraft() throws ReflectiveOperationException {
        AE2TestBootstrap.initialize();
    }

    @Test
    void recipeNbtSurvivesMappingAndKeepsTheIdentityOfUnavailableItems() {
        final var stack = new ItemStack(Items.DYE, 3, 4);
        final String nbt = "{variant:{id:42}}";
        LegacyAeItemMappings.applyNbt(stack, nbt);
        LegacyAeItemMappings.applyNbt(stack, null);
        assertEquals(42, stack.getTagCompound().getCompoundTag("variant").getInteger("id"));
        assertEquals(3, stack.getCount());
        assertEquals(4, stack.getMetadata());
        final var unavailable = ItemLegacyAeError.create("security_station", 3);
        LegacyAeItemMappings.applyNbt(unavailable, nbt);
        final var tag = unavailable.getTagCompound();
        assertEquals("appliedenergistics2:security_station", tag.getString(ItemLegacyAeError.NBT_OLD_ITEM_NAME));
        assertEquals(3, tag.getInteger(ItemLegacyAeError.NBT_OLD_ITEM_META));
        assertEquals(nbt, tag.getString(ItemLegacyAeError.NBT_OLD_ITEM_NBT));
    }

    @Test
    void itemAndFluidMonitorsIsolateChannelsAndPreservePartialAmounts() {
        final var item = new ItemStack(Items.DYE, 1, 4);
        item.getOrCreateSubCompound("test").setString("variant", "blue");
        final var itemKey = AEItemKey.of(item);
        final var fluidKey = AEFluidKey.of(FluidRegistry.WATER);
        final var storage = AEApi.instance().storage();
        checkTransfers(storage.getStorageChannel(IItemStorageChannel.class), itemKey, fluidKey);
        checkTransfers(storage.getStorageChannel(IFluidStorageChannel.class), fluidKey, itemKey);
    }

    private static <T extends IAEStack<T>> void checkTransfers(final IStorageChannel<T> channel,
                                                              final AEKey key, final AEKey otherChannel) {
        final long large = (1L << 32) + 99;
        final KeyCounter stored = new KeyCounter();
        final StorageCell inventory = (StorageCell) Proxy.newProxyInstance(StorageCell.class.getClassLoader(),
            new Class<?>[]{StorageCell.class}, (proxy, method, args) -> {
                if (method.getName().equals("getAvailableStacks")) {
                    return stored;
                }
                final AEKey what = (AEKey) args[0];
                final long requested = (long) args[1];
                final boolean insert = method.getName().equals("insert");
                final long amount = Math.min(requested, insert ? 10 : stored.get(what));
                if (args[2] == ae2.api.config.Actionable.MODULATE) {
                    stored.add(what, insert ? amount : -amount);
                }
                return amount;
            });
        final IStorageService service = (IStorageService) Proxy.newProxyInstance(IStorageService.class.getClassLoader(),
            new Class<?>[]{IStorageService.class}, (proxy, method, args) -> inventory);
        final List<IMEInventory<T>> adapters = List.of(new LegacyAeCellInventoryHandler<>(inventory, channel),
            new GtceuMEMonitorAdapter<>(channel, service, null), new PackagedAutoMEMonitorAdapter<>(channel, service, null));
        for (final IMEInventory<T> adapter : adapters) {
            stored.set(key, large);
            stored.set(otherChannel, 100);
            final T request = LegacyAeStorageBridge.castOldStack(LegacyAeStorageBridge.toOldStack(key, 17));
            assertEquals(1, adapter.getStorageList().size());
            assertEquals(large, adapter.getStorageList().findPrecise(request).getStackSize());
            assertEquals(7, adapter.injectItems(request, Actionable.SIMULATE, null).getStackSize());
            assertEquals(large, stored.get(key));
            assertEquals(7, adapter.injectItems(request, Actionable.MODULATE, null).getStackSize());
            assertEquals(large + 10, stored.get(key));
            assertEquals(17, adapter.extractItems(request, Actionable.SIMULATE, null).getStackSize());
            assertEquals(large + 10, stored.get(key));
            final T result = adapter.extractItems(request, Actionable.MODULATE, null);
            assertEquals(large - 7, stored.get(key));
            assertEquals(key, LegacyAeStorageBridge.toKey(result));
            assertEquals(17, request.getStackSize());
            assertNotSame(result, request);
            assertEquals(100, stored.get(otherChannel));
        }
    }

    @Test
    void legacyEnergyUnitsFollowTheNativeConversionRatiosInBothDirections() {
        final var units = java.util.Map.of(
            PowerUnits.AE, ae2.api.config.PowerUnit.AE,
            PowerUnits.RF, ae2.api.config.PowerUnit.FE,
            PowerUnits.EU, ae2.api.config.PowerUnit.EU);
        units.forEach((source, nativeSource) -> units.forEach((target, nativeTarget) -> {
            assertEquals(nativeSource.convertTo(nativeTarget, 12.5), source.convertTo(target, 12.5),
                source + " to " + target);
        }));
    }

    @Test
    void legacyEnergyGridsPassThroughTheSelectedPowerMultiplierAndMode() {
        final IEnergyService service = (IEnergyService) Proxy.newProxyInstance(IEnergyService.class.getClassLoader(),
            new Class<?>[]{IEnergyService.class}, (proxy, method, args) -> {
                assertEquals("extractAEPower", method.getName());
                assertEquals(ae2.api.config.Actionable.SIMULATE, args[1]);
                return args[2] == ae2.api.config.PowerMultiplier.ONE ? 5.0 : 1.0;
            });
        for (final var grid : List.of(new GtceuEnergyGridAdapter(service), new PackagedAutoLegacyEnergyGrid(service))) {
            assertEquals(5.0, grid.extractAEPower(5, Actionable.SIMULATE, PowerMultiplier.ONE));
            assertEquals(1.0, grid.extractAEPower(5, Actionable.SIMULATE, PowerMultiplier.CONFIG));
        }
    }

    @Test
    void chargerRequiresWriteAccessAndHonorsSimulation() {
        final var bridge = LegacyAeItemPowerStorageBridge.INSTANCE;
        final var battery = new Battery();
        final var stack = new ItemStack(battery);
        for (final AccessRestriction flow : AccessRestriction.values()) {
            battery.flow = flow;
            assertEquals(flow.hasPermission(AccessRestriction.WRITE), bridge.handles(stack), flow.name());
        }
        battery.flow = AccessRestriction.WRITE;
        assertEquals(10, bridge.injectPower(stack, 30, ae2.api.config.Actionable.SIMULATE));
        assertEquals(0, bridge.getCurrentPower(stack));
        assertEquals(10, bridge.injectPower(stack, 30, ae2.api.config.Actionable.MODULATE));
        assertTrue(bridge.isFullyCharged(stack));
    }

    private static final class Battery extends Item implements IAEItemPowerStorage {
        private AccessRestriction flow;
        private double stored;

        @Override public AccessRestriction getPowerFlow(ItemStack stack) { return flow; }
        @Override public double getAECurrentPower(ItemStack stack) { return stored; }
        @Override public double getAEMaxPower(ItemStack stack) { return 20; }
        @Override public double extractAEPower(ItemStack stack, double amount, Actionable mode) { return 0; }
        @Override public double injectAEPower(ItemStack stack, double amount, Actionable mode) {
            final double accepted = Math.min(20 - stored, amount);
            if (mode == Actionable.MODULATE) {
                stored += accepted;
            }
            return amount - accepted;
        }
    }
}
