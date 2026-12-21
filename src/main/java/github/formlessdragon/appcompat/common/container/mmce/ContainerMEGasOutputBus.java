package github.formlessdragon.appcompat.common.container.mmce;

import ae2.api.inventories.PlatformInventoryWrapper;
import ae2.container.AEBaseContainer;
import ae2.container.guisync.GuiSync;
import github.kasuminova.mmce.common.tile.MEGasOutputBus;
import net.minecraft.entity.player.EntityPlayer;

import java.util.Collections;

public class ContainerMEGasOutputBus extends AEBaseContainer {

    private final MEGasOutputBus owner;

    @GuiSync(40)
    public SyncedGasList tankGases = new SyncedGasList(Collections.emptyList());
    @GuiSync(41)
    public int capacity = 8000;

    public ContainerMEGasOutputBus(final MEGasOutputBus owner, final EntityPlayer player) {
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
            this.tankGases = SyncedGasList.from(tanks);
            if (tanks != null && tanks.size() > 0) {
                this.capacity = tanks.tanks()[0].getMaxGas();
            }
        }
        super.broadcastChanges();
    }

    public MEGasOutputBus getOwner() {
        return this.owner;
    }
}
