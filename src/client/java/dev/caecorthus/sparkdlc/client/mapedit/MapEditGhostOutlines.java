package dev.caecorthus.sparkdlc.client.mapedit;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.OtherClientPlayerEntity;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.RenderTickCounter;
import org.jetbrains.annotations.Nullable;

/**
 * The spawn-point mannequins of the map editor, drawn as true glowing silhouettes through the project's own
 * outline-pass seams — the same shared {@code OutlineVertexConsumerProvider}, the same entity-outline framebuffer,
 * the same blur post chain and the same composite the navigation silhouettes already use (see
 * {@code TaskNavigationOutlines}; the mixin seams and the manual-chain discipline follow the same pattern). The
 * mannequin is a cached local-only entity: one per spawn point, created once while the session lives and reused
 * across frames with only position and yaw refreshed — nothing is ever added to the world, ticked or spawned, and
 * the cache is dropped with the visualization. Distance convergence follows {@link MapEditGhostRules}: the
 * silhouette exists only inside the label ranges, so the costly part of the preview fades exactly where the text
 * does.
 * 地图编辑器落点人偶，经由项目自己的描边通道接缝绘制为真实的发光剪影——与导航剪影相同的共享
 * {@code OutlineVertexConsumerProvider}、同一个实体描边帧缓冲、同一个模糊后处理链与同一个合成（mixin 接缝与手动补链
 * 纪律遵循同一模式）。人偶是缓存的纯本地实体：每个落点一个，会话期间只创建一次，逐帧仅刷新位置与朝向复用——绝不
 * 加入世界、绝不 tick、绝不生成；缓存随可视化关闭一并丢弃。距离收敛遵循 {@link MapEditGhostRules}：剪影只存在于
 * 标签距离内，因此预览的昂贵部分恰好在文字消失处一并隐去。
 *
 * <p>Two deliberate differences from the navigation silhouettes:</p>
 * <ul>
 *   <li>The content is an entity, not a block model, so no layer translation is needed: vanilla itself renders
 *   glowing entities through exactly this provider, and every layer the player renderer asks for is already the
 *   kind this pipeline outlines.</li>
 *   <li>The mannequin suppresses its name plate by type ({@link GhostMannequin}), because a floating copy of the
 *   local player's name over every spawn point would bury the point's own label.</li>
 * </ul>
 * 与导航剪影的两处刻意差异：内容是实体而非方块模型，因此无需图层翻译——原版本身就经由这个 provider 渲染发光实体，
 * 玩家渲染器请求的每个图层本就是这个管线能描边的种类；人偶按类型抑制名牌（{@link GhostMannequin}），因为每个落点
 * 上方悬浮一份本地玩家名字会淹没点位自己的标签。
 */
public final class MapEditGhostOutlines {
    /** Whether this pass carries mannequins at all, decided at HEAD. / 本次渲染是否存在人偶剪影。 */
    private static boolean armed;
    /** Camera position of the pass, captured at HEAD — parameters of {@code render}, never locals. / 本次渲染的相机位置。 */
    private static double cameraX, cameraY, cameraZ;
    /** The pass's tick counter, for the manual post chain's frame duration. / 本次渲染的 tick 计数器。 */
    private static @Nullable RenderTickCounter passTickCounter;
    /** Geometry reached the outline target this pass. / 本帧几何已写入描边目标。 */
    private static boolean drew;
    /** Vanilla executed the post chain itself this pass (an entity was outlined). / 原版本帧已自行运行后处理链。 */
    private static boolean chainRan;
    /** One mannequin per pick target, owned by the visualization session; render thread only. / 每个取点目标一个人偶。 */
    private static final Map<MapEditPickTarget, GhostMannequin> GHOSTS = new HashMap<>();
    /** The snapshot the cache was last pruned against; pruning once per rebuild keeps it free on quiet frames. / 上次修剪缓存所对的快照。 */
    private static @Nullable MapEditPreviewSnapshot prunedAgainst;
    /** The world the cached mannequins belong to; a world change drops them. / 缓存人偶所属的世界。 */
    private static @Nullable Object ghostWorld;

    private MapEditGhostOutlines() {
    }

    /** Drops every cached mannequin and per-pass flag; called with the rest of the visualization cache. / 随可视化缓存一并丢弃全部人偶与逐帧状态。 */
    public static void clearGhosts() {
        GHOSTS.clear();
        prunedAgainst = null;
        ghostWorld = null;
        armed = false;
        drew = false;
        chainRan = false;
        passTickCounter = null;
    }

    /** Count of cached mannequins, for diagnostics and audits. / 缓存人偶数量，供诊断与审计。 */
    public static int ghostCount() {
        return GHOSTS.size();
    }

    /**
     * {@code WorldRenderer#render} HEAD: arms the pass when the editor visualization is active and the outline
     * framebuffer exists, and refreshes the snapshot so the mannequins never lag the fills and lines of the same
     * frame by one rebuild.
     * {@code WorldRenderer#render} HEAD：编辑器可视化激活且描边帧缓冲存在时使本次渲染就绪，并刷新快照，使人偶不会
     * 比同帧的填充与线框滞后一次重建。
     */
    public static void beginPass(Camera camera, RenderTickCounter tickCounter) {
        armed = false;
        drew = false;
        chainRan = false;
        passTickCounter = tickCounter;
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.worldRenderer == null || client.worldRenderer.getEntityOutlinesFramebuffer() == null) {
            return;
        }
        if (client.player == null || client.world == null || !MapEditClientState.visualizing()) {
            return;
        }
        MapEditWorldRenderer.syncSnapshot(client);
        cameraX = camera.getPos().x;
        cameraY = camera.getPos().y;
        cameraZ = camera.getPos().z;
        armed = true;
    }

    /**
     * After the entity outlines of this pass are flushed: renders every visible spawn point's mannequin into the
     * shared outline consumers and flushes them, so the silhouette joins whatever the world entities left in the
     * target and is blurred and composited by the same chain. Colour is per point: the mannequins are dispatched
     * one at a time anyway because each needs its own position.
     * 本次渲染的实体描边冲刷之后：把每个可见落点的人偶渲染进共享描边消费者并冲刷，使剪影与世界实体留下的内容同处
     * 一个目标，并由同一条链模糊与合成。颜色逐点设置：人偶本就因各自位置而逐个分发。
     */
    public static void drawOutlines() {
        if (!armed) {
            return;
        }
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || client.world == null) {
            return;
        }
        var snapshot = MapEditWorldRenderer.snapshot();
        if (client.world != ghostWorld) {
            GHOSTS.clear();
            ghostWorld = client.world;
        }
        if (snapshot != prunedAgainst) {
            Set<MapEditPickTarget> alive = new HashSet<>();
            for (var point : snapshot.points()) {
                alive.add(point.target());
            }
            GHOSTS.keySet().removeIf(target -> !alive.contains(target));
            prunedAgainst = snapshot;
        }
        var outlines = client.getBufferBuilders().getOutlineVertexConsumers();
        var dispatcher = client.getEntityRenderDispatcher();
        boolean rendered = false;
        boolean shadows = client.options.getEntityShadows().getValue();
        dispatcher.setRenderShadows(false);
        try {
            for (var point : snapshot.points()) {
                if (!MapEditWorldRenderer.visible(point.target())) {
                    continue;
                }
                boolean focused = MapEditWorldRenderer.focused(point.target());
                if (!MapEditGhostRules.silhouetteVisible(focused, client.player.squaredDistanceTo(point.pos()))) {
                    continue;
                }
                // A camera inside the mannequin's head sees nothing but one face: suppress the model at point-blank
                // range. / 相机进入人偶头部时视野只剩一张脸：贴脸距离抑制模型。
                if (MapEditGhostRules.silhouetteSuppressed(
                        client.player.getEyePos().squaredDistanceTo(point.pos()),
                        client.player.squaredDistanceTo(point.pos()))) {
                    continue;
                }
                GhostMannequin ghost = GHOSTS.computeIfAbsent(point.target(),
                        target -> new GhostMannequin(client.world, client.player.getGameProfile()));
                ghost.updatePosition(point.pos().x, point.pos().y, point.pos().z);
                ghost.setYaw(point.yaw());
                ghost.setPitch(point.pitch());
                ghost.setHeadYaw(point.yaw());
                ghost.setBodyYaw(point.yaw());
                int color = focused ? MapEditWorldRenderer.SELECTED : point.color();
                outlines.setColor(color >> 16 & 0xFF, color >> 8 & 0xFF, color & 0xFF, 255);
                dev.caecorthus.sparkdlc.client.render.entity.EntityRedraw.draw(dispatcher, ghost, 1.0F,
                        new net.minecraft.util.math.Vec3d(cameraX, cameraY, cameraZ), outlines, LightmapTextureManager.MAX_LIGHT_COORDINATE);
                rendered = true;
            }
        } finally {
            dispatcher.setRenderShadows(shadows);
        }
        if (rendered) {
            outlines.draw();
            drew = true;
        }
    }

    /** Vanilla ran its own post chain this frame (an entity was outlined). / 原版本帧已自行运行后处理链。 */
    public static void noteChainRan() {
        chainRan = true;
    }

    /**
     * At the destroyProgress boundary, after the conditional post chain: when mannequins were drawn but no entity
     * outline ran the chain, runs it now exactly as vanilla would — blur pass, then the main framebuffer re-bound —
     * with the viewport restored around it for the scope's lens pass. The smoke mask brackets the navigation
     * silhouettes' own invocation deliberately are absent here: the editor never overlaps a running match, and the
     * layering gate forbids the mapedit package from reaching into a role's occlusion internals.
     * destroyProgress 边界、有条件的后处理链之后：人偶已绘制而实体描边未运行链时，按原版的方式补运行——模糊后处理、
     * 随后重新绑定主帧缓冲——并为瞄准镜的镜内渲染恢复视口。此处刻意没有包夹烟雾遮罩：编辑器绝不与进行中的比赛重叠，
     * 且分层门禁禁止 mapedit 包触及某一职业的遮挡内部实现。
     */
    public static void finishOutlines(net.minecraft.client.gl.PostEffectProcessor postProcessor) {
        if (!drew || chainRan) {
            return;
        }
        drew = false;
        MinecraftClient client = MinecraftClient.getInstance();
        var framebuffer = client.worldRenderer.getEntityOutlinesFramebuffer();
        RenderTickCounter tickCounter = passTickCounter;
        if (postProcessor == null || framebuffer == null || tickCounter == null || client.getFramebuffer() == null) {
            return;
        }
        int viewportX = GlStateManager.Viewport.getX();
        int viewportY = GlStateManager.Viewport.getY();
        int viewportWidth = GlStateManager.Viewport.getWidth();
        int viewportHeight = GlStateManager.Viewport.getHeight();
        postProcessor.render(tickCounter.getLastFrameDuration());
        client.getFramebuffer().beginWrite(false);
        RenderSystem.viewport(viewportX, viewportY, viewportWidth, viewportHeight);
    }

    /**
     * The cached mannequin: a local-only other-player whose only differences from a networked one are that it is
     * never part of the world and never carries a name plate. The plate is suppressed by overriding the renderer's
     * one question, so the glow keeps the exact model, skin and layers of a real player without a mixin.
     * 缓存人偶：纯本地的“其他玩家”，与联网玩家的差别仅在于不属于世界且不携带名牌。名牌通过重写渲染器的唯一提问来
     * 抑制，因此发光保留真实玩家的确切模型、皮肤与图层而无需 mixin。
     */
    private static final class GhostMannequin extends OtherClientPlayerEntity {
        private GhostMannequin(net.minecraft.client.world.ClientWorld world, com.mojang.authlib.GameProfile profile) {
            super(world, profile);
        }

        @Override
        public boolean shouldRenderName() {
            return false;
        }
    }
}
