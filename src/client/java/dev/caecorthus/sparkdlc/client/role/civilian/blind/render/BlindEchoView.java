package dev.caecorthus.sparkdlc.client.role.civilian.blind.render;

import com.mojang.blaze3d.platform.GlConst;
import com.mojang.blaze3d.platform.GlDebugInfo;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.caecorthus.sparkdlc.role.killer.phantom.PhantomInvisibilityRules;
import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.client.compat.iris.IrisShaderPacks;
import dev.caecorthus.sparkdlc.client.role.civilian.blind.BlindPerceptionClientState;
import dev.caecorthus.sparkdlc.client.role.civilian.blind.BlindView;
import dev.caecorthus.sparkdlc.client.mixin.render.PostEffectProcessorAccessor;
import dev.caecorthus.sparkdlc.client.render.BlockEntityDepthPass;
import dev.caecorthus.sparkdlc.client.render.TranslucentTerrainDepthPass;
import dev.caecorthus.sparkdlc.client.render.WraithClientState;
import dev.caecorthus.sparkdlc.client.render.entity.SecondaryWorldPass;
import dev.caecorthus.sparkdlc.compat.noellesroles.NoellesTaotieSeekerBridge;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.block.BlockState;
import net.minecraft.block.ShapeContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.gl.JsonEffectShaderProgram;
import net.minecraft.client.gl.PostEffectPass;
import net.minecraft.client.gl.PostEffectProcessor;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.Identifier;
import net.minecraft.util.Util;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.BlockView;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * The Blind's screen (C4, C13, D1): a PRIVATE post processor (Seeker pattern, never
 * {@code GameRenderer.postProcessor}).
 * <ol>
 *   <li>{@link #beginFrame} at {@code WorldRenderEvents.START}: picks this frame's perceived bodies and records the
 *   world pass's own draw of them (entity render protocol, {@link BlindSilhouettePass#beginFrame}), and fills the
 *   {@link BlindEchoReveal} that keeps unrevealed non-player entities out of the world pass.</li>
 *   <li>{@link #captureMap} at {@code WorldRenderEvents.BEFORE_ENTITIES}: copies main's depth (solid and cutout terrain,
 *   no entity yet) into {@code blind_map} and adds the block entities ({@link BlockEntityDepthPass}) and the
 *   translucent terrain ({@link TranslucentTerrainDepthPass}): the map the Blind
 *   always sees, which no entity ever enters (owner 2026-12-02).</li>
 *   <li>{@link #captureWorld} at {@code WorldRenderEvents.BEFORE_DEBUG_RENDER}: records this frame's projection, view
 *   rotation and camera, and draws the perceived bodies into {@code blind_sil} ({@link BlindSilhouettePass}).</li>
 *   <li>{@link #captureDepth} at the head of the world's {@code ParticleManager#renderParticles} (both graphics
 *   branches): copies the world depth into {@code blind_depth} after translucent terrain (glass, Wathe hull and privacy
 *   panels) and the full entity flush, but before particles, so glass reads as a wall and no particle enters the
 *   line art. In Fabulous! that depth lives in the translucent target, which started as a copy of main's.</li>
 *   <li>{@link #renderFrame} right after {@code GameRenderer#render}'s {@code Framebuffer#beginWrite(Z)} (after every
 *   other filter of the mod, before the GUI): writes black plus white line art over the whole main framebuffer, so
 *   every earlier image (sky, particles, outlines, other filters) is consumed; the entity-outline framebuffer is never
 *   composited again.</li>
 * </ol>
 * Fails closed: with an Iris shader pack, a failed load, a missing capture or the camera off the Blind, the world is
 * painted black, never shown unfiltered; the HUD hint names the shader pack only when Iris reports one, and a failed
 * pipeline is rebuilt after a growing backoff ({@link BlindEchoMode#retryDelaySeconds}). Released on every inactive
 * frame; {@link #reset()} on disconnect and resource reload.
 * 盲人的画面（C4、C13、D1）：私有后处理器（搜寻者模式，从不使用 {@code GameRenderer.postProcessor}）。
 * 0）{@link #beginFrame} 于 {@code WorldRenderEvents.START}：选出本帧被感知的身体，并录制世界 pass 自己对它们的绘制
 * （实体渲染协议，{@link BlindSilhouettePass#beginFrame}），并填充 {@link BlindEchoReveal}，让未被显出的非玩家实体不进入
 * 世界 pass。0b）{@link #captureMap} 于 {@code WorldRenderEvents.BEFORE_ENTITIES}：把主深度（实心与镂空地形，尚无实体）
 * 拷贝到 {@code blind_map}，并加入方块实体（{@link BlockEntityDepthPass}）与半透明地形（{@link TranslucentTerrainDepthPass}）：这是盲人始终能看到的地图，任何实体都不会进入其中
 * （所有者 2026-12-02）。1）{@link #captureWorld} 于
 * {@code WorldRenderEvents.BEFORE_DEBUG_RENDER}：记录本帧投影、视角旋转与相机位置，并把被感知身体画到 {@code blind_sil}
 * （{@link BlindSilhouettePass}）。2）{@link #captureDepth} 位于世界渲染中
 * {@code ParticleManager#renderParticles} 的开头（两种画质分支都有）：在半透明地形（玻璃、Wathe 船体与隐私玻璃板）
 * 和实体全部刷新之后、粒子之前，把世界深度拷贝到 {@code blind_depth}，使玻璃被当作墙，且粒子不会进入线稿。
 * Fabulous! 下该深度位于半透明目标中，它起初就是主深度的拷贝。3）{@link #renderFrame} 紧接在 {@code GameRenderer#render} 的
 * {@code Framebuffer#beginWrite(Z)} 之后（本模组其他所有滤镜之后、GUI 之前）：把整个主帧缓冲写成黑底白线，
 * 吞掉之前的所有画面（天空、粒子、描边、其他滤镜），且不再合成实体描边帧缓冲。
 * 失败即全黑：开着 Iris 光影包、加载失败、缺少捕获或镜头不在盲人身上时，世界画成全黑，绝不显示未过滤画面；
 * 只有 Iris 报告光影包时 HUD 提示才提到光影包，失败的管线会在逐渐变长的退避后重建
 * （{@link BlindEchoMode#retryDelaySeconds}）。非激活帧都会释放；断线与资源重载时调用 {@link #reset()}。
 */
public final class BlindEchoView {
    public static final Identifier EFFECT = SparkDLC.id("shaders/post/blind_echo.json");
    static final String DEPTH_TARGET = "blind_depth";
    static final String SILHOUETTE_TARGET = "blind_sil";
    static final String MAP_TARGET = "blind_map";
    static final String ECHO_PROGRAM = "sparkdlc_blind_echo";
    static final String BLUR_PROGRAM = "sparkdlc_blind_blur";
    /** Feet and head sample heights (fractions of the body height) for "partly hidden". / “部分被遮挡”的脚与头采样高度。 */
    private static final double FEET = 0.1;
    private static final double HEAD = 0.9;
    @Nullable
    private static PostEffectProcessor processor;
    @Nullable
    private static Framebuffer processorTarget;
    private static int processorWidth = -1;
    private static int processorHeight = -1;
    private static boolean failed;
    /** Failures since the last reset; drives the rebuild backoff. / 自上次重置以来的失败次数，决定重建退避。 */
    private static int failures;
    private static long retryAtNanos;
    private static boolean captured;
    /** captureWorld ran this frame and the depth copy is still due. / 本帧已运行 captureWorld，深度拷贝尚未进行。 */
    private static boolean depthPending;
    /** captureMap filled {@code blind_map} this frame. / 本帧 captureMap 已填充 {@code blind_map}。 */
    private static boolean mapCaptured;
    private static BlindEchoMode.Hint hint = BlindEchoMode.Hint.NONE;
    private static int missedCaptures;
    private static double cameraX;
    private static double cameraY;
    private static double cameraZ;
    private static final Matrix4f PROJECTION = new Matrix4f();
    private static final Matrix4f VIEW_ROTATION = new Matrix4f();
    private static final BlindEchoUniforms UNIFORMS = new BlindEchoUniforms();
    private static final List<AbstractClientPlayerEntity> BODIES = new ArrayList<>();
    private static final List<BlindEchoUniforms.Body> BODY_CENTRES = new ArrayList<>();
    /** This frame's reveal for non-player entities; empty hides them all. / 本帧非玩家实体的显出范围；为空时全部隐藏。 */
    private static final BlindEchoReveal REVEAL = new BlindEchoReveal();
    /** {@link #beginFrame} picked this frame's {@link #BODIES}. / {@link #beginFrame} 已选出本帧的 {@link #BODIES}。 */
    private static boolean bodiesSelected;

    private BlindEchoView() {
    }

    /**
     * {@code WorldRenderEvents.START}; render thread. Picks this frame's perceived bodies before the world pass draws
     * them and starts recording that draw, so their silhouettes reuse its geometry. A secondary world pass (scope
     * picture-in-picture) is ignored.
     * {@code WorldRenderEvents.START}；渲染线程。在世界 pass 绘制之前选出本帧被感知的身体并开始录制这次绘制，使轮廓复用其几何。
     * 忽略第二次世界渲染（瞄准镜画中画）。
     */
    public static void beginFrame(WorldRenderContext context) {
        if (SecondaryWorldPass.isActive()) {
            return;
        }
        bodiesSelected = false;
        mapCaptured = false;
        REVEAL.clear();
        MinecraftClient client = MinecraftClient.getInstance();
        if (!BlindView.isActive(client) || !seesOwnView(client) || IrisShaderPacks.inUseOrUnknown()) {
            BlindSilhouettePass.discardFrame();
            return;
        }
        long now = Util.getMeasuringTimeNano();
        selectBodies(client, context.camera().getPos(), now);
        BlindSilhouettePass.beginFrame(BODIES);
        bodiesSelected = true;
        fillReveal(now, context.tickCounter().getTickDelta(true));
    }

    /**
     * Whether this frame's echo lights any point of the box, so a non-player entity there may enter the frame
     * ({@link BlindEchoReveal}); false on a frame that shows no echo (black). Render thread.
     * 本帧回声是否点亮该碰撞箱内的任一点，从而允许那里的非玩家实体进入画面（{@link BlindEchoReveal}）；不显示回声的帧
     * （全黑）为 false。渲染线程。
     */
    public static boolean reveals(Box box) {
        return REVEAL.reveals(box.minX, box.minY, box.minZ, box.maxX, box.maxY, box.maxZ);
    }

    /**
     * The pulses and perceived bodies the echo pass will light, for the entity veto during this frame's world pass.
     * 回声 pass 将要点亮的脉冲与被感知身体，供本帧世界 pass 中的实体否决使用。
     */
    private static void fillReveal(long now, float tickDelta) {
        REVEAL.setPulses(BlindPerceptionClientState.get().activePulses(now), now);
        for (AbstractClientPlayerEntity body : BODIES) {
            REVEAL.addBody(MathHelper.lerp(tickDelta, body.lastRenderX, body.getX()),
                    MathHelper.lerp(tickDelta, body.lastRenderY, body.getY()) + body.getHeight() * 0.5,
                    MathHelper.lerp(tickDelta, body.lastRenderZ, body.getZ()));
        }
    }

    /**
     * {@code WorldRenderEvents.BEFORE_ENTITIES}; render thread. For a frame {@link #beginFrame} prepared, copies main's
     * depth, which holds the solid and cutout terrain and no entity yet, into {@code blind_map} and draws the block
     * entities (Wathe doors, plates, beds) within the render distance and the view into it, position only. The echo
     * pass draws the always-on map lines from this depth, so a corpse only partly inside a sound sphere adds nothing
     * outside it and the terrain behind any entity stays continuous. Translucent terrain (glass, Wathe hull and privacy
     * panels) comes later in the frame, so it is drawn in here once more ({@link TranslucentTerrainDepthPass}): a train
     * window is a wall in the map, as it is in the echo, and the scenery outside never shows through it.
     * Restores the framebuffer binding it found. A secondary world pass is ignored.
     * {@code WorldRenderEvents.BEFORE_ENTITIES}；渲染线程。对 {@link #beginFrame} 准备好的帧，把此时只含实心与镂空地形、尚无
     * 实体的主深度拷贝到 {@code blind_map}，并把渲染距离与视野内的方块实体（Wathe 门、盘子、床）以纯位置方式画进去。回声
     * pass 由该深度画出始终显示的地图线条，因此只有一部分在声波球内的尸体在球外不会留下任何线条，任何实体背后的地形也保持连续。
     * 半透明地形（玻璃、Wathe 船体与隐私玻璃板）在本帧稍后才绘制，因此在这里再画一次（{@link TranslucentTerrainDepthPass}）：
     * 车窗在地图里与在回声里一样是墙，窗外的远景不会透过它显示。
     * 恢复进入时的帧缓冲绑定。忽略第二次世界渲染。
     */
    public static void captureMap(WorldRenderContext context) {
        if (SecondaryWorldPass.isActive() || !bodiesSelected) {
            return;
        }
        MinecraftClient client = MinecraftClient.getInstance();
        PostEffectProcessor active = ensureProcessor(client);
        Framebuffer map = active == null ? null : active.getSecondaryTarget(MAP_TARGET);
        if (map == null) {
            return;
        }
        double reach = client.options.getClampedViewDistance() * 16.0;
        int bound = GlStateManager.getBoundFramebuffer();
        try {
            map.copyDepthFrom(client.getFramebuffer());
            BlockEntityDepthPass.render(client, map, context.projectionMatrix(), context.positionMatrix(),
                    context.camera().getPos(), context.tickCounter().getTickDelta(false), reach,
                    (dx, dy, dz) -> dx * dx + dy * dy + dz * dz <= reach * reach, context.frustum(),
                    "The Blind's map depth");
            // Train windows are translucent terrain: without it the map shows the whole passing scenery through them.
            // 车窗属于半透明地形：不加它，地图会透过车窗显示窗外经过的整片远景。
            TranslucentTerrainDepthPass.render(client, map, context.positionMatrix(), context.projectionMatrix(),
                    context.camera().getPos(), "The Blind's map depth");
            mapCaptured = true;
        } catch (RuntimeException exception) {
            fail(exception);
        } finally {
            // copyDepthFrom leaves FBO 0 bound and the block entity draw binds the private target.
            // copyDepthFrom 结束时绑定的是 FBO 0，方块实体绘制会绑定私有目标。
            GlStateManager._glBindFramebuffer(GlConst.GL_FRAMEBUFFER, bound);
        }
    }

    /**
     * {@code WorldRenderEvents.BEFORE_DEBUG_RENDER}; render thread. A secondary world pass is ignored.
     * 渲染线程。忽略第二次世界渲染。
     */
    public static void captureWorld(WorldRenderContext context) {
        if (SecondaryWorldPass.isActive()) {
            return;
        }
        boolean selected = bodiesSelected;
        bodiesSelected = false;
        captured = false;
        depthPending = false;
        MinecraftClient client = MinecraftClient.getInstance();
        if (!BlindView.isActive(client) || !seesOwnView(client) || IrisShaderPacks.inUseOrUnknown()) {
            BlindSilhouettePass.discardFrame();
            return;
        }
        PostEffectProcessor active = ensureProcessor(client);
        if (active == null) {
            BlindSilhouettePass.discardFrame();
            return;
        }
        Framebuffer main = client.getFramebuffer();
        Framebuffer depth = active.getSecondaryTarget(DEPTH_TARGET);
        Framebuffer silhouette = active.getSecondaryTarget(SILHOUETTE_TARGET);
        if (depth == null || silhouette == null) {
            BlindSilhouettePass.discardFrame();
            fail(new IllegalStateException("blind_echo.json lacks its capture targets"));
            return;
        }
        try {
            PROJECTION.set(context.projectionMatrix());
            VIEW_ROTATION.set(context.positionMatrix());
            Vec3d camera = context.camera().getPos();
            cameraX = camera.x;
            cameraY = camera.y;
            cameraZ = camera.z;
            float tickDelta = context.tickCounter().getTickDelta(true);
            if (!selected) {
                selectBodies(client, camera, Util.getMeasuringTimeNano());
            }
            measureBodies(client, tickDelta);
            BlindSilhouettePass.render(client, silhouette, main, BODIES, PROJECTION, VIEW_ROTATION, camera, tickDelta);
            // The frame counts as captured only once captureDepth copies the world depth later in this frame.
            // 只有本帧稍后 captureDepth 拷贝了世界深度，本帧才算捕获成功。
            depthPending = true;
        } catch (RuntimeException exception) {
            BlindSilhouettePass.discardFrame();
            main.beginWrite(false);
            fail(exception);
        }
    }

    /**
     * Head of {@code ParticleManager#renderParticles}, which {@code WorldRenderer#render} calls once per frame in each
     * graphics branch after translucent terrain and the full entity flush, and again at {@code WorldRenderEvents.LAST}
     * as a fallback for a frame whose particle draw never ran; render thread. Copies the world depth into
     * {@code blind_depth} once for a frame {@link #captureWorld} prepared and restores the framebuffer binding the caller
     * expects. A frame where neither runs stays uncaptured, so it is painted black (fail closed).
     * {@code ParticleManager#renderParticles} 的开头；{@code WorldRenderer#render} 每帧在各画质分支中于半透明地形与实体
     * 全部刷新之后调用一次，并在 {@code WorldRenderEvents.LAST} 为粒子绘制未运行的帧再兜底调用；渲染线程。为
     * {@link #captureWorld} 准备好的帧把世界深度拷贝到 {@code blind_depth} 一次，并恢复调用方所需的帧缓冲绑定。两处都未运行
     * 的帧保持未捕获，因此画成全黑（失败即全黑）。
     */
    public static void captureDepth() {
        if (!depthPending) {
            return;
        }
        depthPending = false;
        PostEffectProcessor active = processor;
        Framebuffer depth = active == null ? null : active.getSecondaryTarget(DEPTH_TARGET);
        MinecraftClient client = MinecraftClient.getInstance();
        if (depth == null || client.worldRenderer == null) {
            return;
        }
        // Fabulous! draws translucent terrain into its own target, whose depth began as a copy of main's.
        // Fabulous! 把半透明地形画进自己的目标，其深度起初就是主深度的拷贝。
        Framebuffer translucent = client.worldRenderer.getTranslucentFramebuffer();
        Framebuffer source = translucent != null ? translucent : client.getFramebuffer();
        int bound = GlStateManager.getBoundFramebuffer();
        try {
            depth.copyDepthFrom(source);
            if (!mapCaptured) {
                // No map capture this frame (a mod skipped BEFORE_ENTITIES): the map lines fall back to the full depth,
                // where only revealed entities are drawn (BlindEchoReveal). / 本帧没有地图捕获（有模组跳过了
                // BEFORE_ENTITIES）：地图线条退回到完整深度，其中只画出被显出的实体（BlindEchoReveal）。
                Framebuffer map = active.getSecondaryTarget(MAP_TARGET);
                if (map != null) {
                    map.copyDepthFrom(source);
                }
            }
            captured = true;
        } catch (RuntimeException exception) {
            fail(exception);
        } finally {
            // copyDepthFrom leaves FBO 0 bound; particles draw into whichever target was bound (main or Fabulous'
            // particles target). / copyDepthFrom 结束时绑定的是 FBO 0；粒子要画进原先绑定的目标（主目标或 Fabulous 粒子目标）。
            GlStateManager._glBindFramebuffer(GlConst.GL_FRAMEBUFFER, bound);
        }
    }

    /**
     * Called right after {@code GameRenderer#render} binds the main framebuffer for the GUI; render thread.
     * 在 {@code GameRenderer#render} 为 GUI 绑定主帧缓冲之后立即调用；渲染线程。
     */
    public static void renderFrame(MinecraftClient client) {
        boolean wasCaptured = captured;
        captured = false;
        depthPending = false;
        boolean active = BlindView.isActive(client);
        boolean ownView = seesOwnView(client);
        boolean shaderPack = active && IrisShaderPacks.inUseOrUnknown();
        missedCaptures = active && ownView && !shaderPack && !failed && !wasCaptured
                ? Math.min(missedCaptures + 1, BlindEchoMode.HINT_AFTER_MISSED_CAPTURES)
                : 0;
        hint = BlindEchoMode.hint(active, shaderPack, failed, missedCaptures);
        switch (BlindEchoMode.resolve(active, ownView, shaderPack, failed, wasCaptured)) {
            case OFF -> release();
            case BLACK -> {
                if (shaderPack) {
                    // Iris owns the frame; drop our GL targets until the pack is turned off.
                    // Iris 接管了画面；在关闭光影包之前释放我们的 GL 目标。
                    release();
                }
                fillBlack(client);
            }
            case ECHO -> {
                if (!runPasses(client)) {
                    fillBlack(client);
                } else {
                    // See-through outlines of other features (BlindSeeThroughOutlines) over the echo frame only, never the black fallback.
                    // 其他功能的透视描边（BlindSeeThroughOutlines）只画在回声画面上，从不画在黑屏兜底上。
                    BlindSeeThroughOutlines.render(PROJECTION, VIEW_ROTATION, cameraX, cameraY, cameraZ);
                }
            }
        }
    }

    /** The HUD hint for this frame's black view. / 本帧黑屏对应的 HUD 提示。 */
    public static BlindEchoMode.Hint currentHint() {
        return hint;
    }

    /**
     * Releases GL objects on disconnect or resource reload and allows a fresh load; deferred to the render thread when
     * called elsewhere (connection events can fire on the network thread).
     * 断线或资源重载时释放 GL 对象并允许重新加载；在其他线程调用时推迟到渲染线程（连接事件可能在网络线程触发）。
     */
    public static void reset() {
        if (!RenderSystem.isOnRenderThread()) {
            RenderSystem.recordRenderCall(BlindEchoView::reset);
            return;
        }
        release();
        BlindSilhouettePass.close();
        BlockEntityDepthPass.close();
        failed = false;
        failures = 0;
        retryAtNanos = 0L;
        captured = false;
        depthPending = false;
        hint = BlindEchoMode.Hint.NONE;
        missedCaptures = 0;
    }

    /** Closes the processor (no-op when none is open). / 关闭处理器（未打开时无操作）。 */
    public static void release() {
        if (processor != null) {
            processor.close();
            processor = null;
        }
        processorTarget = null;
        processorWidth = -1;
        processorHeight = -1;
        BlindSilhouettePass.discardFrame();
        bodiesSelected = false;
        BODIES.clear();
        BODY_CENTRES.clear();
        REVEAL.clear();
        mapCaptured = false;
    }

    private static boolean runPasses(MinecraftClient client) {
        PostEffectProcessor active = processor;
        if (active == null) {
            return false;
        }
        long now = Util.getMeasuringTimeNano();
        UNIFORMS.packPulses(BlindPerceptionClientState.get().activePulses(now), now, cameraX, cameraY, cameraZ);
        UNIFORMS.packPlayers(BODY_CENTRES, cameraX, cameraY, cameraZ);
        UNIFORMS.setView(PROJECTION, VIEW_ROTATION);
        float echoTime = BlindEchoUniforms.echoTime(now);
        boolean bodies = UNIFORMS.playerCount() > 0;
        boolean blur = UNIFORMS.blurRange() > 0.0f;
        // Same state vanilla sets before its own post pass. / 与原版后处理前设置的状态一致。
        RenderSystem.disableBlend();
        RenderSystem.disableDepthTest();
        RenderSystem.resetTextureMatrix();
        try {
            for (PostEffectPass pass : ((PostEffectProcessorAccessor) active).sparkdlc$getPasses()) {
                String name = pass.getName();
                if (!bodies && !ECHO_PROGRAM.equals(name)) {
                    // No perceived body: the silhouette mask and blur passes have nothing to do.
                    // 没有被感知身体：轮廓遮罩与模糊 pass 无事可做。
                    continue;
                }
                if (!blur && BLUR_PROGRAM.equals(name)) {
                    // Every hidden body is within ~3 blocks: the echo pass reads no halo (BlurRange 0).
                    // 所有被遮挡身体都在约 3 格内：回声 pass 不读取光晕（BlurRange 为 0）。
                    continue;
                }
                JsonEffectShaderProgram program = pass.getProgram();
                program.getUniformByNameOrDummy("InvViewProj").set(UNIFORMS.inverseViewProjection());
                program.getUniformByNameOrDummy("PulseCount").set((float) UNIFORMS.pulseCount());
                program.getUniformByNameOrDummy("PulseData").set(UNIFORMS.pulseData());
                program.getUniformByNameOrDummy("PlayerCount").set((float) UNIFORMS.playerCount());
                program.getUniformByNameOrDummy("PlayerData").set(UNIFORMS.playerData());
                program.getUniformByNameOrDummy("PlayerHidden").set(UNIFORMS.playerHidden());
                program.getUniformByNameOrDummy("BlurRange").set(UNIFORMS.blurRange());
                program.getUniformByNameOrDummy("EchoTime").set(echoTime);
                pass.render(0.0F);
            }
        } catch (RuntimeException exception) {
            fail(exception);
            return false;
        } finally {
            client.getFramebuffer().beginWrite(true);
        }
        return true;
    }

    /**
     * The Blind looks through its own living eyes ({@link BlindEchoMode#seesOwnView}); otherwise the active view is
     * black. 盲人通过自己存活的视角观看（{@link BlindEchoMode#seesOwnView}）；否则激活的视图为全黑。
     */
    private static boolean seesOwnView(MinecraftClient client) {
        ClientPlayerEntity player = client.player;
        return player != null && BlindEchoMode.seesOwnView(client.getCameraEntity() == player, player.isSpectator(),
                NoellesTaotieSeekerBridge.isSwallowed(player));
    }

    private static void fillBlack(MinecraftClient client) {
        client.getFramebuffer().beginWrite(true);
        RenderSystem.clearColor(0.0F, 0.0F, 0.0F, 1.0F);
        RenderSystem.clear(GlConst.GL_COLOR_BUFFER_BIT, MinecraftClient.IS_SYSTEM_MAC);
    }

    /** This frame's perceived bodies, nearest first, at most 16. / 本帧被感知的身体，由近到远，至多 16 个。 */
    private static void selectBodies(MinecraftClient client, Vec3d camera, long now) {
        BODIES.clear();
        ClientWorld world = client.world;
        if (world == null) {
            return;
        }
        BlindPerceptionClientState state = BlindPerceptionClientState.get();
        for (AbstractClientPlayerEntity other : world.getPlayers()) {
            if (drawsBody(other != client.player, other.isSpectator(), other.isRemoved(),
                    WraithClientState.isActive(other) || PhantomInvisibilityRules.suppressesHighlight(other),
                    state.isPerceived(other.getId(), now))) {
                BODIES.add(other);
            }
        }
        BlindEchoUniforms.keepNearest(BODIES, body -> body.squaredDistanceTo(camera), BlindEchoUniforms.MAX_PLAYERS);
    }

    /** Centres and lines of sight of {@link #BODIES}. / {@link #BODIES} 的中心与视线。 */
    private static void measureBodies(MinecraftClient client, float tickDelta) {
        BODY_CENTRES.clear();
        ClientWorld world = client.world;
        if (world == null) {
            BODIES.clear();
            return;
        }
        Vec3d camera = new Vec3d(cameraX, cameraY, cameraZ);
        for (AbstractClientPlayerEntity body : BODIES) {
            double x = MathHelper.lerp(tickDelta, body.lastRenderX, body.getX());
            double y = MathHelper.lerp(tickDelta, body.lastRenderY, body.getY());
            double z = MathHelper.lerp(tickDelta, body.lastRenderZ, body.getZ());
            double height = body.getHeight();
            // Lines of sight once per body, not per pixel: the centre drives the ripple; a blocked centre, feet or
            // head makes the body count for the blur reach.
            // 每个身体只算一次视线（而非逐像素）：中心决定涟漪；中心、脚或头任一被挡住即计入模糊覆盖距离。
            Vec3d centre = new Vec3d(x, y + height * 0.5, z);
            double centreDistance = camera.distanceTo(centre);
            double centreHit = blockHitDistance(world, camera, centre);
            boolean partlyHidden = BlindEchoUniforms.occludes(centreDistance, centreHit)
                    || occluded(world, camera, new Vec3d(x, y + height * FEET, z))
                    || occluded(world, camera, new Vec3d(x, y + height * HEAD, z));
            BODY_CENTRES.add(new BlindEchoUniforms.Body(centre.x, centre.y, centre.z, 1.0f,
                    BlindEchoUniforms.hiddenWeight(centreDistance, centreHit), partlyHidden));
        }
    }

    /**
     * Pure rule: a perceived, present other player that is not a spectator (dead, swallowed, Last Stand pending) and
     * not unperceivable gets a silhouette and a ripple. Unperceivable: an active Wraith (D4), or an invisible Phantom
     * outside the Final Moment (no highlight of any kind, 2026-12-04).
     * 纯规则：被感知、仍存在、非旁观者（死亡、被吞、最后一搏待定）且并非不可感知的其他玩家才有轮廓与涟漪。不可感知：活跃冤魂（D4），
     * 或终局时刻以外隐身的幽灵（不被任何形式高亮，2026-12-04）。
     */
    static boolean drawsBody(boolean otherPlayer, boolean spectator, boolean removed, boolean unperceivable,
                             boolean perceived) {
        return otherPlayer && !spectator && !removed && !unperceivable && perceived;
    }

    private static boolean occluded(ClientWorld world, Vec3d camera, Vec3d point) {
        return BlindEchoUniforms.occludes(camera.distanceTo(point), blockHitDistance(world, camera, point));
    }

    /**
     * Distance to the first block on the line of sight, or infinity. Camera shapes, like vanilla's VISUAL raycast,
     * except that a block on the translucent terrain layer with an empty camera shape (Wathe hull and privacy glass,
     * stained glass) uses its collision shape: it is a wall in the copied depth, so a body behind it still ripples and
     * blurs. Cutout glass keeps its empty camera shape, because its clear texels stay holes in that depth.
     * 视线上第一个方块的距离，无则为无穷大。与原版 VISUAL 射线一样使用镜头形状，但处于半透明地形层且镜头形状为空的方块
     * （Wathe 船体与隐私玻璃、染色玻璃）改用碰撞形状：它在拷贝的深度里是墙，其后的身体仍有涟漪与模糊。镂空玻璃保留空的
     * 镜头形状，因为它的透明像素在该深度里仍是洞。
     */
    private static double blockHitDistance(ClientWorld world, Vec3d from, Vec3d to) {
        BlockHitResult hit = BlockView.raycast(from, to, world, (view, pos) -> {
            BlockState state = view.getBlockState(pos);
            VoxelShape shape = state.getCameraCollisionShape(view, pos, ShapeContext.absent());
            if (shape.isEmpty() && RenderLayers.getBlockLayer(state) == RenderLayer.getTranslucent()) {
                shape = state.getCollisionShape(view, pos, ShapeContext.absent());
            }
            return view.raycastBlock(from, to, pos, shape, state);
        }, view -> null);
        return hit == null || hit.getType() == HitResult.Type.MISS
                ? Double.POSITIVE_INFINITY : from.distanceTo(hit.getPos());
    }

    @Nullable
    private static PostEffectProcessor ensureProcessor(MinecraftClient client) {
        Framebuffer framebuffer = client.getFramebuffer();
        if (framebuffer.textureWidth <= 0 || framebuffer.textureHeight <= 0) {
            return null;
        }
        if (failed) {
            if (Util.getMeasuringTimeNano() - retryAtNanos < 0L) {
                return null;
            }
            // Backoff elapsed: rebuild from scratch; failing again stays black and waits longer (C13).
            // 退避结束：从头重建；再次失败仍保持全黑并等待更久（C13）。
            failed = false;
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
                // First use or window resize: (re)build the private targets in place; a failure here stays black too.
                // 首次使用或窗口尺寸变化：原地（重新）构建私有目标；此处失败同样保持全黑。
                processor.setupDimensions(framebuffer.textureWidth, framebuffer.textureHeight);
                processorWidth = framebuffer.textureWidth;
                processorHeight = framebuffer.textureHeight;
            }
            return processor;
        } catch (IOException | RuntimeException exception) {
            // Includes JsonSyntaxException, GL compile errors and resize failures: stay black (C13) until the retry.
            // 包括 JsonSyntaxException、GL 编译错误与尺寸重建失败：重试前保持全黑（C13）。
            fail(exception);
            return null;
        }
    }

    private static void fail(Exception exception) {
        failures++;
        int retrySeconds = BlindEchoMode.retryDelaySeconds(failures);
        if (failures == 1) {
            // The stack and the driver are what a report of a black Blind view without shader packs needs.
            // 没有光影包却黑屏的问题报告需要堆栈与显卡驱动信息。
            SparkDLC.LOGGER.warn("The Blind's echo view failed on {} / {} / OpenGL {}; the screen stays black, "
                            + "retrying in {} s", GlDebugInfo.getRenderer(), GlDebugInfo.getVendor(),
                    GlDebugInfo.getVersion(), retrySeconds, exception);
        } else {
            SparkDLC.LOGGER.warn("The Blind's echo view failed again (#{}): {}; retrying in {} s", failures,
                    exception.toString(), retrySeconds);
        }
        release();
        failed = true;
        retryAtNanos = Util.getMeasuringTimeNano() + retrySeconds * 1_000_000_000L;
    }
}
