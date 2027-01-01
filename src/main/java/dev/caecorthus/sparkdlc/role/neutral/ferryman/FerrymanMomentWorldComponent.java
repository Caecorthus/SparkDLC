package dev.caecorthus.sparkdlc.role.neutral.ferryman;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.doctor4t.wathe.api.Role;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.world.World;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.ladysnake.cca.api.v3.component.Component;
import org.ladysnake.cca.api.v3.component.ComponentKey;
import org.ladysnake.cca.api.v3.component.ComponentRegistry;

import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;

/**
 * The Soul Moment's round-scoped state ({@code sparkdlc:ferryman_moment}): whether it is running, its owner and the
 * Lost Souls it revived. Server only, never synced and transient; the clients learn who the souls are from their synced
 * roles and the soul-fire particles the server spawns around them. Cleared at every round boundary and server stop.
 * 亡魂时刻的本局状态（{@code sparkdlc:ferryman_moment}）：是否进行中、拥有者与它复活的迷失灵魂。仅服务端、从不同步且为
 * 瞬时状态；客户端通过已同步的职业以及服务端在灵魂周身生成的灵魂火粒子得知谁是迷失的灵魂。每个回合边界与服务器停止时清空。
 */
public final class FerrymanMomentWorldComponent implements Component {
    public static final ComponentKey<FerrymanMomentWorldComponent> KEY = ComponentRegistry.getOrCreate(
            SparkDLC.id("ferryman_moment"),
            FerrymanMomentWorldComponent.class
    );

    private boolean active;
    private @Nullable UUID owner;
    private final Set<UUID> souls = new LinkedHashSet<>();
    /**
     * Every soul the moment raised, kept when the tick prunes a fallen one from {@link #souls}: the win names the whole
     * roster, fallen souls included (owner 2026-12-05). Transient like the rest, so no saved data changes.
     * 时刻复活过的每一名灵魂；tick 把倒下的灵魂从 {@link #souls} 中剔除时仍保留：胜利按整份名册计，阵亡的也算
     * （所有者 2026-12-05）。与其余状态一样为瞬时状态，不改变任何存档数据。
     */
    private final Set<UUID> raised = new LinkedHashSet<>();
    /**
     * True once at least one soul was verified alive in Wathe when the moment started; a moment without one is a
     * revival failure and ends without killing the Charon.
     * 时刻开始时至少有一名灵魂被 Wathe 确认存活后为 true；没有任何灵魂的时刻属于复活失败，结束时不处死摆渡人。
     */
    private boolean soulsEverAlive;

    public FerrymanMomentWorldComponent(World world) {
    }

    public boolean soulsEverAlive() {
        return soulsEverAlive;
    }

    public static FerrymanMomentWorldComponent get(World world) {
        return KEY.get(world);
    }

    public boolean isActive() {
        return active;
    }

    public @Nullable UUID owner() {
        return owner;
    }

    public Set<UUID> souls() {
        return Set.copyOf(souls);
    }

    /** Every soul the moment raised, standing or fallen. / 时刻复活过的全部灵魂，无论站立或倒下。 */
    public Set<UUID> raisedSouls() {
        return Set.copyOf(raised);
    }

    public int soulCount() {
        return souls.size();
    }

    public boolean owns(UUID player) {
        return active && player.equals(owner);
    }

    public boolean isSoul(UUID player) {
        return active && souls.contains(player);
    }

    /** A role change can leave a former teammate on the roster. / 玩家换职业后仍可能留在亡魂时刻的名册上。 */
    public boolean isCurrentMember(UUID player, @Nullable Role role) {
        return (owns(player) && FerrymanRules.isFerryman(role))
                || (isSoul(player) && FerrymanRules.isLostSoul(role));
    }

    /**
     * {@code revived} holds only souls Wathe already reports alive (the revival verifies each one before it is added).
     * {@code revived} 只包含 Wathe 已报告存活的灵魂（复活流程在加入前逐一确认）。
     */
    public void start(UUID ownerId, Set<UUID> revived) {
        active = true;
        owner = ownerId;
        souls.clear();
        souls.addAll(revived);
        raised.clear();
        raised.addAll(revived);
        soulsEverAlive = !souls.isEmpty();
    }

    public void removeSoul(UUID soul) {
        souls.remove(soul);
    }

    public void clear() {
        active = false;
        owner = null;
        souls.clear();
        raised.clear();
        soulsEverAlive = false;
    }

    @Override
    public void writeToNbt(@NotNull NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
        // Transient by design: the round resets the moment with it. / 刻意保持瞬时：换局时时刻随之重置。
    }

    @Override
    public void readFromNbt(@NotNull NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
        clear();
    }
}
