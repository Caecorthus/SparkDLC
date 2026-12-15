package dev.caecorthus.sparkdlc.compat.mapcontent.task.games;

import net.minecraft.nbt.NbtCompound;

/** Listen-and-repeat: the tune plays five notes, then the player keys them back in order. / 听音复奏：乐曲先奏出五个音，玩家再按顺序弹回。 */
public final class PlayMusicGame extends MapGameLogic {
    private static final int LENGTH = 5, NOTE_TICKS = 12, REST_TICKS = 4;
    private final int[] sequence = new int[LENGTH];
    private long time;

    public PlayMusicGame(long seed, long started) {
        super(seed, started);
        for (int i = 0; i < LENGTH; i++) sequence[i] = random.nextInt(4);
    }

    @Override public boolean realtime() { return true; }
    @Override protected void tick() { time++; }

    private static long inputStart() { return (long) LENGTH * (NOTE_TICKS + REST_TICKS) + 12; }

    @Override protected boolean discrete(String action, int first, int second) {
        if (!"note".equals(action) || first < 0 || first > 3 || time < inputStart()) return false;
        if (sequence[correct] == first) {
            if (++correct >= LENGTH) complete = true;
        } else if (++wrong >= 3) failed = true;
        return true;
    }

    @Override protected void fill(NbtCompound view) {
        view.putInt("elapsed", (int) time);
        view.putInt("phase", time < inputStart() ? 0 : 1);
        view.putInt("noteTicks", NOTE_TICKS + REST_TICKS);
        view.putInt("length", LENGTH);
        // During playback the tune is on display anyway; once input starts the answer leaves the wire. / 播放阶段旋律本就在展示；输入一开始答案就离开数据包。
        if (time < inputStart()) {
            var notes = new int[LENGTH];
            System.arraycopy(sequence, 0, notes, 0, LENGTH);
            view.putIntArray("sequence", notes);
        }
    }
}
