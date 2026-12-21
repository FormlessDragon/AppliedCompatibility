package github.formlessdragon.appcompat.common.container.mmce;

import ae2.api.inventories.InternalInventory;
import ae2.api.inventories.PlatformInventoryWrapper;
import ae2.api.stacks.AEKey;
import ae2.api.stacks.GenericStack;
import ae2.container.AEBaseContainer;
import ae2.container.SlotSemantics;
import ae2.container.guisync.GuiSync;
import ae2.container.slot.FakeSlot;
import com.mekeng.github.common.me.inventory.impl.GasInventory;
import github.formlessdragon.appcompat.AppliedCompatibility;
import github.kasuminova.mmce.common.tile.MEGasInputBus;
import me.ramidzkh.mekae2.ae2.AEGasKey;
import me.ramidzkh.mekae2.ae2.AEGasKeyType;
import mekanism.api.gas.Gas;
import mekanism.api.gas.GasRegistry;
import mekanism.api.gas.GasStack;
import mekanism.api.gas.GasTankInfo;
import mekanism.api.gas.IGasHandler;
import mekanism.api.gas.IGasItem;
import mekanism.common.capabilities.Capabilities;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;

import java.util.Collections;
import java.util.List;

public class ContainerMEGasInputBus extends AEBaseContainer {

    private final MEGasInputBus owner;
    private final BusConfigInventory configInventory;
    @GuiSync(40)
    public SyncedGasList tankGases = new SyncedGasList(Collections.emptyList());
    @GuiSync(41)
    public SyncedGasList configGases = new SyncedGasList(Collections.emptyList());
    @GuiSync(42)
    public int capacity = 8000;

    public ContainerMEGasInputBus(final MEGasInputBus owner, final EntityPlayer player) {
        super(player.inventory, owner);
        this.owner = owner;
        this.configInventory = new BusConfigInventory(AEGasKeyType.TYPE, isServerSide() ? this::writeFilter : null);
        for (int i = 0; i < this.configInventory.size(); i++) {
            this.addSlot(new GasConfigSlot(this.configInventory, i, 8 + 18 * i, 35), SlotSemantics.CONFIG);
        }

        final PlatformInventoryWrapper upgradesBacking = new PlatformInventoryWrapper(owner.getInventoryByName("upgrades"));
        this.setupUpgrades(new MirroredMachineUpgradeInventory(owner.getVisualItemStack().getItem(), 5, upgradesBacking));
        for (int i = 0; i < 5; i++) {
            this.getSlot(i + 9).xPos = 187;
            this.getSlot(i + 9).yPos = 8 + 18 * i;
        }

        this.addPlayerInventorySlots(8, 149);

        this.registerClientAction("setConfigGas", String.class, this::setConfigGas);
    }

    private static Gas parseGas(final String spec) {
        if (spec.startsWith("#")) {
            try {
                final int id = Integer.parseInt(spec.substring(1));
                final List<Gas> gases = GasRegistry.getRegisteredGasses();
                return id >= 0 && id < gases.size() ? gases.get(id) : null;
            } catch (final NumberFormatException e) {
                AppliedCompatibility.LOGGER.warn("Invalid gas registry id: {}", spec, e);
                return null;
            }
        }
        return GasRegistry.getGas(spec);
    }

    public void sendSetConfigGas(final int slotNumber, final Gas gas) {
        if (gas == null) {
            sendClientAction("setConfigGas", slotNumber + ":");
            return;
        }
        final String name = gas.getName();
        if (name != null && !name.isEmpty()) {
            sendClientAction("setConfigGas", slotNumber + ":" + name);
            return;
        }
        final int id = GasRegistry.getGasID(gas);
        if (id >= 0) {
            sendClientAction("setConfigGas", slotNumber + ":#" + id);
        }
    }

    private void setConfigGas(final String payload) {
        final int sep = payload.indexOf(':');
        if (sep < 0) {
            return;
        }
        final int slot;
        try {
            slot = Integer.parseInt(payload.substring(0, sep));
        } catch (final NumberFormatException e) {
            AppliedCompatibility.LOGGER.warn("Invalid gas config slot payload: {}", payload, e);
            return;
        }
        final String gasSpec = payload.substring(sep + 1);
        if (slot < 0 || slot >= this.configInventory.size()) {
            return;
        }
        if (gasSpec.isEmpty()) {
            this.configInventory.edit(slot, null);
            return;
        }
        final Gas gas = parseGas(gasSpec);
        if (gas == null) {
            return;
        }
        this.configInventory.edit(slot, AEGasKey.of(gas));
    }

    @Override
    public void broadcastChanges() {
        if (isServerSide()) {
            final var tanks = this.owner.getTanks();
            this.tankGases = SyncedGasList.from(tanks);
            if (tanks != null && tanks.size() > 0) {
                this.capacity = tanks.tanks()[0].getMaxGas();
            }
            this.configGases = SyncedGasList.from(this.owner.getConfig());
            this.configInventory.pullFrom(this.configGases::keyAt);
        }
        super.broadcastChanges();
    }

    public MEGasInputBus getOwner() {
        return this.owner;
    }

    private void writeFilter(final int slot, final AEKey key) {
        final GasInventory config = this.owner.getConfig();
        if (config != null && slot < config.size()) {
            config.setGas(slot, key instanceof AEGasKey gasKey ? gasKey.toStack(1) : null);
        }
    }

    public static final class GasConfigSlot extends FakeSlot {

        private GasConfigSlot(final InternalInventory inventory, final int slotIndex, final int x, final int y) {
            super(inventory, slotIndex, x, y);
            setNotDraggable();
        }

        public static boolean isGasFilterStack(final ItemStack stack) {
            return toGasFilterStack(stack).isEmpty() == stack.isEmpty();
        }

        private static ItemStack toGasFilterStack(final ItemStack stack) {
            if (stack.isEmpty()) {
                return ItemStack.EMPTY;
            }
            final GenericStack genericStack = GenericStack.unwrapItemStack(stack);
            if (genericStack != null) {
                if (genericStack.what() instanceof AEGasKey) {
                    return GenericStack.wrapInItemStack(new GenericStack(genericStack.what(), 1));
                }
                return ItemStack.EMPTY;
            }
            final GasStack contained = getContainedGas(stack);
            final AEGasKey key = contained == null ? null : AEGasKey.of(contained);
            if (key == null) {
                return ItemStack.EMPTY;
            }
            return GenericStack.wrapInItemStack(new GenericStack(key, 1));
        }

        private static GasStack getContainedGas(final ItemStack stack) {
            final ItemStack single = stack.copy();
            single.setCount(1);
            if (single.getItem() instanceof IGasItem gasItem) {
                final GasStack gas = gasItem.getGas(single);
                if (gas != null && gas.amount > 0) {
                    return gas.copy();
                }
            }
            if (Capabilities.GAS_HANDLER_CAPABILITY != null) {
                final IGasHandler handler = single.getCapability(Capabilities.GAS_HANDLER_CAPABILITY, null);
                if (handler != null) {
                    for (final GasTankInfo info : handler.getTankInfo()) {
                        final GasStack gas = info.getGas();
                        if (gas != null && gas.amount > 0) {
                            return gas.copy();
                        }
                    }
                }
            }
            return null;
        }

        @Override
        public boolean canSetFilterTo(final ItemStack stack) {
            if (stack.isEmpty()) {
                return super.canSetFilterTo(stack);
            }
            final ItemStack filterStack = toGasFilterStack(stack);
            return !filterStack.isEmpty() && super.canSetFilterTo(filterStack);
        }

        @Override
        public void putStack(final ItemStack stack) {
            if (stack.isEmpty()) {
                super.putStack(ItemStack.EMPTY);
                return;
            }
            final ItemStack filterStack = toGasFilterStack(stack);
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
            if (stack != null && stack.what() instanceof AEGasKey) {
                putStack(GenericStack.wrapInItemStack(new GenericStack(stack.what(), 1)));
            }
        }
    }
}
