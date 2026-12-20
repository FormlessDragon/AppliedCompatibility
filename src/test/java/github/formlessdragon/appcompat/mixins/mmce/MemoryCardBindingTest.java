package github.formlessdragon.appcompat.mixins.mmce;

import ae2.api.implementations.items.MemoryCardMessages;
import ae2.items.tools.MemoryCardItem;
import github.formlessdragon.appcompat.bridge.mmce.LegacyMemoryCard;
import github.kasuminova.mmce.common.block.appeng.BlockMEPatternMirrorImage;
import github.kasuminova.mmce.common.block.appeng.BlockMEPatternProvider;
import github.kasuminova.mmce.common.tile.MEPatternMirrorImage;
import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Bootstrap;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.world.WorldServer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import sun.misc.Unsafe;

import static org.junit.jupiter.api.Assertions.*;

class MemoryCardBindingTest {
    private static final String PROVIDER = "modularmachinery.blockmepatternprovider";
    private TestWorld world;
    private TestPlayer player;
    private TestCard card;

    @BeforeEach
    void setUp() throws Exception {
        Bootstrap.register();
        // Use the real MMCE block handlers without starting a server or opening a GUI.
        final var field = Unsafe.class.getDeclaredField("theUnsafe");
        field.setAccessible(true);
        final Unsafe unsafe = (Unsafe) field.get(null);
        world = (TestWorld) unsafe.allocateInstance(TestWorld.class);
        world.mirror = new MEPatternMirrorImage();
        player = (TestPlayer) unsafe.allocateInstance(TestPlayer.class);
        card = new TestCard();
        player.held = new ItemStack(card);
    }

    @Test
    void providerAndMirrorShareCoordinatesAcrossReloadAndRebinding() {
        final Block provider = new BlockMEPatternProvider().setTranslationKey(PROVIDER);
        final Block mirror = new BlockMEPatternMirrorImage();
        for (BlockPos pos : new BlockPos[]{new BlockPos(-4000, 62, 9301), BlockPos.ORIGIN}) {
            player.sneaking = true;
            assertTrue(use(provider, pos));
            assertEquals("tile." + PROVIDER, card.getSettingsName(player.held));
            assertEquals(pos.toLong(), card.getData(player.held).getLong("Pos"));
            player.held = player.held.copy();
            player.sneaking = false;
            assertTrue(use(mirror, new BlockPos(4, 50, 9)));
            assertEquals(pos, world.mirror.providerPos);
            final NBTTagCompound saved = new NBTTagCompound();
            world.mirror.writeCustomNBT(saved);
            world.mirror = new MEPatternMirrorImage();
            world.mirror.readCustomNBT(saved);
            assertEquals(pos, world.mirror.providerPos);
        }
    }

    @Test
    void wrongOrIncompleteSettingsLeaveTheCurrentBindingIntact() {
        final Block mirror = new BlockMEPatternMirrorImage();
        final BlockPos bound = new BlockPos(12, 70, 5);
        world.mirror.providerPos = bound;
        for (String source : new String[]{"tile.other", "tile." + PROVIDER}) {
            card.setMemoryCardContents(player.held, source, new NBTTagCompound());
            card.message = null;
            assertTrue(use(mirror, BlockPos.ORIGIN));
            assertEquals(MemoryCardMessages.INVALID_MACHINE, card.message);
            assertEquals(bound, world.mirror.providerPos);
        }
    }

    @Test
    void replacingAndClearingSettingsDoesNotLoseTheCardsOwnName() {
        player.held.setStackDisplayName("Workshop");
        player.held.getTagCompound().setLong("exported_p2p_frequency", 42);
        final NBTTagCompound data = new NBTTagCompound();
        data.setInteger("configuredStackSize", 32);
        card.setMemoryCardContents(player.held, "tile.bus", data);
        data.setInteger("configuredStackSize", 64);
        card.getData(player.held).removeTag("configuredStackSize");
        assertEquals(32, card.getData(player.held).getInteger("configuredStackSize"));
        assertFalse(player.held.getTagCompound().hasKey("exported_p2p_frequency"));
        assertEquals("tile.bus.name", player.held.getTagCompound().getString("exported_settings_source"));
        LegacyMemoryCard.clearLegacySettings(player.held);
        MemoryCardItem.clearCard(player.held);
        assertTrue(card.getSettingsName(player.held).isEmpty());
        assertTrue(card.getData(player.held).isEmpty());
        assertEquals("Workshop", player.held.getDisplayName());
    }

    private boolean use(final Block block, final BlockPos pos) {
        return block.onBlockActivated(world, pos, block.getDefaultState(), player, EnumHand.MAIN_HAND,
            EnumFacing.UP, 0.5F, 0.5F, 0.5F);
    }

    // Plain JUnit does not apply the mixin that adds this interface to MemoryCardItem.
    private static final class TestCard extends MemoryCardItem implements LegacyMemoryCard {
        private MemoryCardMessages message;
        @Override public void notifyUser(final EntityPlayer player, final MemoryCardMessages message) {
            this.message = message;
        }
    }

    private static final class TestWorld extends WorldServer {
        private MEPatternMirrorImage mirror;
        private TestWorld() { super(null, null, null, 0, null); }
        @Override public TileEntity getTileEntity(final BlockPos pos) { return mirror; }
    }

    private static final class TestPlayer extends EntityPlayerMP {
        private ItemStack held;
        private boolean sneaking;
        private TestPlayer() { super(null, null, null, null); }
        @Override public ItemStack getHeldItem(final EnumHand hand) { return held; }
        @Override public boolean isSneaking() { return sneaking; }
        @Override public void sendMessage(final ITextComponent message) {}
    }
}
