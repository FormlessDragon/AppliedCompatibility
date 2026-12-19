package appeng.core;

import appeng.api.definitions.IDefinitions;
import appeng.core.api.definitions.ApiBlocks;
import appeng.core.api.definitions.ApiItems;
import appeng.core.api.definitions.ApiMaterials;
import appeng.core.api.definitions.ApiParts;

public final class ApiDefinitions implements IDefinitions {

    private final ApiItems items = new ApiItems();
    private final ApiBlocks blocks = new ApiBlocks();
    private final ApiMaterials materials = new ApiMaterials();
    private final ApiParts parts = new ApiParts();

    @Override
    public ApiItems items() {
        return this.items;
    }

    @Override
    public ApiBlocks blocks() {
        return this.blocks;
    }

    @Override
    public ApiMaterials materials() {
        return this.materials;
    }

    @Override
    public ApiParts parts() {
        return this.parts;
    }
}
