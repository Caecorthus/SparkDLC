package dev.caecorthus.sparkdlc.role.neutral.dualfaced;

import dev.caecorthus.sparkdlc.moodtask.ExtraMoodTasks;
import dev.caecorthus.sparkdlc.SparkDLC;
import dev.doctor4t.wathe.cca.PlayerMoodComponent;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.server.network.ServerPlayerEntity;
import org.jetbrains.annotations.Nullable;
import org.ladysnake.cca.api.v3.component.ComponentKey;
import org.ladysnake.cca.api.v3.component.ComponentRegistry;
import org.ladysnake.cca.api.v3.component.sync.AutoSyncedComponent;

import java.util.UUID;

/** Private to the holder, including the partner and the current revenge outline.
 * 仅持有者接收此组件，包括搭档与当前复仇透视目标。 */
public final class DualFacedPair implements AutoSyncedComponent {
    public static final ComponentKey<DualFacedPair> KEY = ComponentRegistry.getOrCreate(
            SparkDLC.id("dual_faced_pair"), DualFacedPair.class);
    private final PlayerEntity owner;
    public static final int REVEAL_COOLDOWN = 600;
    private UUID partner;
    private boolean dealt;
    private int completedTypes;
    private boolean partnerReady;
    private boolean proposed;
    private UUID revealed;
    private long revealEnd;
    private long revealReady;
    private long oathGunReady;
    private long oathBladeReady;

    public DualFacedPair(PlayerEntity owner) {
        this.owner = owner;
    }

    public static @Nullable UUID partner(ServerPlayerEntity player) {
        return KEY.get(player).partner;
    }

    public @Nullable UUID partner() { return partner; }
    public int completed() { return Integer.bitCount(completedTypes); }
    public boolean partnerReady() { return partnerReady; }
    public boolean proposed() { return proposed; }
    public long revealReady() { return revealReady; }
    public boolean reveals(UUID target, long now) { return now < revealEnd && target.equals(revealed); }

    void reset(@Nullable UUID partner) {
        if (this.partner == null && partner == null && !dealt && completedTypes == 0
                && !partnerReady && !proposed && revealed == null && revealReady == 0L
                && oathGunReady == 0L && oathBladeReady == 0L) return;
        this.partner = partner;
        dealt = false;
        completedTypes = 0;
        partnerReady = false;
        proposed = false;
        revealed = null;
        revealReady = 0L;
        revealEnd = 0L;
        oathGunReady = oathBladeReady = 0L;
        KEY.sync(owner);
    }

    boolean beginFirstDeal() {
        if (dealt) return false;
        dealt = true;
        return true;
    }

    boolean recordCompletion(PlayerMoodComponent.Task type) {
        // The deal is Wathe's own four tasks; an appended StarRailExpress task never counts towards it.
        // 发牌只含 Wathe 自己的四种任务；追加的残月任务从不计入。
        if (ExtraMoodTasks.isExtra(type)) return false;
        int bit = 1 << type.ordinal();
        if (!dealt || (completedTypes & bit) != 0) return false;
        completedTypes |= bit;
        KEY.sync(owner);
        return completed() == ExtraMoodTasks.builtIns().length;
    }

    void markPartnerReady() {
        if (!partnerReady) {
            partnerReady = true;
            KEY.sync(owner);
        }
    }

    void propose() {
        proposed = true;
        KEY.sync(owner);
    }

    void reveal(UUID target, long now) {
        revealed = target;
        revealEnd = now + 200;
        setRevealReady(now + REVEAL_COOLDOWN);
    }

    public void setRevealReady(long ready) {
        revealReady = ready;
        KEY.sync(owner);
    }

    long oathReady(boolean knife) {
        return knife ? oathBladeReady : oathGunReady;
    }

    void setOathReady(boolean knife, long ready) {
        if (oathReady(knife) == ready) return;
        if (knife) oathBladeReady = ready;
        else oathGunReady = ready;
        KEY.sync(owner);
    }

    @Override
    public boolean shouldSyncWith(ServerPlayerEntity recipient) {
        return owner == recipient;
    }

    @Override
    public void writeToNbt(NbtCompound tag, RegistryWrapper.WrapperLookup lookup) {
        if (partner != null) tag.putUuid("partner", partner);
        if (dealt) tag.putBoolean("dealt", true);
        if (completedTypes != 0) tag.putInt("completedTypes", completedTypes);
        if (partnerReady) tag.putBoolean("partnerReady", true);
        if (proposed) tag.putBoolean("proposed", true);
        if (revealed != null) tag.putUuid("revealed", revealed);
        if (revealEnd != 0L) tag.putLong("revealEnd", revealEnd);
        if (revealReady != 0L) tag.putLong("revealReady", revealReady);
        if (oathGunReady != 0L) tag.putLong("oathGunReady", oathGunReady);
        if (oathBladeReady != 0L) tag.putLong("oathBladeReady", oathBladeReady);
    }

    @Override
    public void readFromNbt(NbtCompound tag, RegistryWrapper.WrapperLookup lookup) {
        partner = tag.containsUuid("partner") ? tag.getUuid("partner") : null;
        dealt = tag.getBoolean("dealt");
        completedTypes = tag.getInt("completedTypes") & ((1 << ExtraMoodTasks.builtIns().length) - 1);
        partnerReady = tag.getBoolean("partnerReady");
        proposed = tag.getBoolean("proposed");
        revealed = tag.containsUuid("revealed") ? tag.getUuid("revealed") : null;
        revealEnd = tag.getLong("revealEnd");
        revealReady = tag.getLong("revealReady");
        oathGunReady = tag.getLong("oathGunReady");
        oathBladeReady = tag.getLong("oathBladeReady");
    }
}
