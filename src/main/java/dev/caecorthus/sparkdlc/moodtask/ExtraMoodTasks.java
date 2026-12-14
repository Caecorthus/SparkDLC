package dev.caecorthus.sparkdlc.moodtask;

import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BiPredicate;
import dev.doctor4t.wathe.cca.PlayerMoodComponent;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Predicate;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.random.Random;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Owns the eight StarRailExpress mood tasks SparkDLC appends to Wathe's {@code PlayerMoodComponent.Task}, after Wathe's
 * four. As real Wathe tasks they drain sanity while pending, pay Wathe's sanity on completion, fire
 * {@code TaskComplete} for every role listener and show on Wathe's HUD with no further code. A map hands out the ones
 * whose switch is on: off until its map editor switches them on, except on a map converted from StarRailExpress,
 * where they start on as in that mod, see {@code MapTaskConfiguration.TaskType#optIn}.
 * <p>
 * Initialization contract (as for the native Wathe factions): {@link #install} runs exactly once, from
 * {@code MoodTaskEnumExtensionMixin} at the TAIL of {@code Task.<clinit>}; this class's static initializer never
 * touches {@code Task}, and every reader first forces {@code Task} to initialize.
 * <p>
 * Code that means "Wathe's own four tasks" (role mechanics built on exactly those: 夏目安安's purple tasks, the Bell
 * Ringer Echo, the Dual-Faced deal, the Planner's recommendation, NoellesRoles' Shadow Jester) uses {@link #builtIns()}
 * instead of {@code Task.values()}.
 * SparkDLC 追加到 Wathe {@code PlayerMoodComponent.Task}（位于 Wathe 的四种之后）的八种残月理智任务的持有者。它们是真正的
 * Wathe 任务：未完成时消耗理智、完成时按 Wathe 回复理智、对所有职业监听器触发 {@code TaskComplete}、显示在 Wathe 的 HUD 上，
 * 无需额外代码。地图只发放开关开启的那些：地图编辑器开启前保持关闭，但由残月转换来的地图与残月一样默认开启，
 * 见 {@code MapTaskConfiguration.TaskType#optIn}。
 * 初始化契约（与原生 Wathe 阵营相同）：{@link #install} 只在 {@code Task.<clinit>} 的 TAIL 由
 * {@code MoodTaskEnumExtensionMixin} 调用一次；本类的静态初始化绝不触碰 {@code Task}，所有读取方先强制 {@code Task} 初始化。
 * 表示“Wathe 自己的四种任务”的代码（建立在恰好这四种之上的职业机制：夏目安安的紫色任务、敲钟人回响、双面人的发牌、
 * 规划大师的推荐、NoellesRoles 的影小丑）使用 {@link #builtIns()} 而不是 {@code Task.values()}。
 */
public final class ExtraMoodTasks {
    // Its own logger: install runs inside Task.<clinit>, which must not initialize the mod's main class.
    // 独立的 logger：install 在 Task.<clinit> 内运行，不得因此初始化模组主类。
    private static final Logger LOGGER = LoggerFactory.getLogger("SparkDLC/ExtraMoodTasks");
    private static final List<BiPredicate<ServerPlayerEntity, ExtraMoodTaskKind>> BARS = new CopyOnWriteArrayList<>();
    private static final ExtraMoodTaskKind[] KINDS = ExtraMoodTaskKind.values();
    // Null until install. 安装前为 null。
    private static volatile PlayerMoodComponent.Task @Nullable [] appended;
    private static volatile PlayerMoodComponent.Task @Nullable [] builtIns;

    private ExtraMoodTasks() {
    }

    /** The {@code setFunction} each appended constant is built with. / 每个追加常量构造时使用的 {@code setFunction}。 */
    public static Function<NbtCompound, PlayerMoodComponent.TrainTask> setFunction(ExtraMoodTaskKind kind) {
        return nbt -> ExtraTrainTask.fromNbt(kind, nbt);
    }

    /**
     * Records the appended constants and returns the new {@code Task.$VALUES}: {@code original} followed by
     * {@code created}, where {@code created[i]} must be the constant of {@code ExtraMoodTaskKind.values()[i]} with
     * ordinal {@code original.length + i}. 记录追加的常量并返回新的 {@code Task.$VALUES}。
     *
     * @throws IllegalStateException when called twice or when a constant does not match its kind / 重复调用或常量不符时
     */
    public static synchronized PlayerMoodComponent.Task[] install(PlayerMoodComponent.Task[] original,
                                                                  PlayerMoodComponent.Task[] created) {
        if (appended != null) {
            throw new IllegalStateException("Extra mood tasks were already installed");
        }
        if (created.length != KINDS.length) {
            throw new IllegalStateException("Expected " + KINDS.length + " extra mood tasks, got " + created.length);
        }
        PlayerMoodComponent.Task[] extended = new PlayerMoodComponent.Task[original.length + created.length];
        System.arraycopy(original, 0, extended, 0, original.length);
        for (int i = 0; i < created.length; i++) {
            PlayerMoodComponent.Task constant = created[i];
            int ordinal = original.length + i;
            if (constant == null || !constant.name().equals(KINDS[i].constantName()) || constant.ordinal() != ordinal) {
                throw new IllegalStateException("Extra mood task " + KINDS[i].constantName() + " must have ordinal "
                        + ordinal + ", got " + constant);
            }
            extended[ordinal] = constant;
        }
        builtIns = original.clone();
        appended = created.clone();
        LOGGER.info("SparkDLC appended {} StarRailExpress mood tasks to Wathe's Task after its {} built-ins. "
                + "已追加残月理智任务。", created.length, original.length);
        return extended;
    }

    private static PlayerMoodComponent.Task[] appended() {
        PlayerMoodComponent.Task ignored = PlayerMoodComponent.Task.SLEEP; // forces Task.<clinit>, hence install
        PlayerMoodComponent.Task[] current = appended;
        if (current == null) {
            throw new IllegalStateException("Wathe's Task enum was not extended");
        }
        return current;
    }

    /** The appended Wathe constant of {@code kind}. / {@code kind} 对应的追加常量。 */
    public static PlayerMoodComponent.Task task(ExtraMoodTaskKind kind) {
        return appended()[kind.ordinal()];
    }

    /** The kind of an appended constant, or null for Wathe's own (and anything else). / 追加常量的种类，其余为 null。 */
    public static @Nullable ExtraMoodTaskKind kind(@Nullable PlayerMoodComponent.Task task) {
        if (task == null) {
            return null;
        }
        PlayerMoodComponent.Task[] current = appended();
        int index = task.ordinal() - builtIns().length;
        return index >= 0 && index < current.length && current[index] == task ? KINDS[index] : null;
    }

    public static boolean isExtra(@Nullable PlayerMoodComponent.Task task) {
        return kind(task) != null;
    }

    /**
     * Wathe's own four tasks, in ordinal order. The returned array is a copy the caller may keep.
     * Wathe 自己的四种任务，按序号排列。返回的是副本，调用方可以保留。
     */
    public static PlayerMoodComponent.Task[] builtIns() {
        appended();
        return builtIns.clone();
    }

    /** {@code values} without the appended constants. / 去掉追加常量后的 {@code values}。 */
    public static PlayerMoodComponent.Task[] withoutExtras(PlayerMoodComponent.Task[] values) {
        List<PlayerMoodComponent.Task> kept = new ArrayList<>(values.length);
        for (PlayerMoodComponent.Task task : values) {
            if (!isExtra(task)) {
                kept.add(task);
            }
        }
        return kept.toArray(PlayerMoodComponent.Task[]::new);
    }

    /**
     * Registers a rule that bars some appended tasks from a player (a role that cannot use the fixture, say). Called
     * once from the owning feature's registration; the rules are read on the server thread.
     * 注册一条规则，禁止向某名玩家发放部分追加任务（例如无法使用相应设施的职业）。由所属功能在注册时调用一次；规则在
     * 服务端线程读取。
     */
    public static void registerBar(BiPredicate<ServerPlayerEntity, ExtraMoodTaskKind> rule) {
        BARS.add(rule);
    }

    /**
     * Whether {@code player} can be dealt or keep {@code task}: Wathe's own tasks always, an appended one unless a
     * registered rule bars it. / {@code player} 能否被发放或保留 {@code task}：Wathe 自己的任务总是可以，追加任务除非被已注册的
     * 规则禁止。
     */
    public static boolean performable(ServerPlayerEntity player, PlayerMoodComponent.Task task) {
        ExtraMoodTaskKind kind = kind(task);
        if (kind == null) {
            return true;
        }
        for (BiPredicate<ServerPlayerEntity, ExtraMoodTaskKind> rule : BARS) {
            if (rule.test(player, kind)) {
                return false;
            }
        }
        return true;
    }

    /** A fresh task of an appended constant, or null for anything else. / 追加常量的新任务，其余为 null。 */
    public static @Nullable PlayerMoodComponent.TrainTask create(PlayerMoodComponent.Task task) {
        ExtraMoodTaskKind kind = kind(task);
        return kind == null ? null : new ExtraTrainTask(kind);
    }

    /**
     * The hand-out after Wathe picked {@code nativePick} from its own enabled, absent tasks. Wathe draws one task with
     * the weight {@code 1 / timesGotten} each; this widens that draw to the appended tasks the map enables without
     * changing a single odd: with {@code W} the native weight and {@code E} the appended one, an appended task wins
     * with probability {@code E / (W + E)} and is then chosen by its own weight, otherwise Wathe's pick stands — so
     * every candidate ends up with exactly {@code weight / (W + E)}. A null native pick with no appended candidate
     * stays null ("nothing to hand out").
     * Wathe 已从其自身已启用且未持有的任务中抽出 {@code nativePick} 之后的发放。Wathe 每项按 {@code 1 / timesGotten} 加权
     * 抽一项；这里把该抽签扩展到地图启用的追加任务而不改变任何概率：原生权重和为 {@code W}、追加权重和为 {@code E} 时，
     * 追加任务以 {@code E / (W + E)} 的概率胜出再按各自权重选出，否则保留 Wathe 的选择——每个候选最终的概率恰为
     * {@code 权重 / (W + E)}。原生选择为 null 且没有追加候选时保持 null（“这次不发任务”）。
     */
    public static @Nullable PlayerMoodComponent.TrainTask widenDraw(ServerPlayerEntity player,
                                                                    Map<PlayerMoodComponent.Task, PlayerMoodComponent.TrainTask> tasks,
                                                                    Map<PlayerMoodComponent.Task, Integer> timesGotten,
                                                                    Predicate<PlayerMoodComponent.Task> enabled,
                                                                    @Nullable PlayerMoodComponent.TrainTask nativePick) {
        float nativeWeight = 0.0F;
        for (PlayerMoodComponent.Task task : builtIns()) {
            if (!tasks.containsKey(task) && enabled.test(task)) {
                nativeWeight += weight(timesGotten, task);
            }
        }
        float extraWeight = 0.0F;
        for (PlayerMoodComponent.Task task : appended()) {
            if (!tasks.containsKey(task) && enabled.test(task)) {
                extraWeight += weight(timesGotten, task);
            }
        }
        if (extraWeight <= 0.0F) {
            return nativePick;
        }
        Random random = player.getRandom();
        float roll = random.nextFloat() * (nativeWeight + extraWeight);
        if (roll >= extraWeight && nativePick != null) {
            return nativePick;
        }
        float pick = random.nextFloat() * extraWeight;
        PlayerMoodComponent.Task chosen = null;
        for (PlayerMoodComponent.Task task : appended()) {
            if (tasks.containsKey(task) || !enabled.test(task)) {
                continue;
            }
            chosen = task;
            pick -= weight(timesGotten, task);
            if (pick < 0.0F) {
                break;
            }
        }
        return chosen == null ? nativePick : create(chosen);
    }

    private static float weight(Map<PlayerMoodComponent.Task, Integer> timesGotten, PlayerMoodComponent.Task task) {
        return 1.0F / Math.max(1, timesGotten.getOrDefault(task, 1));
    }

    /**
     * A note block was played by {@code player}: counts down their pending note-block task, if any.
     * {@code player} 弹奏了音符盒：若有未完成的音符盒任务则减一。
     */
    public static void onNotePlayed(ServerPlayerEntity player) {
        PlayerMoodComponent mood = PlayerMoodComponent.KEY.get(player);
        if (mood.tasks.get(task(ExtraMoodTaskKind.NOTE_BLOCK)) instanceof ExtraTrainTask noteTask) {
            noteTask.notePlayed();
        }
    }
}
