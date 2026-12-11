package dev.caecorthus.sparkdlc.role.killer.catnecromancer;

import net.minecraft.nbt.NbtCompound;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.world.World;
import org.jetbrains.annotations.NotNull;
import org.ladysnake.cca.api.v3.component.ComponentKey;
import org.ladysnake.cca.api.v3.component.ComponentRegistry;
import org.ladysnake.cca.api.v3.component.sync.AutoSyncedComponent;

/**
 * Stable CCA contract {@code sparkdlc:cat_necromancer_revives}: the round's pool of Cat Necromancer revivals, shared by
 * every Cat Necromancer as in StarRailExpress's {@code NecromancerComponent}. Each death of a killer-side player in a
 * running round adds one; each revival spends one. Synced to everyone (the HUD shows it); cleared at every round
 * boundary.
 * 稳定 CCA 契约 {@code sparkdlc:cat_necromancer_revives}：本局猫娘召唤师的复活次数池，与 StarRailExpress 的
 * {@code NecromancerComponent} 一样由所有猫娘召唤师共用。进行中的对局里每死一名杀手方玩家加一次；每次复活用掉一次。同步给
 * 所有人（HUD 显示）；每个回合边界清空。
 */
public final class CatReviveWorldComponent implements AutoSyncedComponent {
    public static final ComponentKey<CatReviveWorldComponent> KEY = ComponentRegistry.getOrCreate(
            CatNecromancerRules.ROLE_ID.withSuffixedPath("_revives"), CatReviveWorldComponent.class);
    static final String AVAILABLE = "Available";

    private final World world;
    private int available;

    public CatReviveWorldComponent(World world) {
        this.world = world;
    }

    public int available() {
        return available;
    }

    /** Server only: one more revival. / 仅服务端：增加一次复活。 */
    public void add() {
        set(available + 1);
    }

    /** Server only: spends one revival; false when none is left. / 仅服务端：用掉一次复活；没有剩余时返回 false。 */
    public boolean spend() {
        if (available <= 0) {
            return false;
        }
        set(available - 1);
        return true;
    }

    /** Server only: a fresh round. / 仅服务端：新的一局。 */
    public void clear() {
        set(0);
    }

    private void set(int value) {
        int next = Math.max(0, value);
        if (next != available) {
            available = next;
            if (!world.isClient()) {
                KEY.sync(world);
            }
        }
    }

    @Override
    public void readFromNbt(@NotNull NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
        available = Math.max(0, tag.getInt(AVAILABLE));
    }

    @Override
    public void writeToNbt(@NotNull NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
        if (available > 0) {
            tag.putInt(AVAILABLE, available);
        }
    }
}
