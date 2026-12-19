package appeng.api.networking.energy;

import appeng.api.config.AccessRestriction;
import appeng.api.config.Actionable;

/** Legacy tile contract queried by Sonar Core before attempting an energy transfer. */
public interface IAEPowerStorage extends IEnergySource {

    double injectAEPower(double amount, Actionable mode);

    double getAEMaxPower();

    double getAECurrentPower();

    boolean isAEPublicPowerStorage();

    AccessRestriction getPowerFlow();
}
