package dev.caecorthus.sparkdlc.block.teleport;

import dev.caecorthus.sparkdlc.SparkDlcBlocks;
import dev.caecorthus.sparkdlc.role.civilian.decreemage.DecreeEntryGates;
import dev.caecorthus.sparkdlc.role.civilian.engineer.EngineerStunnedPlayerComponent;
import dev.caecorthus.sparkdlc.timestop.api.TimeStops;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.block.BlockState;
import net.minecraft.block.ShapeContext;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.NbtComponent;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * Teleport pads at work, server side.
 * <p>
 * Every server tick each player standing on a linked pad is moved on top of the linked block: a landing (one way) or
 * another pad (both ways, each pad of the pair holds the other). Both ends may be covered by one layer, with the
 * destination height determined by the collision surface under the player's feet. A player who has
 * just arrived on a pad does not go back until they have stepped off it. Spectators, riders, players in the air and
 * creative-mode players who sneak (so that map makers can work on a pad) are left alone. A link whose target is no
 * longer a teleport block does nothing. The player keeps facing the way they faced. A pad can announce its use: then
 * every player in the world reads "Someone teleported" above the hotbar, as the old command-block teleporters of the
 * converted maps told everyone.
 * <p>
 * The teleport linker joins two blocks: a creative-mode operator right-clicks one, then the other. A pad and a landing
 * make a one-way link, two pads a two-way one, two landings nothing. Sneak-right-clicking a pad unlinks it; relinking
 * or unlinking one end of a two-way pair also clears the other end. The first block chosen is kept on the linker item.
 * Left-clicking a pad switches its announcement on or off.
 * <p>
 * 传送点的服务端运行。
 * <p>
 * 每个服务器刻，站在已绑定传送点上的玩家会被移到绑定方块的上方：绑定的是落点则为单向，绑定另一个传送点则为双向（一对传送点
 * 互相保存对方）。两端都可以覆盖一层方块，玩家会落在目标上方覆盖物的实际碰撞面上。刚到达某个传送点的
 * 玩家要先离开它，才会再次被传送回去。旁观者、乘坐载具者、悬空的玩家以及潜行的创造模式玩家（便于地图作者在传送点上施工）不会
 * 被传送。目标已不是传送方块的绑定不起作用。玩家保持原来的朝向。传送点可以开启传送提示：开启后本世界的所有玩家都会在快捷栏上方
 * 看到“有人进行了传送”，与转换前地图里命令方块传送器告知全场的做法相同。
 * <p>
 * 传送绑定器把两个方块绑在一起：创造模式管理员先右键一个，再右键另一个。传送点与落点为单向绑定，两个传送点为双向绑定，两个落点
 * 无法绑定。潜行右键传送点解除其绑定；重新绑定或解除双向配对的一端时，另一端也一并清除。先选中的方块记录在绑定器物品上。
 * 左键传送点开关它的传送提示。
 */
public final class TeleportPadService {
    private static final String SELECTION_KEY = "sparkdlc_teleport_selection";
    private static final String NOTICE = "message.sparkdlc.teleport_linker.";
    /** Sample just below the feet so even a carpet counts as one layer. / 贴近脚底取格，地毯也算一层。 */
    private static final double STAND_DEPTH = 1.0E-5;

    /** The pad each player last arrived on, until they step off it. / 每名玩家最近到达的传送点，直到其离开为止。 */
    private static final Map<ServerPlayerEntity, Arrival> ARRIVALS = new WeakHashMap<>();

    private TeleportPadService() {
    }

    private record Arrival(RegistryKey<World> world, BlockPos pos) {
    }

    private record Selection(RegistryKey<World> world, BlockPos pos) {
    }

    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
                step(player);
            }
        });
    }

    public static boolean isTeleportBlock(BlockState state) {
        return state.isOf(SparkDlcBlocks.teleportPad()) || state.isOf(SparkDlcBlocks.teleportLanding());
    }

    /** The same people who edit vending machines: creative-mode operators. / 与编辑售货机的人相同：创造模式管理员。 */
    public static boolean mayLink(PlayerEntity player) {
        return player.isCreativeLevelTwoOp();
    }

    /**
     * One player's check of one tick: teleports them when they stand on a linked pad. Returns whether they moved.
     * 一名玩家在一刻内的检查：站在已绑定的传送点上时传送。返回是否传送了。
     */
    public static boolean step(ServerPlayerEntity player) {
        ServerWorld world = player.getServerWorld();
        BlockPos standing = BlockPos.ofFloored(player.getX(), player.getY() - STAND_DEPTH, player.getZ());
        Arrival arrival = ARRIVALS.get(player);
        if (arrival != null) {
            if (arrival.world().equals(world.getRegistryKey())
                    && (arrival.pos().equals(standing) || arrival.pos().equals(standing.down()))) {
                return false;
            }
            ARRIVALS.remove(player);
        }
        if (player.isSpectator() || player.hasVehicle() || player.isSleeping() || !player.isOnGround()
                || (player.isCreative() && player.isSneaking())) {
            return false;
        }
        // A position lock (an Engineer capture, a time stop) pulls the player back each tick: moving them would only
        // start a teleport loop. / 位置锁（工程师捕捉、时停）每刻把玩家拉回原处：传送只会形成来回循环。
        if (EngineerStunnedPlayerComponent.KEY.get(player).isStunned() || TimeStops.isFrozen(player)) {
            return false;
        }
        // A pad or landing directly underfoot takes precedence over a buried pad.
        // 脚下的传送点或落点优先，普通地板下再检查一格。
        BlockState surface = world.getBlockState(standing);
        if (!isTeleportBlock(surface)) {
            standing = standing.down();
            surface = world.getBlockState(standing);
        }
        if (!surface.isOf(SparkDlcBlocks.teleportPad())
                || !(world.getBlockEntity(standing) instanceof TeleportPadBlockEntity pad)) {
            return false;
        }
        BlockPos target = pad.target();
        BlockState targetState = target == null ? null : world.getBlockState(target);
        if (targetState == null || !isTeleportBlock(targetState)) {
            return false;
        }
        // A pad target must still point back: a pad rebuilt at the partner's place, or re-paired elsewhere, is no
        // partner. / 目标是传送点时必须仍指回这里：在配对位置重建、或已与别处配对的传送点不再是配对。
        if (targetState.isOf(SparkDlcBlocks.teleportPad())
                && !(world.getBlockEntity(target) instanceof TeleportPadBlockEntity partner && standing.equals(partner.target()))) {
            return false;
        }
        // Only the first layer can raise the arrival. Check the entire body again at the actual surface height.
        // 只按目标正上方一格的碰撞面抬高落脚位置，再检查全身空间。
        BlockPos cover = target.up();
        double x = target.getX() + 0.5, z = target.getZ() + 0.5;
        var box = player.getBoundingBox().offset(x - player.getX(), cover.getY() - player.getY(), z - player.getZ());
        var shape = world.getBlockState(cover).getCollisionShape(world, cover, ShapeContext.of(player));
        double lift = 0.0;
        for (var part : shape.getBoundingBoxes()) {
            if (part.offset(cover).intersects(box)) lift = Math.max(lift, part.maxY);
        }
        if (lift > 1.0) return false;
        box = box.offset(0, lift, 0);
        if (!world.getWorldBorder().contains(box) || !world.isSpaceEmpty(player, box)) {
            return false;
        }
        // Decree Mage 禁止传送 binds walking onto a pad too. / 律令法师“禁止传送”同样约束走上传送点。
        if (DecreeEntryGates.blocksTeleportOf(player)) {
            return false;
        }
        player.teleport(world, x, cover.getY() + lift, z, player.getYaw(), player.getPitch());
        player.onLanding();
        ARRIVALS.put(player, new Arrival(world.getRegistryKey(), target));
        if (pad.announces()) {
            Text notice = Text.translatable("message.sparkdlc.teleport_pad.announce");
            for (ServerPlayerEntity listener : world.getPlayers()) {
                listener.sendMessage(notice, true);
            }
        }
        return true;
    }

    /**
     * Server: a left-click of the linker on a pad switches its announcement on or off.
     * 服务端：绑定器左键传送点，开关它的传送提示。
     */
    public static void toggleAnnouncement(ServerPlayerEntity player, ServerWorld world, BlockPos pos) {
        if (!mayLink(player)) {
            notice(player, "no_permission");
            return;
        }
        if (world.getBlockEntity(pos) instanceof TeleportPadBlockEntity pad) {
            pad.setAnnounce(!pad.announces());
            notice(player, pad.announces() ? "announce_on" : "announce_off", coords(pos));
        }
    }

    /** Server: one right-click of the linker on a teleport block. / 服务端：绑定器对传送方块的一次右键。 */
    public static void useLinker(ServerPlayerEntity player, ItemStack stack, ServerWorld world, BlockPos clicked) {
        if (!mayLink(player)) {
            notice(player, "no_permission");
            return;
        }
        boolean clickedPad = world.getBlockState(clicked).isOf(SparkDlcBlocks.teleportPad());
        if (player.isSneaking()) {
            unlink(player, world, clicked, clickedPad);
            return;
        }
        Selection first = selection(stack);
        if (first == null) {
            select(stack, world, clicked);
            BlockPos current = world.getBlockEntity(clicked) instanceof TeleportPadBlockEntity pad ? pad.target() : null;
            if (!clickedPad) {
                notice(player, "selected_landing", coords(clicked));
            } else if (current == null) {
                notice(player, "selected_pad", coords(clicked));
            } else {
                notice(player, "selected_pad_linked", coords(clicked), coords(current));
            }
            return;
        }
        forget(stack);
        if (!first.world().equals(world.getRegistryKey())) {
            notice(player, "other_world");
            return;
        }
        if (first.pos().equals(clicked)) {
            notice(player, "cancelled");
            return;
        }
        BlockState firstState = world.getBlockState(first.pos());
        if (!isTeleportBlock(firstState)) {
            notice(player, "first_missing");
            return;
        }
        boolean firstPad = firstState.isOf(SparkDlcBlocks.teleportPad());
        if (firstPad && clickedPad) {
            link(world, first.pos(), clicked);
            link(world, clicked, first.pos());
            notice(player, "linked_both", coords(first.pos()), coords(clicked));
        } else if (firstPad || clickedPad) {
            BlockPos padPos = firstPad ? first.pos() : clicked;
            BlockPos landing = firstPad ? clicked : first.pos();
            link(world, padPos, landing);
            notice(player, "linked_one_way", coords(padPos), coords(landing));
        } else {
            notice(player, "two_landings");
        }
    }

    /** Server: sneak-use in the air drops the linker's first choice. / 服务端：潜行对空气使用时放弃绑定器的首个选择。 */
    public static void dropSelection(ServerPlayerEntity player, ItemStack stack) {
        forget(stack);
        notice(player, "cancelled");
    }

    public static boolean hasSelection(ItemStack stack) {
        return stack.getOrDefault(DataComponentTypes.CUSTOM_DATA, NbtComponent.DEFAULT).contains(SELECTION_KEY);
    }

    /** The block the linker chose first, for its tooltip, or null. / 绑定器先选中的方块，供物品提示使用；没有则为 null。 */
    @Nullable
    public static BlockPos selectedPos(ItemStack stack) {
        Selection selection = selection(stack);
        return selection == null ? null : selection.pos();
    }

    public static Text coords(BlockPos pos) {
        return Text.literal(pos.getX() + ", " + pos.getY() + ", " + pos.getZ());
    }

    private static void unlink(ServerPlayerEntity player, ServerWorld world, BlockPos clicked, boolean clickedPad) {
        if (!clickedPad) {
            notice(player, "landing_unlink");
            return;
        }
        if (!(world.getBlockEntity(clicked) instanceof TeleportPadBlockEntity pad) || pad.target() == null) {
            notice(player, "not_linked");
            return;
        }
        detachPartner(world, clicked, pad.target());
        pad.setTarget(null);
        notice(player, "unlinked", coords(clicked));
    }

    private static void link(ServerWorld world, BlockPos padPos, BlockPos target) {
        if (world.getBlockEntity(padPos) instanceof TeleportPadBlockEntity pad) {
            BlockPos previous = pad.target();
            if (previous != null && !previous.equals(target)) {
                detachPartner(world, padPos, previous);
            }
            pad.setTarget(target);
        }
    }

    /** A pad that pointed back at {@code padPos}, the other end of a two-way pair, loses its link too. / 指回 {@code padPos} 的传送点（双向配对的另一端）也一并解除绑定。 */
    private static void detachPartner(ServerWorld world, BlockPos padPos, BlockPos partnerPos) {
        if (world.getBlockEntity(partnerPos) instanceof TeleportPadBlockEntity partner && padPos.equals(partner.target())) {
            partner.setTarget(null);
        }
    }

    @Nullable
    private static Selection selection(ItemStack stack) {
        NbtComponent data = stack.getOrDefault(DataComponentTypes.CUSTOM_DATA, NbtComponent.DEFAULT);
        if (!data.contains(SELECTION_KEY)) {
            return null;
        }
        NbtCompound tag = data.copyNbt().getCompound(SELECTION_KEY);
        Identifier dimension = Identifier.tryParse(tag.getString("dimension"));
        if (dimension == null || !tag.contains("pos", NbtElement.LONG_TYPE)) {
            return null;
        }
        return new Selection(RegistryKey.of(RegistryKeys.WORLD, dimension), BlockPos.fromLong(tag.getLong("pos")));
    }

    private static void select(ItemStack stack, ServerWorld world, BlockPos pos) {
        NbtComponent.set(DataComponentTypes.CUSTOM_DATA, stack, nbt -> {
            NbtCompound tag = new NbtCompound();
            tag.putString("dimension", world.getRegistryKey().getValue().toString());
            tag.putLong("pos", pos.asLong());
            nbt.put(SELECTION_KEY, tag);
        });
    }

    private static void forget(ItemStack stack) {
        NbtComponent.set(DataComponentTypes.CUSTOM_DATA, stack, nbt -> nbt.remove(SELECTION_KEY));
    }

    private static void notice(ServerPlayerEntity player, String key, Object... args) {
        player.sendMessage(Text.translatable(NOTICE + key, args), true);
    }
}
