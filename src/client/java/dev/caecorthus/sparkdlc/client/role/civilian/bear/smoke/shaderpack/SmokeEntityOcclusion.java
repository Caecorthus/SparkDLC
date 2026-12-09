package dev.caecorthus.sparkdlc.client.role.civilian.bear.smoke.shaderpack;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.caecorthus.sparkdlc.client.role.civilian.bear.smoke.SmokeClientState;
import dev.caecorthus.sparkdlc.client.role.civilian.bear.smoke.SmokeCohortSight;
import dev.caecorthus.sparkdlc.client.role.civilian.bear.smoke.SmokeOcclusion;
import dev.caecorthus.sparkdlc.client.role.civilian.bear.smoke.SmokeSpectatorSight;
import dev.caecorthus.sparkdlc.client.role.civilian.bear.smoke.SmokeVolumes;
import dev.doctor4t.wathe.entity.PlayerBodyEntity;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;
import it.unimi.dsi.fastutil.ints.IntSets;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.Camera;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;

import java.util.List;

/**
 * CPU per-entity smoke occlusion, independent of what the GPU drew, so a device that cannot render the BEAR smoke
 * (a phone's GL translation layer, 2026-11-24) gains nothing from it. Two rules:
 * <ul>
 *   <li>Outline veto, with or without a shader pack (defense in depth next to the per-pixel {@code SmokeOutlineMask}):
 *   an entity behind smoke gets no outline at all ({@code SmokeOutlineVetoMixin} answers {@code hasOutline} false),
 *   which covers every producer that asks {@code hasOutline}: Wathe instinct and its faction colours, vanilla
 *   glowing, corpses and the mod's highlights, including anything a pack would draw from that flag. "Behind" is
 *   decided on the client thread once per client tick, from the camera to five points of the entity's box (centre,
 *   head, feet, both sides across the view) with {@link SmokeVolumes#opticalDepth}; a point is hidden at
 *   {@link SmokeOcclusion#HIDDEN_OPTICAL_DEPTH}. While the ray-marched smoke works the per-pixel mask already trims
 *   partly covered bodies, so only an entity with every point hidden is vetoed; while the billboard fallback runs, a
 *   majority (3 of 5) is enough (fail closed). Results are published as immutable id sets through a volatile field
 *   and only read by {@link #hides}, because {@code hasOutline} is also called off-thread (Entity Culling's
 *   CullThread). Without smoke the sets are empty and nothing changes.</li>
 *   <li>Body culling ({@link #hidesBody}, {@code SmokeBodyCullMixin}), only while the billboard fallback runs: a
 *   living entity or corpse with all five points at {@link #BODY_HIDDEN_OPTICAL_DEPTH} or more from the camera of the
 *   world render asking is not drawn at all, so a device whose billboards do not show either still cannot see a
 *   player standing deep in smoke. The billboards are opaque well before that depth, so nothing visibly changes. It
 *   never runs beside the ray march: the CPU depth ignores the march's noise erosion, so thin, eroded smoke could
 *   cull a body that is still visible there.</li>
 * </ul>
 * Neither rule applies while the local player sees spectator information ({@link SmokeSpectatorSight}): the sets
 * stay empty and no body is culled. Neither applies to the local viewer's teammates ({@link SmokeCohortSight},
 * refreshed here each tick before the sets): they are never in a set and never culled. Client-only presentation; never asked for a shot, a stab, a packet or the
 * server's line of sight.
 * 不依赖 GPU 画了什么的 CPU 逐实体烟雾遮挡，因此画不出 BEAR 烟雾的设备（手机的 GL 转译层，2026-11-24）也占不到便宜。两条规则：
 * 1）描边否决，有无光影包皆然（与逐像素 {@code SmokeOutlineMask} 互为纵深防御）：BEAR 烟后面的实体完全没有描边
 * （{@code SmokeOutlineVetoMixin} 让 {@code hasOutline} 返回 false），从而覆盖所有询问 {@code hasOutline} 的来源：Wathe 本能及其阵营
 * 颜色、原版发光、尸体与本模组的高亮，也包括光影包可能依据该标志绘制的内容。“在烟后”在客户端线程每个客户端 tick 判定
 * 一次：用 {@link SmokeVolumes#opticalDepth} 计算相机到实体碰撞箱五个点（中心、头、脚、垂直于视线的两侧）的光学厚度，达到
 * {@link SmokeOcclusion#HIDDEN_OPTICAL_DEPTH} 的点视为被挡住。射线步进烟雾正常时，逐像素遮罩已裁掉部分被挡的身体，
 * 因此只否决五点全被挡的实体；公告板兜底运行时，多数（五点中三点）即可（失败即遮挡）。结果以不可变 id 集合经 volatile 字段
 * 发布，{@link #hides} 只读取，因为 {@code hasOutline} 也会在其他线程被调用（Entity Culling 的 CullThread）。没有烟时集合为空，
 * 一切照旧。2）身体剔除（{@link #hidesBody}，{@code SmokeBodyCullMixin}），只在公告板兜底运行时生效：从发起询问的那次世界渲染的
 * 相机看，五个点的光学厚度都达到 {@link #BODY_HIDDEN_OPTICAL_DEPTH} 的生物或尸体完全不绘制，因此连公告板也显示不出的设备
 * 同样看不到站在烟深处的玩家。公告板早在这个厚度之前就已不透明，所以看不出任何变化。它从不与光线步进同时运行：CPU 厚度
 * 不计步进的噪声侵蚀，稀薄、被侵蚀的烟可能剔除掉在那里仍然可见的身体。本地玩家可查看旁观信息时（{@link SmokeSpectatorSight}）
 * 两条规则都不生效：集合保持为空，也不剔除身体。两条规则也都不作用于本地观察者的队友（{@link SmokeCohortSight}，每个 tick
 * 在计算集合之前于此刷新）：他们从不进入集合，也不被剔除。纯客户端展示；从不用于开枪、刺击、数据包或服务端视线判定。
 */
public final class SmokeEntityOcclusion {
    /** Hidden points needed while the billboard fallback runs. / 公告板兜底运行时需要被挡住的点数。 */
    static final int FALLBACK_HIDDEN_POINTS = 3;
    static final int POINTS = 5;
    /** Entities farther than this from the camera are never vetoed. / 距相机超过此值的实体不做否决。 */
    private static final double RANGE = 96.0;
    private static final double INSET = 0.1;
    /**
     * Optical depth at which a body is not drawn while the billboards run: transmittance e^-4, under 2%, where the
     * puffs (about one block of full smoke opaque) have long covered it.
     * 公告板运行时不绘制身体的光学厚度：透射率 e^-4，低于 2%，烟团（约一格满浓度烟即不透明）早已把它盖住。
     */
    static final float BODY_HIDDEN_OPTICAL_DEPTH = 4.0F;
    /** Body-culling sample points, render thread only. / 身体剔除的采样点，仅渲染线程。 */
    private static final double[] BODY_POINTS = new double[POINTS * 3];

    private static volatile IntSet fullyHidden = IntSets.EMPTY_SET;
    private static volatile IntSet mostlyHidden = IntSets.EMPTY_SET;
    private static volatile boolean fallback;

    private SmokeEntityOcclusion() {
    }

    /**
     * Any thread: true when {@code entity}'s outline must not be drawn. Only reads published sets.
     * 任意线程：{@code entity} 的描边不得绘制时为 true。只读取已发布的集合。
     */
    public static boolean hides(Entity entity) {
        IntSet set = fallback ? mostlyHidden : fullyHidden;
        return !set.isEmpty() && entity != null && set.contains(entity.getId());
    }

    /**
     * Client thread, end of every client tick: recomputes the sets (empty without smoke).
     * 客户端线程，每个客户端 tick 结束时：重新计算集合（没有烟时为空）。
     */
    static void tick(MinecraftClient client, boolean fallbackActive) {
        fallback = fallbackActive;
        ClientWorld world = client.world;
        Camera camera = client.gameRenderer.getCamera();
        // A viewer who sees spectator information keeps instinct through smoke (SmokeSpectatorSight).
        // 可查看旁观信息的观察者透过烟仍保有本能（SmokeSpectatorSight）。
        if (world == null || SmokeClientState.isEmpty() || camera == null || !camera.isReady()
                || SmokeSpectatorSight.seesThroughSmoke()) {
            clear();
            return;
        }
        List<SmokeVolumes.Volume> volumes = SmokeVolumes.prepare(world);
        if (volumes.isEmpty()) {
            clear();
            return;
        }
        SmokeCohortSight.refresh(world, client.player);
        Vec3d eye = camera.getPos();
        IntOpenHashSet fully = null;
        IntOpenHashSet mostly = null;
        double[] points = new double[POINTS * 3];
        for (Entity entity : world.getEntities()) {
            // A teammate keeps its outline through smoke (SmokeCohortSight). / 队友的描边可穿过烟（SmokeCohortSight）。
            if ((entity == camera.getFocusedEntity() && !camera.isThirdPerson())
                    || SmokeCohortSight.keepsOutline(entity)) {
                continue;
            }
            Box box = entity.getBoundingBox();
            if (box.getCenter().squaredDistanceTo(eye) > RANGE * RANGE || !crossesSmoke(eye, box, volumes)) {
                continue;
            }
            samplePoints(eye, box, points);
            int hidden = 0;
            for (int i = 0; i < POINTS; i++) {
                if (SmokeVolumes.opticalDepthReaches(eye.x, eye.y, eye.z, points[i * 3], points[i * 3 + 1],
                        points[i * 3 + 2], SmokeOcclusion.HIDDEN_OPTICAL_DEPTH)) {
                    hidden++;
                }
                // The rest cannot change either set: stop. / 其余的点已改变不了任一集合：停止。
                if (setsDecided(i + 1, hidden)) {
                    break;
                }
            }
            if (hidden >= FALLBACK_HIDDEN_POINTS) {
                if (mostly == null) {
                    mostly = new IntOpenHashSet();
                }
                mostly.add(entity.getId());
            }
            if (hidden >= POINTS) {
                if (fully == null) {
                    fully = new IntOpenHashSet();
                }
                fully.add(entity.getId());
            }
        }
        fullyHidden = fully == null ? IntSets.EMPTY_SET : fully;
        mostlyHidden = mostly == null ? IntSets.EMPTY_SET : mostly;
    }

    /**
     * Render thread, from {@code EntityRenderDispatcher#shouldRender} of each world render with that render's camera
     * position, after vanilla decided to draw it: true when {@code entity} (a living entity or a corpse) stands so deep
     * in smoke that it must not be drawn. False unless the billboard fallback runs, without smoke, off the render
     * thread, for the camera's own entity, for a teammate ({@link SmokeCohortSight}: a culled body would draw no
     * outline), for other entity kinds and beyond {@link #RANGE}.
     * 渲染线程，由每次世界渲染的 {@code EntityRenderDispatcher#shouldRender} 以该次渲染的相机位置调用：{@code entity} 深陷烟中、
     * 不得绘制时为 true（在原版已决定绘制之后；仅限生物或尸体）。公告板兜底未运行、没有烟、不在渲染线程、相机自身的实体、
     * 队友（{@link SmokeCohortSight}：被剔除的身体画不出描边）、其他种类的实体以及超出 {@link #RANGE} 时为 false。
     */
    public static boolean hidesBody(Entity entity, double cameraX, double cameraY, double cameraZ) {
        if (!fallback || !(entity instanceof LivingEntity || entity instanceof PlayerBodyEntity)
                || SmokeClientState.isEmpty() || !RenderSystem.isOnRenderThread()
                || SmokeSpectatorSight.seesThroughSmoke() || SmokeCohortSight.keepsOutline(entity)) {
            return false;
        }
        MinecraftClient client = MinecraftClient.getInstance();
        ClientWorld world = client.world;
        if (world == null || entity == client.getCameraEntity()) {
            return false;
        }
        List<SmokeVolumes.Volume> volumes = SmokeVolumes.prepare(world);
        if (volumes.isEmpty()) {
            return false;
        }
        Vec3d eye = new Vec3d(cameraX, cameraY, cameraZ);
        Box box = entity.getBoundingBox();
        if (box.getCenter().squaredDistanceTo(eye) > RANGE * RANGE || !crossesSmoke(eye, box, volumes)) {
            return false;
        }
        samplePoints(eye, box, BODY_POINTS);
        // The centre first: a visible body usually leaves on the first ray. / 先测中心：可见的身体通常第一条射线就能放行。
        for (int i = 0; i < POINTS; i++) {
            if (!SmokeVolumes.opticalDepthAtLeast(cameraX, cameraY, cameraZ, BODY_POINTS[i * 3],
                    BODY_POINTS[i * 3 + 1], BODY_POINTS[i * 3 + 2], BODY_HIDDEN_OPTICAL_DEPTH)) {
                return false;
            }
        }
        return true;
    }

    static void clear() {
        fullyHidden = IntSets.EMPTY_SET;
        mostlyHidden = IntSets.EMPTY_SET;
        SmokeCohortSight.clear();
    }

    /**
     * Whether {@code hidden} hidden points among the first {@code tested} already decide both sets, whatever the rest
     * show: one visible point rules out {@code fully}; {@code mostly} is settled once {@link #FALLBACK_HIDDEN_POINTS}
     * are hidden or can no longer be. The count so far then meets each threshold exactly when the full count would.
     * 前 {@code tested} 个点中 {@code hidden} 个被挡住时，无论其余的点如何，两个集合是否都已确定：一个可见的点即排除
     * {@code fully}；{@code mostly} 在已有 {@link #FALLBACK_HIDDEN_POINTS} 个点被挡住、或已不可能达到时确定。此时已得的计数
     * 与完整计数对每个门槛的判定完全相同。
     */
    static boolean setsDecided(int tested, int hidden) {
        int visible = tested - hidden;
        return visible > POINTS - FALLBACK_HIDDEN_POINTS || visible > 0 && hidden >= FALLBACK_HIDDEN_POINTS;
    }

    /**
     * Centre, head, feet and the two sides perpendicular to the horizontal view direction, inset from the box faces.
     * 中心、头、脚，以及垂直于水平视线方向的两侧，均自碰撞箱表面向内收。
     */
    static void samplePoints(Vec3d eye, Box box, double[] out) {
        double cx = (box.minX + box.maxX) * 0.5;
        double cy = (box.minY + box.maxY) * 0.5;
        double cz = (box.minZ + box.maxZ) * 0.5;
        double halfHeight = Math.max(0.0, (box.maxY - box.minY) * 0.5 - INSET);
        double halfWidth = Math.max(0.0, Math.min(box.maxX - box.minX, box.maxZ - box.minZ) * 0.5 - INSET);
        double dx = cx - eye.x;
        double dz = cz - eye.z;
        double length = Math.sqrt(dx * dx + dz * dz);
        double sideX = length > 1.0E-6 ? -dz / length : 1.0;
        double sideZ = length > 1.0E-6 ? dx / length : 0.0;
        set(out, 0, cx, cy, cz);
        set(out, 1, cx, cy + halfHeight, cz);
        set(out, 2, cx, cy - halfHeight, cz);
        set(out, 3, cx + sideX * halfWidth, cy, cz + sideZ * halfWidth);
        set(out, 4, cx - sideX * halfWidth, cy, cz - sideZ * halfWidth);
    }

    private static void set(double[] out, int index, double x, double y, double z) {
        out[index * 3] = x;
        out[index * 3 + 1] = y;
        out[index * 3 + 2] = z;
    }

    /** Cheap reject: the eye-to-box segment's bounds must touch some smoke box. / 廉价剔除：视线段包围盒须触及某个烟盒。 */
    private static boolean crossesSmoke(Vec3d eye, Box box, List<SmokeVolumes.Volume> volumes) {
        double minX = Math.min(eye.x, box.minX);
        double minY = Math.min(eye.y, box.minY);
        double minZ = Math.min(eye.z, box.minZ);
        double maxX = Math.max(eye.x, box.maxX);
        double maxY = Math.max(eye.y, box.maxY);
        double maxZ = Math.max(eye.z, box.maxZ);
        for (SmokeVolumes.Volume v : volumes) {
            if (v.maxX() > minX && v.minX() < maxX && v.maxY() > minY && v.minY() < maxY
                    && v.maxZ() > minZ && v.minZ() < maxZ) {
                return true;
            }
        }
        return false;
    }
}
