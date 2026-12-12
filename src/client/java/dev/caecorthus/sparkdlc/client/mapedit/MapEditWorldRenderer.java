package dev.caecorthus.sparkdlc.client.mapedit;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.caecorthus.sparkdlc.mapedit.MapEditSelection;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.BuiltBuffer;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.registry.RegistryKey;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

/**
 * Local-only glow annotations: batched solid edges, cached geometry and nearby labels, plus the spawn-point
 * mannequins {@code MapEditGhostOutlines} silhouettes through the project's outline pass. The mannequins are
 * cached entities, not per-frame allocations; everything else keeps zero entities and zero world writes.
 * 纯本地发光标注：批量细棱柱边线、按修订缓存的几何与近距标签，外加 {@code MapEditGhostOutlines}
 * 经项目描边通道绘制的落点人偶剪影。人偶是缓存实体；预览其余部分保持零实体、零世界写入。
 */
public final class MapEditWorldRenderer {
    static final int SELECTED = 0xFFD0AF;
    private static final int CAPTURE = 0xD97757;
    private static MapEditPreviewSnapshot snapshot = MapEditPreviewSnapshot.EMPTY;
    private static long cachedRevision = -1;
    private static @Nullable RegistryKey<World> cachedWorld;
    private static String cachedLanguage = "";
    private static int cachedScope = -1;
    private static long builds;
    private static final org.joml.Matrix4f pointProjection = new org.joml.Matrix4f();
    private static Vec3d projectionCamera = Vec3d.ZERO;
    private static boolean projectionValid;
    private static java.util.List<Label> lastLabels = java.util.List.of();

    public record Label(String text, MapEditLabelLayout.Rect rectangle, MapEditPickTarget target) { }

    /** Latest actual GUI label rectangles, also used by the isolated visual audit. / 最近实际GUI标签矩形，供隔离视觉审计核对。 */
    public static java.util.List<Label> renderedLabels() { return lastLabels; }

    private MapEditWorldRenderer() { }

    public static void register() { WorldRenderEvents.LAST.register(MapEditWorldRenderer::render); }
    public static long snapshotBuilds() { return builds; }
    public static int cachedPointCount() { return snapshot.points().size(); }

    public static void clearCache() {
        projectionValid = false;
        lastLabels = java.util.List.of();
        snapshot = MapEditPreviewSnapshot.EMPTY;
        cachedWorld = null;
        cachedRevision = -1;
        cachedScope = -1;
        cachedLanguage = "";
        MapEditGhostOutlines.clearGhosts();
    }

    /** The snapshot the ghost pass renders from; rebuilt on demand, shared with the fills and lines of the same frame. / 人偶通道读取的快照。 */
    static MapEditPreviewSnapshot snapshot() {
        return snapshot;
    }

    /** Rebuilds the snapshot when geometry, world, language or scope changed; both the world pass and the outline pass call this. / 几何、世界、语言或范围变化时重建快照。 */
    static void syncSnapshot(MinecraftClient client) {
        var key = client.world.getRegistryKey();
        int scope = MapEditClientState.inSessionWorld(key) ? 1 : key == World.OVERWORLD ? 2 : 0;
        String language = client.getLanguageManager().getLanguage();
        long revision = MapEditClientState.geometryVersion();
        if (key.equals(cachedWorld) && scope == cachedScope && revision == cachedRevision && language.equals(cachedLanguage)) return;
        snapshot = scope == 1 && MapEditClientState.working() != null
                ? MapEditPreviewSnapshot.map(MapEditClientState.working())
                : scope == 2 && MapEditClientState.lobby() != null
                ? MapEditPreviewSnapshot.lobby(MapEditClientState.lobby()) : MapEditPreviewSnapshot.EMPTY;
        cachedWorld = key;
        cachedScope = scope;
        cachedRevision = revision;
        cachedLanguage = language;
        builds++;
    }

    private static void render(WorldRenderContext context) {
        MinecraftClient client = MinecraftClient.getInstance();
        // The repair highlight renders even when the point preview is off: locating a placeholder is
        // meaningless without its frame, and the highlight dies with the session it belongs to. /
        // 修复高亮在点位预览关闭时仍渲染：没有框线的定位毫无意义；高亮随所属会话消亡。
        boolean focus = MapEditRepairClient.focus() != null;
        if (client.player == null || client.world == null || (!MapEditClientState.visualizing() && !focus)) {
            if (cachedWorld != null) clearCache();
            return;
        }
        syncSnapshot(client);
        pointProjection.set(context.projectionMatrix()).mul(context.positionMatrix());
        projectionCamera = context.camera().getPos();
        projectionValid = true;
        Vec3d camera = context.camera().getPos();
        MatrixStack matrices = context.matrixStack();
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        try {
            RenderSystem.setShader(GameRenderer::getPositionColorProgram);
            // Region previews are edge-only: no translucent faces or full-screen color wash.
            drawSolidPass(matrices, camera);
        } finally {
            RenderSystem.enableCull();
            RenderSystem.disableBlend();
            RenderSystem.depthMask(true);
            RenderSystem.enableDepthTest();
        }
    }

    /** Selects only visible preview points using the actual world-pass projection and GUI scale. */
    static @Nullable MapEditPickTarget pointAt(double mouseX, double mouseY) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (!projectionValid || client.world == null || !client.world.getRegistryKey().equals(cachedWorld)) return null;
        double labelZoom = MapEditDrawContext.guiZoom();
        for (Label label : lastLabels) {
            var rect = label.rectangle();
            if (mouseX * labelZoom >= rect.x() && mouseX * labelZoom < rect.x() + rect.width()
                    && mouseY * labelZoom >= rect.y() && mouseY * labelZoom < rect.y() + rect.height())
                return label.target();
        }
        double nearest = 100 / (labelZoom * labelZoom);
        MapEditPickTarget hit = null;
        int width = client.getWindow().getScaledWidth(), height = client.getWindow().getScaledHeight();
        for (var point : snapshot.points()) {
            if (!visible(point.target())) continue;
            for (double lift : new double[]{0.15, 1.0, 2.2}) {
                var clip = new org.joml.Vector4f((float) (point.pos().x - projectionCamera.x),
                        (float) (point.pos().y + lift - projectionCamera.y), (float) (point.pos().z - projectionCamera.z), 1);
                pointProjection.transform(clip);
                if (clip.w <= 0.05f) continue;
                double x = (clip.x / clip.w * 0.5 + 0.5) * width;
                double y = (0.5 - clip.y / clip.w * 0.5) * height;
                double distance = (mouseX - x) * (mouseX - x) + (mouseY - y) * (mouseY - y);
                if (distance < nearest) { nearest = distance; hit = point.target(); }
            }
        }
        return hit;
    }

    static boolean focused(MapEditPickTarget target) {
        var focus = MapEditClientState.previewFocus();
        if (focus instanceof MapEditPickTarget.RoomSpawn selected && target instanceof MapEditPickTarget.RoomSpawn point)
            return selected.roomIndex() == point.roomIndex() && (selected.spawnIndex() < 0 || selected.spawnIndex() == point.spawnIndex());
        return target.equals(focus);
    }

    static boolean visible(MapEditPickTarget target) {
        return MapEditClientState.previewEnabled() || (MapEditPicking.armed() && focused(target));
    }



    /**
     * The solid highlight pass: every region frame as twelve thin edge prisms plus eight corner cubes, position
     * points as ground arrows facing their yaw, and the capture corners as small cubes — all ordinary quads in one
     * POSITION_COLOR batch. GL lines are gone entirely: their width is driver-dependent (the old two-pass lineWidth
     * wireframe is exactly the unstable highlight this replaces), while a prism with real volume rasterises the
     * same way on every driver and at every angle. Colours are packed ARGB ints; the old (r, g, b 0-255, alpha
     * 0-1) mix picked the float overload and wrote the alpha into the red channel.
     * 实心高亮通道：每个区域框为十二条细棱柱加八个角立方，位置点为按 yaw 朝向的贴地箭头，捕获角点为小型立方——全部
     * 是同一 POSITION_COLOR 批次里的普通四边形。GL 线彻底移除：其宽度依赖驱动（旧的双通道 lineWidth 线框正是这次替换
     * 掉的不稳定高亮），而有真实体积的棱柱在每个驱动、每个角度都以同样方式光栅化。颜色为打包的 ARGB int；旧的
     * (r,g,b 0-255, alpha 0-1) 混用会选到 float 重载，把 alpha 写进红通道。
     */
    private static void drawSolidPass(MatrixStack matrices, Vec3d camera) {
        BufferBuilder buffer = Tessellator.getInstance().begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_COLOR);
        var matrix = matrices.peek().getPositionMatrix();
        for (var region : snapshot.regions()) {
            if (!visible(region.target())) continue;
            int color = focused(region.target()) ? SELECTED : region.color();
            frame(buffer, matrix, region.box(), camera, color, focused(region.target()) ? 220 : 170);
        }
        for (var point : snapshot.points()) {
            if (!visible(point.target())) continue;
            int color = focused(point.target()) ? SELECTED : point.color();
            arrow(buffer, matrix, point, camera, color, focused(point.target()) ? 230 : 185);
        }
        MapEditSelection selection = MapEditClientState.selection();
        Box area = selection.toBox();
        if (area == null && selection.pos1() != null && MapEditPicking.armed()) {
            var hover = MapEditPicking.lookPos(MinecraftClient.getInstance());
            if (hover != null) area = selection.withPos2(hover).toBox();
        }
        if (area != null) frame(buffer, matrix, area, camera, CAPTURE, 210);
        if (selection.pos1() != null) corner(buffer, matrix, Vec3d.ofCenter(selection.pos1()), camera, CAPTURE, 235);
        if (selection.pos2() != null) corner(buffer, matrix, Vec3d.ofCenter(selection.pos2()), camera, CAPTURE, 235);
        // The located placeholder rides the same solid-edge pass as one last box: no selection state,
        // no picking input, just the exact block the server's LOCATE answer named, for its thirty
        // seconds. / 被定位的占位方块作为最后一个盒子共用同一实心描边通道：不碰选区状态、不碰取点输入，
        // 只画服务端 LOCATE 答复点名的那一格，持续三十秒。
        net.minecraft.util.math.BlockPos located = MapEditRepairClient.focus();
        if (located != null) {
            frame(buffer, matrix, new Box(located), camera, 0xE055C8, 240);
            corner(buffer, matrix, Vec3d.ofCenter(located), camera, 0xE055C8, 250);
        }
        BuiltBuffer built = buffer.endNullable();
        if (built != null) BufferRenderer.drawWithGlobalProgram(built);
    }

    /** The camera-relative solid frame of one box: twelve edge prisms and eight corner cubes. / 一个盒子的相机相对实心框。 */
    private static void frame(BufferBuilder buffer, org.joml.Matrix4f matrix, Box source, Vec3d camera, int color, int alpha) {
        Box box = source.offset(-camera.x, -camera.y, -camera.z).expand(0.006);
        emitSolid(buffer, matrix, color, alpha, sink ->
                MapEditEdgeGeometry.boxFrame(box, MapEditEdgeGeometry.EDGE_HALF, MapEditEdgeGeometry.CORNER_HALF, sink));
    }

    /** The facing arrow of one position point, translated into camera space. / 一个位置点的朝向箭头，平移到相机空间。 */
    private static void arrow(BufferBuilder buffer, org.joml.Matrix4f matrix, MapEditPreviewSnapshot.Point point,
                              Vec3d camera, int color, int alpha) {
        Vec3d pos = point.pos().subtract(camera);
        emitSolid(buffer, matrix, color, alpha, sink ->
                MapEditEdgeGeometry.facingArrow(pos, point.yaw(), MapEditEdgeGeometry.EDGE_HALF, sink));
    }

    /** A single capture corner cube at a block centre. / 方块中心处的单个捕获角立方。 */
    private static void corner(BufferBuilder buffer, org.joml.Matrix4f matrix, Vec3d pos, Vec3d camera, int color, int alpha) {
        Vec3d c = pos.subtract(camera);
        emitSolid(buffer, matrix, color, alpha, sink ->
                MapEditEdgeGeometry.cornerCube(c.x, c.y, c.z, MapEditEdgeGeometry.CORNER_HALF * 1.6, sink));
    }

    /** Emits solid quads from {@code geometry} into {@code buffer} in one packed colour. / 以一种打包颜色把几何写入缓冲。 */
    private static void emitSolid(BufferBuilder buffer, org.joml.Matrix4f matrix, int color, int alpha,
                                  java.util.function.Consumer<MapEditEdgeGeometry.QuadSink> geometry) {
        int argb = (alpha << 24) | (color & 0xFFFFFF);
        geometry.accept((x0, y0, z0, x1, y1, z1, x2, y2, z2, x3, y3, z3) -> {
            buffer.vertex(matrix, (float) x0, (float) y0, (float) z0).color(argb);
            buffer.vertex(matrix, (float) x1, (float) y1, (float) z1).color(argb);
            buffer.vertex(matrix, (float) x2, (float) y2, (float) z2).color(argb);
            buffer.vertex(matrix, (float) x3, (float) y3, (float) z3).color(argb);
        });
    }

    /** Screen-space labels: camera projection supplies only the anchor, never a font scale or rotation.
     * / 屏幕标签：相机投影只提供锚点，文字不继承世界缩放或旋转。 */
    public static void renderLabels(DrawContext context) {
        MinecraftClient client = MinecraftClient.getInstance();
        lastLabels = java.util.List.of();
        if (client.player == null || client.world == null || !MapEditClientState.visualizing()
                || !projectionValid || !client.world.getRegistryKey().equals(cachedWorld)) return;
        double zoom = MapEditDrawContext.guiZoom();
        int width = (int) Math.ceil(context.getScaledWindowWidth() * zoom);
        int height = (int) Math.ceil(context.getScaledWindowHeight() * zoom);
        if (zoom != 1) context = new MapEditDrawContext(context, zoom);
        var candidates = new java.util.ArrayList<MapEditPreviewSnapshot.Point>();
        for (var point : snapshot.points()) {
            double range = focused(point.target()) ? MapEditGhostRules.FOCUSED_RANGE : MapEditGhostRules.RANGE;
            if (visible(point.target()) && client.player.squaredDistanceTo(point.pos()) <= range * range) candidates.add(point);
        }
        candidates.sort(java.util.Comparator.<MapEditPreviewSnapshot.Point>comparingInt(point -> focused(point.target()) ? 0 : 1)
                .thenComparingDouble(point -> client.player.squaredDistanceTo(point.pos())));
        var labels = new java.util.ArrayList<Label>();
        for (var point : candidates) {
            var anchor = MapEditLabelLayout.project(pointProjection, point.pos().x - projectionCamera.x,
                    point.pos().y + 2.2 - projectionCamera.y, point.pos().z - projectionCamera.z, width, height);
            if (anchor == null) continue;
            String text = point.label().getString();
            int budget = Math.min(180, Math.max(20, width - 16));
            if (client.textRenderer.getWidth(text) > budget)
                text = client.textRenderer.trimToWidth(text, budget - client.textRenderer.getWidth("…")) + "…";
            var rect = MapEditLabelLayout.place(anchor, client.textRenderer.getWidth(text), client.textRenderer.fontHeight, width, height);
            if (labels.stream().anyMatch(label -> label.rectangle().overlaps(rect))) continue;
            context.fill(rect.x(), rect.y(), rect.x() + rect.width(), rect.y() + rect.height(), 0xFF161616);
            if (focused(point.target())) context.fill(rect.x(), rect.y() + rect.height() - 1,
                    rect.x() + rect.width(), rect.y() + rect.height(), 0xFFC5A244);
            context.drawText(client.textRenderer, text, rect.x() + 4, rect.y() + 3, 0xFFECEAE4, false);
            labels.add(new Label(text, rect, point.target()));
            if (labels.size() == 12) break;
        }
        lastLabels = java.util.List.copyOf(labels);
    }
}
