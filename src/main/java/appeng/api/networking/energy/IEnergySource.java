package appeng.api.networking.energy;

import appeng.api.config.Actionable;
import appeng.api.config.PowerMultiplier;

public interface IEnergySource {

    double extractAEPower(double amount, Actionable mode);

    default double extractAEPower(final double amount, final Actionable mode, final PowerMultiplier multiplier) {
        return multiplier.divide(extractAEPower(multiplier.multiply(amount), mode));
    }
}
