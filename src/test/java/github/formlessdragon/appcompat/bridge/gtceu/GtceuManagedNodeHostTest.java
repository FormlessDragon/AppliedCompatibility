package github.formlessdragon.appcompat.bridge.gtceu;

import ae2.api.networking.IManagedGridNode;
import net.minecraft.nbt.NBTTagCompound;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GtceuManagedNodeHostTest {

    @Test
    void externalNodeKeepsItsLifecycleAndNbtOwner() {
        final GtceuManagedNodeHost host = new GtceuManagedNodeHost(null, "legacy");
        final IManagedGridNode shared = untouchedNode();
        assertTrue(host.ownsNodeLifecycle());
        host.useExternalNode(shared);
        assertFalse(host.ownsNodeLifecycle());
        assertSame(shared, host.node());

        // None of these may create, reload or destroy the tile's shared node.
        host.create();
        host.load(new NBTTagCompound());
        host.save(new NBTTagCompound());
        host.destroy();
        host.create();
    }

    @Test
    void rebindingDoesNotDestroyThePreviousExternallyOwnedNode() {
        final GtceuManagedNodeHost host = new GtceuManagedNodeHost(null, "legacy");
        final IManagedGridNode first = untouchedNode();
        final IManagedGridNode second = untouchedNode();
        host.useExternalNode(first);
        host.useExternalNode(first);
        host.useExternalNode(second);
        assertSame(second, host.node());
    }

    private static IManagedGridNode untouchedNode() {
        return (IManagedGridNode) Proxy.newProxyInstance(IManagedGridNode.class.getClassLoader(),
            new Class<?>[]{IManagedGridNode.class}, (proxy, method, args) -> {
                throw new AssertionError("Legacy lifecycle touched the shared node: " + method.getName());
            });
    }
}
