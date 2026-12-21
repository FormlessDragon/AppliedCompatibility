package github.formlessdragon.appcompat.bridge.ae;

import ae2.api.networking.IManagedGridNode;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

/** AE2S defers reading a node until create(), and writes nothing before then. */
public final class ManagedNodeData {
    private final String tagName;
    private NBTTagCompound pending;

    public ManagedNodeData(final String tagName) {
        this.tagName = tagName;
    }

    public String tagName() {
        return this.tagName;
    }

    public void load(final IManagedGridNode node, final NBTTagCompound source) {
        // Keep only this node's tag. Other tile data may change before the first tick.
        this.pending = !node.isReady() && source.hasKey(this.tagName, 10)
            ? source.getCompoundTag(this.tagName).copy() : null;
        node.loadFromNBT(source);
    }

    public void save(final IManagedGridNode node, final NBTTagCompound target) {
        if (this.pending != null && !node.isReady()) {
            target.setTag(this.tagName, this.pending.copy());
        } else {
            this.pending = null;
            node.saveToNBT(target);
        }
    }

    public void create(final IManagedGridNode node, final World world, final BlockPos pos) {
        node.create(world, pos);
        if (node.isReady()) {
            this.pending = null;
        }
    }
}
