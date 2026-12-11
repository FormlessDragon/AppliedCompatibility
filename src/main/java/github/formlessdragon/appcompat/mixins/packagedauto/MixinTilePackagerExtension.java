package github.formlessdragon.appcompat.mixins.packagedauto;

import github.formlessdragon.appcompat.bridge.packagedauto.PackagedPatternStacks;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import thelm.packagedauto.api.IPackagePattern;
import thelm.packagedauto.block.BlockPackagerExtension;
import thelm.packagedauto.tile.TilePackagerExtension;

import java.util.List;

@Mixin(value = TilePackagerExtension.class, remap = false)
public abstract class MixinTilePackagerExtension extends MixinTileBase {

    @Unique
    protected ItemStack getVisualItemStack() {
        return new ItemStack(BlockPackagerExtension.ITEM_INSTANCE);
    }

    @Redirect(method = {"isInputValid", "finishProcess"}, at = @At(value = "INVOKE",
        target = "Lthelm/packagedauto/api/IPackagePattern;getInputs()Ljava/util/List;"))
    private List<ItemStack> appcompat$normalizeEmptyNbtInputs(final IPackagePattern pattern) {
        return PackagedPatternStacks.normalizeEmptyNbt(pattern.getInputs());
    }
}
