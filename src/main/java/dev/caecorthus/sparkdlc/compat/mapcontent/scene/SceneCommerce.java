/*
 * Behavioral adaptation of the historical SRE commerce devices — the sewer ticket office
 * (starrailexpress:ticket_office), its ticket gates (starrailexpress:ticket_gate), the zipline
 * anchors (trainmurdermystery:zipline) and the lottery machines (noellesroles:lottery_machine) —
 * onto whatever blocks the converted sparkmaps actually carry in their place. On a restored
 * world they stand under their original ids with their live block entities; on a legacy
 * conversion they are cut_copper, dark_oak_door, chain and copper halves and their entities
 * were dropped. Either way every device here is re-created per world copy and per round from
 * the scene markers' preserved data — originalEntity the original block entity verbatim — so
 * the archived template data, including fields this adaptation never reads, survives untouched,
 * and nothing of a source world's playthrough (no purchase counters, no machine cooldowns, no
 * spent tickets) ever leaks into a new round: each instance is one round of one copy.
 *
 * 历史 SRE 交易类场景设备——下水道售票处（starrailexpress:ticket_office）、票闸
 * （starrailexpress:ticket_gate）、滑索锚点（trainmurdermystery:zipline）与抽奖机
 * （noellesroles:lottery_machine）——在转换后 sparkmap 中的普通替代方块上的行为适配。转换把这些
 * 方块降级为 cut_copper、dark_oak_door、chain 与铜块半身并丢弃其方块实体，因此这里的每台设备都
 * 按世界副本、按局从场景标记保存的数据重建：state 是原始方块状态，originalEntity 是逐字保留的原始
 * 方块实体。标记数据从不写回，归档的模板数据——包括本适配层从不读取的字段——原样保留；源世界
 * 游玩进度（购买计数、机器冷却、耗尽的票据）也绝不漏入新的一局：每个实例就是一个副本的一局。
 */

package dev.caecorthus.sparkdlc.compat.mapcontent.scene;

import dev.caecorthus.sparkdlc.block.vending.VendingCurrency;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import org.jetbrains.annotations.Nullable;

/**
 * One round's live commerce devices, indexed by their absolute positions inside the copy's
 * reset area. The wiring calls {@link #use} for main-hand block uses against a marked position
 * and {@link #tick} once per world tick with the round's living non-spectator players;
 * {@link #close} runs when the round or the copy ends. This class deliberately knows nothing of
 * climate or signal markers; those belong to their own scene classes and are skipped here.
 * <p>
 * 一个副本一局的活体交易类设备，按副本重置区内的绝对坐标索引。接线层对标记位置的主手方块右击调用
 * {@link #use}，每世界 tick 以局内存活非旁观玩家调用 {@link #tick}；局或副本结束时运行 {@link #close}。
 * 本类刻意不识别气候与信号标记；那些属于各自的场景类，在此跳过。
 */
public final class SceneCommerce {
    private final ServerWorld world;
    private final NbtCompound settings;
    private final Map<BlockPos, DeviceUse> devices = new HashMap<>();
    private final List<SceneTicketGate> gates = new ArrayList<>();
    private final SceneZiplines ziplines;

    @FunctionalInterface
    private interface DeviceUse {
        boolean use(ServerPlayerEntity player);
    }

    public SceneCommerce(ServerWorld world, NbtCompound settings, Map<BlockPos, NbtCompound> markers) {
        this.world = world;
        this.settings = settings.copy();
        this.ziplines = new SceneZiplines(world);
        // Two-pass parsing: single-block devices register directly, while ticket gates and
        // lottery machines are double blocks whose two halves arrive as independent markers in
        // arbitrary order. Both group on their lower half; the original block entity rides the
        // lower half in the archived data, so the lower marker wins the entity parse.
        // 两遍解析：单格设备直接登记，而票闸与抽奖机是双格方块，两个半身作为独立标记以任意顺序到达。
        // 两者都按下半格归组；归档数据中原始方块实体在下半格上，因此下半标记赢得实体解析。
        Map<BlockPos, NbtCompound> gateHalves = new HashMap<>();
        Map<BlockPos, NbtCompound> lotteryHalves = new HashMap<>();
        for (var entry : markers.entrySet()) {
            BlockPos pos = entry.getKey();
            NbtCompound marker = entry.getValue();
            switch (devicePath(marker)) {
                case "ticket_office" -> {
                    SceneTicketOffice office = SceneTicketOffice.parse(world, pos, marker);
                    devices.put(pos, office::use);
                }
                case "ticket_gate" -> gateHalves.put(pos, marker);
                case "lottery_machine" -> lotteryHalves.put(pos, marker);
                case "zipline" -> {
                    ziplines.addAnchor(pos, marker);
                    devices.put(pos, player -> ziplines.use(player, pos));
                }
                default -> {
                }
            }
        }
        registerDoubleBlocks(gateHalves, lotteryHalves);
    }

    private void registerDoubleBlocks(Map<BlockPos, NbtCompound> gateHalves, Map<BlockPos, NbtCompound> lotteryHalves) {
        Map<BlockPos, SceneTicketGate> gatesByLower = new HashMap<>();
        for (var entry : gateHalves.entrySet()) {
            BlockPos lower = "upper".equals(half(entry.getValue())) ? entry.getKey().down() : entry.getKey();
            gatesByLower.computeIfAbsent(lower,
                    key -> SceneTicketGate.parse(world, key, entityOf(gateHalves, key)));
        }
        for (var entry : gatesByLower.entrySet()) {
            gates.add(entry.getValue());
            devices.put(entry.getKey(), entry.getValue()::use);
            devices.put(entry.getKey().up(), entry.getValue()::use);
        }
        Map<BlockPos, SceneLotteryMachine> machinesByLower = new HashMap<>();
        for (var entry : lotteryHalves.entrySet()) {
            BlockPos lower = "upper".equals(half(entry.getValue())) ? entry.getKey().down() : entry.getKey();
            machinesByLower.computeIfAbsent(lower,
                    key -> SceneLotteryMachine.parse(world, key, entityOf(lotteryHalves, key)));
        }
        for (var entry : machinesByLower.entrySet()) {
            devices.put(entry.getKey(), entry.getValue()::use);
            devices.put(entry.getKey().up(), entry.getValue()::use);
        }
    }

    /**
     * The marker that carries the device's block entity: the lower half's, or the upper half's
     * when the lower one is absent from the export — a map defect the device honestly reports as
     * unconfigured instead of crashing the round. 携带设备方块实体的标记：下半格的；下半格在导出中
     * 缺失时用上半格的——这是地图缺陷，设备如实按未配置拒绝，而不让整局崩溃。
     */
    private static NbtCompound entityOf(Map<BlockPos, NbtCompound> halves, BlockPos lower) {
        NbtCompound marker = halves.get(lower);
        if (marker != null && marker.contains("originalEntity")) {
            return marker;
        }
        NbtCompound upper = halves.get(lower.up());
        return upper != null ? upper : marker != null ? marker : new NbtCompound();
    }

    /** The block-id path of the marker's original state, or {@code ""}. / 标记原始状态的方块 ID 路径，或空串。 */
    static String devicePath(NbtCompound marker) {
        String name = marker.getCompound("state").getString("Name");
        int colon = name.indexOf(':');
        return colon >= 0 ? name.substring(colon + 1) : name;
    }

    private static @Nullable String half(NbtCompound marker) {
        return marker.getCompound("state").getCompound("Properties").getString("half");
    }

    /**
     * Maps the historical shop currency names onto the DLC vending currencies, exactly like the
     * vending machine adaptation does; unknown names answer null. / 将历史商店货币名映射到 DLC 售货
     * 货币，与售货机适配层完全一致；未知名返回 null。
     */
    static @Nullable VendingCurrency mapCurrency(String currency) {
        return switch (currency) {
            case "money" -> VendingCurrency.COIN;
            case "mana" -> VendingCurrency.MANA;
            case "time_stamp", "timestamp" -> VendingCurrency.TIME_STAMP;
            case "traffic" -> VendingCurrency.TRAFFIC;
            case "hao" -> VendingCurrency.HAO;
            default -> null;
        };
    }

    /**
     * The archived scene settings document, verbatim except for a status bar or dust cleaning the map editor
     * switched off ({@code MapTaskConfiguration.effectiveSceneSettings}).
     * 归档的场景设置文档；除被地图编辑器关闭的状态条或清灰外逐字保留（{@code MapTaskConfiguration.effectiveSceneSettings}）。
     */
    public NbtCompound settings() {
        return settings.copy();
    }

    /**
     * Main-hand block use against a marked position; true consumes the interaction so the
     * vanilla block underneath never answers it — most importantly the ticket gate's door, which
     * no bare hand may ever swing. 对标记位置的主手方块使用；返回 true 消耗交互，下方的原版方块永不
     * 响应——最重要的是票闸的门：空手永远无法扳动它。
     */
    public boolean use(ServerPlayerEntity player, BlockPos pos) {
        DeviceUse device = devices.get(pos);
        return device != null && device.use(player);
    }

    /** Per-tick device work: zipline rides move, open gates close again. / 每 tick 的设备工作：滑索乘坐行进，开着的票闸重新关闭。 */
    public void tick(List<ServerPlayerEntity> players) {
        ziplines.tick(players);
        long now = world.getTime();
        for (SceneTicketGate gate : gates) {
            gate.tick(now);
        }
    }

    /**
     * Round teardown: every ride ends where it is and every gate the round opened closes again,
     * so a restarted scene never inherits an open passage. 局的拆除：所有乘坐在原地结束，本局打开的
     * 票闸全部重新关闭，重启的场景绝不继承敞开的通道。
     */
    public void close() {
        ziplines.close();
        for (SceneTicketGate gate : gates) {
            gate.closeNow();
        }
    }
}
