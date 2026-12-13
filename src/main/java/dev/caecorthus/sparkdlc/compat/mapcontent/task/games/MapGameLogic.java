package dev.caecorthus.sparkdlc.compat.mapcontent.task.games;

import java.util.Random;
import net.minecraft.nbt.NbtCompound;

/**
 * One server-owned minigame round: deterministic seeded state, authoritative validation of the
 * player actions arriving through the session packet, and time-driven simulation. The client only
 * ever submits actions; completion, failure and every reward decision are made here and nowhere
 * else. Discrete actions are accepted at most once per tick and only in session-sequence order;
 * continuous inputs (cursor positions, key directions) describe the state of a control and may
 * repeat within a tick, since each carries the full control value rather than a delta.
 * 一局服务端持有的小游戏：种子确定性状态、对经会话数据包到达的玩家操作的权威校验、时间驱动
 * 的模拟。客户端只能提交操作；完成、失败与一切奖励裁决都在这里做出，不在别处。离散操作每刻
 * 至多接受一次且必须按会话序号顺序；连续输入（光标位置、按键方向）描述控件状态，可在一刻内
 * 重复，因为每次都携带控件全量值而非增量。
 */
public abstract class MapGameLogic {
    /** Ticks one round may occupy before timing out on its own, matching the session cap. / 一局可占用的刻数，超时自行判负，与会话上限一致。 */
    protected static final int TIMEOUT_TICKS = 2400;
    protected final Random random;
    protected final long started;
    protected int correct, wrong;
    protected boolean complete, failed;
    private long simulated;
    private long lastDiscrete = -1;

    protected MapGameLogic(long seed, long started) {
        random = new Random(seed);
        this.started = simulated = started;
    }

    /** True when the game animates or decays with time and its owner should receive frequent snapshots. / 游戏随时间动画或衰减、持有人需要频繁快照时为真。 */
    public boolean realtime() { return false; }

    /** True when the named action is a continuous control input rather than a discrete move. / 该操作名是连续控件输入而非离散动作时为真。 */
    protected boolean continuous(String action) { return false; }

    /** Handles a discrete move; returns true when it was a legal input and changed the round. / 处理一个离散动作；输入合法并改变了局面时返回真。 */
    protected boolean discrete(String action, int first, int second) { return false; }

    /** Handles a continuous control input at the given server tick. / 在给定服务端刻处理一个连续控件输入。 */
    protected boolean continuousInput(String action, int first, int second, long now) { return false; }

    /** Advances the simulation by exactly one tick; only called for realtime games. / 将模拟精确推进一刻；只为实时游戏调用。 */
    protected void tick() { }

    public final boolean act(String action, int first, int second, long now) {
        advance(now);
        if (complete || failed || now < started || action == null) return false;
        if (continuous(action)) return continuousInput(action, first, second, now);
        if (now <= lastDiscrete) return false;
        boolean accepted = discrete(action, first, second);
        if (accepted) lastDiscrete = now;
        return accepted;
    }

    public final void advance(long now) {
        if (now < simulated || complete || failed) return;
        if (now - started > TIMEOUT_TICKS) { failed = true; simulated = now; return; }
        if (!realtime()) { simulated = now; return; }
        while (simulated < now && !complete && !failed) {
            simulated++;
            tick();
        }
    }

    public final boolean complete() { return complete; }
    public final boolean failed() { return failed; }

    /** Writes the player-visible state; answers the game hides during play are never part of it. / 写出玩家可见状态；游玩中对玩家隐藏的答案绝不写入。 */
    protected void fill(NbtCompound view) { }

    public final NbtCompound snapshot() {
        NbtCompound view = new NbtCompound();
        view.putInt("correct", correct);
        view.putInt("wrong", wrong);
        view.putBoolean("complete", complete);
        view.putBoolean("failed", failed);
        fill(view);
        return view;
    }

    protected static int clamp(int value, int min, int max) { return Math.max(min, Math.min(max, value)); }
}
