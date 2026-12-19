package appeng.api.util;

import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

public class DimensionalCoord {

    private final World world;
    private final BlockPos pos;

    public DimensionalCoord(final TileEntity tile) {
        this(tile.getWorld(), tile.getPos());
    }

    public DimensionalCoord(final World world, final BlockPos pos) {
        this.world = world;
        this.pos = pos;
    }

    public World getWorld() {
        return this.world;
    }

    public BlockPos getPos() {
        return this.pos;
    }
}
