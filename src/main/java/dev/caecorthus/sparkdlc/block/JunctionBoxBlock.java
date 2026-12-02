package dev.caecorthus.sparkdlc.block;

import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.sabotage.JunctionBoxCircuit;
import dev.caecorthus.sparkdlc.sabotage.JunctionBoxService;
import dev.caecorthus.sparkdlc.sabotage.JunctionBoxState;
import dev.caecorthus.sparkdlc.sabotage.SabotageAccess;
import dev.caecorthus.sparkdlc.sabotage.SabotageType;
import com.mojang.serialization.MapCodec;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.HorizontalFacingBlock;
import net.minecraft.block.ShapeContext;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.EnumProperty;
import net.minecraft.util.Hand;
import net.minecraft.util.ItemActionResult;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.BlockView;
import net.minecraft.world.World;
import org.agmas.noellesroles.ModItems;
import org.jetbrains.annotations.Nullable;

import java.util.Map;

/**
 * Junction box: killers pry it open with a lockpick, then hack it with the tablet to unlock its sabotage for the team.
 * Its configured sabotage and its round look are blockstate, so the reset template carries the configuration and
 * clients see the look without packets.
 * 接线箱：杀手先用开锁器撬开，再用平板入侵，为全队解锁其对应的破坏。配置的破坏类型与本局外观都在方块状态里，
 * 因此重置模板会带上配置，客户端也无需数据包就能看到外观。
 *
 * <p>The consume/pass decision is made from facts both sides share (the held item, the box look and the actor's own
 * owner-synced identity), so a tablet click that is not a hack falls through to opening the tablet on both sides.
 * 消耗/放行的判断只用两端都知道的事实（手持物品、箱子外观、本人同步的身份），所以不是入侵的平板点击在两端都会落到打开平板。</p>
 */
public final class JunctionBoxBlock extends HorizontalFacingBlock {
    public static final MapCodec<JunctionBoxBlock> CODEC = createCodec(JunctionBoxBlock::new);
    public static final EnumProperty<JunctionBoxState> STATE = EnumProperty.of("state", JunctionBoxState.class);
    public static final EnumProperty<JunctionBoxCircuit> SABOTAGE = EnumProperty.of("sabotage", JunctionBoxCircuit.class);
    private static final Map<Direction, VoxelShape> SHAPES = WallMountedShapes.build(
            new double[]{3, 3, 12, 13, 13, 16}
    );

    public JunctionBoxBlock(Settings settings) {
        super(settings);
        setDefaultState(getStateManager().getDefaultState()
                .with(FACING, Direction.NORTH)
                .with(STATE, JunctionBoxState.CLOSED)
                .with(SABOTAGE, JunctionBoxCircuit.LIGHTS));
    }

    /** The sabotage this box unlocks, or null for a decorative box. / 该箱子解锁的破坏；装饰用箱子为 null。 */
    public static @Nullable SabotageType typeOf(BlockState state) {
        return state.get(SABOTAGE).type();
    }

    @Override
    protected MapCodec<? extends HorizontalFacingBlock> getCodec() {
        return CODEC;
    }

    @Override
    protected void appendProperties(StateManager.Builder<Block, BlockState> builder) {
        builder.add(FACING, STATE, SABOTAGE);
    }

    @Override
    public BlockState getPlacementState(ItemPlacementContext ctx) {
        Direction side = ctx.getSide();
        Direction facing = side.getAxis().isHorizontal() ? side : ctx.getHorizontalPlayerFacing().getOpposite();
        return getDefaultState().with(FACING, facing);
    }

    @Override
    protected VoxelShape getOutlineShape(BlockState state, BlockView world, BlockPos pos, ShapeContext context) {
        return SHAPES.get(state.get(FACING));
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockView world, BlockPos pos, ShapeContext context) {
        return SHAPES.get(state.get(FACING));
    }

    @Override
    protected ItemActionResult onUseWithItem(ItemStack stack, BlockState state, World world, BlockPos pos,
                                            PlayerEntity player, Hand hand, BlockHitResult hit) {
        if (hand != Hand.MAIN_HAND) {
            return ItemActionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (stack.isOf(SparkDlcItems.circuitConfigurator())) {
            // Straight to the configurator's useOnBlock. / 直接交给配置器的 useOnBlock。
            return ItemActionResult.SKIP_DEFAULT_BLOCK_INTERACTION;
        }
        Interaction interaction = interactionFor(stack, state, player);
        if (interaction == Interaction.NONE) {
            return ItemActionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (!world.isClient() && player instanceof ServerPlayerEntity serverPlayer) {
            switch (interaction) {
                case PRY -> JunctionBoxService.onPry(serverPlayer, pos, state);
                case HACK -> JunctionBoxService.onHack(serverPlayer, pos, state);
                case REPAIR -> JunctionBoxService.onRepair(serverPlayer, pos, state);
                default -> {
                }
            }
        }
        // CONSUME on both sides: no arm swing per heartbeat; the server swings while prying. / 两端都 CONSUME：心跳不挥手；撬的时候由服务端挥手。
        return ItemActionResult.CONSUME;
    }

    private enum Interaction { NONE, PRY, HACK, REPAIR }

    private static Interaction interactionFor(ItemStack stack, BlockState state, PlayerEntity player) {
        if (JunctionBoxService.isPryTool(stack)) {
            // Always consumed so a lockpick never falls through; the server explains a refusal. / 总是消耗，开锁器不会落到别处；拒绝原因由服务端说明。
            return Interaction.PRY;
        }
        if (stack.isOf(ModItems.REPAIR_TOOL)) {
            return Interaction.REPAIR;
        }
        // Hacking is the sabotage page's ability, not the tablet's (owner 2026-12-02: every player carries a tablet):
        // only its holders' click on a pried box is a hack, on both sides (the identity is owner-synced); anybody
        // else's falls through and opens the tablet. The server checks the rest and explains a refusal.
        // 入侵是破坏页的能力，而不是平板的（所有者 2026-12-02：人人都带着平板）：只有拥有破坏页的人点击已撬开的箱子才算入侵，
        // 双端一致（身份会同步给本人）；其他人的点击会落到平板自己的界面。其余条件由服务端检查并说明拒绝原因。
        if (stack.isOf(SparkDlcItems.tablet())
                && state.get(STATE) == JunctionBoxState.BROKEN
                && SabotageAccess.hasSabotageIdentity(player)) {
            return Interaction.HACK;
        }
        return Interaction.NONE;
    }
}
