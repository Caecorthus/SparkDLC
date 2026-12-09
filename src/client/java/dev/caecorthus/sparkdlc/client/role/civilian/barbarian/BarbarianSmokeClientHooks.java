package dev.caecorthus.sparkdlc.client.role.civilian.barbarian;

import dev.caecorthus.sparkdlc.client.role.civilian.bear.smoke.SmokeSpectatorSight;
import dev.caecorthus.sparkdlc.role.civilian.barbarian.BarbarianSmokeEntity;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;

/**
 * Client-side rule of the Barbarian's smoke: nobody inside a smoke ball can use instinct (owner 2026-12-09), by
 * wrapping Wathe's two keyed instinct gates like the reality anchor does ({@code BarbarianSmokeInstinctGateMixin}).
 * "Inside" is the server's rule for Blindness: the local player's eyes within the ball's tracked radius. A viewer who
 * may see spectator information (dead, or spectating without being a living participant) is never gated, the BEAR
 * smoke's rule ({@link SmokeSpectatorSight}); a living participant is, whatever their faction.
 * 野人烟雾的客户端规则：身处烟雾球内的任何人都无法使用本能（所有者 2026-12-09），做法与现实稳定锚相同，包装 Wathe 的两个按键本能
 * 入口（{@code BarbarianSmokeInstinctGateMixin}）。“在内”沿用服务端的失明规则：本地玩家的眼睛位于烟雾球同步的半径之内。可查看
 * 旁观信息的观察者（已死亡，或旁观且不是存活参与者）永不受拦截，与 BEAR 烟雾的规则一致（{@link SmokeSpectatorSight}）；存活参与者
 * 无论阵营都会被拦截。
 */
public final class BarbarianSmokeClientHooks {
    /**
     * Search reach for smoke balls around the eyes; each ball then answers with its own tracked radius.
     * 以眼睛为中心搜索烟雾球的范围；每个烟雾球再按自己同步的半径判定。
     */
    private static final double SEARCH_REACH = 16.0D;
    /** Client tick the cached answer below belongs to. / 下方缓存结果所属的客户端刻。 */
    private static int checkedAtTick = Integer.MIN_VALUE;
    private static boolean blocksInstinct;

    private BarbarianSmokeClientHooks() {
    }

    /**
     * Whether a smoke ball denies the local player's instinct. Wathe asks its instinct gates for every outlined entity
     * of every frame, so the entity search runs once per client tick and the answer is reused.
     * 烟雾球是否禁用本地玩家的本能。Wathe 每帧都会为每个被描边的实体询问本能入口，因此实体搜索每个客户端刻只做一次，结果重复使用。
     */
    public static boolean blocksLocalInstinct() {
        MinecraftClient client = MinecraftClient.getInstance();
        ClientPlayerEntity player = client.player;
        if (player == null) {
            return false;
        }
        int tick = client.inGameHud.getTicks();
        if (tick != checkedAtTick) {
            checkedAtTick = tick;
            blocksInstinct = !SmokeSpectatorSight.seesThroughSmoke() && eyesInSmoke(player);
        }
        return blocksInstinct;
    }

    private static boolean eyesInSmoke(ClientPlayerEntity player) {
        Vec3d eyes = player.getEyePos();
        return !player.getWorld().getEntitiesByClass(BarbarianSmokeEntity.class,
                new Box(eyes, eyes).expand(SEARCH_REACH),
                smoke -> !smoke.isRemoved() && smoke.contains(eyes)).isEmpty();
    }
}
