package github.formlessdragon.appcompat.mixins.mmce;

import ae2.api.config.Actionable;
import ae2.api.config.PowerMultiplier;
import ae2.api.networking.GridHelper;
import ae2.api.networking.GridServices;
import ae2.api.networking.IGridServiceProvider;
import ae2.api.networking.IInWorldGridNodeHost;
import ae2.api.networking.IManagedGridNode;
import ae2.api.networking.crafting.ICraftingService;
import ae2.api.networking.energy.IEnergyService;
import ae2.api.networking.pathing.ChannelMode;
import ae2.api.networking.pathing.ControllerState;
import ae2.api.networking.pathing.IPathingService;
import ae2.api.networking.storage.IStorageService;
import ae2.api.networking.ticking.IGridTickable;
import ae2.api.networking.ticking.TickRateModulation;
import ae2.api.networking.ticking.TickingRequest;
import ae2.api.stacks.AEItemKey;
import ae2.me.helpers.IGridConnectedTile;
import ae2.me.helpers.TileNodeListener;
import ae2.me.service.CraftingService;
import ae2.me.service.StorageService;
import appeng.api.networking.GridFlags;
import appeng.api.networking.IGridBlock;
import appeng.api.storage.data.IAEItemStack;
import appeng.api.util.AEPartLocation;
import appeng.api.util.DimensionalCoord;
import appeng.me.helpers.AENetworkProxy;
import appeng.me.helpers.IGridProxyable;
import appeng.util.item.AEItemStack;
import github.formlessdragon.appcompat.bridge.enderioae.EnderIOGridBlockAccess;
import github.formlessdragon.appcompat.bridge.enderioae.EnderIOLegacyGridNode;
import github.formlessdragon.appcompat.bridge.gtceu.GtceuGridNodeAdapter;
import github.formlessdragon.appcompat.bridge.gtceu.GtceuInWorldGridNodeHostAdapter;
import github.formlessdragon.appcompat.bridge.ae.MMCEProxyNodeHost;
import github.formlessdragon.appcompat.bridge.pneumaticcraft.PneumaticCraftRequesterAccess;
import github.formlessdragon.appcompat.bridge.pneumaticcraft.PneumaticCraftRequesterNode;
import github.formlessdragon.appcompat.mixins.packagedauto.MixinTileBase;
import net.minecraft.init.Blocks;
import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;
import net.minecraftforge.items.ItemStackHandler;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import sun.misc.Unsafe;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MMCESharedNodeTest {
    private static List<Object> registrations;
    private static List<Object> savedRegistrations;

    @BeforeAll
    @SuppressWarnings("unchecked")
    static void initializeMinecraft() throws Exception {
        Bootstrap.register();
        final Field registry = GridServices.class.getDeclaredField("registry");
        registry.setAccessible(true);
        registrations = (List<Object>) registry.get(null);
        savedRegistrations = new ArrayList<>(registrations);
        registrations.clear();
        // Use the real AE2S nodes, grids and connection discovery. Power/pathing ticks are
        // outside these topology tests, so their grid services have minimal implementations.
        GridServices.register(IEnergyService.class, TestEnergy.class);
        GridServices.register(IPathingService.class, TestPathing.class);
    }

    @AfterAll
    static void restoreServices() {
        registrations.clear();
        registrations.addAll(savedRegistrations);
    }

    @Test
    void pneumaticRequesterReusesItsDirectConnectionAndTracksFilterChanges() throws Exception {
        final int originalSize = registrations.size();
        GridServices.register(IStorageService.class, StorageService.class);
        GridServices.register(ICraftingService.class, CraftingService.class);
        try {
            final TestWorld world = TestWorld.create();
            final CableHost cable = new CableHost();
            world.place(cable, BlockPos.ORIGIN);
            cable.getMainNode().create(world, cable.getPos());
            final var node = cable.getMainNode().getNode();
            final var filters = new ItemStackHandler(2);
            filters.setStackInSlot(1, new ItemStack(Items.DIAMOND));
            final var apple = AEItemStack.fromItemStack(new ItemStack(Items.APPLE));
            final var requester = new PneumaticCraftRequesterNode(new PneumaticCraftRequesterAccess() {
                @Override public List<IAEItemStack> appcompat$getProvidingItems() { return List.of(apple); }
                @Override public ItemStackHandler appcompat$getFilters() { return filters; }
                @Override public ItemStack appcompat$getVisualItemStack() { return ItemStack.EMPTY; }
                @Override public void appcompat$markRequesterDirty() { }
            });
            assertTrue(requester.attach(world, cable.getPos(), node));
            assertTrue(requester.isReady());
            final var connection = node.getConnections().getFirst();
            assertTrue(requester.attach(world, cable.getPos(), node));
            assertEquals(List.of(connection), node.getConnections());
            assertEquals(2, requester.getEmitableItems().size());
            filters.setStackInSlot(1, ItemStack.EMPTY);
            requester.refresh();
            assertEquals(Set.of(AEItemKey.of(new ItemStack(Items.APPLE))), requester.getEmitableItems());
            requester.disconnect();
            requester.disconnect();
            assertFalse(requester.isReady());
            assertTrue(node.getConnections().isEmpty());
            cable.getMainNode().destroy();
        } finally {
            registrations.subList(originalSize, registrations.size()).clear();
        }
    }

    @Test
    void enderIoConduitHonorsSidesAndRestoresTheSavedOwner() throws Exception {
        final TestWorld world = TestWorld.create();
        final var conduit = new ConduitHost();
        final CableHost cable = new CableHost();
        world.place(conduit, BlockPos.ORIGIN);
        world.place(cable, BlockPos.ORIGIN.east());
        conduit.create();
        conduit.legacy.setPlayerID(42);
        cable.getMainNode().create(world, cable.getPos());
        assertEquals(1, conduit.legacy.getConnections().size());
        assertEquals(EnumSet.of(AEPartLocation.EAST), conduit.legacy.getConnectedSides());
        conduit.sides.clear();
        conduit.legacy.updateState();
        assertTrue(conduit.legacy.getConnections().isEmpty());
        final var saved = new NBTTagCompound();
        conduit.legacy.saveToNBT("node", saved);
        conduit.legacy.destroy();
        final var restored = new ConduitHost();
        world.place(restored, BlockPos.ORIGIN);
        restored.legacy.loadFromNBT("node", saved);
        final var earlySave = new NBTTagCompound();
        restored.legacy.saveToNBT("node", earlySave);
        assertEquals(saved, earlySave, "Saving before first tick must keep the conduit node");
        restored.create();
        assertEquals(42, restored.legacy.newNode().getOwningPlayerId());
        assertEquals(42, restored.legacy.getPlayerID());
        assertEquals(1, restored.legacy.getConnections().size());
        restored.legacy.destroy();
        assertTrue(cable.getMainNode().getNode().getConnections().isEmpty());
        cable.getMainNode().destroy();
    }

    private static final class ConduitHost extends TileEntity implements IInWorldGridNodeHost, EnderIOGridBlockAccess {
        private final EnumSet<EnumFacing> sides = EnumSet.of(EnumFacing.EAST);
        private final EnderIOLegacyGridNode legacy = new EnderIOLegacyGridNode(
            (IGridBlock) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{IGridBlock.class},
                (proxy, method, args) -> {
                    assertEquals("getIdlePowerUsage", method.getName());
                    return 0.25;
                }), this);

        private void create() throws Exception {
            // Run the first-tick node creation without registering a server tick handler.
            final var field = EnderIOLegacyGridNode.class.getDeclaredField("managedNode");
            field.setAccessible(true);
            ((IManagedGridNode) field.get(legacy)).create(world, pos);
        }

        @Override public void markDirty() { }
        @Override public ae2.api.networking.IGridNode getGridNode(EnumFacing side) {
            return sides.contains(side) ? legacy.newNode() : null;
        }
        @Override public ItemStack appcompat$visualItemStack() { return ItemStack.EMPTY; }
        @Override public EnumSet<GridFlags> appcompat$legacyFlags() { return EnumSet.noneOf(GridFlags.class); }
        @Override public EnumSet<EnumFacing> appcompat$connectableSides() { return sides.clone(); }
        @Override public TestWorld appcompat$world() { return (TestWorld) world; }
        @Override public BlockPos appcompat$pos() { return pos; }
        @Override public void appcompat$gridChanged() { }
    }

    @Test
    void providerFirstThenCableConnectsTheNodeUsedByBothApis() throws Exception {
        checkPlacementOrder(true);
    }

    @Test
    void cableFirstThenProviderConnectsWithoutAnExtraEndpoint() throws Exception {
        checkPlacementOrder(false);
    }

    private static void checkPlacementOrder(final boolean providerFirst) throws Exception {
        final TestWorld world = TestWorld.create();
        final TestHost provider = new TestHost();
        final CableHost cable = new CableHost();
        if (providerFirst) {
            world.place(provider, BlockPos.ORIGIN);
            provider.getMainNode().create(world, provider.getPos());
            provider.getProxy().getManagedHost().create();
            assertTrue(provider.getMainNode().getNode().getConnections().isEmpty());
            world.place(cable, BlockPos.ORIGIN.east());
            cable.getMainNode().create(world, cable.getPos());
        } else {
            world.place(cable, BlockPos.ORIGIN.east());
            cable.getMainNode().create(world, cable.getPos());
            world.place(provider, BlockPos.ORIGIN);
            provider.getMainNode().create(world, provider.getPos());
            provider.getProxy().getManagedHost().create();
        }
        final IManagedGridNode main = provider.getMainNode();
        assertSame(main, provider.getProxy().getManagedHost().node());
        assertSame(main.getNode(), ((GtceuGridNodeAdapter) provider.getProxy().getNode()).unwrap());
        assertSame(main.getNode(), GridHelper.getExposedNode(world, provider.getPos(), EnumFacing.EAST));
        assertSame(main.getGrid(), cable.getMainNode().getGrid());
        assertEquals(2, main.getGrid().size(), "There must be only the cable and the provider");
        assertEquals(1, main.getNode().getConnections().size());
        assertEquals(1, cable.getMainNode().getNode().getConnections().size());
        assertSame(provider, main.getNode().getOwner());
        assertSame(provider, main.getNode().getService(IGridTickable.class));
        assertSame(main.getGrid(), ((github.formlessdragon.appcompat.bridge.gtceu.GtceuGridAdapter)
            provider.getProxy().getGrid()).unwrap());
        main.setOwningPlayerId(42);
        assertEquals(42, provider.getProxy().getNode().getPlayerID());
        final NBTTagCompound saved = new NBTTagCompound();
        main.saveToNBT(saved);
        provider.getProxy().writeToNBT(saved);
        assertTrue(saved.hasKey("appcompat_proxy"));
        assertFalse(saved.hasKey("aeProxy"), "The legacy proxy must not save another node");
        provider.getProxy().readFromNBT(new NBTTagCompound());
        assertEquals(42, main.getNode().getOwningPlayerId());
        // A late legacy onReady or unload cannot replace or destroy the tile-owned node.
        provider.getProxy().onReady();
        provider.getProxy().getManagedHost().create();
        provider.getProxy().onChunkUnload();
        assertTrue(main.isReady());
        assertEquals(1, main.getNode().getConnections().size());
        main.destroy();
        cable.getMainNode().destroy();
    }

    @Test
    void replacingAnAddonNodeAlsoRebindsTheLegacyProxy() throws Exception {
        final TestWorld world = TestWorld.create();
        final TestHost provider = new TestHost();
        world.place(provider, BlockPos.ORIGIN);
        final IManagedGridNode previous = provider.getMainNode();
        previous.create(world, provider.getPos());
        final IManagedGridNode replacement = GridHelper.createManagedNode(provider, TileNodeListener.INSTANCE)
            .setInWorldNode(true);
        provider.appcompat$setMainNode(replacement);
        assertFalse(previous.isReady());
        assertSame(replacement, provider.getProxy().getManagedHost().node());
        assertNotSame(previous, replacement);
        assertNull(provider.getProxy().getNode());
        replacement.create(world, provider.getPos());
        assertSame(replacement.getNode(), ((GtceuGridNodeAdapter) provider.getProxy().getNode()).unwrap());
        replacement.destroy();
    }

    @Test
    void constructorSuppliedAddonNodeIsAlsoUsedByTheLegacyProxy() throws Exception {
        final AddonHost provider = new AddonHost();
        assertSame(provider.appcompat$getLegacyProxyNode(), provider.getMainNode());
        assertSame(provider.getMainNode(), provider.getProxy().getManagedHost().node());
        assertFalse(provider.getProxy().getManagedHost().ownsNodeLifecycle());
    }

    @Test
    void nodesKeepTheirOwnTagWhenSavedBeforeTheFirstTick() throws Exception {
        final TestWorld world = TestWorld.create();
        final var proxy = new StandaloneProxyHost();
        world.place(proxy, BlockPos.ORIGIN);
        checkEarlySave("proxy", proxy.getProxy()::readFromNBT, proxy.getProxy()::writeToNBT);
        final var device = new PackagedHost();
        world.place(device, BlockPos.ORIGIN.east());
        checkEarlySave("appcompat_packagedauto", device::appcompat$loadLegacyNode, device::appcompat$saveLegacyNode);
        final var provider = new TestHost();
        world.place(provider, BlockPos.ORIGIN.west());
        final var read = MixinMEMachineComponent.class.getDeclaredMethod("appcompat$readNode",
            NBTTagCompound.class, org.spongepowered.asm.mixin.injection.callback.CallbackInfo.class);
        final var write = MixinMEMachineComponent.class.getDeclaredMethod("appcompat$writeNode",
            NBTTagCompound.class, org.spongepowered.asm.mixin.injection.callback.CallbackInfo.class);
        read.setAccessible(true);
        write.setAccessible(true);
        checkEarlySave("appcompat_proxy", tag -> read.invoke(provider, tag, null), tag -> write.invoke(provider, tag, null));
    }

    @FunctionalInterface
    private interface NodeOperation {
        void run(NBTTagCompound tag) throws Exception;
    }

    private static void checkEarlySave(final String key, final NodeOperation load, final NodeOperation save) throws Exception {
        final var original = new NBTTagCompound();
        final var node = new NBTTagCompound();
        node.setInteger("p", 32);
        node.setString("extra", "saved grid");
        original.setTag(key, node);
        original.setString("other", "old inventory");
        load.run(original);
        final var target = new NBTTagCompound();
        target.setString("other", "new inventory");
        save.run(target);
        assertEquals(node, target.getCompoundTag(key), key);
        assertEquals("new inventory", target.getString("other"));
        target.getCompoundTag(key).setInteger("p", 123);
        assertEquals(32, node.getInteger("p"));
        load.run(new NBTTagCompound());
        final var cleared = new NBTTagCompound();
        save.run(cleared);
        assertFalse(cleared.hasKey(key));
    }

    @Test
    void gtceuProxyStillOwnsOneEndpointInEitherPlacementOrder() throws Exception {
        for (final boolean deviceFirst : new boolean[]{true, false}) {
            final TestWorld world = TestWorld.create();
            final StandaloneProxyHost device = new StandaloneProxyHost();
            final IManagedGridNode node = device.getProxy().getManagedHost().node();
            final CableHost cable = new CableHost();
            world.place(device, BlockPos.ORIGIN);
            if (deviceFirst) {
                device.getProxy().getManagedHost().create();
            }
            world.place(cable, BlockPos.ORIGIN.east());
            cable.getMainNode().create(world, cable.getPos());
            if (!deviceFirst) {
                device.getProxy().getManagedHost().create();
            }
            assertTrue(device.getProxy().getManagedHost().ownsNodeLifecycle());
            assertSame(node.getNode(), ((GtceuGridNodeAdapter) device.getProxy().getNode()).unwrap());
            assertSame(node.getNode(), GridHelper.getExposedNode(world, device.getPos(), EnumFacing.EAST));
            assertSame(node.getGrid(), cable.getMainNode().getGrid());
            assertEquals(2, node.getGrid().size());
            device.getProxy().invalidate();
            assertFalse(node.isReady());
            cable.getMainNode().destroy();
        }
    }

    @Test
    void packagedAutoLegacyAdapterUsesTheNativeEndpointInEitherOrder() throws Exception {
        for (final boolean deviceFirst : new boolean[]{true, false}) {
            final TestWorld world = TestWorld.create();
            final PackagedHost device = new PackagedHost();
            final appeng.api.networking.IGridBlock block = (appeng.api.networking.IGridBlock) Proxy.newProxyInstance(
                getClass().getClassLoader(), new Class<?>[]{appeng.api.networking.IGridBlock.class},
                (proxy, method, args) -> {
                    assertEquals("getMachine", method.getName());
                    return device;
                });
            final appeng.api.networking.IGridNode legacy = new appeng.core.api.ApiGrid().createGridNode(block);
            final IManagedGridNode node = device.appcompat$mainNode();
            legacy.setPlayerID(37);
            final CableHost cable = new CableHost();
            world.place(device, BlockPos.ORIGIN);
            if (deviceFirst) {
                node.create(world, device.getPos());
            }
            world.place(cable, BlockPos.ORIGIN.east());
            cable.getMainNode().create(world, cable.getPos());
            if (!deviceFirst) {
                node.create(world, device.getPos());
            }
            assertSame(legacy, device.appcompat$legacyNode());
            assertEquals(37, node.getNode().getOwningPlayerId());
            assertEquals(37, legacy.getPlayerID());
            device.dirty = false;
            node.setOwningPlayerId(38);
            assertEquals(38, legacy.getPlayerID());
            assertTrue(device.dirty);
            final NBTTagCompound saved = new NBTTagCompound();
            legacy.saveToNBT("Node", saved);
            assertEquals(38, saved.getCompoundTag("Node").getCompoundTag("appcompat_packagedauto").getInteger("p"));
            assertSame(node.getNode(), GridHelper.getExposedNode(world, device.getPos(), EnumFacing.EAST));
            assertSame(node.getGrid(), cable.getMainNode().getGrid());
            assertEquals(2, node.getGrid().size());
            legacy.destroy();
            assertFalse(node.isReady());
            cable.getMainNode().destroy();
        }
    }

    private static class TestHost extends MixinMEMachineComponent implements IGridTickable {
        private final AENetworkProxy proxy;

        private TestHost() throws Exception {
            this.proxy = new AENetworkProxy(new LegacyHost(this), "aeProxy", ItemStack.EMPTY, true);
            final Method init = MixinMEMachineComponent.class.getDeclaredMethod("appcompat$initNode",
                org.spongepowered.asm.mixin.injection.callback.CallbackInfo.class);
            init.setAccessible(true);
            init.invoke(this, new Object[]{null});
        }

        @Override public AENetworkProxy getProxy() { return this.proxy; }
        @Override public ItemStack getVisualItemStack() { return ItemStack.EMPTY; }
        @Override public void markForUpdate() { }
        @Override public void markDirty() { }
        @Override public TickingRequest getTickingRequest(final ae2.api.networking.IGridNode node) { return null; }
        @Override public TickRateModulation tickingRequest(final ae2.api.networking.IGridNode node, final int ticks) {
            return TickRateModulation.SLEEP;
        }
    }

    private static final class AddonHost extends TestHost implements MMCEProxyNodeHost {
        private IManagedGridNode addonNode;

        private AddonHost() throws Exception { }

        @Override
        public IManagedGridNode appcompat$getLegacyProxyNode() {
            if (this.addonNode == null) {
                this.addonNode = GridHelper.createManagedNode(this, TileNodeListener.INSTANCE).setInWorldNode(true);
            }
            return this.addonNode;
        }
    }

    private record LegacyHost(TestHost tile) implements IGridProxyable {
        @Override public AENetworkProxy getProxy() { return this.tile.getProxy(); }
        @Override public void gridChanged() { }
        @Override public DimensionalCoord getLocation() { return new DimensionalCoord(this.tile); }
        @Override public appeng.api.networking.IGridNode getGridNode(final AEPartLocation side) {
            return getProxy().getNode();
        }
        @Override public appeng.api.util.AECableType getCableConnectionType(final AEPartLocation side) {
            return appeng.api.util.AECableType.SMART;
        }
        @Override public void securityBreak() { }
    }

    private static final class CableHost extends TileEntity implements IGridConnectedTile {
        private final IManagedGridNode node = GridHelper.createManagedNode(this, TileNodeListener.INSTANCE)
            .setInWorldNode(true);
        @Override public IManagedGridNode getMainNode() { return this.node; }
        @Override public void saveChanges() { }
    }

    private static final class StandaloneProxyHost extends TileEntity implements IGridProxyable, IInWorldGridNodeHost {
        private final AENetworkProxy proxy = new AENetworkProxy(this, "proxy", ItemStack.EMPTY, true);
        private final GtceuInWorldGridNodeHostAdapter adapter = new GtceuInWorldGridNodeHostAdapter(this);
        @Override public AENetworkProxy getProxy() { return this.proxy; }
        @Override public DimensionalCoord getLocation() { return new DimensionalCoord(this); }
        @Override public void gridChanged() { }
        @Override public void markDirty() { }
        @Override public void securityBreak() { }
        @Override public appeng.api.networking.IGridNode getGridNode(final AEPartLocation side) {
            return this.proxy.getNode();
        }
        @Override public appeng.api.util.AECableType getCableConnectionType(final AEPartLocation side) {
            return appeng.api.util.AECableType.SMART;
        }
        @Override public ae2.api.networking.IGridNode getGridNode(final EnumFacing side) {
            return this.adapter.getGridNode(side);
        }
        @Override public ae2.api.util.AECableType getCableConnectionType(final EnumFacing side) {
            return this.adapter.getCableConnectionType(side);
        }
    }

    private static final class PackagedHost extends MixinTileBase implements appeng.api.networking.IGridHost {
        private boolean dirty;

        private PackagedHost() throws Exception {
            final Method init = MixinTileBase.class.getDeclaredMethod("appcompat$initNode",
                org.spongepowered.asm.mixin.injection.callback.CallbackInfo.class);
            init.setAccessible(true);
            init.invoke(this, new Object[]{null});
        }

        @Override public void syncTile(final boolean rerender) { }
        @Override public void markDirty() { this.dirty = true; }
        // These tests exercise topology, without installing a crafting service.
        @Override public void appcompat$requestCraftingUpdate() { }
        @Override public thelm.packagedauto.energy.EnergyStorage getEnergyStorage() { return null; }
        @Override public thelm.packagedauto.inventory.InventoryTileBase getInventory() { return null; }
        @Override public void securityBreak() { }
        @Override public appeng.api.networking.IGridNode getGridNode(final AEPartLocation side) {
            return appcompat$legacyNode();
        }
        @Override public appeng.api.util.AECableType getCableConnectionType(final AEPartLocation side) {
            return appeng.api.util.AECableType.SMART;
        }
    }

    private static final class TestWorld extends WorldServer {
        private Map<BlockPos, TileEntity> tiles;
        private TestWorld() { super(null, null, null, 0, null); }

        private static TestWorld create() throws Exception {
            // Only getTileEntity is needed by native discovery. Skip starting a Minecraft
            // server, chunk provider and save handlers for this in-memory world.
            final Field field = Unsafe.class.getDeclaredField("theUnsafe");
            field.setAccessible(true);
            final TestWorld world = (TestWorld) ((Unsafe) field.get(null)).allocateInstance(TestWorld.class);
            world.tiles = new HashMap<>();
            return world;
        }

        private void place(final TileEntity tile, final BlockPos pos) {
            tile.setWorld(this);
            tile.setPos(pos);
            this.tiles.put(pos, tile);
        }

        @Override public TileEntity getTileEntity(final BlockPos pos) { return this.tiles.get(pos); }
        @Override public net.minecraft.block.state.IBlockState getBlockState(final BlockPos pos) {
            return Blocks.AIR.getDefaultState();
        }
    }

    public static final class TestPathing implements IPathingService, IGridServiceProvider {
        public TestPathing() { }
        @Override public boolean isNetworkBooting() { return false; }
        @Override public ControllerState getControllerState() { return ControllerState.NO_CONTROLLER; }
        @Override public void repath() { }
        @Override public ChannelMode channelMode() { return ChannelMode.values()[0]; }
        @Override public int getUsedChannels() { return 0; }
    }

    public static final class TestEnergy implements IEnergyService, IGridServiceProvider {
        public TestEnergy() { }
        @Override public boolean isNetworkPowered() { return false; }
        @Override public double getIdlePowerUsage() { return 0; }
        @Override public double getChannelPowerUsage() { return 0; }
        @Override public double getAvgPowerUsage() { return 0; }
        @Override public double getAvgPowerInjection() { return 0; }
        @Override public double injectPower(final double amount, final Actionable mode) { return amount; }
        @Override public double getStoredPower() { return 0; }
        @Override public double getMaxStoredPower() { return 0; }
        @Override public double getEnergyDemand(final double max) { return 0; }
        @Override public double extractAEPower(final double amount, final Actionable mode, final PowerMultiplier multiplier) {
            return 0;
        }
    }
}
