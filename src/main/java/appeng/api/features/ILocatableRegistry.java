package appeng.api.features;

import javax.annotation.Nullable;

public interface ILocatableRegistry {

    @Nullable
    ILocatable getLocatableBy(long serial);
}
