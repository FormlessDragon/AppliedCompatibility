package co.neeve.nae2.common.registration.definitions;

import appeng.api.definitions.IItemDefinition;
import appeng.core.features.DamagedItemDefinition;
import github.formlessdragon.appcompat.bridge.ae.LegacyAeItemMappings;
import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;

import java.util.Optional;

public final class Parts implements PartDefinitions {

    private static final String PART = "nae2:part";
    private final Object2ObjectOpenHashMap<String, IItemDefinition> byId = new Object2ObjectOpenHashMap<>();
    private final DamagedItemDefinition beamFormer = this.part("beam_former", 0);
    private final DamagedItemDefinition p2pTunnelInterface = this.part("p2p_tunnel_interface", 1);
    private final DamagedItemDefinition exposer = this.part("exposer", 2);

    public Optional<IItemDefinition> getById(final String id) {
        return Optional.ofNullable(this.byId.get(id));
    }

    public static Optional<PartType> getById(final int itemDamage) {
        if (itemDamage < 0 || itemDamage >= PartType.VALUES.length) {
            return Optional.empty();
        }
        return Optional.of(PartType.VALUES[itemDamage]);
    }

    @Override
    public DamagedItemDefinition getBeamFormer() { return this.beamFormer; }
    @Override
    public DamagedItemDefinition p2pTunnelInterface() { return this.p2pTunnelInterface; }
    @Override
    public DamagedItemDefinition exposer() { return this.exposer; }

    private DamagedItemDefinition part(final String id, final int meta) {
        final DamagedItemDefinition definition = new DamagedItemDefinition(LegacyAeItemMappings.itemDefinition(PART, meta));
        this.byId.put(id, definition);
        return definition;
    }

    public enum PartType {
        BEAM_FORMER("beam_former"),
        P2P_TUNNEL_INTERFACE("p2p_tunnel_interface"),
        EXPOSER("exposer");

        public static final PartType[] VALUES = values();

        private final String id;

        PartType(final String id) {
            this.id = id;
        }

        public String getId() {
            return this.id;
        }

        public int getBaseDamage() {
            return this.ordinal();
        }
    }
}

// Keep bridges for addons compiled against AppCompat's original interface return types.
interface PartDefinitions {
    IItemDefinition getBeamFormer();
    IItemDefinition p2pTunnelInterface();
    IItemDefinition exposer();
}
