package dev.caecorthus.sparkdlc.role.neutral.koko.live;

import java.util.SplittableRandom;

/**
 * Server-side simulation of one stream's minigame. Pure Java: no world, no players; the stream session feeds it the
 * streamer's input, ticks it once per server tick and sends its {@link #frame()} to her and her viewers. Every random
 * choice comes from the seed, so a game is reproducible.
 * 一次直播小游戏的服务端模拟。纯 Java：不访问世界与玩家；直播会话把主播的输入交给它，每个服务端刻推进一次，并把
 * {@link #frame()} 发给她和观众。所有随机选择都来自种子，因此同一种子的游戏可以复现。
 */
public abstract class KokoLiveGame {
    private final KokoLiveGameKind kind;
    private final boolean hard;
    private final int goal;
    protected final SplittableRandom random;
    private KokoLiveOutcome outcome = KokoLiveOutcome.RUNNING;
    private int progress;
    private int accumulator;
    private long simTicks;

    KokoLiveGame(KokoLiveGameKind kind, boolean hard, long seed) {
        this.kind = kind;
        this.hard = hard;
        this.goal = KokoLiveRules.goal(kind, hard);
        this.random = new SplittableRandom(seed);
    }

    /** A new game of {@code kind}; {@code hard} = a cheered stream. / 新建 {@code kind} 游戏；{@code hard} 即应援后的直播。 */
    public static KokoLiveGame create(KokoLiveGameKind kind, boolean hard, long seed) {
        return switch (kind) {
            case SNAKE -> new KokoSnakeGame(hard, seed);
            case PONG -> new KokoPongGame(hard, seed);
            case CROSSING -> new KokoCrossingGame(hard, seed);
        };
    }

    public final KokoLiveGameKind kind() {
        return kind;
    }

    public final boolean hard() {
        return hard;
    }

    /**
     * {@code held} = keys currently down, {@code pressed} = keys pressed since the last call (edges); both
     * {@link KokoLiveInput} masks. Ignored once the outcome is not RUNNING.
     * {@code held} 为当前按住的键，{@code pressed} 为自上次调用以来按下的键（边沿）；两者都是 {@link KokoLiveInput} 掩码。
     * 结果不再是 RUNNING 后忽略。
     */
    public abstract void applyInput(int held, int pressed);

    /**
     * Advances one SERVER tick: one sim tick, or 1.5 on average in hard mode (3 sim ticks every 2 server ticks). No-op
     * once the outcome is not RUNNING.
     * 推进一个服务端刻：一个模拟刻，困难模式平均 1.5 个（每 2 个服务端刻 3 个模拟刻）。结果不再是 RUNNING 后不做任何事。
     */
    public final void serverTick() {
        if (outcome != KokoLiveOutcome.RUNNING) {
            return;
        }
        accumulator += hard ? KokoLiveRules.HARD_ACCUMULATION : KokoLiveRules.NORMAL_ACCUMULATION;
        while (accumulator >= KokoLiveRules.ACCUMULATION_PER_SIM_TICK && outcome == KokoLiveOutcome.RUNNING) {
            accumulator -= KokoLiveRules.ACCUMULATION_PER_SIM_TICK;
            simTicks++;
            simTick();
        }
    }

    public final KokoLiveOutcome outcome() {
        return outcome;
    }

    /** Beans eaten / goals scored / crossings done. / 吃到的豆子 / 进球数 / 过马路次数。 */
    public final int progress() {
        return progress;
    }

    public final int goal() {
        return goal;
    }

    /** Sim ticks run so far. / 至今运行的模拟刻数。 */
    public final long simTicks() {
        return simTicks;
    }

    /** Snapshot of the current state for the wire. / 当前状态的快照，用于网络发送。 */
    public abstract KokoLiveFrame frame();

    /** One sim tick; only called while RUNNING. / 一个模拟刻；只在 RUNNING 时调用。 */
    protected abstract void simTick();

    protected final boolean running() {
        return outcome == KokoLiveOutcome.RUNNING;
    }

    /** +1 progress; true when that reached the goal (SUCCESS). / 进度 +1；达到目标（SUCCESS）时返回 true。 */
    protected final boolean score() {
        progress++;
        if (progress >= goal) {
            outcome = KokoLiveOutcome.SUCCESS;
            return true;
        }
        return false;
    }

    protected final void succeed() {
        outcome = KokoLiveOutcome.SUCCESS;
    }

    protected final void fail() {
        outcome = KokoLiveOutcome.FAILURE;
    }
}
