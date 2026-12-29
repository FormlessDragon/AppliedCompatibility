package github.formlessdragon.appcompat.mixins.chisel;

import github.formlessdragon.appcompat.AppliedCompatibility;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

// Features.CERTUS in Chisel 1.0.2.45. Keep the legacy mod check and change only the block lookups.
@Pseudo
@Mixin(targets = "team.chisel.Features$12", remap = false)
public abstract class MixinCertus {

    @ModifyConstant(method = "addRecipes", constant = @Constant(stringValue = AppliedCompatibility.LEGACY_AE_MOD_ID),
        require = 3, expect = 3, allow = 3)
    private String appcompat$certusNamespace(final String original) {
        return "ae2";
    }
}
