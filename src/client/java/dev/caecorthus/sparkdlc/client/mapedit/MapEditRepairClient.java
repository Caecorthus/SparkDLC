package dev.caecorthus.sparkdlc.client.mapedit;

import dev.caecorthus.sparkdlc.mapedit.net.MapEditMaintenanceS2CPacket;
import dev.caecorthus.sparkdlc.mapedit.net.MapEditRepairC2SPacket;
import java.util.Objects;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.MinecraftClient;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import org.jetbrains.annotations.Nullable;

/**
 * Client half of the frozen repair contract: missing-content groups of a placeholder repair copy
 * are addressed only by the server's own ledger coordinates (group index plus original position
 * index), never by client-side positions. This helper owns the request latch and generation,
 * the newest reply, the parsed report, the selected group and the focus target of the last
 * LOCATE answer. The rules that make it honest:
 * <ul>
 * <li>Every request increments a generation; a reply that fails to echo the exact request id and
 * map is dropped wholesale, so a stale or foreign answer can never advance or clear a newer
 * request. The latch clears only on a terminal state; a timeout retires the latch honestly while
 * keeping the last report for a manual refresh — late confirmed replies still land because the
 * id comparison, not the latch, is the guard.</li>
 * <li>QUERY pins the durable base by sending an empty base revision; every mutation reuses the
 * newest base revision the server itself answered with, and goes out only with the user-visible
 * confirmation flag set — there is no unconfirmed mutation path in this client.</li>
 * <li>Positions never travel upstream: the client sends group/index/block id only, so nothing
 * the user typed or clicked in the world can masquerade as a ledger position.</li>
 * </ul>
 * 修复协议冻结契约的客户端一半：缺失内容分组只用服务端台账坐标（组下标与原始位置下标）寻址，
 * 绝不使用客户端坐标。本助手持有请求锁与代次、最新回复、解析后的报告、选中组与最近一次 LOCATE
 * 的焦点目标。诚实性规则：每个请求递增代次，不回显精确请求编号与地图的回复整体丢弃；锁只在
 * 终态放下，超时如实解除锁并保留最近报告供手动刷新——迟到的确认回复仍按编号比对落地。QUERY 用
 * 空基线取最新 pin，修改一律复用服务端最近回答的基线并携带确认标记；坐标绝不上行。
 */
public final class MapEditRepairClient {
    /** The marker the repair copy uses in place of missing content; it is never a legal replacement target. / 占位标记，永不可作为替换目标。 */
    public static final String MARKER_ID = "minecraft:magenta_stained_glass";
    /** The air family IGNORE writes; none of them may pose as a replacement target. / IGNORE 写入的空气族，不得冒充替换目标。 */
    private static final java.util.Set<String> AIR_IDS = java.util.Set.of(
            "minecraft:air", "minecraft:cave_air", "minecraft:void_air", "air", "cave_air", "void_air");
    /** Highlight lifetime of one LOCATE answer; the operation target itself is sticky. / LOCATE 高亮寿命；操作目标本身持久。 */
    public static final long FOCUS_NANOS = 30_000_000_000L;
    private static final long TIMEOUT_NANOS = 120_000_000_000L;

    private static @Nullable Identifier map, requestMap;
    private static @Nullable NbtCompound report, lastReply;
    private static String baseRevision = "";
    private static long sequence, requestId, at;
    private static int pendingAction = -1;
    private static boolean timedOut;
    private static int selectedGroup = -1;
    private static int focusedGroup = -1, focusedIndex = -1;
    private static @Nullable BlockPos focusedPos;
    private static String focusWorld = "";
    private static @Nullable BlockPos focusPos;
    private static long focusUntil;
    // The sticky focus predates a finished mutation: the position it names may already be resolved,
    // and the panel must say so instead of silently reusing it. / 持久焦点早于一次已完成的修改：
    // 它点名的位置可能已被解决，面板必须明说而不是静默复用。
    private static boolean mutationSinceFocus;

    /** One report group, parsed once so the panel never re-reads raw NBT per frame. / 解析一次的分组。 */
    public record Group(int index, String key, String kind, String id, long total, long remaining,
                        java.util.List<String> samples, int firstIndex) {
        /** The original ledger index the n-th sample names, when the server ships explicit indexes; -1 when unknown. / 第n个样例的原始下标。 */
        public int sampleIndex(java.util.List<Integer> sampleIndexes, int ordinal) {
            return ordinal >= 0 && ordinal < sampleIndexes.size() ? sampleIndexes.get(ordinal) : -1;
        }
    }

    private MapEditRepairClient() { }

    private static boolean canSend() {
        MinecraftClient client = MinecraftClient.getInstance();
        return client != null && client.getNetworkHandler() != null;
    }

    /**
     * A legal replacement target id: parseable, bounded, never the placeholder marker itself and never
     * any air block. Air is what IGNORE writes, and a replacement that quietly deletes the block would
     * bypass the ignore confirmation's loss-of-function warning — the server refuses it as
     * {@code invalid_target} and so does this gate. / 合法替换目标：可解析、长度受限、绝不等于占位标记
     * 或任何空气类方块。空气是 IGNORE 的写入物；悄悄删方块的"替换"会绕过忽略确认的失功能警告。
     */
    public static boolean validTargetId(String text) {
        if (text == null) return false;
        String trimmed = text.trim().toLowerCase(java.util.Locale.ROOT);
        if (trimmed.isEmpty() || trimmed.length() > 256) return false;
        if (trimmed.equals(MARKER_ID)) return false;
        if (AIR_IDS.contains(trimmed)) return false;
        return Identifier.tryParse(trimmed) != null;
    }

    /** The exact target id string that goes on the wire, or null for invalid input. / 上线路径的目标ID。 */
    public static @Nullable String targetId(String text) {
        return validTargetId(text) ? text.trim() : null;
    }

    /** Parses one {@code "x,y,z"} report sample; null for anything malformed. / 解析样例坐标。 */
    public static @Nullable BlockPos parseSamplePos(String sample) {
        if (sample == null) return null;
        String[] parts = sample.split(",");
        if (parts.length != 3) return null;
        try {
            return new BlockPos(Integer.parseInt(parts[0].trim()), Integer.parseInt(parts[1].trim()), Integer.parseInt(parts[2].trim()));
        } catch (NumberFormatException invalid) {
            return null;
        }
    }

    private static void selectGroupFromReport() {
        if (report == null) { selectedGroup = -1; return; }
        if (group(selectedGroup) != null) return;
        NbtList groups = report.getList("groups", NbtElement.COMPOUND_TYPE);
        selectedGroup = groups.isEmpty() ? -1 : groups.getCompound(0).getInt("index");
    }

    /**
     * The groups of the latest report in wire order, parsed freshly each call because reports are
     * small (bounded by the ledger's group count) and replaced wholesale.
     * 最新报告的分组，按线路顺序解析；报告有界且整体替换。
     */
    public static java.util.List<Group> groups() {
        if (report == null) return java.util.List.of();
        NbtList raw = report.getList("groups", NbtElement.COMPOUND_TYPE);
        var groups = new java.util.ArrayList<Group>(raw.size());
        for (int i = 0; i < raw.size(); i++) {
            NbtCompound entry = raw.getCompound(i);
            var samples = new java.util.ArrayList<String>();
            for (NbtElement sample : entry.getList("samples", NbtElement.STRING_TYPE)) samples.add(sample.asString());
            groups.add(new Group(entry.getInt("index"), entry.getString("key"), entry.getString("kind"),
                    entry.getString("id"), entry.getLong("total"), entry.getLong("remaining"),
                    java.util.List.copyOf(samples), entry.contains("firstIndex") ? entry.getInt("firstIndex") : -1));
        }
        return java.util.List.copyOf(groups);
    }

    /** The original ledger indexes of the group's samples, when the server ships them; empty otherwise. / 样例对应的原始下标列表。 */
    public static java.util.List<Integer> sampleIndexes(int group) {
        if (report == null) return java.util.List.of();
        NbtList raw = report.getList("groups", NbtElement.COMPOUND_TYPE);
        for (int i = 0; i < raw.size(); i++) {
            NbtCompound entry = raw.getCompound(i);
            if (entry.getInt("index") != group) continue;
            if (!entry.contains("sampleIndexes", NbtElement.INT_ARRAY_TYPE)) return java.util.List.of();
            int[] indexes = entry.getIntArray("sampleIndexes");
            var out = new java.util.ArrayList<Integer>(indexes.length);
            for (int index : indexes) out.add(index);
            return java.util.List.copyOf(out);
        }
        return java.util.List.of();
    }

    public static @Nullable Group group(int index) {
        for (Group group : groups()) if (group.index() == index) return group;
        return null;
    }

    // ------------------------------------------------------------- requests

    /**
     * Sends one repair request against the current session map. QUERY pins with an empty base
     * revision; everything else reuses the newest base revision the server answered with. The
     * mutation gate is the whole honesty contract in one place: no base revision, no request —
     * the user must query first. / 针对当前会话地图发出一个修复请求。
     */
    public static boolean send(int action, int group, int index, String blockId, boolean confirmed) {
        Identifier session = MapEditClientState.sessionMap();
        if (session == null || !canSend()) return false;
        // One latch covers every action: a query sent while a mutation runs would overwrite the
        // request id the mutation's progress replies echo, silently orphaning them. The working
        // updates carry the report themselves, so nothing is lost by serializing. /
        // 同一把锁覆盖所有动作：修改进行中再发查询会覆盖其进度回复回显的请求编号，使其成为孤儿；
        // working 更新自带报告，串行化毫无损失。
        if (pendingAction >= 0) return false;
        boolean query = action == MapEditRepairC2SPacket.QUERY;
        String base = query ? "" : baseRevision;
        if (!query && base.isEmpty()) return false;
        if (!query && blockId == null) return false;
        requestId = ++sequence;
        if (requestId < 1) requestId = sequence = 1;
        at = System.nanoTime();
        pendingAction = action;
        timedOut = false;
        requestMap = session;
        ClientPlayNetworking.send(new MapEditRepairC2SPacket(session, base, action, group, index,
                query || action == MapEditRepairC2SPacket.LOCATE ? "" : blockId,
                query || action == MapEditRepairC2SPacket.LOCATE ? false : confirmed, requestId));
        return true;
    }

    public static boolean sendQuery() {
        return send(MapEditRepairC2SPacket.QUERY, -1, -1, "", false);
    }

    public static boolean sendLocate(int group, int index) {
        return send(MapEditRepairC2SPacket.LOCATE, group, index, "", false);
    }

    public static boolean sendReplaceOne(int group, int index, String blockId) {
        return send(MapEditRepairC2SPacket.REPLACE_ONE, group, index, blockId, true);
    }

    public static boolean sendReplaceAll(int group, String blockId) {
        return send(MapEditRepairC2SPacket.REPLACE_ALL, group, -1, blockId, true);
    }

    public static boolean sendIgnoreOne(int group, int index) {
        return send(MapEditRepairC2SPacket.IGNORE_ONE, group, index, "minecraft:air", true);
    }

    public static boolean sendIgnoreAll(int group) {
        return send(MapEditRepairC2SPacket.IGNORE_ALL, group, -1, "minecraft:air", true);
    }

    // ------------------------------------------------------------- replies

    /**
     * Consumes one maintenance reply carrying {@code operation=repair}. Replies that fail to echo
     * the exact live request id or the map the request named are dropped untouched — the report,
     * the latch and the focus all stay as they are. / 消费 operation=repair 的维护回复。
     */
    public static boolean accept(MapEditMaintenanceS2CPacket packet) {
        NbtCompound info = packet.info();
        if (info.getLong("requestId") != requestId || !Objects.equals(packet.mapId(), requestMap)) return false;
        String state = info.getString("state");
        boolean terminal = "done".equals(state) || "failed".equals(state);
        if (terminal) {
            // A mutation that reached its end — succeeded or failed — invalidates what the sticky
            // focus claims, because the position it names may be among the changed ones. /
            // 到达终态的修改——无论成败——都使持久焦点的声明失效：它点名的位置可能就在被改动之列。
            if ("done".equals(state) && pendingAction != MapEditRepairC2SPacket.QUERY
                    && pendingAction != MapEditRepairC2SPacket.LOCATE && pendingAction >= 0) mutationSinceFocus = true;
            pendingAction = -1;
        }
        timedOut = false;
        lastReply = info.copy();
        String base = info.getString("baseRevision");
        if (!base.isEmpty()) baseRevision = base;
        if (info.contains("repair", NbtElement.COMPOUND_TYPE)) {
            report = info.getCompound("repair").copy();
            map = packet.mapId();
            selectGroupFromReport();
        }
        if (info.contains("focus", NbtElement.COMPOUND_TYPE)) {
            NbtCompound focus = info.getCompound("focus");
            focusedGroup = focus.getInt("group");
            focusedIndex = focus.getInt("index");
            focusedPos = new BlockPos(focus.getInt("x"), focus.getInt("y"), focus.getInt("z"));
            focusWorld = focus.getString("world");
            focusPos = focusedPos;
            focusUntil = System.nanoTime() + FOCUS_NANOS;
            mutationSinceFocus = false;
            if (focusedGroup >= 0) selectedGroup = focusedGroup;
        }
        return true;
    }

    /**
     * Retires a stale request latch honestly: the report and focus stay exactly as the server last
     * described them and the timeout becomes visible, so the user refreshes instead of trusting a
     * spinner. Returns true when something changed. / 如实解除陈旧请求锁。 */
    public static boolean tick(long now) {
        if (pendingAction < 0 || now - at <= TIMEOUT_NANOS) return false;
        pendingAction = -1;
        timedOut = true;
        return true;
    }

    /** Drops everything on session end, a map switch or the tools closing: no busy state, report or focus survives. / 会话结束时全部丢弃。 */
    public static void clear() {
        map = requestMap = null;
        report = lastReply = null;
        baseRevision = "";
        requestId = at = 0;
        pendingAction = -1;
        timedOut = false;
        selectedGroup = focusedGroup = focusedIndex = -1;
        focusedPos = focusPos = null;
        focusWorld = "";
        focusUntil = 0;
        mutationSinceFocus = false;
    }

    // ------------------------------------------------------------- facts for the panel

    public static boolean busy() { return pendingAction >= 0; }
    /** True after a latch timed out: the last reply stays visible and a refresh is the honest next step. / 锁超时后为真。 */
    public static boolean timedOut() { return timedOut; }
    public static @Nullable Identifier map() { return map; }
    /** The newest repair compound, defensive-copied so callers never alias live state. / 最新修复报告。 */
    public static @Nullable NbtCompound report() { return report == null ? null : report.copy(); }
    /** The newest full reply compound (state, message, changed/skipped/total), defensive-copied. / 最新完整回复。 */
    public static @Nullable NbtCompound lastReply() { return lastReply == null ? null : lastReply.copy(); }
    /** The stable error code of the newest reply ({@code unauthorized|stale|busy|confirmation|invalid_target|out_of_range|load_failed|canceled|no_safe_position|not_repair|no_session}); empty when the reply carried none. / 最新回复的稳定错误代码。 */
    public static String error() { return lastReply == null ? "" : lastReply.getString("error"); }
    /** True when the server flags the durable base as moved on: live replacements need a save, then a re-query. / 服务端要求保存后复检。 */
    public static boolean saveRequired() { return lastReply != null && lastReply.getBoolean("saveRequired"); }
    public static String baseRevision() { return baseRevision; }
    public static int selectedGroup() { return selectedGroup; }
    public static void selectGroup(int group) { selectedGroup = group; }
    public static int focusedGroup() { return focusedGroup; }
    /** The original ledger index of the last LOCATE answer; -1 before the first one. / 最近 LOCATE 的原始下标。 */
    public static int focusedIndex() { return focusedIndex; }
    /** Sticky operation target of the last LOCATE answer; survives the highlight's expiry. / 持久操作目标。 */
    public static @Nullable BlockPos focusedPos() { return focusedPos; }
    public static String focusWorld() { return focusWorld; }
    /** True once a mutation finished after the sticky focus was taken: the focused position may already be resolved. / 焦点之后有修改完成时为真。 */
    public static boolean mutationSinceFocus() { return mutationSinceFocus && focusedPos != null; }

    /** The highlight target while its thirty seconds run; null afterwards. The sticky {@link #focusedPos()} outlives it. / 高亮目标。 */
    public static @Nullable BlockPos focus() {
        return focusPos != null && System.nanoTime() < focusUntil ? focusPos : null;
    }
}
