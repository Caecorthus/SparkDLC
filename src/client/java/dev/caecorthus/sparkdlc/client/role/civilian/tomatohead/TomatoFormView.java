/*
 * Derived from StarRailExpress TomatoHeadClientHandle, TomatoHeadDisguiseRenderer and the tomato's branch of
 * RoleInstinctRegister at commit 0b90bbfdc5e942873045db1d8da532369792826f (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.client.role.civilian.tomatohead;

import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.client.render.LocalViewerSnapshot;
import dev.caecorthus.sparkdlc.faction.api.FactionIds;
import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.caecorthus.sparkdlc.net.version.SparkDlcServerConnection;
import dev.caecorthus.sparkdlc.role.civilian.tomatohead.TomatoForm;
import dev.caecorthus.sparkdlc.role.civilian.tomatohead.TomatoHeadRules;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.item.ItemRenderer;
import net.minecraft.client.render.model.BakedModel;
import net.minecraft.client.render.model.json.ModelTransformationMode;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.BlockView;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

/**
 * How this client shows a player in the Tomato Head's tomato form ({@link TomatoForm#isInForm}, from the component
 * every client receives). The decisions are {@link TomatoFormViewRules}'; this class reads the synced state and draws.
 * <ul>
 *     <li>{@link #replace}: HEAD of {@code PlayerEntityRenderer#render} ({@code TomatoFormPlayerRendererMixin}); true =
 *     the vanilla player (model, armour, held items, cape, every feature layer, the vanilla name tag) is not drawn and
 *     the dropped Tomato item was drawn in its place, bobbing and spinning as vanilla's {@code ItemEntityRenderer}
 *     draws a ground item. The item is drawn with the item renderer itself, never with another entity's renderer
 *     (the entity render protocol), into the consumers the player was handed, so an outline pass outlines a tomato;</li>
 *     <li>{@link #shadowRadius}: the dispatcher's shadow shrinks to a ground item's
 *     ({@code TomatoFormShadowMixin});</li>
 *     <li>{@link #nameTagPassesThrough}: Wathe's role-name raycast and the labels cast like it skip a tomato
 *     ({@code WraithNameTagPassThrough});</li>
 *     <li>{@link #forcesThirdPerson} and {@link #cameraPivot}: the local tomato's forced view
 *     ({@code TomatoFormPerspectiveMixin}, {@code TomatoFormCameraMixin});</li>
 *     <li>{@link #hiddenFromInstinct}: the instinct gate ({@code TomatoFormInstinctVetoMixin}).</li>
 * </ul>
 * A player outside the form costs one component read on each path. Presentation only: nothing here reaches the server.
 * 本客户端如何呈现处于特码头西红柿形态的玩家（{@link TomatoForm#isInForm}，来源是每个客户端都会收到的组件）。判定在
 * {@link TomatoFormViewRules}；本类读取同步状态并绘制。
 * {@link #replace}：{@code PlayerEntityRenderer#render} 的 HEAD（{@code TomatoFormPlayerRendererMixin}）；返回 true 表示不绘制原版玩家
 * （模型、护甲、手持物、披风、所有附加层、原版名牌），并已在原位绘制掉落的西红柿物品，像原版 {@code ItemEntityRenderer} 绘制地面物品
 * 那样浮动与旋转。物品直接用物品渲染器绘制，从不借用其他实体的渲染器（实体渲染协议），并写入交给该玩家的顶点消费者，因此描边绘制得到
 * 的是西红柿的轮廓。{@link #shadowRadius}：分发器的影子缩小为地面物品的影子（{@code TomatoFormShadowMixin}）。
 * {@link #nameTagPassesThrough}：Wathe 的职业名射线及同类标签射线跳过西红柿（{@code WraithNameTagPassThrough}）。
 * {@link #forcesThirdPerson} 与 {@link #cameraPivot}：本地西红柿的强制视角（{@code TomatoFormPerspectiveMixin}、
 * {@code TomatoFormCameraMixin}）。{@link #hiddenFromInstinct}：本能拦截（{@code TomatoFormInstinctVetoMixin}）。
 * 不在形态中的玩家在每条路径上只花费一次组件读取。仅为表现，不会影响服务端。
 */
public final class TomatoFormView {
    private static @Nullable ItemStack tomatoStack;

    private TomatoFormView() {
    }

    /**
     * {@code PlayerEntityRenderer#render} HEAD, in the frame the dispatcher hands over (origin at the feet). Returns
     * true when the vanilla render must be cancelled: the tomato has just been drawn, or the player is invisible to
     * this viewer and nothing is.
     * {@code PlayerEntityRenderer#render} 的 HEAD，处于分发器交来的坐标系（原点在脚下）。需要取消原版绘制时返回 true：西红柿刚刚绘制
     * 完毕，或该玩家对本观察者隐身而什么都不画。
     */
    public static boolean replace(AbstractClientPlayerEntity player, float tickDelta, MatrixStack matrices,
                                  VertexConsumerProvider consumers, int light) {
        if (!TomatoForm.isInForm(player)) {
            return false;
        }
        MinecraftClient client = MinecraftClient.getInstance();
        ClientPlayerEntity viewer = client.player;
        boolean invisible = player.isInvisible() && (viewer == null || player.isInvisibleTo(viewer));
        if (TomatoFormViewRules.look(true, invisible) == TomatoFormViewRules.Look.TOMATO) {
            drawTomato(client, player, tickDelta, matrices, consumers, light);
        }
        return true;
    }

    /**
     * Vanilla {@code ItemEntityRenderer#render} for a stack of one, with the player's age as the item's and a phase
     * from the player's id. / 原版 {@code ItemEntityRenderer#render} 对单个物品的绘制，以玩家的年龄作为物品年龄，相位取自玩家 id。
     */
    private static void drawTomato(MinecraftClient client, AbstractClientPlayerEntity player, float tickDelta,
                                   MatrixStack matrices, VertexConsumerProvider consumers, int light) {
        ItemStack stack = tomatoStack;
        if (stack == null) {
            stack = new ItemStack(SparkDlcItems.tomato());
            tomatoStack = stack;
        }
        ItemRenderer items = client.getItemRenderer();
        BakedModel model = items.getModel(stack, player.getWorld(), null, player.getId());
        float age = player.age + tickDelta;
        float phase = TomatoFormViewRules.phase(player.getUuid());
        float groundScale = model.getTransformation().getTransformation(ModelTransformationMode.GROUND).scale.y();
        matrices.push();
        matrices.translate(0.0F, TomatoFormViewRules.bob(age, phase) + TomatoFormViewRules.GROUND_LIFT * groundScale,
                0.0F);
        matrices.multiply(RotationAxis.POSITIVE_Y.rotation(TomatoFormViewRules.spin(age, phase)));
        items.renderItem(stack, ModelTransformationMode.GROUND, false, matrices, consumers, light,
                OverlayTexture.DEFAULT_UV, model);
        matrices.pop();
    }

    /**
     * Whether {@code player} is drawn as a tomato (or as nothing) instead of a player: passes that draw around a
     * replaced body, such as the skateboard's, then draw nothing of their own.
     * {@code player} 是否不按玩家绘制（绘制为西红柿，或不绘制）：围绕被替换身体绘制的部分（如滑板）此时不再绘制自己的内容。
     */
    public static boolean replacesBody(PlayerEntity player) {
        return TomatoForm.isInForm(player);
    }

    /** The shadow radius of {@code entity}: a ground item's while it is a tomato. / {@code entity} 的影子半径：西红柿形态时为地面物品的半径。 */
    public static float shadowRadius(Entity entity, float original) {
        return entity instanceof PlayerEntity player && TomatoForm.isInForm(player)
                ? Math.min(original, TomatoFormViewRules.SHADOW_RADIUS) : original;
    }

    /**
     * Whether a name-tag raycast of {@code viewer} passes through {@code candidate}: a tomato has no label, except
     * for a viewer who may see spectator information (spectator or creative, and not a living participant).
     * {@code viewer} 的名牌射线是否穿过 {@code candidate}：西红柿没有标签，可查看旁观信息的观察者（旁观或创造模式，且不是存活参与者）
     * 除外。
     */
    public static boolean nameTagPassesThrough(PlayerEntity viewer, @Nullable Entity candidate) {
        if (!(candidate instanceof PlayerEntity player) || !TomatoForm.isInForm(player)) {
            return false;
        }
        boolean seesSpectatorInformation = LocalViewerSnapshot.spectatingOrCreative(viewer)
                && !LocalViewerSnapshot.playingAndAlive(viewer);
        return TomatoFormViewRules.hidesNameTag(true, seesSpectatorInformation);
    }

    /**
     * Whether the local player's view is forced to third person (back): asked by every read of the perspective option,
     * so the cheap tests come first. Nothing is written to the option, so the player's own perspective is back the
     * moment the form ends.
     * 本地玩家的视角是否被强制为第三人称（背后）：每次读取视角选项都会询问，因此先做开销小的判断。不向选项写入任何内容，形态一结束
     * 玩家自己的视角即恢复。
     */
    public static boolean forcesThirdPerson() {
        MinecraftClient client = MinecraftClient.getInstance();
        ClientPlayerEntity player = client == null ? null : client.player;
        if (player == null || !TomatoForm.isInForm(player)) {
            return false;
        }
        Entity camera = client.getCameraEntity();
        return TomatoFormViewRules.forcesThirdPerson(SparkDlcServerConnection.isConfirmedServer(), true,
                camera == null || camera == player);
    }

    /**
     * The point the forced third-person camera turns around this frame, or null when the view is not forced. It stands
     * above the tomato's interpolated feet ({@link TomatoFormViewRules#cameraPivotHeight}), kept under a block right
     * above it.
     * 本帧强制第三人称镜头环绕的点；视角未被强制时为 null。它位于西红柿插值后的脚的上方
     * （{@link TomatoFormViewRules#cameraPivotHeight}），并保持在正上方的方块之下。
     */
    public static @Nullable Vec3d cameraPivot(BlockView area, Entity focused, float tickDelta) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (focused != client.player || !forcesThirdPerson()) {
            return null;
        }
        double x = MathHelper.lerp(tickDelta, focused.prevX, focused.getX());
        double y = MathHelper.lerp(tickDelta, focused.prevY, focused.getY());
        double z = MathHelper.lerp(tickDelta, focused.prevZ, focused.getZ());
        float eyeHeight = focused.getStandingEyeHeight();
        Vec3d eyes = new Vec3d(x, y + eyeHeight, z);
        Vec3d top = new Vec3d(x, y + TomatoFormViewRules.CAMERA_PIVOT_HEIGHT
                + TomatoFormViewRules.CAMERA_CEILING_MARGIN, z);
        BlockHitResult hit = area.raycast(new RaycastContext(eyes, top, RaycastContext.ShapeType.VISUAL,
                RaycastContext.FluidHandling.NONE, focused));
        double ceiling = hit.getType() == HitResult.Type.MISS ? Double.POSITIVE_INFINITY : hit.getPos().y - y;
        return new Vec3d(x, y + TomatoFormViewRules.cameraPivotHeight(eyeHeight, ceiling), z);
    }

    /**
     * Whether {@code viewer}'s instinct must not outline {@code target}: a tomato is hidden from a living viewer of
     * the killers' faction ({@link TomatoHeadRules#hiddenFromInstinct}). Asked for every rendered entity every frame:
     * the type test and the form test come first, and the viewer facts are read only for a tomato. Fail closed: an
     * unconfirmed server or a missing viewer never vetoes.
     * {@code viewer} 的本能是否不得勾勒 {@code target}：西红柿对杀手阵营的存活观察者隐藏（{@link TomatoHeadRules#hiddenFromInstinct}）。
     * 每帧对每个渲染实体调用：先做类型判断与形态判断，只有目标是西红柿时才读取观察者事实。失败即关闭：服务端未确认或无观察者时从不
     * 否决。
     */
    public static boolean hiddenFromInstinct(@Nullable PlayerEntity viewer, @Nullable Entity target) {
        if (viewer == null || !(target instanceof PlayerEntity targetPlayer) || targetPlayer == viewer
                || !TomatoForm.isInForm(targetPlayer) || !SparkDlcServerConnection.isConfirmedServer()) {
            return false;
        }
        World world = viewer.getWorld();
        if (world == null) {
            return false;
        }
        boolean killerTeam = FactionIds.KILLER.equals(
                SparkFactionApi.resolveEffectiveFaction(viewer, GameWorldComponent.KEY.get(world)));
        return TomatoHeadRules.hiddenFromInstinct(true, killerTeam, LocalViewerSnapshot.playingAndAlive(viewer));
    }
}
