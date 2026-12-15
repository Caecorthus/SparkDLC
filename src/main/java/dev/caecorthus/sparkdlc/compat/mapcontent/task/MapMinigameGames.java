package dev.caecorthus.sparkdlc.compat.mapcontent.task;

import dev.caecorthus.sparkdlc.compat.mapcontent.task.games.*;

/**
 * The catalogue of playable challenge kinds: the three original ones plus the eighteen ids the
 * desert hotel and the sewers carry on their quest blocks. The ids are the map's own data strings
 * ({@code MinigameId} on {@code minigame_quest} entities); {@code memory_match} is additionally the
 * one kind the maps use as a sabotage trigger, which is why it is playable here but never dispatches
 * as a task from a sabotage-flagged point. A kind absent from this catalogue stays preserved world
 * data and refuses to open, exactly like an unknown id. / 可玩挑战目录：原有的三种加上沙漠旅馆与
 * 下水道任务方块携带的十八种 id。id 即地图自带的数据字符串（{@code minigame_quest} 实体上的
 * {@code MinigameId}）；{@code memory_match} 又是两张地图用作破坏触发器的一种，因此它在这里可玩，
 * 但从带破坏标记的点位上永不派发任务。目录之外的种类保持为原样存档数据并拒绝开启，与未知 id 相同。
 */
public final class MapMinigameGames {
    private MapMinigameGames() { }

    /** Instantiates the round logic of one kind, or null when the id is unknown. / 按种类实例化一局逻辑；id 未知时为 null。 */
    public static MapGameLogic create(String type, long seed, long started) {
        return switch (type) {
            case "math" -> new MathGame(seed, started);
            case "cooking" -> new CookingGame(seed, started);
            case "color_sort" -> new ColorSortGame(seed, started);
            case "lockpick" -> new LockpickGame(seed, started);
            case "break_jar" -> new BreakJarGame(seed, started);
            case "play_music" -> new PlayMusicGame(seed, started);
            case "box_sort" -> new BoxSortGame(seed, started);
            case "item_checklist" -> new ItemChecklistGame(seed, started);
            case "link_match" -> new LinkMatchGame(seed, started);
            case "mix_drink" -> new MixDrinkGame(seed, started);
            case "memory_match" -> new MemoryMatchGame(seed, started);
            case "maze" -> new MazeGame(seed, started);
            case "lights_out" -> new LightsOutGame(seed, started);
            case "make_change" -> new MakeChangeGame(seed, started);
            case "clean_debris" -> new CleanDebrisGame(seed, started);
            case "mouse_whack" -> new MouseWhackGame(seed, started);
            case "pipe_bird" -> new PipeBirdGame(seed, started);
            case "signal_calibration" -> new SignalCalibrationGame(seed, started);
            case "swipe_card" -> new SwipeCardGame(seed, started);
            case "slice_food" -> new SliceFoodGame(seed, started);
            case "puzzle" -> new SlidePuzzleGame(seed, started);
            default -> null;
        };
    }
}
