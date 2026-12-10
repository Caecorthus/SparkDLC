package dev.caecorthus.sparkdlc.role.civilian.conductor;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.compat.noellesroles.NoellesSilenceBridge;
import dev.caecorthus.sparkdlc.compat.noellesroles.NoellesTaotieSeekerBridge;
import dev.caecorthus.sparkdlc.role.civilian.controlexpert.ControlExpertStun;
import dev.caecorthus.sparkdlc.role.witch.grandwitch.GrandWitchFearService;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.util.TickTime;
import dev.doctor4t.wathe.api.event.DoorInteraction;
import dev.doctor4t.wathe.api.event.ResetPlayer;
import dev.doctor4t.wathe.api.event.RoleAssigned;
import dev.doctor4t.wathe.block.DoorPartBlock;
import dev.doctor4t.wathe.block.SmallDoorBlock;
import dev.doctor4t.wathe.block.WatheButtonBlock;
import dev.doctor4t.wathe.block_entity.SmallDoorBlockEntity;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.MapVariablesWorldComponent;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.enums.DoubleBlockHalf;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.ChunkSectionPos;
import net.minecraft.world.World;
import net.minecraft.world.chunk.WorldChunk;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * The Conductor's door control (owner 2026-12-09; rules in {@link ConductorRules}). Three parts:
 * <ul>
 * <li>the request: {@code sparkdlc:conductor_door_control}, gated on the server, starts the 20 s world control
 * ({@link ConductorDoorControlComponent}) and the 120 s cooldown ({@link ConductorComponent});</li>
 * <li>the hold: every tick of the control, every Wathe door of the play area (room doors and steel train doors, both
 * leaves) that a crowbar has not broken is put where the mode wants it, through Wathe's own {@code toggleDoor}, which
 * asks neither key nor jam. That also undoes within a tick whatever no interaction hook sees (a Wathe button struck by
 * a projectile, {@code /wathe:updateDoors});</li>
 * <li>the lock: while a control runs, every use of a door block is refused for everyone, in a phase ahead of every
 * other listener: {@code UseBlockCallback} (a hand, a key, a lockpick, a crowbar, a repair tool, a door-side Wathe
 * button; on both sides, so the client predicts nothing) and Wathe's {@code DoorInteraction} (the callers that are no
 * player click: the Seeker's car, the Black Raven's crow).</li>
 * </ul>
 * Doors keep their key, their jam timer and their broken state: the control only moves them. Opened doors close by
 * Wathe's own 5 s timer once the control ends; closed doors stay closed.
 * 列车长的车门控制（所有者 2026-12-09；规则见 {@link ConductorRules}）。分三部分：
 * <ul>
 * <li>请求：{@code sparkdlc:conductor_door_control}，由服务端把关，开始 20 秒的世界级控制
 * （{@link ConductorDoorControlComponent}）与 120 秒冷却（{@link ConductorComponent}）；</li>
 * <li>按住：控制期间的每一刻，游玩区内每一扇没被撬棍破坏的 Wathe 门（房门与钢制车厢门，两扇门扇都算）都被摆到模式要求的状态，
 * 走 Wathe 自己的 {@code toggleDoor}，它不问钥匙也不问卡死。这也会在一刻之内撤销交互钩子看不到的改动（被投掷物砸中的 Wathe
 * 按钮、{@code /wathe:updateDoors}）；</li>
 * <li>上锁：控制期间，任何人对门方块的任何使用都被拒绝，所在阶段排在其他所有监听器之前：{@code UseBlockCallback}（空手、钥匙、
 * 开锁器、撬棍、维修工具、门边的 Wathe 按钮；两端都判，因此客户端不会预测）与 Wathe 的 {@code DoorInteraction}（不是玩家点击
 * 的调用方：搜寻者的小车、黑鸦的乌鸦）。</li>
 * </ul>
 * 门保留自己的钥匙、卡死计时与破坏状态：控制只是移动它们。控制结束后，打开的门按 Wathe 自己的 5 秒计时关上；关上的门保持关闭。
 */
public final class ConductorDoorControlService {
    /** Ordered before the default phase of both door events. / 在两个门事件上都排在默认阶段之前。 */
    public static final Identifier LOCK_PHASE = SparkDLC.id("conductor_door_control_lock");
    public static final String LOCKED_KEY = "message.sparkdlc.conductor.door_control.locked";
    private static boolean registered;

    private ConductorDoorControlService() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        PayloadTypeRegistry.playC2S().register(ConductorDoorControlC2SPacket.ID, ConductorDoorControlC2SPacket.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(ConductorDoorControlC2SPacket.ID,
                (payload, context) -> tryUse(context.player(), payload.open()));
        // The cooldown never follows a player into another round or another role; there is no opening cooldown.
        // 冷却不会跟着玩家进入下一局或另一个职业；没有开局冷却。
        RoleAssigned.EVENT.register((player, role) -> ConductorComponent.KEY.get(player).clear());
        ResetPlayer.EVENT.register(player -> ConductorComponent.KEY.get(player).clear());
        UseBlockCallback.EVENT.addPhaseOrdering(LOCK_PHASE, Event.DEFAULT_PHASE);
        UseBlockCallback.EVENT.register(LOCK_PHASE, (player, world, hand, hit) ->
                refusesUse(player, world, hit.getBlockPos()) ? ActionResult.FAIL : ActionResult.PASS);
        DoorInteraction.EVENT.addPhaseOrdering(LOCK_PHASE, Event.DEFAULT_PHASE);
        DoorInteraction.EVENT.register(LOCK_PHASE, context -> {
            PlayerEntity player = context.getPlayer();
            return ConductorRules.blocksInteraction(mode(context.getWorld()), player != null && player.isCreative())
                    ? DoorInteraction.DoorInteractionResult.DENY : DoorInteraction.DoorInteractionResult.PASS;
        });
        ConductorReplay.register();
    }

    /** The world's running control, {@code NONE} when there is none. / 世界里进行中的控制，没有时为 NONE。 */
    public static ConductorRules.DoorMode mode(@Nullable World world) {
        return world == null ? ConductorRules.DoorMode.NONE : ConductorDoorControlComponent.KEY.get(world).mode();
    }

    /**
     * Whether a control holds the doors now. For features that move a door with no interaction event (the Partygoer).
     * 此刻是否有控制按住车门。供不经交互事件就动门的功能使用（派对客）。
     */
    public static boolean locksDoors(@Nullable World world) {
        return mode(world) != ConductorRules.DoorMode.NONE;
    }

    /** Server only: ends a running control (round start and end). / 仅服务端：结束进行中的控制（开局与终局）。 */
    public static void clear(ServerWorld world) {
        ConductorDoorControlComponent.KEY.get(world).clear();
    }

    private static boolean refusesUse(PlayerEntity player, World world, BlockPos pos) {
        if (!ConductorRules.blocksInteraction(mode(world), player.isCreative())) {
            return false;
        }
        BlockState state = world.getBlockState(pos);
        if (!isDoor(state.getBlock()) && !(state.getBlock() instanceof WatheButtonBlock && nextToDoor(world, pos))) {
            return false;
        }
        // Told on both sides: the client refuses the click itself and sends nothing, so the server's line alone would
        // never show. / 两端都提示：客户端自己拒绝这次点击、不发任何数据包，只靠服务端的提示就永远看不到。
        player.sendMessage(Text.translatable(LOCKED_KEY), true);
        return true;
    }

    private static boolean isDoor(Block block) {
        return block instanceof DoorPartBlock;
    }

    /** A Wathe button toggles the Wathe doors of the 3x3x3 cube around it. / Wathe 按钮会切换周围 3x3x3 内的 Wathe 门。 */
    private static boolean nextToDoor(World world, BlockPos pos) {
        for (BlockPos near : BlockPos.iterate(pos.add(-1, -1, -1), pos.add(1, 1, 1))) {
            if (isDoor(world.getBlockState(near).getBlock())) {
                return true;
            }
        }
        return false;
    }

    /**
     * Called on the server thread for every request; the payload policy already drops most refused ones (safe time,
     * stuns, sessions, Fear). Every gate is re-checked against server state, so the client can only ask.
     * 每个请求都在服务端线程调用；数据包策略已丢弃大多数被拒请求（安全时间、眩晕、会话、恐惧）。此处按服务端状态重新检查每个门槛，
     * 客户端只能“请求”。
     */
    public static void tryUse(@Nullable ServerPlayerEntity player, boolean open) {
        if (player == null) {
            return;
        }
        ServerWorld world = player.getServerWorld();
        long now = world.getTime();
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        ConductorComponent state = ConductorComponent.KEY.get(player);
        ConductorDoorControlComponent control = ConductorDoorControlComponent.KEY.get(world);
        int cooldown = state.cooldownRemaining(now);
        ConductorRules.Verdict verdict = ConductorRules.verdict(
                ConductorRules.isConductor(game.getRole(player)),
                game.getGameStatus() == GameWorldComponent.GameStatus.ACTIVE,
                GameFunctions.isPlayerPlayingAndAlive(player) && !player.isSpectator(),
                NoellesTaotieSeekerBridge.isSwallowed(player),
                ControlExpertStun.isStunned(player),
                SparkTraitsApi.isRoleSkillBlocked(player),
                NoellesSilenceBridge.isSilenced(player),
                cooldown <= 0,
                control.isActive(),
                GrandWitchFearService.isPlayerFeared(player));
        switch (verdict) {
            case START -> {
                ConductorRules.DoorMode mode = ConductorRules.DoorMode.of(open);
                state.setReadyTick(ConductorRules.readyTickAfterCast(now, state.readyTick()));
                control.start(mode, ConductorRules.DOOR_CONTROL_TICKS);
                hold(world, mode, ConductorRules.DOOR_CONTROL_TICKS);
                announce(world, mode);
                ConductorReplay.record(player, mode);
            }
            case COOLING_DOWN -> player.sendMessage(Text.translatable(
                    "message.sparkdlc.conductor.door_control.cooldown", TickTime.ceilSeconds(cooldown)), true);
            case BUSY -> player.sendMessage(Text.translatable("message.sparkdlc.conductor.door_control.busy"), true);
            case FEARED -> GrandWitchFearService.sendSkillBlocked(player);
            case REFUSE -> {
            }
        }
    }

    /** Everyone in the round's world is told, since nobody can use a door now. / 告知世界里的所有人，因为此刻谁也动不了门。 */
    private static void announce(ServerWorld world, ConductorRules.DoorMode mode) {
        Text text = Text.translatable(mode == ConductorRules.DoorMode.OPEN
                        ? "message.sparkdlc.conductor.door_control.opened"
                        : "message.sparkdlc.conductor.door_control.closed",
                ConductorRules.DOOR_CONTROL_TICKS / 20);
        for (ServerPlayerEntity player : world.getPlayers()) {
            player.sendMessage(text, true);
        }
    }

    /**
     * Puts every controllable door where {@code mode} wants it and keeps the opened ones from closing on Wathe's own
     * timer. A toggle Wathe drops (a door already toggled this tick) is made up for on the next tick.
     * 把每一扇可控制的门摆到 {@code mode} 要求的状态，并让打开的门不被 Wathe 自己的计时关上。被 Wathe 丢弃的切换（这扇门本刻已经
     * 切换过）会在下一刻补上。
     */
    static void hold(ServerWorld world, ConductorRules.DoorMode mode, int remainingTicks) {
        for (SmallDoorBlockEntity door : doors(world)) {
            BlockPos pos = door.getPos();
            if (ConductorRules.shouldToggle(mode, door.isOpen(), door.isBlasted())) {
                SmallDoorBlock.toggleDoor(world.getBlockState(pos), world, door, pos);
            }
            if (mode == ConductorRules.DoorMode.OPEN && door.isOpen() && !door.isBlasted()) {
                door.setCloseCountdown(GameConstants.DOOR_AUTOCLOSE_TIME);
            }
        }
    }

    /**
     * The control is over. Nothing to undo: the last {@link #hold} left every opened door a full Wathe auto-close time.
     * 控制结束。无需撤销：最后一次 {@link #hold} 已给每扇打开的门留足一次 Wathe 自动关门时间。
     */
    static void release(ServerWorld world, ConductorRules.DoorMode ended) {
    }

    /**
     * Every Wathe door of the play area in a loaded chunk, by its lower half: room doors and steel train doors, each
     * leaf of a double door on its own. Wathe keeps no door list; the scan is the Party Animal room index's.
     * 游玩区内已加载区块里的每一扇 Wathe 门，按下半格计：房门与钢制车厢门，双开门的每一扇各算一扇。Wathe 没有门的列表；扫描方式与
     * 派对狂的房间索引相同。
     */
    static List<SmallDoorBlockEntity> doors(ServerWorld world) {
        Box area = MapVariablesWorldComponent.KEY.get(world).getPlayArea();
        List<SmallDoorBlockEntity> doors = new ArrayList<>();
        int minChunkX = ChunkSectionPos.getSectionCoord(area.minX);
        int maxChunkX = ChunkSectionPos.getSectionCoord(area.maxX);
        int minChunkZ = ChunkSectionPos.getSectionCoord(area.minZ);
        int maxChunkZ = ChunkSectionPos.getSectionCoord(area.maxZ);
        for (int cx = minChunkX; cx <= maxChunkX; cx++) {
            for (int cz = minChunkZ; cz <= maxChunkZ; cz++) {
                WorldChunk chunk = world.getChunkManager().getWorldChunk(cx, cz);
                if (chunk == null) {
                    continue;
                }
                for (BlockEntity blockEntity : chunk.getBlockEntities().values()) {
                    if (!(blockEntity instanceof SmallDoorBlockEntity door)) {
                        continue;
                    }
                    BlockState state = door.getCachedState();
                    if (state.getBlock() instanceof SmallDoorBlock
                            && state.get(SmallDoorBlock.HALF) == DoubleBlockHalf.LOWER
                            && area.contains(door.getPos().toCenterPos())) {
                        doors.add(door);
                    }
                }
            }
        }
        return doors;
    }
}
