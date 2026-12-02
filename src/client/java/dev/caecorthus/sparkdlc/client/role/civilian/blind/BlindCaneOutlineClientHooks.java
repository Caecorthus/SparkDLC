package dev.caecorthus.sparkdlc.client.role.civilian.blind;

import dev.caecorthus.sparkdlc.net.version.SparkDlcServerConnection;
import dev.caecorthus.sparkdlc.role.civilian.blind.BlindRules;
import dev.doctor4t.wathe.api.event.GetInstinctHighlight;
import dev.doctor4t.wathe.client.WatheClient;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.Util;
import org.jetbrains.annotations.Nullable;

/**
 * The White Cane for a sighted holder (owner 2026-12-01, "凡是单独作为物品永远不绑定角色"). The server answers a tap with
 * the same CANE pulse whoever holds the cane: the players within 5 blocks, invisible ones included (D4), and those who
 * enter while the 5 s window lasts. The local Blind draws them in its echo view; a sighted local player has no echo
 * view, so here the players the pulse listed are outlined through walls, without the instinct key, until the pulse's
 * perception runs out. Nothing is decided on the client: the ids and the duration are the server's, kept in
 * {@link BlindPerceptionClientState}; while {@link BlindView} is active this hook answers nothing. The blackout and
 * Undercover arbiters wrap {@code WatheClient.getInstinctHighlight} from outside, so they still apply.
 * 视力正常的持有者手中的盲杖（所有者 2026-12-01，“凡是单独作为物品永远不绑定角色”）。无论谁持有盲杖，服务端都以同样的 CANE
 * 脉冲回应敲击：5 格内的玩家（含隐身者，D4），以及 5 秒窗口内新进入的玩家。本地盲人在回声画面中绘制他们；视力正常的本地玩家
 * 没有回声画面，因此在这里为脉冲列出的玩家穿墙描边，无需本能键，直到该脉冲的感知到期。客户端不做任何裁定：id 与时长都来自
 * 服务端，保存在 {@link BlindPerceptionClientState} 中；{@link BlindView} 生效时本钩子不作答。熄灯与卧底裁决从外层包装
 * {@code WatheClient.getInstinctHighlight}，因此仍然生效。
 */
public final class BlindCaneOutlineClientHooks {
    /**
     * Low on purpose: an outline that says more about the player (a balloon, a mark, a serum) wins over the cane's.
     * 刻意取低：能说明更多信息的描边（气球、标记、试剂）优先于盲杖的描边。
     */
    static final int HIGHLIGHT_PRIORITY = 40;
    private static boolean registered;

    private BlindCaneOutlineClientHooks() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        GetInstinctHighlight.EVENT.register(BlindCaneOutlineClientHooks::highlight);
    }

    private static @Nullable GetInstinctHighlight.HighlightResult highlight(Entity entity) {
        if (!(entity instanceof PlayerEntity target) || target.isSpectator()) {
            return null;
        }
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || client.player == target
                || !outlines(SparkDlcServerConnection.isConfirmedServer(), BlindView.isActive(client),
                WatheClient.isPlayerPlayingAndAlive(),
                BlindPerceptionClientState.get().isPerceived(target.getId(), Util.getMeasuringTimeNano()))) {
            return null;
        }
        return GetInstinctHighlight.HighlightResult.always(BlindRules.COLOR, HIGHLIGHT_PRIORITY);
    }

    /**
     * Pure: a sighted, living local player on a confirmed server sees a cane-perceived player outlined. The viewer's
     * role is not asked; the Blind's own echo view shows the same players itself.
     * 纯函数：已确认服务端上视力正常且存活的本地玩家会看到被盲杖感知的玩家描边。不询问观察者的职业；盲人自己的回声画面
     * 本就显示这些玩家。
     */
    static boolean outlines(boolean confirmedServer, boolean blindView, boolean viewerPlayingAndAlive,
                            boolean perceived) {
        return confirmedServer && !blindView && viewerPlayingAndAlive && perceived;
    }
}
