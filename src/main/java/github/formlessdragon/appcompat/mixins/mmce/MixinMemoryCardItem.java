package github.formlessdragon.appcompat.mixins.mmce;

import ae2.items.tools.MemoryCardItem;
import github.formlessdragon.appcompat.bridge.mmce.LegacyMemoryCard;
import github.kasuminova.mmce.common.block.appeng.BlockMEMachineComponent;
import github.kasuminova.mmce.common.block.appeng.BlockMEPatternMirrorImage;
import github.kasuminova.mmce.common.block.appeng.BlockMEPatternProvider;
import github.kasuminova.mmce.common.tile.SettingsTransfer;
import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = MemoryCardItem.class, remap = false)
public abstract class MixinMemoryCardItem implements LegacyMemoryCard {

    @Inject(method = "onItemUseFirst", at = @At("HEAD"), cancellable = true, require = 1)
    private void appcompat$allowSettingsTransfer(final EntityPlayer player, final World world, final BlockPos pos,
                                                 final EnumFacing side, final float hitX, final float hitY,
                                                 final float hitZ, final EnumHand hand,
                                                 final CallbackInfoReturnable<EnumActionResult> cir) {
        if (hand != EnumHand.MAIN_HAND || !player.isSneaking()) {
            return;
        }
        // AE2S otherwise clears the card and consumes the click before MMCE's block can handle it.
        final Block block = world.getBlockState(pos).getBlock();
        if (block instanceof BlockMEPatternProvider || block instanceof BlockMEPatternMirrorImage
            || (block instanceof BlockMEMachineComponent && world.getTileEntity(pos) instanceof SettingsTransfer)) {
            cir.setReturnValue(EnumActionResult.PASS);
        }
    }

    @Inject(method = "clearCard(Lnet/minecraft/item/ItemStack;)V", at = @At("HEAD"), require = 1)
    private static void appcompat$clearLegacySettings(final ItemStack stack, final CallbackInfo ci) {
        LegacyMemoryCard.clearLegacySettings(stack);
    }
}
