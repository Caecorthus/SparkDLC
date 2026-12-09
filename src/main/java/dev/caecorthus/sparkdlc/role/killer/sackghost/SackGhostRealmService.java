package dev.caecorthus.sparkdlc.role.killer.sackghost;

import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import org.jetbrains.annotations.Nullable;

/**
 * The realm (里世界): Role Skill 2 from stage 3. THE FOUNDATION SHIPS ONLY {@link #isOpen} AND THE ENTRY POINT; the
 * opening, the body, the melee, the marks and the ending are the core stream's.
 * 里世界：3 阶段起的职业技能 2。地基只提供 {@link #isOpen} 与入口；开启、本体、近战、标记与结束由核心部分编写。
 */
public final class SackGhostRealmService {
    private SackGhostRealmService() {
    }

    /**
     * Whether {@code player}'s own realm is open right now (its component's remaining realm time is above 0). Safe on
     * both sides; on a client it is true only for the local player's own realm.
     * {@code player} 自己的里世界此刻是否开启（其组件的里世界剩余时间大于 0）。两端可用；客户端上只对本地玩家自己的里世界为真。
     */
    public static boolean isOpen(@Nullable PlayerEntity player) {
        return player != null && SackGhostComponent.KEY.get(player).realmOpen();
    }

    /**
     * Role Skill 2: opens the realm. Called by the {@link UseSackGhostRealmC2SPacket} receiver on the server thread,
     * after the payload policy let the packet through.
     * 职业技能 2：开启里世界。由 {@link UseSackGhostRealmC2SPacket} 的接收方在服务端线程调用，此前数据包策略已放行。
     */
    public static void tryOpen(ServerPlayerEntity player) {
        // core stream: role + alive + ACTIVE round + clock not paused, stage >= 3 (SackGhostRules.realmUnlocked),
        // realmCooldown == 0, no realm open, then SackGhostComponent.openRealm(SackGhostRules.realmDurationTicks(stage)),
        // the REALM form, the body, the opening freeze and the realm payload.
        // 核心部分：职业、存活、ACTIVE 回合、时钟未暂停、阶段不低于 3、里世界冷却为 0、没有开启中的里世界，然后开启计时、进入鬼形态、
        // 留下本体、施加开启冻结并发送里世界数据包。
    }

    /**
     * Called by the role's ticker once per unpaused tick for a living Sack Ghost, after {@link SackGhostEscape#tick}:
     * the realm's upkeep (pressure aura, glow pulse, body checks, payload) and its timer, natural end included.
     * 由职业计时器对存活的布袋鬼每个未暂停刻调用一次，在 {@link SackGhostEscape#tick} 之后：里世界的维护（压迫光环、发光脉冲、
     * 本体检查、数据包）及其计时，包括自然结束。
     */
    public static void tick(ServerPlayerEntity ghost, SackGhostComponent state) {
        // realm stream / 里世界部分
    }

    /**
     * Ends {@code ghost}'s open realm (no-op when none is open). {@code natural} = its timer ran out: only then are
     * the marked executed; any other end is an interruption that drops the marks. Either way the ghost returns to its
     * body and the cooldown starts.
     * 结束 {@code ghost} 开启中的里世界（未开启时无操作）。{@code natural} 表示计时走完：只有此时才处决被标记者；其他结束都是
     * 中断，标记作废。无论哪种，布袋鬼都回到本体并开始冷却。
     */
    public static void end(ServerPlayerEntity ghost, boolean natural) {
        // realm stream / 里世界部分
    }
}
