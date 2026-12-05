package dev.caecorthus.sparkdlc.client.navigation;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.caecorthus.sparkdlc.client.sabotage.BlackoutSightClient;
import dev.caecorthus.sparkdlc.navigation.NavigationStatus;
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
 * The ground marker of the outside goal: a flat gold diamond on the ground where the task is fulfilled, the one
 * goal that has no model to silhouette — the goal is a patch of open sky, so its standable ground gets the mark
 * instead. Like the block targets it stays visible through terrain while guidance is available. It is drawn
 * after the translucent pass without depth testing or depth writes, then restores the pass's previous state.
 * 室外目标的地面标记：在任务达成位置的地面上放平一枚金色菱形。露天目标没有可描边的模型，因此标记它可站立的地面，
 * 并与其他任务目标一样在引导开启时穿过地形显示；绘制后恢复原有深度状态。
 */
public final class TaskNavigationGoalMarker {
    /** Wathe's lobby gold, translucent, matching the compass and the dust. / Wathe 大厅金色，半透明。 */
    private static final float RED = 0xC5 / 255f, GREEN = 0xA2 / 255f, BLUE = 0x44 / 255f, ALPHA = 0.55f;
    /** Radius of the diamond in blocks. / 菱形半径（格）。 */
    private static final float RADIUS = 0.6f;
    /** Height above the ground block's top, enough to win against z-fighting without floating. / 高出地面顶面的距离。 */
    private static final float LIFT = 0.005f;
    private static ClientWorld groundWorld;
    private static BlockPos groundGoal;
    private static BlockState groundHere, groundBelow, groundLower;
    private static double groundY = Double.NaN;
    /** A slow breathing of the alpha, one cycle in about two seconds. / alpha 的缓慢呼吸，约两秒一轮。 */
    private static final float PULSE_ALPHA = 0.20f;

    private TaskNavigationGoalMarker() {
    }

    public static void reset() {
        groundWorld = null;
        groundGoal = null;
        groundHere = groundBelow = groundLower = null;
        groundY = Double.NaN;
    }

    /** Registers the world-render hook; called once from the navigation client entry. / 注册世界渲染钩子。 */
    public static void register() {
        WorldRenderEvents.AFTER_TRANSLUCENT.register(TaskNavigationGoalMarker::render);
    }

    /**
     * Ground contact is cached per target and support states, not raycast every rendered frame.
     * 地面接触高度按目标及其下方支撑方块的状态缓存，而不是每个渲染帧都做射线检测。
     */
    private static double groundHeight(ClientWorld world, BlockPos goal) {
        if (!world.isChunkLoaded(goal)) return Double.NaN;
        BlockState here = world.getBlockState(goal);
        BlockState below = world.getBlockState(goal.down());
        BlockState lower = world.getBlockState(goal.down(2));
        if (world != groundWorld || !goal.equals(groundGoal) || here != groundHere
                || below != groundBelow || lower != groundLower) {
            groundWorld = world;
            groundGoal = goal.toImmutable();
            groundHere = here;
            groundBelow = below;
            groundLower = lower;
            Vec3d top = new Vec3d(goal.getX() + 0.5, goal.getY() + 1.25, goal.getZ() + 0.5);
            var hit = world.raycast(new RaycastContext(top, top.add(0, -3.5, 0),
                    RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, ShapeContext.absent()));
            groundY = hit.getType() == HitResult.Type.BLOCK ? hit.getPos().y : Double.NaN;
        }
        return groundY;
    }

    /**
     * After the translucent pass: the diamond, only for an outside goal in a drawable state. The same visibility
     * gates as the silhouettes; world content, so screens and F1 do not hide it.
     * 半透明渲染之后：仅当室外目标处于可绘制状态时绘制菱形。可见性门槛与剪影相同；属于世界内容，因此打开界面与
     * F1 不会隐藏它。
     */
    private static void render(WorldRenderContext context) {
        MinecraftClient client = MinecraftClient.getInstance();
        ClientPlayerEntity player = client.player;
        ClientWorld world = context.world();
        if (player == null || world == null || !visible(client, player, world)) {
            return;
        }
        TaskNavigationPackets.Target outside = outsideTarget();
        if (outside == null) return;
        BlockPos goal = outside.goal();
        double surface = groundHeight(world, goal);
        if (!Double.isFinite(surface)) return;
        var camera = context.camera().getPos();
        double x = goal.getX() + 0.5 - camera.x;
        double y = surface + LIFT - camera.y;
        double z = goal.getZ() + 0.5 - camera.z;

        float pulse = 1.0f - PULSE_ALPHA
                + PULSE_ALPHA * (float) Math.sin((world.getTime() + context.tickCounter().getTickDelta(true))
                * Math.PI / 20.0);
        float alpha = ALPHA * pulse;

        // The outside goal follows the same through-terrain rule as the other task targets, so the depth test is
        // switched off here rather than inherited (the particle pass usually leaves it on, the scope's lens pass
        // skips particles), and a translucent plate never writes depth. Whatever was set before is put back
        // afterwards.
        // 室外目标与其他任务目标一样穿过地形显示，因此在此显式关闭深度测试而非继承（粒子渲染通常会留下开启的深度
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

    /**
     * The outside target of the snapshot, if any. The server sends none while outside navigation is paused
     * ({@code NavigationWorld.tasks}), so the marker stays dormant until that pause is lifted.
     * 快照中的室外目标（如有）。室外导航暂停期间（{@code NavigationWorld.tasks}）服务端不会下发它，因此该标记在暂停
     * 解除前一直休眠。
     */
    private static TaskNavigationPackets.Target outsideTarget() {
        for (TaskNavigationPackets.Target target : NavigationSession.snapshotTargets) {
            if (target.task() == PlayerMoodComponent.Task.OUTSIDE.ordinal()) return target;
        }
        return null;
    }

    /** The outside-goal half of the shared visibility gate. / 共用可见性门槛的室外目标部分。 */
    private static boolean visible(MinecraftClient client, ClientPlayerEntity player, ClientWorld world) {
        if (!NavigationSession.hasSnapshot || BlackoutSightClient.isBlackoutActive()
                || !NavigationSession.snapshotEnabled) {
            return false;
        }
        NavigationStatus status = NavigationSession.snapshotStatus;
        if (status == NavigationStatus.OFF || status == NavigationStatus.PAUSED) {
            return false;
        }
        if (outsideTarget() == null) {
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
