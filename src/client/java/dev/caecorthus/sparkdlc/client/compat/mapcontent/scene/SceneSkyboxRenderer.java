/*
 * Behavioral port of StarRailExpress's skybox renderer — licensed GPL-3.0 by their authors;
 * original: https://github.com/catmoon-train/StarRailExpress
 */

package dev.caecorthus.sparkdlc.client.compat.mapcontent.scene;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.systems.VertexSorter;
import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.client.compat.iris.IrisShaderPacks;
import net.fabricmc.fabric.api.client.rendering.v1.CoreShaderRegistrationCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.BuiltBuffer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.world.ClientWorld;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;

/**
 * The map skybox renderer, ported bit for bit from the original: the procedural sky is drawn onto
 * the inside of a camera-centered sphere and replaces the vanilla sky entirely (sun, moon and stars
 * all render inside the sphere pass of vanilla, so the sphere drawn here covers them). Whether it
 * runs, and which type it uses, is read fresh every frame from the round-synced ambience state —
 * no settings object is ever cached. Under an Iris shader pack the custom core shader cannot run,
 * so the skybox steps aside exactly like the original did without the pack-compatibility pipeline
 * (which is out of scope here) and the vanilla sky remains.
 * 地图天空盒渲染器，逐位移植自原作：程序化天空绘制在以摄像机为中心的球面内侧，完全取代原版天空
 * （原版太阳、月亮、星星都画在球面之前，因此被球面遮住）。是否启用、用哪种类型，每帧现读局中同步的
 * 氛围状态——绝不缓存设置对象。Iris 光影包下自定义核心着色器无法运行，因此天空盒与原作无兼容管线时
 * 一样让位（兼容管线不在本范围），保留原版天空。
 */
public final class SceneSkyboxRenderer {
    /** Sphere subdivisions: longitudinal (horizontal) and latitudinal (vertical). / 球面细分数：经向（水平）与纬向（垂直）。 */
    private static final int LON_SEGMENTS = 48;
    private static final int LAT_SEGMENTS = 24;

    private static @Nullable ShaderProgram shader;

    private SceneSkyboxRenderer() {
    }

    /**
     * Registers the core shader. A shader that fails to compile fails the resource reload like any
     * vanilla core shader, so the program here is always either loaded or not yet loaded.
     * 注册核心着色器。编译失败会像原版核心着色器一样导致资源重载失败，因此程序要么已加载、要么尚未加载。
     */
    static void register() {
        CoreShaderRegistrationCallback.EVENT.register(context -> context.register(
                SparkDLC.id("scene_skybox"), VertexFormats.POSITION_COLOR, loaded -> shader = loaded));
    }

    /**
     * The shader, unless an Iris shader pack is in use or unanswerable: the pack then owns the sky
     * pipeline, and stepping aside keeps the vanilla sky instead of leaving a half-black one.
     * 着色器；正在使用 Iris 光影包或无法询问时为 null：此时光影包拥有天空管线，让位保留原版天空，
     * 避免出现半黑的天空。
     */
    public static @Nullable ShaderProgram shader() {
        if (IrisShaderPacks.inUseOrUnknownThisFrame()) {
            return null;
        }
        return shader;
    }

    /**
     * Renders the current world's skybox.
     *
     * @param matrices    the current view matrix (passed by the sky hook)
     * @param projection  the current projection matrix
     * @param tickDelta   the client interpolation tick
     * @return true when the skybox took over the sky and the caller must cancel vanilla sky rendering
     */
    public static boolean render(Matrix4f matrices, Matrix4f projection, float tickDelta) {
        SceneSkyboxType type = SceneAmbienceClient.activeSkybox();
        if (type == null) {
            return false;
        }
        ShaderProgram program = shader();
        if (program == null) {
            return false;
        }
        SceneSkyboxType.Style style = type.style();

        MinecraftClient client = MinecraftClient.getInstance();
        ClientWorld world = client.world;
        // The sphere must sit entirely inside the far plane or it gets clipped; keep a 10% margin.
        // 球面必须整个落在远裁剪面之内，否则会被裁掉；留 10% 余量。
        float far = client.gameRenderer.getFarPlaneDistance();
        float radius = Math.max(1.0F, far * 0.9F);

        Matrix4fStack modelView = RenderSystem.getModelViewStack();
        modelView.pushMatrix();
        // Only the rotation part of the view matrix (translation removed), with vertices in
        // camera-relative coordinates: the vertex magnitudes stay in the dozens, float precision is
        // more than enough, no jitter at large world coordinates. / 只取视图矩阵的旋转部分（去掉平移），
        // 顶点改用「相对摄像机」的坐标：顶点数值只有几十，float 精度绰绰有余，不会因世界坐标过大而抖动。
        Matrix4f rotOnly = new Matrix4f(matrices);
        rotOnly.m03(0.0F);
        rotOnly.m13(0.0F);
        rotOnly.m23(0.0F);
        modelView.set(rotOnly);
        RenderSystem.applyModelViewMatrix();
        // Same as vanilla: perspective projection sorted by distance to origin. / 与原版一致：透视投影 + 按到原点距离排序。
        RenderSystem.setProjectionMatrix(projection, VertexSorter.BY_DISTANCE);
        // Same as the vanilla sky: write color only, keep depth testing on, so terrain occludes
        // correctly no matter whether the sky draws before or after it. / 与原版天空一致：只写颜色
        // 不写深度，深度测试保持开启，被地形遮挡的部分都会正确显示地形。
        RenderSystem.depthMask(false);
        RenderSystem.enableDepthTest();
        RenderSystem.disableCull();
        RenderSystem.disableBlend();
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.setShader(() -> program);
        try {
            // Fully procedural: the type's parameters are written into the shader (colors, galaxy
            // band, star density, meteor strength). / 全部程序化：把该类型的参数写进 shader
            // （配色、银河带、星点密度、流星强度等）。
            float time = world == null ? 0.0F : (world.getTime() + tickDelta) * 0.05F;
            applyStyleUniforms(program, style, time);
            // The vertices are sphere points centered on the camera, and the shader takes
            // normalize(Position) as the direction, so the starfield is fixed in world directions
            // and never rotates with the view. / 顶点是「以摄像机为中心的球面点」，shader 取
            // normalize(Position) 当方向，所以星场天然固定在世界方向上，不会跟着视线一起转。
            BufferBuilder buffer = Tessellator.getInstance().begin(VertexFormat.DrawMode.QUADS,
                    VertexFormats.POSITION_COLOR);
            buildSphere(buffer, radius);
            BuiltBuffer built = buffer.endNullable();
            if (built != null) {
                BufferRenderer.drawWithGlobalProgram(built);
            }
        } finally {
            RenderSystem.enableCull();
            RenderSystem.depthMask(true);
            modelView.popMatrix();
            RenderSystem.applyModelViewMatrix();
        }
        return true;
    }

    /**
     * Writes every procedural-sky parameter of a style into the program, the same uniform mapping
     * the original shader expects. / 把样式的全部程序化天空参数写入程序，映射与原作着色器期望的一致。
     */
    static void applyStyleUniforms(ShaderProgram program, SceneSkyboxType.Style style, float time) {
        program.getUniformOrDefault("Time").set(time);
        program.getUniformOrDefault("Intensity").set(1.0F);
        program.getUniformOrDefault("SreVoidA")
                .set((float) style.voidA().x, (float) style.voidA().y, (float) style.voidA().z);
        program.getUniformOrDefault("SreVoidB")
                .set((float) style.voidB().x, (float) style.voidB().y, (float) style.voidB().z);
        program.getUniformOrDefault("SreNebA")
                .set((float) style.nebA().x, (float) style.nebA().y, (float) style.nebA().z);
        program.getUniformOrDefault("SreNebB")
                .set((float) style.nebB().x, (float) style.nebB().y, (float) style.nebB().z);
        program.getUniformOrDefault("SreNebC")
                .set((float) style.nebC().x, (float) style.nebC().y, (float) style.nebC().z);
        program.getUniformOrDefault("SreHaloColor")
                .set((float) style.haloColor().x, (float) style.haloColor().y, (float) style.haloColor().z);
        program.getUniformOrDefault("SreBandDir")
                .set((float) style.bandDir().x, (float) style.bandDir().y, (float) style.bandDir().z);
        // vec4 uniforms go through setForDataType in this mappingset; there is no plain four-float set.
        // vec4 uniform 在这套映射里走 setForDataType；没有直接的 four-float set。
        program.getUniformOrDefault("SreParams0")
                .setForDataType(style.bandWidth(), style.bandStr(), style.nebScale(), style.nebStr());
        program.getUniformOrDefault("SreParams1")
                .setForDataType(style.starScale(), style.starDens(), style.starBright(), style.haloStr());
        program.getUniformOrDefault("SreMeteorStr").set(style.meteorStr());
        // Render mode: 0 deep-space galaxy, 1 cloud glow, 2 black hole, 3 Orient-Express night snow, 4 taiji.
        // 渲染模式：0 = 深空银河，1 = 云隙光，2 = 黑洞，3 = 东方快车夜雪，4 = 太极。
        program.getUniformOrDefault("SreMode").setForDataType(style.mode(), 0.0F, 0.0F, 0.0F);
        if (style.mode() > 2.5F && style.mode() < 3.5F) {
            // Orient-Express night snow reads SreParams2 = (moon angular radius, moon brightness, -, -).
            // 东方快车夜雪读取 SreParams2 = (月亮角半径, 月亮亮度, -, -)。
            program.getUniformOrDefault("SreParams2").setForDataType(style.taiji(), style.meteorStr(), 0.0F, 0.0F);
        } else if (style.mode() > 1.5F) {
            // The black hole and later modes reuse the slot: SreParams2 = (-, -, lensing/pattern strength, photon ring strength).
            // 黑洞及其之后的模式额外参数：SreParams2 = (-, -, 引力透镜/图案强度, 光子环强度)。
            program.getUniformOrDefault("SreParams2").setForDataType(0.0F, 0.0F, style.taiji(), style.meteorStr());
        } else {
            program.getUniformOrDefault("SreParams2").setForDataType(0.0F, 0.0F, 0.0F, 0.0F);
        }
        // The taiji pattern only applies in mode 4, where its value is the scale (0.5–3 works well);
        // "taiji > 0" is no valid switch — black hole and Orient-Express reuse the number for other purposes.
        // 太极图案只在 mode = 4 时启用，其值是缩放（0.5~3 之间比较合适）。不能用「taiji > 0」当开关——
        // 黑洞 / 东方快车模式会复用这个数值做别的用途。
        if (style.mode() > 3.5F) {
            program.getUniformOrDefault("SreTaiji").setForDataType(1.0F, style.taiji(), 0.0F, 0.0F);
        } else {
            program.getUniformOrDefault("SreTaiji").setForDataType(0.0F, 1.6F, 0.0F, 0.0F);
        }
    }

    /**
     * Builds the sphere mesh. Vertices are sphere points centered on the camera (no camera world
     * position): the view matrix already lost its translation, so the magnitudes stay small and
     * float precision suffices. The vertex color carries only the alpha (overall intensity); the
     * shader computes colors per direction in real time.
     * 生成球面网格。顶点是「以摄像机为中心」的球面点（不含摄像机世界坐标）：视图矩阵已经去掉了平移，
     * 只保留旋转，所以顶点数值很小、float 精度足够。顶点色只用到 alpha（整体强度），颜色由 shader
     * 按方向实时计算。
     */
    private static void buildSphere(BufferBuilder buffer, float radius) {
        // Latitude bands run from the north pole to the south pole: i=0 has theta0 at exactly +90°
        // and i=LAT-1 has theta1 at -90°. An earlier (i+0.5)/LAT form missed a 3.75° cap at both
        // poles — looking straight up showed a black hole. / 纬度带从北极一直铺到南极：i=0 的 theta0
        // 正好是 +90°，i=LAT-1 的 theta1 是 -90°。早先用的 (i+0.5)/LAT 让两极各缺了 3.75° 的球冠，
        // 抬头看天顶就是一个黑洞。
        for (int i = 0; i < LAT_SEGMENTS; i++) {
            double theta0 = Math.PI * (0.5 - (double) i / LAT_SEGMENTS);
            double theta1 = Math.PI * (0.5 - (double) (i + 1) / LAT_SEGMENTS);
            float sinT0 = (float) Math.sin(theta0);
            float cosT0 = (float) Math.cos(theta0);
            float sinT1 = (float) Math.sin(theta1);
            float cosT1 = (float) Math.cos(theta1);

            for (int j = 0; j < LON_SEGMENTS; j++) {
                double phi0 = 2.0 * Math.PI * j / LON_SEGMENTS;
                double phi1 = 2.0 * Math.PI * (j + 1) / LON_SEGMENTS;

                float x00 = (float) Math.sin(phi0) * cosT0;
                float z00 = (float) -Math.cos(phi0) * cosT0;
                float x10 = (float) Math.sin(phi1) * cosT0;
                float z10 = (float) -Math.cos(phi1) * cosT0;
                float x11 = (float) Math.sin(phi1) * cosT1;
                float z11 = (float) -Math.cos(phi1) * cosT1;
                float x01 = (float) Math.sin(phi0) * cosT1;
                float z01 = (float) -Math.cos(phi0) * cosT1;

                buffer.vertex(x00 * radius, sinT0 * radius, z00 * radius).color(1.0F, 1.0F, 1.0F, 1.0F);
                buffer.vertex(x10 * radius, sinT0 * radius, z10 * radius).color(1.0F, 1.0F, 1.0F, 1.0F);
                buffer.vertex(x11 * radius, sinT1 * radius, z11 * radius).color(1.0F, 1.0F, 1.0F, 1.0F);
                buffer.vertex(x01 * radius, sinT1 * radius, z01 * radius).color(1.0F, 1.0F, 1.0F, 1.0F);
            }
        }
    }
}
