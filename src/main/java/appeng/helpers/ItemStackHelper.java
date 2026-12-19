package appeng.helpers;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraftforge.common.util.Constants;

import java.util.Arrays;

public class ItemStackHelper {

    public static NBTTagCompound stackToNBT(final ItemStack stack) {
        final NBTTagCompound tag = new NBTTagCompound();
        stackWriteToNBT(stack, tag);
        return tag;
    }

    public static void stackWriteToNBT(final ItemStack stack, final NBTTagCompound tag) {
        // Vanilla only writes optional fields when present. Do not carry a previous
        // stack's data across writes to a reused compound (e.g. a filter slot).
        tag.removeTag("tag");
        tag.removeTag("ForgeCaps");
        stack.writeToNBT(tag);
        if (stack.getCount() > Byte.MAX_VALUE) {
            tag.setInteger("stackSize", stack.getCount());
        } else {
            tag.removeTag("stackSize");
        }
    }

    public static ItemStack stackFromNBT(final NBTTagCompound tag) {
        final ItemStack stack = new ItemStack(tag);
        if (tag.hasKey("stackSize", Constants.NBT.TAG_INT)) {
            stack.setCount(tag.getInteger("stackSize"));
        }
        return stack;
    }

    public static void readInventory(final ItemStack[] stacks, final NBTTagCompound data, final String name) {
        // AE2UEL wraps Items and Size in a compound. AppCompat stores the list directly.
        final NBTTagList list = data.hasKey(name, Constants.NBT.TAG_COMPOUND)
            ? data.getCompoundTag(name).getTagList("Items", Constants.NBT.TAG_COMPOUND)
            : data.getTagList(name, Constants.NBT.TAG_COMPOUND);
        Arrays.fill(stacks, ItemStack.EMPTY);
        for (int i = 0; i < list.tagCount(); i++) {
            final NBTTagCompound tag = list.getCompoundTagAt(i);
            if (!tag.hasKey("Slot", Constants.NBT.TAG_ANY_NUMERIC)) {
                continue;
            }
            final int slot = tag.hasKey("Slot", Constants.NBT.TAG_BYTE)
                ? Byte.toUnsignedInt(tag.getByte("Slot")) : tag.getInteger("Slot");
            if (slot >= 0 && slot < stacks.length) {
                stacks[slot] = stackFromNBT(tag);
            }
        }
    }

    public static void writeInventory(final ItemStack[] stacks, final NBTTagCompound data, final String name) {
        final NBTTagList list = new NBTTagList();
        for (int i = 0; i < stacks.length; i++) {
            if (!stacks[i].isEmpty()) {
                final NBTTagCompound tag = stackToNBT(stacks[i]);
                if (i <= 255) {
                    tag.setByte("Slot", (byte) i);
                } else {
                    tag.setInteger("Slot", i);
                }
                list.appendTag(tag);
            }
        }
        data.setTag(name, list);
    }
}
