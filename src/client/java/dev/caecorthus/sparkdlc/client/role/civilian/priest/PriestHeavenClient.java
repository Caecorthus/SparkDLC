/*
 * Derived from StarRailExpress PriestHeavenClient, PriestHeavenCameraMixin and PriestLocalPlayerMixin at commit
 * 0b90bbfdc5e942873045db1d8da532369792826f (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.client.role.civilian.priest;

import dev.caecorthus.sparkdlc.role.civilian.priest.PriestHeavenPhase;
import dev.caecorthus.sparkdlc.role.civilian.priest.PriestHeavenStateS2CPacket;
import dev.caecorthus.sparkdlc.role.civilian.priest.PriestHeavenView;
import dev.caecorthus.sparkdlc.role.civilian.priest.PriestMobility;
import dev.caecorthus.sparkdlc.role.civilian.priest.PriestRules;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.entity.Entity;
import net.minecraft.sound.SoundEvent;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

/**
 * What this client knows and draws of the Priest's sequence (StarRailExpress {@code PriestHeavenClient}). The server's
 * last state packet lives in the common {@link PriestHeavenView} (the round-clock hold and the movement lock read it
 * there); this class adds what only a client needs: its own acceleration clock between packets, the overhead camera's
 * anchor, the eased screen-filter strength, the clock face's angle, the shown round clock, the cue sounds, the
 * broadcast banner and the delayed opening of the chant screen. Everything is client / render thread only;
 * {@link #reset} runs on join and disconnect.
 * 本客户端对神父流程的所知与所绘（StarRailExpress {@code PriestHeavenClient}）。服务端最近的状态包保存在通用的
 * {@link PriestHeavenView} 中（对局时钟的暂停与移动锁从那里读取）；本类补充只有客户端才需要的内容：数据包之间自己的加速时钟、俯视镜头
 * 的锚点、缓动的画面滤镜强度、钟面角度、显示的对局时钟、提示音、播报横幅，以及延迟打开咏诵界面。全部只在客户端 / 渲染线程上执行；
 * 加入与断开连接时执行 {@link #reset}。
 */
public final class PriestHeavenClient {
    /** The local acceleration clock, in ticks; counted each client tick. / 本地加速时钟（tick）；每个客户端刻计数。 */
    private static float accelElapsed;
    private static int chantRemain;
    private static float shownVisualTime;
    private static float clockAngle;
    private static float previousFilter;
    private static float filter;
    private static float previousFilterTime;
    private static float filterTime;
    /** Ticks until the chant screen opens by itself; -1 for none. / 距咏诵界面自动打开的 tick 数；-1 表示没有。 */
    private static int chantScreenCountdown = -1;
    /** The broadcast line on the banner, and the ticks it has left; null and 0 for none. / 横幅上的播报文字及其剩余 tick。 */
    private static @Nullable Text broadcast;
    private static int broadcastTicks;
    private static @Nullable Entity anchorEntity;
    private static @Nullable Vec3d anchorEye;
    private static @Nullable Vec3d anchorAbove;
    private static float anchorYaw;
    private static float anchorPitch;

    private PriestHeavenClient() {
    }

    // ---- State / 状态 ----

    public static PriestHeavenPhase phase() {
        return PriestHeavenView.clientState().heavenPhase();
    }

    /** Lines the Priest has typed so far. / 神父已打出的句数。 */
    public static int lyricIndex() {
        return PriestHeavenView.clientState().lyricIndex();
    }

    /** Ticks of chanting left, counted down locally between packets. / 咏诵剩余 tick，数据包之间本地倒数。 */
    static int chantRemain() {
        return chantRemain;
    }

    /** The local acceleration clock at this frame. / 本帧的本地加速时钟。 */
    static float accelElapsed(float tickDelta) {
        if (phase() != PriestHeavenPhase.ACCELERATING) {
            return accelElapsed;
        }
        return Math.min(PriestRules.ACCEL_TICKS, accelElapsed + MathHelper.clamp(tickDelta, 0.0F, 1.0F));
    }

    static float clockAngle() {
        return clockAngle;
    }

    static int shownVisualTime() {
        return (int) Math.max(0.0F, shownVisualTime);
    }

    /** The broadcast line the banner shows now, or null. / 横幅此刻显示的播报文字；没有则为 null。 */
    static @Nullable Text broadcast() {
        return broadcast;
    }

    /** A state packet arrived. / 收到状态包。 */
    static void accept(MinecraftClient client, PriestHeavenStateS2CPacket packet) {
        PriestHeavenPhase previous = phase();
        PriestHeavenView.acceptClientState(packet);
        PriestHeavenPhase phase = packet.heavenPhase();
        chantRemain = phase == PriestHeavenPhase.CHANTING ? Math.max(0, packet.chantRemain()) : 0;
        if (phase == PriestHeavenPhase.IDLE) {
            // The filter fades by itself; everything else is over at once. / 滤镜自行淡出；其余内容立即结束。
            accelElapsed = 0.0F;
            shownVisualTime = 0.0F;
            clockAngle = 0.0F;
            chantScreenCountdown = -1;
            clearBroadcast();
            clearAnchor();
        } else {
            if (phase.cinematic()) {
                accelElapsed = previous.cinematic()
                        ? PriestHeavenViewRules.accelAfterPacket(accelElapsed, packet.accelElapsed())
                        : MathHelper.clamp(packet.accelElapsed(), 0, PriestRules.ACCEL_TICKS);
            } else {
                accelElapsed = 0.0F;
            }
            if (previous == PriestHeavenPhase.IDLE
                    || Math.abs(shownVisualTime - packet.visualTime()) > PriestHeavenViewRules.VISUAL_TIME_SNAP_TICKS) {
                shownVisualTime = packet.visualTime();
            }
            if (!previous.cinematic() && phase.cinematic()) {
                clearAnchor();
                standStill(client.player);
            }
        }
        playCue(client, packet.cue());
        String broadcastKey = PriestHeavenViewRules.broadcastKey(packet.cue());
        if (broadcastKey != null) {
            // StarRailExpress sent this line as its top broadcast; here the cue brings it. / 上游以顶部播报发送这句话；这里由提示带出。
            broadcast = Text.translatable(broadcastKey)
                    .formatted(PriestHeavenViewRules.broadcastColor(packet.cue()), Formatting.BOLD);
            broadcastTicks = PriestHeavenViewRules.BROADCAST_TICKS;
        }
        if (packet.cue() == PriestHeavenStateS2CPacket.CUE_TRANSFORM) {
            chantScreenCountdown = PriestHeavenViewRules.CHANT_SCREEN_OPEN_DELAY_TICKS;
        }
    }

    /** End of client tick. / 客户端刻末。 */
    static void tick(MinecraftClient client) {
        PriestHeavenStateS2CPacket state = PriestHeavenView.clientState();
        PriestHeavenPhase phase = state.heavenPhase();
        if (client.world == null) {
            return;
        }
        if (phase == PriestHeavenPhase.ACCELERATING) {
            accelElapsed = Math.min(PriestRules.ACCEL_TICKS, accelElapsed + 1.0F);
        } else if (phase == PriestHeavenPhase.FINALE) {
            accelElapsed = PriestRules.ACCEL_TICKS;
        }
        if (chantRemain > 0) {
            chantRemain--;
        }
        if (broadcastTicks > 0 && --broadcastTicks == 0) {
            broadcast = null;
        }
        previousFilter = filter;
        filter = PriestHeavenViewRules.nextFilterStrength(filter,
                PriestHeavenViewRules.filterTarget(phase, accelElapsed), phase != PriestHeavenPhase.IDLE);
        previousFilterTime = filterTime;
        if (filter > 0.0F) {
            filterTime += PriestHeavenViewRules.filterTimeStep(filter);
        } else {
            filterTime = 0.0F;
            previousFilterTime = 0.0F;
        }
        if (chantScreenCountdown >= 0 && chantScreenCountdown-- == 0) {
            // Only into the bare game view: a screen the player opened meanwhile stays. The key reopens it.
            // 只在没有界面时打开：玩家此间自己打开的界面保持不变。按技能键可重新打开。
            if (client.currentScreen == null) {
                openChantScreen(client);
            }
        }
    }

    /**
     * HUD frame: the clock face turns and the shown round clock follows the packet's. {@code frameTicks} is the real
     * time since the last frame, in ticks. / HUD 帧：钟面转动，显示的对局时钟跟随数据包。frameTicks 为距上一帧的真实时间（tick）。
     */
    static void frame(float frameTicks) {
        float dt = MathHelper.clamp(frameTicks, 0.0F, 4.0F);
        PriestHeavenStateS2CPacket state = PriestHeavenView.clientState();
        clockAngle += PriestHeavenViewRules.clockDegreesPerTick(state.heavenPhase(), accelElapsed) * dt;
        // StarRailExpress closed 35 % of the gap per frame; the same pace per real time. / 上游每帧缩小 35% 的差距；这里按真实时间取相同速度。
        float follow = 1.0F - (float) Math.pow(0.65D, dt * 3.0D);
        shownVisualTime += (state.visualTime() - shownVisualTime) * follow;
    }

    /** Back to nothing (join, disconnect). / 清空（加入、断开连接）。 */
    static void reset() {
        PriestHeavenView.clearClientState();
        accelElapsed = 0.0F;
        chantRemain = 0;
        shownVisualTime = 0.0F;
        clockAngle = 0.0F;
        previousFilter = 0.0F;
        filter = 0.0F;
        previousFilterTime = 0.0F;
        filterTime = 0.0F;
        chantScreenCountdown = -1;
        clearBroadcast();
        clearAnchor();
    }

    private static void clearBroadcast() {
        broadcast = null;
        broadcastTicks = 0;
    }

    // ---- Input lock / 输入锁 ----

    /**
     * Whether the local player's keys and mouse look are held by the sequence: {@link PriestHeavenView#holdsStill} of
     * the local player (ACCELERATING or FINALE, a living participant, not spectator, not creative). The server refuses
     * such a player's movement and actions; this keeps the client from trying. Cheap outside the two phases: one phase
     * read.
     * 本地玩家的按键与鼠标视角是否被流程定住：本地玩家的 {@link PriestHeavenView#holdsStill}（加速或终章阶段、存活参与者、非旁观、非创造）。
     * 服务端拒绝此类玩家的移动与行动；这里让客户端不去尝试。两个阶段之外开销极小：只读一次阶段。
     */
    public static boolean locksLocalInput() {
        if (!PriestHeavenView.clientState().heavenPhase().cinematic()) {
            return false;
        }
        return PriestHeavenView.holdsStill(MinecraftClient.getInstance().player);
    }

    /** The lock begins: drop what is left of the player's run. / 锁定开始：清除玩家剩余的奔跑速度。 */
    private static void standStill(@Nullable ClientPlayerEntity player) {
        if (player == null || !PriestHeavenView.holdsStill(player)) {
            return;
        }
        Vec3d velocity = player.getVelocity();
        player.setVelocity(0.0D, Math.min(0.0D, velocity.y), 0.0D);
        player.setSprinting(false);
    }

    // ---- Overhead camera / 俯视镜头 ----

    /** Whether the overhead camera runs (ACCELERATING or FINALE). / 俯视镜头是否生效（加速或终章）。 */
    public static boolean isOverheadCamera() {
        return PriestHeavenView.clientState().heavenPhase().cinematic();
    }

    /** The overhead blend at this frame, 0 outside the two phases. / 本帧的俯视过渡，两个阶段之外为 0。 */
    public static float overheadBlend(float tickDelta) {
        PriestHeavenPhase phase = phase();
        if (!phase.cinematic()) {
            return 0.0F;
        }
        return PriestHeavenViewRules.overheadBlend(phase, accelElapsed(tickDelta));
    }

    /**
     * The camera pose at this frame, or null while the camera is the game's own. The anchor (the focused entity's eye,
     * the point {@link PriestHeavenViewRules#OVERHEAD_HEIGHT} above its feet, its look) is taken once, on the first
     * frame of the acceleration, and again only when the camera is given another entity to follow (a spectator picking
     * another player): the camera then hangs over the new one.
     * 本帧的镜头姿态；镜头仍归游戏自己时为 null。锚点（焦点实体的眼睛、其脚底上方 {@link PriestHeavenViewRules#OVERHEAD_HEIGHT} 的点、
     * 其视线）在加速的第一帧取一次，只有镜头改为跟随另一个实体时（旁观者切换观看对象）才重新取：此时镜头悬在新对象上方。
     */
    public static @Nullable Pose overheadPose(@Nullable Entity focused, float tickDelta) {
        if (focused == null) {
            return null;
        }
        float blend = overheadBlend(tickDelta);
        if (blend <= 0.001F) {
            return null;
        }
        if (anchorEye == null || anchorAbove == null || anchorEntity != focused) {
            anchorEntity = focused;
            anchorEye = focused.getCameraPosVec(tickDelta);
            anchorAbove = new Vec3d(
                    MathHelper.lerp(tickDelta, focused.prevX, focused.getX()),
                    MathHelper.lerp(tickDelta, focused.prevY, focused.getY()) + PriestHeavenViewRules.OVERHEAD_HEIGHT,
                    MathHelper.lerp(tickDelta, focused.prevZ, focused.getZ()));
            anchorYaw = focused.getYaw(tickDelta);
            anchorPitch = focused.getPitch(tickDelta);
        }
        return new Pose(
                new Vec3d(
                        PriestHeavenViewRules.overheadCoordinate(anchorEye.x, anchorAbove.x, blend),
                        PriestHeavenViewRules.overheadCoordinate(anchorEye.y, anchorAbove.y, blend),
                        PriestHeavenViewRules.overheadCoordinate(anchorEye.z, anchorAbove.z, blend)),
                anchorYaw,
                PriestHeavenViewRules.overheadPitch(anchorPitch, blend),
                PriestHeavenViewRules.drawsFocusedEntity(blend));
    }

    private static void clearAnchor() {
        anchorEntity = null;
        anchorEye = null;
        anchorAbove = null;
        anchorYaw = 0.0F;
        anchorPitch = 0.0F;
    }

    /** Where the camera is put, and whether the entity it follows is drawn. / 镜头的位置，以及是否绘制它跟随的实体。 */
    public record Pose(Vec3d pos, float yaw, float pitch, boolean drawsFocusedEntity) {
    }

    // ---- Sky / 天空 ----

    /**
     * Day-time ticks this client adds to what its world reports, at this frame; 0 outside ACCELERATING and FINALE.
     * Read by {@code PriestSkyTimeMixin} on every time-of-day read, so its first statement is the cheap gate.
     * 本帧本客户端在其世界报告的昼夜时间上增加的 tick；加速与终章阶段之外为 0。{@code PriestSkyTimeMixin} 每次读取昼夜时间都会调用，
     * 因此第一条语句就是低开销的闸门。
     */
    public static long skyOffset() {
        PriestHeavenPhase phase = PriestHeavenView.clientState().heavenPhase();
        if (!phase.cinematic()) {
            return 0L;
        }
        float tickDelta = MinecraftClient.getInstance().getRenderTickCounter().getTickDelta(false);
        return PriestHeavenViewRules.skyOffset(phase, accelElapsed(tickDelta));
    }

    // ---- Screen filter / 画面滤镜 ----

    static float filterStrength(float tickDelta) {
        return MathHelper.lerp(tickDelta, previousFilter, filter);
    }

    static float filterTime(float tickDelta) {
        return MathHelper.lerp(tickDelta, previousFilterTime, filterTime);
    }

    // ---- Chant screen and sounds / 咏诵界面与声音 ----

    /** Whether the local player may have the chant screen open now. / 本地玩家此刻是否可以打开咏诵界面。 */
    static boolean opensChantScreen(MinecraftClient client) {
        return client.player != null
                && PriestHeavenViewRules.opensChantScreen(PriestMobility.isMobile(client.player), phase());
    }

    static void openChantScreen(MinecraftClient client) {
        if (opensChantScreen(client) && !(client.currentScreen instanceof PriestChantScreen)) {
            client.setScreen(new PriestChantScreen());
        }
    }

    /**
     * A cue's sound, in the master category at full volume and without a position. A sound at the player's feet (as
     * StarRailExpress played it) is heard from the camera: during ACCELERATING and FINALE that is the overhead point
     * {@link PriestHeavenViewRules#OVERHEAD_HEIGHT} blocks up, exactly where a sound of volume 1 has faded to nothing,
     * so the acceleration's growl died as the camera rose and the finale and the outro were silent.
     * 某个提示的声音：主音量类别、满音量、不带位置。放在玩家脚下的声音（StarRailExpress 的做法）是从镜头处听到的：加速与终章期间镜头位于
     * 上方 {@link PriestHeavenViewRules#OVERHEAD_HEIGHT} 格的俯视点，恰好是音量为 1 的声音衰减到零的距离，于是加速的吼声随镜头升起而消失，
     * 终章与尾奏完全无声。
     */
    private static void playCue(MinecraftClient client, int cue) {
        SoundEvent sound = PriestHeavenViewRules.cueSound(cue);
        if (sound != null && client.player != null) {
            client.getSoundManager().play(
                    PositionedSoundInstance.master(sound, PriestHeavenViewRules.cuePitch(cue), 1.0F));
        }
    }
}
