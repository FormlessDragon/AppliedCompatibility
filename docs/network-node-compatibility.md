# Network node compatibility audit

The audit covers all `GridHelper.createManagedNode` sites and legacy node
factories in AppliedCompatibility against the AE2S v1.1.0 dependency.

| Integration | Node ownership and discovery | Finding |
| --- | --- | --- |
| MMCE, including MekEng and MMCE addon buses | `MixinMEMachineComponent` owns the native node; `AENetworkProxy` now delegates to it | Fixed duplicate world nodes. The base tile previously created both a proxy node and a separate bridge node at the same position. |
| GTCEu | `AENetworkProxy` owns one node; the holder capability adapter returns that proxy's native node | No duplicate node factory. The MMCE sharing mode leaves standalone proxy lifecycle ownership unchanged. |
| PackagedAuto and PackagingProvider | `MixinTileBase` owns one node; `PackagedAutoLegacyGridNode` delegates through `PackagedAutoNodeAccess` | No duplicate native node in the legacy adapter. PackagingProvider inherits the same base node. |
| EnderIO ME conduits | `EnderIOLegacyGridNode` owns one node; the bundle capability adapter unwraps that same node | No separate capability-owned node. Connection mode changes update exposed sides and refresh the existing node. |
| PneumaticCraft requester | One non-world node connects directly to the native interface node | The extra node is intentional and is not discoverable as a second endpoint at the interface position. Repeated attachment reuses the node/connection; disconnect destroys and clears both. |

## MMCE correction

Native AE2S nodes discover adjacent endpoints when `create()` marks them ready.
The later-placed endpoint can initiate the connection in either placement order.
With two independent MMCE nodes, the native host exposed only the bridge node,
while old proxy users could observe a different, disconnected grid.

The legacy proxy is now bound to the tile's main node. The tile retains its
listener, registered services, NBT tag and create/destroy lifecycle. Legacy
proxy initialization, save/load and invalidation do not perform those operations
again. Both optional MMCE addon node hooks also rebind the legacy proxy.

The earlier scheduled-neighbor-rescan workaround has been removed.

## Verification

`MMCESharedNodeTest` uses actual AE2S managed nodes, grids, grid discovery and
connections in an in-memory world. Minimal power/pathing services isolate
topology from the full server tick loop. It covers both placement orders for
MMCE, standalone GTCEu proxies and PackagedAuto, checks node/grid identity and
endpoint counts, and covers legacy lifecycle calls, canonical NBT ownership and
both MMCE addon sharing hooks. EnderIO and PneumaticCraft findings are based on
source inspection rather than in-game integration tests.

Client rendering, transformed mixin behavior in a running modpack and dedicated
server acceptance still require game-level verification.
