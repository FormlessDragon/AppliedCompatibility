package github.formlessdragon.appcompat.mixins.mc;

import github.formlessdragon.appcompat.AppCompatConfig;
import github.formlessdragon.appcompat.bridge.ae.LegacyAeItemMappings;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fml.common.registry.GameRegistry;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = GameRegistry.class, remap = false)
public abstract class MixinGameRegistry {

    @Inject(method = "makeItemStack", at = @At("HEAD"), cancellable = true)
    private static void appcompat$remapLegacyAeItemStack(final String itemName, final int meta, final int stackSize,
                                                        final String nbtString,
                                                        final CallbackInfoReturnable<ItemStack> cir) {
        if (!AppCompatConfig.enableLegacyAeItemIdRemapping || !LegacyAeItemMappings.isInitialized()) {
            return;
        }
        final LegacyAeItemMappings.SupplierItemStack supplier = LegacyAeItemMappings.get(itemName, meta);
        if (supplier == null) {
            return;
        }
        final ItemStack stack = supplier.get(itemName, meta);
        if (stack.isEmpty()) {
            throw new IllegalStateException("Legacy AE item mapping returned an empty stack for " + itemName
                + " @" + meta);
        }
        stack.setCount(stackSize);
        LegacyAeItemMappings.applyNbt(stack, nbtString);
        cir.setReturnValue(stack);
    }
}
