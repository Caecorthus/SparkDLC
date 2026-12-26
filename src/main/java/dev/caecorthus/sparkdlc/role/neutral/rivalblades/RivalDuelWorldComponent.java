/*
 * Derived from StarRailExpress RivalBladesSyncS2CPacket and RivalBladesRoleData at commit
 * 018097da624ab5f1e1f5511d259eb7cdb501aacd (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.role.neutral.rivalblades;

import dev.caecorthus.sparkdlc.SparkDLC;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;
import org.ladysnake.cca.api.v3.component.ComponentKey;
import org.ladysnake.cca.api.v3.component.ComponentRegistry;
import org.ladysnake.cca.api.v3.component.sync.AutoSyncedComponent;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;

import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Stable contract {@code sparkdlc:rival_duel}: the single source of every Rival Blades duel pair on both sides. The
 * whole table is AutoSynced to every client (outline colour, cloak, see-all and poses read it), replacing
 * StarRailExpress's {@code rival_blades_sync} packet. The server writes it ({@link RivalDuelService}); clients only read.
 * It is round state: cleared at round start and end and never saved (an empty NBT), so a restart forgets it with the
 * round.
 *
 * <p>Every static helper takes a player and answers from this world's table on whichever side it runs, so shared code
 * (item rules, policies, client renderers) asks the same question on both sides. Helpers read duel state only, never the
 * role: the longblade's powers key on them (items are never bound to a role).</p>
 *
 * 稳定契约 {@code sparkdlc:rival_duel}：双端所有对立双刃决斗配对的唯一来源。整张表自动同步给每个客户端（轮廓颜色、披风、全场
 * 透视与姿态都读取它），取代 StarRailExpress 的 {@code rival_blades_sync} 数据包。服务端写入（{@link RivalDuelService}）；
 * 客户端只读。它是对局状态：开局与结束时清空、从不保存（NBT 为空），因此重启会随对局一起忘掉它。
 *
 * <p>每个静态辅助方法都接收一名玩家，并在其所在端按本世界的表作答，因此共享代码（物品规则、策略、客户端渲染）在两端问的是同一个
 * 问题。辅助方法只读决斗状态，从不读职业：长刀的能力以它们为准（物品永远不绑定角色）。</p>
 */
public final class RivalDuelWorldComponent implements AutoSyncedComponent, ServerTickingComponent {
    public static final ComponentKey<RivalDuelWorldComponent> KEY = ComponentRegistry.getOrCreate(
            SparkDLC.id("rival_duel"), RivalDuelWorldComponent.class);

    /**
     * Where a duellist is in the duel. The ordinal is on the wire (StarRailExpress's order).
     * 决斗者所处的决斗阶段。序号会上线路（沿用 StarRailExpress 的顺序）。
     */
    public enum Phase {
        /** Fighting the rival. / 正与宿敌决斗。 */
        DUELING,
        /** Won, the faction not chosen yet. / 已胜出，尚未选择阵营。 */
        WON_PENDING,
        /** Won and chose. / 已胜出并已选择。 */
        WON_DECIDED;

        static Phase byOrdinal(int ordinal) {
            Phase[] values = values();
            return ordinal >= 0 && ordinal < values.length ? values[ordinal] : DUELING;
        }
    }

    /**
     * The winner's final side. The ordinal is on the wire ({@code rival_blades_choose_faction}: 1 civilian, 2 killer,
     * 3 neutral, 4 witches, 5 Team Jiahao). Append only. / 胜者的阵营序号用于网络同步，只能在末尾追加。
     */
    public enum Choice {
        NONE,
        CIVILIAN,
        KILLER,
        NEUTRAL,
        WITCH,
        JIAHAO;

        private final String keySuffix = name().toLowerCase(java.util.Locale.ROOT);

        public String keySuffix() {
            return keySuffix;
        }

        public static Choice byOrdinal(int ordinal) {
            Choice[] values = values();
            return ordinal >= 0 && ordinal < values.length ? values[ordinal] : NONE;
        }
    }

    /**
     * One duellist's public row. {@code rival} is null for a lone Rival Blades that never had a partner; {@code side} is
     * {@link RivalBladesRules#SIDE_CRIMSON} or {@link RivalBladesRules#SIDE_AZURE}; {@code cloak} draws the battle cloak.
     * 一名决斗者的公开行。从未有过搭档的落单对立双刃的 {@code rival} 为 null；{@code side} 为红刃或蓝刃；{@code cloak} 决定是否
     * 绘制战袍披风。
     */
    public record Duellist(UUID id, @Nullable UUID rival, int side, Phase phase, Choice chosen, boolean cloak) {
        public Duellist {
            phase = phase == null ? Phase.DUELING : phase;
            chosen = chosen == null ? Choice.NONE : chosen;
        }

        public boolean dueling() {
            return phase == Phase.DUELING;
        }

        public Duellist withPhase(Phase next) {
            return new Duellist(id, rival, side, next, chosen, cloak);
        }

        public Duellist withChoice(Choice next) {
            return new Duellist(id, rival, side, phase, next, cloak);
        }

        public Duellist withCloak(boolean next) {
            return new Duellist(id, rival, side, phase, chosen, next);
        }
    }

    private final World world;
    private final Map<UUID, Duellist> table = new LinkedHashMap<>();
    // Server only, by projectile UUID until round end: even the crow pass after discard needs the original pair.
    // 仅服务端，按投射物 UUID 保留到本局结束：移除手雷后的化鸦判定仍需投掷时的配对。
    private final Map<UUID, Duellist> grenadeDuels = new HashMap<>();

    public RivalDuelWorldComponent(World world) {
        this.world = world;
    }

    // ---- Static both-side helpers / 双端静态辅助方法 ----

    /** The player's row in its world's table, or null. / 玩家在其世界表中的行，没有则为 null。 */
    public static @Nullable Duellist entry(@Nullable PlayerEntity player) {
        return player == null ? null : KEY.get(player.getWorld()).get(player.getUuid());
    }

    /** In a running duel (phase DUELING). / 处于进行中的决斗（DUELING 阶段）。 */
    public static boolean isDueling(@Nullable PlayerEntity player) {
        Duellist row = entry(player);
        return row != null && row.dueling();
    }

    /**
     * The two are each other's rival and both are still DUELING (either order).
     * 两人互为宿敌且都仍在决斗中（顺序不限）。
     */
    public static boolean isDuelPair(@Nullable PlayerEntity a, @Nullable PlayerEntity b) {
        if (a == null || b == null || a == b) {
            return false;
        }
        RivalDuelWorldComponent duel = KEY.get(a.getWorld());
        Duellist first = duel.get(a.getUuid());
        Duellist second = duel.get(b.getUuid());
        return first != null && second != null && first.dueling() && second.dueling()
                && b.getUuid().equals(first.rival()) && a.getUuid().equals(second.rival());
    }

    /** The player's rival (any phase), or null. / 玩家的宿敌（任何阶段），没有则为 null。 */
    public static @Nullable UUID rivalOf(@Nullable PlayerEntity player) {
        Duellist row = entry(player);
        return row == null ? null : row.rival();
    }

    /** {@link RivalBladesRules#SIDE_CRIMSON}, {@link RivalBladesRules#SIDE_AZURE}, or {@link RivalBladesRules#NO_SIDE}. */
    public static int side(@Nullable PlayerEntity player) {
        Duellist row = entry(player);
        return row == null ? RivalBladesRules.NO_SIDE : row.side();
    }

    /** The player's phase, or null when it is no duellist. / 玩家的阶段；不是决斗者时为 null。 */
    public static @Nullable Phase phase(@Nullable PlayerEntity player) {
        Duellist row = entry(player);
        return row == null ? null : row.phase();
    }

    /**
     * Whether the player has the winner's see-all (全场透视): a pending winner, or a winner who chose the neutral side.
     * The civilian choice has none (owner decision 5); the killer choice uses the killer's own instinct instead.
     * 玩家是否拥有胜者的全场透视：待选择的胜者，或选择了中立阵营的胜者。选择平民没有（所有者决定 5）；选择杀手则改用杀手自己的
     * 直觉。
     */
    public static boolean seesAll(@Nullable PlayerEntity player) {
        Duellist row = entry(player);
        return row != null && (row.phase() == Phase.WON_PENDING
                || row.phase() == Phase.WON_DECIDED && row.chosen() == Choice.NEUTRAL);
    }

    // ---- Instance reads / 实例读取 ----

    public @Nullable Duellist get(@Nullable UUID player) {
        return player == null ? null : table.get(player);
    }

    /** Every row in pairing order (unmodifiable view). / 按配对顺序排列的全部行（不可修改视图）。 */
    public Collection<Duellist> duellists() {
        return Collections.unmodifiableCollection(table.values());
    }

    public boolean isEmpty() {
        return table.isEmpty();
    }

    /** Server: a grenade keeps the pair it was thrown in, even after victory. / 服务端：手雷在胜出后仍沿用投掷时的配对。 */
    public static @Nullable Duellist grenadeDuel(Entity grenade) {
        return KEY.get(grenade.getWorld()).grenadeDuels.get(grenade.getUuid());
    }

    // ---- Server writes / 服务端写入 ----

    void recordGrenade(UUID grenade, @Nullable UUID thrower) {
        Duellist row = get(thrower);
        if (row != null && row.dueling()) {
            grenadeDuels.putIfAbsent(grenade, row);
        }
    }

    /** Server only: adds or replaces a row; the caller syncs. / 仅服务端：添加或替换一行；由调用方同步。 */
    public void put(Duellist row) {
        table.put(row.id(), row);
    }

    /** Server only: removes a row; the caller syncs. / 仅服务端：移除一行；由调用方同步。 */
    public void remove(UUID player) {
        table.remove(player);
    }

    /** Server only: empties the table and syncs a change. / 仅服务端：清空表格，有变化时同步。 */
    public void clear() {
        grenadeDuels.clear();
        if (!table.isEmpty()) {
            table.clear();
            sync();
        }
    }

    public void sync() {
        if (!world.isClient) {
            KEY.sync(world);
        }
    }

    @Override
    public void serverTick() {
        // Also while a mid-round Rival Blades waits for a rival. / 局中产生的对立双刃等待宿敌时也运行。
        if ((!table.isEmpty() || RivalDuelService.hasWaiting()) && world instanceof ServerWorld serverWorld) {
            RivalDuelService.tick(serverWorld, this);
        }
    }

    // ---- Wire: count, then per row id, has-rival, rival, side, phase, choice, cloak / 线路格式 ----

    @Override
    public void writeSyncPacket(RegistryByteBuf buf, ServerPlayerEntity recipient) {
        buf.writeVarInt(table.size());
        for (Duellist row : table.values()) {
            buf.writeUuid(row.id());
            buf.writeBoolean(row.rival() != null);
            if (row.rival() != null) {
                buf.writeUuid(row.rival());
            }
            buf.writeVarInt(row.side());
            buf.writeVarInt(row.phase().ordinal());
            buf.writeVarInt(row.chosen().ordinal());
            buf.writeBoolean(row.cloak());
        }
    }

    @Override
    public void applySyncPacket(RegistryByteBuf buf) {
        table.clear();
        int count = buf.readVarInt();
        for (int i = 0; i < count; i++) {
            UUID id = buf.readUuid();
            UUID rival = buf.readBoolean() ? buf.readUuid() : null;
            int side = buf.readVarInt();
            Phase phase = Phase.byOrdinal(buf.readVarInt());
            Choice chosen = Choice.byOrdinal(buf.readVarInt());
            boolean cloak = buf.readBoolean();
            table.put(id, new Duellist(id, rival, side, phase, chosen, cloak));
        }
    }

    /** Round state, never saved. / 对局状态，从不保存。 */
    @Override
    public void readFromNbt(NbtCompound tag, RegistryWrapper.WrapperLookup lookup) {
        table.clear();
    }

    @Override
    public void writeToNbt(NbtCompound tag, RegistryWrapper.WrapperLookup lookup) {
    }
}
