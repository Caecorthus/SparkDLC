package dev.caecorthus.sparkdlc.role.neutral.furandoru;

import net.minecraft.nbt.NbtCompound;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.world.World;
import org.jetbrains.annotations.NotNull;
import org.ladysnake.cca.api.v3.component.ComponentKey;
import org.ladysnake.cca.api.v3.component.ComponentRegistry;
import org.ladysnake.cca.api.v3.component.sync.AutoSyncedComponent;

/**
 * Stable CCA contract {@code sparkdlc:furandoru_round}: whether the Devil's Sister's passive 2 (the clock cut to 90 s,
 * her 60 s glow) already happened this round; it happens once a round, whoever of several sisters triggers it. Synced
 * to everyone; cleared at every round boundary.
 * 稳定 CCA 契约 {@code sparkdlc:furandoru_round}：恶魔之妹的被动 2（倒计时缩短为 90 秒、她发光 60 秒）本局是否已经发生；每局只
 * 发生一次，不论由哪一名恶魔之妹触发。同步给所有人；每个回合边界清空。
 */
public final class FurandoruWorldComponent implements AutoSyncedComponent {
    public static final ComponentKey<FurandoruWorldComponent> KEY = ComponentRegistry.getOrCreate(
            FurandoruRules.ROLE_ID.withSuffixedPath("_round"), FurandoruWorldComponent.class);
    static final String LAST_STAND = "LastStand";

    private final World world;
    private boolean lastStand;

    public FurandoruWorldComponent(World world) {
        this.world = world;
    }

    public boolean lastStand() {
        return lastStand;
    }

    /** Server only: marks passive 2 as done; false when it already was. / 仅服务端：把被动 2 标记为已发生；已发生过时返回 false。 */
    public boolean startLastStand() {
        if (lastStand) {
            return false;
        }
        set(true);
        return true;
    }

    /** Server only: a fresh round. / 仅服务端：新的一局。 */
    public void clear() {
        set(false);
    }

    private void set(boolean value) {
        if (value != lastStand) {
            lastStand = value;
            if (!world.isClient()) {
                KEY.sync(world);
            }
        }
    }

    @Override
    public void readFromNbt(@NotNull NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
        lastStand = tag.getBoolean(LAST_STAND);
    }

    @Override
    public void writeToNbt(@NotNull NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
        if (lastStand) {
            tag.putBoolean(LAST_STAND, true);
        }
    }
}
