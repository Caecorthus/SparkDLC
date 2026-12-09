package dev.caecorthus.sparkdlc.gamemode.teamfight;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.gamemode.teamfight.loadout.Loadout;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.registry.RegistryWrapper;
import org.jetbrains.annotations.Nullable;
import org.ladysnake.cca.api.v3.component.Component;
import org.ladysnake.cca.api.v3.component.ComponentKey;
import org.ladysnake.cca.api.v3.component.ComponentRegistry;

/**
 * The loadout a player saved with {@code /sparkdlc loadOut} (CCA {@code sparkdlc:team_fight_loadout}, ALWAYS_COPY):
 * kept across rounds, deaths and sessions; absent until the player saves one, and the mode then starts them with
 * its default ({@code TeamFightLoadouts.orDefault}). Server only, never synced: the loadout screen is sent it.
 * <p>It also keeps the one stack a refit moved out of the player's hand to make room for the preview gun
 * ({@code TeamFightRefit}), with the slot it came from, so that a crash in the middle of a refit loses nothing: the
 * stack is handed back when the refit ends, or when the player next joins.
 * <p>
 * 玩家用 {@code /sparkdlc loadOut} 保存的配装（CCA {@code sparkdlc:team_fight_loadout}，ALWAYS_COPY）：跨对局、死亡与会话保留；
 * 玩家保存之前不存在，此时模式以默认配装让其开局（{@code TeamFightLoadouts.orDefault}）。仅服务端，从不同步：配装界面打开时会随包发送。
 * <p>它还保存改装时为给预览枪腾位置而从玩家手中移走的那一个物品堆（{@code TeamFightRefit}）及其原栏位，这样改装中途崩溃也不会丢失
 * 任何东西：该物品堆在改装结束时归还，否则在玩家下次加入时归还。
 */
public final class TeamFightLoadoutComponent implements Component {
    public static final ComponentKey<TeamFightLoadoutComponent> KEY = ComponentRegistry.getOrCreate(
            SparkDLC.id("team_fight_loadout"), TeamFightLoadoutComponent.class);

    private static final String LOADOUT_KEY = "Loadout";
    // Both absent when nothing is stashed. / 没有暂存物品时两个键都不存在。
    private static final String REFIT_STASH_KEY = "RefitStash";
    private static final String REFIT_STASH_SLOT_KEY = "RefitStashSlot";

    private @Nullable Loadout loadout;
    private ItemStack refitStash = ItemStack.EMPTY;
    private int refitStashSlot = -1;

    public TeamFightLoadoutComponent(PlayerEntity player) {
    }

    /** Null until the player saved one. / 玩家保存之前为 null。 */
    public @Nullable Loadout loadout() {
        return loadout;
    }

    public void setLoadout(Loadout loadout) {
        this.loadout = loadout;
    }

    /**
     * Keeps {@code stack}, which a refit took out of inventory slot {@code slot}, until {@link #takeRefitStash}.
     * 保管改装从物品栏 {@code slot} 栏位取出的 {@code stack}，直到 {@link #takeRefitStash}。
     */
    public void stashForRefit(int slot, ItemStack stack) {
        refitStash = stack;
        refitStashSlot = stack.isEmpty() ? -1 : slot;
    }

    /** The inventory slot the stashed stack came from; -1 when nothing is stashed. / 暂存物品堆原本所在的物品栏栏位；没有暂存时为 -1。 */
    public int refitStashSlot() {
        return refitStashSlot;
    }

    /** Hands the stashed stack over and forgets it; EMPTY when there is none. / 交出暂存的物品堆并不再保管；没有时为 EMPTY。 */
    public ItemStack takeRefitStash() {
        ItemStack stack = refitStash;
        refitStash = ItemStack.EMPTY;
        refitStashSlot = -1;
        return stack;
    }

    @Override
    public void readFromNbt(NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
        loadout = tag.contains(LOADOUT_KEY, NbtElement.COMPOUND_TYPE)
                ? Loadout.fromNbt(tag.getCompound(LOADOUT_KEY)) : null;
        refitStash = tag.contains(REFIT_STASH_KEY, NbtElement.COMPOUND_TYPE)
                ? ItemStack.fromNbtOrEmpty(registryLookup, tag.getCompound(REFIT_STASH_KEY)) : ItemStack.EMPTY;
        refitStashSlot = refitStash.isEmpty() ? -1 : tag.getInt(REFIT_STASH_SLOT_KEY);
    }

    @Override
    public void writeToNbt(NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
        if (loadout != null) {
            tag.put(LOADOUT_KEY, loadout.toNbt());
        }
        if (!refitStash.isEmpty()) {
            tag.put(REFIT_STASH_KEY, refitStash.encode(registryLookup));
            tag.putInt(REFIT_STASH_SLOT_KEY, refitStashSlot);
        }
    }
}
