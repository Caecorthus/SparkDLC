package dev.caecorthus.sparkdlc.compat.mapcontent.task;

import dev.caecorthus.sparkdlc.compat.mapcontent.task.games.MapGameLogic;
import net.minecraft.nbt.NbtCompound;

/**
 * Deterministic server-owned challenge state. Clients submit actions, never completion flags.
 * The gameplay itself lives in one {@link MapGameLogic} per kind under {@code games}; this shell
 * is the stable seam the session service uses: construction by id, the action entry point, the
 * time advance, the verdict flags and the player-visible snapshot. / 服务端持有的确定性挑战状态：
 * 客户端只提交操作，绝不提交完成标记。玩法本体按种类分布在 {@code games} 下的各个
 * {@link MapGameLogic} 中；本壳是会话服务依赖的稳定接缝：按 id 构造、操作入口、时间推进、
 * 判定标志与玩家可见快照。
 */
public final class MapMinigame {
    private final String type;
    private final MapGameLogic logic;

    public MapMinigame(String type, long seed, long now) {
        MapGameLogic logic = MapMinigameGames.create(type, seed, now);
        if (logic == null) throw new IllegalArgumentException("Unsupported challenge");
        this.type = type;
        this.logic = logic;
    }

    public boolean act(String action, int first, int second, long now) {
        return logic.act(action, first, second, now);
    }

    public void advance(long now) {
        logic.advance(now);
    }

    /** True when the round animates with time and the player should receive frequent snapshots. / 局面随时间动画、玩家需要频繁快照时为真。 */
    public boolean realtime() {
        return logic.realtime();
    }

    public boolean complete() { return logic.complete(); }
    public boolean failed() { return logic.failed(); }

    public NbtCompound snapshot() {
        NbtCompound view = logic.snapshot();
        view.putString("type", type);
        view.putBoolean("realtime", logic.realtime());
        return view;
    }
}
