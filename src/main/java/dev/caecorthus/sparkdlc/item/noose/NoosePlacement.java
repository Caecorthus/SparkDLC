package dev.caecorthus.sparkdlc.item.noose;

import dev.caecorthus.sparkdlc.SparkDlcEntities;
import dev.caecorthus.sparkdlc.entity.StaticRopeEntity;
import dev.caecorthus.sparkdlc.role.civilian.seeker.SeekerTargeting;
import dev.caecorthus.sparkdlc.role.civilian.seeker.device.SeekerDeviceEntity;
import dev.caecorthus.sparkdlc.role.civilian.seeker.device.SeekerPlacementRules;
import dev.doctor4t.wathe.cca.MapVariablesWorldComponent;
import net.minecraft.block.BlockState;
import net.minecraft.entity.Entity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemUsageContext;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.TypeFilter;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * Server-authoritative Noose placement, validated like the Seeker camera ({@code SeekerDeviceService.placeCamera}):
 * the client only reports the clicked face. A noose hangs from the underside (DOWN face) of any block the server's
 * OUTLINE ray from the eye meets first, within {@link NooseRules#PLACE_REACH}, at the very point that ray struck (owner
 * 2026-12-05: placed like the static rope, whose core takes any block a ray strikes except an invisible map wall; the
 * former lantern rule refused Wathe's train ceilings), inside the Wathe play area, in an empty box, over
 * {@link NooseRules#MIN_CLEARANCE} of collision-free room for a hanged player, no closer than
 * {@link NooseRules#MIN_SPACING} to another noose, by a free, living round participant of an ACTIVE round who has fewer
 * than {@link NooseRules#MAX_ACTIVE_PER_OWNER} nooses hanging. A refusal costs nothing and says why on the action bar.
 * 服务端权威的套绳放置，校验方式与搜寻者摄像头相同（{@code SeekerDeviceService.placeCamera}）：客户端只上报点击的面。服务端从眼睛
 * 发出的 OUTLINE 射线在 {@link NooseRules#PLACE_REACH} 内首先命中的任何方块，其底面（DOWN 面）下都能挂套绳，挂在射线命中的那一点
 * （所有者 2026-12-05：放置方式与包芯静力绳相同，钢芯可以插进射线撞到的任何方块，地图隐形墙除外；原先的灯笼规则会拒绝 Wathe 的列车
 * 天花板）；须位于 Wathe 游戏区域内、实体箱体无遮挡、下方有 {@link NooseRules#MIN_CLEARANCE} 的无碰撞空间可吊起一名玩家、与其他
 * 套绳的距离不小于 {@link NooseRules#MIN_SPACING}；放置者须是 ACTIVE 回合中可自由行动的存活参与者，且挂在场上的套绳少于
 * {@link NooseRules#MAX_ACTIVE_PER_OWNER} 个。被拒绝没有代价，并在动作栏说明原因。
 */
final class NoosePlacement {
    static final String PLACED_KEY = "message.sparkdlc.noose.placed";
    static final String BLOCKED_KEY = "message.sparkdlc.noose.blocked";
    static final String INVALID_SPOT_KEY = "message.sparkdlc.noose.invalid_spot";
    static final String NO_SUPPORT_KEY = "message.sparkdlc.noose.no_support";
    static final String NO_ROOM_KEY = "message.sparkdlc.noose.no_room";
    static final String LIMIT_KEY = "message.sparkdlc.noose.limit";

    /** Half-width of the column that must stay free under the block (a player's 0.6 width). / 方块下方须保持空旷的柱体半宽。 */
    private static final double CLEARANCE_HALF_WIDTH = 0.3D;

    private NoosePlacement() {
    }

    static ActionResult place(ServerPlayerEntity placer, ItemUsageContext context) {
        ItemStack stack = context.getStack();
        if (!(stack.getItem() instanceof NooseItem)) {
            return ActionResult.PASS;
        }
        if (!NooseTargeting.mayPlace(placer)) {
            actionBar(placer, BLOCKED_KEY);
            return ActionResult.FAIL;
        }
        ServerWorld world = placer.getServerWorld();
        BlockPos support = context.getBlockPos();
        Vec3d face = context.getSide() == Direction.DOWN ? sightedFace(world, placer, context.getHitPos(), support)
                : null;
        if (face == null) {
            actionBar(placer, INVALID_SPOT_KEY);
            return ActionResult.FAIL;
        }
        Vec3d position = hangPosition(face);
        String problem = hangSpotProblem(world, support, position);
        if (problem != null) {
            actionBar(placer, problem);
            return ActionResult.FAIL;
        }
        if (activeCount(world.getServer(), placer.getUuid()) >= NooseRules.MAX_ACTIVE_PER_OWNER) {
            actionBar(placer, LIMIT_KEY);
            return ActionResult.FAIL;
        }
        if (hang(world, placer, support, position) == null) {
            return ActionResult.FAIL;
        }
        stack.decrementUnlessCreative(1, placer);
        actionBar(placer, PLACED_KEY);
        return ActionResult.CONSUME;
    }

    /**
     * Where the knot of a noose stands when its rope is tied at {@code faceHit}, a point on a block's underside: the
     * knot's top face against that point (the static rope's anchor is the struck point too).
     * 绳子系在 {@code faceHit}（方块底面上的一点）时套绳绳结所在的位置：绳结顶面贴住该点（包芯静力绳的锚点同样是撞击点）。
     */
    static Vec3d hangPosition(Vec3d faceHit) {
        return new Vec3d(faceHit.x, faceHit.y - NooseRules.BOX_SIZE, faceHit.z);
    }

    /**
     * Shared by a direct placement and a thrown noose that lands ({@link NooseThrow}): spawns the noose at
     * {@code position} under {@code support}, owned by {@code placer} and bound to the current match, records the replay
     * item use and plays the knot sound. The caller has validated the spot, the placer and the cap. Null when the spawn
     * failed.
     * 直接放置与落地的投掷套绳（{@link NooseThrow}）共用：在 {@code support} 下方的 {@code position} 生成归属 {@code placer}、绑定当前
     * 对局的套绳，记录回放的物品使用并播放绳结音效。位置、放置者与上限已由调用方校验。生成失败时返回 null。
     */
    @Nullable
    static NooseEntity hang(ServerWorld world, ServerPlayerEntity placer, BlockPos support, Vec3d position) {
        NooseEntity noose = SparkDlcEntities.noose().create(world);
        if (noose == null) {
            return null;
        }
        noose.refreshPositionAndAngles(position.x, position.y, position.z, 0.0F, 0.0F);
        // The base class keeps owner and match id server-only; the self-check compares the match id every tick.
        // 基类只在服务端保存拥有者与对局 id；自检每刻比较对局 id。
        noose.setOwner(placer.getUuid(), SeekerTargeting.currentMatchId(world));
        // The support upkeep asks this very block. / 支撑检查询问的就是这个方块。
        noose.setSupport(support);
        if (!world.spawnEntity(noose)) {
            return null;
        }
        NooseReplay.recordPlaced(placer);
        world.playSound(null, position.x, position.y, position.z, SoundEvents.ENTITY_LEASH_KNOT_PLACE,
                SoundCategory.PLAYERS, 0.4F, 0.8F);
        return noose;
    }

    /**
     * Server replay of the client crosshair (the Seeker camera's rule): an OUTLINE ray from the eye through the
     * reported hit must first meet {@code support} on its DOWN face (so the eye is below it, and a modified client
     * cannot hang a noose on the far side of a floor), within {@link NooseRules#PLACE_REACH}. The point that ray struck
     * is where the rope is tied, never the reported one. Null when the ray meets anything else.
     * 服务端复现客户端准星（沿用搜寻者摄像头的规则）：从眼睛穿过上报命中点的 OUTLINE 射线必须首先命中 {@code support} 的 DOWN 面
     * （因此眼睛位于其下方，改过的客户端也无法把套绳挂到地板的另一侧），且在 {@link NooseRules#PLACE_REACH} 之内。绳子系在这条射线
     * 实际命中的点上，而不是上报的点。射线命中其他东西时返回 null。
     */
    @Nullable
    private static Vec3d sightedFace(ServerWorld world, ServerPlayerEntity placer, Vec3d hit, BlockPos support) {
        Vec3d eye = placer.getEyePos();
        BlockHitResult sight = world.raycast(new RaycastContext(eye, SeekerPlacementRules.sightProbeEnd(eye, hit),
                RaycastContext.ShapeType.OUTLINE, RaycastContext.FluidHandling.NONE, placer));
        if (sight.getType() != HitResult.Type.BLOCK || !sight.getBlockPos().equals(support)
                || sight.getSide() != Direction.DOWN
                || !SeekerPlacementRules.withinReach(eye, sight.getPos(), NooseRules.PLACE_REACH)) {
            return null;
        }
        return sight.getPos();
    }

    /** Whether {@link #hangSpotProblem} finds nothing. / {@link #hangSpotProblem} 是否没有发现问题。 */
    static boolean isValidHangSpot(ServerWorld world, BlockPos support, Vec3d position) {
        return hangSpotProblem(world, support, position) == null;
    }

    /**
     * The spot rules that hold for any noose, placed or thrown, as the refusal line of the first one broken (null when
     * none is): {@code support} holds it ({@link #holdsNoose}: any block but an invisible map wall, the static rope's
     * rule; owner 2026-12-05, the former lantern rule refused Wathe's train ceilings), else {@link #NO_SUPPORT_KEY};
     * {@link NooseRules#MIN_CLEARANCE} of collision-free room under the knot's top, else {@link #NO_ROOM_KEY}; the box
     * inside the play area and empty (no block, no other Seeker device) and no other noose within
     * {@link NooseRules#MIN_SPACING}, else {@link #INVALID_SPOT_KEY}. The placer's own reach and sight are a direct
     * placement's business only.
     * 任何套绳（放置或投掷）都要满足的位置规则，返回第一条未满足规则的拒绝提示键（全部满足时为 null）：{@code support} 能挂住它
     * （{@link #holdsNoose}：除地图隐形墙外的任何方块，沿用包芯静力绳的规则；所有者 2026-12-05，原先的灯笼规则会拒绝 Wathe 的列车
     * 天花板），否则为 {@link #NO_SUPPORT_KEY}；绳结顶面下方有 {@link NooseRules#MIN_CLEARANCE} 的无碰撞空间，否则为
     * {@link #NO_ROOM_KEY}；箱体位于游戏区域内且空旷（无方块、无其他搜寻者设备），{@link NooseRules#MIN_SPACING} 内没有其他套绳，
     * 否则为 {@link #INVALID_SPOT_KEY}。放置者的距离与视线只属于直接放置的规则。
     */
    @Nullable
    static String hangSpotProblem(ServerWorld world, BlockPos support, Vec3d position) {
        double top = position.y + NooseRules.BOX_SIZE;
        if (!holdsNoose(world, support, new Vec3d(position.x, top, position.z))) {
            return NO_SUPPORT_KEY;
        }
        Box clearance = new Box(position.x - CLEARANCE_HALF_WIDTH, top - NooseRules.MIN_CLEARANCE,
                position.z - CLEARANCE_HALF_WIDTH, position.x + CLEARANCE_HALF_WIDTH, top,
                position.z + CLEARANCE_HALF_WIDTH);
        if (!world.isSpaceEmpty(clearance.contract(SeekerPlacementRules.CONTACT_EPSILON))) {
            return NO_ROOM_KEY;
        }
        double half = NooseRules.BOX_SIZE / 2.0D;
        Box box = new Box(position.x - half, position.y, position.z - half,
                position.x + half, position.y + NooseRules.BOX_SIZE, position.z + half);
        Box playArea = MapVariablesWorldComponent.KEY.get(world).getPlayArea();
        if (!SeekerPlacementRules.withinPlayArea(playArea, box.getCenter())
                || !world.isSpaceEmpty(box.contract(SeekerPlacementRules.CONTACT_EPSILON))
                || !world.getEntitiesByClass(SeekerDeviceEntity.class, box, Entity::isAlive).isEmpty()) {
            return INVALID_SPOT_KEY;
        }
        double spacing = NooseRules.MIN_SPACING;
        boolean crowded = !world.getEntitiesByClass(NooseEntity.class, box.expand(spacing),
                other -> other.isAlive() && other.getPos().squaredDistanceTo(position) < spacing * spacing).isEmpty();
        return crowded ? INVALID_SPOT_KEY : null;
    }

    /**
     * Whether {@code support} holds a noose whose knot's top is at {@code knotTop} (owner 2026-12-05, placed like the
     * static rope): any block but air and an invisible map wall ({@code StaticRopeEntity.isMapWall}, the very test the
     * static rope's core makes), with no face-shape test at all, as long as its shape (outline or collision, the
     * placement ray and the throw's ray use one each) still reaches the knot's top. At placement the ray struck that
     * shape there, so only the map wall can refuse; the upkeep asks it again every
     * {@link NooseRules#SUPPORT_CHECK_INTERVAL_TICKS} ({@code NooseService}), so a noose falls when its block is gone or
     * no longer reaches the knot (an opened trapdoor).
     * {@code support} 能否挂住绳结顶面位于 {@code knotTop} 的套绳（所有者 2026-12-05，放置方式与包芯静力绳相同）：除空气与地图隐形墙
     * （{@code StaticRopeEntity.isMapWall}，即静力绳钢芯所做的同一判断）外的任何方块，完全不检查面的形状，只要其形状（轮廓或碰撞，
     * 放置射线与投掷射线各用其一）仍触及绳结顶面。放置时射线正是在那里撞到该形状，因此只有地图隐形墙会被拒绝；之后每
     * {@link NooseRules#SUPPORT_CHECK_INTERVAL_TICKS}（{@code NooseService}）再询问一次，方块消失或不再触及绳结（打开的活板门）时套绳
     * 随之掉落。
     */
    static boolean holdsNoose(World world, BlockPos support, Vec3d knotTop) {
        BlockState state = world.getBlockState(support);
        if (state.isAir() || StaticRopeEntity.isMapWall(state)) {
            return false;
        }
        double probe = NooseRules.SUPPORT_PROBE;
        Box local = new Box(knotTop.x - probe, knotTop.y - probe, knotTop.z - probe,
                knotTop.x + probe, knotTop.y + probe, knotTop.z + probe)
                .offset(-support.getX(), -support.getY(), -support.getZ());
        return reaches(state.getOutlineShape(world, support), local)
                || reaches(state.getCollisionShape(world, support), local);
    }

    private static boolean reaches(VoxelShape shape, Box local) {
        for (Box part : shape.getBoundingBoxes()) {
            if (part.intersects(local)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Nooses of {@code owner} still armed or holding a living victim, in every world: a noose holding a corpse is
     * spent and no longer counts toward {@link NooseRules#MAX_ACTIVE_PER_OWNER}.
     * 该放置者在所有世界中仍处于待触发或吊着活人的套绳数：吊着尸体的套绳已用尽，不再计入 {@link NooseRules#MAX_ACTIVE_PER_OWNER}。
     */
    static int activeCount(MinecraftServer server, UUID owner) {
        int count = 0;
        for (ServerWorld world : server.getWorlds()) {
            count += world.getEntitiesByType(TypeFilter.instanceOf(NooseEntity.class),
                    noose -> !noose.isRemoved() && noose.isOwnedBy(owner) && !noose.holdsCorpse()).size();
        }
        return count;
    }

    private static void actionBar(ServerPlayerEntity player, String key) {
        player.sendMessage(Text.translatable(key), true);
    }
}
