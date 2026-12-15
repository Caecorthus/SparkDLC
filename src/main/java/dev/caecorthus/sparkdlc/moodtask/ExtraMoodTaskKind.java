/*
 * Behavioral port of StarRailExpress's eight non-scene mood tasks (io.wifi.starrailexpress.cca.SREPlayerTaskComponent:
 * ReadBookTask, ExerciseTask, MeditateTask, BatheTask, ToiletTask, ChairTask, NoteBlockTask, BeAloneTask, with their
 * durations from io.wifi.starrailexpress.game.GameConstants), licensed GPL-3.0 by their authors;
 * original: https://github.com/catmoon-train/StarRailExpress (commit 3dba73fa6).
 */

package dev.caecorthus.sparkdlc.moodtask;

/**
 * The eight StarRailExpress mood tasks SparkDLC appends to Wathe's task enum, in the order of their ordinals after
 * Wathe's four. This enum is pure data and never touches Wathe's {@code Task} class, so the enum extension may read it
 * from inside {@code Task.<clinit>}. {@link #constantName()} is the appended Wathe constant, {@link #key} its task
 * name (the HUD line is {@code task.<key>}, the map editor row {@code tasks.<key>}) and {@link #amount} the ticks to
 * hold the condition, or for {@link #NOTE_BLOCK} the notes to play. The durations are StarRailExpress's.
 * SparkDLC 追加到 Wathe 任务枚举的八种残月理智任务，按其序号（位于 Wathe 的四种之后）排列。本枚举是纯数据，绝不触碰 Wathe 的
 * {@code Task} 类，因此枚举扩展可在 {@code Task.<clinit>} 内读取它。{@link #constantName()} 是追加的 Wathe 常量名，
 * {@link #key} 是任务名（HUD 行为 {@code task.<key>}，地图编辑器行为 {@code tasks.<key>}），{@link #amount} 是需保持条件的
 * 刻数，{@link #NOTE_BLOCK} 则为需弹奏的次数。时长取自残月。
 */
public enum ExtraMoodTaskKind {
    /** Read at a lectern: its book screen stays open. / 在讲台读书：讲台书本界面保持打开。 */
    READ_BOOK("read_book", 8 * 20, true),
    /** Run on the exercise floor: standing on black concrete. / 在锻炼地面上：站在黑色混凝土上。 */
    EXERCISE("exercise", 6 * 20, false),
    /** Crouch and keep still. / 蹲下并保持静止。 */
    MEDITATE("meditate", 10 * 20, false),
    /** In water or under a sprinkler. / 在水中或花洒下。 */
    BATHE("bathe", 10 * 20, false),
    /** Seated on a toilet. / 坐在马桶上。 */
    TOILET("toilet", 6 * 20, true),
    /** Seated on any seat (a toilet counts). / 坐在任意座位上（马桶也算）。 */
    CHAIR("chair", 8 * 20, true),
    /** Play a note block this many times. / 弹奏音符盒这么多次。 */
    NOTE_BLOCK("note_block", 10, true),
    /** No other living player within 4 blocks (3 vertically). / 4 格内（竖直 3 格）没有其他存活玩家。 */
    BE_ALONE("be_alone", 10 * 20, false);

    public final String key;
    public final int amount;
    /**
     * Done by using a block (right-clicking a lectern, a seat or a note block), not by where the player stands or what
     * they do. / 需要使用方块完成（右键讲台、座位或音符盒），而不是靠站位或动作。
     */
    public final boolean usesBlock;

    ExtraMoodTaskKind(String key, int amount, boolean usesBlock) {
        this.key = key;
        this.amount = amount;
        this.usesBlock = usesBlock;
    }

    /** The name of the Wathe {@code Task} constant appended for this kind. / 为此种类追加的 Wathe {@code Task} 常量名。 */
    public String constantName() {
        return name();
    }
}
