package dev.caecorthus.sparkdlc.sabotage;

import dev.caecorthus.sparkdlc.SparkDlcBlocks;
import dev.caecorthus.sparkdlc.block.JunctionBoxBlock;
import dev.caecorthus.sparkdlc.tablet.TabletAnonymousAliases;
import dev.caecorthus.sparkdlc.tablet.TabletChannel;
import dev.caecorthus.sparkdlc.tablet.net.TabletSnapshot;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.WorldBlackoutComponent;
import net.minecraft.block.BlockState;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * The tablet's sabotage page for one viewer who may sabotage: one card per type and the log, newest first.
 * 可以破坏的查看者看到的平板破坏页：每种破坏一张卡片，以及最新在前的日志。
 */
public final class SabotageTabletSnapshots {
    private SabotageTabletSnapshots() {
    }

    /**
     * The cards on {@code track}: the killer team's (null) or a stage-2 Undercover's own. The outage itself is shared,
     * so either side sees the other's sabotage as ACTIVE or BLOCKED.
     * track 轨道上的卡片：杀手团队（null）或二阶段卧底自己的。破坏本身是共用的，所以双方都会看到对方的破坏为进行中或被占用。
     */
    public static List<TabletSnapshot.SabotageRow> rows(ServerWorld world, @Nullable UUID track) {
        SabotageWorldComponent sabotage = SabotageWorldComponent.KEY.get(world);
        SabotageWorldComponent.Outage outage = sabotage.outage();
        long now = world.getTime();
        // Wathe's own blackout takes the slot too, so the card says BLOCKED instead of a READY the server would refuse.
        // Wathe 自己的熄灯也占用名额，卡片显示被占用，而不是一个服务端会拒绝的「可触发」。
        boolean nativeBlackout = outage == null && WorldBlackoutComponent.KEY.get(world).isBlackoutActive();
        List<TabletSnapshot.SabotageRow> rows = new ArrayList<>();
        for (SabotageType type : SabotageType.values()) {
            if (!type.availableOn(sabotage.hasEngineUnits())) {
                // No engine units on this map: no engine card at all. / 本图没有动力装置：根本不显示动力卡片。
                continue;
            }
            boolean thisActive = outage != null && outage.type() == type;
            SabotageRowState state = SabotageRowState.of(thisActive, (outage != null && !thisActive) || nativeBlackout,
                    sabotage.isUnlockedFor(track, type), now, sabotage.readyTickFor(track, type),
                    sabotage.cooldownEndTickFor(track));
            long seconds = switch (state) {
                // Engine: the repair window counts down, then how long the train has been halted counts up.
                // 动力：抢修窗口向下数，之后已停驶时间向上数。
                case ACTIVE -> type == SabotageType.ENGINE
                        ? EngineRules.cardSeconds(now, sabotage.engineTriggeredAt())
                        : (now - outage.startTick()) / 20;
                case ARMING -> ceilSeconds(sabotage.readyTickFor(track, type) - now);
                case COOLDOWN -> ceilSeconds(sabotage.cooldownEndTickFor(track) - now);
                default -> 0;
            };
            int boxes = 0;
            int opened = 0;
            int hacked = 0;
            for (BlockPos pos : sabotage.junctionBoxes()) {
                BlockState box = world.getBlockState(pos);
                if (!box.isOf(SparkDlcBlocks.junctionBox()) || JunctionBoxBlock.typeOf(box) != type) {
                    continue;
                }
                boxes++;
                switch (box.get(JunctionBoxBlock.STATE)) {
                    case BROKEN -> opened++;
                    case HACKED -> hacked++;
                    default -> {
                    }
                }
            }
            // (typeWire, modeWire) read together: lights send their OutageMode, the engine its EnginePhase.
            // (typeWire, modeWire) 合起来解释：灯光发 OutageMode，动力发 EnginePhase。
            int modeWire = !thisActive ? 0 : type == SabotageType.ENGINE
                    ? EnginePhase.wireOf(sabotage.enginePhase(now)) : outage.mode().wire();
            rows.add(new TabletSnapshot.SabotageRow(type.wire(), state.wire(), (int) Math.min(Integer.MAX_VALUE, seconds),
                    modeWire, boxes, opened, hacked));
        }
        return rows;
    }

    /**
     * The log as {@code viewer} may read it: names of actors they have not linked with are sent empty, which the
     * client shows as "???", or as the actor's alias key when the viewer reads {@code aliasChannel} and the actor has a
     * {@link TabletAnonymousAliases tablet alias} there. Actor uuids never leave the server.
     * 查看者能读到的日志：未互认操作者的名字以空串下发，客户端显示「???」；若查看者所读频道为 {@code aliasChannel} 且操作者
     * 在该频道有{@link TabletAnonymousAliases 平板别名}，则下发别名键。操作者 uuid 绝不离开服务端。
     */
    public static List<TabletSnapshot.SabotageLogRow> log(ServerWorld world, UUID viewer, Set<UUID> viewerLinks,
                                                           @Nullable TabletChannel aliasChannel) {
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        SabotageWorldComponent sabotage = SabotageWorldComponent.KEY.get(world);
        List<SabotageWorldComponent.LogEntry> entries = sabotage.logEntries();
        List<TabletSnapshot.SabotageLogRow> rows = new ArrayList<>(entries.size());
        for (int i = entries.size() - 1; i >= 0; i--) {
            SabotageWorldComponent.LogEntry entry = entries.get(i);
            String actor;
            if (SabotageActorVisibility.revealsActor(entry.actorUuid(), viewer, viewerLinks)) {
                actor = entry.actor();
            } else {
                String alias = TabletAnonymousAliases.aliasFor(game, aliasChannel, entry.actorUuid());
                actor = alias == null ? "" : alias;
            }
            rows.add(new TabletSnapshot.SabotageLogRow(entry.kind().wire(), entry.type().wire(), actor,
                    (int) Math.max(0, (entry.tick() - sabotage.roundStartTick()) / 20)));
        }
        return rows;
    }

    private static long ceilSeconds(long ticks) {
        return ticks <= 0 ? 0 : (ticks + 19) / 20;
    }
}
