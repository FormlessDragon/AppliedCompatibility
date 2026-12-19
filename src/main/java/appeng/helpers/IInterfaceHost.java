package appeng.helpers;

import appeng.api.networking.security.IActionHost;
import net.minecraft.tileentity.TileEntity;

public interface IInterfaceHost extends IActionHost {

    DualityInterface getInterfaceDuality();

    TileEntity getTileEntity();

    void saveChanges();
}
