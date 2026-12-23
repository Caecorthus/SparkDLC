package dev.caecorthus.sparkdlc.client.role.civilian.judge;

import dev.caecorthus.sparkdlc.client.skill.TargetSelectionState;

import java.util.List;
import java.util.UUID;

/** UI-only one-shot state; payment and nonce validation remain server-owned. / 仅界面单次状态，扣费及随机标识校验由服务端负责。 */
public final class JudgeSelectionState extends TargetSelectionState {
    public JudgeSelectionState() {
        super(REPLY_WINDOW_TICKS);
    }

    public boolean accept(UUID sessionId, List<UUID> targets) {
        return acceptReply(sessionId, targets, 0);
    }

    public void tick() {
        advanceTimers();
    }
}
