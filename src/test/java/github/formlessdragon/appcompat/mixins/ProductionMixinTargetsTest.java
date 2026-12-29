package github.formlessdragon.appcompat.mixins;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import it.unimi.dsi.fastutil.objects.ObjectList;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodNode;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.jar.JarFile;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

/**
 * Reads the release bytecode and its refmap without loading mod classes. Minecraft overrides
 * must resolve in SRG dependency jars. The two AE2S card hooks have stable, unmapped names.
 * Run with verifyProductionMixins (also part of check).
 */
class ProductionMixinTargetsTest {
    private static final String ROOT = "github/formlessdragon/appcompat/mixins/";

    static Stream<Hook> hooks() {
        final String machine = "github/kasuminova/mmce/common/tile/base/MEMachineComponent";
        final String tank = "github/kasuminova/mmce/common/util/AEFluidInventoryUpgradeable";
        final String provider = "github/kasuminova/mmce/common/tile/MEPatternProvider";
        final String card = "ae2/items/tools/MemoryCardItem";
        final String mirror = "github/kasuminova/mmce/common/block/appeng/BlockMEPatternMirrorImage";
        final String packaged = "thelm/packagedauto/";
        return Stream.of(
            new Hook("sonarcore/MixinAE2Helper", "appcompat$preserveFluidAmount", "sonar/core/integration/AE2Helper",
                "convertAEFluidStack", "(Lappeng/api/storage/data/IAEStack;)Lsonar/core/api/fluids/StoredFluidStack;"),
            new Hook("mmce/MixinMEItemInputBus", "appcompat$applyItemFilters", "github/kasuminova/mmce/common/tile/MEItemInputBus",
                "uploadSettings", "(Lnet/minecraft/nbt/NBTTagCompound;)V"),
            new Hook("mmce/MixinAEFluidInventoryUpgradeable", "appcompat$checkAvailableSpace", tank, "fill",
                "(ILnet/minecraftforge/fluids/FluidStack;Z)I"),
            new Hook("mmce/MixinAEFluidInventoryUpgradeable", "appcompat$drainWithTags", tank, "drain",
                "(IIZ)Lnet/minecraftforge/fluids/FluidStack;"),
            new Hook("mmce/MixinMEMachineComponent", "appcompat$createNode", machine, "func_145829_t", "()V"),
            new Hook("mmce/MixinMEMachineComponent", "appcompat$destroyOnInvalidate", machine, "func_145843_s", "()V"),
            new Hook("mmce/MixinMEMachineComponent", "appcompat$destroyOnUnload", machine, "onChunkUnload", "()V"),
            new Hook("mmce/MixinMEPatternProvider", "appcompat$validatePatternProvider", provider, "func_145829_t", "()V"),
            new Hook("mmce/MixinMemoryCardItem", "appcompat$allowSettingsTransfer", card, "onItemUseFirst",
                "(Lnet/minecraft/entity/player/EntityPlayer;Lnet/minecraft/world/World;Lnet/minecraft/util/math/BlockPos;"
                    + "Lnet/minecraft/util/EnumFacing;FFFLnet/minecraft/util/EnumHand;)Lnet/minecraft/util/EnumActionResult;"),
            new Hook("mmce/MixinMemoryCardItem", "appcompat$clearLegacySettings", card, "clearCard",
                "(Lnet/minecraft/item/ItemStack;)V"),
            new Hook("mmce/MixinBlockMEPatternMirrorImage", "appcompat$saveBinding", mirror, "func_180639_a",
                "(Lnet/minecraft/world/World;Lnet/minecraft/util/math/BlockPos;Lnet/minecraft/block/state/IBlockState;"
                    + "Lnet/minecraft/entity/player/EntityPlayer;Lnet/minecraft/util/EnumHand;Lnet/minecraft/util/EnumFacing;FFF)Z"),
            new Hook("packagedauto/MixinTileBase", "appcompat$readNode", packaged + "tile/TileBase",
                "func_145839_a", "(Lnet/minecraft/nbt/NBTTagCompound;)V"),
            new Hook("packagedauto/MixinTileBase", "appcompat$writeNode", packaged + "tile/TileBase",
                "func_189515_b", "(Lnet/minecraft/nbt/NBTTagCompound;)Lnet/minecraft/nbt/NBTTagCompound;"),
            new Hook("packagedauto/MixinGuiContainerTileBase", "appcompat$drawFalseCopyEmptyingTooltip",
                packaged + "client/gui/GuiContainerTileBase", "func_73863_a", "(IIF)V"),
            new Hook("packagedauto/MixinItemRecipeHolder", "appcompat$formatRecipeTooltip",
                packaged + "item/ItemRecipeHolder", "func_77624_a",
                "(Lnet/minecraft/item/ItemStack;Lnet/minecraft/world/World;Ljava/util/List;Lnet/minecraft/client/util/ITooltipFlag;)V")
        );
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("hooks")
    void requiredSelectorResolvesToTheProductionMethod(final Hook hook) throws IOException {
        try (JarFile release = new JarFile(System.getProperty("appcompat.productionJar"))) {
            final JsonObject config = json(release, "appcompat.mixin.json");
            final String dottedMixin = hook.mixin.replace('/', '.');
            assertTrue(Stream.of("mixins", "client")
                .flatMap(key -> StreamSupport.stream(config.getAsJsonArray(key).spliterator(), false))
                .anyMatch(entry -> entry.getAsString().equals(dottedMixin)), "Mixin must be enabled in the release config");
            final JsonObject mappings = json(release, config.get("refmap").getAsString()).getAsJsonObject("mappings");
            final String mixinName = ROOT + hook.mixin;
            final ClassNode mixin = readClass(release, mixinName);
            final AnnotationNode declaration = annotation(mixin.invisibleAnnotations, "Lorg/spongepowered/asm/mixin/Mixin;");
            assertNotNull(declaration);
            assertTrue(((List<?>) value(declaration, "value")).stream()
                .anyMatch(target -> target.toString().equals("L" + hook.target + ";")), "Unexpected mixin target");
            final MethodNode handler = mixin.methods.stream().filter(method -> method.name.equals(hook.handler))
                .findFirst().orElseThrow();
            final AnnotationNode injector = handler.visibleAnnotations.stream()
                .filter(a -> a.desc.equals("Lorg/spongepowered/asm/mixin/injection/Inject;")
                    || a.desc.equals("Lorg/spongepowered/asm/mixin/injection/Redirect;")
                    || a.desc.equals("Lorg/spongepowered/asm/mixin/injection/ModifyArg;"))
                .findFirst().orElseThrow();
            final List<?> selectors = (List<?>) value(injector, "method");
            final JsonObject mixinMappings = mappings.getAsJsonObject(mixinName);
            assertTrue(selectors.stream().map(Object::toString).anyMatch(selector -> {
                final String resolved = mixinMappings != null && mixinMappings.has(selector)
                    ? mixinMappings.get(selector).getAsString() : selector;
                return resolved.equals(hook.method) || resolved.equals(hook.method + hook.descriptor)
                    || resolved.equals("L" + hook.target + ";" + hook.method + hook.descriptor);
            }), () -> "Release selector does not resolve to " + hook.method + hook.descriptor + ": " + selectors);
            final ClassNode target = productionClass(hook.target);
            assertTrue(target.methods.stream().anyMatch(method -> method.name.equals(hook.method)
                && method.desc.equals(hook.descriptor)), "Expected method must actually exist in the SRG dependency");
            assertEquals(1, value(injector, "require"), "Critical hooks must fail loudly if their target disappears");
        }
    }

    @Test
    void chiselCertusRedirectsTheThreeLegacyBlockLookups() throws IOException {
        try (JarFile release = new JarFile(System.getProperty("appcompat.productionJar"))) {
            final JsonObject config = json(release, "appcompat.mixin.json");
            assertTrue(StreamSupport.stream(config.getAsJsonArray("mixins").spliterator(), false)
                .anyMatch(entry -> entry.getAsString().equals("chisel.MixinCertus")));
            final ClassNode mixin = readClass(release, ROOT + "chisel/MixinCertus");
            final AnnotationNode declaration = annotation(mixin.invisibleAnnotations, "Lorg/spongepowered/asm/mixin/Mixin;");
            final String target = (String) ((List<?>) value(declaration, "targets")).getFirst();
            final MethodNode handler = mixin.methods.stream().filter(m -> m.name.equals("appcompat$certusNamespace"))
                .findFirst().orElseThrow();
            final AnnotationNode injector = annotation(handler.visibleAnnotations,
                "Lorg/spongepowered/asm/mixin/injection/ModifyConstant;");
            final AnnotationNode constant = (AnnotationNode) ((List<?>) value(injector, "constant")).getFirst();
            assertEquals("appliedenergistics2", value(constant, "stringValue"));
            assertEquals(3, value(injector, "require"));
            assertEquals(ObjectList.of("ae2"), stringConstants(handler));

            final ClassNode certus = productionClass(target.replace('.', '/'));
            final MethodNode recipes = certus.methods.stream()
                .filter(m -> ((List<?>) value(injector, "method")).contains(m.name)).findFirst().orElseThrow();
            assertEquals(ObjectList.of(
                "certus", "appliedenergistics2", "quartz_block",
                "certus", "appliedenergistics2", "quartz_pillar",
                "certus", "appliedenergistics2", "chiseled_quartz_block"), stringConstants(recipes));
        }
    }

    private static ObjectList<String> stringConstants(final MethodNode method) {
        final ObjectArrayList<String> strings = new ObjectArrayList<>();
        for (final var insn : method.instructions) {
            if (insn instanceof LdcInsnNode ldc && ldc.cst instanceof String value) {
                strings.add(value);
            }
        }
        return strings;
    }

    private static ClassNode productionClass(final String name) throws IOException {
        final String paths = System.getProperty("appcompat.productionMods");
        for (final String path : paths.split(Pattern.quote(java.io.File.pathSeparator))) {
            try (JarFile dependency = new JarFile(Path.of(path).toFile())) {
                if (dependency.getJarEntry(name + ".class") != null) {
                    return readClass(dependency, name);
                }
            }
        }
        return fail("No production dependency contains " + name);
    }

    private static ClassNode readClass(final JarFile jar, final String name) throws IOException {
        final var entry = jar.getJarEntry(name + ".class");
        assertNotNull(entry, name);
        try (var input = jar.getInputStream(entry)) {
            final ClassNode node = new ClassNode();
            new ClassReader(input).accept(node, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
            return node;
        }
    }

    private static JsonObject json(final JarFile jar, final String name) throws IOException {
        final var entry = jar.getJarEntry(name);
        assertNotNull(entry, name);
        try (var reader = new InputStreamReader(jar.getInputStream(entry), StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        }
    }

    private static AnnotationNode annotation(final List<AnnotationNode> annotations, final String descriptor) {
        return annotations == null ? null : annotations.stream().filter(a -> a.desc.equals(descriptor)).findFirst().orElse(null);
    }

    private static Object value(final AnnotationNode annotation, final String key) {
        if (annotation.values != null) {
            for (int i = 0; i < annotation.values.size(); i += 2) {
                if (annotation.values.get(i).equals(key)) {
                    return annotation.values.get(i + 1);
                }
            }
        }
        return null;
    }

    private record Hook(String mixin, String handler, String target, String method, String descriptor) {
        @Override
        public String toString() {
            return this.mixin + "." + this.handler;
        }
    }
}
