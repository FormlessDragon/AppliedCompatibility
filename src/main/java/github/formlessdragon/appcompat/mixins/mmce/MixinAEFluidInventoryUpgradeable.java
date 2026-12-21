package github.formlessdragon.appcompat.mixins.mmce;

import appeng.api.storage.data.IAEFluidStack;
import com.llamalad7.mixinextras.sugar.Local;
import github.kasuminova.mmce.common.util.AEFluidInventoryUpgradeable;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = AEFluidInventoryUpgradeable.class, remap = false)
public abstract class MixinAEFluidInventoryUpgradeable {
    @Shadow public abstract int getCapacity();
    @Shadow public abstract int getSlots();
    @Shadow public abstract IAEFluidStack getFluidInSlot(int slot);

    @Inject(method = "fill(ILnet/minecraftforge/fluids/FluidStack;Z)I", at = @At("HEAD"), cancellable = true, require = 1)
    private void appcompat$checkAvailableSpace(final int slot, final FluidStack resource, final boolean doFill,
                                             final CallbackInfoReturnable<Integer> cir) {
        if (slot < 0 || slot >= getSlots() || getCapacity() <= 0) {
            cir.setReturnValue(0);
            return;
        }
        // After removing a card, a full network can leave the tank above capacity.
        // MMCE would subtract the surplus from the tank and report a negative fill.
        final IAEFluidStack stored = getFluidInSlot(slot);
        if (stored != null && stored.getStackSize() >= getCapacity()) {
            cir.setReturnValue(0);
        }
    }

    @Redirect(
        method = "drain(IIZ)Lnet/minecraftforge/fluids/FluidStack;",
        at = @At(value = "NEW", target = "(Lnet/minecraftforge/fluids/Fluid;I)Lnet/minecraftforge/fluids/FluidStack;"),
        require = 1
    )
    private FluidStack appcompat$drainWithTags(final Fluid fluid, final int amount, @Local final IAEFluidStack stored) {
        // The returned stack is also the template for matching subsequent tanks.
        return new FluidStack(stored.getFluidStack(), amount);
    }
}
