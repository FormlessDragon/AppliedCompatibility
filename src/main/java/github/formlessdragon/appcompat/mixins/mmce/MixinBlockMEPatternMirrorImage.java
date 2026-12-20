package github.formlessdragon.appcompat.mixins.mmce;

import github.kasuminova.mmce.common.block.appeng.BlockMEPatternMirrorImage;
import github.kasuminova.mmce.common.tile.MEPatternMirrorImage;
import net.minecraft.util.math.BlockPos;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(value = BlockMEPatternMirrorImage.class, remap = false)
public abstract class MixinBlockMEPatternMirrorImage {

    @Redirect(method = "onBlockActivated", remap = true, require = 1,
        at = @At(value = "FIELD", opcode = Opcodes.PUTFIELD, remap = false,
            target = "Lgithub/kasuminova/mmce/common/tile/MEPatternMirrorImage;providerPos:Lnet/minecraft/util/math/BlockPos;"))
    private void appcompat$saveBinding(final MEPatternMirrorImage mirror, final BlockPos providerPos) {
        mirror.providerPos = providerPos;
        mirror.markChunkDirty();
    }
}
