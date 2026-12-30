package github.formlessdragon.appcompat.mixins.mmce;

import ae2.api.crafting.IPatternDetails;
import ae2.api.crafting.PatternDetailsHelper;
import ae2.api.implementations.blockentities.PatternContainerGroup;
import ae2.api.inventories.InternalInventory;
import ae2.api.inventories.PlatformInventoryWrapper;
import ae2.api.networking.IGrid;
import ae2.api.networking.IGridNodeListener;
import ae2.api.networking.IManagedGridNode;
import ae2.api.networking.crafting.ICraftingProvider;
import ae2.api.networking.security.IActionSource;
import ae2.api.stacks.AEFluidKey;
import ae2.api.stacks.AEItemKey;
import ae2.api.stacks.AEKey;
import ae2.api.stacks.KeyCounter;
import ae2.api.storage.MEStorage;
import ae2.api.storage.StorageHelper;
import ae2.api.util.ICustomName;
import ae2.helpers.patternprovider.PatternContainer;
import ae2.me.helpers.ActionHostEnergySource;
import ae2.text.TextComponentItemStack;
import ae2.util.inv.SupplierInternalInventory;
import appeng.api.networking.crafting.ICraftingPatternDetails;
import appeng.tile.inventory.AppEngInternalInventory;
import appeng.util.Platform;
import appeng.util.inv.InvOperation;
import github.formlessdragon.appcompat.bridge.mmce.PatternProviderCacheExtensions;
import github.formlessdragon.appcompat.bridge.mmce.PatternProviderCacheInsertion;
import github.formlessdragon.appcompat.bridge.mmce.PatternProviderItemFilter;
import github.kasuminova.mmce.common.tile.MEPatternProvider;
import github.kasuminova.mmce.common.util.AEFluidInventoryUpgradeable;
import github.kasuminova.mmce.common.util.InfItemFluidHandler;
import hellfirepvp.modularmachinery.ModularMachinery;
import hellfirepvp.modularmachinery.common.CommonProxy;
import hellfirepvp.modularmachinery.common.machine.MachineComponent;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.util.text.translation.I18n;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.items.IItemHandler;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

@SuppressWarnings({"SynchronizationOnLocalVariableOrMethodParameter", "SynchronizeOnNonFinalField", "deprecation"})
@Mixin(value = MEPatternProvider.class, remap = false, priority = 999)
public abstract class MixinMEPatternProvider extends MixinMEMachineComponent implements ICraftingProvider, PatternContainer, ICustomName {

    @Unique
    private final InternalInventory appcompat$terminalPatternInventory = new SupplierInternalInventory<>(
        () -> new PlatformInventoryWrapper(getPatterns()));
    @Unique
    private IPatternDetails[] appcompat$details = new IPatternDetails[MEPatternProvider.PATTERNS];
    @Unique
    private ItemStack[] appcompat$decodedFrom = new ItemStack[MEPatternProvider.PATTERNS];
    @Shadow
    public boolean handlerDirty;
    @Shadow
    protected boolean shouldReturnItems;
    @Shadow
    protected volatile boolean machineCompleted;
    @Shadow
    @Final
    protected InfItemFluidHandler handler;
    @Shadow
    @Final
    protected AppEngInternalInventory subItemHandler;
    @Shadow
    @Final
    protected AEFluidInventoryUpgradeable subFluidHandler;
    @Shadow
    @Final
    protected ICraftingPatternDetails[] details;
    @Shadow
    protected MEPatternProvider.WorkModeSetting workMode;
    @Shadow
    protected int currentPatternIdx;
    @Shadow
    protected ICraftingPatternDetails currentPattern;
    @Shadow
    @Final
    protected List<MachineComponent<?>> combinationComponents;
    @Shadow
    private String machineName;
    @Unique
    private boolean appcompat$terminalVisible = true;

    @Shadow
    public abstract AppEngInternalInventory getPatterns();

    @Shadow
    protected abstract void refreshPattern(int slot);

    @Shadow
    public abstract InfItemFluidHandler getInfHandler();

    @Shadow
    public abstract boolean isBusy();

    @Shadow
    public abstract void markChunkDirty();

    @Shadow
    public abstract boolean hasCustomInventoryName();

    @Shadow
    public abstract String getCustomInventoryName();

    @Inject(method = "<init>", at = @At("RETURN"), require = 1)
    private void appcompat$installPatternFilter(final CallbackInfo ci) {
        getPatterns().setFilter(PatternProviderItemFilter.INSTANCE);
    }

    @Override
    public boolean isVisibleInTerminal() {
        return this.appcompat$terminalVisible;
    }

    @Override
    public boolean canModifyTerminalVisibility() {
        return true;
    }

    @Override
    public void setTerminalVisibility(final boolean visible) {
        if (this.appcompat$terminalVisible != visible) {
            this.appcompat$terminalVisible = visible;
            saveChanges();
        }
    }

    @Override
    public List<IPatternDetails> getAvailablePatterns() {
        final IManagedGridNode node = this.getMainNode();
        final List<IPatternDetails> result = new ObjectArrayList<>();
        if (node == null || !node.isOnline()) {
            return result;
        }
        final AppEngInternalInventory patterns = getPatterns();
        for (int slot = 0; slot < patterns.getSlots(); slot++) {
            final ItemStack stack = patterns.getStackInSlot(slot);
            final IPatternDetails detail = appcompat$decode(slot, stack);
            if (detail != null) {
                result.add(detail);
            }
        }
        return result;
    }

    @Unique
    private IPatternDetails appcompat$decode(final int slot, final ItemStack stack) {
        if (slot >= this.appcompat$details.length) {
            final int size = Math.max(slot + 1, getPatterns().getSlots());
            this.appcompat$details = Arrays.copyOf(this.appcompat$details, size);
            this.appcompat$decodedFrom = Arrays.copyOf(this.appcompat$decodedFrom, size);
        }
        final ItemStack cached = this.appcompat$decodedFrom[slot];
        if (stack.isEmpty()) {
            this.appcompat$decodedFrom[slot] = ItemStack.EMPTY;
            this.appcompat$details[slot] = null;
            return null;
        }
        if (cached != null && ItemStack.areItemStacksEqual(cached, stack) && this.appcompat$details[slot] != null) {
            return this.appcompat$details[slot];
        }
        final AEItemKey key = AEItemKey.of(stack);
        final IPatternDetails detail = key == null ? null : PatternDetailsHelper.decodePattern(key, getWorld());
        this.appcompat$decodedFrom[slot] = stack.copy();
        this.appcompat$details[slot] = detail;
        return detail;
    }

    @Override
    public void onMainNodeStateChanged(final IGridNodeListener.State reason) {
        super.onMainNodeStateChanged(reason);
        appcompat$requestPatternUpdate();
    }

    @Unique
    private void appcompat$clearPatternCache() {
        Arrays.fill(this.appcompat$decodedFrom, null);
        Arrays.fill(this.appcompat$details, null);
    }

    @Override
    public boolean pushPattern(final IPatternDetails patternDetails, final KeyCounter[] inputHolder, final int multiplier) {
        if (multiplier <= 0 || !canMergePatternPush(patternDetails)
            || !PatternProviderCacheExtensions.supportsInputs(inputHolder)) {
            return false;
        }
        final InfItemFluidHandler handler = getInfHandler();
        if (handler == null) {
            return false;
        }
        for (final KeyCounter counter : inputHolder) {
            counter.forEach((what, amount) -> {
                if (amount > 0) {
                    appcompat$pushKey(handler, what, amount);
                }
            });
            counter.clear();
        }
        return true;
    }

    @Unique
    private void appcompat$pushKey(final InfItemFluidHandler handler, final AEKey what, final long amount) {
        if (what instanceof AEItemKey itemKey) {
            PatternProviderCacheInsertion.appendItems(handler, itemKey, amount);
        } else if (what instanceof AEFluidKey fluidKey) {
            PatternProviderCacheInsertion.appendFluid(handler, fluidKey, amount);
        } else {
            PatternProviderCacheExtensions.push(handler, what, amount);
        }
    }

    @Override
    public boolean canMergePatternPush(final IPatternDetails patternDetails) {
        if (patternDetails == null || isBusy()) {
            return false;
        }
        final IManagedGridNode node = this.getMainNode();
        return node != null && node.isActive() && containsPattern(patternDetails.getDefinition());
    }

    @Override
    public int getMaxPatternPushMultiplier(final IPatternDetails patternDetails, final int maxMultiplier) {
        if (!canMergePatternPush(patternDetails) || maxMultiplier <= 0) {
            return 0;
        }
        return maxMultiplier;
    }

    @Unique
    private void appcompat$requestPatternUpdate() {
        final IManagedGridNode node = this.getMainNode();
        if (node == null || !node.isReady() || !node.hasGridBooted()
            || node.getNode() == null || node.getGrid() == null) {
            return;
        }
        ICraftingProvider.requestUpdate(node);
    }

    @Override
    public IGrid getGrid() {
        final IManagedGridNode node = this.getMainNode();
        return node == null ? null : node.getGrid();
    }

    @Override
    public InternalInventory getTerminalPatternInventory() {
        return this.appcompat$terminalPatternInventory;
    }

    @Override
    public boolean containsPattern(final AEItemKey pattern) {
        if (pattern == null) {
            return false;
        }
        final AppEngInternalInventory patterns = getPatterns();
        for (int slot = 0; slot < patterns.getSlots(); slot++) {
            if (pattern.matches(patterns.getStackInSlot(slot))) {
                return true;
            }
        }
        return false;
    }

    @Override
    public long getTerminalSortOrder() {
        return ((long) getPos().getZ() << 24) ^ ((long) getPos().getX() << 8) ^ getPos().getY();
    }

    @Override
    public void openTerminalPatternContainerGui(final EntityPlayer player) {
        player.openGui(ModularMachinery.MODID, CommonProxy.GuiType.ME_PATTERN_PROVIDER.ordinal(), player.world, getPos().getX(), getPos().getY(), getPos().getZ());
    }

    @Override
    public PatternContainerGroup getTerminalGroup() {
        final ItemStack iconStack = getVisualItemStack();
        final AEItemKey icon = AEItemKey.of(iconStack);
        final ITextComponent name;
        if (hasCustomName()) {
            name = new TextComponentString(getCustomName());
        } else if (machineName != null) {
            if (I18n.canTranslate(getMachineName())) {
                name = new TextComponentTranslation(getMachineName());
            } else {
                name = new TextComponentString(getMachineName());
            }
        } else {
            name = TextComponentItemStack.of(iconStack);
        }
        return new PatternContainerGroup(icon, name, Collections.emptyList());
    }

    /**
     * @author circulation
     * @reason 旧实现的 IntStream method reference 固化为 ItemStackHandler 接收者
     */
    @Overwrite
    public boolean isAllDefault() {
        for (int slot = 0; slot < this.subItemHandler.getSlots(); slot++) {
            if (!this.subItemHandler.getStackInSlot(slot).isEmpty()) {
                return false;
            }
        }
        if (this.subFluidHandler.getFluidInSlot(0) != null) {
            return false;
        }
        final AppEngInternalInventory patterns = getPatterns();
        for (int slot = 0; slot < patterns.getSlots(); slot++) {
            if (!patterns.getStackInSlot(slot).isEmpty()) {
                return false;
            }
        }
        return this.workMode == MEPatternProvider.WorkModeSetting.DEFAULT && this.handler.isEmpty();
    }

    /**
     * @author circulation
     * @reason 旧 proxy 在节点尚未入网时没有 grid，样板更新改走新 AE provider service
     */
    @Overwrite
    public void notifyNeighbors() {
        appcompat$requestPatternUpdate();
        final var world = getWorld();
        if (world != null) {
            Platform.notifyBlocksOfNeighbors(world, getPos());
        }
    }

    /**
     * @author circulation
     * @reason 保留旧样板缓存刷新语义，同时禁止向 legacy proxy 投递事件
     */
    @Overwrite
    protected void refreshPatterns() {
        for (int slot = 0; slot < MEPatternProvider.PATTERNS; slot++) {
            refreshPattern(slot);
        }
        if (this.currentPatternIdx >= 0 && this.currentPatternIdx < this.details.length) {
            final ICraftingPatternDetails pattern = this.details[this.currentPatternIdx];
            if (pattern == null) {
                this.currentPatternIdx = -1;
                this.currentPattern = null;
            } else {
                for (int slot = 0; slot < this.details.length; slot++) {
                    if (pattern.equals(this.details[slot])) {
                        this.currentPatternIdx = slot;
                    }
                }
                this.currentPattern = pattern;
            }
        }
        appcompat$requestPatternUpdate();
    }

    /**
     * @author circulation
     * @reason 样板变更不再访问未入网 legacy proxy
     */
    @Overwrite
    public void onChangeInventory(final IItemHandler inventory, final int slot, final InvOperation operation,
                                  final ItemStack removedStack, final ItemStack newStack) {
        if (slot >= 0 && slot < MEPatternProvider.PATTERNS) {
            refreshPattern(slot);
        }
        appcompat$requestPatternUpdate();
    }

    /**
     * @author circulation
     * @reason 覆写到新实现
     */
    @Overwrite
    private void returnItems() {
        if (!this.shouldReturnItems) {
            return;
        }
        // MMCE only schedules a new click when this task is no longer pending.
        this.shouldReturnItems = false;
        final IManagedGridNode node = this.getMainNode();
        if (node == null || !node.isActive() || !node.isPowered()) {
            return;
        }
        this.machineCompleted = true;
        synchronized (this.handler) {
            returnItem(this.handler);
        }
        for (final MachineComponent<?> component : this.combinationComponents) {
            final Object provider = component.getContainerProvider();
            if (!(provider instanceof InfItemFluidHandler infHandler)) {
                throw new IllegalStateException("Unexpected pattern provider cache type: " + provider);
            }
            synchronized (infHandler) {
                returnItem(infHandler);
            }
        }
        this.handlerDirty = true;
        markChunkDirty();
    }

    /**
     * @author circulation
     * @reason 覆写到新实现
     */
    @Overwrite
    private void returnItem(final InfItemFluidHandler infHandler) {
        final IManagedGridNode node = this.getMainNode();
        final IGrid grid = node == null ? null : node.getGrid();
        if (grid == null) {
            return;
        }
        final MEStorage net = grid.getStorageService().getInventory();
        final ActionHostEnergySource energy = new ActionHostEnergySource(this);
        final IActionSource source = IActionSource.ofMachine(this);

        final List<ItemStack> itemStacks = infHandler.getItemStackList();
        for (int i = 0; i < itemStacks.size(); i++) {
            final ItemStack stack = itemStacks.get(i);
            if (stack.isEmpty()) {
                continue;
            }
            final AEItemKey key = AEItemKey.of(stack);
            if (key == null) {
                continue;
            }
            final long inserted = StorageHelper.poweredInsert(energy, net, key, stack.getCount(), source);
            final int remaining = stack.getCount() - (int) inserted;
            itemStacks.set(i, remaining <= 0 ? ItemStack.EMPTY : key.toStack(remaining));
        }

        final List<FluidStack> fluidStacks = infHandler.getFluidStackList();
        for (int i = 0; i < fluidStacks.size(); i++) {
            final FluidStack stack = fluidStacks.get(i);
            if (stack == null) {
                continue;
            }
            final AEFluidKey key = AEFluidKey.of(stack);
            if (key == null) {
                continue;
            }
            final long inserted = StorageHelper.poweredInsert(energy, net, key, stack.amount, source);
            final long remaining = stack.amount - inserted;
            fluidStacks.set(i, remaining <= 0 ? null : key.toStack((int) Math.min(remaining, Integer.MAX_VALUE)));
        }

        PatternProviderCacheExtensions.returnStacks(grid, this, infHandler);
    }

    @Inject(method = "readCustomNBT", at = @At("TAIL"))
    private void appcompat$readPatternNBT(final NBTTagCompound compound, final CallbackInfo ci) {
        this.appcompat$terminalVisible = !compound.hasKey("appcompat_terminal_visible")
            || compound.getBoolean("appcompat_terminal_visible");
        appcompat$clearPatternCache();
        appcompat$requestPatternUpdate();
    }

    @Inject(method = "writeCustomNBT", at = @At("TAIL"))
    private void appcompat$writePatternNBT(final NBTTagCompound compound, final CallbackInfo ci) {
        compound.setBoolean("appcompat_terminal_visible", this.appcompat$terminalVisible);
    }

    @Inject(method = "validate", at = @At("TAIL"), remap = true, require = 1)
    private void appcompat$validatePatternProvider(final CallbackInfo ci) {
        appcompat$requestPatternUpdate();
    }

    public boolean hasCustomName() {
        return hasCustomInventoryName();
    }

    @Nullable
    public String getCustomName() {
        return getCustomInventoryName();
    }

    @Shadow
    public abstract void setCustomName(@Nullable String customName);

    @Shadow
    public abstract void saveChanges();

    @Shadow
    public abstract String getMachineName();

    @Override
    public boolean canEditTerminalName() {
        return true;
    }

    @Override
    public void setTerminalCustomName(@Nullable String name) {
        setCustomName(name);
        saveChanges();
    }
}
