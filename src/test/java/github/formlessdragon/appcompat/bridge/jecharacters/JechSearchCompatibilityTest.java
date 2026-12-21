package github.formlessdragon.appcompat.bridge.jecharacters;

import me.towdium.jecharacters.JechConfig;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;

import java.io.IOException;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.*;

class JechSearchCompatibilityTest {
    @Test
    void includesTheCurrentProviderSearchWithoutReplacingUserSettingsOrAddingDuplicates() throws IOException {
        final var original = JechConfig.listAdditionalString;
        final String directory = "ae2.me.service.ActivePatternProviderDirectory:matchesDirectoryQuery";
        try {
            JechConfig.listAdditionalString = new String[]{"example.Mod:search"};
            JechSearchCompatibility.addAE2SearchMethods();
            final var once = JechConfig.listAdditionalString.clone();
            JechSearchCompatibility.addAE2SearchMethods();
            assertArrayEquals(once, JechConfig.listAdditionalString);
            assertEquals("example.Mod:search", once[0]);
            assertEquals(1, Arrays.stream(once).filter(directory::equals).count());
            final String[] target = directory.split(":");
            try (var bytes = getClass().getResourceAsStream("/" + target[0].replace('.', '/') + ".class")) {
                assertNotNull(bytes);
                final var type = new ClassNode();
                new ClassReader(bytes).accept(type, ClassReader.SKIP_CODE);
                assertTrue(type.methods.stream().anyMatch(method -> method.name.equals(target[1])));
            }
        } finally {
            JechConfig.listAdditionalString = original;
        }
    }
}
