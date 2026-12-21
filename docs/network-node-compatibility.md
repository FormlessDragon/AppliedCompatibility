# Network node compatibility audit

The audit covers the `GridHelper.createManagedNode` sites and legacy node
factories in AppliedCompatibility. The current topology tests use AE2S v1.1.5.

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

## Saving before the first tick

AE2S defers restoring a managed node until it is created. Saving an uncreated
node can therefore omit its data. MMCE, standalone GTCEu proxies, PackagedAuto
and EnderIO now retain a copy of the loaded node tag until creation. An early
save copies only that tag, leaving the rest of the tile's current state intact.
Addon-supplied MMCE nodes retain their own tag names and lifecycle.

## Verification

`MMCESharedNodeTest` uses actual AE2S managed nodes, grids, grid discovery and
connections in an in-memory world. Minimal power/pathing services isolate
topology from the full server tick loop. It covers both placement orders for
MMCE, standalone GTCEu proxies and PackagedAuto, checks node/grid identity and
endpoint counts, and covers legacy lifecycle calls, canonical NBT ownership and
both MMCE addon sharing hooks. It also checks EnderIO side changes and owner
restoration, PackagedAuto ownership, early saves, and requester attachment,
filter refresh and repeated disconnection for PneumaticCraft.

Client rendering, transformed mixin behavior in a running modpack and dedicated
server acceptance still require game-level verification.

## Production lifecycle injection mapping

The topology tests manually create native nodes and do not apply Mixins. They
therefore missed a second failure in the released jar: `remap = false` on a mod
Mixin also disables mapping of selectors for overridden Minecraft methods.
MMCE's `validate` and `invalidate` are named `func_145829_t` and `func_145843_s`
in production. Without their injections, the shared node is never created by
the tile lifecycle, while the delegated legacy proxy correctly refrains from
creating it independently.

The individual Minecraft-method injectors now explicitly use `remap = true`.
The same issue affected PackagedAuto's NBT, screen drawing and recipe-holder
tooltip injectors. `onChunkUnload` is a Forge method and keeps its stable name.
All these hooks now require at least one successful injection instead of
silently accepting a missing target.

`./gradlew verifyProductionMixins` (also included in `check`) reads the remapped
release jar, its configured refmap and the original SRG dependency jars. The
checks ensure the required handlers resolve to methods that actually exist in
those dependencies and have `require = 1`. These checks complement the topology
tests; they do not substitute for applying Mixins in a running client/server.
