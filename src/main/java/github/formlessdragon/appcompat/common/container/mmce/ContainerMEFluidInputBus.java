package github.formlessdragon.appcompat.common.container.mmce;

import ae2.api.inventories.InternalInventory;
import ae2.api.inventories.PlatformInventoryWrapper;
import ae2.api.stacks.AEFluidKey;
import ae2.api.stacks.AEKey;
import ae2.api.stacks.AEKeyType;
import ae2.api.stacks.GenericStack;
import ae2.container.AEBaseContainer;
import ae2.container.SlotSemantics;
import ae2.container.guisync.GuiSync;
import ae2.container.slot.FakeSlot;
import appeng.fluids.util.AEFluidStack;
import appeng.fluids.util.IAEFluidTank;
import github.kasuminova.mmce.common.tile.MEFluidInputBus;
import github.kasuminova.mmce.common.util.AEFluidInventoryUpgradeable;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidUtil;

import java.util.Collections;

public class ContainerMEFluidInputBus extends AEBaseContainer {

    private final MEFluidInputBus owner;
    private final BusConfigInventory configInventory;
    @GuiSync(40)
    public SyncedFluidList tankFluids = new SyncedFluidList(Collections.emptyList());
    @GuiSync(41)
    public SyncedFluidList configFluids = new SyncedFluidList(Collections.emptyList());
    @GuiSync(42)
    public int capacity = 8000;

    public ContainerMEFluidInputBus(final MEFluidInputBus owner, final EntityPlayer player) {
        super(player.inventory, owner);
        this.owner = owner;
        this.configInventory = new BusConfigInventory(AEKeyType.fluids(), isServerSide() ? this::writeFilter : null);
        for (int i = 0; i < this.configInventory.size(); i++) {
            this.addSlot(new FluidConfigSlot(this.configInventory, i, 8 + 18 * i, 35), SlotSemantics.CONFIG);
        }

        final PlatformInventoryWrapper upgradesBacking = new PlatformInventoryWrapper(owner.getInventoryByName("upgrades"));
        this.setupUpgrades(new MirroredMachineUpgradeInventory(owner.getVisualItemStack().getItem(), 5, upgradesBacking));
        for (int i = 0; i < 5; i++) {
            this.getSlot(i + 9).xPos = 187;
            this.getSlot(i + 9).yPos = 8 + 18 * i;
        }

        this.addPlayerInventorySlots(8, 149);

        this.registerClientAction("setConfigFluid", String.class, this::setConfigFluid);
    }

    public void sendSetConfigFluid(final int slotNumber, final Fluid fluid) {
        final String fluidName = fluid == null ? "" : FluidRegistry.getFluidName(fluid);
        if (fluidName == null) {
            return;
        }
        sendClientAction("setConfigFluid", slotNumber + ":" + fluidName);
    }

    private void setConfigFluid(final String payload) {
        final int sep = payload.indexOf(':');
        if (sep < 0) {
            return;
        }
        final int slot;
        try {
            slot = Integer.parseInt(payload.substring(0, sep));
        } catch (final NumberFormatException e) {
            return;
        }
        final String fluidName = payload.substring(sep + 1);
        if (slot < 0 || slot >= this.configInventory.size()) {
            return;
        }
        if (fluidName.isEmpty()) {
            this.configInventory.edit(slot, null);
            return;
        }
        final Fluid fluid = FluidRegistry.getFluid(fluidName);
        if (fluid == null) {
            return;
        }
        this.configInventory.edit(slot, AEFluidKey.of(fluid));
    }

    @Override
    public void broadcastChanges() {
        if (isServerSide()) {
            final var tanks = this.owner.getTanks();
            this.tankFluids = SyncedFluidList.from(tanks);
            if (tanks instanceof AEFluidInventoryUpgradeable upgradeable) {
                this.capacity = upgradeable.getCapacity();
            }
            this.configFluids = SyncedFluidList.from(this.owner.getConfig());
            this.configInventory.pullFrom(this.configFluids::keyAt);
        }
        super.broadcastChanges();
    }

    public MEFluidInputBus getOwner() {
        return this.owner;
    }

    private void writeFilter(final int slot, final AEKey key) {
        final IAEFluidTank config = this.owner.getConfig();
        if (config != null && slot < config.getSlots()) {
            config.setFluidInSlot(slot, AEFluidStack.fromGenericKey(key, Fluid.BUCKET_VOLUME));
        }
    }

    public static final class FluidConfigSlot extends FakeSlot {

        private FluidConfigSlot(final InternalInventory inventory, final int slotIndex, final int x, final int y) {
            super(inventory, slotIndex, x, y);
            setNotDraggable();
        }

        public static boolean isFluidFilterStack(final ItemStack stack) {
            return toFluidFilterStack(stack).isEmpty() == stack.isEmpty();
        }

        private static ItemStack toFluidFilterStack(final ItemStack stack) {
            if (stack.isEmpty()) {
                return ItemStack.EMPTY;
            }
            final GenericStack genericStack = GenericStack.unwrapItemStack(stack);
            if (genericStack != null) {
                if (genericStack.what() instanceof AEFluidKey) {
                    return GenericStack.wrapInItemStack(new GenericStack(genericStack.what(), 1));
                }
                return ItemStack.EMPTY;
            }
            final ItemStack single = stack.copy();
            single.setCount(1);
            final FluidStack contained = FluidUtil.getFluidContained(single);
            if (contained == null) {
                return ItemStack.EMPTY;
            }
            final AEFluidKey fluidKey = AEFluidKey.of(contained);
            if (fluidKey == null) {
                return ItemStack.EMPTY;
            }
            return GenericStack.wrapInItemStack(new GenericStack(fluidKey, 1));
        }

        @Override
        public boolean canSetFilterTo(final ItemStack stack) {
            if (stack.isEmpty()) {
                return super.canSetFilterTo(stack);
            }
            final ItemStack filterStack = toFluidFilterStack(stack);
            return !filterStack.isEmpty() && super.canSetFilterTo(filterStack);
        }

        @Override
        public void putStack(final ItemStack stack) {
            if (stack.isEmpty()) {
                super.putStack(ItemStack.EMPTY);
                return;
            }
            final ItemStack filterStack = toFluidFilterStack(stack);
            if (!filterStack.isEmpty()) {
                super.putStack(filterStack);
            }
        }

        @Override
        public void increase(final ItemStack stack) {
            putStack(stack);
        }

        @Override
        public void decrease(final ItemStack stack) {
            if (stack.isEmpty()) {
                putStack(ItemStack.EMPTY);
            } else {
                putStack(stack);
            }
        }

        @Override
        public void setGenericFilter(final GenericStack stack) {
            if (stack != null && stack.what() instanceof AEFluidKey) {
                putStack(GenericStack.wrapInItemStack(new GenericStack(stack.what(), 1)));
            }
        }
    }
}
