package github.formlessdragon.appcompat;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.File;
import java.io.IOException;
import java.lang.classfile.ClassFile;
import java.lang.classfile.ClassModel;
import java.lang.classfile.constantpool.FieldRefEntry;
import java.lang.classfile.constantpool.MemberRefEntry;
import java.lang.reflect.Modifier;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.jar.JarFile;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

/** Run by verifyProductionApi. The JVM includes the return type in a method reference. */
class ProductionLegacyApiTest {
    private static final ClassFile CLASS_FILE = ClassFile.of();
    private static final Map<String, ClassModel> TYPES = new HashMap<>();
    private static final Map<String, Set<String>> METHODS = new HashMap<>();
    private static final Set<String> REQUIRED_ENTRY_POINTS = Set.of(
        "openNbtData", "getTanks", "getExternalFacingNode", "getOpposite", "getLocatableBy",
        "getInterfaceDuality", "getTileEntity", "getActionableNode");

    @BeforeAll
    static void readRelease() throws IOException {
        try (JarFile release = new JarFile(System.getProperty("appcompat.productionJar"))) {
            for (var entry : release.stream().filter(e -> e.getName().endsWith(".class")).toList()) {
                try (var input = release.getInputStream(entry)) {
                    final ClassModel type = CLASS_FILE.parse(input.readAllBytes());
                    TYPES.put(type.thisClass().asInternalName(), type);
                }
            }
        }
    }

    @Test
    void retainsUelDescriptorsEvenWhenNoCurrentModCallsThem() {
        final String nbt = "(Lnet/minecraft/nbt/NBTTagCompound;)";
        final String packet = "(Lio/netty/buffer/ByteBuf;)";
        final String fluid = "appeng/fluids/util/AEFluidStack";
        final String item = "appeng/util/item/AEItemStack";
        requireMethod(fluid, "fromNBT" + nbt + "Lappeng/api/storage/data/IAEFluidStack;", true);
        requireMethod(fluid, "fromPacket" + packet + "Lappeng/api/storage/data/IAEFluidStack;", true);
        requireMethod(fluid, "fromFluidStack(Lnet/minecraftforge/fluids/FluidStack;)L" + fluid + ";", true);
        requireMethod(item, "fromNBT" + nbt + "Lappeng/api/storage/data/IAEItemStack;", true);
        requireMethod(item, "fromPacket" + packet + "L" + item + ";", true);
        requireMethod(item, "fromItemStack(Lnet/minecraft/item/ItemStack;)L" + item + ";", true);
        requireMethod("appeng/fluids/util/MeaningfulFluidIterator", "next()Lappeng/api/storage/data/IAEStack;", false);
        requireMethod("appeng/core/Api", "partHelper()Lappeng/core/api/ApiPart;", false);
        requireMethod("appeng/core/Api", "partHelper()Lappeng/api/parts/IPartHelper;", false);
        requireMethod("appeng/core/Api", "definitions()Lappeng/core/ApiDefinitions;", false);
        requireMethod("appeng/core/Api", "definitions()Lappeng/api/definitions/IDefinitions;", false);
        for (String type : Set.of("Blocks", "Items", "Materials", "Parts")) {
            final String method = type.toLowerCase(java.util.Locale.ROOT) + "()Lappeng/";
            requireMethod("appeng/core/ApiDefinitions", method + "core/api/definitions/Api" + type + ";", false);
            requireMethod("appeng/core/ApiDefinitions", method + "api/definitions/I" + type + ";", false);
        }
    }

    @Test
    void retainsNae2PartDescriptorsAndTheLegacyColorList() {
        final String parts = "co/neeve/nae2/common/registration/definitions/Parts";
        for (String method : Set.of("getBeamFormer", "p2pTunnelInterface", "exposer")) {
            requireMethod(parts, method + "()Lappeng/core/features/DamagedItemDefinition;", false);
            requireMethod(parts, method + "()Lappeng/api/definitions/IItemDefinition;", false);
        }
        assertTrue(TYPES.get("appeng/api/util/AEColor").fields().stream().anyMatch(field ->
            field.fieldName().equalsString("VALID_COLORS") && field.fieldType().equalsString("Ljava/util/List;")
                && Modifier.isPublic(field.flags().flagsMask()) && Modifier.isStatic(field.flags().flagsMask())));
    }

    @Test
    void dependencyCallsMatchReturnTypesAndPersistenceMethods() throws IOException {
        final Set<String> failures = new TreeSet<>();
        final Set<String> callers = new HashSet<>();
        for (String path : System.getProperty("appcompat.productionMods").split(Pattern.quote(File.pathSeparator))) {
            try (JarFile jar = new JarFile(path)) {
                for (var entry : jar.stream().filter(e -> e.getName().endsWith(".class")).toList()) {
                    try (var input = jar.getInputStream(entry)) {
                        final ClassModel caller = CLASS_FILE.parse(input.readAllBytes());
                        // Constant-pool references also cover method handles used in lambdas.
                        for (var constant : caller.constantPool()) {
                            if (!(constant instanceof MemberRefEntry ref) || ref instanceof FieldRefEntry) continue;
                            final String owner = ref.owner().asInternalName();
                            if (!TYPES.containsKey(owner)) continue;
                            final String name = ref.name().stringValue();
                            final String signature = name + ref.type().stringValue();
                            final Set<String> provided = methods(owner);
                            if (name.equals("fromNBT")) callers.add(caller.thisClass().asInternalName());
                            if (provided.contains(signature)) continue;
                            // Some original integrations are replaced by Mixins. Check every
                            // overload of exposed methods and missing save/load entry points.
                            if (name.endsWith("NBT") || name.endsWith("Packet") || REQUIRED_ENTRY_POINTS.contains(name)
                                || provided.stream().anyMatch(method -> method.startsWith(name + "("))) {
                                failures.add(caller.thisClass().asInternalName() + " -> " + owner + "." + signature);
                            }
                        }
                    }
                }
            }
        }
        assertTrue(callers.contains("github/kasuminova/mmce/common/util/AEFluidInventoryUpgradeable"), "MMCE missing");
        assertTrue(callers.contains("gregtech/common/inventory/appeng/SerializableFluidList"), "GTCEu fluids missing");
        assertTrue(callers.contains("gregtech/common/inventory/appeng/SerializableItemList"), "GTCEu items missing");
        assertTrue(failures.isEmpty(), () -> "Unresolved legacy calls:\n" + String.join("\n", failures));
    }

    private static void requireMethod(final String owner, final String signature, final boolean isStatic) {
        final ClassModel type = TYPES.get(owner);
        assertNotNull(type, owner);
        assertTrue(type.methods().stream().anyMatch(method ->
            Modifier.isPublic(method.flags().flagsMask()) && Modifier.isStatic(method.flags().flagsMask()) == isStatic
                && signature.equals(method.methodName().stringValue() + method.methodType().stringValue())),
            owner + "." + signature);
    }

    private static Set<String> methods(final String owner) {
        if (METHODS.containsKey(owner)) return METHODS.get(owner);
        final ClassModel type = TYPES.get(owner);
        if (type == null) return Set.of();
        final Set<String> methods = new HashSet<>();
        type.superclass().ifPresent(parent -> methods.addAll(methods(parent.asInternalName())));
        type.interfaces().forEach(parent -> methods.addAll(methods(parent.asInternalName())));
        methods.removeIf(method -> method.startsWith("<init>("));
        for (var method : type.methods()) {
            if (!Modifier.isPrivate(method.flags().flagsMask())) {
                methods.add(method.methodName().stringValue() + method.methodType().stringValue());
            }
        }
        METHODS.put(owner, methods);
        return methods;
    }
}
