package dev.caecorthus.sparkdlc.client.navigation;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.caecorthus.sparkdlc.client.sabotage.BlackoutSightClient;
import dev.caecorthus.sparkdlc.navigation.NavigationStatus;
import dev.caecorthus.sparkdlc.navigation.NavigationWorld;
import dev.caecorthus.sparkdlc.navigation.TaskNavigationPackets;
import dev.caecorthus.sparkdlc.role.civilian.blind.BlindRules;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerMoodComponent;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.util.math.BlockPos;
import net.minecraft.block.BlockState;
import net.minecraft.block.ShapeContext;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import org.lwjgl.opengl.GL11;

/**
 * Standing tasks mark the actual place to stand with a flat gold diamond instead of outlining an interaction block.
 * Like the block targets it stays visible through terrain while guidance is available. It is drawn
 * after the translucent pass without depth testing or depth writes, then restores the pass's previous state.
 * 站位任务用一枚金色菱形标记实际站位，不描边交互方块。与其他任务目标一样，
 * 引导开启时地标穿过地形显示；绘制后恢复原有深度状态。
 */
public final class TaskNavigationGoalMarker {
    /** Wathe's lobby gold, translucent, matching the compass and the dust. / Wathe 大厅金色，半透明。 */
    private static final float RED = 0xC5 / 255f, GREEN = 0xA2 / 255f, BLUE = 0x44 / 255f, ALPHA = 0.55f;
    /** Radius of the diamond in blocks. / 菱形半径（格）。 */
    private static final float RADIUS = 0.6f;
    /** Height above the ground block's top, enough to win against z-fighting without floating. / 高出地面顶面的距离。 */
    private static final float LIFT = 0.005f;
    private static final Ground[] GROUND = new Ground[TaskNavigationPackets.MAX_TARGETS];

    private record Ground(ClientWorld world, BlockPos goal, BlockState here, BlockState below, BlockState lower, double y) {
    }
    /** A slow breathing of the alpha, one cycle in about two seconds. / alpha 的缓慢呼吸，约两秒一轮。 */
    private static final float PULSE_ALPHA = 0.20f;

    private TaskNavigationGoalMarker() {
    }

    public static void reset() {
        java.util.Arrays.fill(GROUND, null);
    }

    /** Registers the world-render hook; called once from the navigation client entry. / 注册世界渲染钩子。 */
    public static void register() {
        WorldRenderEvents.AFTER_TRANSLUCENT.register(TaskNavigationGoalMarker::render);
    }

    /**
     * Ground contact is cached per target and support states, not raycast every rendered frame.
     * 地面接触高度按目标及其下方支撑方块的状态缓存，而不是每个渲染帧都做射线检测。
     */
    private static double groundHeight(ClientWorld world, BlockPos goal, int task) {
        if (!world.isChunkLoaded(goal)) return Double.NaN;
        BlockState here = world.getBlockState(goal);
        BlockState below = world.getBlockState(goal.down());
        BlockState lower = world.getBlockState(goal.down(2));
        Ground cached = GROUND[task];
        if (cached != null && world == cached.world() && goal.equals(cached.goal()) && here == cached.here()
                && below == cached.below() && lower == cached.lower()) {
            return cached.y();
        }
        Vec3d top = new Vec3d(goal.getX() + 0.5, goal.getY() + 1.25, goal.getZ() + 0.5);
        var hit = world.raycast(new RaycastContext(top, top.add(0, -3.5, 0),
                RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, ShapeContext.absent()));
        double y = hit.getType() == HitResult.Type.BLOCK ? hit.getPos().y : Double.NaN;
        GROUND[task] = new Ground(world, goal, here, below, lower, y);
        return y;
    }

    /** The same visibility gates as silhouettes; screens and F1 do not hide it. / 与剪影一样，界面与 F1 不隐藏地标。 */
    private static void render(WorldRenderContext context) {
        MinecraftClient client = MinecraftClient.getInstance();
        ClientPlayerEntity player = client.player;
        ClientWorld world = context.world();
        if (player == null || world == null || !visible(client, player, world)) {
            return;
        }
        PlayerMoodComponent.Task[] types = PlayerMoodComponent.Task.values();
        for (TaskNavigationPackets.Target target : NavigationSession.snapshotTargets) {
            if (target.task() < types.length && NavigationWorld.standingTask(types[target.task()])) {
                drawMarker(context, world, target);
            }
        }
    }

    private static void drawMarker(WorldRenderContext context, ClientWorld world, TaskNavigationPackets.Target target) {
        BlockPos goal = target.goal();
        double surface = groundHeight(world, goal, target.task());
        if (!Double.isFinite(surface)) return;
        var camera = context.camera().getPos();
        double x = goal.getX() + 0.5 - camera.x;
        double y = surface + LIFT - camera.y;
        double z = goal.getZ() + 0.5 - camera.z;

        float pulse = 1.0f - PULSE_ALPHA
                + PULSE_ALPHA * (float) Math.sin((world.getTime() + context.tickCounter().getTickDelta(true))
                * Math.PI / 20.0);
        float alpha = ALPHA * pulse;

        // Standing goals follow the same through-terrain rule as other task targets, so the depth test is
        // switched off here rather than inherited (the particle pass usually leaves it on, the scope's lens pass
        // skips particles), and a translucent plate never writes depth. Whatever was set before is put back
        // afterwards.
        // 站位目标与其他任务目标一样穿过地形显示，因此在此显式关闭深度测试而非继承（粒子渲染通常会留下开启的深度
        // 测试，瞄准镜镜内渲染会跳过粒子）；半透明的菱形板也绝不写入深度。之前的设置在绘制后恢复。
        boolean depthTest = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
        boolean depthMask = GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionColorProgram);
        Tessellator tessellator = Tessellator.getInstance();
        BufferBuilder builder = tessellator.begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_COLOR);
        var matrices = context.matrixStack();
        matrices.push();
        matrices.translate(x, y, z);
        var entry = matrices.peek();
        // Two triangles worth of quads: a diamond (rotated square) one pixel-line thick is too thin to read,
        // so the marker is a solid diamond plate. / 实心菱形板，过细的线在地面上读不出来。
        builder.vertex(entry, -RADIUS, 0, 0).color(RED, GREEN, BLUE, alpha);
        builder.vertex(entry, 0, 0, -RADIUS).color(RED, GREEN, BLUE, alpha);
        builder.vertex(entry, RADIUS, 0, 0).color(RED, GREEN, BLUE, alpha);
        builder.vertex(entry, 0, 0, RADIUS).color(RED, GREEN, BLUE, alpha);
        // The same plate flipped, so the marker reads from below as well (the player looks down at it). / 翻面重画。
        builder.vertex(entry, 0, 0, RADIUS).color(RED, GREEN, BLUE, alpha);
        builder.vertex(entry, RADIUS, 0, 0).color(RED, GREEN, BLUE, alpha);
        builder.vertex(entry, 0, 0, -RADIUS).color(RED, GREEN, BLUE, alpha);
        builder.vertex(entry, -RADIUS, 0, 0).color(RED, GREEN, BLUE, alpha);
        BufferRenderer.drawWithGlobalProgram(builder.end());
        matrices.pop();
        RenderSystem.disableBlend();
        RenderSystem.depthMask(depthMask);
        if (depthTest) RenderSystem.enableDepthTest();
        else RenderSystem.disableDepthTest();
    }

    /** Ground markers share the silhouette visibility gate. / 地标与剪影共用可见性门槛。 */
    private static boolean visible(MinecraftClient client, ClientPlayerEntity player, ClientWorld world) {
        if (!NavigationSession.hasSnapshot || BlackoutSightClient.isBlackoutActive()
                || !NavigationSession.snapshotEnabled) {
            return false;
        }
        NavigationStatus status = NavigationSession.snapshotStatus;
        if (status == NavigationStatus.OFF || status == NavigationStatus.PAUSED) {
            return false;
        }
        if (NavigationSession.snapshotTargets.isEmpty()) {
            return false;
        }
        if (NavigationSession.snapshotWorld == null
                || !NavigationSession.snapshotWorld.equals(world.getRegistryKey().getValue())) {
            return false;
        }
        return !player.isSpectator()
                && player.isAlive()
                && !player.hasStatusEffect(StatusEffects.BLINDNESS)
                && !BlindRules.isBlind(GameWorldComponent.KEY.get(player.getWorld()).getRole(player))
                && client.getCameraEntity() == player;
    }
}
