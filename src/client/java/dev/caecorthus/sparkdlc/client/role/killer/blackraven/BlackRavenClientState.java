package dev.caecorthus.sparkdlc.client.role.killer.blackraven;

import dev.caecorthus.sparkdlc.client.render.LocalViewerSnapshot;
import dev.caecorthus.sparkdlc.net.version.SparkDlcServerConnection;
import dev.caecorthus.sparkdlc.role.killer.blackraven.BlackRavenPerceptionPlayerComponent;
import dev.caecorthus.sparkdlc.role.killer.blackraven.BlackRavenRules;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.entity.player.PlayerEntity;
import org.jetbrains.annotations.Nullable;

/**
 * Read-only client gates for the local Black Raven. Eligibility reads the RAW Wathe role ({@code getRole}), never the
 * disguise acting overlay, so every gate here also holds while disguised; perceived-player knowledge still comes only
 * from the owner-only component sync.
 * 本地黑羽鸦的只读客户端门禁。资格读取 Wathe 原始职业（{@code getRole}），从不读取伪装扮演覆盖层，因此伪装期间这里的门禁
 * 同样成立；被感知者情报仍只来自仅拥有者可见的组件同步。
 */
public final class BlackRavenClientState {
    private BlackRavenClientState() {
    }

    /**
     * Asked several times per rendered entity by the instinct hooks and Perception gates; for the local player it is
     * memoized per world pass ({@link LocalViewerSnapshot}), any other player is answered fresh.
     * 本能钩子与感知门禁会对每个渲染实体多次询问；本地玩家的结果按世界 pass 缓存，其他玩家实时计算。
     */
    public static boolean isEligible(@Nullable PlayerEntity player) {
        return LocalViewerSnapshot.viewerFact(LocalViewerSnapshot.Fact.BLACK_RAVEN_ELIGIBLE, player,
                BlackRavenClientState::evaluateEligible);
    }

    /**
     * Whether {@code player} is shown the Feather marks it placed: a living participant of a running round on a
     * confirmed server, whatever its role (owner 2026-12-01; the per-recipient sync of
     * {@code BlackRavenMarkPlayerComponent} tells only the marker). Not memoized: it is read only for a target whose
     * mark bit is set or by the one mark listener.
     * {@code player} 是否能看到自己放置的羽刃标记：已确认服务端上进行中对局的存活参与者，与职业无关（所有者 2026-12-01；
     * {@code BlackRavenMarkPlayerComponent} 按接收者同步，只告知标记者）。不做缓存：只在目标的标记位为真时或由唯一的标记监听器读取。
     */
    public static boolean seesOwnMarks(@Nullable PlayerEntity player) {
        if (!SparkDlcServerConnection.isConfirmedServer() || player == null) {
            return false;
        }
        return GameWorldComponent.KEY.get(player.getWorld()).isRunning()
                && GameFunctions.isPlayerPlayingAndAlive(player)
                && !GameFunctions.isPlayerSpectatingOrCreative(player);
    }

    public static boolean isPerceptionActive(@Nullable PlayerEntity player) {
        return LocalViewerSnapshot.viewerFact(LocalViewerSnapshot.Fact.BLACK_RAVEN_PERCEPTION_ACTIVE, player,
                BlackRavenClientState::evaluatePerceptionActive);
    }

    /**
     * Who may have the ledger book open: a living, non-spectating participant of a running round on a confirmed
     * server, whatever the role (owner 2026-12-01: the ledger and the mask open for whoever holds them; the server's
     * use gates read no role either). The Raven's passives keep asking {@link #isEligible}.
     * 谁可以打开感知册：已确认服务端上进行中对局里存活且非旁观的参与者，不论职业（所有者 2026-12-01：感知册与假面为任何
     * 持有者打开；服务端的使用判定同样不读取职业）。黑羽鸦的被动仍询问 {@link #isEligible}。
     */
    public static boolean canReadLedger(@Nullable PlayerEntity player) {
        if (!SparkDlcServerConnection.isConfirmedServer() || player == null) {
            return false;
        }
        return GameWorldComponent.KEY.get(player.getWorld()).isRunning()
                && GameFunctions.isPlayerPlayingAndAlive(player)
                && !GameFunctions.isPlayerSpectatingOrCreative(player);
    }

    private static boolean evaluateEligible(@Nullable PlayerEntity player) {
        if (!SparkDlcServerConnection.isConfirmedServer() || player == null) {
            return false;
        }
        GameWorldComponent gameComponent = GameWorldComponent.KEY.get(player.getWorld());
        return gameComponent.isRunning()
                && GameFunctions.isPlayerPlayingAndAlive(player)
                && !GameFunctions.isPlayerSpectatingOrCreative(player)
                && BlackRavenRules.isBlackRaven(gameComponent.getRole(player));
    }

    private static boolean evaluatePerceptionActive(@Nullable PlayerEntity player) {
        return isEligible(player) && BlackRavenPerceptionPlayerComponent.KEY.get(player).isActive();
    }
}
