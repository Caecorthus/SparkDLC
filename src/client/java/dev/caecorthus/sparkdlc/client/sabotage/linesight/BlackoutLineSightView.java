package dev.caecorthus.sparkdlc.client.sabotage.linesight;

import com.mojang.blaze3d.platform.GlConst;
import com.mojang.blaze3d.platform.GlDebugInfo;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.client.compat.iris.IrisShaderPacks;
import dev.caecorthus.sparkdlc.client.mixin.render.PostEffectProcessorAccessor;
import dev.caecorthus.sparkdlc.client.render.BlockEntityDepthPass;
import dev.caecorthus.sparkdlc.client.render.entity.SecondaryWorldPass;
import dev.caecorthus.sparkdlc.client.role.civilian.blind.BlindView;
import dev.caecorthus.sparkdlc.client.sabotage.BlackoutSightClient;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.gl.JsonEffectShaderProgram;
import net.minecraft.client.gl.PostEffectPass;
import net.minecraft.client.gl.PostEffectProcessor;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.util.Identifier;
import net.minecraft.util.Util;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;

import java.io.IOException;

/**
 * Blackout line vision (owner 2026-12-02): a player the server granted it (the blackout's Blindness) sees white edge
 * lines of the BLOCKS within {@link BlackoutLineSightClientRules#RADIUS} drawn over the normal dark frame. Only blocks: other
 * players, corpses, dropped items and every other entity never become line art, so nothing invisible or faded is
 * exposed. A PRIVATE post processor (never {@code GameRenderer.postProcessor}), one world pass per frame:
 * <ol>
 *   <li>{@link #beginFrame} at {@code WorldRenderEvents.START}: decides once for the frame
 *   ({@link BlackoutLineSightClientRules#draws}).</li>
 *   <li>{@link #beforeTerrainSetup} / {@link #afterTerrainSetup} around {@code WorldRenderer#setupTerrain}
 *   ({@code BlackoutLineSightFogMixin}): the terrain fog end is lifted for the section search only and put back, so
 *   Sodium's fog occlusion keeps the sections within reach while the visible Blindness fog is unchanged.</li>
 *   <li>{@link #captureTerrain} at {@code WorldRenderEvents.BEFORE_ENTITIES}: copies the main depth (solid and cutout
 *   terrain, no entity yet) into {@code blackout_depth} and adds the nearby block entities ({@link BlockEntityDepthPass}).
 *   Translucent terrain (stained glass, Wathe's glass panels, water) is not in it.</li>
 *   <li>{@link #composite} at {@code WorldRenderEvents.END}, right after {@code WorldRenderer#render}: the edge pass
 *   writes the lines into {@code blackout_lines} and that target is blended over the main colour, depth untouched.
 *   The hand and the entity-outline framebuffer (instinct, glowing) are drawn after it, so they lie on top.</li>
 * </ol>
 * Fails open: an Iris shader pack, a failed load or render, or a frame without a capture draws nothing (the normal dark
 * frame, no HUD message); a failed pipeline is rebuilt after a growing backoff
 * ({@link BlackoutLineSightClientRules#retryDelaySeconds}). Released on every inactive frame; {@link #reset()} on disconnect,
 * join and resource reload.
 * 熄灯线条视野（所有者 2026-12-02）：服务端给予该视野的玩家（熄灯失明者）在普通的黑暗画面上方看到
 * {@link BlackoutLineSightClientRules#RADIUS} 以内方块的白色边缘线。只有方块：其他玩家、尸体、掉落物以及其他所有实体都不会成为线稿，
 * 因此任何隐身或淡化的东西都不会暴露。私有后处理器（从不使用 {@code GameRenderer.postProcessor}），每帧一次世界渲染：
 * 1）{@link #beginFrame} 于 {@code WorldRenderEvents.START}：本帧只判定一次（{@link BlackoutLineSightClientRules#draws}）。
 * 2）{@link #beforeTerrainSetup} / {@link #afterTerrainSetup} 包住 {@code WorldRenderer#setupTerrain}
 * （{@code BlackoutLineSightFogMixin}）：只为区块段搜索抬高地形雾终点，随后恢复，使 Sodium 的雾遮挡保留可达范围内的区块段，
 * 而可见的失明雾不变。3）{@link #captureTerrain} 于 {@code WorldRenderEvents.BEFORE_ENTITIES}：把主深度（实心与镂空地形，
 * 尚无实体）拷贝到 {@code blackout_depth}，并加入附近的方块实体（{@link BlockEntityDepthPass}）。半透明地形（染色玻璃、
 * Wathe 玻璃板、水）不在其中。4）{@link #composite} 于 {@code WorldRenderEvents.END}，即 {@code WorldRenderer#render} 刚结束：
 * 边缘 pass 把线条写进 {@code blackout_lines}，再把该目标混合到主颜色上，深度不动。手与实体描边帧缓冲（本能、发光）
 * 在其之后绘制，因此位于线条之上。
 * 失败即不画：Iris 光影包、加载或渲染失败、本帧没有捕获时都不画任何东西（保持普通黑暗画面，无 HUD 提示）；失败的管线在逐渐
 * 变长的退避后重建（{@link BlackoutLineSightClientRules#retryDelaySeconds}）。非激活帧都会释放；断线、加入与资源重载时调用
 * {@link #reset()}。
 */
public final class BlackoutLineSightView {
    public static final Identifier EFFECT = SparkDLC.id("shaders/post/blackout_lines.json");
    static final String DEPTH_TARGET = "blackout_depth";
    static final String LINES_TARGET = "blackout_lines";
    @Nullable
    private static PostEffectProcessor processor;
    @Nullable
    private static Framebuffer processorTarget;
    private static int processorWidth = -1;
    private static int processorHeight = -1;
    /** This frame's decision, made at START. / 本帧在 START 做出的判定。 */
    private static boolean frameActive;
    /** The terrain depth of this frame is in {@code blackout_depth}. / 本帧的地形深度已在 {@code blackout_depth} 中。 */
    private static boolean captured;
    private static boolean fogLifted;
    private static float savedFogEnd;
    private static float liftedFogEnd;
    private static boolean failed;
    /** Failures since the last reset; drives the rebuild backoff. / 自上次重置以来的失败次数，决定重建退避。 */
    private static int failures;
    private static long retryAtNanos;
    private static final Matrix4f INVERSE_PROJECTION = new Matrix4f();

    private BlackoutLineSightView() {
    }

    /**
     * {@code WorldRenderEvents.START}; render thread. A secondary world pass (scope picture-in-picture) is ignored and
     * keeps the main pass's decision.
     * {@code WorldRenderEvents.START}；渲染线程。忽略第二次世界渲染（瞄准镜画中画），保留主 pass 的判定。
     */
    public static void beginFrame(WorldRenderContext context) {
        if (SecondaryWorldPass.isActive()) {
            return;
        }
        captured = false;
        if (!wanted(MinecraftClient.getInstance())) {
            frameActive = false;
            release();
            return;
        }
        if (failed && Util.getMeasuringTimeNano() - retryAtNanos >= 0L) {
            // Backoff elapsed: rebuild from scratch; failing again waits longer. / 退避结束：从头重建；再次失败会等待更久。
            failed = false;
        }
        frameActive = !failed;
    }

    /**
     * {@code WorldRenderer#render}, right before {@code setupTerrain}; render thread.
     * {@code WorldRenderer#render} 中紧接 {@code setupTerrain} 之前；渲染线程。
     */
    public static void beforeTerrainSetup() {
        if (SecondaryWorldPass.isActive()) {
            return;
        }
        fogLifted = false;
        if (!frameActive) {
            return;
        }
        float current = RenderSystem.getShaderFogEnd();
        float lifted = BlackoutLineSightClientRules.liftedFogEnd(current);
        if (lifted != current) {
            savedFogEnd = current;
            liftedFogEnd = lifted;
            fogLifted = true;
            RenderSystem.setShaderFogEnd(lifted);
        }
    }

    /**
     * {@code WorldRenderer#render}, right after {@code setupTerrain}; render thread. Puts the fog end back before the
     * terrain layers draw with it.
     * {@code WorldRenderer#render} 中紧接 {@code setupTerrain} 之后；渲染线程。在地形层用到雾之前恢复雾终点。
     */
    public static void afterTerrainSetup() {
        if (SecondaryWorldPass.isActive() || !fogLifted) {
            return;
        }
        fogLifted = false;
        if (BlackoutLineSightClientRules.restoresFogEnd(RenderSystem.getShaderFogEnd(), liftedFogEnd)) {
            RenderSystem.setShaderFogEnd(savedFogEnd);
        }
    }

    /**
     * {@code WorldRenderEvents.BEFORE_ENTITIES}; render thread. Restores the framebuffer binding it found.
     * {@code WorldRenderEvents.BEFORE_ENTITIES}；渲染线程。恢复进入时的帧缓冲绑定。
     */
    public static void captureTerrain(WorldRenderContext context) {
        if (SecondaryWorldPass.isActive()) {
            return;
        }
        captured = false;
        if (!frameActive) {
            return;
        }
        MinecraftClient client = MinecraftClient.getInstance();
        PostEffectProcessor active = ensureProcessor(client);
        if (active == null) {
            return;
        }
        Framebuffer depth = active.getSecondaryTarget(DEPTH_TARGET);
        if (depth == null || active.getSecondaryTarget(LINES_TARGET) == null) {
            fail(new IllegalStateException("blackout_lines.json lacks its targets"));
            return;
        }
        int bound = GlStateManager.getBoundFramebuffer();
        try {
            depth.copyDepthFrom(client.getFramebuffer());
            BlockEntityDepthPass.render(client, depth, context.projectionMatrix(), context.positionMatrix(),
                    context.camera().getPos(), context.tickCounter().getTickDelta(false),
                    BlackoutLineSightClientRules.BLOCK_ENTITY_REACH, BlackoutLineSightClientRules::blockEntityInReach,
                    null, "Blackout line vision");
            INVERSE_PROJECTION.set(context.projectionMatrix()).invert();
            captured = true;
        } catch (RuntimeException exception) {
            fail(exception);
        } finally {
            // copyDepthFrom leaves FBO 0 bound and the block entity draw binds the private target.
            // copyDepthFrom 结束时绑定的是 FBO 0，方块实体绘制会绑定私有目标。
            GlStateManager._glBindFramebuffer(GlConst.GL_FRAMEBUFFER, bound);
        }
    }

    /**
     * {@code WorldRenderEvents.END}; render thread. Leaves the main framebuffer bound with its viewport, blending as
     * found and the depth test as found.
     * {@code WorldRenderEvents.END}；渲染线程。结束时主帧缓冲已绑定并设好视口，混合与深度测试保持进入时的状态。
     */
    public static void composite(WorldRenderContext context) {
        if (SecondaryWorldPass.isActive()) {
            return;
        }
        boolean wasCaptured = captured;
        captured = false;
        PostEffectProcessor active = processor;
        if (!frameActive || !wasCaptured || active == null) {
            return;
        }
        Framebuffer lines = active.getSecondaryTarget(LINES_TARGET);
        if (lines == null) {
            return;
        }
        Framebuffer main = MinecraftClient.getInstance().getFramebuffer();
        boolean blend = GL11.glIsEnabled(GL11.GL_BLEND);
        boolean depthTest = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
        // Same state vanilla sets before its own post pass. / 与原版后处理前设置的状态一致。
        RenderSystem.disableBlend();
        RenderSystem.disableDepthTest();
        RenderSystem.resetTextureMatrix();
        try {
            for (PostEffectPass pass : ((PostEffectProcessorAccessor) active).sparkdlc$getPasses()) {
                JsonEffectShaderProgram program = pass.getProgram();
                program.getUniformByNameOrDummy("InvProj").set(INVERSE_PROJECTION);
                program.getUniformByNameOrDummy("Radius").set(BlackoutLineSightClientRules.RADIUS);
                program.getUniformByNameOrDummy("FullRadius").set(BlackoutLineSightClientRules.FULL_BRIGHTNESS_RADIUS);
                program.getUniformByNameOrDummy("Brightness").set(BlackoutLineSightClientRules.PEAK_BRIGHTNESS);
                pass.render(0.0F);
            }
            // Lines are white with their strength in alpha: blend them over the frame like vanilla's entity outlines,
            // without touching the main depth or alpha.
            // 线条为白色、强度存于 alpha：像原版实体描边那样混合到画面上，不改动主深度与 alpha。
            main.beginWrite(true);
            RenderSystem.enableBlend();
            RenderSystem.blendFuncSeparate(GlStateManager.SrcFactor.SRC_ALPHA,
                    GlStateManager.DstFactor.ONE_MINUS_SRC_ALPHA, GlStateManager.SrcFactor.ZERO,
                    GlStateManager.DstFactor.ONE);
            lines.draw(main.textureWidth, main.textureHeight, false);
        } catch (RuntimeException exception) {
            fail(exception);
        } finally {
            main.beginWrite(true);
            RenderSystem.defaultBlendFunc();
            if (blend) {
                RenderSystem.enableBlend();
            } else {
                RenderSystem.disableBlend();
            }
            if (depthTest) {
                RenderSystem.enableDepthTest();
            } else {
                RenderSystem.disableDepthTest();
            }
        }
    }

    /**
     * Releases GL objects on disconnect, join or resource reload and allows a fresh load; deferred to the render thread
     * when called elsewhere.
     * 断线、加入或资源重载时释放 GL 对象并允许重新加载；在其他线程调用时推迟到渲染线程。
     */
    public static void reset() {
        if (!RenderSystem.isOnRenderThread()) {
            RenderSystem.recordRenderCall(BlackoutLineSightView::reset);
            return;
        }
        release();
        BlockEntityDepthPass.close();
        frameActive = false;
        captured = false;
        fogLifted = false;
        failed = false;
        failures = 0;
        retryAtNanos = 0L;
    }

    private static void release() {
        if (processor != null) {
            processor.close();
            processor = null;
        }
        processorTarget = null;
        processorWidth = -1;
        processorHeight = -1;
        captured = false;
    }

    /**
     * The client-side gates over the server's grant; the grant is read first, so every other client leaves at once.
     * 服务端给予之上的客户端条件；先读给予标记，其他客户端立即返回。
     */
    private static boolean wanted(MinecraftClient client) {
        if (!BlackoutSightClient.lineSightGranted()) {
            return false;
        }
        ClientPlayerEntity player = client.player;
        if (player == null || client.world == null) {
            return false;
        }
        return BlackoutLineSightClientRules.draws(true,
                GameWorldComponent.KEY.get(client.world).isRunning(),
                GameFunctions.isPlayerPlayingAndAlive(player),
                player.isSpectator(),
                client.getCameraEntity() == player,
                BlindView.isActive(client),
                player.hasStatusEffect(StatusEffects.NIGHT_VISION),
                IrisShaderPacks.inUseOrUnknownThisFrame());
    }

    @Nullable
    private static PostEffectProcessor ensureProcessor(MinecraftClient client) {
        Framebuffer framebuffer = client.getFramebuffer();
        if (framebuffer.textureWidth <= 0 || framebuffer.textureHeight <= 0) {
            return null;
        }
        if (processor != null && processorTarget != framebuffer) {
            release();
        }
        try {
            if (processor == null) {
                processor = new PostEffectProcessor(client.getTextureManager(), client.getResourceManager(),
                        framebuffer, EFFECT);
                processorTarget = framebuffer;
                processorWidth = -1;
                processorHeight = -1;
            }
            if (processorWidth != framebuffer.textureWidth || processorHeight != framebuffer.textureHeight) {
                // First use or window resize: (re)build the private targets in place. / 首次使用或窗口尺寸变化：原地（重新）构建私有目标。
                processor.setupDimensions(framebuffer.textureWidth, framebuffer.textureHeight);
                processorWidth = framebuffer.textureWidth;
                processorHeight = framebuffer.textureHeight;
            }
            return processor;
        } catch (IOException | RuntimeException exception) {
            // JsonSyntaxException, GL compile errors and resize failures: draw nothing until the retry.
            // JsonSyntaxException、GL 编译错误与尺寸重建失败：重试前不画。
            fail(exception);
            return null;
        }
    }

    private static void fail(Exception exception) {
        failures++;
        int retrySeconds = BlackoutLineSightClientRules.retryDelaySeconds(failures);
        if (failures == 1) {
            SparkDLC.LOGGER.warn("Blackout line vision failed on {} / {} / OpenGL {}; the frame stays dark, "
                            + "retrying in {} s", GlDebugInfo.getRenderer(), GlDebugInfo.getVendor(),
                    GlDebugInfo.getVersion(), retrySeconds, exception);
        } else {
            SparkDLC.LOGGER.warn("Blackout line vision failed again (#{}): {}; retrying in {} s", failures,
                    exception.toString(), retrySeconds);
        }
        release();
        failed = true;
        frameActive = false;
        retryAtNanos = Util.getMeasuringTimeNano() + retrySeconds * 1_000_000_000L;
    }
}
