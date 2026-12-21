package dev.caecorthus.sparkdlc.gametest.hudsnapshot;

import dev.caecorthus.sparkdlc.client.config.SparkDlcClientSettings;
import dev.caecorthus.sparkdlc.client.guidebook.GuidebookInventoryPanels;
import dev.caecorthus.sparkdlc.client.guidebook.GuidebookScreen;
import dev.caecorthus.sparkdlc.client.gamemode.selfselect.SelfSelectClient;
import dev.caecorthus.sparkdlc.client.gamemode.selfselect.SelfSelectEmoteArt;
import dev.caecorthus.sparkdlc.client.gamemode.selfselect.SelfSelectEmoteLog;
import dev.caecorthus.sparkdlc.client.gamemode.selfselect.SelfSelectScreen;
import dev.caecorthus.sparkdlc.client.gamemode.selfselect.SelfSelectTalkers;
import dev.caecorthus.sparkdlc.client.health.BodyHealthHudRules;
import dev.caecorthus.sparkdlc.client.health.ward.WardHudPainter;
import dev.caecorthus.sparkdlc.client.health.ward.WardHudRules;
import dev.caecorthus.sparkdlc.client.hotbar.HotbarWheel;
import dev.caecorthus.sparkdlc.client.hotbar.HotbarWheelEditScreen;
import dev.caecorthus.sparkdlc.client.inventory.armor.LimitedInventoryArmorLayout;
import dev.caecorthus.sparkdlc.client.inventory.armor.LimitedInventoryArmorSlots;
import dev.caecorthus.sparkdlc.client.role.civilian.medium.MediumHauntDrawer;
import dev.caecorthus.sparkdlc.role.civilian.medium.MediumRules;
import dev.caecorthus.sparkdlc.component.WitchPlayerComponent;
import dev.caecorthus.sparkdlc.config.SparkDlcClientConfig;
import dev.caecorthus.sparkdlc.gamemode.selfselect.SelfSelectComponent;
import dev.caecorthus.sparkdlc.gamemode.selfselect.SelfSelectEmote;
import dev.caecorthus.sparkdlc.role.killer.magician.MagicianPlayerComponent;
import dev.doctor4t.wathe.api.event.BuildShopEntries;
import dev.caecorthus.sparkdlc.headset.HeadsetSlots;
import dev.caecorthus.sparkdlc.health.BodyHealthComponent;
import dev.caecorthus.sparkdlc.health.BodyHealthSpectators;
import dev.caecorthus.sparkdlc.health.BodyPart;
import dev.caecorthus.sparkdlc.health.HealthModeComponent;
import dev.caecorthus.sparkdlc.health.condition.BodyConditionEffects;
import dev.caecorthus.sparkdlc.health.condition.BodyConditionRules;
import dev.caecorthus.sparkdlc.health.condition.BodyConditions;
import dev.caecorthus.sparkdlc.health.medical.MedicalKind;
import dev.caecorthus.sparkdlc.health.medical.MedicalTreatments;
import dev.caecorthus.sparkdlc.health.medical.MedicalUseComponent;
import dev.caecorthus.sparkdlc.health.ward.Wards;
import dev.caecorthus.sparkdlc.net.version.SparkDlcServerConnection;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerMoodComponent;
import dev.doctor4t.wathe.cca.PlayerPsychoComponent;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import dev.doctor4t.wathe.client.WatheClient;
import dev.doctor4t.wathe.client.gui.MoodRenderer;
import dev.doctor4t.wathe.client.gui.screen.ingame.LimitedHandledScreen;
import dev.doctor4t.wathe.client.gui.screen.ingame.LimitedInventoryScreen;
import dev.caecorthus.sparkdlc.client.hud.moodle.Moodle;
import dev.caecorthus.sparkdlc.client.hud.moodle.MoodleEffectsButton;
import dev.caecorthus.sparkdlc.client.hud.moodle.MoodleEffectsScreen;
import dev.caecorthus.sparkdlc.client.hud.moodle.MoodleHud;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.game.gamemode.MurderGameMode;
import io.netty.buffer.Unpooled;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Objects;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.Mouse;
import net.minecraft.client.gui.Element;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.util.Window;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.item.ItemStack;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.registry.DynamicRegistryManager;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.resource.DataConfiguration;
import net.minecraft.server.integrated.IntegratedServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.world.Difficulty;
import net.minecraft.world.GameMode;
import net.minecraft.world.GameRules;
import net.minecraft.world.dimension.DimensionOptionsRegistryHolder;
import net.minecraft.world.gen.FlatLevelGeneratorPresets;
import net.minecraft.world.gen.GeneratorOptions;
import net.minecraft.world.gen.WorldPresets;
import net.minecraft.world.gen.chunk.FlatChunkGenerator;
import net.minecraft.world.gen.chunk.FlatChunkGeneratorConfig;
import net.minecraft.world.level.LevelInfo;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Client half of {@code ./gradlew runHudSnapshot}, a dev-only way to look at the top-left in-round HUD (body health
 * figure, Wathe's mood flag and task list) in the real game. That HUD only draws for a player who is playing and
 * alive in a murder round on a SparkDLC server, and no dev save has a Wathe map, so this entrypoint does the whole
 * trip without input: wait for the title screen, create a throwaway void world, let {@link HudSnapshotRound} fake the
 * round on the integrated server, and for each {@link HudSnapshotCase} wait until this client has really received the
 * state, give the HUD's animations time to settle, and save the pictures ({@link HudSnapshotImages}). Then it closes
 * the game: exit code 0 when every case was saved, 1 with a {@code FAILED} log line otherwise, 2 from the watchdog
 * when the client hangs. A plain client entrypoint like {@code SparkDlcClientAudit}, and just as inert: it does
 * nothing unless the run sets {@code -Dsparkdlc.hudSnapshot=true}.
 *
 * <p>The readiness check reads Wathe's and the health feature's public state only, never the HUD classes: those are
 * what the pictures are for, and they may be redrawn without this file noticing.</p>
 *
 * <p>An inventory case ({@code inv_}, {@link HudSnapshotCase#opensInventory}) goes one step further: once the same
 * readiness holds and its inventory, shop and skill have arrived, it opens a fresh Wathe
 * {@code LimitedInventoryScreen} (its {@code init} builds the shop and every panel once, so each case opens its own),
 * holds the cursor where the case says, lets it draw for a few seconds, saves the whole window and closes it again.</p>
 *
 * <p>A spectator case ({@code spec_}, {@link HudSnapshotCase#spectators}) waits for the server to have killed this player
 * into a spectator and for every stand-in passenger of its scene to have arrived here as it should: tab entry, a fresh
 * player entity (not one of the case before), playing and alive, and its body health, bleeding and fractures as staged,
 * synced to this spectator by the feature under test. Then it is shot like a HUD case.</p>
 *
 * <p>{@code -PhudSnapshotMode=noose} shoots the Noose scenes ({@link NooseSnapshotScene}, staged by
 * {@link NooseSnapshotStage}) instead of the HUD cases, with the same trip: same world, same fake round, one full-window
 * picture per scene. {@code -PhudSnapshotCases} then names scenes.</p>
 *
 * <p>{@code -PhudSnapshotMode=wheel} shoots the hotbar wheel scenes ({@link WheelSnapshotScene}) the same way: the
 * hotbar is staged like an inventory case's, then the wheel's key is held from here, its pointer aimed through the
 * wheel's own look hook, and it is closed again without picking, except in {@code wheel_pick}, which lets go of the key
 * and fails unless the aimed slot ended up in hand. The test window is rarely focused, so vanilla never captures the
 * mouse; the harness marks it captured itself, the wheel's only gate this run would not pass on its own. Every scene
 * first sets its own wheel positions ({@link WheelSnapshotScene#bindings}; {@code wheel_custom_*} leave four), and
 * the editor scenes ({@code wheel_editor*}) open the wheel editor in the world instead of holding the key;
 * {@code wheel_editor_bound} presses keys in it first and fails unless the settings then hold what they should. The
 * default positions are put back when the editor closes and when the run ends.</p>
 * <p>{@code -PhudSnapshotMode=teamfight} shoots the two team fight screens ({@link TeamFightSnapshotScene}: the loadout
 * screen and the armor-set editor, built from made-up server data) instead, again with the same trip. Each scene opens
 * a fresh screen, drives it through its own input handling, and saves the whole window; the HUD is hidden (as F1 does)
 * so that nothing of the faked murder round shows through the screen's scrim.</p>
 * <p>{@code -PhudSnapshotMode=ward} captures the synced ward on the body figure and spectator panels. Local hit,
 * gain and break cases wait for a rendered baseline, then capture the new number during its cue.</p>
 *
 * <p>{@code -PhudSnapshotMode=selfselect} shoots the opening screen of a self-select round
 * ({@link SelfSelectSnapshotScene}, staged by {@link SelfSelectSnapshotStage}): for every shot the integrated server
 * runs a real opening over the local player and stand-in players, and this client does nothing to bring the screen
 * up. It waits until the mod's own watcher ({@code SelfSelectClient}) has opened it from the synced board and the
 * board here equals what the server says it sent, presses the scene's keys through the screen's own key handling
 * (arrow-down to read a row, B for the picker, Enter to pick a role or send an emote), lets the server
 * do the rest of the scene (chat lines, emotes, the lottery) and shoots once all of it has arrived and been drawn
 * for two seconds, earlier for the pop. Only microphone frames are simulated on this client.
 * The fake murder round stays underneath, covered by the black screen; the opening's clock is held by the
 * stage, since Wathe attempts no start here.</p>
 *
 * <p>{@code -PhudSnapshotMode=guidebook} opens a fresh guide per scene ({@link GuidebookSnapshotScene}), or
 * the real inventory for the personal drawer. Both use the inventory cases' two scaled sizes.</p>
 *
 * {@code ./gradlew runHudSnapshot} 的客户端部分：仅供开发使用，用来在真实游戏里查看对局左上角的 HUD（身体健康示意图、Wathe 的心情
 * 旗帜与任务清单）。该 HUD 只在 SparkDLC 服务器的谋杀对局中、对参与且存活的玩家绘制，而开发环境没有带 Wathe 地图的存档，因此这个
 * 入口在无人操作的情况下走完全程：等待标题界面，创建一次性虚空世界，由 {@link HudSnapshotRound} 在内置服务器上伪造对局，然后对每个
 * {@link HudSnapshotCase} 等到本客户端确实收到该状态、给 HUD 动画留出稳定时间，再保存图片（{@link HudSnapshotImages}）。之后它自行
 * 关闭游戏：全部用例都已保存时退出码为 0，否则为 1 并带有一行 {@code FAILED} 日志；客户端卡死时由看门狗以 2 退出。它与
 * {@code SparkDlcClientAudit} 一样是普通的客户端入口，也同样静默：只有运行配置设置了 {@code -Dsparkdlc.hudSnapshot=true} 时才会动作。
 *
 * <p>就绪检查只读取 Wathe 与健康功能的公开状态，从不读取 HUD 类：图片正是用来看它们的，它们重画时本文件不应受影响。</p>
 *
 * <p>背包用例（{@code inv_}，{@link HudSnapshotCase#opensInventory}）再多走一步：同样的就绪条件成立且其背包、商店与技能都已到达后，
 * 打开一个新的 Wathe {@code LimitedInventoryScreen}（其 {@code init} 只构建一次商店与各面板，因此每个用例各开一个），把光标固定在
 * 用例指定的位置，让它绘制几秒，保存整个窗口后再关闭。</p>
 *
 * <p>旁观者用例（{@code spec_}，{@link HudSnapshotCase#spectators}）等到服务端已把本玩家杀死成为旁观者，且其场景中的每名替身乘客都已
 * 按预期到达本客户端：玩家列表条目、新的玩家实体（不是上一个用例的）、参与且存活，以及按布置的部位血量、出血与骨折——由被测功能
 * 同步给本旁观者。之后像 HUD 用例一样拍摄。</p>
 *
 * <p>{@code -PhudSnapshotMode=noose} 改为拍摄套绳场景（{@link NooseSnapshotScene}，由 {@link NooseSnapshotStage} 布置），流程相同：
 * 同样的世界、同样的伪造对局，每个场景一张整窗图片。此时 {@code -PhudSnapshotCases} 指定的是场景名。</p>
 *
 * <p>{@code -PhudSnapshotMode=wheel} 以同样方式拍摄快捷栏轮盘场景（{@link WheelSnapshotScene}）：像背包用例一样布置快捷栏，
 * 然后由本工具按住轮盘键，经由轮盘自己的视角钩子瞄准指针，再不选中地关闭；只有 {@code wheel_pick} 会松开按键，且瞄准的槽位
 * 没有到手中时判为失败。测试窗口很少获得焦点，原版因此从不捕获鼠标；本工具自行把鼠标标记为已捕获——这是本次运行唯一无法
 * 自行满足的轮盘条件。每个场景先设置自己的轮盘位置（{@link WheelSnapshotScene#bindings}；{@code wheel_custom_*} 只留四个），
 * 编辑界面场景（{@code wheel_editor*}）不按轮盘键，而是在世界中打开轮盘编辑界面；{@code wheel_editor_bound} 先在其中按键，
 * 之后设置不符合预期时判为失败。编辑界面关闭时与运行结束时都会恢复默认位置。</p>
 * <p>{@code -PhudSnapshotMode=teamfight} 改为拍摄两个团队战界面（{@link TeamFightSnapshotScene}：配装界面与护甲套编辑界面，用编造的
 * 服务端数据构建），流程仍然相同。每个场景打开一个新界面，通过界面自身的输入处理驱动它，然后保存整个窗口；HUD 被隐藏（与 F1 相同），
 * 以免伪造的谋杀对局透过界面的遮罩显露出来。</p>
 * <p>{@code -PhudSnapshotMode=ward} 拍摄身体示意图与旁观面板上的灵障。受击、增加与破碎场景会先等初始数值绘制稳定，
 * 再同步新值，趁变化提示仍可见时截图。</p>
 *
 * <p>{@code -PhudSnapshotMode=selfselect} 拍摄自选局的开局界面（{@link SelfSelectSnapshotScene}，由
 * {@link SelfSelectSnapshotStage} 布置）：每张图片都由内置服务器在本地玩家与替身玩家之上运行一次真实的开局阶段，本客户端不做任何
 * 事情去打开界面。它等到模组自己的监视逻辑（{@code SelfSelectClient}）根据同步来的告示板打开界面、且这里的告示板与服务端所说
 * 发出的内容一致，再经由界面自己的按键处理按下场景的按键（方向键下阅读某一行，B 打开表情面板，回车选择身份或发送表情），
 * 然后让服务端完成场景的其余部分（聊天、表情、抽签），待全部到达并绘制两秒后拍摄（表情弹出时提前拍摄）。只有麦克风的帧由本客户端
 * 模拟。伪造的谋杀对局留在下面，被全黑界面盖住；这里没有
 * Wathe 的开局尝试，因此开局阶段的计时由布置方维持。</p>
 *
 * <p>{@code -PhudSnapshotMode=guidebook} 每个场景都新开指南（{@link GuidebookSnapshotScene}），本人抽屉则打开真实背包。
 * 两者均使用背包用例的两种缩放后尺寸。</p>
 */
public final class HudSnapshotClient implements ClientModInitializer {
    /** {@code -PhudSnapshotCases=a,b}: a subset of {@link HudSnapshotCase#ALL}. / {@link HudSnapshotCase#ALL} 的子集。 */
    static final String CASES_PROPERTY = "sparkdlc.hudSnapshot.cases";
    /** {@code -PhudSnapshotMode=hud|noose|wheel|teamfight|ward|selfselect|guidebook}, {@code hud} by default. / 默认为 {@code hud}。 */
    static final String MODE_PROPERTY = "sparkdlc.hudSnapshot.mode";

    private static final Logger LOGGER = LoggerFactory.getLogger("sparkdlc_gametest");
    private static final String TAG = "[SparkDLC HUD snapshot] ";
    /** What the Gradle run asks the window for; a different size only earns a warning. / Gradle 运行配置要求的窗口尺寸；不同时仅警告。 */
    private static final int WINDOW_WIDTH = 1280, WINDOW_HEIGHT = 720;
    /**
     * North and level, straight at the backdrop wall (or at the horizon of the open sky). The camera is put back
     * every tick, so a mouse over the window cannot turn it.
     * 朝北平视，正对背景墙（或露天天空的地平线）。每个 tick 都会把镜头摆回原位，因此鼠标划过窗口也无法转动它。
     */
    private static final float CAMERA_YAW = 180.0f, CAMERA_PITCH = 0.0f;

    private static final long TITLE_PATIENCE_MS = 5_000;
    private static final long JOIN_TIMEOUT_MS = 30_000;
    /**
     * Between building the stage and moving the player onto it. The chunk packet a client gets on arrival carries
     * the light as it is at that moment; sent right after the blocks were placed, the wall arrived unlit (sky light
     * 0 on the client, 15 on the server) and stayed black.
     * 搭好台子到把玩家移上去之间的间隔。客户端到达时收到的区块包携带的是当时的光照；方块刚放下就发送的话，墙到达时没有光照
     * （客户端天空光为 0，服务端为 15），并且一直是黑的。
     */
    private static final long STAGE_LIGHTING_MS = 1_500;
    /** The stage's chunks get drawn before the first case. / 第一个用例之前，先让台子所在的区块画出来。 */
    private static final long WARMUP_MS = 1_500;
    private static final long WARMUP_TIMEOUT_MS = 15_000;
    private static final long CASE_TIMEOUT_MS = 15_000;
    /**
     * How many frames the synced state must have been drawn for before the picture. Wathe eases its mood value, flag
     * alpha, threshold arrow and row offsets once per frame, by the frame's partial tick over 8 to 32: a row offset
     * closes about 1/64 of its gap per frame whatever the frame rate, so a third row needs some 400 frames to come
     * within a twentieth of a GUI pixel, and the arrow that marks a crossed mood threshold needs about 270 to fade.
     * The run directory's options lift the frame limit, which makes this a second or so; at 60 frames a second it
     * would be ten.
     * 截图前同步状态必须已经被绘制多少帧。Wathe 每帧缓动一次心情数值、旗帜透明度、阈值箭头与各行偏移，系数为该帧的 partial tick 除以
     * 8 到 32：无论帧率多少，行偏移每帧大约只缩小差距的 1/64，因此第三行需要约 400 帧才能进入二十分之一个 GUI 像素以内，标记心情
     * 越过阈值的箭头需要约 270 帧才能淡出。运行目录的选项解除了帧率上限，于是这大约只需一秒；在每秒 60 帧下则需要十秒。
     */
    private static final int SETTLE_FRAMES = 600;
    /**
     * A case starts without tasks and gets them one at a time, last one first, each after the client has drawn the
     * ones before. Wathe gives a task its row when the task first shows up in a frame and puts that row on top; rows
     * that show up in the same frame are ordered by the identity hash of the task kinds, which differs from one JVM
     * to the next, and the rows of the case before keep their place for the 80 or so frames they take to fade.
     * Waiting these frames makes the rows of every picture stand, top to bottom, in the order the case lists them, on
     * every run and for every subset of cases.
     * 用例开始时没有任务，之后从最后一个开始逐个添加，每个都在客户端画过之前的任务之后才给。Wathe 在某个任务首次出现在一帧里时为它
     * 分配行，并把该行放在最上面；同一帧里出现的多行按任务种类的 identity hash 排序，而它在每个 JVM 里都不同；上一个用例的行在淡出
     * 所需的约 80 帧里也仍占着位置。等过这些帧之后，每张图片的各行自上而下都按用例列出的顺序排列，每次运行、任意用例子集都是如此。
     */
    private static final int OLD_ROWS_FRAMES = 200, NEXT_ROW_FRAMES = 8;
    /** At least this long as well, so a tick-driven change is not missed. / 同时至少等待这么久，以免漏掉由 tick 驱动的变化。 */
    private static final long SETTLE_MS = 750;
    /** Leave time for the initial gain or break to fade in a steady ward picture. / 静态灵障截图需要等初次增加或破碎提示消退。 */
    private static final long WARD_SETTLE_MS = 1_200;
    /** Extra frames for {@link MoodRenderer#moodRender} before shooting anyway. / 仍未稳定时额外等待的帧数，之后照常截图。 */
    private static final int EASING_GRACE_FRAMES = 600;
    /**
     * How far below the server's held mood this client may read: its own tick drains its copy between two syncs
     * (three tasks take 0.0006 a tick, and other features can scale that).
     * 本客户端读到的心情可以比服务端维持的值低多少：它自己的 tick 会在两次同步之间扣减副本（三个任务每 tick 扣 0.0006，
     * 其他功能还可能缩放这一数值）。
     */
    private static final float MOOD_SYNC_TOLERANCE = 0.003f;
    private static final float MOOD_EASING_TOLERANCE = 0.001f;
    /**
     * How long, and for at least how many frames, an inventory screen is drawn before its picture. The longest wait
     * is Wathe's balance odometer in the top-right corner: it is only drawn (and so only rolls toward the balance)
     * while the screen is open, and after one second it still showed half-rolled digits.
     * 背包界面在截图前至少绘制多久、至少多少帧。最长的等待是右上角 Wathe 的余额滚轮：它只在界面打开时绘制（因此也只在那时滚向
     * 余额），一秒后仍显示滚到一半的数字。
     */
    private static final long INVENTORY_SETTLE_MS = 3_000;
    private static final int INVENTORY_SETTLE_FRAMES = 120;
    private static final long INVENTORY_TIMEOUT_MS = 15_000;
    private static final int INVENTORY_REOPENS = 3;
    /**
     * A noose scene is shot once its state has been drawn this long: the lift takes half a second, the strangle view
     * eases in over about one, Wathe's instinct light a little longer.
     * 套绳场景的状态被绘制这么久之后才截图：提起需要半秒，勒杀画面约一秒内渐入，Wathe 的本能光照稍久一些。
     */
    private static final long SCENE_SETTLE_MS = 2_000;
    private static final int SCENE_SETTLE_FRAMES = 120;
    /**
     * A wheel scene is shot once the open (and aimed) wheel has been drawn this long. The wheel has no animation of
     * its own; this only makes sure the picture is a frame drawn after the key went down and the aim. The same holds
     * for the wheel editor, after it opens and again after the keys pressed in it.
     * 打开（并已瞄准）的轮盘被绘制这么久之后才拍摄轮盘场景。轮盘自身没有动画；这只是确保图片是按键按下并瞄准之后绘制的一帧。
     * 轮盘编辑界面也一样：打开之后、以及在其中按键之后，都要绘制这么久。
     */
    private static final long WHEEL_SETTLE_MS = 750;
    private static final int WHEEL_SETTLE_FRAMES = 60;
    /**
     * The wheel opens on the first client tick its key is held; when it has not after this long, one of its gates
     * failed. / 轮盘在其按键被按住的第一个客户端 tick 就会打开；这么久之后仍未打开，说明某个条件未满足。
     */
    private static final long WHEEL_OPEN_TIMEOUT_MS = 3_000;
    /** After the pick: the hotbar's selection and the hand's equip swing. / 选中之后：快捷栏选择与手部换物动作。 */
    private static final long PICK_SETTLE_MS = 1_000;
    /**
     * A team fight screen is shot once it has been drawn this long after its input: nothing on it eases, so this only
     * has to cover the first frames in the new GUI scale or language.
     * 团队战界面在输入完成后被绘制这么久之后才截图：界面上没有缓动，因此只需覆盖新 GUI 缩放或新语言下的最初几帧。
     */
    private static final long SCREEN_SETTLE_MS = 750;
    private static final int SCREEN_SETTLE_FRAMES = 30;

    /**
     * A self-select scene presses its keys once the open screen has been drawn this long, and goes on once the keys
     * have been drawn this long: the screen sends a pick only for the row whose button its last frame drew enabled.
     * 自选场景在打开的界面绘制了这么久之后按键，按键之后再绘制这么久才继续：界面只为上一帧把按钮绘制为可用的那一行发送选择。
     */
    private static final long SELF_SELECT_KEY_MS = 400;
    private static final int SELF_SELECT_KEY_FRAMES = 20;
    /**
     * A hung client is killed; it must never stay on the owner's screen. Every case at once (HUD and both inventory
     * scales) takes about two minutes.
     * 卡死的客户端会被杀掉；它绝不能留在屏幕上。一次跑完全部用例（HUD 与两种缩放的背包用例）约需两分钟。
     */
    private static final long WATCHDOG_SECONDS = 600;
    /**
     * Vanilla's cursor position in window coordinates. On macOS, {@code glfwSetCursorPos} moves the system cursor
     * without a cursor callback, so the game would not see the move; the fields are written as well, like vanilla's
     * own {@code Mouse.unlockCursor} does when a screen opens.
     * 原版以窗口坐标记录的光标位置。在 macOS 上 {@code glfwSetCursorPos} 移动系统光标但不触发光标回调，游戏看不到这次移动；
     * 因此同时写入这两个字段，与原版在打开界面时由 {@code Mouse.unlockCursor} 所做的一样。
     */
    private static final Field MOUSE_X = field(Mouse.class, "x"), MOUSE_Y = field(Mouse.class, "y");
    /**
     * Vanilla's "mouse captured" flag. {@code Mouse.lockCursor} only sets it while the window has the focus, which the
     * test window rarely has; the wheel scenes set it themselves, since the wheel only opens with the mouse captured.
     * 原版的“鼠标已捕获”标记。{@code Mouse.lockCursor} 只在窗口有焦点时设置它，而测试窗口很少有焦点；轮盘只在鼠标被捕获时打开，
     * 因此轮盘场景自行设置它。
     */
    private static final Field MOUSE_LOCKED = field(Mouse.class, "cursorLocked");
    /** Left and top of Wathe's strip, which every inventory layout is anchored to. / Wathe 热栏的左边与顶边，所有背包布局的锚点。 */
    private static final Field STRIP_X = field(LimitedHandledScreen.class, "x"),
            STRIP_Y = field(LimitedHandledScreen.class, "y");
    /** {@code Screen.addDrawableChild}, protected; see {@link #standInMediumDrawer}. / 受保护的方法，见 {@link #standInMediumDrawer}。 */
    private static final Method ADD_DRAWABLE_CHILD = method(Screen.class, "addDrawableChild", Element.class);

    private enum Phase { TITLE, JOINING, STAGE, WARMUP, CASES, DONE }

    /**
     * The steps of one wheel scene: the staged state reaches the client, the key goes down until the wheel is open,
     * the open wheel is drawn (and shot), and for {@code wheel_pick} the key is let go and the pick checked. An editor
     * scene goes from {@code STAGING} to {@code EDITOR} (the editor open and drawn, then shot) and, when it edits, to
     * {@code EDITED} (the keys pressed and the settings checked, then shot).
     * 一个轮盘场景的步骤：布置的状态到达客户端；按下按键直到轮盘打开；绘制（并拍摄）打开的轮盘；{@code wheel_pick} 还要松开按键并检查选择。
     * 编辑界面场景从 {@code STAGING} 进入 {@code EDITOR}（编辑界面打开并绘制，然后拍摄）；需要编辑时再进入 {@code EDITED}
     * （按下按键并检查设置，然后拍摄）。
     */
    private enum WheelStep { STAGING, OPENING, HELD, PICKED, EDITOR, EDITED }

    /**
     * The steps of one self-select shot: the opening of the shot before is gone and the fake round is as the case
     * says; the server has opened this shot's opening and the mod has put up its screen; the row is read; the keys
     * and the server's part of the scene are done and everything of it is on screen (then it is shot).
     * 一张自选图片的步骤：上一张图片的开局阶段已消失，伪造对局符合用例；服务端已打开本图片的开局阶段，模组已显示其界面；已阅读
     * 指定的行；按键与服务端负责的部分都已完成，且其全部内容都已显示在屏幕上（随后拍摄）。
     */
    private enum SelfSelectStep { CLEARING, STAGING, READING, SETTLING }

    private volatile Phase phase = Phase.TITLE;
    private long phaseStartedAt = System.nanoTime();
    private List<HudSnapshotCase> cases = List.of();
    /** The noose scenes, one per entry of {@link #cases}; null in the HUD mode. / 套绳场景，与 {@link #cases} 一一对应；HUD 模式下为 null。 */
    private List<NooseSnapshotScene> nooseScenes;
    /** The wheel scenes, one per entry of {@link #cases}; null in the other modes. / 轮盘场景，与 {@link #cases} 一一对应；其他模式下为 null。 */
    private List<WheelSnapshotScene> wheelScenes;
    private WheelStep wheelStep = WheelStep.STAGING;
    /** When, and at which {@link #frames}, the running wheel scene entered its step. / 当前轮盘场景进入当前步骤的时刻与帧数。 */
    private long wheelStepAt;
    private long wheelStepFrame;
    /** The editor the running editor scene opened, or null. / 当前编辑界面场景打开的编辑界面；没有则为 null。 */
    private HotbarWheelEditScreen wheelEditor;
    /**
     * The team fight scenes, one per entry of {@link #cases}; null in the other modes.
     * 团队战场景，与 {@link #cases} 一一对应；其他模式下为 null。
     */
    private List<TeamFightSnapshotScene> teamFightScenes;
    /** The running team fight scene's open screen, or null before it is opened. / 当前团队战场景已打开的界面；尚未打开时为 null。 */
    private Screen teamFightScreen;
    private List<WardSnapshotScene> wardScenes;
    /** Zero, settled ward, then the optional hit/gain/break. / 先归零、再设定稳定值，最后可选地受击、增加或破碎。 */
    private int wardStep;
    /** The guide scenes in case order, null in other modes. / 按用例顺序排列的指南场景，其他模式为 null。 */
    private List<GuidebookSnapshotScene> guideScenes;
    private GuidebookScreen guide;
    /** The self-select shots, one per entry of {@link #cases}; null in the other modes. / 自选图片，与 {@link #cases} 一一对应；其他模式下为 null。 */
    private List<SelfSelectSnapshotScene.Shot> selfSelectShots;
    private SelfSelectStep selfSelectStep = SelfSelectStep.CLEARING;
    /** When, and at which {@link #frames}, the running self-select shot entered its step. / 当前自选图片进入当前步骤的时刻与帧数。 */
    private long selfSelectStepAt;
    private long selfSelectStepFrame;
    /**
     * Set on the server thread when a step of one self-select shot threw: that shot fails, the run goes on.
     * 某张自选图片的服务端步骤抛出异常时由服务器线程写入：该图片失败，运行继续。
     */
    private volatile String selfSelectFailure;
    private HudSnapshotBackdrop backdrop = HudSnapshotBackdrop.MID;
    /** The noose scenes' camera; the HUD cases keep their fixed one. / 套绳场景的镜头；HUD 用例保持其固定镜头。 */
    private float cameraYaw = CAMERA_YAW, cameraPitch = CAMERA_PITCH;
    private int caseIndex;
    private long caseStartedAt;
    /**
     * Since when the client has shown everything it was given of the case so far, or -1.
     * 客户端从何时起呈现了该用例目前已给出的全部内容；尚未呈现则为 -1。
     */
    private long readySince = -1;
    /** {@link #frames} at {@link #readySince}. / {@link #readySince} 时刻的 {@link #frames}。 */
    private long readySinceFrame;
    /** World frames rendered so far; render thread only. / 迄今渲染的世界帧数；仅渲染线程访问。 */
    private long frames;
    /** How many of the case's tasks the server has been asked to add. / 已请求服务端添加的用例任务数量。 */
    private int tasksGiven;
    private boolean closedAScreen;
    /** When the case's inventory screen was opened, or -1. / 用例的背包界面何时打开；未打开则为 -1。 */
    private long inventoryOpenedAt = -1;
    /** How often the running case's screen was opened again. / 当前用例的界面被重新打开的次数。 */
    private int inventoryReopens;
    /**
     * Client ticks in a row on which the open inventory did not match the case. One is forgiven: a bleed tick syncs the
     * lowered health before {@code HudSnapshotRound.pin} puts it back in the same server tick, and the client may run
     * a tick between the two packets. / 背包打开期间连续不符合用例的客户端刻数。容忍一刻：出血跳伤先同步降低后的血量，
     * {@code HudSnapshotRound.pin} 才在同一服务端刻内改回，客户端可能在两个数据包之间运行一刻。
     */
    private int inventoryMismatches;
    /** {@link #frames} at {@link #inventoryOpenedAt}. / {@link #inventoryOpenedAt} 时刻的 {@link #frames}。 */
    private long inventoryOpenedFrame;
    /**
     * Where the cursor is held while an inventory screen is open, in GUI pixels, or null. Re-applied every tick and
     * every frame, so a mouse moved over the window cannot change a picture.
     * 背包界面打开期间光标被固定的位置（GUI 像素）；未固定则为 null。每个 tick 与每帧都重新应用，因此鼠标划过窗口也不会改变图片。
     */
    private volatile double[] heldCursor;
    /**
     * Entity ids of the other players this client had when the case started: a spectator case's stand-ins must be new
     * entities, so the state of the case before can never pass for the case's own.
     * 用例开始时本客户端已有的其他玩家实体 id：旁观者用例的替身必须是新的实体，因此上一个用例的状态绝不会被当作本用例的状态。
     */
    private Set<Integer> staleStandIns = Set.of();
    /** The case's click has been made on the open screen. / 当前界面上已完成用例的点击。 */
    private boolean pressed;
    /** The Medium drawer the harness attached itself, or null. / 本工具自行挂上的通灵师抽屉；没有则为 null。 */
    private MediumHauntDrawer standInDrawer;
    private final List<String> saved = new ArrayList<>();
    private final List<String> failures = new ArrayList<>();
    /** Set on the server thread when a server-side step threw. / 服务端步骤抛出异常时由服务器线程写入。 */
    private volatile String serverFailure;
    /** Read by the shutdown hook. / 由关闭钩子读取。 */
    private volatile boolean failed;

    @Override
    public void onInitializeClient() {
        if (!HudSnapshotRunDirectory.enabled()) {
            return;
        }
        try {
            String mode = System.getProperty(MODE_PROPERTY, "hud").trim();
            if (mode.equals("noose")) {
                nooseScenes = NooseSnapshotScene.select(System.getProperty(CASES_PROPERTY));
                cases = nooseScenes.stream().map(NooseSnapshotScene::hudCase).toList();
                cameraPitch = nooseScenes.get(0).pitch();
                // The scenes need the wall (the instinct scene hides a noose behind it). / 场景需要墙（本能场景把套绳藏在墙后）。
                backdrop = HudSnapshotBackdrop.select(System.getProperty(HudSnapshotBackdrop.PROPERTY));
                if (backdrop.wall() == null) {
                    LOGGER.warn(TAG + "the noose scenes need a wall; using the mid backdrop instead of {}", backdrop.id());
                    backdrop = HudSnapshotBackdrop.MID;
                }
                ServerTickEvents.END_SERVER_TICK.register(NooseSnapshotStage::pin);
            } else if (mode.equals("wheel")) {
                wheelScenes = WheelSnapshotScene.select(System.getProperty(CASES_PROPERTY));
                cases = wheelScenes.stream().map(WheelSnapshotScene::hudCase).toList();
            } else if (mode.equals("teamfight")) {
                teamFightScenes = TeamFightSnapshotScene.select(System.getProperty(CASES_PROPERTY));
                cases = teamFightScenes.stream().map(TeamFightSnapshotScene::hudCase).toList();
                backdrop = HudSnapshotBackdrop.select(System.getProperty(HudSnapshotBackdrop.PROPERTY));
            } else if (mode.equals("ward")) {
                wardScenes = WardSnapshotScene.select(System.getProperty(CASES_PROPERTY));
                cases = wardScenes.stream().map(WardSnapshotScene::hudCase).toList();
                backdrop = HudSnapshotBackdrop.select(System.getProperty(HudSnapshotBackdrop.PROPERTY));
            } else if (mode.equals("selfselect")) {
                selfSelectShots = SelfSelectSnapshotScene.select(System.getProperty(CASES_PROPERTY));
                cases = selfSelectShots.stream().map(SelfSelectSnapshotScene.Shot::hudCase).toList();
                backdrop = HudSnapshotBackdrop.select(System.getProperty(HudSnapshotBackdrop.PROPERTY));
                // After the mod's own end-of-tick listener, which drops an opening nobody attempts to start.
                // 排在模组自己的刻末监听器（丢弃无人尝试开局的开局阶段）之后。
                ServerTickEvents.END_SERVER_TICK.register(SelfSelectSnapshotStage::tick);
            } else if (mode.equals("guidebook")) {
                guideScenes = GuidebookSnapshotScene.select(System.getProperty(CASES_PROPERTY));
                cases = guideScenes.stream().map(GuidebookSnapshotScene::hudCase).toList();
                backdrop = HudSnapshotBackdrop.select(System.getProperty(HudSnapshotBackdrop.PROPERTY));
            } else if (mode.isEmpty() || mode.equals("hud")) {
                cases = HudSnapshotCase.select(System.getProperty(CASES_PROPERTY));
                backdrop = HudSnapshotBackdrop.select(System.getProperty(HudSnapshotBackdrop.PROPERTY));
            } else {
                throw new IllegalArgumentException("unknown mode '" + mode
                        + "'; known modes: hud, noose, wheel, teamfight, ward, selfselect, guidebook");
            }
        } catch (IllegalArgumentException exception) {
            failures.add(exception.getMessage());
        }
        startWatchdog();
        // Vanilla's own stop always exits with 0. A failed run stops the same clean way, and this hook, which runs
        // inside that exit, turns the code into 1 after the other hooks have had time to flush the log.
        // 原版自身的停止流程总是以 0 退出。失败的运行以同样干净的方式停止，由这个在退出过程中运行的钩子把退出码改为 1；
        // 它会先等其他钩子把日志写完。
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            if (failed) {
                try {
                    Thread.sleep(750);
                } catch (InterruptedException ignored) {
                    // Exit with the failure code right away. / 立即以失败码退出。
                }
                Runtime.getRuntime().halt(1);
            }
        }, "SparkDLC HUD snapshot exit code"));
        // The integrated server runs in this JVM, so its tick event is registered from here as well.
        // 内置服务器运行在同一个 JVM 里，因此它的 tick 事件也从这里注册。
        ServerTickEvents.END_SERVER_TICK.register(HudSnapshotRound::pin);
        // Stand-in shop entries of a paging case; no case asks for any, no entry is added (both sides share this JVM).
        // 分页用例的替身商品；用例不需要时不追加任何商品（两端共用本 JVM）。
        BuildShopEntries.EVENT.register(HudSnapshotRound::appendStandInShop);
        WorldRenderEvents.END.register(context -> {
            frames++;
            applyHeldCursor(MinecraftClient.getInstance(), false);
        });
        ClientTickEvents.END_CLIENT_TICK.register(this::tick);
    }

    private void tick(MinecraftClient client) {
        if (phase == Phase.DONE) {
            return;
        }
        try {
            step(client);
        } catch (Throwable throwable) {
            LOGGER.error(TAG + "unexpected failure in phase {}", phase, throwable);
            failures.add("unexpected failure in phase " + phase + ": " + throwable);
            finish(client);
        }
    }

    private void step(MinecraftClient client) throws Exception {
        switch (phase) {
            case TITLE -> {
                // The loading overlay stays up until the first resource reload is over. / 首次资源重载结束前加载遮罩一直存在。
                if (client.getOverlay() != null) {
                    phaseStartedAt = System.nanoTime();
                    return;
                }
                if (!failures.isEmpty()) {
                    finish(client);
                    return;
                }
                if (!(client.currentScreen instanceof TitleScreen) && phaseMillis() < TITLE_PATIENCE_MS) {
                    return;
                }
                enter(Phase.JOINING);
                createWorld(client);
            }
            case JOINING -> {
                String missing = notJoined(client);
                if (missing == null) {
                    reportWindow(client);
                    enter(Phase.STAGE);
                    boolean noose = nooseScenes != null;
                    onServer(client, player -> {
                        HudSnapshotRound.buildStage(player.getServerWorld(), backdrop);
                        if (noose) {
                            NooseSnapshotStage.build(player.getServerWorld());
                        }
                    });
                } else if (phaseMillis() > JOIN_TIMEOUT_MS) {
                    failures.add("the throwaway world was not joined: " + missing);
                    finish(client);
                }
            }
            case STAGE -> {
                if (serverFailure != null) {
                    failures.add(serverFailure);
                    finish(client);
                } else if (phaseMillis() >= STAGE_LIGHTING_MS) {
                    enter(Phase.WARMUP);
                    HudSnapshotCase first = cases.get(0);
                    boolean noose = nooseScenes != null;
                    float yaw = cameraYaw, pitch = cameraPitch;
                    onServer(client, player -> {
                        LOGGER.info(TAG + "{}", HudSnapshotRound.begin(player, backdrop, first, yaw, pitch));
                        if (noose) {
                            NooseSnapshotStage.begin(player);
                        }
                    });
                }
            }
            case WARMUP -> {
                holdCamera(client, cameraYaw, cameraPitch);
                if (serverFailure != null) {
                    failures.add(serverFailure);
                    finish(client);
                } else if (phaseMillis() >= WARMUP_MS && onStage(client, cases.get(0))) {
                    enter(Phase.CASES);
                    caseIndex = 0;
                    startCase(client);
                } else if (phaseMillis() > WARMUP_TIMEOUT_MS) {
                    failures.add("the player never arrived on the stage at " + HudSnapshotRound.STAGE + ": it is at "
                            + (client.player == null ? null : client.player.getBlockPos()));
                    finish(client);
                }
            }
            case CASES -> {
                if (nooseScenes != null) {
                    sceneTick(client);
                } else if (wheelScenes != null) {
                    wheelTick(client);
                } else if (teamFightScenes != null) {
                    teamFightTick(client);
                } else if (selfSelectShots != null) {
                    selfSelectTick(client);
                } else {
                    caseTick(client);
                }
            }
            case DONE -> {
            }
        }
    }

    private void enter(Phase next) {
        phase = next;
        phaseStartedAt = System.nanoTime();
    }

    private long phaseMillis() {
        return millisSince(phaseStartedAt);
    }

    private static long millisSince(long nanoTime) {
        return (System.nanoTime() - nanoTime) / 1_000_000L;
    }

    /**
     * A void superflat world: sky everywhere, no mobs, no structures, noon for ever. Created through the same call
     * the title screen's demo button uses, so no screen is clicked.
     * 虚空超平坦世界：到处都是天空，没有生物、没有结构，永远是正午。通过标题界面试玩按钮所用的同一个调用创建，因此不需要点击任何界面。
     */
    private static void createWorld(MinecraftClient client) {
        GameRules rules = new GameRules();
        rules.get(GameRules.DO_DAYLIGHT_CYCLE).set(false, null);
        rules.get(GameRules.DO_WEATHER_CYCLE).set(false, null);
        rules.get(GameRules.DO_MOB_SPAWNING).set(false, null);
        LevelInfo level = new LevelInfo(HudSnapshotRunDirectory.WORLD_NAME, GameMode.ADVENTURE, false,
                Difficulty.PEACEFUL, true, rules, DataConfiguration.SAFE_MODE);
        LOGGER.info(TAG + "creating the throwaway world '{}'", HudSnapshotRunDirectory.WORLD_NAME);
        client.createIntegratedServerLoader().createAndStart(HudSnapshotRunDirectory.WORLD_NAME, level,
                new GeneratorOptions(0L, false, false), HudSnapshotClient::voidDimensions, client.currentScreen);
    }

    private static DimensionOptionsRegistryHolder voidDimensions(DynamicRegistryManager registries) {
        FlatChunkGeneratorConfig theVoid = registries.get(RegistryKeys.FLAT_LEVEL_GENERATOR_PRESET)
                .entryOf(FlatLevelGeneratorPresets.THE_VOID).value().settings();
        return registries.get(RegistryKeys.WORLD_PRESET).entryOf(WorldPresets.FLAT).value()
                .createDimensionsRegistryHolder().with(registries, new FlatChunkGenerator(theVoid));
    }

    /** What still stands between the client and the joined world, or null. / 客户端距离进入世界还差什么；已进入则为 null。 */
    private static String notJoined(MinecraftClient client) {
        if (client.player == null || client.world == null || client.getServer() == null) {
            return "no player yet (screen " + screenName(client) + ")";
        }
        if (client.getOverlay() != null || client.currentScreen != null) {
            return "screen " + screenName(client) + " is still up";
        }
        if (!SparkDlcServerConnection.isConfirmedServer()) {
            return "the integrated server was not confirmed as a SparkDLC server by the handshake";
        }
        return null;
    }

    private static void reportWindow(MinecraftClient client) {
        int width = client.getWindow().getFramebufferWidth();
        int height = client.getWindow().getFramebufferHeight();
        double scale = client.getWindow().getScaleFactor();
        if (width != WINDOW_WIDTH || height != WINDOW_HEIGHT || scale != HudSnapshotRunDirectory.GUI_SCALE) {
            LOGGER.warn(TAG + "the window is {}x{} at GUI scale {}, not {}x{} at {}: the pictures will differ from "
                    + "other runs", width, height, scale, WINDOW_WIDTH, WINDOW_HEIGHT, HudSnapshotRunDirectory.GUI_SCALE);
        } else {
            LOGGER.info(TAG + "window {}x{} at GUI scale {}, language {}", width, height, scale,
                    client.getLanguageManager().getLanguage());
        }
    }

    /**
     * The player is on the stage, or, when the first case is a spectator case (whose server steps already run during
     * the warm-up), possibly already at the spectator's viewpoint.
     * 玩家位于台子上；若第一个用例是旁观者用例（其服务端步骤在预热期间就已开始），也可能已在旁观者的观看位置。
     */
    private static boolean onStage(MinecraftClient client, HudSnapshotCase first) {
        ClientPlayerEntity player = client.player;
        return player != null && client.currentScreen == null && client.getOverlay() == null
                && (player.getBlockPos().isWithinDistance(HudSnapshotRound.STAGE, 1.5) || first.watchesAsSpectator()
                && player.getPos().isInRange(HudSnapshotSpectators.VIEWER, 1.5));
    }

    private void startCase(MinecraftClient client) {
        HudSnapshotCase snapshotCase = cases.get(caseIndex);
        caseStartedAt = System.nanoTime();
        readySince = -1;
        tasksGiven = 0;
        inventoryOpenedAt = -1;
        inventoryReopens = 0;
        inventoryMismatches = 0;
        heldCursor = null;
        int guiScale = guiScale(client, snapshotCase);
        if (client.options.getGuiScale().getValue() != guiScale) {
            // The window stays 1280x720; only the scaled size changes (scale 2: 640x360). The readiness check waits
            // for the new factor. / 窗口保持 1280x720，只改变缩放后的尺寸（缩放 2：640x360）。就绪检查会等待新的缩放系数。
            client.options.getGuiScale().setValue(guiScale);
            client.onResolutionChanged();
        }
        if (!client.getLanguageManager().getLanguage().equals(snapshotCase.language())) {
            // Only the translations are reloaded, as a language change needs; the readiness check waits for it.
            // 只重新加载译文，语言切换只需这一步；就绪检查会等待它。
            client.getLanguageManager().setLanguage(snapshotCase.language());
            client.getLanguageManager().reload(client.getResourceManager());
            LOGGER.info(TAG + "language switched to {}", client.getLanguageManager().getLanguage());
        }
        Set<Integer> stale = new HashSet<>();
        if (client.world != null) {
            for (AbstractClientPlayerEntity other : client.world.getPlayers()) {
                if (other != client.player) {
                    stale.add(other.getId());
                }
            }
        }
        staleStandIns = stale;
        LOGGER.info(TAG + "case '{}' ({}/{})", snapshotCase.name(), caseIndex + 1, cases.size());
        if (wardScenes != null) {
            wardStep = 0;
            onServer(client, player -> {
                HudSnapshotRound.apply(player, snapshotCase);
                Wards.clear(player);
            });
            return;
        }
        if (wheelScenes != null) {
            // The slot every wheel scene starts from. The selected slot is the client's own; vanilla syncs it to the
            // server. / 每个轮盘场景开始时的槽位。所选槽位由客户端决定，原版会把它同步给服务端。
            if (client.player != null) {
                client.player.getInventory().selectedSlot = WheelSnapshotScene.IN_HAND;
            }
            // The scene's wheel positions, live and in memory only (the editor writes the file when it closes).
            // 场景的轮盘位置，立即生效且只在内存中（编辑界面关闭时才写文件）。
            WheelSnapshotScene scene = wheelScenes.get(caseIndex);
            SparkDlcClientSettings.setHotbarWheelSlots(scene.bindings());
            if (!Arrays.equals(scene.bindings(), SparkDlcClientConfig.defaultHotbarWheelSlots())) {
                LOGGER.info(TAG + "scene '{}': wheel positions {}", scene.fileName(), Arrays.toString(scene.bindings()));
            }
            enterWheelStep(WheelStep.STAGING);
            onServer(client, player -> HudSnapshotRound.apply(player, snapshotCase));
            return;
        }
        if (selfSelectShots != null) {
            enterSelfSelectStep(SelfSelectStep.CLEARING);
            selfSelectFailure = null;
            onServer(client, player -> {
                SelfSelectSnapshotStage.clear(player);
                HudSnapshotRound.apply(player, snapshotCase);
            });
            return;
        }
        if (nooseScenes == null) {
            onServer(client, player -> HudSnapshotRound.apply(player, snapshotCase));
            return;
        }
        NooseSnapshotScene scene = nooseScenes.get(caseIndex);
        cameraYaw = NooseSnapshotScene.CAMERA_YAW;
        cameraPitch = scene.pitch();
        onServer(client, player -> {
            HudSnapshotRound.apply(player, snapshotCase);
            NooseSnapshotStage.stage(player, scene);
        });
    }

    /**
     * One client tick of a noose scene: once the client has shown the staged state for {@link #SCENE_SETTLE_MS} and
     * {@link #SCENE_SETTLE_FRAMES}, the whole window is saved. A noose scene opens no screen; whatever did is closed.
     * 套绳场景的一个客户端 tick：客户端呈现已布置的状态满 {@link #SCENE_SETTLE_MS} 与 {@link #SCENE_SETTLE_FRAMES} 之后，保存整个窗口。
     * 套绳场景不会打开界面；无论是什么打开的都关掉。
     */
    private void sceneTick(MinecraftClient client) throws Exception {
        NooseSnapshotScene scene = nooseScenes.get(caseIndex);
        holdCamera(client, cameraYaw, cameraPitch);
        if (client.currentScreen != null) {
            if (!closedAScreen) {
                LOGGER.warn(TAG + "closing unexpected screen {}", screenName(client));
                closedAScreen = true;
            }
            client.setScreen(null);
        }
        scene.holdKeys();
        String missing = serverFailure != null ? serverFailure : scene.notInState(client);
        if (missing == null) {
            if (readySince < 0) {
                readySince = System.nanoTime();
                readySinceFrame = frames;
            }
            long drawn = frames - readySinceFrame;
            if (millisSince(readySince) >= SCENE_SETTLE_MS && drawn >= SCENE_SETTLE_FRAMES) {
                Path directory = client.runDirectory.toPath().resolve(HudSnapshotRunDirectory.SNAPSHOT_DIRECTORY);
                HudSnapshotImages.saveWindow(client, directory, scene.fileName());
                saved.add(scene.fileName());
                LOGGER.info(TAG + "saved {} ({} frames in {} ms after the state arrived)",
                        directory.resolve(scene.fileName() + ".png").toAbsolutePath(), drawn, millisSince(readySince));
                nextCase(client);
            }
            return;
        }
        readySince = -1;
        String trouble = HudSnapshotRound.trouble();
        if (serverFailure != null || trouble != null) {
            failures.add("scene '" + scene.fileName() + "' and every later one: " + (trouble != null ? trouble : missing));
            finish(client);
        } else if (millisSince(caseStartedAt) > CASE_TIMEOUT_MS) {
            failures.add("scene '" + scene.fileName() + "': the client never showed the state (" + missing + ")");
            nextCase(client);
        }
    }

    /**
     * One client tick of a self-select shot. The harness never opens, closes or feeds the opening screen: the mod's
     * watcher does, from the board the server syncs. Here we press keys, stand in for the voice threads and wait.
     * Every step goes on only when this client's own board equals what
     * the server would send ({@link SelfSelectSnapshotStage#shown}), and the picture is taken only after the sealed
     * clock and any expected emotes have arrived.
     * 自选图片的一个客户端 tick。本工具从不打开、关闭界面，也不向它塞数据：这些由模组的监视逻辑根据服务端同步的告示板完成。这里
     * 经由界面自己的按键处理按键、模拟语音线程并等待：每一步都要等本客户端自己的告示板与服务端会发出的内容
     * （{@link SelfSelectSnapshotStage#shown}）一致才继续，且只在“封口”的计时与预期的表情都到达后拍摄。
     */
    private void selfSelectTick(MinecraftClient client) throws Exception {
        SelfSelectSnapshotScene.Shot shot = selfSelectShots.get(caseIndex);
        SelfSelectSnapshotScene scene = shot.scene();
        HudSnapshotCase snapshotCase = cases.get(caseIndex);
        holdCamera(client, CAMERA_YAW, CAMERA_PITCH);
        String trouble = HudSnapshotRound.trouble();
        if (serverFailure != null || trouble != null) {
            failures.add("scene '" + shot.fileName() + "' and every later one: "
                    + (trouble != null ? trouble : serverFailure));
            finish(client);
            return;
        }
        String failure = selfSelectFailure != null ? selfSelectFailure : SelfSelectSnapshotStage.takeFailure();
        if (failure != null) {
            selfSelectFailure = null;
            failures.add("scene '" + shot.fileName() + "': " + failure);
            nextCase(client);
            return;
        }
        long drawn = frames - selfSelectStepFrame;
        boolean timedOut = millisSince(selfSelectStepAt) > CASE_TIMEOUT_MS;
        switch (selfSelectStep) {
            case CLEARING -> {
                String missing = notInState(client, snapshotCase, 0, false, staleStandIns);
                if (missing == null && client.world != null
                        && SelfSelectComponent.KEY.get(client.world.getScoreboard()).isOpen()) {
                    missing = "the opening of the scene before is still open";
                }
                if (missing == null) {
                    enterSelfSelectStep(SelfSelectStep.STAGING);
                    onServerForShot(client, player -> LOGGER.info(TAG + "{}", SelfSelectSnapshotStage.stage(player, shot)));
                } else if (timedOut) {
                    failures.add("scene '" + shot.fileName() + "': the client never showed the state before the "
                            + "opening (" + missing + ")");
                    nextCase(client);
                }
            }
            case STAGING -> {
                String missing = selfSelectMissing(client, shot, false);
                if (missing != null) {
                    readySince = -1;
                    if (timedOut) {
                        failures.add("scene '" + shot.fileName() + "': the opening screen never showed the staged "
                                + "opening (" + missing + ")");
                        nextCase(client);
                    }
                    return;
                }
                if (readySince < 0) {
                    readySince = System.nanoTime();
                    readySinceFrame = frames;
                }
                if (millisSince(readySince) < SELF_SELECT_KEY_MS || frames - readySinceFrame < SELF_SELECT_KEY_FRAMES) {
                    return;
                }
                scene.read(client.currentScreen);
                LOGGER.info(TAG + "scene '{}': opening screen up ({}x{} scaled), arrow-down pressed {} time(s)",
                        shot.fileName(), client.currentScreen.width, client.currentScreen.height, scene.reads());
                enterSelfSelectStep(SelfSelectStep.READING);
            }
            case READING -> {
                String missing = selfSelectMissing(client, shot, false);
                if (missing != null) {
                    failures.add("scene '" + shot.fileName() + "': the opening changed while it was read (" + missing
                            + ")");
                    nextCase(client);
                    return;
                }
                if (millisSince(selfSelectStepAt) < SELF_SELECT_KEY_MS || drawn < SELF_SELECT_KEY_FRAMES) {
                    return;
                }
                if (scene.pick() == SelfSelectSnapshotScene.Pick.ENTER || scene == SelfSelectSnapshotScene.EMOTE_POP) {
                    SelfSelectSnapshotScene.press(client.currentScreen, GLFW.GLFW_KEY_ENTER);
                    LOGGER.info(TAG + "scene '{}': Enter pressed for {}", shot.fileName(),
                            scene == SelfSelectSnapshotScene.EMOTE_POP ? "the first emote" : "the row being read");
                }
                readySince = -1;
                enterSelfSelectStep(SelfSelectStep.SETTLING);
                onServerForShot(client, player -> LOGGER.info(TAG + "{}", SelfSelectSnapshotStage.act(player, shot)));
            }
            case SETTLING -> {
                String missing = selfSelectMissing(client, shot, true);
                if (missing != null) {
                    readySince = -1;
                    if (timedOut) {
                        failures.add("scene '" + shot.fileName() + "': the client never showed the whole scene ("
                                + missing + ")");
                        nextCase(client);
                    }
                    return;
                }
                if (readySince < 0) {
                    readySince = System.nanoTime();
                    readySinceFrame = frames;
                }
                long settled = frames - readySinceFrame;
                if (scene == SelfSelectSnapshotScene.EMOTE_POP) {
                    // The last rendered frame should catch the bounce, before the one-second pop fades.
                    // 取上一帧，赶在一秒钟的弹出动画淡去之前拍下回弹。
                    long age = SelfSelectEmoteLog.now() - SelfSelectClient.emotes().lines().getLast().arrivedMillis();
                    if (age >= 50L * SelfSelectEmoteArt.POP_TICKS) {
                        failures.add("scene '" + shot.fileName() + "': missed the emote pop at " + age + " ms");
                        nextCase(client);
                        return;
                    }
                    if (age < 300 || settled < 2) {
                        return;
                    }
                } else if (millisSince(readySince) < SCENE_SETTLE_MS || settled < SCENE_SETTLE_FRAMES) {
                    return;
                }
                SelfSelectComponent board = SelfSelectComponent.KEY.get(client.world.getScoreboard());
                Path directory = client.runDirectory.toPath().resolve(HudSnapshotRunDirectory.SNAPSHOT_DIRECTORY);
                HudSnapshotImages.saveWindow(client, directory, shot.fileName());
                saved.add(shot.fileName());
                LOGGER.info(TAG + "saved {} ({} frames in {} ms after the scene arrived; {} with {} ticks left, view {})",
                        directory.resolve(shot.fileName() + ".png").toAbsolutePath(), settled, millisSince(readySince),
                        board.phase(), board.ticksLeft(), board.localView());
                nextCase(client);
            }
        }
    }

    /**
     * Wait for real echoes, including the client's own request which may trail the board. Without a voice server,
     * supply only the two microphone events on each settling tick. The roster still comes from the opening.
     * 等待真实回传，包括可能晚于告示板到达的本地请求。没有语音服务器，每个等待刻只模拟两路麦克风事件；名单仍来自开局阶段。
     */
    private static String missingSignals(SelfSelectSnapshotScene scene, SelfSelectComponent.View view) {
        List<SelfSelectEmoteLog.Line> lines = SelfSelectClient.emotes().lines();
        if (scene == SelfSelectSnapshotScene.EMOTE_POP) {
            if (lines.size() != 1 || !lines.getFirst().self() || lines.getFirst().number() != view.selfNumber()
                    || lines.getFirst().emote() != SelfSelectEmote.LET_ME_PICK
                    || view.choice() >= 0 || view.options().size() <= scene.reads()
                    || !view.options().get(scene.reads()).equals(lines.getFirst().role())) {
                return "expected an echo for the row being read, with no pick, got " + lines;
            }
            return null;
        }
        int seen = 0;
        for (SelfSelectSnapshotScene.Line line : scene.chat()) {
            if (line instanceof SelfSelectSnapshotScene.Signal signal) {
                if (seen >= lines.size() || lines.get(seen).emote().id() != signal.packet().emote()
                        || lines.get(seen).numbered() != (scene.seat() == SelfSelectComponent.Seat.KILLER)
                        || (lines.get(seen).role() != null) != (signal.packet().option() >= 0)) {
                    return "expected " + signal.packet() + " at position " + seen + ", got " + lines;
                }
                seen++;
            }
        }
        if (lines.size() != seen) {
            return "expected " + seen + " emotes, got " + lines;
        }
        if (scene == SelfSelectSnapshotScene.KILLER_EMOTES && (view.choice() < 0
                || view.choice() == view.options().size() - 1
                || view.mates().stream().filter(mate -> mate.choice() == view.choice()).count() != 2)) {
            return "expected two requests for the same special, got " + view;
        }
        if (scene == SelfSelectSnapshotScene.WITCH_TALKERS) {
            if (lines.getFirst().afterChat() < 0 || lines.getLast().afterChat() <= lines.getFirst().afterChat()) {
                return "expected each emote to follow a different text line, got " + lines;
            }
            SelfSelectTalkers talkers = SelfSelectClient.talkers();
            long now = SelfSelectTalkers.now();
            talkers.speaking(now);
            for (SelfSelectComponent.Mate mate : view.mates()) {
                if (mate.name().equals("Lumi")) {
                    talkers.heard(mate.id(), now);
                }
            }
            if (talkers.talking(now).size() != 2) {
                return "expected the local microphone and Lumi, got " + talkers.talking(now);
            }
        }
        return null;
    }

    private void enterSelfSelectStep(SelfSelectStep next) {
        selfSelectStep = next;
        selfSelectStepAt = System.nanoTime();
        selfSelectStepFrame = frames;
        readySince = -1;
    }

    /**
     * What stands between this client and the staged opening as the server holds it, or null: the server's note is of
     * this shot (sealed or not, as asked), the mod has its opening screen up, and the board synced here has the same
     * phase, clock and view. Once sealed, check the relayed signals too. Never reads the screen's own state.
     * 本客户端与服务端所维持的已布置开局阶段之间还差什么；不差则为 null：服务端的记录属于本图片（是否已封口与要求一致），模组已
     * 显示其开局界面，并且同步到这里的告示板有相同的阶段、计时与视图。封口后还检查转发的信号，从不读取界面自身的状态。
     */
    private static String selfSelectMissing(MinecraftClient client, SelfSelectSnapshotScene.Shot shot, boolean sealed) {
        if (client.player == null || client.world == null) {
            return "no player";
        }
        SelfSelectSnapshotStage.Shown shown = SelfSelectSnapshotStage.shown();
        if (shown == null || !shown.shot().equals(shot.fileName())) {
            return "the server has not staged the scene";
        }
        if (shown.sealed() != sealed) {
            return sealed ? "the server has not finished the scene (a pick by Enter has not reached it, or its step "
                    + "has not run)" : "the scene is sealed already";
        }
        if (!(client.currentScreen instanceof SelfSelectScreen) || client.getOverlay() != null) {
            return "screen " + screenName(client) + " is up, not the opening screen";
        }
        SelfSelectComponent board = SelfSelectComponent.KEY.get(client.world.getScoreboard());
        List<String> missing = new ArrayList<>();
        if (board.phase() != shown.phase()) {
            missing.add("phase is " + board.phase() + ", not " + shown.phase());
        }
        if (board.ticksLeft() != shown.ticksLeft()) {
            missing.add("clock is " + board.ticksLeft() + ", not " + shown.ticksLeft());
        }
        if (!board.localView().equals(shown.view())) {
            missing.add("view is " + board.localView() + ", not " + shown.view());
        }
        if (!missing.isEmpty()) {
            return String.join("; ", missing);
        }
        return sealed ? missingSignals(shot.scene(), board.localView()) : null;
    }

    /**
     * Runs a step of the running self-select shot on the server thread; a failure there fails that shot only.
     * 在服务器线程上执行当前自选图片的一步；其失败只判该图片失败。
     */
    private void onServerForShot(MinecraftClient client, Consumer<ServerPlayerEntity> step) {
        onServer(client, player -> {
            try {
                step.accept(player);
            } catch (RuntimeException exception) {
                LOGGER.error(TAG + "server-side step of a self-select scene failed", exception);
                selfSelectFailure = "server-side step failed: " + exception;
            }
        });
    }

    /**
     * One client tick of a wheel scene, at the end of the tick; the wheel reads its key at the start of the next one,
     * and a pick it makes there is applied by vanilla's hotbar keys later in that same tick. A wheel scene opens no
     * screen but the editor of an editor scene; whatever else did is closed.
     * 轮盘场景的一个客户端 tick，在 tick 结束时运行；轮盘在下一个 tick 开始时读取其按键，它在那里作出的选择由原版快捷栏数字键在同一
     * tick 稍后应用。轮盘场景除编辑界面场景的编辑界面外不会打开界面；其他任何东西打开的都关掉。
     */
    private void wheelTick(MinecraftClient client) throws Exception {
        WheelSnapshotScene scene = wheelScenes.get(caseIndex);
        HudSnapshotCase snapshotCase = cases.get(caseIndex);
        holdCamera(client, CAMERA_YAW, CAMERA_PITCH);
        if (client.currentScreen != null && client.currentScreen != wheelEditor) {
            if (!closedAScreen) {
                LOGGER.warn(TAG + "closing unexpected screen {}", screenName(client));
                closedAScreen = true;
            }
            client.setScreen(null);
            closeWheel(client);
        }
        if (wheelEditor == null) {
            // With the editor up the mouse is the screen's, as vanilla left it. / 编辑界面打开时鼠标归界面所有，保持原版的状态。
            MOUSE_LOCKED.setBoolean(client.mouse, true);
        }
        String trouble = serverFailure != null ? serverFailure : HudSnapshotRound.trouble();
        ClientPlayerEntity player = client.player;
        if (trouble != null || player == null) {
            failures.add("scene '" + scene.fileName() + "' and every later one: "
                    + (trouble != null ? trouble : "no player"));
            closeWheel(client);
            finish(client);
            return;
        }
        switch (wheelStep) {
            case STAGING -> {
                WheelSnapshotScene.holdKey(client, false);
                player.getInventory().selectedSlot = WheelSnapshotScene.IN_HAND;
                String missing = notInState(client, snapshotCase, 0, false, staleStandIns);
                if (missing == null && HotbarWheel.isOpen()) {
                    missing = "the wheel is still open";
                }
                if (missing != null) {
                    readySince = -1;
                    if (millisSince(caseStartedAt) > CASE_TIMEOUT_MS) {
                        failures.add("scene '" + scene.fileName() + "': the client never showed the state (" + missing
                                + ")");
                        closeWheel(client);
                        nextCase(client);
                    }
                    return;
                }
                if (readySince < 0) {
                    readySince = System.nanoTime();
                    readySinceFrame = frames;
                }
                // The top-left HUD is in the picture too, so its easing settles first, as for a HUD case.
                // 左上角 HUD 也在图片里，因此与 HUD 用例一样先等其缓动稳定。
                long drawn = frames - readySinceFrame;
                boolean eased = moodEased(client, snapshotCase);
                if (millisSince(readySince) >= SETTLE_MS && drawn >= SETTLE_FRAMES
                        && (eased || drawn >= SETTLE_FRAMES + EASING_GRACE_FRAMES)) {
                    if (scene.opensEditor()) {
                        openWheelEditor(client, scene);
                        enterWheelStep(WheelStep.EDITOR);
                    } else {
                        WheelSnapshotScene.holdKey(client, true);
                        enterWheelStep(WheelStep.OPENING);
                    }
                }
            }
            case OPENING -> {
                WheelSnapshotScene.holdKey(client, true);
                if (HotbarWheel.isOpen()) {
                    aimWheel(scene);
                    enterWheelStep(WheelStep.HELD);
                    LOGGER.info(TAG + "scene '{}': wheel open{}", scene.fileName(),
                            scene.aimSlot() < 0 ? ", not aimed" : ", aimed at slot " + scene.aimSlot());
                } else if (millisSince(wheelStepAt) > WHEEL_OPEN_TIMEOUT_MS) {
                    failures.add("scene '" + scene.fileName() + "': the wheel did not open while its key was held "
                            + "(cursor locked " + client.mouse.isCursorLocked() + ")");
                    closeWheel(client);
                    nextCase(client);
                }
            }
            case HELD -> {
                WheelSnapshotScene.holdKey(client, true);
                if (!HotbarWheel.isOpen()) {
                    failures.add("scene '" + scene.fileName() + "': the wheel closed while its key was held");
                    closeWheel(client);
                    nextCase(client);
                    return;
                }
                // Every tick: a mouse moved over a focused window would move the pointer as well. Each aim adds to the
                // pointer, which the session holds at its reach, so the direction stays the scene's.
                // 每个 tick 都瞄准：鼠标划过获得焦点的窗口也会移动指针。每次瞄准都累加到指针上，而会话把指针限制在最远距离内，
                // 因此方向始终是场景指定的方向。
                aimWheel(scene);
                String missing = notInState(client, snapshotCase, 0, false, staleStandIns);
                if (missing == null && player.getInventory().selectedSlot != WheelSnapshotScene.IN_HAND) {
                    missing = "slot " + player.getInventory().selectedSlot + " is in hand";
                }
                if (missing != null) {
                    if (millisSince(caseStartedAt) > 2 * CASE_TIMEOUT_MS) {
                        failures.add("scene '" + scene.fileName() + "': the state changed while the wheel was open ("
                                + missing + ")");
                        closeWheel(client);
                        nextCase(client);
                    } else {
                        // The settle time starts again once the state is back. / 状态恢复后重新开始计算稳定时间。
                        enterWheelStep(WheelStep.HELD);
                    }
                    return;
                }
                long drawn = frames - wheelStepFrame;
                if (millisSince(wheelStepAt) < WHEEL_SETTLE_MS || drawn < WHEEL_SETTLE_FRAMES) {
                    return;
                }
                if (scene.picks()) {
                    // Let go with the aim on the slot: the wheel picks at the start of the next tick.
                    // 在瞄准该槽位时松开：轮盘在下一个 tick 开始时选中。
                    WheelSnapshotScene.holdKey(client, false);
                    enterWheelStep(WheelStep.PICKED);
                    return;
                }
                saveWheel(client, scene, drawn);
                closeWheel(client);
                nextCase(client);
            }
            case PICKED -> {
                WheelSnapshotScene.holdKey(client, false);
                long drawn = frames - wheelStepFrame;
                if (millisSince(wheelStepAt) < PICK_SETTLE_MS || drawn < WHEEL_SETTLE_FRAMES) {
                    return;
                }
                int selected = player.getInventory().selectedSlot;
                if (selected != scene.aimSlot()) {
                    failures.add("scene '" + scene.fileName() + "': letting go of the key left slot " + selected
                            + " in hand, not " + scene.aimSlot());
                }
                if (HotbarWheel.isOpen()) {
                    failures.add("scene '" + scene.fileName() + "': the wheel is still open after the pick");
                }
                LOGGER.info(TAG + "scene '{}': after letting go, slot {} is in hand and the wheel is {}",
                        scene.fileName(), selected, HotbarWheel.isOpen() ? "open" : "closed");
                saveWheel(client, scene, drawn);
                closeWheel(client);
                player.getInventory().selectedSlot = WheelSnapshotScene.IN_HAND;
                nextCase(client);
            }
            case EDITOR, EDITED -> {
                WheelSnapshotScene.holdKey(client, false);
                if (wheelEditor == null || client.currentScreen != wheelEditor) {
                    failures.add("scene '" + scene.fileName() + "': the wheel editor did not stay open (screen "
                            + screenName(client) + ")");
                    closeWheelEditor(client);
                    nextCase(client);
                    return;
                }
                applyHeldCursor(client, false);
                // The editor is the one screen allowed up. / 编辑界面是唯一允许打开的界面。
                String missing = notInState(client, snapshotCase, 0, true, staleStandIns);
                if (missing == null && player.getInventory().selectedSlot != WheelSnapshotScene.IN_HAND) {
                    missing = "slot " + player.getInventory().selectedSlot + " is in hand";
                }
                if (missing != null) {
                    if (millisSince(caseStartedAt) > 2 * CASE_TIMEOUT_MS) {
                        failures.add("scene '" + scene.fileName() + "': the state changed while the wheel editor was "
                                + "open (" + missing + ")");
                        closeWheelEditor(client);
                        nextCase(client);
                    } else {
                        // The settle time starts again once the state is back. / 状态恢复后重新开始计算稳定时间。
                        enterWheelStep(wheelStep);
                    }
                    return;
                }
                long drawn = frames - wheelStepFrame;
                if (millisSince(wheelStepAt) < WHEEL_SETTLE_MS || drawn < WHEEL_SETTLE_FRAMES) {
                    return;
                }
                if (wheelStep == WheelStep.EDITOR && scene.editsInEditor()) {
                    editInWheelEditor(client, scene);
                    // The picture is taken one settle time after the keys. / 按键之后再过一个稳定时间才拍摄。
                    enterWheelStep(WheelStep.EDITED);
                    return;
                }
                saveWheel(client, scene, drawn);
                closeWheelEditor(client);
                nextCase(client);
            }
        }
    }

    private void enterWheelStep(WheelStep next) {
        wheelStep = next;
        wheelStepAt = System.nanoTime();
        wheelStepFrame = frames;
    }

    /** The scene's aim, if it has one, through the wheel's own look hook. / 经由轮盘自己的视角钩子执行场景的瞄准（如有）。 */
    private static void aimWheel(WheelSnapshotScene scene) {
        if (scene.aimSlot() >= 0) {
            double[] aim = scene.aim();
            HotbarWheel.onLook(aim[0], aim[1]);
        }
    }

    /**
     * Shuts the wheel without picking, as a right click does, then lets go of its key; the wheel stays shut until the
     * key is up, which it is from here on. / 像右键一样不选中地关闭轮盘，然后松开其按键；轮盘在按键松开前保持关闭，而按键
     * 从此处起就是松开的。
     */
    private static void closeWheel(MinecraftClient client) {
        if (HotbarWheel.isOpen()) {
            HotbarWheel.onMouseButton(GLFW.GLFW_MOUSE_BUTTON_RIGHT, GLFW.GLFW_PRESS);
        }
        WheelSnapshotScene.holdKey(client, false);
    }

    /**
     * Opens a fresh wheel editor in the world, as its settings row would without a parent, and holds the cursor at the
     * top edge of the screen's middle, off the editor's ring, cells and buttons, so a mouse over the window changes
     * nothing in the picture.
     * 在世界中打开一个新的轮盘编辑界面（与其设置行打开时相同，只是没有上级界面），并把光标固定在界面顶边正中——不在编辑界面的
     * 圆环、格子与按钮上，因此鼠标划过窗口也不会改变图片。
     */
    private void openWheelEditor(MinecraftClient client, WheelSnapshotScene scene) {
        wheelEditor = new HotbarWheelEditScreen(null);
        client.setScreen(wheelEditor);
        heldCursor = new double[] {wheelEditor.width / 2.0, 1.0};
        applyHeldCursor(client, true);
        LOGGER.info(TAG + "scene '{}': wheel editor open ({}x{} scaled) on positions {}", scene.fileName(),
                wheelEditor.width, wheelEditor.height, Arrays.toString(SparkDlcClientSettings.hotbarWheelSlots()));
    }

    /**
     * The scene's key presses in the open editor ({@link WheelSnapshotScene#edit}), then the settings they must leave
     * ({@link WheelSnapshotScene#editedBindings}). A mismatch fails the run; the picture is still taken.
     * 在打开的编辑界面中按下场景的按键（{@link WheelSnapshotScene#edit}），再检查它们必须留下的设置
     * （{@link WheelSnapshotScene#editedBindings}）。不符时运行失败，但仍然拍摄。
     */
    private void editInWheelEditor(MinecraftClient client, WheelSnapshotScene scene) {
        try {
            String pressed = WheelSnapshotScene.edit(client, wheelEditor);
            LOGGER.info(TAG + "scene '{}': pressed {} in the wheel editor", scene.fileName(), pressed);
        } catch (IllegalStateException exception) {
            failures.add("scene '" + scene.fileName() + "': " + exception.getMessage());
            return;
        }
        int[] slots = SparkDlcClientSettings.hotbarWheelSlots();
        int[] expected = WheelSnapshotScene.editedBindings();
        if (!Arrays.equals(slots, expected)) {
            failures.add("scene '" + scene.fileName() + "': the wheel positions are " + Arrays.toString(slots)
                    + " after the keys, not " + Arrays.toString(expected));
        }
        LOGGER.info(TAG + "scene '{}': wheel positions after the keys: {}", scene.fileName(), Arrays.toString(slots));
    }

    /**
     * Puts the default wheel positions back, then closes the editor as Esc would; the editor writes the settings file
     * on close when it changed something, so the file of the run directory ends up with the defaults as well.
     * 恢复默认轮盘位置，然后像按 Esc 一样关闭编辑界面；编辑界面有改动时会在关闭时写设置文件，因此运行目录里的文件也回到默认值。
     */
    private void closeWheelEditor(MinecraftClient client) {
        SparkDlcClientSettings.setHotbarWheelSlots(SparkDlcClientConfig.defaultHotbarWheelSlots());
        heldCursor = null;
        if (wheelEditor != null && client.currentScreen == wheelEditor) {
            wheelEditor.close();
        }
        wheelEditor = null;
    }

    private void saveWheel(MinecraftClient client, WheelSnapshotScene scene, long drawn) throws Exception {
        Path directory = client.runDirectory.toPath().resolve(HudSnapshotRunDirectory.SNAPSHOT_DIRECTORY);
        HudSnapshotImages.saveWindow(client, directory, scene.fileName());
        saved.add(scene.fileName());
        LOGGER.info(TAG + "saved {} ({} frames in {} ms after the step began)",
                directory.resolve(scene.fileName() + ".png").toAbsolutePath(), drawn, millisSince(wheelStepAt));
    }

    /**
     * One client tick of a team fight scene. Once the scene's GUI scale and language are in effect, its screen is
     * opened the way the server's payload opens it ({@code TeamFightClient}), the cursor is parked where the scene
     * wants it ({@code TeamFightSnapshotScene.cursor}: in the window's corner, off the sheet, so nothing is hovered,
     * except for a drag), and the scene's input is played on the screen. After
     * {@link #SCREEN_SETTLE_MS} and {@link #SCREEN_SETTLE_FRAMES} the screen's state is checked and the whole window is
     * saved; a screen that is not in the scene's state is a failure and gets no picture.
     * 团队战场景的一个客户端 tick。场景的 GUI 缩放与语言生效后，按服务端数据包打开界面的方式（{@code TeamFightClient}）打开其界面，
     * 把光标停在场景指定的位置（{@code TeamFightSnapshotScene.cursor}：窗口角落、图纸之外，使任何元素都不处于悬停状态；拖动场景
     * 除外），然后在界面上执行场景的输入。经过 {@link #SCREEN_SETTLE_MS} 与
     * {@link #SCREEN_SETTLE_FRAMES} 之后检查界面状态并保存整个窗口；界面未处于场景状态则记为失败，且不保存图片。
     */
    private void teamFightTick(MinecraftClient client) throws Exception {
        TeamFightSnapshotScene scene = teamFightScenes.get(caseIndex);
        holdCamera(client, CAMERA_YAW, CAMERA_PITCH);
        // The pictures are about the screen: no HUD of the faked round under its scrim (a screen is drawn all the same).
        // 图片只关注界面：遮罩之下不留伪造对局的 HUD（界面照常绘制）。
        client.options.hudHidden = true;
        if (teamFightScreen == null) {
            if (client.currentScreen != null) {
                if (!closedAScreen) {
                    LOGGER.warn(TAG + "closing unexpected screen {}", screenName(client));
                    closedAScreen = true;
                }
                client.setScreen(null);
            }
            String missing = serverFailure != null ? serverFailure : scene.notReady(client);
            if (missing == null) {
                Screen screen;
                try {
                    screen = scene.screen();
                    client.setScreen(screen);
                    if (client.currentScreen != screen) {
                        throw new IllegalStateException("its screen was not opened (screen " + screenName(client)
                                + ")");
                    }
                    heldCursor = scene.cursor(screen);
                    applyHeldCursor(client, true);
                    scene.drive(screen);
                } catch (RuntimeException exception) {
                    // One scene that cannot be staged does not cost the others. / 一个场景无法布置时不影响其余场景。
                    LOGGER.error(TAG + "scene '{}' could not be staged", scene.fileName(), exception);
                    failures.add("scene '" + scene.fileName() + "' could not be staged: " + exception);
                    closeTeamFightScreen(client);
                    nextCase(client);
                    return;
                }
                teamFightScreen = screen;
                readySince = System.nanoTime();
                readySinceFrame = frames;
                LOGGER.info(TAG + "scene '{}': {} open ({}x{} scaled)", scene.fileName(),
                        screen.getClass().getSimpleName(), screen.width, screen.height);
            } else if (serverFailure != null) {
                failures.add("scene '" + scene.fileName() + "' and every later one: " + missing);
                finish(client);
            } else if (millisSince(caseStartedAt) > CASE_TIMEOUT_MS) {
                failures.add("scene '" + scene.fileName() + "': the client never became ready (" + missing + ")");
                nextCase(client);
            }
            return;
        }
        Screen screen = teamFightScreen;
        if (client.currentScreen != screen) {
            failures.add("scene '" + scene.fileName() + "': its screen did not stay open (screen " + screenName(client)
                    + ")");
            closeTeamFightScreen(client);
            nextCase(client);
            return;
        }
        long drawn = frames - readySinceFrame;
        if (millisSince(readySince) < SCREEN_SETTLE_MS || drawn < SCREEN_SETTLE_FRAMES) {
            if (millisSince(readySince) > CASE_TIMEOUT_MS) {
                failures.add("scene '" + scene.fileName() + "': only " + drawn + " frames drawn in "
                        + millisSince(readySince) + " ms with the screen open");
                closeTeamFightScreen(client);
                nextCase(client);
            }
            return;
        }
        String wrong = scene.notStaged(screen);
        if (wrong != null) {
            failures.add("scene '" + scene.fileName() + "': the screen is not in the scene's state (" + wrong + ")");
        } else {
            Path directory = client.runDirectory.toPath().resolve(HudSnapshotRunDirectory.SNAPSHOT_DIRECTORY);
            HudSnapshotImages.saveWindow(client, directory, scene.fileName());
            saved.add(scene.fileName());
            LOGGER.info(TAG + "saved {} ({} frames in {} ms after the screen opened)",
                    directory.resolve(scene.fileName() + ".png").toAbsolutePath(), drawn, millisSince(readySince));
        }
        closeTeamFightScreen(client);
        nextCase(client);
    }

    /** Closes the scene's screen without sending anything. / 关闭场景的界面，不发送任何内容。 */
    private void closeTeamFightScreen(MinecraftClient client) {
        heldCursor = null;
        teamFightScreen = null;
        if (client.currentScreen != null) {
            client.setScreen(null);
        }
    }

    private void caseTick(MinecraftClient client) throws Exception {
        HudSnapshotCase snapshotCase = cases.get(caseIndex);
        WardSnapshotScene ward = wardScenes == null ? null : wardScenes.get(caseIndex);
        if (snapshotCase.watchesAsSpectator()) {
            holdCamera(client, HudSnapshotSpectators.VIEWER_YAW, HudSnapshotSpectators.VIEWER_PITCH);
        } else {
            holdCamera(client, CAMERA_YAW, CAMERA_PITCH);
        }
        if (guide != null) {
            guideTick(client, snapshotCase);
            return;
        }
        if (inventoryOpenedAt >= 0) {
            inventoryTick(client, snapshotCase);
            return;
        }
        if (client.currentScreen != null) {
            // Inventory and guide cases open screens only below. Close anything unexpected (key press, another mod).
            // 背包与指南用例只在下方打开界面。关掉意外打开的界面（窗口按键、其他模组）。
            if (!closedAScreen) {
                LOGGER.warn(TAG + "closing unexpected screen {}", screenName(client));
                closedAScreen = true;
            }
            client.setScreen(null);
        }
        String missing = serverFailure != null ? serverFailure : notInState(client, snapshotCase, tasksGiven, false, staleStandIns);
        if (missing == null) {
            if (readySince < 0) {
                readySince = System.nanoTime();
                readySinceFrame = frames;
            }
            long drawn = frames - readySinceFrame;
            if (ward != null && wardStep == 0 && ward.hasNext(wardStep) && drawn > 0) {
                advanceWard(client, ward);
                return;
            }
            if (tasksGiven < snapshotCase.tasks().size()) {
                // The next task, once the rows before it (or the last case's fading rows) have been drawn.
                // 等之前的行（或上一个用例正在淡出的行）画过之后，再给下一个任务。
                if (drawn >= (tasksGiven == 0 ? OLD_ROWS_FRAMES : NEXT_ROW_FRAMES)) {
                    tasksGiven++;
                    PlayerMoodComponent.Task task = snapshotCase.tasks().get(snapshotCase.tasks().size() - tasksGiven);
                    readySince = -1;
                    onServer(client, player -> HudSnapshotRound.addTask(player, task));
                }
                return;
            }
            boolean eased = moodEased(client, snapshotCase);
            // The framebuffer is the previous draw. After the last sync of a changing ward, one new frame
            // is enough; the normal settling delay would erase the cue.
            // 帧缓冲保存上一次绘制。灵障变化的最后一次同步到达后，只等一张新帧；按通常时间等待会错过变化提示。
            boolean transientWard = ward != null && !ward.hasNext(wardStep) && ward.captureCue() != WardHudRules.Cue.STILL;
            long settleMs = ward == null ? SETTLE_MS : WARD_SETTLE_MS;
            boolean settled = millisSince(readySince) >= settleMs && drawn >= SETTLE_FRAMES
                    && (eased || drawn >= SETTLE_FRAMES + EASING_GRACE_FRAMES);
            if (transientWard ? drawn > 0 : settled) {
                if (ward != null && ward.hasNext(wardStep)) {
                    advanceWard(client, ward);
                    return;
                }
                if (transientWard && (!BodyHealthHudRules.visible(client)
                        || WardHudPainter.frame(client.player).cue() != ward.captureCue())) {
                    failures.add("case '" + snapshotCase.name() + "': missed the visible " + ward.captureCue() + " cue");
                    nextCase(client);
                    return;
                }
                if (!eased) {
                    LOGGER.warn(TAG + "case '{}': Wathe's eased mood value is still {}; shooting anyway",
                            snapshotCase.name(), MoodRenderer.moodRender);
                }
                if (guideScenes != null) {
                    GuidebookSnapshotScene scene = guideScenes.get(caseIndex);
                    scene.prepare(client);
                    if (!scene.drawer()) {
                        guide = scene.open(client);
                        heldCursor = new double[] {guide.width / 2.0, 1.0};
                        applyHeldCursor(client, true);
                        readySince = System.nanoTime();
                        readySinceFrame = frames;
                        return;
                    }
                }
                if (snapshotCase.opensInventory()) {
                    openInventory(client, snapshotCase);
                    return;
                }
                Path directory = client.runDirectory.toPath().resolve(HudSnapshotRunDirectory.SNAPSHOT_DIRECTORY);
                HudSnapshotImages.save(client, directory, snapshotCase.name());
                saved.add(snapshotCase.name());
                LOGGER.info(TAG + "saved {} and {} ({} frames in {} ms after the state arrived)",
                        directory.resolve(snapshotCase.name() + ".png").toAbsolutePath(),
                        snapshotCase.name() + "-topleft.png", drawn, millisSince(readySince));
                nextCase(client);
            }
            return;
        }
        readySince = -1;
        String trouble = HudSnapshotRound.trouble();
        if (serverFailure != null || trouble != null) {
            // The round is gone for good: the remaining cases cannot be shot either. / 对局已不可恢复：剩余用例同样无法截图。
            failures.add("case '" + snapshotCase.name() + "' and every later one: " + (trouble != null ? trouble : missing));
            finish(client);
        } else if (millisSince(caseStartedAt) > CASE_TIMEOUT_MS) {
            failures.add("case '" + snapshotCase.name() + "': the client never showed the state (" + missing + ")");
            nextCase(client);
        }
    }

    private void advanceWard(MinecraftClient client, WardSnapshotScene scene) {
        int next = scene.points(++wardStep);
        readySince = -1;
        caseStartedAt = System.nanoTime();
        onServer(client, player -> Wards.set(player, next));
    }

    /** Wait for frames drawn after the page selection, search or source click. / 等待选页、搜索或点击源码后的新画面。 */
    private void guideTick(MinecraftClient client, HudSnapshotCase snapshotCase) throws Exception {
        String missing = serverFailure != null ? serverFailure : notInState(client, snapshotCase, 0, true, staleStandIns);
        if (client.currentScreen != guide || !guide.isArticleOpen()) {
            failures.add("case '" + snapshotCase.name() + "': the guide page did not stay open (" + screenName(client) + ")");
        } else if (missing != null || millisSince(readySince) < SETTLE_MS || frames - readySinceFrame < 10) {
            if (millisSince(readySince) < CASE_TIMEOUT_MS) {
                return;
            }
            failures.add("case '" + snapshotCase.name() + "': " + (missing == null ? "too few guide frames" : missing));
        } else {
            Path directory = client.runDirectory.toPath().resolve(HudSnapshotRunDirectory.SNAPSHOT_DIRECTORY);
            HudSnapshotImages.saveWindow(client, directory, snapshotCase.name());
            saved.add(snapshotCase.name());
            LOGGER.info(TAG + "saved {} (guide {}x{} scaled)", directory.resolve(snapshotCase.name() + ".png")
                    .toAbsolutePath(), guide.width, guide.height);
        }
        heldCursor = null;
        if (client.currentScreen == guide) {
            guide.close();
        }
        guide = null;
        nextCase(client);
    }

    /**
     * Opens a fresh inventory screen for the case, the way Wathe's inventory key does for a player in a round, and
     * puts the cursor where the case wants it.
     * 为用例打开一个新的背包界面（与 Wathe 的背包键为对局中玩家所做的一样），并把光标放到用例指定的位置。
     */
    private void openInventory(MinecraftClient client, HudSnapshotCase snapshotCase) throws Exception {
        LimitedInventoryScreen screen = new LimitedInventoryScreen(Objects.requireNonNull(client.player));
        client.setScreen(screen);
        standInMediumDrawer(screen);
        inventoryOpenedAt = System.nanoTime();
        inventoryOpenedFrame = frames;
        pressed = false;
        if (snapshotCase.inventory().cursor() != null) {
            // Client side only: the server's cursor stays empty, so a click reaches no real treatment.
            // 仅客户端：服务端光标保持为空，因此点击不会触发真正的治疗。
            screen.getScreenHandler().setCursorStack(new ItemStack(snapshotCase.inventory().cursor().get()));
        }
        heldCursor = cursorTarget(client, screen, snapshotCase.inventory().hover());
        applyHeldCursor(client, true);
        LOGGER.info(TAG + "case '{}': inventory screen open ({}x{} scaled), cursor held at {},{}", snapshotCase.name(),
                screen.width, screen.height, heldCursor[0], heldCursor[1]);
    }

    private void inventoryTick(MinecraftClient client, HudSnapshotCase snapshotCase) throws Exception {
        if (pressed && client.currentScreen instanceof MoodleEffectsScreen) {
            // The press opened the effects screen from the inventory: it is shot one settle time later, then closed
            // outright, not back to the inventory. / 点击从背包打开了效果界面：再过一个稳定时间后拍摄，然后直接关闭，不回到背包。
            long drawn = frames - inventoryOpenedFrame;
            if (millisSince(inventoryOpenedAt) >= INVENTORY_SETTLE_MS && drawn >= INVENTORY_SETTLE_FRAMES) {
                Path directory = client.runDirectory.toPath().resolve(HudSnapshotRunDirectory.SNAPSHOT_DIRECTORY);
                HudSnapshotImages.save(client, directory, snapshotCase.name(), false);
                saved.add(snapshotCase.name());
                LOGGER.info(TAG + "saved {} (effects screen)", directory.resolve(snapshotCase.name() + ".png")
                        .toAbsolutePath());
                client.setScreen(null);
                closeInventory(client);
                nextCase(client);
            } else if (millisSince(inventoryOpenedAt) > INVENTORY_TIMEOUT_MS) {
                failures.add("case '" + snapshotCase.name() + "': only " + drawn + " frames drawn in "
                        + millisSince(inventoryOpenedAt) + " ms with the effects screen open");
                client.setScreen(null);
                closeInventory(client);
                nextCase(client);
            }
            return;
        }
        if (!(client.currentScreen instanceof LimitedInventoryScreen screen)) {
            // Seen once in a few dozen runs, cause unknown (a key press on the focused window would do it): the screen
            // is opened afresh, a few times at most. / 几十次运行中见过一次，原因不明（对获得焦点的窗口按键就会这样）：
            // 重新打开界面，至多几次。
            if (inventoryReopens < INVENTORY_REOPENS && client.currentScreen == null) {
                inventoryReopens++;
                LOGGER.warn(TAG + "case '{}': the inventory screen closed after {} ms; opening it again",
                        snapshotCase.name(), millisSince(inventoryOpenedAt));
                openInventory(client, snapshotCase);
                return;
            }
            failures.add("case '" + snapshotCase.name() + "': the inventory screen did not stay open (screen "
                    + screenName(client) + ")");
            closeInventory(client);
            nextCase(client);
            return;
        }
        String missing = serverFailure != null ? serverFailure : notInState(client, snapshotCase, tasksGiven, true, staleStandIns);
        if (missing != null && serverFailure == null && ++inventoryMismatches < 2) {
            // Nothing is saved or clicked on this tick; the next one decides. / 本刻不保存也不点击；由下一刻决定。
            return;
        }
        if (missing == null) {
            inventoryMismatches = 0;
        }
        if (missing != null) {
            failures.add("case '" + snapshotCase.name() + "': the state changed while the inventory was open (" + missing
                    + ")");
            closeInventory(client);
            nextCase(client);
            return;
        }
        if (standInDrawer != null) {
            standInDrawer.refresh();
        }
        // The strip may move on a resize; the target follows it. / 缩放时热栏可能移动；目标随之移动。
        heldCursor = cursorTarget(client, screen, snapshotCase.inventory().hover());
        applyHeldCursor(client, false);
        long drawn = frames - inventoryOpenedFrame;
        if (millisSince(inventoryOpenedAt) >= INVENTORY_SETTLE_MS && drawn >= INVENTORY_SETTLE_FRAMES
                && snapshotCase.inventory().press() && !pressed) {
            press(screen, snapshotCase);
            return;
        }
        if (millisSince(inventoryOpenedAt) >= INVENTORY_SETTLE_MS && drawn >= INVENTORY_SETTLE_FRAMES) {
            if (guideScenes != null && !GuidebookInventoryPanels.enabled(screen)) {
                failures.add("case '" + snapshotCase.name() + "': the personal guide drawer is disabled");
            }
            Path directory = client.runDirectory.toPath().resolve(HudSnapshotRunDirectory.SNAPSHOT_DIRECTORY);
            HudSnapshotImages.save(client, directory, snapshotCase.name(), false);
            saved.add(snapshotCase.name());
            LOGGER.info(TAG + "saved {} ({} frames in {} ms after the inventory opened)",
                    directory.resolve(snapshotCase.name() + ".png").toAbsolutePath(), drawn,
                    millisSince(inventoryOpenedAt));
            closeInventory(client);
            nextCase(client);
        } else if (millisSince(inventoryOpenedAt) > INVENTORY_TIMEOUT_MS) {
            failures.add("case '" + snapshotCase.name() + "': only " + drawn + " frames drawn in "
                    + millisSince(inventoryOpenedAt) + " ms with the inventory open");
            closeInventory(client);
            nextCase(client);
        }
    }

    /**
     * Wathe's {@code LimitedInventoryScreen.init} returns early when the player's shop is empty, and a mixin
     * {@code @At("TAIL")} sits before the last return only, so {@code MediumHauntInventoryScreenMixin} never attaches
     * the 招魂 drawer for a Medium without shop entries (every Medium of this fake round, which has no trait or other
     * source of entries). The harness then attaches it itself through the drawer's own {@code attach}, so the picture
     * shows the drawer as the mixin would place it; with any shop entry the mixin's own drawer is used.
     * Wathe 的 {@code LimitedInventoryScreen.init} 在玩家商店为空时提前返回，而 mixin 的 {@code @At("TAIL")} 只位于最后一个
     * return 之前，因此对没有商店条目的通灵师（本伪造对局中的每个通灵师都没有词条或其他条目来源），
     * {@code MediumHauntInventoryScreenMixin} 从不挂上招魂抽屉。此时由本工具通过抽屉自己的 {@code attach} 挂上，使图片显示
     * mixin 本会放置的抽屉；只要有任何商店条目，就使用 mixin 自己的抽屉。
     */
    private void standInMediumDrawer(LimitedInventoryScreen screen) throws ReflectiveOperationException {
        standInDrawer = null;
        if (!MediumRules.isMedium(screen.player)
                || screen.children().stream().anyMatch(child -> child instanceof MediumHauntDrawer)) {
            return;
        }
        List<Element> added = new ArrayList<>();
        standInDrawer = MediumHauntDrawer.attach(screen, widget -> added.add(widget));
        for (Element widget : added) {
            ADD_DRAWABLE_CHILD.invoke(screen, widget);
        }
        LOGGER.info(TAG + "the Medium's shop is empty, so Wathe's init skipped the drawer mixin; attached it from the "
                + "harness");
    }

    /**
     * One left click at the held cursor through the screen's own mouse handling (press and release), as a player's
     * click would arrive; the picture is shot one settle time later. The cursor item exists on this client only, so
     * the server starts no session for a medical click; the progress the screen shows follows the server's synced
     * session ({@code InventoryMedicalUse}), so the harness stands in for that sync with the kind a real click would
     * have started ({@link #standInMedicalSession}).
     * 通过界面自身的鼠标处理在保持的光标处左键点击一次（按下与松开），与玩家点击到达的方式相同；再过一个稳定时间后拍摄。光标物品只
     * 存在于本客户端，因此服务端不会为医疗点击开始会话；而界面显示的进度跟随服务端同步的会话（{@code InventoryMedicalUse}），
     * 所以本工具以真实点击本会开始的种类代替这次同步（{@link #standInMedicalSession}）。
     */
    private void press(LimitedInventoryScreen screen, HudSnapshotCase snapshotCase) {
        pressed = true;
        double x = heldCursor[0];
        double y = heldCursor[1];
        boolean handled = screen.mouseClicked(x, y, GLFW.GLFW_MOUSE_BUTTON_LEFT);
        screen.mouseReleased(x, y, GLFW.GLFW_MOUSE_BUTTON_LEFT);
        MedicalKind kind = MedicalTreatments.kindOf(screen.getScreenHandler().getCursorStack());
        standInMedicalSession(MinecraftClient.getInstance(), kind != null && !kind.instant() ? kind : null);
        if (!handled) {
            failures.add("case '" + snapshotCase.name() + "': the click at " + x + "," + y + " was not handled");
        }
        LOGGER.info(TAG + "case '{}': clicked at {},{}", snapshotCase.name(), x, y);
        inventoryOpenedAt = System.nanoTime();
        inventoryOpenedFrame = frames;
    }

    /**
     * Writes what the server's {@code sparkdlc:medical_use} sync would carry for a running session of {@code kind}
     * (null: none) into this client's own component, in the sync's own format.
     * 以同步自身的格式，把服务端 {@code sparkdlc:medical_use} 同步在 {@code kind} 的会话进行时会携带的内容（null：没有）写入本客户端
     * 自己的组件。
     */
    private static void standInMedicalSession(MinecraftClient client, MedicalKind kind) {
        if (client.player == null) {
            return;
        }
        RegistryByteBuf buf = new RegistryByteBuf(Unpooled.buffer(), client.player.getRegistryManager());
        buf.writeVarInt(kind == null ? 0 : kind.ordinal() + 1);
        MedicalUseComponent.KEY.get(client.player).applySyncPacket(buf);
        buf.release();
    }

    /** Closes the screen as Esc would (the close packet included). / 与按 Esc 一样关闭界面（包括关闭数据包）。 */
    private void closeInventory(MinecraftClient client) {
        standInMedicalSession(client, null);
        if (client.player != null) {
            // A case's client-only cursor item must not reach the next case. / 用例仅在客户端的光标物品不能带到下一个用例。
            client.player.playerScreenHandler.setCursorStack(ItemStack.EMPTY);
        }
        heldCursor = null;
        standInDrawer = null;
        inventoryOpenedAt = -1;
        if (client.currentScreen != null) {
            client.currentScreen.close();
        }
    }

    /** The screen's equipment panel (computed from the screen on each call). / 界面的装备面板（每次调用时由界面算出）。 */
    private static LimitedInventoryArmorLayout.Panel equipmentOf(LimitedInventoryScreen screen) {
        LimitedInventoryArmorLayout.Panel panel = LimitedInventoryArmorSlots.panelOf(screen);
        if (panel == null) {
            throw new IllegalStateException("no equipment panel on the inventory screen");
        }
        return panel;
    }

    /**
     * The middle of {@code part}'s cell on the body figure the inventory draws beside its equipment slots, in GUI
     * pixels.
     * 背包在装备槽位旁绘制的身体示意图上 {@code part} 格子的中心（GUI 像素）。
     */
    private static double[] figurePart(LimitedInventoryScreen screen, BodyPart part) {
        LimitedInventoryArmorLayout.Rect figure = equipmentOf(screen).figure();
        BodyHealthHudRules.Cell box = BodyHealthHudRules.box(part, figure.x(), figure.y());
        return new double[] {box.x() + box.width() / 2.0, box.y() + box.height() / 2.0};
    }

    /**
     * The cursor target in GUI pixels: the middle of the worn helmet's armour slot, of a part of the body figure, of
     * backpack slot 27, or the top edge of the screen's middle, where nothing of the inventory reacts to it.
     * 光标目标（GUI 像素）：所戴头盔的护甲槽中心、身体示意图某部位的中心、背包 27 格中心，或界面顶边正中——背包里没有任何东西会对
     * 那里作出反应。
     */
    private static double[] cursorTarget(MinecraftClient client, LimitedInventoryScreen screen,
            HudSnapshotInventory.Hover hover) {
        return switch (hover) {
            case NONE -> new double[] {screen.width / 2.0, 1.0};
            case HELMET -> {
                LimitedInventoryArmorLayout.Rect head = equipmentOf(screen).armourSlots().getFirst();
                yield new double[] {head.x() + 9.5, head.y() + 9.5};
            }
            case BODY -> figurePart(screen, BodyPart.CHEST);
            // The player's left leg is on the viewer's right (BodyHealthHudRules). 玩家的左腿在观者右侧（BodyHealthHudRules）。
            case LEFT_LEG -> figurePart(screen, BodyPart.LEFT_LEG);
            case LEFT_FOOT -> figurePart(screen, BodyPart.LEFT_FOOT);
            case RIGHT_FOOT -> figurePart(screen, BodyPart.RIGHT_FOOT);
            // Backpack slot 27's item sits at (stripX + 8, stripY - 14). 背包 27 格的物品位于 (stripX + 8, stripY - 14)。
            case BACKPACK -> {
                try {
                    yield new double[] {STRIP_X.getInt(screen) + 8 + 8.5, STRIP_Y.getInt(screen) - 14 + 8.5};
                } catch (IllegalAccessException exception) {
                    throw new IllegalStateException(exception);
                }
            }
            // The effects button stands under the figure beside the equipment slots (MoodleEffectsButton).
            // 效果按钮位于装备槽位旁的示意图下方（MoodleEffectsButton）。
            case EFFECT -> {
                int[] corner = MoodleEffectsButton.position(client, screen);
                yield new double[] {corner[0] + MoodleEffectsButton.SIZE / 2.0, corner[1] + MoodleEffectsButton.SIZE / 2.0};
            }
        };
    }

    /**
     * Puts vanilla's cursor on {@link #heldCursor}; {@code warp} also moves the system cursor there, once, as vanilla
     * itself does when a screen opens.
     * 把原版光标放到 {@link #heldCursor}；{@code warp} 时还把系统光标移过去一次，与原版打开界面时自己所做的一样。
     */
    private void applyHeldCursor(MinecraftClient client, boolean warp) {
        double[] target = heldCursor;
        if (target == null || client == null) {
            return;
        }
        Window window = client.getWindow();
        double x = target[0] * window.getWidth() / window.getScaledWidth();
        double y = target[1] * window.getHeight() / window.getScaledHeight();
        try {
            MOUSE_X.setDouble(client.mouse, x);
            MOUSE_Y.setDouble(client.mouse, y);
        } catch (IllegalAccessException exception) {
            throw new IllegalStateException(exception);
        }
        if (warp) {
            GLFW.glfwSetCursorPos(window.getHandle(), x, y);
        }
    }

    /**
     * The GUI scale option for the case. An inventory or spectator case means the scaled size of a 1280x720
     * framebuffer (427x240 at 3, 640x360 at 2); on a high-density display the 1280x720 window has a larger framebuffer
     * (2560x1440 on a Retina Mac), so its scale is multiplied by the density to show the same layout. A HUD case keeps
     * its plain scale, as it always has.
     * 用例的 GUI 缩放选项。背包用例与旁观者用例指的是 1280x720 帧缓冲的缩放尺寸（3 时为 427x240，2 时为 640x360）；在高密度显示器上，
     * 1280x720 的窗口有更大的帧缓冲（Retina Mac 上为 2560x1440），因此缩放乘以密度，以显示相同的布局。HUD 用例保持原来的普通缩放。
     */
    private static int guiScale(MinecraftClient client, HudSnapshotCase snapshotCase) {
        if (!snapshotCase.scaledSize()) {
            return snapshotCase.guiScale();
        }
        int density = Math.max(1, Math.round(client.getWindow().getFramebufferWidth() / (float) WINDOW_WIDTH));
        return snapshotCase.guiScale() * density;
    }

    private static Field field(Class<?> owner, String name) {
        try {
            Field field = owner.getDeclaredField(name);
            field.setAccessible(true);
            return field;
        } catch (ReflectiveOperationException exception) {
            throw new IllegalStateException(owner.getName() + " has no field '" + name + "'", exception);
        }
    }

    private static Method method(Class<?> owner, String name, Class<?>... parameters) {
        try {
            Method method = owner.getDeclaredMethod(name, parameters);
            method.setAccessible(true);
            return method;
        } catch (ReflectiveOperationException exception) {
            throw new IllegalStateException(owner.getName() + " has no method '" + name + "'", exception);
        }
    }

    private void nextCase(MinecraftClient client) {
        caseIndex++;
        if (caseIndex >= cases.size()) {
            finish(client);
        } else {
            startCase(client);
        }
    }

    /**
     * What this client has not yet received of the case, or null when everything the top-left HUD draws from is in
     * place: the gates of the HUD (confirmed server, round running for this player, murder game mode, train HUD) and
     * the case's values (role, health switch and parts, mood, psycho, and the last {@code tasksGiven} tasks). A
     * spectator case instead wants this player a dead spectator of the running round and its stand-ins in place
     * ({@link #standInsMissing}); every other case wants nothing of a spectator case left (camera, other players).
     * 本客户端尚未收到该用例的哪些内容；左上角 HUD 绘制所依据的一切都已到位时返回 null：HUD 的门槛（已确认的服务器、对局对该玩家
     * 处于进行中、谋杀模式、列车 HUD）以及用例的数值（身份、健康开关与各部位、心情、狂暴，以及后 {@code tasksGiven} 个任务）。旁观者
     * 用例则要求本玩家是进行中对局里已死亡的旁观者，且其替身都已到位（{@link #standInsMissing}）；其余用例要求不留下旁观者用例的任何
     * 东西（镜头、其他玩家）。
     */
    private String notInState(MinecraftClient client, HudSnapshotCase snapshotCase, int tasksGiven,
            boolean inventoryOpen, Set<Integer> staleStandIns) {
        ClientPlayerEntity player = client.player;
        if (player == null || client.world == null || client.interactionManager == null) {
            return "no player";
        }
        List<String> missing = new ArrayList<>();
        if (client.getOverlay() != null || (client.currentScreen != null && !inventoryOpen)) {
            missing.add("screen " + screenName(client) + " is up");
        }
        if (client.getWindow().getScaleFactor() != guiScale(client, snapshotCase)) {
            missing.add("GUI scale is " + client.getWindow().getScaleFactor());
        }
        HudSnapshotInventory inventory = snapshotCase.inventory();
        if (inventory != null) {
            for (HudSnapshotInventory.Stack stack : inventory.slots()) {
                if (!stack.matches(player.getInventory().getStack(stack.index()))) {
                    missing.add("slot " + stack.describe() + " holds " + player.getInventory().getStack(stack.index()));
                }
            }
            if (inventory.headset() != null && !inventory.headset().matches(HeadsetSlots.get(player))) {
                missing.add("headset holds " + HeadsetSlots.get(player));
            }
            int balance = PlayerShopComponent.KEY.get(player).getBalance();
            if (balance != inventory.balance()) {
                missing.add("balance is " + balance);
            }
            if (inventory.roster() > 0
                    && MagicianPlayerComponent.KEY.get(player).roster().size() != inventory.roster()) {
                missing.add("magician roster has " + MagicianPlayerComponent.KEY.get(player).roster().size());
            }
            if (!Objects.equals(WitchPlayerComponent.KEY.get(player).getActiveSkillId(), inventory.witchSkill())) {
                missing.add("witch skill is " + WitchPlayerComponent.KEY.get(player).getActiveSkillId());
            }
        }
        if (client.options.hudHidden) {
            missing.add("the HUD is hidden (F1)");
        }
        if (!client.getLanguageManager().getLanguage().equals(snapshotCase.language())) {
            missing.add("language is " + client.getLanguageManager().getLanguage());
        }
        if (!SparkDlcServerConnection.isConfirmedServer()) {
            missing.add("server not confirmed as SparkDLC");
        }
        boolean spectator = snapshotCase.watchesAsSpectator();
        if (client.interactionManager.getCurrentGameMode() != (spectator ? GameMode.SPECTATOR : GameMode.ADVENTURE)) {
            missing.add("player game mode is " + client.interactionManager.getCurrentGameMode());
        }
        GameWorldComponent game = GameWorldComponent.KEY.get(client.world);
        if (!(game.getGameMode() instanceof MurderGameMode)) {
            missing.add("game mode is " + (game.getGameMode() == null ? null : game.getGameMode().identifier));
        }
        if (spectator) {
            if (!game.isRunning() || GameFunctions.isPlayerPlayingAndAlive(player)) {
                missing.add("not a spectator of a running round (status " + game.getGameStatus() + ", dead "
                        + game.isPlayerDead(player.getUuid()) + ")");
            }
            standInsMissing(client, snapshotCase.spectators(), staleStandIns, missing);
        } else {
            if (!GameFunctions.isPlayerPlayingAndAlive(player)) {
                missing.add("not playing and alive (status " + game.getGameStatus() + ", has role "
                        + game.hasAnyRole(player) + ", dead " + game.isPlayerDead(player.getUuid()) + ")");
            }
            // Nothing of a spectator case may be left. / 不得留下旁观者用例的任何东西。
            if (client.getCameraEntity() != player) {
                missing.add("the camera is on " + client.getCameraEntity());
            }
            if (client.world.getPlayers().size() != 1) {
                missing.add(client.world.getPlayers().size() - 1 + " other player entities are left");
            }
        }
        Role role = game.getRole(player);
        if (role != snapshotCase.role()) {
            missing.add("role is " + (role == null ? null : role.identifier()));
        }
        if (WatheClient.trainComponent == null || !WatheClient.trainComponent.hasHud()) {
            missing.add("train HUD is off");
        }
        if (HealthModeComponent.isEnabled(client.world) != snapshotCase.healthMode()) {
            missing.add("health mode is " + !snapshotCase.healthMode());
        }
        if (wardScenes != null) {
            int expected = wardScenes.get(caseIndex).points(wardStep);
            int points = Wards.points(player);
            if (points != expected) {
                missing.add("ward is " + points + ", expected " + expected);
            }
        }
        BodyHealthComponent body = BodyHealthComponent.KEY.get(player);
        for (BodyPart part : BodyPart.values()) {
            if (body.health(part) != snapshotCase.health(part)) {
                missing.add(part.id() + " is " + body.health(part));
            }
        }
        PlayerMoodComponent mood = PlayerMoodComponent.KEY.get(player);
        List<PlayerMoodComponent.Task> tasks = snapshotCase.tasks();
        Set<PlayerMoodComponent.Task> given = Set.copyOf(tasks.subList(tasks.size() - tasksGiven, tasks.size()));
        if (!mood.tasks.keySet().equals(given)) {
            missing.add("tasks are " + mood.tasks.keySet() + ", not " + given);
        }
        float held = HudSnapshotRound.heldMood(snapshotCase);
        if (mood.getMood() > held + 0.00001f || mood.getMood() < held - MOOD_SYNC_TOLERANCE) {
            missing.add("mood is " + mood.getMood() + ", not just under " + held);
        }
        if (PlayerPsychoComponent.KEY.get(player).getPsychoTicks() > 0 != snapshotCase.psycho()) {
            missing.add("psycho is " + !snapshotCase.psycho());
        }
        conditionsMissing(player, snapshotCase.conditions(), missing);
        return missing.isEmpty() ? null : String.join("; ", missing);
    }

    /**
     * The body conditions of the case, as this client knows them (its own per-part bleeding tiers, fractures and effects are
     * synced to it). Every case waits until no bleeding, fracture or input effect of a case before is left, except the
     * sedation the player's side keeps ({@link HudSnapshotRound#sedatedBySide}, the killer cases), which it waits
     * for instead. Injuries and vanilla effects share the same row; only pain and tremor are server mirrors. A
     * destroyed part alone can cause both, so cases without staged conditions do not check them.
     * 本客户端按部位核对伤情与输入效果。所属一方给予的镇静（健康模式下的杀手用例）应保留。伤情和原版效果共用一行，
     * 只有疼痛和战栗仍由服务端镜像。损毁部位本身就可能带来这两种效果，未布置伤情时不检查它们。
     */
    private static void conditionsMissing(ClientPlayerEntity player, HudSnapshotConditions conditions,
            List<String> missing) {
        if (BodyConditions.bleedingTier(player) != conditions.tier()) {
            missing.add("bleeding tier is " + BodyConditions.bleedingTier(player));
        }
        for (BodyPart part : BodyPart.values()) {
            if (BodyConditions.bleedingTier(player, part) != conditions.tier(part)) {
                missing.add(part.id() + " bleeding tier is " + BodyConditions.bleedingTier(player, part));
            }
            if (BodyConditions.isFractured(player, part) != conditions.fractures().contains(part)) {
                missing.add(part.id() + " fractured is " + BodyConditions.isFractured(player, part));
            }
        }
        // The side's sedation (a killer case in health mode) comes with the role, not the conditions.
        // 所属一方给予的镇静（健康模式下的杀手用例）随身份而来，而不是来自伤病布置。
        boolean sedatedBySide = HudSnapshotRound.sedatedBySide();
        for (HudSnapshotConditions.Effect effect : HudSnapshotConditions.Effect.values()) {
            expectEffect(player, effect.entry(), conditions.shows(effect, sedatedBySide), missing);
        }
        List<Moodle> row = MoodleHud.effects(player);
        for (int tier = 1; tier <= BodyConditionRules.MAX_BLEEDING_TIER; tier++) {
            expectMoodle(row, BodyConditionEffects.bleeding(tier), tier == conditions.tier(), missing);
        }
        expectMoodle(row, BodyConditionEffects.brokenBone(), conditions.brokenBone(), missing);
        for (HudSnapshotConditions.Effect effect : conditions.effects()) {
            expectMoodle(row, effect.entry(), true, missing);
        }
        if (conditions.none()) {
            return;
        }
        expectEffect(player, BodyConditionEffects.pain(), conditions.pain(sedatedBySide), missing);
        expectEffect(player, BodyConditionEffects.tremor(), conditions.tremor(sedatedBySide), missing);
    }

    private static void expectMoodle(List<Moodle> row, RegistryEntry<StatusEffect> icon, boolean expected,
            List<String> missing) {
        long count = row.stream().filter(moodle -> moodle.icon().equals(icon)).count();
        if (count != (expected ? 1 : 0)) {
            missing.add("moodle " + icon.getIdAsString() + " appears " + count + " times");
        }
    }

    private static void expectEffect(ClientPlayerEntity player, RegistryEntry<StatusEffect> effect, boolean expected,
            List<String> missing) {
        if (player.hasStatusEffect(effect) != expected) {
            missing.add("effect " + effect.getIdAsString() + (expected ? " is missing" : " is present"));
        }
    }

    /**
     * Whether the stand-ins of a spectator case are on this client as staged, and this player watches them
     * ({@code BodyHealthSpectators.watches}, the gate of the spectator health HUD). The camera is this player, or for
     * {@code EYES} the target's entity. Body health, bleeding tiers and fractures are compared part by part: they reach
     * this client only through the sync paths under test, so a path that does not deliver shows up here by name.
     * 旁观者用例的替身是否按布置出现在本客户端上，且本玩家正在观看它们（{@code BodyHealthSpectators.watches}，旁观者血量 HUD 的门槛）。
     * 镜头是本玩家，{@code EYES} 时为目标的实体。部位血量、出血等级与骨折逐个部位比较：它们只能经由被测的同步路径到达本客户端，因此
     * 未送达的路径会在这里按名字显示出来。
     */
    private static void standInsMissing(MinecraftClient client, HudSnapshotSpectators scene, Set<Integer> staleStandIns,
            List<String> missing) {
        ClientPlayerEntity player = client.player;
        ClientPlayNetworkHandler network = client.getNetworkHandler();
        GameWorldComponent game = GameWorldComponent.KEY.get(client.world);
        if (!game.isPlayerDead(player.getUuid())) {
            missing.add("this player is not marked dead");
        }
        if (!BodyHealthSpectators.watches(player)) {
            missing.add("this player does not watch (spectator " + player.isSpectator() + ")");
        }
        Set<UUID> expected = new HashSet<>();
        expected.add(player.getUuid());
        for (HudSnapshotSpectators.StandIn standIn : scene.standIns()) {
            expected.add(standIn.uuid());
        }
        for (PlayerListEntry entry : network.getPlayerList()) {
            if (!expected.contains(entry.getProfile().getId())) {
                missing.add("tab entry " + entry.getProfile().getName() + " is left");
            }
        }
        for (AbstractClientPlayerEntity other : client.world.getPlayers()) {
            if (!expected.contains(other.getUuid())) {
                missing.add("player entity " + other.getGameProfile().getName() + " is left");
            }
        }
        List<UUID> alive = game.getAllAlivePlayers();
        for (int i = 0; i < scene.standIns().size(); i++) {
            HudSnapshotSpectators.StandIn standIn = scene.standIns().get(i);
            String name = standIn.name();
            if (network.getPlayerListEntry(standIn.uuid()) == null) {
                missing.add(name + " has no tab entry");
                continue;
            }
            if (!alive.contains(standIn.uuid())) {
                missing.add(name + " is not in Wathe's alive list");
            }
            PlayerEntity entity = client.world.getPlayerByUuid(standIn.uuid());
            if (entity == null || staleStandIns.contains(entity.getId())) {
                missing.add(name + (entity == null ? " has no entity" : " is still the entity of the case before"));
                continue;
            }
            if (entity.isSpectator() || !GameFunctions.isPlayerPlayingAndAlive(entity)) {
                missing.add(name + " is not a living participant here");
            }
            if (entity.getPos().squaredDistanceTo(scene.position(i)) > 0.01) {
                missing.add(name + " is at " + entity.getPos());
            }
            BodyHealthComponent body = BodyHealthComponent.KEY.get(entity);
            if (Wards.points(entity) != standIn.ward()) {
                missing.add(name + " ward is " + Wards.points(entity) + ", expected " + standIn.ward());
            }
            for (BodyPart part : BodyPart.values()) {
                if (body.health(part) != standIn.health(part)) {
                    missing.add(name + " " + part.id() + " is " + body.health(part));
                }
                if (BodyConditions.bleedingTier(entity, part) != standIn.conditions().tier(part)) {
                    missing.add(name + " " + part.id() + " bleeding tier is " + BodyConditions.bleedingTier(entity, part));
                }
                if (BodyConditions.isFractured(entity, part) != standIn.conditions().fractures().contains(part)) {
                    missing.add(name + " " + part.id() + " fractured is " + BodyConditions.isFractured(entity, part));
                }
            }
        }
        Entity camera = client.getCameraEntity();
        HudSnapshotSpectators.StandIn target = scene.targetStandIn();
        boolean onTarget = target != null && camera != null && camera.getUuid().equals(target.uuid());
        if (scene.view() == HudSnapshotSpectators.View.EYES ? !onTarget : camera != player) {
            missing.add("the camera is on " + (camera == null ? null : camera.getName().getString()));
        }
    }

    /**
     * Whether Wathe's per-frame eased copy of the mood has arrived. Psycho mode draws no mood, so there is nothing to
     * wait for; nor is there for a spectator, whose mood is not drawn.
     * Wathe 逐帧缓动的心情副本是否已经到位。狂暴模式不绘制心情，因此无需等待；旁观者的心情也不绘制，同样无需等待。
     */
    private static boolean moodEased(MinecraftClient client, HudSnapshotCase snapshotCase) {
        return snapshotCase.psycho() || snapshotCase.watchesAsSpectator() || client.player == null || Math.abs(MoodRenderer.moodRender
                - PlayerMoodComponent.KEY.get(client.player).getMood()) <= MOOD_EASING_TOLERANCE;
    }

    private static void holdCamera(MinecraftClient client, float yaw, float pitch) {
        ClientPlayerEntity player = client.player;
        if (player == null) {
            return;
        }
        player.setYaw(yaw);
        player.setPitch(pitch);
        player.prevYaw = yaw;
        player.prevPitch = pitch;
        player.setHeadYaw(yaw);
    }

    /** Runs a step on the server thread; a failure there is reported by the client. / 在服务器线程上执行一步；其失败由客户端报告。 */
    private void onServer(MinecraftClient client, Consumer<ServerPlayerEntity> step) {
        IntegratedServer server = client.getServer();
        if (server == null) {
            serverFailure = "the integrated server is gone";
            return;
        }
        server.execute(() -> {
            try {
                if (server.getPlayerManager().getPlayerList().isEmpty()) {
                    serverFailure = "the integrated server has no player";
                    return;
                }
                step.accept(server.getPlayerManager().getPlayerList().get(0));
            } catch (Throwable throwable) {
                LOGGER.error(TAG + "server-side step failed", throwable);
                serverFailure = "server-side step failed: " + throwable;
            }
        });
    }

    private static String screenName(MinecraftClient client) {
        if (client.getOverlay() != null) {
            return client.getOverlay().getClass().getSimpleName();
        }
        return client.currentScreen == null ? "none" : client.currentScreen.getClass().getName();
    }

    /**
     * Reports and closes the game through vanilla's own stop, which leaves the world and stops the integrated server;
     * the shutdown hook of {@link #onInitializeClient} makes the exit code 1 when anything failed.
     * 输出结果，并通过原版自身的停止流程关闭游戏（它会离开世界并停止内置服务器）；只要有失败，{@link #onInitializeClient}
     * 中的关闭钩子就把退出码改为 1。
     */
    private void finish(MinecraftClient client) {
        phase = Phase.DONE;
        if (nooseScenes != null && WatheClient.instinctKeybind != null) {
            WatheClient.instinctKeybind.setPressed(false);
        }
        if (wheelScenes != null) {
            try {
                closeWheel(client);
                // Also the default wheel positions, whichever scene ran last. / 无论最后运行的是哪个场景，都恢复默认轮盘位置。
                closeWheelEditor(client);
            } catch (RuntimeException exception) {
                // The run is ending either way; the reason is in the failures already. / 运行无论如何都要结束；原因已在失败记录中。
                LOGGER.warn(TAG + "could not close the wheel: {}", exception.toString());
            }
        }
        if (selfSelectShots != null) {
            // The last opening and its stand-ins go before the world is left. / 离开世界之前撤掉最后一个开局阶段及其替身。
            onServer(client, SelfSelectSnapshotStage::clear);
        }
        Path directory = client.runDirectory.toPath().resolve(HudSnapshotRunDirectory.SNAPSHOT_DIRECTORY).toAbsolutePath();
        if (failures.isEmpty() && !cases.isEmpty() && saved.size() == cases.size()) {
            LOGGER.info(TAG + "OK: saved {} case(s) {} to {}", saved.size(), saved, directory);
        } else {
            failed = true;
            for (String failure : failures) {
                LOGGER.error(TAG + "FAILED: {}", failure);
            }
            LOGGER.error(TAG + "FAILED: saved {} of {} case(s) {} to {}; exiting with code 1", saved.size(),
                    cases.size(), saved, directory);
        }
        client.scheduleStop();
    }

    private void startWatchdog() {
        Thread watchdog = new Thread(() -> {
            try {
                Thread.sleep(WATCHDOG_SECONDS * 1000L);
            } catch (InterruptedException interrupted) {
                return;
            }
            String message = TAG + "FAILED: the client was still running after " + WATCHDOG_SECONDS + " s (phase "
                    + phase + ", " + saved.size() + " case(s) saved); killing it with exit code 2";
            LOGGER.error(message);
            System.err.println(message);
            System.err.flush();
            Runtime.getRuntime().halt(2);
        }, "SparkDLC HUD snapshot watchdog");
        watchdog.setDaemon(true);
        watchdog.start();
    }
}
