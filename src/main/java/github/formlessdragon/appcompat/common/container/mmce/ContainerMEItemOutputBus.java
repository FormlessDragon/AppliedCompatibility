package github.formlessdragon.appcompat.common.container.mmce;

import ae2.api.inventories.PlatformInventoryWrapper;
import ae2.container.SlotSemantics;
import github.kasuminova.mmce.common.tile.MEItemOutputBus;
import hellfirepvp.modularmachinery.ModularMachinery;
import hellfirepvp.modularmachinery.common.CommonProxy;
import net.minecraft.entity.player.EntityPlayer;

public class ContainerMEItemOutputBus extends ContainerMEItemBus {

    private final MEItemOutputBus owner;

    public ContainerMEItemOutputBus(final MEItemOutputBus owner, final EntityPlayer player) {
        super(player.inventory, owner);
        this.owner = owner;

        final PlatformInventoryWrapper internal = busInventory(owner.getInternalInventory());
        for (int y = 0; y < 4; y++) {
            for (int x = 0; x < 9; x++) {
                this.addSlot(new CachedItemSlot(internal, y * 9 + x, 0, 0), SlotSemantics.STORAGE);
            }
        }

        this.addPlayerInventorySlots(0, 0);

        this.registerClientAction("openStackSize", this::openStackSize);
    }

    private void openStackSize() {
        final EntityPlayer player = getPlayerInventory().player;
        if (player.world.isRemote) {
            return;
        }
        player.openGui(
            ModularMachinery.MODID,
            CommonProxy.GuiType.ME_ITEM_OUTPUT_BUS_STACK_SIZE.ordinal(),
            player.world,
            this.owner.getPos().getX(),
            this.owner.getPos().getY(),
            this.owner.getPos().getZ());
    }

    public void requestOpenStackSize() {
        sendClientAction("openStackSize");
    }

    public MEItemOutputBus getOwner() {
        return this.owner;
    }
}
