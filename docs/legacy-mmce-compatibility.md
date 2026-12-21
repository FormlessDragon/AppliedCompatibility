# Legacy fluid, GUI and MMCE addon compatibility

These adapters target Applied Energistics 2 Supergiant (AE2S) on Minecraft
1.12.2 / Cleanroom / Java 25. They restore behavior behind existing legacy
`appeng` APIs used by MMCE and addons such as MMCE Complement.

## Restored behavior

- `AEFluidInventory` implements Forge fluid capabilities, simulation, per-slot
  capacity, fill/drain, NBT persistence and server-side change callbacks.
  Capacity arithmetic retains long stored amounts without integer overflow.
- Legacy containers bind player inventory, support transfers and phantom slots,
  run the vanilla listener lifecycle, check interaction distance and synchronize
  held stacks. Fluid widgets render contents and send configuration edits.
- Fluid synchronization preserves quantities, tags and explicit empty slots.
  Server handlers schedule work on the server thread, check the open window and
  interaction validity, and restrict fluid configuration edits to
  `ContainerFluidConfigurable`. Packet discriminators are registered on both
  physical sides; client access is isolated behind the client proxy.
- MMCE's native pattern decode cache grows to the actual pattern inventory size,
  so addon providers with more than the original 36 slots can be enumerated.
- MMCE's legacy proxy and native host expose the same managed node. The tile
  owns its listener, services, NBT and lifecycle; the proxy delegates network
  access without creating another in-world endpoint. Native AE2S connection
  discovery therefore sees the same node in either placement order.

`InvOperation` restores the legacy `EXTRACT`, `INSERT` and `SET` enum constants;
the earlier AppliedCompatibility lowercase field names remain as aliases. The
two-argument fluid callback remains supported through a default detailed callback.

`verifyPermissions` uses AE2S's native location permission check. The target AE2S
API has no equivalent of AE2UEL's per-action security service, so this adapter
does not implement separate legacy permission categories.

## Binding a mechanical pattern mirror

Hold a regular AE2S memory card in the main hand. Sneak and right-click the
ME mechanical pattern provider, then release sneak and right-click the mirror.
Right-click the mirror with an empty hand to check its saved coordinates.
MMCE looks up the provider in the mirror's dimension, so both blocks need to
be in the same dimension and the provider must be loaded to supply patterns.

The card passes these clicks to MMCE before AE2S can clear its settings.
MMCE stores the block key in `Config` and the packed position in `Data.Pos`.
The mirror marks its chunk dirty after a successful binding. The same card
interface supports copying settings between matching MMCE buses. Clearing
the card also removes the old MMCE data.

## Mechanical bus filters and storage

Opening a fluid or gas input bus copies the nine saved keys into its display
without running any edit callbacks. An edit on the server writes only the
selected slot. This keeps empty positions, repeated fluids, tagged variants
and changes made by another viewer. Copying settings with a card schedules
the affected slots for refill. Pasting item filters also keeps the existing
inventory attached to open windows.

Capacity cards take effect on the machine even when the GUI is closed.
If removing a card leaves a tank over capacity, it refuses additional input
until the surplus has been consumed or returned to the grid. A full grid can
delay the return. Tank contents and filters are saved independently.

MMCE item buses can hold more than the signed byte used by vanilla window
packets. These slots use an AE2S wrapped item for network counts above 127.
The inventory and player interactions use the original item. Taking items
from an output bus respects ordinary stack limits, while quick move can fill
several player slots.

## Loading existing buses and inventories

MMCE 2.3.3 reads a fluid bus's tanks before its input filters. Its compiled
reader calls `AEFluidStack.fromNBT(NBTTagCompound)` with the return type
`IAEFluidStack`. The JVM includes that return type in the method descriptor.
Returning the concrete class in AppCompat 1.0.5 caused a `NoSuchMethodError`
and stopped the load before MMCE could read `config`. Static factories need
the exact AE2UEL descriptor because Java cannot generate a covariant bridge
for them. This also affects MMCE's output bus and the auxiliary fluid tank
that the pattern provider loads before its pattern slots. GTCEu's item and
fluid lists use the same legacy entry points.

The readers accept AppCompat's nested `key` and AE2UEL's flat item or fluid
tags with `Cnt`, `Req` and `Craft`. Writers retain AppCompat's format. A
zero-amount fluid can identify a GTCEu list entry before its count is added.
Item and upgrade inventories accept both direct lists and legacy compounds
containing `Items`. Back up the world before loading it. If an earlier save
already replaced a filter with empty data, restore that data from a backup
or configure the filter again.

AE2S uses location-based links. An old security-station serial cannot resolve
to a specific access point and is reported as unbound.

## Optional shared MMCE nodes

An MMCE addon can implement `MMCEProxyNodeHost` to supply its legacy proxy's
native managed node during the base constructor, or use `MMCEGridNodeAccess`
to replace the temporary bridge node before the first world tick. Replacing a
different node destroys the old endpoint. The first-tick callback reads the
current node, and an already ready shared node is not created twice.
Both hooks also rebind the base tile's legacy proxy to that same node, so old
and native callers cannot see different endpoints.

The addon configures the shared node's listeners and services. The MMCE bridge
forwards the tile's create, save, load and destroy lifecycle without replacing
the addon's callbacks. These interfaces do not require MMCE Complement to be
installed.

## Verification

Run `./gradlew check` with Java 25. In addition to the normal tests,
`verifyProductionApi` checks the remapped JAR against precompiled runtime and
optional callers. It checks overloads of exposed methods, save/load entry
points and selected AE2UEL descriptors, including covariant bridges.
`verifyProductionMixins` checks injection targets in production dependencies.
The API check does not establish runtime reachability of replaced integrations.

The added tests cover fluid simulation, capacities, partial-fill callbacks,
long amounts, fluid tags, invalid requests, NBT replacement, callback
compatibility, packet snapshots, decoder reuse and invalid packet sizes.
Callback tests run in Cleanroom's server thread group so the effective side
check is exercised.

`MEBusContainerTest` uses MMCE tiles and AE2S containers to check reopen,
save and reload, concurrent views, card transfers, large stacks in both
vanilla window packet types, and upgrades. It uses an in-memory world.
For a manual check, mark hot IC2 coolant in the first slot and steam in the
second. Repeat the coolant in the last slot and leave the others empty.
Close and reopen the bus, then reload the chunk. Verify all three positions
and check that consuming steam causes only the missing steam to be refilled.

Runtime acceptance should cover a client and dedicated server, including
actual fluid container clicks, opening/closing GUIs, an addon provider with
more than 36 pattern slots, and shared node save/reload. For Cleanroom 0.4.0
support, use the released `0.4.0` loader itself; another version or an alpha
build does not substitute for that acceptance.

Source origins and licenses are recorded in `THIRD_PARTY_NOTICES.md` and
`legacy-fluid-gui-source-lock.json`. The Unimined build and project identity
are retained.
