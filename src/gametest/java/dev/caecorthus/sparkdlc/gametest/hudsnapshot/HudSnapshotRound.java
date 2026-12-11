package dev.caecorthus.sparkdlc.gametest.hudsnapshot;

import dev.caecorthus.sparkdlc.component.WitchPlayerComponent;
import dev.caecorthus.sparkdlc.headset.HeadsetSlots;
import dev.caecorthus.sparkdlc.health.BodyDamageService;
import dev.caecorthus.sparkdlc.health.BodyHealthComponent;
import dev.caecorthus.sparkdlc.health.BodyHit;
import dev.caecorthus.sparkdlc.health.BodyPart;
import dev.caecorthus.sparkdlc.health.HealthModeComponent;
import dev.caecorthus.sparkdlc.health.condition.BodyConditionRules;
import dev.caecorthus.sparkdlc.health.condition.BodyConditionService;
import dev.caecorthus.sparkdlc.health.condition.BodyConditionWounds;
import dev.caecorthus.sparkdlc.health.condition.BodyConditions;
import dev.doctor4t.wathe.api.GameMode;
import dev.doctor4t.wathe.api.WatheGameModes;
import dev.doctor4t.wathe.api.WatheMapEffects;
import dev.doctor4t.wathe.cca.GameTimeComponent;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.MapVariablesWorldComponent;
import dev.doctor4t.wathe.cca.PlayerMoodComponent;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import dev.doctor4t.wathe.cca.PlayerPsychoComponent;
import dev.doctor4t.wathe.cca.TrainWorldComponent;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.util.ShopUtils;
import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.caecorthus.sparkdlc.role.killer.magician.MagicianPlayerComponent;
import dev.doctor4t.wathe.api.event.BuildShopEntries;
import dev.doctor4t.wathe.util.ShopEntry;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Random;
import java.util.UUID;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.block.Blocks;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;

/**
 * Server half of {@code ./gradlew runHudSnapshot}: puts the one player of the integrated server into a running murder
 * round without a map, by writing Wathe's own server-side state, which then reaches the client through Wathe's and
 * Cardinal Components' normal sync. Every method runs on the server thread.
 *
 * <p>What a real round start would do and this does not: no teleport to a map position, no train reset, no role
 * assignment, no items, no welcome packet. The player is only stood on the harness's own little stage. What would
 * end the fake round at once, and how it is kept from doing so, all inside this setup:</p>
 * <ul>
 * <li>Win checks ({@code MurderGameMode.tickServerGameLoop}: one civilian alone is a passenger win, one killer alone a
 * killer win, and SparkDLC's own mixins sit in the same method). The world's game mode is {@link #MAPLESS_MURDER}, an
 * unregistered game mode with the id {@code wathe:murder} and an empty server loop. The component syncs the id only,
 * so the client resolves it to Wathe's real murder game mode, which is what its HUD asks for.</li>
 * <li>"Fell out of the train" ({@code GameWorldComponent.serverTick} kills below the play area, whose default floor
 * is y 118): the play area is set to a box around the stage that reaches below the world.</li>
 * <li>Time-of-day forcing ({@code TrainWorldComponent.serverTick} for the Harpy Express map effects): the map effect
 * is the generic one.</li>
 * <li>Mood drain, new tasks and task completion ({@code PlayerMoodComponent.serverTick}): {@link #pin} rewrites the
 * mood before every tick so that the tick's own drain lands on the case's value, keeps the next-task timer far away,
 * and the tasks are ones that cannot complete here. A mood at or below -1 would be a mental-breakdown death; cases
 * stay above it.</li>
 * <li>A player without a role in a running round is made a spectator by {@code GameWorldComponent.serverTick}: the
 * round is switched on and the first role is given in the same server task.</li>
 * </ul>
 *
 * {@code ./gradlew runHudSnapshot} 的服务端部分：在没有地图的情况下，把内置服务器上唯一的玩家置入一局进行中的谋杀对局，做法是写入
 * Wathe 自己的服务端状态，再由 Wathe 与 Cardinal Components 的正常同步到达客户端。所有方法都在服务器线程上运行。
 *
 * <p>真实开局会做而这里不做的事：不传送到地图位置、不重置列车、不分配身份、不发物品、不发欢迎包。玩家只是被放到本工具
 * 自己搭的小台子上。会让假对局立刻结束的因素，以及在本布置内部如何阻止它们：</p>
 * <ul>
 * <li>胜负判定（{@code MurderGameMode.tickServerGameLoop}：只有一名平民即乘客胜利，只有一名杀手即杀手胜利，且 SparkDLC 自己的
 * mixin 也在同一方法里）。世界的游戏模式被设为 {@link #MAPLESS_MURDER}：一个未注册、id 为 {@code wathe:murder}、服务端循环为空的
 * 游戏模式。该组件只同步 id，因此客户端把它解析为 Wathe 真正的谋杀模式，而这正是其 HUD 所要求的。</li>
 * <li>“跌出列车”（{@code GameWorldComponent.serverTick} 会杀死低于游玩区域的玩家，其默认底面为 y 118）：游玩区域被设为围绕台子、
 * 一直延伸到世界底部以下的盒子。</li>
 * <li>强制昼夜时间（{@code TrainWorldComponent.serverTick} 对 Harpy Express 地图效果生效）：地图效果设为通用效果。</li>
 * <li>心情流失、新任务与任务完成（{@code PlayerMoodComponent.serverTick}）：{@link #pin} 在每个 tick 之前重写心情，使该 tick 自身的
 * 流失恰好落在用例的数值上，并让下一个任务的计时器保持在很远的未来；所用任务在这里无法完成。心情到达或低于 -1 会触发精神崩溃
 * 死亡；各用例都保持在其之上。</li>
 * <li>进行中的对局里没有身份的玩家会被 {@code GameWorldComponent.serverTick} 设为旁观者：因此在同一个服务器任务里开启对局并赋予
 * 第一个身份。</li>
 * </ul>
 */
final class HudSnapshotRound {
    /** Where the player stands: high in the void, far from anything generated. / 玩家站立处：虚空高处，远离任何生成物。 */
    static final BlockPos STAGE = new BlockPos(0, 100, 0);

    /** Noon, with the daylight cycle off (see the world's game rules). / 正午，昼夜循环已关闭（见世界的游戏规则）。 */
    private static final long NOON = 6000L;
    /** Long enough that no task timer and no weather change comes due. / 足够长，任务计时器与天气变化都不会到期。 */
    private static final int FAR_AWAY = Integer.MAX_VALUE / 2;
    /**
     * Ten minutes on the round clock: a plausible reading for the roles that are shown it, and far from running out.
     * 回合时钟上的十分钟：对能看到时钟的身份而言是合理的读数，且远不会耗尽。
     */
    private static final int ROUND_TICKS = 10 * 60 * 20;
    /**
     * How far above a positive case mood the synced value is held. Wathe's client tick drains its own copy between
     * two syncs, so what the HUD reads is always a drain or two below the server's value; with this headroom a case
     * mood of 0.87 is read as 0.871 to 0.872 and shows as 87% whether the HUD rounds or truncates. A full mood cannot
     * get it (Wathe clamps at 1), so with a task the client reads just under 1, as it does in a real round.
     * 同步值比正的用例心情高出多少。Wathe 的客户端 tick 会在两次同步之间自行扣减它的副本，因此 HUD 读到的值总比服务端低一两次流失量；
     * 有了这点余量，0.87 的用例心情会被读成 0.871 到 0.872，无论 HUD 四舍五入还是截断都显示 87%。满心情无法加余量（Wathe 限制在 1
     * 以内），因此带任务时客户端读到的值略低于 1，与真实对局一致。
     */
    private static final float MOOD_HEADROOM = 0.002f;
    /**
     * Body points of the sharp wound that starts a case's bleeding on one part: two tiers' worth plus 5, 75. With the
     * fixed {@code u} of {@link #HEAVY_ROLL_U} the bleed roll {@code floor(1.0 * 75 / 35 + 0.99)} is 3, heavy
     * bleeding; on a limb the fracture roll {@code u < 1 - exp(-0.3 * (75 - 5) / 30)}, about 0.50, fails, so fractures
     * come only from {@code BodyConditions.fracture}. The points only feed the roll: nothing is taken off the health.
     * 在一个部位上引发用例出血的锐器伤口的部位伤害点数：两级的点数再加 5，即 75。以 {@link #HEAVY_ROLL_U} 的固定 {@code u}，
     * 出血骰 {@code floor(1.0 * 75 / 35 + 0.99)} 为 3，即重度出血；在肢体上，骨折骰
     * {@code u < 1 - exp(-0.3 * (75 - 5) / 30)}（约 0.50）不成立，因此骨折只来自 {@code BodyConditions.fracture}。这些点数只
     * 用于掷骰，不从血量中扣除。
     */
    private static final int HEAVY_WOUND_POINTS = (int) (2 * BodyConditionRules.BLEED_POINTS_PER_TIER) + 5;
    private static final double HEAVY_ROLL_U = 0.99;

    /**
     * Stands in for Wathe's murder game mode on the server only: same id, nothing in the loop. It is never
     * registered, so {@code WatheGameModes.GAME_MODES} still maps the id to the real one on both sides.
     * 仅在服务端替代 Wathe 的谋杀模式：id 相同，循环为空。它从不注册，因此两端的 {@code WatheGameModes.GAME_MODES} 仍把该 id
     * 映射到真正的模式。
     */
    private static final GameMode MAPLESS_MURDER = new GameMode(WatheGameModes.MURDER_ID,
            WatheGameModes.MURDER.defaultStartTime, 1) {
        @Override
        public void tickServerGameLoop(ServerWorld world, GameWorldComponent game) {
        }

        @Override
        public void initializeGame(ServerWorld world, GameWorldComponent game, List<ServerPlayerEntity> players) {
        }
    };

    /*
     * Wathe keeps these two private and offers no setter that fits: setMood clamps to 1 (the pin needs one tick of
     * drain above the target) and nothing sets the task timer.
     * Wathe 把这两个字段设为私有，且没有合用的 setter：setMood 会限制在 1 以内（pin 需要比目标值高出一个 tick 的流失量），
     * 也没有任何方法能设置任务计时器。
     */
    private static final Field MOOD = privateField("mood");
    private static final Field NEXT_TASK_TIMER = privateField("nextTaskTimer");

    /** The case {@link #pin} holds in place; written and read on the server thread. / {@link #pin} 维持的用例；仅在服务器线程读写。 */
    private static HudSnapshotCase active;
    /** What {@link #pinMood} stored before the running tick, or NaN. / {@link #pinMood} 在当前 tick 之前写入的值；没有则为 NaN。 */
    private static float pinnedMood = Float.NaN;
    /** The mood one tick takes away in the active case, as last measured. / 当前用例中一个 tick 扣除的心情，取最近一次实测值。 */
    private static float drainPerTick;
    /** Why the fake round is no longer what it should be, for the client's report. / 假对局偏离预期的原因，供客户端报告。 */
    private static volatile String trouble;
    /**
     * Whether the player's side keeps it sedated, as of the end of the last server tick (see {@link #sedatedBySide()}).
     * 截至上一个服务器 tick 结束时，玩家所属的一方是否使其保持镇静（见 {@link #sedatedBySide()}）。
     */
    private static volatile boolean sedatedBySide;
    /**
     * Stand-in shop entries of the active case ({@link HudSnapshotInventory#extraShop}): written on the server thread
     * before the shop is initialised, read by {@link #appendStandInShop} on both threads (Wathe builds the entry list
     * on the server for the shop component and on the client for the screen).
     * 当前用例的替身商品数（{@link HudSnapshotInventory#extraShop}）：在初始化商店之前由服务器线程写入，由
     * {@link #appendStandInShop} 在两个线程上读取（Wathe 在服务端为商店组件、在客户端为界面各构建一次商品列表）。
     */
    private static volatile int standInShop;
    /** Items of the stand-in shop entries, one per entry, cycled. / 替身商品的物品，每个商品一个，循环使用。 */
    private static final Item[] STAND_IN_ITEMS = {Items.APPLE, Items.BREAD, Items.COOKIE, Items.CARROT, Items.POTATO,
            Items.BEETROOT, Items.MELON_SLICE, Items.PUMPKIN_PIE, Items.GOLDEN_APPLE, Items.COMPASS, Items.CLOCK,
            Items.MAP, Items.BOOK, Items.PAPER, Items.FEATHER, Items.STRING, Items.BONE, Items.ARROW, Items.SHEARS,
            Items.FLINT, Items.BUCKET, Items.LEAD, Items.NAME_TAG, Items.SADDLE, Items.BOWL, Items.STICK, Items.TORCH,
            Items.LANTERN, Items.BELL, Items.SPYGLASS};

    private HudSnapshotRound() {
    }

    /**
     * Wathe {@code BuildShopEntries} listener, registered by the harness only: appends the active case's stand-in
     * entries (prices 25..200, the three categories in turn) after the role's own, so purchase indexes of the role's
     * entries are unchanged. Nothing when the case asks for none.
     * Wathe {@code BuildShopEntries} 监听器，仅由本工具注册：在职业自身商品之后追加当前用例的替身商品（价格 25..200，三种类别轮换），
     * 职业自身商品的购买下标因此不变。用例不需要时不做任何事。
     */
    static void appendStandInShop(PlayerEntity player, BuildShopEntries.ShopContext context) {
        int count = standInShop;
        ShopEntry.Type[] types = ShopEntry.Type.values();
        for (int i = 0; i < count; i++) {
            context.addEntry(new ShopEntry(new ItemStack(STAND_IN_ITEMS[i % STAND_IN_ITEMS.length]), 25 * (1 + i % 8),
                    types[i % types.length]));
        }
    }

    static String trouble() {
        return trouble;
    }

    /**
     * Whether {@code BodyConditionService} keeps the player in its side's infinite {@code sparkdlc:sedation} (owner
     * 2026-12-04, {@code BodyConditions.isSedatedBySide}: the killers' effective faction or the Undercover, while the
     * body pool covers the player), as of the end of the last server tick. The killer cases get it from their role,
     * not from their conditions; the rule is asked here rather than restated per case, so the client's check follows it
     * if the owner changes it.
     * 截至上一个服务器 tick 结束时，{@code BodyConditionService} 是否让玩家保持其所属一方给予的无限
     * {@code sparkdlc:sedation}（所有者 2026-12-04，{@code BodyConditions.isSedatedBySide}：有效阵营为杀手或为卧底，且部位血量池
     * 覆盖该玩家）。杀手用例的镇静来自其身份而非伤病布置；这里直接询问规则而不是在每个用例里重述，因此规则若由所有者修改，
     * 客户端的检查会随之跟进。
     */
    static boolean sedatedBySide() {
        return sedatedBySide;
    }

    /**
     * Once per run, well before {@link #begin}: the stage. It is the harness's own and has nothing to do with a Wathe
     * map: an invisible floor at {@link #STAGE} and, unless the backdrop is the open sky, a plain wall that fills the
     * view to the north. The player is still far away (Wathe has moved the roleless newcomer into its default play
     * area), so the light engine finishes before any client is sent these chunks.
     * 每次运行一次，且远早于 {@link #begin}：搭台子。台子是本工具自己的，与 Wathe 地图无关：{@link #STAGE} 处一块不可见的地板，以及
     * （背景不是露天天空时）一面填满北向视野的纯色墙。此时玩家还在远处（Wathe 已把这个没有身份的新玩家移进它的默认游玩区域），
     * 因此光照引擎会在任何客户端收到这些区块之前完成计算。
     */
    static void buildStage(ServerWorld world, HudSnapshotBackdrop backdrop) {
        world.setTimeOfDay(NOON);
        world.setWeather(FAR_AWAY, 0, false, false);
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                world.setBlockState(STAGE.add(dx, -1, dz), Blocks.BARRIER.getDefaultState());
            }
        }
        if (backdrop.wall() != null) {
            // 3.5 blocks in front of the eyes and wider than any field of view. / 位于眼前 3.5 格，比任何视野都宽。
            for (int dx = -10; dx <= 10; dx++) {
                for (int dy = -8; dy <= 11; dy++) {
                    world.setBlockState(STAGE.add(dx, dy, -4), backdrop.wall().getDefaultState());
                }
            }
        }
    }

    /**
     * Once per run: the player onto the stage in adventure mode (Wathe made it a spectator on arrival), then the
     * round and the first case. Returns a line for the log.
     * 每次运行一次：把玩家以冒险模式放到台子上（Wathe 在其加入时已将其设为旁观者），然后是对局与第一个用例。返回一行日志。
     */
    static String begin(ServerPlayerEntity player, HudSnapshotBackdrop backdrop, HudSnapshotCase first, float yaw,
            float pitch) {
        ServerWorld world = player.getServerWorld();
        player.changeGameMode(net.minecraft.world.GameMode.ADVENTURE);
        player.teleport(world, STAGE.getX() + 0.5, STAGE.getY(), STAGE.getZ() + 0.5, yaw, pitch);
        HudSnapshotSpectatorRound.rememberStage(yaw, pitch);

        MapVariablesWorldComponent.KEY.get(world).setPlayArea(new Box(
                STAGE.getX() - 256.0, world.getBottomY() - 256.0, STAGE.getZ() - 256.0,
                STAGE.getX() + 256.0, world.getTopY() + 256.0, STAGE.getZ() + 256.0));

        TrainWorldComponent train = TrainWorldComponent.KEY.get(world);
        train.setSpeed(0);
        train.setSnow(false);
        train.setFog(false);
        train.setTimeOfDay(TrainWorldComponent.TimeOfDay.DAY);
        train.setHud(true);

        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        game.clearRoleMap();
        game.setMapEffect(WatheMapEffects.GENERIC);
        game.setGameMode(MAPLESS_MURDER);
        game.setFade(0);
        int airOnArrival = player.getAir();
        apply(player, first);
        game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
        // The body conditions act only on a player playing and alive, which it became just now.
        // 伤病状态只作用于在局中存活的玩家，而玩家刚刚才成为这样的玩家。
        stageConditions(player, first);
        return "round faked in " + world.getRegistryKey().getValue() + " at " + player.getBlockPos() + ", backdrop "
                + backdrop.id() + " (air on arrival " + airOnArrival + "/" + player.getMaxAir() + ")";
    }

    /**
     * Puts the player into one case, without its tasks: those follow one at a time through {@link #addTask}, so that
     * their rows stand in the case's order (see {@code HudSnapshotClient}). Order matters here too: the role first,
     * because Wathe's mood tick asks for it. A spectator case's stand-ins and the local player's death follow over the
     * next few ticks ({@link HudSnapshotSpectatorRound}); what a spectator case before left is taken back first.
     * 把玩家置入一个用例，但不含任务：任务随后经由 {@link #addTask} 逐个给出，使各行按用例的顺序出现（见
     * {@code HudSnapshotClient}）。这里的顺序同样有讲究：先设身份，因为 Wathe 的心情 tick 会查询它。旁观者用例的替身与本地玩家的
     * 死亡在随后几刻内跟进（{@link HudSnapshotSpectatorRound}）；之前的旁观者用例留下的东西会先被撤回。
     */
    static void apply(ServerPlayerEntity player, HudSnapshotCase snapshotCase) {
        ServerWorld world = player.getServerWorld();
        MinecraftServer server = world.getServer();
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        HudSnapshotSpectatorRound.prepare(player, snapshotCase);
        game.getRoles().clear();
        game.addRole(player, snapshotCase.role());
        game.setPsychosActive(snapshotCase.psycho() ? 1 : 0);
        game.sync();
        // Every picture reads about the same on the round clock. / 每张图片上回合时钟的读数大致相同。
        GameTimeComponent.KEY.get(world).setTime(ROUND_TICKS);
        // Wathe draws its air meter whenever the air is below the maximum, and a round kills at zero.
        // 只要空气值低于上限，Wathe 就会绘制氧气条；对局中空气值归零即死亡。
        player.setAir(player.getMaxAir());

        HealthModeComponent.KEY.get(server.getScoreboard()).setEnabled(snapshotCase.healthMode());
        BodyHealthComponent body = BodyHealthComponent.KEY.get(player);
        for (BodyPart part : BodyPart.values()) {
            body.setHealth(part, snapshotCase.health(part));
        }

        PlayerMoodComponent mood = PlayerMoodComponent.KEY.get(player);
        mood.tasks.clear();
        active = snapshotCase;
        holdMoodFromScratch(mood, snapshotCase);

        // Only the two synced values, not startPsycho(): that would hand out a bat and fire the psycho events.
        // 只写两个被同步的数值，不调用 startPsycho()：后者会发放球棒并触发狂暴事件。
        PlayerPsychoComponent psycho = PlayerPsychoComponent.KEY.get(player);
        psycho.psychoTicks = snapshotCase.psycho() ? GameConstants.PSYCHO_TIMER : 0;
        psycho.armour = 0;
        psycho.sync();

        stageInventory(player, snapshotCase.inventory());
        stageConditions(player, snapshotCase);
    }

    /**
     * The case's body conditions, after its health and role. Every case first clears what the case before left, through
     * the public reset that Wathe's {@code ResetPlayer} uses (conditions and mirror effects), and takes off the input
     * effects a case can give. Then, for a case with conditions: one sharp wound per bleeding part, rolled at once on
     * an instance of {@link BodyConditionWounds} of the harness's own with a fixed random (as
     * {@code BodyConditionGameTest} does), the fractures and the input effects. Pain, tremor and the mirror effects
     * follow at the end of the server tick from {@code BodyConditionService}. Before the round runs for the player
     * ({@link #begin}, first case) nothing is staged: the conditions act only on a player playing and alive, and
     * {@link #begin} calls this again once the round is on.
     * 用例的伤病状态，在其血量与身份之后。每个用例都先通过 Wathe 的 {@code ResetPlayer} 所用的公开重置清掉上一个用例留下的东西
     * （伤病状态与镜像效果），并移除用例可能给予的输入效果。然后，对带伤病的用例：每个出血部位一次锐器伤口，在本工具自己的
     * {@link BodyConditionWounds} 实例上以固定随机数立即掷骰（与 {@code BodyConditionGameTest} 的做法相同），再加上骨折与输入效果。
     * 疼痛、战栗与镜像效果在服务端 tick 结束时由 {@code BodyConditionService} 跟进。对局对玩家开始之前（{@link #begin}，第一个
     * 用例）不布置任何东西：伤病状态只作用于在局中存活的玩家，{@link #begin} 在对局开启后会再调用一次。
     */
    static void stageConditions(ServerPlayerEntity player, HudSnapshotCase snapshotCase) {
        BodyConditionService.reset(player);
        for (HudSnapshotConditions.Effect effect : HudSnapshotConditions.Effect.values()) {
            player.removeStatusEffect(effect.entry());
        }
        HudSnapshotConditions conditions = snapshotCase.conditions();
        if (conditions.none() || !BodyDamageService.applies(player)) {
            return;
        }
        stageConditions(player, snapshotCase.name(), conditions);
    }

    /**
     * The staging part of {@link #stageConditions(ServerPlayerEntity, HudSnapshotCase)} for any player covered by the
     * pool (the local player or a spectator case's stand-in), checked at once. / 对受血量池覆盖的任意玩家（本地玩家或旁观者
     * 用例的替身）执行 {@link #stageConditions(ServerPlayerEntity, HudSnapshotCase)} 的布置部分，并立即检查。
     */
    static void stageConditions(ServerPlayerEntity player, String name, HudSnapshotConditions conditions) {
        if (conditions.none()) {
            return;
        }
        if (!BodyDamageService.applies(player)) {
            throw new IllegalStateException(name + ": the body conditions do not cover the player");
        }
        BodyConditionWounds wounds = new BodyConditionWounds(new Random() {
            @Override
            public double nextDouble() {
                return HEAVY_ROLL_U;
            }
        });
        for (BodyPart part : conditions.bleeding()) {
            BodyHit stab = BodyHit.of(player, player.getDamageSources().generic(), null,
                    GameConstants.DeathReasons.KNIFE).on(EnumSet.of(part), 1.0F).build();
            int[] lost = new int[BodyPart.values().length];
            lost[part.ordinal()] = HEAVY_WOUND_POINTS;
            wounds.onWound(stab, lost);
        }
        wounds.settle();
        for (BodyPart limb : conditions.fractures()) {
            BodyConditions.fracture(player, limb);
        }
        // Checked here, so a change of the rules fails the case with its reason instead of a timeout.
        // 在这里就检查，规则变化时用例会带着原因失败，而不是超时。
        if (BodyConditions.bleedingTier(player) != conditions.tier()) {
            throw new IllegalStateException(name + ": the wounds gave bleeding tier "
                    + BodyConditions.bleedingTier(player) + ", not " + conditions.tier());
        }
        for (BodyPart part : BodyPart.values()) {
            if (BodyConditions.bleedingTier(player, part) != conditions.tier(part)) {
                throw new IllegalStateException(name + ": " + part + " bleeding tier is "
                        + BodyConditions.bleedingTier(player, part));
            }
            if (BodyConditions.isFractured(player, part) != conditions.fractures().contains(part)) {
                throw new IllegalStateException(name + ": " + part + " fractured is "
                        + BodyConditions.isFractured(player, part));
            }
        }
        for (HudSnapshotConditions.Effect effect : conditions.effects()) {
            player.addStatusEffect(new StatusEffectInstance(effect.entry(), StatusEffectInstance.INFINITE,
                    effect.amplifier(), false,
                    false, true));
        }
    }

    /**
     * The inventory, headset slot, shop and witch skill of the case, written by hand after the role (the shop entries
     * and the witch panel are decided by it). A HUD case gets an empty inventory and no skill, which is what a fresh
     * world gives it anyway, and its shop is left alone. A real round would hand these out through {@code RoleAssigned} listeners and
     * Wathe's round start; neither runs here.
     * 用例的背包、耳机槽、商店与魔女技能，在身份之后手工写入（商店条目与魔女面板都由身份决定）。HUD 用例得到空背包且无技能，
     * 与新世界本来的状态相同，其商店保持不动。真实对局会经由 {@code RoleAssigned} 监听器与 Wathe 的开局发放这些；这里两者都不运行。
     */
    private static void stageInventory(ServerPlayerEntity player, HudSnapshotInventory inventory) {
        PlayerInventory items = player.getInventory();
        items.clear();
        HeadsetSlots.set(player, null);
        if (inventory != null) {
            for (HudSnapshotInventory.Stack stack : inventory.slots()) {
                items.setStack(stack.index(), stack.create());
            }
            if (inventory.headset() != null) {
                HeadsetSlots.set(player, inventory.headset().create());
            }
        }
        items.markDirty();
        player.playerScreenHandler.sendContentUpdates();
        player.currentScreenHandler.sendContentUpdates();

        standInShop = inventory == null ? 0 : inventory.extraShop();
        if (inventory != null) {
            PlayerShopComponent shop = PlayerShopComponent.KEY.get(player);
            shop.initializeShop(ShopUtils.getShopEntriesForPlayer(player));
            shop.setBalance(inventory.balance());
            shop.sync();
        }

        // A Magician's round roster is captured at round start, which the fake round never has: empty unless the case
        // stands in passengers (the Magician first, as MagicianRoster orders it). 魔术师的本局名单在开局时记录，伪造对局
        // 没有开局：除非用例要求替身乘客（魔术师本人在前，与 MagicianRoster 的顺序一致），否则为空。
        if (inventory != null && GameWorldComponent.KEY.get(player.getWorld()).getRole(player) == SparkDlcRoles.magician()) {
            List<MagicianPlayerComponent.RosterEntry> roster = new ArrayList<>();
            if (inventory.roster() > 0) {
                roster.add(new MagicianPlayerComponent.RosterEntry(player.getUuid(), player.getGameProfile().getName()));
            }
            for (int i = 1; i < inventory.roster(); i++) {
                String name = String.format("Passenger%02d", i);
                roster.add(new MagicianPlayerComponent.RosterEntry(
                        UUID.nameUUIDFromBytes(("sparkdlc-hud-snapshot:" + name).getBytes(StandardCharsets.UTF_8)), name));
            }
            MagicianPlayerComponent.KEY.get(player).setRoster(roster);
        }

        WitchPlayerComponent witch = WitchPlayerComponent.KEY.get(player);
        if (inventory != null && inventory.witchSkill() != null) {
            witch.setActiveSkill(inventory.witchSkill());
            witch.initializeMana();
        } else {
            witch.setActiveSkill(null);
            witch.clearMana();
        }
    }

    /** Gives the player one more task of the active case. / 给玩家添加当前用例的又一个任务。 */
    static void addTask(ServerPlayerEntity player, PlayerMoodComponent.Task task) {
        if (active == null) {
            throw new IllegalStateException("no active case to add " + task + " to");
        }
        PlayerMoodComponent mood = PlayerMoodComponent.KEY.get(player);
        mood.tasks.put(task, neverFulfilled(task));
        holdMoodFromScratch(mood, active);
    }

    /**
     * After the task list changed: the drain is no longer the measured one, so the pin starts from Wathe's own figure
     * again, and the new list is synced at once (a FAKE role's mood tick has nothing dirty to sync).
     * 任务列表变化之后：流失量不再是之前测得的值，因此 pin 重新从 Wathe 自身的数值出发，并立即同步新的列表（FAKE 身份的心情 tick
     * 没有任何脏数据可同步）。
     */
    private static void holdMoodFromScratch(PlayerMoodComponent mood, HudSnapshotCase snapshotCase) {
        pinnedMood = Float.NaN;
        drainPerTick = mood.tasks.size() * GameConstants.MOOD_DRAIN;
        pinMood(mood, snapshotCase);
        mood.sync();
    }

    /**
     * End of every server tick: holds the active case against Wathe's own tick, and notes when the round is no longer
     * running for the player.
     * 每个服务器 tick 结束时：让当前用例顶住 Wathe 自身的 tick，并在对局对该玩家不再处于进行状态时记录下来。
     */
    static void pin(MinecraftServer server) {
        HudSnapshotCase snapshotCase = active;
        if (snapshotCase == null || server.getPlayerManager().getPlayerList().isEmpty()) {
            return;
        }
        ServerPlayerEntity player = server.getPlayerManager().getPlayerList().get(0);
        // After BodyConditionService's end-of-tick listener (registered before this one) has reconciled the side's
        // sedation from the same state. 在 BodyConditionService 的刻末监听器（先于本监听器注册）按同一状态调整过一方给予的镇静之后。
        sedatedBySide = BodyDamageService.applies(player) && BodyConditions.isSedatedBySide(player);
        pinMood(PlayerMoodComponent.KEY.get(player), snapshotCase);
        // A bleed tick (heavy bleeding: 3 points on every part each 80 ticks, from BodyConditionService's end-of-tick
        // listener, which the mod registered before this one) would move the health the client compares. Put back in the
        // same tick, after the bleed has already synced the lowered value, so the client may see it for one tick
        // (HudSnapshotClient forgives one). Held for every case: setHealth does nothing, and syncs nothing, while the
        // value is already the case's.
        // 出血跳伤（重度出血：每 80 刻每个部位 3 点，来自 BodyConditionService 的刻末监听器，模组先于本监听器注册它）会改变客户端
        // 比对的血量。在同一刻内改回，但出血已先同步了降低后的值，客户端可能看到一刻（HudSnapshotClient 容忍一刻）。对每个用例都
        // 维持：数值已是用例的值时 setHealth 什么都不做，也不同步。
        BodyHealthComponent body = BodyHealthComponent.KEY.get(player);
        for (BodyPart part : BodyPart.values()) {
            body.setHealth(part, snapshotCase.health(part));
        }
        // Passive income (Wathe's and the roles' own, on world ticks before this) would move the balance shown.
        // 被动收入（Wathe 与各职业自己的，在此之前的世界 tick 发放）会改变显示的余额。
        // HUD cases leave the shop as it was before the inventory cases existed. / HUD 用例保持商店原样（与背包用例出现之前一致）。
        PlayerShopComponent shop = PlayerShopComponent.KEY.get(player);
        int balance = snapshotCase.inventory() == null ? shop.getBalance() : snapshotCase.inventory().balance();
        if (shop.getBalance() != balance) {
            shop.setBalance(balance);
            shop.sync();
        }
        if (snapshotCase.spectators() != null) {
            // A spectator case: its own steps, and it wants the player dead in spectator mode, not playing.
            // 旁观者用例：执行其自身的步骤；它要求玩家死亡并处于旁观模式，而不是参与对局。
            String sceneTrouble = HudSnapshotSpectatorRound.tick(player, snapshotCase);
            if (trouble == null && sceneTrouble != null) {
                trouble = "the fake round stopped on the server during '" + snapshotCase.name() + "': " + sceneTrouble;
            }
        } else if (trouble == null && (!GameFunctions.isPlayerPlayingAndAlive(player) || player.isSpectator())) {
            GameWorldComponent game = GameWorldComponent.KEY.get(player.getWorld());
            trouble = "the fake round stopped on the server during '" + snapshotCase.name() + "': status "
                    + game.getGameStatus() + ", has role " + game.hasAnyRole(player) + ", dead "
                    + game.isPlayerDead(player.getUuid()) + ", player game mode "
                    + player.interactionManager.getGameMode() + ", y " + player.getY();
        }
    }

    /**
     * Before a tick: a REAL role with tasks loses mood in the tick, so the stored value is that much above the case's
     * value and the tick's own sync sends the case's value. The loss is measured from the previous tick rather than
     * computed as Wathe's {@code tasks * MOOD_DRAIN}: SparkDLC and NoellesRoles features scale that drain.
     * 在 tick 之前：有任务的 REAL 身份会在该 tick 内损失心情，因此存储值比用例的数值高出这么多，该 tick 自身的同步发出的就是用例的
     * 数值。损失量取自上一个 tick 的实测，而不是按 Wathe 的 {@code 任务数 * MOOD_DRAIN} 计算：SparkDLC 与 NoellesRoles 的功能会
     * 缩放这项流失。
     */
    private static void pinMood(PlayerMoodComponent mood, HudSnapshotCase snapshotCase) {
        try {
            NEXT_TASK_TIMER.setInt(mood, FAR_AWAY);
            if (!snapshotCase.realMood()) {
                MOOD.setFloat(mood, 1.0f);
                return;
            }
            float previous = pinnedMood;
            if (!Float.isNaN(pinnedMood)) {
                float drained = pinnedMood - MOOD.getFloat(mood);
                if (drained >= 0.0f && drained < 0.01f) {
                    drainPerTick = drained;
                }
            }
            float target = heldMood(snapshotCase);
            pinnedMood = target + drainPerTick;
            MOOD.setFloat(mood, pinnedMood);
            // A mood that does not drain in spite of its tasks (Noa's lock) changes nothing in Wathe's tick, so the
            // tick syncs nothing: once the measured drain drops to 0, the corrected pin is sent here.
            // 尽管有任务却不流失的心情（诺亚的锁定）在 Wathe 的 tick 中没有变化，因此该 tick 不会同步：测得的流失量降为 0 后，
            // 修正后的 pin 值在这里发出。
            if (drainPerTick == 0.0f && pinnedMood != previous && !Float.isNaN(previous)) {
                mood.sync();
            }
        } catch (IllegalAccessException exception) {
            throw new IllegalStateException(exception);
        }
    }

    /** The mood the server syncs for the case, see {@link #MOOD_HEADROOM}. / 服务端为该用例同步的心情，见 {@link #MOOD_HEADROOM}。 */
    static float heldMood(HudSnapshotCase snapshotCase) {
        if (!snapshotCase.realMood()) {
            return 1.0f;
        }
        float mood = snapshotCase.mood();
        return mood > 0.0f ? Math.min(1.0f, mood + MOOD_HEADROOM) : mood;
    }

    /** A task of the given kind that this world cannot complete. / 该类型中在这个世界里无法完成的任务。 */
    private static PlayerMoodComponent.TrainTask neverFulfilled(PlayerMoodComponent.Task task) {
        return switch (task) {
            case SLEEP -> new PlayerMoodComponent.SleepTask(FAR_AWAY);
            // Its timer runs under the open sky, one per tick. / 露天时它的计时器每 tick 减一。
            case OUTSIDE -> new PlayerMoodComponent.OutsideTask(FAR_AWAY);
            case EAT -> new PlayerMoodComponent.EatTask();
            case DRINK -> new PlayerMoodComponent.DrinkTask();
        };
    }

    private static Field privateField(String name) {
        try {
            Field field = PlayerMoodComponent.class.getDeclaredField(name);
            field.setAccessible(true);
            return field;
        } catch (ReflectiveOperationException exception) {
            throw new IllegalStateException("Wathe's PlayerMoodComponent has no field '" + name + "'", exception);
        }
    }
}
