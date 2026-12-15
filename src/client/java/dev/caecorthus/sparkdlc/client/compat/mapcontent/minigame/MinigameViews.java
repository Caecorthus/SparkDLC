package dev.caecorthus.sparkdlc.client.compat.mapcontent.minigame;

import java.util.Map;

/**
 * The type-to-view dispatch table of the eighteen map minigames. The three original kinds keep
 * their original rendering inside the screen and are absent here on purpose. / 十八种地图小游戏的
 * 类型-视图分发表。原三种保留屏幕内的原始渲染，有意不出现在这里。
 */
public final class MinigameViews {
    private static final Map<String, MinigameView> VIEWS = Map.ofEntries(
            Map.entry("lockpick", new LockpickView()),
            Map.entry("break_jar", new BreakJarView()),
            Map.entry("play_music", new PlayMusicView()),
            Map.entry("box_sort", new BoxSortView()),
            Map.entry("item_checklist", new ItemChecklistView()),
            Map.entry("link_match", new LinkMatchView()),
            Map.entry("mix_drink", new MixDrinkView()),
            Map.entry("memory_match", new MemoryMatchView()),
            Map.entry("maze", new MazeView()),
            Map.entry("lights_out", new LightsOutView()),
            Map.entry("make_change", new MakeChangeView()),
            Map.entry("clean_debris", new CleanDebrisView()),
            Map.entry("mouse_whack", new MouseWhackView()),
            Map.entry("pipe_bird", new PipeBirdView()),
            Map.entry("signal_calibration", new SignalCalibrationView()),
            Map.entry("swipe_card", new SwipeCardView()),
            Map.entry("slice_food", new SliceFoodView()),
            Map.entry("puzzle", new SlidePuzzleView()));

    private MinigameViews() { }

    public static MinigameView of(String type) {
        return VIEWS.get(type);
    }
}
