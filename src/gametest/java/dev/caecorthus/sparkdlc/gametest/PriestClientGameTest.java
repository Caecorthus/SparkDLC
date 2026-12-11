package dev.caecorthus.sparkdlc.gametest;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.caecorthus.sparkdlc.client.role.civilian.priest.PriestHeavenViewRules;
import dev.caecorthus.sparkdlc.role.civilian.priest.PriestHeavenPhase;
import dev.caecorthus.sparkdlc.role.civilian.priest.PriestHeavenService;
import dev.caecorthus.sparkdlc.role.civilian.priest.PriestHeavenStateS2CPacket;
import dev.caecorthus.sparkdlc.role.civilian.priest.PriestLyrics;
import dev.caecorthus.sparkdlc.role.civilian.priest.PriestRules;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.sound.SoundEvents;
import net.minecraft.test.GameTest;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;
import net.minecraft.util.Formatting;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * 神父 the Priest, the client part as pure rules (no client class is loaded: this runs on the test server): the
 * overhead camera's blend and pose, the client's own acceleration clock, the day-time fast-forward, the clock face,
 * the flash and the big time, the screen filter's strength, the cue sounds, the broadcast banner, who may open the
 * chant screen, and that every text the HUD and the screen show exists in both languages with the arguments they pass.
 * 神父的客户端部分，以纯规则测试（不加载任何客户端类：运行在测试服务端上）：俯视镜头的过渡与姿态、客户端自己的加速时钟、昼夜快进、
 * 钟面、闪光与大号时间、画面滤镜强度、提示音、播报横幅、谁可以打开咏诵界面，以及 HUD 与界面显示的每条文字在两种语言中都存在且参数个数与传入的
 * 一致。
 */
public final class PriestClientGameTest implements FabricGameTest {
    private static final float EPSILON = 1.0E-4F;
    private static final int ACCEL = PriestRules.ACCEL_TICKS;

    /**
     * Smoothstep over 40 ticks of the acceleration, 1 in the finale, 0 in every other phase.
     * 加速最初 40 tick 内的 smoothstep，终章为 1，其他阶段为 0。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theCameraGlidesOverheadInFortyTicks(TestContext context) {
        PriestHeavenPhase accel = PriestHeavenPhase.ACCELERATING;
        check(PriestHeavenViewRules.overheadBlend(accel, 0.0F) == 0.0F, "the glide starts at the eyes");
        check(near(PriestHeavenViewRules.overheadBlend(accel, 20.0F), 0.5F), "half way after 20 ticks");
        check(near(PriestHeavenViewRules.overheadBlend(accel, 10.0F), 0.15625F), "smoothstep at a quarter");
        check(PriestHeavenViewRules.overheadBlend(accel, 40.0F) == 1.0F
                && PriestHeavenViewRules.overheadBlend(accel, ACCEL) == 1.0F, "overhead from tick 40 on");
        check(PriestHeavenViewRules.overheadBlend(PriestHeavenPhase.FINALE, 0.0F) == 1.0F,
                "the finale is overhead whatever the clock says");
        for (PriestHeavenPhase phase : new PriestHeavenPhase[]{PriestHeavenPhase.IDLE, PriestHeavenPhase.TRANSFORMED,
                PriestHeavenPhase.CHANTING}) {
            check(PriestHeavenViewRules.overheadBlend(phase, 300.0F) == 0.0F, phase + " leaves the camera alone");
        }
        float previous = 0.0F;
        for (int tick = 0; tick <= 40; tick++) {
            float blend = PriestHeavenViewRules.overheadBlend(accel, tick);
            check(blend >= previous, "the glide never goes back (tick " + tick + ")");
            previous = blend;
        }
        context.complete();
    }

    /**
     * The pose runs from the locked eye and look to the overhead point looking straight down; the followed entity is
     * drawn once the camera has left its head.
     * 姿态从锁定的眼睛与视线过渡到俯视点并垂直向下；镜头离开所跟随实体的头部后才绘制该实体。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theCameraPoseEndsStraightDown(TestContext context) {
        check(PriestHeavenViewRules.overheadCoordinate(65.62D, 80.0D, 0.0F) == 65.62D
                && PriestHeavenViewRules.overheadCoordinate(65.62D, 80.0D, 1.0F) == 80.0D
                && Math.abs(PriestHeavenViewRules.overheadCoordinate(65.62D, 80.0D, 0.5F) - 72.81D) < 1.0E-6D,
                "the position runs from the eye to the overhead point");
        check(PriestHeavenViewRules.overheadPitch(-30.0F, 0.0F) == -30.0F
                && PriestHeavenViewRules.overheadPitch(-30.0F, 1.0F) == 90.0F
                && near(PriestHeavenViewRules.overheadPitch(-30.0F, 0.5F), 30.0F)
                && PriestHeavenViewRules.overheadPitch(90.0F, 0.3F) == 90.0F,
                "the pitch runs from the locked look to straight down");
        check(PriestHeavenViewRules.OVERHEAD_HEIGHT == 16.0F && PriestHeavenViewRules.OVERHEAD_BLEND_TICKS == 40.0F,
                "16 blocks overhead in 40 ticks, as upstream");
        check(!PriestHeavenViewRules.drawsFocusedEntity(0.0F)
                && !PriestHeavenViewRules.drawsFocusedEntity(PriestHeavenViewRules.FOCUS_MODEL_BLEND - 0.001F)
                && PriestHeavenViewRules.drawsFocusedEntity(PriestHeavenViewRules.FOCUS_MODEL_BLEND)
                && PriestHeavenViewRules.drawsFocusedEntity(1.0F),
                "the followed entity is drawn only once the camera is out of its head");
        // 16 above the feet of a standing player is 14.38 above the eyes: the threshold is 0.57 blocks of lift.
        check((PriestHeavenViewRules.OVERHEAD_HEIGHT - 1.62F) * PriestHeavenViewRules.FOCUS_MODEL_BLEND > 0.5F,
                "at the threshold the camera is above the head (0.5 blocks over the eyes)");
        context.complete();
    }

    /**
     * Between packets the client counts by itself; a packet only moves its clock forward, or back when it ran away.
     * 数据包之间客户端自行计数；数据包只会把它的时钟向前推，或在它跑得太远时拉回。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theLocalAccelerationClockNeverStepsBackOnALatePacket(TestContext context) {
        check(PriestHeavenViewRules.accelAfterPacket(10.0F, 12) == 12.0F, "a packet ahead is taken");
        check(PriestHeavenViewRules.accelAfterPacket(12.0F, 10) == 12.0F, "a late packet changes nothing");
        check(PriestHeavenViewRules.accelAfterPacket(15.0F, 10) == 15.0F, "5 ticks ahead is still tolerated");
        check(PriestHeavenViewRules.accelAfterPacket(16.0F, 10) == 10.0F, "further ahead is pulled back");
        check(PriestHeavenViewRules.accelAfterPacket(0.0F, ACCEL + 50) == ACCEL
                && PriestHeavenViewRules.accelAfterPacket(0.0F, -3) == 0.0F, "the packet's value is bounded");
        check(PriestHeavenViewRules.accelProgress(0.0F) == 0.0F && PriestHeavenViewRules.accelProgress(ACCEL) == 1.0F
                && near(PriestHeavenViewRules.accelProgress(150.0F), 0.25F)
                && PriestHeavenViewRules.accelProgress(ACCEL * 2.0F) == 1.0F, "progress is elapsed / 600, bounded");
        check(!PriestHeavenViewRules.inLastSeconds(PriestHeavenPhase.ACCELERATING, 299.0F)
                && PriestHeavenViewRules.inLastSeconds(PriestHeavenPhase.ACCELERATING, 300.0F)
                && !PriestHeavenViewRules.inLastSeconds(PriestHeavenPhase.FINALE, ACCEL),
                "the last 15 s are the acceleration's ticks 300..600 only");
        context.complete();
    }

    /**
     * Upstream's curve: 80 + eased·2800 day-time ticks per tick, summed; 0 before the acceleration, held in the finale.
     * 上游的曲线：每 tick 增加 80 + eased·2800 昼夜 tick，逐 tick 累加；加速之前为 0，终章保持。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theSkyRunsForwardAlongUpstreamsCurve(TestContext context) {
        check(PriestHeavenViewRules.dayExtra(0) == 80L && PriestHeavenViewRules.dayExtra(ACCEL) == 2880L
                && PriestHeavenViewRules.dayExtra(ACCEL * 2) == 2880L, "80 ticks at the start, 2880 at the end");
        check(PriestHeavenViewRules.dayExtra(300) == 80L + 2450L, "half way: eased = 0.875");
        long sum = 0L;
        long previous = 0L;
        for (int tick = 1; tick <= ACCEL; tick++) {
            sum += PriestHeavenViewRules.dayExtra(tick);
            long offset = PriestHeavenViewRules.skyOffset(tick);
            check(offset == sum, "the offset after " + tick + " ticks is the sum of the per-tick steps");
            check(offset > previous, "the sky only runs forward");
            previous = offset;
        }
        check(PriestHeavenViewRules.skyOffset(0.0F) == 0L && PriestHeavenViewRules.skyOffset(-5.0F) == 0L,
                "nothing before the first tick");
        long one = PriestHeavenViewRules.skyOffset(1.0F);
        long two = PriestHeavenViewRules.skyOffset(2.0F);
        long between = PriestHeavenViewRules.skyOffset(1.5F);
        check(between > one && between < two && Math.abs(between - (one + two) / 2L) <= 1L,
                "linear between two ticks, so every frame moves the sky");
        long total = PriestHeavenViewRules.skyOffset(ACCEL);
        check(PriestHeavenViewRules.skyOffset(ACCEL + 100.0F) == total, "bounded at the end of the acceleration");
        check(total > 50L * 24000L && total < 60L * 24000L, "about 54 days pass in the 30 s, got " + total);

        check(PriestHeavenViewRules.skyOffset(PriestHeavenPhase.ACCELERATING, 100.0F)
                == PriestHeavenViewRules.skyOffset(100.0F), "the acceleration draws its own offset");
        check(PriestHeavenViewRules.skyOffset(PriestHeavenPhase.FINALE, 0.0F) == total, "the finale holds the last sky");
        for (PriestHeavenPhase phase : new PriestHeavenPhase[]{PriestHeavenPhase.IDLE, PriestHeavenPhase.TRANSFORMED,
                PriestHeavenPhase.CHANTING}) {
            check(PriestHeavenViewRules.skyOffset(phase, 300.0F) == 0L, phase + " leaves the sky alone");
        }
        context.complete();
    }

    /**
     * The clock face, the flash, the round clock's text and the big time of the last 15 s, with upstream's numbers.
     * 钟面、闪光、对局时钟文字与最后 15 秒的大号时间，沿用上游的数值。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theClockHudFollowsUpstreamsNumbers(TestContext context) {
        check(PriestHeavenViewRules.formatTime(0).equals("00:00") && PriestHeavenViewRules.formatTime(-40).equals("00:00")
                && PriestHeavenViewRules.formatTime(19).equals("00:00")
                && PriestHeavenViewRules.formatTime(20).equals("00:01")
                && PriestHeavenViewRules.formatTime(61 * 20).equals("01:01")
                && PriestHeavenViewRules.formatTime(10 * 60 * 20 + 59 * 20 + 19).equals("10:59"),
                "the round clock reads mm:ss, whole seconds rounded down");
        check(PriestHeavenViewRules.chantSeconds(PriestRules.CHANT_TICKS) == 25
                && PriestHeavenViewRules.chantSeconds(39) == 1 && PriestHeavenViewRules.chantSeconds(-1) == 0,
                "the chant countdown reads whole seconds");

        PriestHeavenPhase accel = PriestHeavenPhase.ACCELERATING;
        check(near(PriestHeavenViewRules.clockDegreesPerTick(accel, 0.0F), 3.2F)
                && near(PriestHeavenViewRules.clockDegreesPerTick(accel, 150.0F), 3.2F + 0.25F * 9.5F)
                && near(PriestHeavenViewRules.clockDegreesPerTick(accel, 300.0F), 3.2F + 0.5F * 9.5F + 6.0F)
                && near(PriestHeavenViewRules.clockDegreesPerTick(accel, ACCEL), 18.7F),
                "the face turns faster with progress, and 6 more in the last 15 s");
        check(PriestHeavenViewRules.clockDegreesPerTick(PriestHeavenPhase.FINALE, ACCEL) == 0.0F
                && PriestHeavenViewRules.clockDegreesPerTick(PriestHeavenPhase.CHANTING, 0.0F) == 0.0F,
                "the face stands still in the finale");

        check(PriestHeavenViewRules.flashColor(accel, 0.0F) == 0x10F4E4A6
                && PriestHeavenViewRules.flashColor(accel, 150.0F) == 0x16F4E4A6
                && PriestHeavenViewRules.flashColor(accel, 300.0F) == 0x40F4E4A6
                && PriestHeavenViewRules.flashColor(accel, ACCEL) == 0x50F4E4A6
                && PriestHeavenViewRules.flashColor(PriestHeavenPhase.FINALE, ACCEL) == 0x55F4E4A6,
                "the flash grows with progress, jumps in the last 15 s and is strongest in the finale");
        check(PriestHeavenViewRules.flashColor(PriestHeavenPhase.CHANTING, 0.0F) == 0
                && PriestHeavenViewRules.flashColor(PriestHeavenPhase.IDLE, 0.0F) == 0, "no flash before the acceleration");

        check(PriestHeavenViewRules.dramaticIntensity(300.0F) == 0.0F
                && near(PriestHeavenViewRules.dramaticIntensity(450.0F), 0.5F)
                && PriestHeavenViewRules.dramaticIntensity(ACCEL) == 1.0F
                && PriestHeavenViewRules.dramaticIntensity(100.0F) == 0.0F, "intensity runs 0..1 over the last 15 s");
        check(near(PriestHeavenViewRules.dramaticScale(0.0F), 2.6F) && near(PriestHeavenViewRules.dramaticScale(1.0F), 8.8F),
                "the big time grows from 2.6x to 8.8x");
        for (float angle = 0.0F; angle < 2000.0F; angle += 37.0F) {
            check(Math.abs(PriestHeavenViewRules.dramaticJitterX(angle, 1.0F)) <= 16
                    && Math.abs(PriestHeavenViewRules.dramaticJitterY(angle, 1.0F)) <= 5
                    && Math.abs(PriestHeavenViewRules.dramaticJitterX(angle, 0.0F)) <= 4
                    && Math.abs(PriestHeavenViewRules.dramaticJitterY(angle, 0.0F)) <= 1,
                    "the jitter stays within its bounds at angle " + angle);
        }
        context.complete();
    }

    /**
     * The filter's targets per phase, and an ease that reaches them and fades to exactly nothing.
     * 各阶段的滤镜目标强度，以及能到达目标并淡出到恰好为零的缓动。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theScreenFilterEasesToItsPhaseStrength(TestContext context) {
        check(PriestHeavenViewRules.filterTarget(PriestHeavenPhase.IDLE, 0.0F) == 0.0F
                && near(PriestHeavenViewRules.filterTarget(PriestHeavenPhase.TRANSFORMED, 0.0F), 0.16F)
                && near(PriestHeavenViewRules.filterTarget(PriestHeavenPhase.CHANTING, 0.0F), 0.28F)
                && near(PriestHeavenViewRules.filterTarget(PriestHeavenPhase.ACCELERATING, 0.0F), 0.72F)
                && near(PriestHeavenViewRules.filterTarget(PriestHeavenPhase.ACCELERATING, ACCEL), 0.90F)
                && near(PriestHeavenViewRules.filterTarget(PriestHeavenPhase.FINALE, ACCEL), 0.88F),
                "upstream's strength per phase");
        float strength = 0.0F;
        for (int tick = 0; tick < 40; tick++) {
            float next = PriestHeavenViewRules.nextFilterStrength(strength, 0.72F, true);
            check(next >= strength && next <= 0.72F + EPSILON, "the ease rises without overshoot");
            strength = next;
        }
        check(near(strength, 0.72F), "2 s reach the target, got " + strength);
        check(near(PriestHeavenViewRules.nextFilterStrength(0.0F, 1.0F, true), 1.0F - 0.86F * 0.86F * 0.86F),
                "one tick covers three of upstream's 14 % frames");
        int ticks = 0;
        while (strength > 0.0F && ticks < 200) {
            strength = PriestHeavenViewRules.nextFilterStrength(strength, 0.0F, false);
            ticks++;
        }
        check(strength == 0.0F && ticks < 40, "after the sequence the filter fades to exactly 0, in " + ticks + " ticks");
        check(near(PriestHeavenViewRules.filterTimeStep(0.0F), 0.09F)
                && near(PriestHeavenViewRules.filterTimeStep(1.0F), 0.24F), "the swirl's clock runs with the strength");
        context.complete();
    }

    /**
     * Vanilla sounds with upstream's pitches: each typed line a step higher, one sound per phase change and the outro.
     * 原版声音与上游的音高：每打出一句升高一级，每次阶段变化各有一个声音，另有尾奏。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void everyCueHasUpstreamsSoundAndPitch(TestContext context) {
        for (int line = 0; line < PriestLyrics.COUNT; line++) {
            check(PriestHeavenViewRules.cueSound(line) == SoundEvents.BLOCK_END_PORTAL_FRAME_FILL
                    && near(PriestHeavenViewRules.cuePitch(line), 0.82F + line * 0.03F),
                    "line " + line + " clicks a little higher than the one before");
        }
        check(PriestHeavenViewRules.cueSound(PriestHeavenStateS2CPacket.CUE_CHANTING) == SoundEvents.BLOCK_BEACON_ACTIVATE
                && PriestHeavenViewRules.cuePitch(PriestHeavenStateS2CPacket.CUE_CHANTING) == 1.0F,
                "the chanting begins with the beacon");
        check(PriestHeavenViewRules.cueSound(PriestHeavenStateS2CPacket.CUE_TRANSFORM) == SoundEvents.BLOCK_END_PORTAL_SPAWN
                && PriestHeavenViewRules.cuePitch(PriestHeavenStateS2CPacket.CUE_TRANSFORM) == 1.0F,
                "the transformation opens the end portal");
        check(PriestHeavenViewRules.cueSound(PriestHeavenStateS2CPacket.CUE_ACCEL) == SoundEvents.ENTITY_ENDER_DRAGON_GROWL
                && PriestHeavenViewRules.cuePitch(PriestHeavenStateS2CPacket.CUE_ACCEL) == 0.7F,
                "the acceleration growls at 0.7");
        check(PriestHeavenViewRules.cueSound(PriestHeavenStateS2CPacket.CUE_FINALE) == SoundEvents.ENTITY_WITHER_SPAWN
                && PriestHeavenViewRules.cuePitch(PriestHeavenStateS2CPacket.CUE_FINALE) == 0.8F,
                "the finale is the wither at 0.8");
        check(PriestHeavenViewRules.cueSound(PriestHeavenStateS2CPacket.CUE_ENDING) == SoundEvents.BLOCK_END_PORTAL_SPAWN
                && PriestHeavenViewRules.cuePitch(PriestHeavenStateS2CPacket.CUE_ENDING) == 0.55F,
                "the outro is the end portal at 0.55");
        check(PriestHeavenViewRules.cueSound(PriestHeavenStateS2CPacket.CUE_NONE) == null
                && PriestHeavenViewRules.cueSound(19) == null && PriestHeavenViewRules.cueSound(99) == null,
                "a plain update and an unknown cue are silent");
        context.complete();
    }

    /**
     * The two moments StarRailExpress broadcasts put a banner at the top of every screen for 10 s (never a chat
     * line): the conversion in gold, the start of the acceleration in light purple; the banner sits below the
     * sequence's own top line while there is one.
     * StarRailExpress 播报的两个时刻会在每个屏幕顶部显示 10 秒横幅（从不写入聊天栏）：转变为金色，加速开始为淡紫色；流程自己的顶部文字
     * 显示期间，横幅位于那行文字下方。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theConversionAndTheAccelerationAreBroadcastOnABanner(TestContext context) {
        check(PriestHeavenService.TRANSFORM_BROADCAST_KEY.equals(
                        PriestHeavenViewRules.broadcastKey(PriestHeavenStateS2CPacket.CUE_TRANSFORM))
                        && PriestHeavenViewRules.broadcastColor(PriestHeavenStateS2CPacket.CUE_TRANSFORM)
                        == Formatting.GOLD,
                "the conversion is broadcast in gold");
        check(PriestHeavenService.ACCEL_BROADCAST_KEY.equals(
                        PriestHeavenViewRules.broadcastKey(PriestHeavenStateS2CPacket.CUE_ACCEL))
                        && PriestHeavenViewRules.broadcastColor(PriestHeavenStateS2CPacket.CUE_ACCEL)
                        == Formatting.LIGHT_PURPLE,
                "the start of the acceleration is broadcast in light purple");
        for (int cue : new int[]{PriestHeavenStateS2CPacket.CUE_NONE, 0, PriestHeavenStateS2CPacket.CUE_LAST_LINE,
                PriestHeavenStateS2CPacket.CUE_CHANTING, PriestHeavenStateS2CPacket.CUE_FINALE,
                PriestHeavenStateS2CPacket.CUE_ENDING, 19, 99}) {
            check(PriestHeavenViewRules.broadcastKey(cue) == null, "cue " + cue + " broadcasts nothing");
        }
        check(PriestHeavenViewRules.BROADCAST_TICKS == 200, "a broadcast stays 10 s");
        check(PriestHeavenViewRules.broadcastTop(PriestHeavenPhase.TRANSFORMED, false)
                        == PriestHeavenViewRules.BROADCAST_TOP
                        && PriestHeavenViewRules.broadcastTop(PriestHeavenPhase.FINALE, false)
                        == PriestHeavenViewRules.BROADCAST_TOP
                        && PriestHeavenViewRules.broadcastTop(PriestHeavenPhase.ACCELERATING, true)
                        == PriestHeavenViewRules.BROADCAST_TOP,
                "with no top line the banner is at upstream's height");
        check(PriestHeavenViewRules.broadcastTop(PriestHeavenPhase.CHANTING, false)
                        == PriestHeavenViewRules.BROADCAST_TOP_BELOW_LINE
                        && PriestHeavenViewRules.broadcastTop(PriestHeavenPhase.ACCELERATING, false)
                        == PriestHeavenViewRules.BROADCAST_TOP_BELOW_LINE,
                "the banner sits below the chanting countdown and the round clock");
        // The box (4 px of padding) starts below the lower edge of a 9 px line drawn at 18. / 底框（4 像素内边距）从 18 处那行 9 像素文字的下沿之后开始。
        check(PriestHeavenViewRules.BROADCAST_TOP_BELOW_LINE - PriestHeavenViewRules.BROADCAST_PADDING >= 18 + 9,
                "the banner's box clears the top line");
        context.complete();
    }

    /**
     * Only the living Priest itself, and only while the lines are being typed.
     * 只有存活的神父本人，且只在逐句打台词期间。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void onlyThePriestOpensTheChantScreenWhileTyping(TestContext context) {
        for (PriestHeavenPhase phase : PriestHeavenPhase.values()) {
            check(!PriestHeavenViewRules.opensChantScreen(false, phase), "nobody else opens it in " + phase);
            check(PriestHeavenViewRules.opensChantScreen(true, phase) == (phase == PriestHeavenPhase.TRANSFORMED),
                    "the Priest opens it only in TRANSFORMED, asked in " + phase);
        }
        check(PriestHeavenViewRules.shownLine(0, PriestLyrics.COUNT) == 0
                && PriestHeavenViewRules.shownLine(7, PriestLyrics.COUNT) == 7
                && PriestHeavenViewRules.shownLine(PriestLyrics.COUNT, PriestLyrics.COUNT) == PriestLyrics.COUNT - 1
                && PriestHeavenViewRules.shownLine(-1, PriestLyrics.COUNT) == 0,
                "the shown line is the next one, bounded to the fifteen");
        check(PriestHeavenViewRules.CHANT_SCREEN_OPEN_DELAY_TICKS == 10, "the screen opens 10 ticks after the cue");
        context.complete();
    }

    /**
     * Every text of the HUD and the chant screen exists in both languages with the arguments passed, and the lines a
     * client shows are lines the server accepts.
     * HUD 与咏诵界面的每条文字在两种语言中都存在且参数个数与传入的一致，客户端显示的台词都是服务端接受的台词。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void everyHudAndScreenTextIsTranslated(TestContext context) {
        for (String language : new String[]{"zh_cn", "en_us"}) {
            JsonObject lang = lang(language);
            expect(lang, language, "hud.sparkdlc.priest.chanting", 1);
            expect(lang, language, "hud.sparkdlc.priest.accel", 0);
            expect(lang, language, "hud.sparkdlc.priest.time_stop", 0);
            expect(lang, language, PriestHeavenService.TRANSFORM_BROADCAST_KEY, 0);
            expect(lang, language, PriestHeavenService.ACCEL_BROADCAST_KEY, 0);
            expect(lang, language, "screen.sparkdlc.priest.title", 0);
            expect(lang, language, "screen.sparkdlc.priest.input_hint", 0);
            expect(lang, language, "screen.sparkdlc.priest.progress", 2);
            expect(lang, language, "screen.sparkdlc.priest.prompt", 0);
            expect(lang, language, "screen.sparkdlc.priest.mismatch", 0);
            for (int line = 0; line < PriestLyrics.COUNT; line++) {
                String key = PriestLyrics.translationKey(line);
                expect(lang, language, key, 0);
                check(PriestLyrics.matches(line, lang.get(key).getAsString()),
                        language + " shows a line " + line + " the server would refuse");
                check(lang.get(key).getAsString().length() <= PriestRules.MAX_CHANT_TEXT_LENGTH,
                        language + " line " + line + " fits the input box");
            }
        }
        context.complete();
    }

    private static void expect(JsonObject lang, String language, String key, int arguments) {
        check(lang.has(key), language + " lacks " + key);
        check(placeholders(lang.get(key).getAsString()) == arguments,
                language + " " + key + " takes " + arguments + " argument(s)");
    }

    private static JsonObject lang(String language) {
        Path path = FabricLoader.getInstance().getModContainer("sparkdlc").orElseThrow()
                .findPath("assets/sparkdlc/lang/" + language + ".json")
                .orElseThrow(() -> new GameTestException("no lang file " + language));
        try {
            return JsonParser.parseString(Files.readString(path, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (IOException exception) {
            throw new GameTestException("cannot read lang file " + language + ": " + exception);
        }
    }

    private static int placeholders(String text) {
        int count = 0;
        for (int index = text.indexOf("%s"); index >= 0; index = text.indexOf("%s", index + 2)) {
            count++;
        }
        return count;
    }

    private static boolean near(float actual, float expected) {
        return Math.abs(actual - expected) <= EPSILON;
    }

    private static void check(boolean condition, String what) {
        if (!condition) {
            throw new GameTestException(what);
        }
    }
}
