package github.formlessdragon.appcompat.mixins.sonarcore;

import appeng.api.storage.data.IAEStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import sonar.core.api.fluids.StoredFluidStack;
import sonar.core.integration.AE2Helper;

@Mixin(value = AE2Helper.class, remap = false)
public abstract class MixinAE2Helper {
    @Inject(method = "convertAEFluidStack", at = @At("RETURN"), require = 1)
    private static void appcompat$preserveFluidAmount(final IAEStack<?> input,
                                                    final CallbackInfoReturnable<StoredFluidStack> cir) {
        final StoredFluidStack result = cir.getReturnValue();
        // Sonar's two-argument constructor reads the amount from the int-sized
        // Forge stack. Its separate long argument sets only the capacity.
        if (result != null && input.getStackSize() > Integer.MAX_VALUE) {
            result.stored = input.getStackSize();
        }
    }
}
