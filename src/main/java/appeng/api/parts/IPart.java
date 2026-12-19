package appeng.api.parts;

import appeng.api.networking.IGridNode;

import javax.annotation.Nullable;

public interface IPart {

    @Nullable
    IGridNode getExternalFacingNode();
}
