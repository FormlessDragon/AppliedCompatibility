package github.formlessdragon.appcompat.common.container.mmce;

import ae2.api.inventories.PlatformInventoryWrapper;
import ae2.container.AEBaseContainer;
import ae2.container.guisync.GuiSync;
import github.kasuminova.mmce.common.tile.MEFluidOutputBus;
import github.kasuminova.mmce.common.util.AEFluidInventoryUpgradeable;
import net.minecraft.entity.player.EntityPlayer;

import java.util.Collections;

public class ContainerMEFluidOutputBus extends AEBaseContainer {

    private final MEFluidOutputBus owner;

    @GuiSync(40)
    public SyncedFluidList tankFluids = new SyncedFluidList(Collections.emptyList());
    @GuiSync(41)
    public int capacity = 8000;

    public ContainerMEFluidOutputBus(final MEFluidOutputBus owner, final EntityPlayer player) {
        super(player.inventory, owner);
        this.owner = owner;

        final PlatformInventoryWrapper upgradesBacking = new PlatformInventoryWrapper(owner.getInventoryByName("upgrades"));
        this.setupUpgrades(new MirroredMachineUpgradeInventory(owner.getVisualItemStack().getItem(), 5, upgradesBacking));
        for (int i = 0; i < 5; i++) {
            this.getSlot(i).xPos = 187;
            this.getSlot(i).yPos = 8 + 18 * i;
        }

        this.addPlayerInventorySlots(8, 112);
    }

    @Override
    public void broadcastChanges() {
        if (isServerSide()) {
            final var tanks = this.owner.getTanks();
            this.tankFluids = SyncedFluidList.from(tanks);
            if (tanks instanceof AEFluidInventoryUpgradeable upgradeable) {
                this.capacity = upgradeable.getCapacity();
            }
        }
        super.broadcastChanges();
    }

    public MEFluidOutputBus getOwner() {
        return this.owner;
    }
}
