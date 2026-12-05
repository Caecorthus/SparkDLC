package dev.caecorthus.sparkdlc.item.noose;

import dev.caecorthus.sparkdlc.SparkDlcEntities;
import dev.caecorthus.sparkdlc.role.civilian.seeker.SeekerTargeting;
import dev.caecorthus.sparkdlc.role.civilian.seeker.device.SeekerDeviceEntity;
import dev.caecorthus.sparkdlc.role.civilian.seeker.device.SeekerPlacementRules;
import dev.doctor4t.wathe.cca.MapVariablesWorldComponent;
import net.minecraft.block.Block;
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
import net.minecraft.world.RaycastContext;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * Server-authoritative Noose placement, validated like the Seeker camera ({@code SeekerDeviceService.placeCamera}):
 * the client only reports the clicked face. A noose hangs only from the underside (DOWN face) of a block a lantern
 * could hang from, clicked within {@link NooseRules#PLACE_REACH} from below, with the server's OUTLINE ray from the eye
 * meeting that very face first, inside the Wathe play area, in an empty box, over {@link NooseRules#MIN_CLEARANCE} of
 * collision-free room for a hanged player, no closer than {@link NooseRules#MIN_SPACING} to another noose, by a free,
 * living round participant of an ACTIVE round who has fewer than {@link NooseRules#MAX_ACTIVE_PER_OWNER} nooses
 * hanging. A refusal costs nothing and says why on the action bar.
 * 服务端权威的套绳放置，校验方式与搜寻者摄像头相同（{@code SeekerDeviceService.placeCamera}）：客户端只上报点击的面。套绳只能挂在
 * 能挂灯笼的方块的底面（DOWN 面）下，须在 {@link NooseRules#PLACE_REACH} 内从下方点击，服务端从眼睛发出的 OUTLINE 射线必须首先
 * 命中该面；须位于 Wathe 游戏区域内、实体箱体无遮挡、下方有 {@link NooseRules#MIN_CLEARANCE} 的无碰撞空间可吊起一名玩家、与其他套绳的
 * 距离不小于 {@link NooseRules#MIN_SPACING}；放置者须是 ACTIVE 回合中可自由行动的存活参与者，且挂在场上的套绳少于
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
        Direction face = context.getSide();
        Vec3d position = hangPosition(support);
        String problem = face != Direction.DOWN ? INVALID_SPOT_KEY
                : spotProblem(world, placer, context.getHitPos(), support, position);
        if (problem != null) {
            actionBar(placer, problem);
            return ActionResult.FAIL;
        }
        if (activeCount(world.getServer(), placer.getUuid()) >= NooseRules.MAX_ACTIVE_PER_OWNER) {
            actionBar(placer, LIMIT_KEY);
            return ActionResult.FAIL;
        }
        if (hang(world, placer, position) == null) {
            return ActionResult.FAIL;
        }
        stack.decrementUnlessCreative(1, placer);
        actionBar(placer, PLACED_KEY);
        return ActionResult.CONSUME;
    }

    /** Where the knot of a noose hung under {@code support} stands. / 挂在 {@code support} 下方的套绳绳结所在位置。 */
    static Vec3d hangPosition(BlockPos support) {
        return new Vec3d(support.getX() + 0.5D, NooseRules.entityY(support.getY()), support.getZ() + 0.5D);
    }

    /**
     * Shared by a direct placement and a thrown noose that lands ({@link NooseThrow}): spawns the noose at
     * {@code position} owned by {@code placer} and bound to the current match, records the replay item use and plays
     * the knot sound. The caller has validated the spot, the placer and the cap. Null when the spawn failed.
     * 直接放置与落地的投掷套绳（{@link NooseThrow}）共用：在 {@code position} 生成归属 {@code placer}、绑定当前对局的套绳，记录回放的
     * 物品使用并播放绳结音效。位置、放置者与上限已由调用方校验。生成失败时返回 null。
     */
    @Nullable
    static NooseEntity hang(ServerWorld world, ServerPlayerEntity placer, Vec3d position) {
        NooseEntity noose = SparkDlcEntities.noose().create(world);
        if (noose == null) {
            return null;
        }
        noose.refreshPositionAndAngles(position.x, position.y, position.z, 0.0F, 0.0F);
        // The base class keeps owner and match id server-only; the self-check compares the match id every tick.
        // 基类只在服务端保存拥有者与对局 id；自检每刻比较对局 id。
        noose.setOwner(placer.getUuid(), SeekerTargeting.currentMatchId(world));
        if (!world.spawnEntity(noose)) {
            return null;
        }
        NooseReplay.recordPlaced(placer);
        world.playSound(null, position.x, position.y, position.z, SoundEvents.ENTITY_LEASH_KNOT_PLACE,
                SoundCategory.PLAYERS, 0.4F, 0.8F);
        return noose;
    }

    /**
     * Every geometric rule of a directly placed spot, the face already known to be DOWN: the placer's reach and sight
     * of the face, then {@link #hangSpotProblem}. The refusal line naming the first rule broken, or null.
     * 直接放置位置的全部几何规则（已确认点击面为 DOWN）：放置者的距离与对该面的视线，再加 {@link #hangSpotProblem}。返回指出
     * 第一条未满足规则的拒绝提示键，全部满足时为 null。
     */
    @Nullable
    private static String spotProblem(ServerWorld world, ServerPlayerEntity placer, Vec3d hit, BlockPos support,
                                      Vec3d position) {
        Vec3d eye = placer.getEyePos();
        if (!SeekerPlacementRules.withinReach(eye, hit, NooseRules.PLACE_REACH)
                || !SeekerPlacementRules.isOutwardOf(eye, support, Direction.DOWN)
                || !seesFace(world, placer, eye, hit, support)) {
            return INVALID_SPOT_KEY;
        }
        return hangSpotProblem(world, support, position);
    }

    /** Whether {@link #hangSpotProblem} finds nothing. / {@link #hangSpotProblem} 是否没有发现问题。 */
    static boolean isValidHangSpot(ServerWorld world, BlockPos support, Vec3d position) {
        return hangSpotProblem(world, support, position) == null;
    }

    /**
     * The spot rules that hold for any noose, placed or thrown, as the refusal line of the first one broken (null when
     * none is): {@code support}'s underside holds a lantern (vanilla's hanging-lantern rule: its bottom face covers a
     * small square at the centre; owner fix 2026-12-04, train ceilings are rarely full blocks), else
     * {@link #NO_SUPPORT_KEY}; {@link NooseRules#MIN_CLEARANCE} of collision-free room under the block, else
     * {@link #NO_ROOM_KEY}; the box inside the play area and empty (no block, no other Seeker device) and no other
     * noose within {@link NooseRules#MIN_SPACING}, else {@link #INVALID_SPOT_KEY}. The placer's own reach and sight are
     * a direct placement's business only.
     * 任何套绳（放置或投掷）都要满足的位置规则，返回第一条未满足规则的拒绝提示键（全部满足时为 null）：{@code support} 的底面能挂灯笼
     * （原版悬挂灯笼的规则：其底面覆盖中心的一小块方形；所有者修正 2026-12-04，列车天花板很少是完整方块），否则为
     * {@link #NO_SUPPORT_KEY}；方块下方有 {@link NooseRules#MIN_CLEARANCE} 的无碰撞空间，否则为 {@link #NO_ROOM_KEY}；箱体位于游戏区域内
     * 且空旷（无方块、无其他搜寻者设备），{@link NooseRules#MIN_SPACING} 内没有其他套绳，否则为 {@link #INVALID_SPOT_KEY}。放置者的
     * 距离与视线只属于直接放置的规则。
     */
    @Nullable
    static String hangSpotProblem(ServerWorld world, BlockPos support, Vec3d position) {
        if (!holdsNoose(world, support)) {
            return NO_SUPPORT_KEY;
        }
        Box clearance = new Box(position.x - CLEARANCE_HALF_WIDTH, support.getY() - NooseRules.MIN_CLEARANCE,
                position.z - CLEARANCE_HALF_WIDTH, position.x + CLEARANCE_HALF_WIDTH, support.getY(),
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
     * Whether a noose can hang from {@code support}'s underside: vanilla's hanging-lantern rule. Asked when it is hung
     * and every {@link NooseRules#SUPPORT_CHECK_INTERVAL_TICKS} after ({@code NooseService}), so a noose stays up exactly
     * where it could be hung.
     * 套绳能否挂在 {@code support} 的底面下：原版悬挂灯笼的规则。挂上时以及之后每 {@link NooseRules#SUPPORT_CHECK_INTERVAL_TICKS}
     * （{@code NooseService}）都会询问，因此套绳恰好能在可以挂上的地方保持悬挂。
     */
    static boolean holdsNoose(World world, BlockPos support) {
        return Block.sideCoversSmallSquare(world, support, Direction.DOWN);
    }

    /**
     * Server replay of the client crosshair (the Seeker camera's rule): an OUTLINE ray from the eye through the
     * reported hit must first meet {@code support} on its DOWN face, so a modified client cannot hang a noose on the
     * far side of a floor.
     * 服务端复现客户端准星（沿用搜寻者摄像头的规则）：从眼睛穿过上报命中点的 OUTLINE 射线必须首先命中 {@code support} 的 DOWN 面，
     * 防止改过的客户端把套绳挂到地板的另一侧。
     */
    private static boolean seesFace(ServerWorld world, ServerPlayerEntity placer, Vec3d eye, Vec3d hit,
                                    BlockPos support) {
        BlockHitResult sight = world.raycast(new RaycastContext(eye, SeekerPlacementRules.sightProbeEnd(eye, hit),
                RaycastContext.ShapeType.OUTLINE, RaycastContext.FluidHandling.NONE, placer));
        return sight.getType() == HitResult.Type.BLOCK && sight.getBlockPos().equals(support)
                && sight.getSide() == Direction.DOWN;
    }

    /** Live nooses of {@code owner} in every world. / 该放置者在所有世界中存活的套绳数。 */
    static int activeCount(MinecraftServer server, UUID owner) {
        int count = 0;
        for (ServerWorld world : server.getWorlds()) {
            count += world.getEntitiesByType(TypeFilter.instanceOf(NooseEntity.class),
                    noose -> !noose.isRemoved() && noose.isOwnedBy(owner)).size();
        }
        return count;
    }

    private static void actionBar(ServerPlayerEntity player, String key) {
        player.sendMessage(Text.translatable(key), true);
    }
}
