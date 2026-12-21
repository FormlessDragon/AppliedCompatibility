package appeng.api.config;

import ae2.api.config.PowerUnit;

public enum PowerUnits {
    AE("gui.appliedenergistics2.units.appliedenergstics", PowerUnit.AE),
    EU("gui.appliedenergistics2.units.ic2", PowerUnit.EU),
    RF("gui.appliedenergistics2.units.rf", PowerUnit.FE);

    public final String unlocalizedName;
    public final double conversionRatio;

    PowerUnits(final String unlocalizedName, final PowerUnit unit) {
        this.unlocalizedName = unlocalizedName;
        this.conversionRatio = unit.conversionRatio;
    }

    public double convertTo(final PowerUnits target, final double amount) {
        return amount * this.conversionRatio / target.conversionRatio;
    }
}
