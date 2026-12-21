package github.formlessdragon.appcompat.bridge.ae;

import appeng.api.config.Actionable;
import appeng.api.networking.energy.IEnergySource;
import appeng.api.parts.IPart;
import appeng.api.storage.data.IAEStack;
import appeng.api.util.AEColor;
import appeng.api.util.AEPartLocation;
import appeng.container.AEBaseContainer;
import appeng.core.features.DamagedItemDefinition;
import appeng.core.features.registries.RegistryContainer;
import co.neeve.nae2.common.registration.definitions.Parts;
import github.formlessdragon.appcompat.AE2TestBootstrap;
import github.formlessdragon.appcompat.mixins.sonarcore.MixinAE2Helper;
import me.desht.pneumaticcraft.common.semiblock.SemiBlockRequester;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import sonar.core.api.fluids.StoredFluidStack;
import sonar.core.api.inventories.StoredItemStack;
import sonar.core.api.utils.ActionType;
import sonar.core.handlers.energy.tiles.TileHandlerAppliedEnergistics;
import sonar.core.integration.AE2Helper;

import static org.junit.jupiter.api.Assertions.*;

class LegacyIntegrationCallsTest {
    @BeforeAll
    static void initializeMinecraft() throws ReflectiveOperationException {
        AE2TestBootstrap.initialize();
    }

    @Test
    void sonarCoreCanProbeAndSimulateLegacyEnergySources() {
        class Source extends TileEntity implements IEnergySource {
            @Override
            public double extractAEPower(final double amount, final Actionable mode) {
                assertEquals(Actionable.SIMULATE, mode);
                return amount;
            }
        }
        final TileHandlerAppliedEnergistics handler = new TileHandlerAppliedEnergistics();
        final Source tile = new Source();
        assertFalse(handler.canAddEnergy(tile, EnumFacing.UP));
        assertTrue(handler.canRemoveEnergy(tile, EnumFacing.UP));
        assertEquals(11, handler.removeEnergy(11, tile, EnumFacing.UP, ActionType.SIMULATE));
    }

    @Test
    void sonarCorePreservesLargeItemAndFluidAmountsAcrossBothLegacyChannels() throws ReflectiveOperationException {
        final long amount = (1L << 33) + 77;
        final var item = new StoredItemStack(new ItemStack(Items.DYE, 1, 4), amount);
        final var fluid = new StoredFluidStack(new FluidStack(FluidRegistry.WATER, 1), amount, amount);
        final var itemResult = AE2Helper.convertAEItemStack(AE2Helper.convertStoredItemStack(item));
        final var aeFluid = AE2Helper.convertStoredFluidStack(fluid);
        assertEquals(amount, aeFluid.getStackSize());
        final var fluidResult = AE2Helper.convertAEFluidStack(aeFluid);
        // Plain JVM tests do not weave the RETURN hook into Sonar Core.
        final var fix = MixinAE2Helper.class.getDeclaredMethod(
            "appcompat$preserveFluidAmount", IAEStack.class, CallbackInfoReturnable.class);
        fix.setAccessible(true);
        fix.invoke(null, aeFluid, new CallbackInfoReturnable<>("convertAEFluidStack", false, fluidResult));
        assertEquals(amount, itemResult.stored);
        assertEquals(amount, fluidResult.stored);
        assertEquals(amount, fluidResult.capacity);
        assertTrue(ItemStack.areItemsEqual(item.item, itemResult.item));
        assertTrue(fluid.fluid.isFluidEqual(fluidResult.fluid));
    }

    @Test
    void pneumaticCraftCanCreateItsLocationFromWorldAndPosition() {
        final SemiBlockRequester requester = new SemiBlockRequester();
        assertEquals(requester.getPos(), requester.getLocation().getPos());
    }

    @Test
    void enderIoPartDirectionsPreserveInternalAndReverseAllFaces() {
        assertSame(AEPartLocation.INTERNAL, AEPartLocation.INTERNAL.getOpposite());
        for (EnumFacing side : EnumFacing.values()) {
            assertSame(side.getOpposite(), AEPartLocation.fromFacing(side).getOpposite().getFacing());
        }
    }

    @Test
    void legacyContainerPrefersTheTileAndFallsBackToThePart() {
        final TileEntity tile = new TileEntity() {};
        final IPart part = () -> null;
        assertSame(tile, new AEBaseContainer(null, tile, part).getTarget());
        assertSame(part, new AEBaseContainer(null, null, part).getTarget());
    }

    @Test
    void oldSecurityStationSerialDoesNotResolveToAnUnrelatedGrid() {
        assertNull(new RegistryContainer().locatable().getLocatableBy(12345L));
    }

    @Test
    void nae2CanLookUpPartsBeforeMappingsAreInitialized() {
        final Parts parts = new Parts();
        assertSame(parts.getBeamFormer(), parts.getById("beam_former").orElseThrow());
        assertSame(parts.p2pTunnelInterface(), parts.getById("p2p_tunnel_interface").orElseThrow());
        assertSame(parts.exposer(), parts.getById("exposer").orElseThrow());
        assertEquals(16, AEColor.VALID_COLORS.size());
        assertFalse(AEColor.VALID_COLORS.contains(AEColor.TRANSPARENT));
    }

    @Test
    void mappedPartsKeepTheResolvedItemsMetadata() {
        final DamagedItemDefinition dye = new DamagedItemDefinition("dye", Items.DYE, 4);
        final DamagedItemDefinition mapped = new DamagedItemDefinition(dye);
        assertTrue(mapped.isEnabled());
        assertSame(Items.DYE, mapped.maybeItem().orElseThrow());
        final ItemStack stack = mapped.maybeStack(3).orElseThrow();
        assertEquals(3, stack.getCount());
        assertEquals(4, stack.getMetadata());
        assertTrue(mapped.isSameAs(stack));
        assertFalse(mapped.isSameAs(new ItemStack(Items.DYE, 1, 5)));
    }
}
