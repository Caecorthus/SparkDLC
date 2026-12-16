/*
 * Derived from StarRailExpress SackGhostRealmFx at commit 0b90bbfdc5e942873045db1d8da532369792826f (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.client.role.killer.sackghost.realm;

import dev.caecorthus.sparkdlc.client.role.civilian.blind.BlindView;
import dev.caecorthus.sparkdlc.client.navigation.TaskNavigationHud;
import dev.caecorthus.sparkdlc.client.role.killer.sackghost.SackGhostHudRules;
import dev.caecorthus.sparkdlc.client.role.killer.sackghost.SackGhostRealmClientState;
import dev.caecorthus.sparkdlc.client.timestop.TimeStopClient;
import dev.caecorthus.sparkdlc.gamemode.rainvillage.RainVillageRoundComponent;
import dev.caecorthus.sparkdlc.gamemode.rainvillage.RainVillageSide;
import dev.caecorthus.sparkdlc.net.version.SparkDlcServerConnection;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostVictimComponent;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.sound.AbstractSoundInstance;
import net.minecraft.client.sound.SoundInstance;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.math.MathHelper;
import org.jetbrains.annotations.Nullable;

/**
 * The local mood of an open realm (StarRailExpress {@code SackGhostRealmFx}): one state machine, advanced once per
 * client tick, that every realm presentation reads — the post shader ({@link SackGhostRealmShader}), the floating
 * glyphs ({@link SackGhostRealmGlyphs}), the block retexturing ({@link SackGhostBlockChanges}), the fog
 * ({@link SackGhostRealmFog}) and, drawn here, the dark-red breathing screen edge, the centred timer panel with the
 * condemned warning, and the heartbeat / soul ambience.
 *
 * <p>StarRailExpress drove all of it with the {@code OTHERWORLD_AURA} and {@code GHOST_CONDEMNED} mob effects. Here
 * "inside the realm" is {@link #inRealm}: a realm is open ({@link SackGhostRealmClientState}, the S2C realm payload
 * every player of the world receives) and the local player is a living participant of a running round; "condemned"
 * is the local {@link SackGhostVictimComponent#condemned()}. It only reads synced state: it infers no death, moves no
 * camera and sends nothing.</p>
 *
 * <p>Numbers are StarRailExpress's: strength ramps in over 18 ticks and out over 12, pressure eases 12 % per tick
 * toward the elapsed share of the realm, the mark eases 0.12 per tick in and 0.15 out; the heartbeat comes every
 * 54 → 34 ticks as pressure rises (8 ticks faster and a little louder when condemned), the soul whisper every
 * 220 → 160 ticks; both are quiet, non-positional and on the AMBIENT category, at most one of each.</p>
 *
 * 开启中的里世界在本地的氛围状态（StarRailExpress {@code SackGhostRealmFx}）：一个每客户端刻推进一次的状态机，供所有里世界表现
 * 读取——后处理着色器（{@link SackGhostRealmShader}）、飘浮符纹（{@link SackGhostRealmGlyphs}）、方块换肤
 * （{@link SackGhostBlockChanges}）、雾（{@link SackGhostRealmFog}），以及在这里绘制的暗红呼吸屏幕边缘、居中的倒计时面板与判死提示、
 * 心跳与魂语环境音。
 *
 * <p>StarRailExpress 用 {@code OTHERWORLD_AURA} 与 {@code GHOST_CONDEMNED} 状态效果驱动这一切。这里“身处里世界”即
 * {@link #inRealm}：有里世界开启（{@link SackGhostRealmClientState}，世界内每名玩家都会收到的 S2C 里世界数据包），且本地玩家是进行中
 * 对局的存活参与者；“被判死”即本地的 {@link SackGhostVictimComponent#condemned()}。它只读取同步状态：不推断死亡、不移动镜头、
 * 不发送任何数据。</p>
 *
 * <p>数值沿用 StarRailExpress：强度 18 刻淡入、12 刻淡出，压迫感每刻向里世界已过比例靠近 12%，标记每刻 0.12 渐入、0.15 渐出；
 * 心跳随压迫感升高从每 54 刻加快到每 34 刻（被判死时再快 8 刻、略响），魂语每 220 → 160 刻；两者都很轻、无方位、走环境音类别，
 * 各自最多保留一个实例。</p>
 */
public final class SackGhostRealmFx {
    /** Dark red of the breathing edge and of the HUD fallback. / 呼吸边缘与 HUD 回退的暗红色。 */
    static final int EDGE_RGB = 0x36030A;
    /**
     * StarRailExpress: the panel's top edge. Here it is the resting place: the panel stands under the task compass
     * while that is up ({@link #panelTop()}), since the compass strip starts at about y 37.
     * 面板顶边（StarRailExpress）。在这里是静止位置：任务罗盘显示时面板排在它下方（{@link #panelTop()}），因为罗盘刻度带大约从
     * y 37 开始。
     */
    private static final int PANEL_TOP = 38;
    private static final int PANEL_BACKGROUND = 0xB00C060A;
    private static final int BORDER = 0xFF904249;
    /** The red border of a condemned player's panel. / 被判死玩家面板的红色边框。 */
    private static final int BORDER_CONDEMNED = 0xFFE35C58;
    private static final int BAR = 0xFF97434E;
    private static final int BAR_CONDEMNED = 0xFFDE5A54;
    private static final int TIMER_TEXT = 0xFFEAD2D2;
    private static final int CONDEMNED_TEXT = 0xFFFF8880;
    private static final float RAMP_IN = 1.0F / 18.0F;
    private static final float RAMP_OUT = 1.0F / 12.0F;
    /** The shader's {@code Entry} uniform falls from 1 to 0 over the first ticks. / 着色器 Entry 在最初这些刻内从 1 降到 0。 */
    private static final float ENTRY_TICKS = 32.0F;
    private static final Text CONDEMNED = Text.translatable("hud.sparkdlc.sack_ghost.realm.condemned");

    private static boolean registered;
    private static @Nullable ClientWorld world;
    private static @Nullable ClientPlayerEntity localPlayer;
    private static boolean active;
    private static boolean condemned;
    /** The local player is inside (or fading out) and no killer: the realm's fog applies. / 本地玩家身处其中（或淡出中）且不是杀手。 */
    private static boolean fogged;
    private static int remainingTicks;
    private static int totalTicks;
    private static int sessionTicks;
    private static int cachedSeconds = -1;
    private static Text timerText = Text.empty();
    private static float strength;
    private static float previousStrength;
    private static float pressure;
    private static float previousPressure;
    private static float mark;
    private static float previousMark;
    private static int heartbeatCooldown;
    private static int whisperCooldown;
    private static @Nullable SoundInstance heartbeat;
    private static @Nullable SoundInstance whisper;

    private SackGhostRealmFx() {
    }

    static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        // After the foundation's SackGhostRealmClientState.tick (registered earlier in SackGhostClientModule.init), so
        // the state read here is this tick's. / 排在地基的 SackGhostRealmClientState.tick 之后，读到的是本刻的状态。
        ClientTickEvents.END_CLIENT_TICK.register(SackGhostRealmFx::tick);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(SackGhostRealmFx::reset));
        HudRenderCallback.EVENT.register((context, tickCounter) -> renderPanel(context));
    }

    /**
     * Whether the local player can be shown a realm at all: in a world, alive, no spectator, playing a running round
     * on a confirmed SparkDLC server.
     * 本地玩家是否有资格看到里世界：身处世界、存活、非旁观、在已确认的 SparkDLC 服务器上参与进行中的对局。
     */
    private static boolean playable(MinecraftClient client) {
        ClientPlayerEntity player = client.player;
        return client.world != null && player != null && player.isAlive() && !player.isSpectator()
                && SparkDlcServerConnection.isConfirmedServer()
                && GameWorldComponent.KEY.get(client.world).isRunning()
                && GameFunctions.isPlayerPlayingAndAlive(player);
    }

    /**
     * StarRailExpress's "holds {@code OTHERWORLD_AURA}": a realm is open in this world and the local player is a living
     * participant of the round (the ghost itself included).
     * 相当于 StarRailExpress 的“持有 {@code OTHERWORLD_AURA}”：本世界有里世界开启，且本地玩家是对局的存活参与者（包括布袋鬼自己）。
     */
    public static boolean inRealm(MinecraftClient client) {
        return SackGhostRealmClientState.open() && playable(client);
    }

    /**
     * The role's clock as far as the client can tell: not paused and no time stop. The glyphs and the block spread
     * wait while it stands; cleanup never does.
     * 客户端所能判断的职业时钟：未暂停且没有时停。符纹与方块蔓延在时钟停止时等待；清理从不等待。
     */
    static boolean clockRunning(MinecraftClient client) {
        return !client.isPaused() && !TimeStopClient.isActive();
    }

    private static void tick(MinecraftClient client) {
        if (!playable(client)) {
            // Death, round end, leaving the world: everything goes at once. / 死亡、对局结束、离开世界：立即全部清除。
            if (world != null) {
                reset();
            }
            return;
        }
        if (world != client.world || localPlayer != client.player) {
            reset();
            world = client.world;
            localPlayer = client.player;
        }
        if (client.isPaused()) {
            stopSounds(client);
            return;
        }
        previousStrength = strength;
        previousPressure = pressure;
        previousMark = mark;
        boolean nextActive = SackGhostRealmClientState.open();
        if (nextActive && !active) {
            sessionTicks = 0;
            pressure = previousPressure = 0.0F;
            mark = previousMark = 0.0F;
            heartbeatCooldown = 40;
            whisperCooldown = 12;
            cachedSeconds = -1;
            stopSounds(client);
            SackGhostRealmGlyphs.activate(client);
        } else if (!nextActive && active) {
            stopSounds(client);
            SackGhostRealmGlyphs.deactivate();
        }
        active = nextActive;
        ClientPlayerEntity player = client.player;
        boolean nextCondemned = active && SackGhostVictimComponent.KEY.get(player).condemned();
        if (condemned != nextCondemned) {
            stopSounds(client);
            heartbeatCooldown = nextCondemned ? 8 : 40;
            whisperCooldown = nextCondemned ? 20 : 180;
        }
        condemned = nextCondemned;
        if (active) {
            totalTicks = SackGhostRealmClientState.duration();
            remainingTicks = MathHelper.clamp(SackGhostRealmClientState.remaining(), 0, Math.max(0, totalTicks));
            sessionTicks++;
            strength = Math.min(1.0F, strength + RAMP_IN);
            float progress = 1.0F - remainingTicks / (float) Math.max(1, totalTicks);
            pressure = MathHelper.lerp(0.12F, pressure, MathHelper.clamp(progress, 0.0F, 1.0F));
            mark = MathHelper.stepTowards(mark, condemned ? 1.0F : 0.0F, 0.12F);
            int seconds = (remainingTicks + 19) / 20;
            if (seconds != cachedSeconds) {
                cachedSeconds = seconds;
                timerText = Text.translatable("hud.sparkdlc.sack_ghost.realm.timer", seconds);
            }
            tickSounds(client);
            SackGhostRealmGlyphs.tick(client);
        } else {
            strength = Math.max(0.0F, strength - RAMP_OUT);
            mark = MathHelper.stepTowards(mark, 0.0F, 0.15F);
            if (strength > 0.0F) {
                sessionTicks++;
            }
            if (strength == 0.0F && previousStrength == 0.0F) {
                pressure = previousPressure = 0.0F;
                mark = previousMark = 0.0F;
                sessionTicks = 0;
                remainingTicks = totalTicks = 0;
                SackGhostRealmShader.release();
            }
        }
        // "Non-killer" as the client knows it: the effective-killer check the instinct code uses (the Impostor trait
        // counts, Conscience does not). Kept through the fade-out so the fog eases back with the strength.
        // The other souls of a Rain-Prayer Village are the ghost's side too.
        // 客户端所知的“非杀手”：与本能代码相同的有效杀手判定（内鬼词条算，善良词条不算）。淡出期间保留，使雾随强度渐渐恢复。
        // 祈雨村中的其他怨魂同样属于布袋鬼一方。
        fogged = (active || strength > 0.0F) && !SparkTraitsApi.isEffectiveKiller(
                GameWorldComponent.KEY.get(client.world).getRole(player), player)
                && RainVillageRoundComponent.KEY.get(client.world).sideOf(player) != RainVillageSide.VENGEFUL_SOULS;
    }

    private static void tickSounds(MinecraftClient client) {
        if (client.currentScreen != null || client.options.getSoundVolume(SoundCategory.AMBIENT) <= 0.0F
                || client.options.getSoundVolume(SoundCategory.MASTER) <= 0.0F) {
            stopSounds(client);
            return;
        }
        if (--heartbeatCooldown <= 0) {
            if (heartbeat != null) {
                client.getSoundManager().stop(heartbeat);
            }
            heartbeat = new RealmSound(SoundEvents.ENTITY_WARDEN_HEARTBEAT,
                    0.82F + pressure * 0.12F, 0.10F + pressure * 0.05F + (condemned ? 0.04F : 0.0F));
            client.getSoundManager().play(heartbeat);
            heartbeatCooldown = 54 - (int) (pressure * 20.0F) - (condemned ? 8 : 0);
        }
        if (--whisperCooldown <= 0) {
            if (whisper != null) {
                client.getSoundManager().stop(whisper);
            }
            whisper = new RealmSound(SoundEvents.PARTICLE_SOUL_ESCAPE.value(), 0.65F,
                    0.045F + pressure * 0.015F + (condemned ? 0.015F : 0.0F));
            client.getSoundManager().play(whisper);
            whisperCooldown = 220 - (int) (pressure * 60.0F);
        }
    }

    private static void stopSounds(MinecraftClient client) {
        if (heartbeat != null) {
            client.getSoundManager().stop(heartbeat);
        }
        if (whisper != null) {
            client.getSoundManager().stop(whisper);
        }
        heartbeat = whisper = null;
    }

    /**
     * {@code InGameHud.render} HEAD, under every HUD layer ({@code SackGhostRealmHudEdgeMixin}): the stand-in for the
     * post shader while that cannot run, then the dark-red breathing edge. Neither is drawn for the Blind (screen
     * filters stand down while {@code BlindView.isActive}); the edge follows F1 as in StarRailExpress.
     * {@code InGameHud.render} 的 HEAD，位于所有 HUD 层之下（{@code SackGhostRealmHudEdgeMixin}）：先画后处理无法运行时的替代层，
     * 再画暗红呼吸边缘。盲人都不绘制（{@code BlindView.isActive} 时屏幕滤镜让路）；边缘与 StarRailExpress 一样随 F1 隐藏。
     */
    public static void renderEdge(DrawContext context, float tickDelta) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (!hasVisuals() || BlindView.isActive(client)) {
            return;
        }
        SackGhostRealmShader.renderHudFallback(context, tickDelta);
        if (client.options.hudHidden) {
            return;
        }
        int width = context.getScaledWindowWidth();
        int height = context.getScaledWindowHeight();
        float breath = 0.5F + 0.5F * MathHelper.sin(time(tickDelta) * (1.6F + pressure(tickDelta) * 0.8F));
        float edge = strength(tickDelta) * (0.035F + pressure(tickDelta) * 0.025F
                + markStrength(tickDelta) * 0.025F + breath * 0.015F);
        int edgeColor = ((int) (edge * 255.0F) << 24) | EDGE_RGB;
        int band = Math.max(8, height / 7);
        context.fillGradient(0, 0, width, band, edgeColor, EDGE_RGB);
        context.fillGradient(0, height - band, width, height, EDGE_RGB, edgeColor);
        int side = Math.max(6, width / 12);
        for (int i = 0; i < 4; i++) {
            int alpha = (int) (edge * 255.0F * (1.0F - i / 4.0F));
            int color = (alpha << 24) | EDGE_RGB;
            context.fill(i * side / 4, 0, (i + 1) * side / 4, height, color);
            context.fill(width - (i + 1) * side / 4, 0, width - i * side / 4, height, color);
        }
    }

    /**
     * The timer panel of everyone inside: remaining seconds and a time bar, and for a condemned player the warning
     * line under a red border. It never depends on the shader, so the danger is told with post effects off too.
     * StarRailExpress's second line (the relic's rescue hint) is not ported with the relic, so the condemned panel is
     * 28 px tall instead of 39.
     * 身处其中的每个人的倒计时面板：剩余秒数与时间条；被判死的玩家还有红色边框下的警示行。它从不依赖着色器，关闭后处理时也能得知
     * 危险。StarRailExpress 的第二行（镇魂印的解救提示）随镇魂印一并不移植，因此判死面板高 28 像素而不是 39。
     */
    private static void renderPanel(DrawContext context) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (!panelShown(client)) {
            return;
        }
        int top = panelTop();
        int width = context.getScaledWindowWidth();
        int center = width / 2;
        int panelWidth = panelWidth(client.textRenderer, width);
        int left = center - panelWidth / 2;
        int bottom = top + panelHeight();
        context.fill(left, top, left + panelWidth, bottom, PANEL_BACKGROUND);
        context.fill(left, top, left + 2, bottom, condemned ? BORDER_CONDEMNED : BORDER);
        context.drawCenteredTextWithShadow(client.textRenderer, timerText, center, top + 3, TIMER_TEXT);
        int barWidth = (int) ((panelWidth - 4)
                * MathHelper.clamp(remainingTicks / (float) Math.max(1, totalTicks), 0.0F, 1.0F));
        context.fill(left + 2, bottom - 2, left + 2 + barWidth, bottom, condemned ? BAR_CONDEMNED : BAR);
        if (condemned) {
            context.drawCenteredTextWithShadow(client.textRenderer, CONDEMNED, center, top + 15,
                    CONDEMNED_TEXT);
        }
    }

    private static boolean panelShown(MinecraftClient client) {
        return active && hasVisuals() && !client.options.hudHidden;
    }

    private static int panelHeight() {
        return condemned ? 28 : 15;
    }

    private static int panelWidth(TextRenderer font, int screenWidth) {
        int panelWidth = Math.max(130, font.getWidth(timerText) + 16);
        if (condemned) {
            panelWidth = Math.max(panelWidth, font.getWidth(CONDEMNED) + 16);
        }
        return Math.min(panelWidth, screenWidth - 12);
    }

    /** The panel's top edge: {@link #PANEL_TOP}, or under the task compass. / 面板顶边：{@link #PANEL_TOP}，或任务罗盘下方。 */
    private static int panelTop() {
        return SackGhostHudRules.under(PANEL_TOP, TaskNavigationHud.reachBottom());
    }

    /**
     * The screen y the timer panel reaches, 0 while it is not shown: the Sack Ghost's gun warning stands under it.
     * 倒计时面板到达的屏幕 y，未显示时为 0：布袋鬼的枪械警示排在它下方。
     */
    public static int panelBottom() {
        return panelShown(MinecraftClient.getInstance()) ? panelTop() + panelHeight() : 0;
    }

    /** The screen x the timer panel reaches while it is shown. / 倒计时面板显示时向右到达的屏幕 x。 */
    public static int panelRight(int screenWidth) {
        return (screenWidth + panelWidth(MinecraftClient.getInstance().textRenderer, screenWidth)) / 2;
    }

    /** Whether anything of the realm is still on screen (open, or fading out). / 里世界是否仍有画面（开启中或淡出中）。 */
    static boolean hasVisuals() {
        MinecraftClient client = MinecraftClient.getInstance();
        return world != null && world == client.world && localPlayer == client.player
                && (strength > 0.0F || previousStrength > 0.0F) && playable(client);
    }

    /** See {@link #fogged}; read per frame by the fog hook. / 见 {@link #fogged}；雾钩子逐帧读取。 */
    static boolean fogged() {
        return fogged;
    }

    static float strength(float partial) {
        return MathHelper.lerp(MathHelper.clamp(partial, 0.0F, 1.0F), previousStrength, strength);
    }

    static float pressure(float partial) {
        return MathHelper.lerp(MathHelper.clamp(partial, 0.0F, 1.0F), previousPressure, pressure);
    }

    static float markStrength(float partial) {
        return MathHelper.lerp(MathHelper.clamp(partial, 0.0F, 1.0F), previousMark, mark);
    }

    /** Seconds since the realm reached this client. / 里世界到达本客户端以来的秒数。 */
    static float time(float partial) {
        return (Math.max(0, sessionTicks - 1) + MathHelper.clamp(partial, 0.0F, 1.0F)) / 20.0F;
    }

    static float entry(float partial) {
        return active ? 1.0F - MathHelper.clamp((sessionTicks + partial) / ENTRY_TICKS, 0.0F, 1.0F) : 0.0F;
    }

    /**
     * Drops every piece of local realm state at once: death, round end, world change, disconnect. The glyphs go, the
     * retextured blocks are put back in this same call and the shader's processor is released. Client thread.
     * 立即清除全部本地里世界状态：死亡、对局结束、换世界、断线。符纹消失，换肤方块在同一次调用中还原，着色器处理器被释放。
     * 客户端线程。
     */
    static void reset() {
        stopSounds(MinecraftClient.getInstance());
        active = condemned = fogged = false;
        world = null;
        localPlayer = null;
        remainingTicks = totalTicks = sessionTicks = 0;
        cachedSeconds = -1;
        timerText = Text.empty();
        strength = previousStrength = pressure = previousPressure = mark = previousMark = 0.0F;
        heartbeatCooldown = whisperCooldown = 0;
        SackGhostRealmGlyphs.reset();
        SackGhostRealmShader.release();
    }

    /** Quiet, non-positional, played once; AMBIENT category. / 轻声、无方位、只播一次；环境音类别。 */
    private static final class RealmSound extends AbstractSoundInstance {
        private RealmSound(SoundEvent event, float pitch, float volume) {
            super(event, SoundCategory.AMBIENT, SoundInstance.createRandom());
            this.pitch = pitch;
            this.volume = volume;
            this.relative = true;
            this.repeat = false;
            this.attenuationType = SoundInstance.AttenuationType.NONE;
        }
    }
}
