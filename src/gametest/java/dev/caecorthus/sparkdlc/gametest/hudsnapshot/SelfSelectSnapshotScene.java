package dev.caecorthus.sparkdlc.gametest.hudsnapshot;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.caecorthus.sparkdlc.gamemode.selfselect.SelfSelectComponent.Seat;
import dev.caecorthus.sparkdlc.gamemode.selfselect.SelfSelectEmote;
import dev.caecorthus.sparkdlc.gamemode.selfselect.SelfSelectEmoteC2SPayload;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheRoles;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.util.Identifier;
import org.agmas.noellesroles.Noellesroles;
import org.lwjgl.glfw.GLFW;

/**
 * One scene of {@code ./gradlew runHudSnapshot -PhudSnapshotMode=selfselect}: the opening screen of a self-select
 * round ({@code client.gamemode.selfselect.SelfSelectScreen}) as the real client shows it for one seat and phase.
 * Every scene is the same round of twelve ({@code Tables.ROUND}: three killers, three of the Witch faction, two of
 * Team Jiahao, the Undercover and three passengers), in which the local player takes the place of one stand-in with
 * the role the scene deals them ({@link #dealt}); {@code ss_killer_long_list} deals eight killers instead. The integrated server runs a real opening over that table ({@link SelfSelectSnapshotStage}), so
 * the offers, the faction roster, the lottery and the Undercover's list are what the mod computes; the scene only
 * says who picks what, which row the local player reads ({@link #reads}, arrow-down presses on the screen), what is
 * said in the faction chat, which emotes are sent, who is talking and whether the picks are closed.
 * Each scene is shot at GUI scale 3 (427x240) and again at
 * 2 ({@code <name>@2}, 640x360): {@link Shot}. {@code -PhudSnapshotCases=a,b} picks shots by file name.
 * <p>
 * {@code ./gradlew runHudSnapshot -PhudSnapshotMode=selfselect} 的一个场景：真实客户端为某个分组、某个阶段显示的自选局开局界面
 * （{@code client.gamemode.selfselect.SelfSelectScreen}）。所有场景都是同一局十二人（{@code Tables.ROUND}：三名杀手、三名魔女阵营、
 * 两名嘉豪阵营、卧底与三名乘客），本地玩家顶替其中一名替身，拿到场景发给他的身份（{@link #dealt}）；
 * {@code ss_killer_long_list} 则改为发出八名杀手。内置服务器在这一桌上运行一次真实的开局阶段（{@link SelfSelectSnapshotStage}），
 * 因此可选名单、阵营名单、抽签与卧底看到的名单都是模组算出来的；场景只规定谁选什么、本地玩家阅读哪一行（{@link #reads}，
 * 即在界面上按几次方向键下）、阵营聊天里说了什么、发了哪些表情、谁开着麦，以及选择是否截止。每个场景在 GUI 缩放 3（427x240）下拍一次，缩放 2
 * （{@code <名字>@2}，640x360）下再拍一次：{@link Shot}。{@code -PhudSnapshotCases=a,b} 按文件名选取。
 */
enum SelfSelectSnapshotScene {
    /**
     * A killer while picks are open: the offer (special roles, the blank 杀手 last), the second role being read,
     * nothing picked. / 选择开放期间的杀手：可选名单（特殊身份，白板“杀手”在最后），正在阅读第二个身份，尚未选择。
     */
    KILLER_CHOOSE(scene("ss_killer_choose", Seat.KILLER, true, () -> WatheRoles.KILLER, "Rook77").reads(1)),
    /**
     * The same, after Enter on the role being read: the pick went to the server as the client's own packet and came
     * back as the picked row and disabled button.
     * 同上，但已在所读身份上按下回车：选择以客户端自己的数据包发给服务端，回传后标记已选的行并禁用按钮。
     */
    KILLER_PICKED(scene("ss_killer_picked", Seat.KILLER, true, () -> WatheRoles.KILLER, "Rook77").reads(1)
            .picksByEnter()),
    /** Two numbers want the same special. Only their emotes appear in the log.
     * 两个编号想选同一个特殊身份，聊天框里只有表情。 */
    KILLER_EMOTES(scene("ss_killer_emotes", Seat.KILLER, true, () -> WatheRoles.KILLER, "Rook77")
            .reads(1).picksByEnter().otherPicks("Vex_", 1).otherPicks("Kestrel", 0)
            .asksFor("Vex_", 1)
            .emotes("Kestrel", SelfSelectEmote.AGREE)
            .emotes("Vex_", SelfSelectEmote.THANKS)),
    /** B while reading the second option. / 阅读第二个选项时按 B。 */
    EMOTE_PICKER(scene("ss_emote_picker", Seat.KILLER, true, () -> WatheRoles.KILLER, "Rook77").reads(1)),
    /** Enter in the picker sends “Let me pick” for that row. Shoot the server echo in flight.
     * 表情面板里按回车为当前行发出“请让我选”，拍下服务端回传的表情弹出时的画面。 */
    EMOTE_POP(scene("ss_emote_pop", Seat.KILLER, true, () -> WatheRoles.KILLER, "Rook77").reads(1)),
    /** The locked Ninja can read a request by role even without an offer.
     * 锁定的忍者没有可选名单，仍能看到表情点名的身份。 */
    LOCKED_KILLER(scene("ss_locked_killer", Seat.KILLER, false, SparkDlcRoles::ninja, "Rook77")
            .locked().otherPicks("Vex_", 0)
            .asksFor("Vex_", 0)
            .emotes("Kestrel", SelfSelectEmote.SUPPORT)),
    /**
     * Eight killers, so twelve roles are offered: the list scrolls at 427x240, read down to the blank role at its
     * end. / 八名杀手，因此有十二个可选身份：列表在 427x240 下需要滚动，一直读到末尾的白板身份。
     */
    KILLER_LONG_LIST(scene("ss_killer_long_list", Seat.KILLER, true, () -> WatheRoles.KILLER, null)
            .others(Tables.eightKillers()).reads(99)),
    /**
     * The Witch faction while picks are open: two mates (one wants the Grand Witch, one has not picked), four chat
     * lines from the three of them, a role reached by promotion being read, nothing picked.
     * 选择开放期间的魔女阵营：两名同伴（一人想选大魔女，一人还没选），三人共四行聊天，正在阅读一个需要晋升的身份，尚未选择。
     */
    WITCH_CHOOSE(scene("ss_witch_choose", Seat.WITCH, true, SparkDlcRoles::bewitched, "Nocturne").reads(1)
            .otherPicks("Lumi", 0)
            .says("Lumi", "我选大魔女，你们别抢")
            .says(null, "行，我看看第二个怎么玩")
            .says("Mochi", "我还在看指南，等我一下")
            .says("Lumi", "快点选，只有二十秒，没选的话会随机分到一个身份")),
    /**
     * Two witches want the same role. The local player is still reading another row after picking.
     * 两名魔女想选同一身份。本地玩家选好后仍在阅读另一行。
     */
    WITCH_SHARED_PICK(scene("ss_witch_shared_pick", Seat.WITCH, true, SparkDlcRoles::bewitched, "Nocturne")
            .reads(2).picksOnServer(1).otherPicks("Mochi", 1).otherPicks("Lumi", 0)
            .says("Mochi", "你也选了第二个？")
            .says(null, "嗯，我再看看第三个")),
    /** Lumi and the local player are talking. Text and emotes share one timeline.
     * Lumi 和本地玩家在开麦。文字与表情按到达顺序混排。 */
    WITCH_TALKERS(scene("ss_witch_talkers", Seat.WITCH, true, SparkDlcRoles::bewitched, "Nocturne")
            .reads(1).otherPicks("Lumi", 0)
            .says("Lumi", "我选大魔女")
            .emotes("Mochi", SelfSelectEmote.AGREE)
            .says(null, "那我选第二个")
            .emotes("Lumi", SelfSelectEmote.THANKS)),
    /** Team Jiahao while picks are open: one mate, nobody has picked, the chat empty. / 选择开放期间的嘉豪阵营：一名同伴，无人选择，聊天为空。 */
    JIAHAO_CHOOSE(scene("ss_jiahao_choose", Seat.JIAHAO, true, SparkDlcRoles::insider, "Tofu233")),
    /** A passenger who only reads: the Medium's guide, and two trait rows under it. / 只阅读的乘客：通灵师的指南，其下有两个词条行。 */
    VIEWER_CIVILIAN(scene("ss_viewer_civilian", Seat.VIEWER, false, SparkDlcRoles::medium, "Pebble")
            .traits("cautious", "task_master")),
    /** The same passenger reading the first trait. / 同一名乘客，正在阅读第一个词条。 */
    VIEWER_TRAIT(scene("ss_viewer_trait", Seat.VIEWER, false, SparkDlcRoles::medium, "Pebble")
            .traits("cautious", "task_master").reads(1)),
    /** The Undercover: its own role, and the roles the killers pick from. / 卧底：自己的身份，以及杀手可选的身份。 */
    VIEWER_UNDERCOVER(scene("ss_viewer_undercover", Seat.VIEWER, false, () -> Noellesroles.UNDERCOVER, "Basil")),
    /** Reading the killers' offer leaves the Undercover's own role intact. / 卧底翻看杀手可选身份，自己的身份不变。 */
    UNDERCOVER_GUIDE(scene("ss_undercover_guide", Seat.VIEWER, false, () -> Noellesroles.UNDERCOVER, "Basil").reads(1)),
    /**
     * Picks closed, a witch who got the special accomplice she picked: the role, the 魔化使 she starts as with its
     * note, her trait, the mates' final roles and the chat of the choosing phase.
     * 选择已截止，魔女拿到了自己选的特殊共犯：该身份、开局时的魔化使及其说明、她的词条、同伴的最终身份，以及选择阶段的聊天。
     */
    READING_WON(scene("ss_reading_won", Seat.WITCH, true, SparkDlcRoles::bewitched, "Nocturne").reads(1)
            .picksOnServer(1).traits("childish")
            .otherPicks("Lumi", 0)
            .says("Lumi", "我选大魔女，你们别抢")
            .says(null, "那我拿第二个")
            .draws(false)),
    /**
     * Picks closed, a killer who picked the same role as another killer, lost the lottery and was drawn another role
     * (the seed is searched until the local player loses).
     * 选择已截止，杀手与另一名杀手选了同一个身份，没抽中，被抽到另一个身份（会搜索种子直到本地玩家没抽中）。
     */
    READING_LOST(scene("ss_reading_lost", Seat.KILLER, true, () -> WatheRoles.KILLER, "Rook77")
            .picksOnServer(0).otherPicks("Vex_", 0).draws(true)),
    /** Team Jiahao after the draw, with no local pick. / 嘉豪阵营抽签后，本地玩家没有选。 */
    READING_RANDOM(scene("ss_reading_random", Seat.JIAHAO, true, SparkDlcRoles::insider, "Tofu233")
            .otherPicks("HaoGe", 0).draws(false)),
    /**
     * A member of the Witch faction an admin decided for (dealt the Grand Witch): the faction roster and chat, the
     * dealt role's guide from the first tick, and nothing to pick.
     * 管理员已替其决定的魔女阵营成员（发到大魔女）：阵营名单与聊天，从第一刻起就是发到身份的指南，没有可选的东西。
     */
    LOCKED_MEMBER(scene("ss_locked_member", Seat.WITCH, false, SparkDlcRoles::grandWitch, "Lumi").locked()
            .otherPicks("Nocturne", 0)
            .says("Nocturne", "大魔女已经定好了？")
            .says(null, "对，我这局不用选")
            .says("Mochi", "那我拿个能打的"));

    /**
     * A stand-in passenger: its name, the role it is dealt, and the offered role it picks as the opening begins (an
     * index into its group's offer, -1 for none).
     * 一名替身乘客：名字、发到的身份，以及开局阶段开始时所选的可选身份（其分组可选名单的下标，-1 表示不选）。
     */
    record Other(String name, Supplier<Role> dealt, int pick) {
    }

    /** One faction line in send order. A null speaker is the local player. / 按发送顺序排列的一行阵营消息，发言者为 null 表示本地玩家。 */
    sealed interface Line {
        String speaker();
    }

    record Words(String speaker, String text) implements Line {
    }

    record Signal(String speaker, SelfSelectEmoteC2SPayload packet) implements Line {
    }

    /**
     * One picture: a scene at a GUI scale. The file is {@code <scene>} at scale {@link HudSnapshotRunDirectory#GUI_SCALE}
     * and {@code <scene>@<scale>} otherwise, as for the inventory cases.
     * 一张图片：某个 GUI 缩放下的一个场景。缩放为 {@link HudSnapshotRunDirectory#GUI_SCALE} 时文件名为 {@code <场景>}，否则为
     * {@code <场景>@<缩放>}，与背包用例相同。
     */
    record Shot(SelfSelectSnapshotScene scene, int guiScale) {
        String fileName() {
            return guiScale == HudSnapshotRunDirectory.GUI_SCALE ? scene.fileName : scene.fileName + "@" + guiScale;
        }

        /**
         * The local player's state in the harness's fake round, which the black opening screen covers: a civilian
         * with full health, no tasks and nothing in the inventory. As an inventory case, so the GUI scale means a
         * scaled size of the 1280x720 window (427x240 at 3, 640x360 at 2) on any display density.
         * 本地玩家在本工具伪造对局中的状态（被全黑的开局界面盖住）：满血、无任务、背包为空的平民。作为背包用例，因此 GUI 缩放在
         * 任何显示密度下都指 1280x720 窗口的缩放后尺寸（3 时 427x240，2 时 640x360）。
         */
        HudSnapshotCase hudCase() {
            HudSnapshotCase plain = HudSnapshotCase.plain(fileName(), WatheRoles.CIVILIAN);
            return new HudSnapshotCase(fileName(), plain.role(), plain.mood(), plain.tasks(), plain.healthMode(),
                    plain.health(), plain.psycho(), HudSnapshotInventory.builder().build(), guiScale,
                    plain.conditions());
        }
    }

    /** How the local player's pick is made, if at all. / 本地玩家的选择以何种方式做出（如果有）。 */
    enum Pick {
        /** Nothing is picked. / 不选。 */
        NONE,
        /**
         * Enter on the opening screen, on the row being read: the client's own pick packet.
         * 在开局界面上对所读的行按回车：客户端自己的选择数据包。
         */
        ENTER,
        /**
         * Taken by the server as it takes a client's pick (a seat with a chat has Enter as its chat key).
         * 由服务端按接收客户端选择的方式记录（有聊天的分组里回车是聊天键）。
         */
        SERVER
    }

    /** GUI scales every scene is shot at, in shooting order. / 每个场景拍摄所用的 GUI 缩放，按拍摄顺序。 */
    private static final int[] GUI_SCALES = {HudSnapshotRunDirectory.GUI_SCALE, 2};

    /**
     * The round of every scene but {@code ss_killer_long_list}, in the order of the ready list after the local
     * player: twelve players with the one the local player replaces.
     * 除 {@code ss_killer_long_list} 外每个场景的对局，按本地玩家之后的就绪名单顺序：连同被本地玩家顶替的那一名共十二人。
     */
    private static final class Tables {
        static final List<Other> ROUND = List.of(
                new Other("Rook77", () -> WatheRoles.KILLER, -1),
                new Other("Vex_", () -> WatheRoles.KILLER, -1),
                new Other("Kestrel", () -> WatheRoles.KILLER, -1),
                new Other("Lumi", SparkDlcRoles::grandWitch, -1),
                new Other("Nocturne", SparkDlcRoles::bewitched, -1),
                new Other("Mochi", SparkDlcRoles::bewitched, -1),
                new Other("HaoGe", () -> Noellesroles.CORRUPT_COP, -1),
                new Other("Tofu233", SparkDlcRoles::insider, -1),
                new Other("Basil", () -> Noellesroles.UNDERCOVER, -1),
                new Other("Pebble", SparkDlcRoles::medium, -1),
                new Other("Juniper", () -> WatheRoles.CIVILIAN, -1),
                new Other("Orca_", () -> WatheRoles.CIVILIAN, -1));

        /** Seven more killers and four passengers beside the local player. / 本地玩家之外另有七名杀手与四名乘客。 */
        static List<Other> eightKillers() {
            List<Other> others = new ArrayList<>();
            for (String name : List.of("Rook77", "Vex_", "Kestrel", "Lumi", "Nocturne", "Mochi", "HaoGe")) {
                others.add(new Other(name, () -> WatheRoles.KILLER, -1));
            }
            for (String name : List.of("Pebble", "Juniper", "Orca_", "Basil")) {
                others.add(new Other(name, () -> WatheRoles.CIVILIAN, -1));
            }
            return others;
        }
    }

    /** The collected parameters of a scene. / 汇集一个场景的各项参数。 */
    private static final class Setup {
        private final String fileName;
        private final Seat seat;
        private final boolean picks;
        private final Supplier<Role> dealt;
        private List<Other> others;
        private final List<Identifier> traits = new ArrayList<>();
        private final List<Line> chat = new ArrayList<>();
        private boolean locked;
        private int reads;
        private Pick pick = Pick.NONE;
        private int pickIndex = -1;
        private boolean draws;
        private boolean loses;

        Setup(String fileName, Seat seat, boolean picks, Supplier<Role> dealt, String replaces) {
            this.fileName = fileName;
            this.seat = seat;
            this.picks = picks;
            this.dealt = dealt;
            List<Other> round = new ArrayList<>(Tables.ROUND);
            if (replaces != null && !round.removeIf(other -> other.name().equals(replaces))) {
                throw new IllegalArgumentException(fileName + ": no stand-in '" + replaces + "' in the round");
            }
            this.others = round;
        }

        Setup others(List<Other> table) {
            others = new ArrayList<>(table);
            return this;
        }

        Setup traits(String... paths) {
            for (String path : paths) {
                traits.add(SparkDLC.id(path));
            }
            return this;
        }

        Setup locked() {
            locked = true;
            return this;
        }

        Setup reads(int rows) {
            reads = rows;
            return this;
        }

        Setup picksByEnter() {
            pick = Pick.ENTER;
            return this;
        }

        Setup picksOnServer(int index) {
            pick = Pick.SERVER;
            pickIndex = index;
            return this;
        }

        Setup otherPicks(String name, int index) {
            for (int i = 0; i < others.size(); i++) {
                if (others.get(i).name().equals(name)) {
                    others.set(i, new Other(name, others.get(i).dealt(), index));
                    return this;
                }
            }
            throw new IllegalArgumentException(fileName + ": no stand-in '" + name + "' at the table");
        }

        Setup says(String speaker, String text) {
            return line(new Words(speaker, text));
        }

        Setup asksFor(String speaker, int option) {
            return line(new Signal(speaker, new SelfSelectEmoteC2SPayload(SelfSelectEmote.LET_ME_PICK.id(), option)));
        }

        Setup emotes(String speaker, SelfSelectEmote emote) {
            return line(new Signal(speaker, new SelfSelectEmoteC2SPayload(emote.id(), SelfSelectEmoteC2SPayload.NO_OPTION)));
        }

        private Setup line(Line line) {
            String speaker = line.speaker();
            if (speaker != null && others.stream().noneMatch(other -> other.name().equals(speaker))) {
                throw new IllegalArgumentException(fileName + ": no stand-in '" + speaker + "' at the table");
            }
            chat.add(line);
            return this;
        }

        Setup draws(boolean localLoses) {
            draws = true;
            loses = localLoses;
            return this;
        }
    }

    private static Setup scene(String fileName, Seat seat, boolean picks, Supplier<Role> dealt, String replaces) {
        return new Setup(fileName, seat, picks, dealt, replaces);
    }

    private final String fileName;
    private final Seat seat;
    private final boolean picks;
    private final Supplier<Role> dealt;
    private final List<Other> others;
    private final List<Identifier> traits;
    private final List<Line> chat;
    private final boolean locked;
    private final int reads;
    private final Pick pick;
    private final int pickIndex;
    private final boolean draws;
    private final boolean loses;

    SelfSelectSnapshotScene(Setup setup) {
        this.fileName = setup.fileName;
        this.seat = setup.seat;
        this.picks = setup.picks;
        this.dealt = setup.dealt;
        this.others = List.copyOf(setup.others);
        this.traits = List.copyOf(setup.traits);
        this.chat = List.copyOf(setup.chat);
        this.locked = setup.locked;
        this.reads = setup.reads;
        this.pick = setup.pick;
        this.pickIndex = setup.pickIndex;
        this.draws = setup.draws;
        this.loses = setup.loses;
    }

    String fileName() {
        return fileName;
    }

    /** The seat the opening must give the local player; the stage fails the scene otherwise. / 开局阶段必须给本地玩家的分组；否则布置判该场景失败。 */
    Seat seat() {
        return seat;
    }

    /** Whether the local player must be a picker (offered something). / 本地玩家是否必须是自选者（收到了可选名单）。 */
    boolean picks() {
        return picks;
    }

    /** The role the local player is dealt. / 发给本地玩家的身份。 */
    Role dealt() {
        return dealt.get();
    }

    /** The stand-ins at the table, in the order of the ready list after the local player. / 桌上的替身，按本地玩家之后的就绪名单顺序。 */
    List<Other> others() {
        return others;
    }

    /** The local player's planned traits. / 为本地玩家规划的词条。 */
    List<Identifier> traits() {
        return traits;
    }

    /** The text and emote packets sent once the screen is open. / 界面打开之后发送的文字与表情包。 */
    List<Line> chat() {
        return chat;
    }

    /** Whether an admin decided for the local player, who then keeps the dealt role. / 管理员是否已替本地玩家决定（其保留发到的身份）。 */
    boolean locked() {
        return locked;
    }

    /**
     * How many times arrow-down is pressed on the open screen before anything else: the row being read. The screen
     * stays on its last row when asked for more.
     * 界面打开后、做其他事情之前按几次方向键下：即正在阅读的行。次数超出时界面停在最后一行。
     */
    int reads() {
        return reads;
    }

    Pick pick() {
        return pick;
    }

    /**
     * The option the local player's pick must be once made, given how many roles the group is offered: the row read
     * for {@link Pick#ENTER} (the first option is read as the screen opens), the scene's index for
     * {@link Pick#SERVER}, -1 for {@link Pick#NONE}.
     * 本地玩家的选择做出后必须是哪个选项（给定该分组可选身份的数量）：{@link Pick#ENTER} 为所读的行（界面打开时阅读第一个选项），
     * {@link Pick#SERVER} 为场景指定的下标，{@link Pick#NONE} 为 -1。
     */
    int pickIndex(int offered) {
        return switch (pick) {
            case NONE -> -1;
            case ENTER -> Math.min(reads, offered - 1);
            case SERVER -> pickIndex;
        };
    }

    /** Whether the picks are closed and the lottery run before the picture. / 拍摄前是否截止选择并抽签。 */
    boolean draws() {
        return draws;
    }

    /** Whether the lottery must leave the local player without the role they picked. / 抽签是否必须让本地玩家拿不到自己选的身份。 */
    boolean loses() {
        return loses;
    }

    /**
     * {@link #reads} arrow-down presses, then B for the picker shots, through the screen's own key handling.
     * 经由界面自己的按键处理按 {@link #reads} 次方向键下，表情面板的场景随后再按 B。
     */
    void read(Screen screen) {
        for (int i = 0; i < reads; i++) {
            press(screen, GLFW.GLFW_KEY_DOWN);
        }
        if (this == EMOTE_PICKER || this == EMOTE_POP) {
            press(screen, GLFW.GLFW_KEY_B);
        }
    }

    /** One key through the screen's own key handling: press, then release. / 经由界面自己的按键处理按一个键：按下再松开。 */
    static void press(Screen screen, int keyCode) {
        int scanCode = GLFW.glfwGetKeyScancode(keyCode);
        screen.keyPressed(keyCode, scanCode, 0);
        screen.keyReleased(keyCode, scanCode, 0);
    }

    /**
     * The shots named by a comma-separated list of file names, in the list's order; blank selects every scene at GUI
     * scale 3, then every scene at 2.
     * 逗号分隔的文件名列表所点名的图片，按列表顺序；留空则先选全部场景的 GUI 缩放 3，再选全部场景的缩放 2。
     */
    static List<Shot> select(String names) {
        Map<String, Shot> byName = new LinkedHashMap<>();
        for (int guiScale : GUI_SCALES) {
            for (SelfSelectSnapshotScene scene : values()) {
                Shot shot = new Shot(scene, guiScale);
                byName.put(shot.fileName(), shot);
            }
        }
        if (names == null || names.isBlank()) {
            return List.copyOf(byName.values());
        }
        List<Shot> selected = new ArrayList<>();
        for (String name : names.split(",")) {
            String trimmed = name.trim();
            if (trimmed.isEmpty()) {
                continue;
            }
            Shot shot = byName.get(trimmed);
            if (shot == null) {
                throw new IllegalArgumentException("unknown self-select scene '" + trimmed + "'; known scenes: "
                        + byName.keySet());
            }
            if (!selected.contains(shot)) {
                selected.add(shot);
            }
        }
        if (selected.isEmpty()) {
            throw new IllegalArgumentException("no self-select scene selected by '" + names + "'; known scenes: "
                    + byName.keySet());
        }
        return selected;
    }
}
