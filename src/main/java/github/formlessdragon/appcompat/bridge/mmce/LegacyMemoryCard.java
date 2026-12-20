package github.formlessdragon.appcompat.bridge.mmce;

import ae2.items.tools.MemoryCardItem;
import appeng.api.implementations.items.IMemoryCard;
import appeng.api.implementations.items.MemoryCardMessages;
import appeng.util.Platform;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.common.util.Constants;

/** Expose the AE2UEL card contract to MMCE while retaining AE2S's normal card behaviour. */
public interface LegacyMemoryCard extends IMemoryCard, ae2.api.implementations.items.IMemoryCard {

    @Override
    default void setMemoryCardContents(final ItemStack stack, final String name, final NBTTagCompound data) {
        MemoryCardItem.clearCard(stack);
        final NBTTagCompound tag = Platform.openNbtData(stack);
        tag.setString("Config", name);
        tag.setTag("Data", data.copy());
        // AE2S localizes source names ending in .name. MMCE compares the untranslated block key.
        tag.setString("exported_settings_source", name.endsWith(".name") ? name : name + ".name");
    }

    @Override
    default String getSettingsName(final ItemStack stack) {
        final NBTTagCompound tag = stack.getTagCompound();
        if (tag == null || !tag.hasKey("Data", Constants.NBT.TAG_COMPOUND)) {
            return "";
        }
        final String name = tag.getString("Config");
        // MMCE otherwise interprets a missing position as a valid link to (0, 0, 0).
        if ("tile.modularmachinery.blockmepatternprovider".equals(name)
            && !tag.getCompoundTag("Data").hasKey("Pos", Constants.NBT.TAG_LONG)) {
            return "";
        }
        return name;
    }

    @Override
    default NBTTagCompound getData(final ItemStack stack) {
        final NBTTagCompound tag = stack.getTagCompound();
        return tag == null ? new NBTTagCompound() : tag.getCompoundTag("Data").copy();
    }

    @Override
    default void notifyUser(final EntityPlayer player, final MemoryCardMessages message) {
        notifyUser(player, ae2.api.implementations.items.MemoryCardMessages.valueOf(message.name()));
    }

    static void clearLegacySettings(final ItemStack stack) {
        final NBTTagCompound tag = stack.getTagCompound();
        if (tag != null && tag.hasKey("Config", Constants.NBT.TAG_STRING) && tag.hasKey("Data", Constants.NBT.TAG_COMPOUND)) {
            tag.removeTag("Config");
            tag.removeTag("Data");
        }
    }
}
