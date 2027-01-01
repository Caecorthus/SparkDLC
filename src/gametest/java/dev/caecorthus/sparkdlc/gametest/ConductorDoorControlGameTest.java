package dev.caecorthus.sparkdlc.gametest;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.cooldown.api.CooldownKind;
import dev.caecorthus.sparkdlc.cooldown.api.CooldownSlot;
import dev.caecorthus.sparkdlc.cooldown.api.ForcedCooldowns;
import dev.caecorthus.sparkdlc.health.HealthModeComponent;
import dev.caecorthus.sparkdlc.role.civilian.conductor.ConductorComponent;
import dev.caecorthus.sparkdlc.role.civilian.conductor.ConductorDoorControlComponent;
import dev.caecorthus.sparkdlc.role.civilian.conductor.ConductorDoorControlService;
import dev.caecorthus.sparkdlc.role.civilian.conductor.ConductorRules;
import dev.caecorthus.sparkdlc.role.civilian.conductor.ConductorRules.DoorMode;
import dev.caecorthus.sparkdlc.role.civilian.conductor.ConductorRules.Verdict;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.api.event.DoorInteraction;
import dev.doctor4t.wathe.api.event.RoleAssigned;
import dev.doctor4t.wathe.block.SmallDoorBlock;
import dev.doctor4t.wathe.block_entity.SmallDoorBlockEntity;
import dev.doctor4t.wathe.cca.GameRoundEndComponent;
import dev.doctor4t.wathe.cca.GameTimeComponent;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.MapVariablesWorldComponent;
import dev.doctor4t.wathe.entity.PlayerBodyEntity;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.index.WatheBlocks;
import dev.doctor4t.wathe.index.WatheItems;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.enums.DoubleBlockHalf;
import net.minecraft.entity.Entity;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.ClientConnection;
import net.minecraft.network.NetworkSide;
import net.minecraft.network.PacketCallbacks;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.common.SyncedClientOptions;
import net.minecraft.network.packet.s2c.play.GameMessageS2CPacket;
import net.minecraft.server.PlayerManager;
import net.minecraft.server.network.ConnectedClientData;
import net.minecraft.server.network.ServerPlayNetworkHandler;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;
import net.minecraft.text.TranslatableTextContent;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;
import org.agmas.noellesroles.Noellesroles;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The Conductor's door control (owner 2026-12-09, "列车长 加强"): the pure rules; the forced opening and shutting of
 * every door of the play area (room doors, jammed and keyed ones, steel train doors; never a door a crowbar broke); the
 * hold against Wathe's own 5 s auto-close; the lock on every door use while a control runs; who may cast; the
 * forced-cooldown store; and the end with the timer, with {@code clear} and with the round.
 *
 * <p>The control and the play area are world state, and several tests live across real ticks, so every test has a
 * batch of its own: batches run one after another. The harness is the {@code Round} of
 * {@code SchrodingersCatKillerPoolGameTest}: real server players that never join and never tick, a faked ACTIVE round
 * with a play area drawn around the test's doors, and a {@code close} that every failing step runs before rethrowing.</p>
 *
 * 列车长的车门控制（所有者 2026-12-09，“列车长 加强”）：纯规则；强行打开与关上游玩区内每一扇门（房门、被卡住与带钥匙的门、钢制
 * 车厢门；被撬棍破坏的门永远不动）；顶住 Wathe 自己的 5 秒自动关门；控制期间对所有用门操作上锁；谁能施放；强制冷却存储；以及随
 * 计时、{@code clear} 与回合结束而结束。
 *
 * <p>控制与游玩区都是世界级状态，且若干测试跨越真实刻，因此每个测试都有自己的批次：批次依次运行。测试支架沿用
 * {@code SchrodingersCatKillerPoolGameTest} 的 {@code Round}：从不加入也不 tick 的真实服务端玩家、游玩区画在测试门周围的伪造
 * ACTIVE 对局，以及任一步骤失败时先执行再重新抛出的 {@code close}。</p>
 */
public final class ConductorDoorControlGameTest implements FabricGameTest {
    private static final String BATCH = "conductor_door_control_";
    private static final int QUIET = Block.NOTIFY_LISTENERS | Block.FORCE_STATE;
    private static final String KEY_NAME = "conductor-test-room";
    private static final String OPENED_KEY = "message.sparkdlc.conductor.door_control.opened";
    private static final String CLOSED_KEY = "message.sparkdlc.conductor.door_control.closed";
    private static final String COOLDOWN_KEY = "message.sparkdlc.conductor.door_control.cooldown";
    private static final String BUSY_KEY = "message.sparkdlc.conductor.door_control.busy";

    // Door spots of the 8x8x8 empty structure; all doors face east, so no two are a double door.
    // 8x8x8 空结构里的门位；所有门都朝东，因此没有两扇会组成双开门。
    private static final BlockPos SPOT_A = new BlockPos(1, 2, 1);
    private static final BlockPos SPOT_B = new BlockPos(3, 2, 1);
    private static final BlockPos SPOT_C = new BlockPos(5, 2, 1);
    private static final BlockPos SPOT_D = new BlockPos(1, 2, 6);
    private static final BlockPos SPOT_E = new BlockPos(3, 2, 6);
    private static final BlockPos SPOT_STONE = new BlockPos(6, 2, 6);

    // ---- Pure rules / 纯规则 ----

    /**
     * Every gate refuses silently; then the cooldown, a running control and Fear, in that order. A broken door is never
     * moved, a door already as wanted neither; a creative player is not locked out; an unknown ordinal is no control.
     * 每个门槛都静默拒绝；其后依次是冷却、进行中的控制与恐惧。被破坏的门永远不动，状态已符合的门也不动；创造模式玩家不被上锁；
     * 未知序号读作没有控制。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = BATCH + "rules")
    public void theRulesMatrix(TestContext context) {
        check(verdict(true, true, true, false, false, false, false, true, false, false) == Verdict.START, "all in order");
        check(verdict(false, true, true, false, false, false, false, true, false, false) == Verdict.REFUSE, "not the role");
        check(verdict(true, false, true, false, false, false, false, true, false, false) == Verdict.REFUSE,
                "no ACTIVE round");
        check(verdict(true, true, false, false, false, false, false, true, false, false) == Verdict.REFUSE, "not alive");
        check(verdict(true, true, true, true, false, false, false, true, false, false) == Verdict.REFUSE, "swallowed");
        check(verdict(true, true, true, false, true, false, false, true, false, false) == Verdict.REFUSE, "stunned");
        check(verdict(true, true, true, false, false, true, false, true, false, false) == Verdict.REFUSE,
                "role-skill blocked");
        check(verdict(true, true, true, false, false, false, true, true, false, false) == Verdict.REFUSE, "silenced");
        check(verdict(true, true, true, false, false, false, false, false, true, true) == Verdict.COOLING_DOWN,
                "the cooldown comes before a running control and Fear");
        check(verdict(true, true, true, false, false, false, false, true, true, true) == Verdict.BUSY,
                "a running control comes before Fear");
        check(verdict(true, true, true, false, false, false, false, true, false, true) == Verdict.FEARED, "feared");
        check(verdict(false, true, true, false, false, false, false, false, true, true) == Verdict.REFUSE,
                "a gate refuses silently whatever else holds");

        check(ConductorRules.DOOR_CONTROL_TICKS == 400 && ConductorRules.DOOR_CONTROL_COOLDOWN_TICKS == 2400,
                "20 s of control, 120 s of cooldown");
        check(ConductorRules.readyTickAfterCast(1000L, 0L) == 3400L, "120 s from the cast");
        check(ConductorRules.readyTickAfterCast(1000L, 9000L) == 9000L, "never earlier than a forced cooldown");

        check(ConductorRules.shouldToggle(DoorMode.OPEN, false, false), "OPEN opens a closed door");
        check(!ConductorRules.shouldToggle(DoorMode.OPEN, true, false), "OPEN leaves an open door");
        check(ConductorRules.shouldToggle(DoorMode.CLOSED, true, false), "CLOSED shuts an open door");
        check(!ConductorRules.shouldToggle(DoorMode.CLOSED, false, false), "CLOSED leaves a closed door");
        for (DoorMode mode : DoorMode.values()) {
            check(!ConductorRules.shouldToggle(mode, true, true) && !ConductorRules.shouldToggle(mode, false, true),
                    "a broken door is never moved: " + mode);
        }
        check(!ConductorRules.shouldToggle(DoorMode.NONE, true, false)
                && !ConductorRules.shouldToggle(DoorMode.NONE, false, false), "no control moves nothing");

        check(ConductorRules.blocksInteraction(DoorMode.OPEN, false)
                && ConductorRules.blocksInteraction(DoorMode.CLOSED, false), "a control locks every door use");
        check(!ConductorRules.blocksInteraction(DoorMode.OPEN, true)
                && !ConductorRules.blocksInteraction(DoorMode.CLOSED, true), "but not a creative player's");
        check(!ConductorRules.blocksInteraction(DoorMode.NONE, false), "no control locks nothing");

        check(DoorMode.byOrdinal(0) == DoorMode.NONE && DoorMode.byOrdinal(1) == DoorMode.OPEN
                && DoorMode.byOrdinal(2) == DoorMode.CLOSED, "the wire ordinals");
        check(DoorMode.byOrdinal(-1) == DoorMode.NONE && DoorMode.byOrdinal(3) == DoorMode.NONE
                && DoorMode.byOrdinal(Integer.MAX_VALUE) == DoorMode.NONE, "an unknown ordinal is no control");
        check(DoorMode.of(true) == DoorMode.OPEN && DoorMode.of(false) == DoorMode.CLOSED, "the two variants");

        check(ConductorRules.isConductor(Noellesroles.CONDUCTOR) && !ConductorRules.isConductor(WatheRoles.CIVILIAN)
                && !ConductorRules.isConductor(null), "the raw NoellesRoles Conductor only");
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = BATCH + "opening")
    public void assigningTheConductorDelaysBothDoorKeys(TestContext context) {
        Round round = new Round(context);
        Actor conductor = round.add("cd_opening", Noellesroles.CONDUCTOR, 0.0, 0.0);
        round.finish(0, () -> {
            long now = round.world.getTime();
            RoleAssigned.EVENT.invoker().assignRole(conductor, Noellesroles.CONDUCTOR);
            ConductorDoorControlService.tryUse(conductor, true);
            ConductorDoorControlService.tryUse(conductor, false);
            check(!round.control().isActive() && conductor.heard.contains(COOLDOWN_KEY),
                    "neither opening nor closing can start during the opening cooldown");
            long ready = now + 30 * 20;
            check(cooldown(conductor, ready - 1) == 1 && cooldown(conductor, ready) == 0,
                    "both keys become ready 30 seconds after assignment");
            RoleAssigned.EVENT.invoker().assignRole(conductor, WatheRoles.CIVILIAN);
            check(cooldown(conductor, now) == 0, "another role does not inherit door control's cooldown");
        });
    }

    // ---- Force open / 强行打开 ----

    /**
     * A cast with the shared key opens a keyed room door, a jammed door and a steel train door at once, keeps their key
     * and jam, leaves a broken door alone, holds them open past Wathe's 5 s auto-close for the 20 s, and lets them close
     * by that timer once it is over.
     * 共享键施放会立刻打开带钥匙的房门、被卡住的门与钢制车厢门，保留它们的钥匙与卡死，不动被破坏的门；20 秒内顶住 Wathe 的 5 秒
     * 自动关门让它们一直开着，结束后再按该计时关上。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = BATCH + "open", tickLimit = 580)
    public void theSharedKeyForcesEveryDoorOpenAndHoldsIt(TestContext context) {
        Round round = new Round(context);
        Actor conductor = round.add("cd_conductor", Noellesroles.CONDUCTOR, 0.0, 0.0);
        Actor civilian = round.add("cd_civilian", WatheRoles.CIVILIAN, 1.0, 0.0);
        round.add("cd_killer", WatheRoles.KILLER, -1.0, 0.0);
        BlockPos keyed = round.door(SPOT_A, WatheBlocks.SMALL_WOOD_DOOR);
        BlockPos jammed = round.door(SPOT_B, WatheBlocks.SMALL_GLASS_DOOR);
        BlockPos steel = round.door(SPOT_C, WatheBlocks.NAVY_STEEL_DOOR);
        BlockPos broken = round.door(SPOT_D, WatheBlocks.SMALL_WOOD_DOOR);
        Runnable held = () -> {
            check(round.control().isActive() && round.control().mode() == DoorMode.OPEN, "the control still runs");
            check(round.isOpen(keyed) && round.isOpen(jammed) && round.isOpen(steel),
                    "every door is still open: " + round.describe(keyed, jammed, steel));
            check(KEY_NAME.equals(round.entity(keyed).getKeyName()) && round.entity(jammed).isJammed(),
                    "key and jam are kept");
            check(round.isOpen(broken) && round.entity(broken).isBlasted(), "the broken door is as it was");
        };
        round.guard(() -> {
            round.entity(keyed).setKeyName(KEY_NAME);
            round.entity(jammed).jam();
            round.entity(broken).blast();
            check(!round.isOpen(keyed) && !round.isOpen(jammed) && !round.isOpen(steel), "three closed doors");
            check(round.entity(jammed).isJammed() && round.entity(broken).isBlasted() && round.isOpen(broken),
                    "one jammed, one broken (a crowbar leaves it open)");
            int jamBefore = round.entity(jammed).getJammedTime();
            long now = round.world.getTime();

            ConductorDoorControlService.tryUse(conductor, true);

            check(round.control().isActive() && ConductorDoorControlService.mode(round.world) == DoorMode.OPEN
                    && ConductorDoorControlService.locksDoors(round.world), "the control runs in OPEN mode");
            check(round.control().remainingTicks() == ConductorRules.DOOR_CONTROL_TICKS,
                    "for 20 s: " + round.control().remainingTicks());
            check(round.isOpen(keyed) && round.isOpen(jammed) && round.isOpen(steel),
                    "keyed, jammed and steel doors are open at once: " + round.describe(keyed, jammed, steel));
            check(KEY_NAME.equals(round.entity(keyed).getKeyName()), "the keyed door keeps its key");
            check(round.entity(jammed).isJammed() && round.entity(jammed).getJammedTime() == jamBefore,
                    "the jammed door keeps its jam timer: " + round.entity(jammed).getJammedTime());
            check(round.entity(broken).isBlasted() && round.isOpen(broken), "the broken door is untouched");
            check(ConductorComponent.KEY.get(conductor).cooldownRemaining(now)
                            == ConductorRules.DOOR_CONTROL_COOLDOWN_TICKS,
                    "120 s of cooldown: " + ConductorComponent.KEY.get(conductor).cooldownRemaining(now));
            check(conductor.heard.contains(OPENED_KEY) && civilian.heard.contains(OPENED_KEY),
                    "everyone in the world is told: " + civilian.heard);
        });
        // Past Wathe's 100-tick auto-close, twice, and just before the end. / 两次越过 Wathe 的 100 刻自动关门，以及临近结束。
        round.at(130, held);
        round.at(260, held);
        round.at(390, held);
        round.at(410, () -> {
            check(!round.control().isActive() && ConductorDoorControlService.mode(round.world) == DoorMode.NONE
                    && !ConductorDoorControlService.locksDoors(round.world), "the control ended with its 20 s");
            check(round.isOpen(keyed) && round.isOpen(jammed) && round.isOpen(steel),
                    "the doors have a full auto-close time left: " + round.describe(keyed, jammed, steel));
        });
        round.finish(530, () -> {
            check(!round.isOpen(keyed) && !round.isOpen(jammed) && !round.isOpen(steel),
                    "Wathe's own timer closed them: " + round.describe(keyed, jammed, steel));
            check(KEY_NAME.equals(round.entity(keyed).getKeyName()) && round.entity(jammed).isJammed(),
                    "key and jam outlive the control");
            check(round.isOpen(broken) && round.entity(broken).isBlasted(), "the broken door stays broken and open");
            check(ConductorComponent.KEY.get(conductor).cooldownRemaining(round.world.getTime()) > 0,
                    "the cooldown still runs");
        });
    }

    // ---- Force close / 强行关上 ----

    /**
     * Role Skill 2 shuts every open door, the steel one included; a door a crowbar broke stays open; a door somebody
     * moves behind the hooks is shut again within two ticks.
     * 职业技能 2 关上每一扇开着的门，包括钢制门；被撬棍破坏的门保持打开；绕过钩子被动过的门会在两刻内重新关上。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = BATCH + "close", tickLimit = 60)
    public void roleSkillTwoShutsEveryDoorButABrokenOne(TestContext context) {
        Round round = new Round(context);
        Actor conductor = round.add("cc_conductor", Noellesroles.CONDUCTOR, 0.0, 0.0);
        Actor civilian = round.add("cc_civilian", WatheRoles.CIVILIAN, 1.0, 0.0);
        round.add("cc_killer", WatheRoles.KILLER, -1.0, 0.0);
        BlockPos wood = round.door(SPOT_A, WatheBlocks.SMALL_WOOD_DOOR);
        BlockPos glass = round.door(SPOT_B, WatheBlocks.SMALL_GLASS_DOOR);
        BlockPos steel = round.door(SPOT_C, WatheBlocks.NAVY_STEEL_DOOR);
        BlockPos broken = round.door(SPOT_D, WatheBlocks.SMALL_WOOD_DOOR);
        round.guard(() -> {
            round.entity(wood).setKeyName(KEY_NAME);
            round.toggle(wood);
            round.toggle(glass);
            round.toggle(steel);
            round.entity(broken).blast();
            check(round.isOpen(wood) && round.isOpen(glass) && round.isOpen(steel) && round.isOpen(broken),
                    "four open doors: " + round.describe(wood, glass, steel, broken));
        });
        // A Wathe door moves once per tick, so the cast is a later tick's. / Wathe 的门每刻只动一次，因此施放放在之后的一刻。
        round.at(3, () -> {
            check(round.isOpen(wood) && round.isOpen(glass) && round.isOpen(steel), "still open before the cast");
            ConductorDoorControlService.tryUse(conductor, false);
            check(round.control().isActive() && ConductorDoorControlService.mode(round.world) == DoorMode.CLOSED,
                    "the control runs in CLOSED mode");
            check(!round.isOpen(wood) && !round.isOpen(glass) && !round.isOpen(steel),
                    "wood, glass and steel doors are shut at once: " + round.describe(wood, glass, steel));
            check(round.isOpen(broken) && round.entity(broken).isBlasted(), "the broken door is not controlled");
            check(KEY_NAME.equals(round.entity(wood).getKeyName()), "the key is kept");
            check(conductor.heard.contains(CLOSED_KEY) && civilian.heard.contains(CLOSED_KEY)
                    && !civilian.heard.contains(OPENED_KEY), "everyone is told the doors are shut");
        });
        round.at(10, () -> {
            check(!round.isOpen(wood) && !round.isOpen(glass) && !round.isOpen(steel) && round.isOpen(broken),
                    "held shut, the broken door still open");
            // A toggle no interaction hook sees. / 交互钩子看不到的一次切换。
            round.toggle(steel);
            check(round.isOpen(steel), "the door was opened behind the hooks");
        });
        round.finish(12, () -> {
            check(round.control().isActive(), "the control still runs");
            check(!round.isOpen(steel), "and shut the door again within two ticks");
            check(round.isOpen(broken) && round.entity(broken).isBlasted(), "the broken door is still open");
        });
    }

    // ---- The lock / 上锁 ----

    /**
     * While a control runs, nobody's hand, lockpick (pick or jam) or crowbar does anything to a door, whichever half is
     * clicked; Wathe's own door event is denied for a survival player and not for a creative one; a block that is no
     * door is not locked. Once the control is cleared the same uses work again.
     * 控制期间，任何人的空手、开锁器（开锁或卡门）与撬棍对门都不起作用，无论点的是哪一半；Wathe 自己的门事件对生存玩家被拒绝，
     * 对创造玩家不拒绝；不是门的方块不上锁。控制清除后，同样的使用恢复正常。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = BATCH + "lock_tools", tickLimit = 60)
    public void nobodyCanUseADoorWhileTheControlRuns(TestContext context) {
        Round round = new Round(context);
        Actor conductor = round.add("cl_conductor", Noellesroles.CONDUCTOR, 0.0, 0.0);
        Actor civilian = round.add("cl_civilian", WatheRoles.CIVILIAN, 1.0, 0.0);
        Actor picker = round.add("cl_picker", WatheRoles.CIVILIAN, 2.0, 0.0);
        Actor killer = round.add("cl_killer", WatheRoles.KILLER, -1.0, 0.0);
        Actor builder = round.add("cl_builder", WatheRoles.CIVILIAN, -2.0, 0.0);
        BlockPos plain = round.door(SPOT_A, WatheBlocks.SMALL_WOOD_DOOR);
        BlockPos keyed = round.door(SPOT_B, WatheBlocks.SMALL_WOOD_DOOR);
        BlockPos pried = round.door(SPOT_C, WatheBlocks.SMALL_WOOD_DOOR);
        BlockPos steel = round.door(SPOT_D, WatheBlocks.NAVY_STEEL_DOOR);
        BlockPos stone = round.block(SPOT_STONE, Blocks.STONE);
        round.guard(() -> {
            round.entity(keyed).setKeyName(KEY_NAME);
            round.entity(pried).setKeyName(KEY_NAME);
            picker.setStackInHand(Hand.MAIN_HAND, new ItemStack(WatheItems.LOCKPICK));
            killer.setStackInHand(Hand.MAIN_HAND, new ItemStack(WatheItems.CROWBAR));
            builder.changeGameMode(GameMode.CREATIVE);
            check(builder.isCreative() && !civilian.isCreative(), "one creative player, the others are not");

            // Without a control. / 没有控制时。
            DoorInteraction.DoorInteractionResult freeDoor = round.doorEvent(civilian, plain);
            ActionResult freeStone = round.useEvent(civilian, stone);
            check(freeDoor != DoorInteraction.DoorInteractionResult.DENY, "a free door is not denied: " + freeDoor);
            check(round.useEvent(civilian, plain) != ActionResult.FAIL, "nor is its use refused");

            ConductorDoorControlService.tryUse(conductor, false);
            check(ConductorDoorControlService.mode(round.world) == DoorMode.CLOSED, "the control runs in CLOSED mode");

            // A hand, on either half, room door and steel door. / 空手，上下两半，房门与钢制门。
            check(round.use(civilian, plain) == ActionResult.FAIL && round.use(civilian, plain.up()) == ActionResult.FAIL
                    && round.use(civilian, steel) == ActionResult.FAIL, "an empty hand is refused");
            check(!round.isOpen(plain) && !round.isOpen(steel), "and opens nothing");
            check(civilian.count(ConductorDoorControlService.LOCKED_KEY) == 3,
                    "the player is told each time: " + civilian.heard);
            // A lockpick: picking, and jamming while sneaking. / 开锁器：开锁，以及潜行时卡门。
            check(round.use(picker, keyed) == ActionResult.FAIL, "a lockpick is refused");
            picker.setSneaking(true);
            check(round.use(picker, keyed) == ActionResult.FAIL && round.use(picker, plain) == ActionResult.FAIL,
                    "a sneaking lockpick is refused");
            picker.setSneaking(false);
            check(!round.isOpen(keyed) && !round.entity(keyed).isJammed() && !round.entity(plain).isJammed(),
                    "nothing is picked or jammed");
            // A crowbar. / 撬棍。
            check(round.use(killer, pried) == ActionResult.FAIL && round.use(killer, steel) == ActionResult.FAIL,
                    "a crowbar is refused");
            check(!round.entity(pried).isBlasted() && !round.isOpen(pried) && !round.entity(steel).isBlasted(),
                    "nothing is broken");
            check(!killer.getItemCooldownManager().isCoolingDown(WatheItems.CROWBAR), "and the crowbar is not spent");
            // Wathe's door event, for callers that are no click. / Wathe 的门事件，供不是点击的调用方使用。
            check(round.doorEvent(civilian, plain) == DoorInteraction.DoorInteractionResult.DENY
                            && round.doorEvent(killer, pried) == DoorInteraction.DoorInteractionResult.DENY
                            && round.doorEvent(civilian, steel) == DoorInteraction.DoorInteractionResult.DENY,
                    "the door event is denied for survival players");
            check(round.doorEvent(builder, plain) == freeDoor, "a creative player is let through: "
                    + round.doorEvent(builder, plain));
            check(round.useEvent(builder, plain) != ActionResult.FAIL, "also by the use hook");
            // No door, no lock. / 不是门就不上锁。
            check(round.useEvent(civilian, stone) == freeStone, "a block that is no door is not locked");
            check(civilian.count(ConductorDoorControlService.LOCKED_KEY) == 3, "and nothing is said for it");
        });
        round.at(3, () -> {
            check(round.control().isActive(), "the control still runs");
            check(!round.isOpen(plain) && !round.isOpen(keyed) && !round.isOpen(pried) && !round.isOpen(steel),
                    "every door is still shut: " + round.describe(plain, keyed, pried, steel));
            check(!round.entity(pried).isBlasted() && !round.entity(keyed).isJammed(), "none broken, none jammed");
        });
        round.finish(5, () -> {
            ConductorDoorControlService.clear(round.world);
            check(!round.control().isActive() && !ConductorDoorControlService.locksDoors(round.world),
                    "the control is cleared");
            check(round.doorEvent(civilian, plain) != DoorInteraction.DoorInteractionResult.DENY,
                    "the door event is free again");
            round.use(civilian, plain);
            check(round.isOpen(plain), "a hand opens a door again");
            round.use(picker, keyed);
            check(round.isOpen(keyed), "a lockpick picks again");
            round.use(killer, pried);
            check(round.entity(pried).isBlasted(), "a crowbar breaks a door again");
        });
    }

    /**
     * In OPEN mode a hand cannot close a door and a toggle behind the hooks is undone within two ticks; once the control
     * is cleared a hand closes a door again, and a door the control opened closes by Wathe's timer within 110 ticks.
     * OPEN 模式下空手关不上门，绕过钩子的切换会在两刻内被撤销；控制清除后空手又能关门，被控制打开的门在 110 刻内按 Wathe 的计时
     * 关上。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = BATCH + "lock_open", tickLimit = 180)
    public void anOpenedDoorIsHeldAndClosesByItselfAfterwards(TestContext context) {
        Round round = new Round(context);
        Actor conductor = round.add("co_conductor", Noellesroles.CONDUCTOR, 0.0, 0.0);
        Actor civilian = round.add("co_civilian", WatheRoles.CIVILIAN, 1.0, 0.0);
        round.add("co_killer", WatheRoles.KILLER, -1.0, 0.0);
        BlockPos used = round.door(SPOT_A, WatheBlocks.SMALL_WOOD_DOOR);
        BlockPos watched = round.door(SPOT_B, WatheBlocks.NAVY_STEEL_DOOR);
        BlockPos moved = round.door(SPOT_C, WatheBlocks.SMALL_GLASS_DOOR);
        round.guard(() -> {
            ConductorDoorControlService.tryUse(conductor, true);
            check(round.isOpen(used) && round.isOpen(watched) && round.isOpen(moved), "the control opened the doors");
            check(round.use(civilian, used) == ActionResult.FAIL && round.isOpen(used), "a hand cannot close one");
            check(civilian.heard.contains(ConductorDoorControlService.LOCKED_KEY), "and is told why");
        });
        round.at(3, () -> {
            round.toggle(moved);
            check(!round.isOpen(moved), "the door was closed behind the hooks");
        });
        round.at(5, () -> check(round.isOpen(moved), "and the control opened it again within two ticks"));
        round.at(8, () -> {
            check(round.control().isActive(), "the control still runs");
            ConductorDoorControlService.clear(round.world);
            check(!round.control().isActive() && ConductorDoorControlService.mode(round.world) == DoorMode.NONE,
                    "the control is cleared");
            check(round.use(civilian, used) != ActionResult.FAIL && !round.isOpen(used), "a hand closes a door again");
            check(round.isOpen(watched), "the other door is still open");
        });
        round.at(60, () -> check(round.isOpen(watched), "a door is not slammed when the control ends"));
        round.finish(8 + 110, () -> check(!round.isOpen(watched) && !round.isOpen(moved),
                "the opened doors closed by themselves: " + round.describe(watched, moved)));
    }

    // ---- Who may cast / 谁能施放 ----

    /**
     * A Civilian and a dead Conductor cast nothing; the same Conductor's second cast is cooling down; another
     * Conductor's cast during the control is refused as busy and costs no cooldown; the control outlives its Conductor;
     * once it is over the other Conductor casts.
     * 平民与死亡的列车长什么都放不出；同一名列车长的第二次施放在冷却中；另一名列车长在控制期间施放会因“进行中”被拒绝且不进入
     * 冷却；列车长死后控制继续；结束后另一名列车长即可施放。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = BATCH + "casters", tickLimit = 60)
    public void onlyALivingConductorCastsAndOnlyOneControlRuns(TestContext context) {
        Round round = new Round(context);
        Actor first = round.add("cw_first", Noellesroles.CONDUCTOR, 0.0, 0.0);
        Actor second = round.add("cw_second", Noellesroles.CONDUCTOR, 1.0, 0.0);
        Actor dead = round.add("cw_dead", Noellesroles.CONDUCTOR, 2.0, 0.0);
        Actor civilian = round.add("cw_civilian", WatheRoles.CIVILIAN, -1.0, 0.0);
        Actor killer = round.add("cw_killer", WatheRoles.KILLER, -2.0, 0.0);
        BlockPos door = round.door(SPOT_A, WatheBlocks.SMALL_WOOD_DOOR);
        round.guard(() -> {
            long now = round.world.getTime();
            round.game.markPlayerDead(dead.getUuid());
            check(!GameFunctions.isPlayerPlayingAndAlive(dead), "one Conductor is dead");

            ConductorDoorControlService.tryUse(null, true);
            ConductorDoorControlService.tryUse(civilian, true);
            ConductorDoorControlService.tryUse(killer, false);
            ConductorDoorControlService.tryUse(dead, true);
            check(!round.control().isActive() && !round.isOpen(door), "no Civilian, killer or dead Conductor casts");
            check(cooldown(civilian, now) == 0 && cooldown(killer, now) == 0 && cooldown(dead, now) == 0,
                    "and none gets a cooldown");
            check(civilian.heard.isEmpty() && killer.heard.isEmpty() && dead.heard.isEmpty(), "silently");

            ConductorDoorControlService.tryUse(first, true);
            check(round.control().mode() == DoorMode.OPEN && round.isOpen(door), "a living Conductor casts");
            long ready = ConductorComponent.KEY.get(first).readyTick();
            check(ready == now + ConductorRules.DOOR_CONTROL_COOLDOWN_TICKS, "120 s from the cast");

            ConductorDoorControlService.tryUse(first, false);
            check(first.heard.contains(COOLDOWN_KEY) && !first.heard.contains(BUSY_KEY),
                    "the second cast is cooling down: " + first.heard);
            check(round.control().mode() == DoorMode.OPEN && round.isOpen(door)
                            && round.control().remainingTicks() == ConductorRules.DOOR_CONTROL_TICKS,
                    "and changes nothing");
            check(ConductorComponent.KEY.get(first).readyTick() == ready, "nor the cooldown");
            check(first.count(OPENED_KEY) == 1 && !first.heard.contains(CLOSED_KEY), "nor is anything announced");

            ConductorDoorControlService.tryUse(second, false);
            check(second.heard.contains(BUSY_KEY), "another Conductor is told a control runs: " + second.heard);
            check(round.control().mode() == DoorMode.OPEN && round.isOpen(door), "the running control is not replaced");
            check(cooldown(second, now) == 0, "and the refused cast costs no cooldown");

            // The Conductor dies and loses the role mid-control. / 列车长在控制期间死亡并失去职业。
            round.game.markPlayerDead(first.getUuid());
            round.game.getRoles().remove(first.getUuid());
        });
        round.at(4, () -> {
            check(round.control().isActive() && round.control().mode() == DoorMode.OPEN && round.isOpen(door),
                    "the control outlives its Conductor");
            check(round.control().remainingTicks() < ConductorRules.DOOR_CONTROL_TICKS
                            && round.control().remainingTicks() >= ConductorRules.DOOR_CONTROL_TICKS - 6,
                    "and counts down with the world: " + round.control().remainingTicks());
        });
        round.finish(6, () -> {
            ConductorDoorControlService.clear(round.world);
            ConductorDoorControlService.tryUse(second, false);
            check(round.control().mode() == DoorMode.CLOSED && !round.isOpen(door),
                    "once it is over the other Conductor shuts the doors");
            check(cooldown(second, round.world.getTime()) == ConductorRules.DOOR_CONTROL_COOLDOWN_TICKS,
                    "for the full cooldown");
        });
    }

    // ---- Forced cooldown / 强制冷却 ----

    /**
     * The forced-cooldown store {@code sparkdlc:conductor_door_control} is a Conductor's slot only, with the 120 s
     * nominal, and a forced cooldown raises the ready tick.
     * 强制冷却存储 {@code sparkdlc:conductor_door_control} 只是列车长的槽位，标准冷却 120 秒，强制冷却会推后就绪刻。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = BATCH + "forced_cooldown")
    public void theForcedCooldownStoreIsTheConductorsAlone(TestContext context) {
        Round round = new Round(context);
        Actor conductor = round.add("cf_conductor", Noellesroles.CONDUCTOR, 0.0, 0.0);
        Actor civilian = round.add("cf_civilian", WatheRoles.CIVILIAN, 1.0, 0.0);
        round.finish(0, () -> {
            long now = round.world.getTime();
            NbtCompound saved = new NbtCompound();
            saved.putLong("DoorControlReadyTick", now + 80L);
            ConductorComponent timer = ConductorComponent.KEY.get(conductor);
            timer.readFromNbt(saved, round.world.getRegistryManager());
            check(timer.shouldSyncWith(conductor) && !timer.shouldSyncWith(civilian)
                            && timer.cooldownRemaining(now) == 80 && timer.cooldownRemaining(now + 80L) == 0
                            && timer.readyTick() == now + 80L,
                    "a rejoined Conductor's deadline stays private and expiry never erases it");
            CooldownSlot slot = ForcedCooldowns.slots(conductor, CooldownKind.ROLE_SKILL).stream()
                    .filter(candidate -> ConductorRules.DOOR_CONTROL_SKILL_ID.equals(candidate.id())).findFirst()
                    .orElseThrow(() -> new GameTestException("the Conductor has the door-control slot"));
            check(slot.nominalTicks().orElse(-1) == ConductorRules.DOOR_CONTROL_COOLDOWN_TICKS,
                    "a 120 s nominal: " + slot.nominalTicks());
            check(ForcedCooldowns.slots(civilian, CooldownKind.ROLE_SKILL).stream()
                    .noneMatch(candidate -> ConductorRules.DOOR_CONTROL_SKILL_ID.equals(candidate.id())),
                    "a Civilian has no such slot");
            check(ForcedCooldowns.raise(conductor, slot, 600), "a forced cooldown writes");
            check(ConductorComponent.KEY.get(conductor).readyTick() == round.world.getTime() + 600L,
                    "and raises the ready tick");
            check(!ForcedCooldowns.raise(conductor, slot, 200)
                            && ForcedCooldowns.extend(conductor, slot, 100)
                            && cooldown(conductor, round.world.getTime()) == 700,
                    "a stale slot cannot shorten the live deadline and extends from it, not from the snapshot");
            ConductorDoorControlService.tryUse(conductor, true);
            check(!round.control().isActive() && conductor.heard.contains(COOLDOWN_KEY),
                    "a forced cooldown holds the skill back");
        });
    }

    // ---- Round end / 回合结束 ----

    /**
     * A control ends on the first world tick on which no round runs, and nothing is cast outside an ACTIVE round.
     * 没有对局在进行的第一个世界刻，控制即结束；ACTIVE 回合之外放不出技能。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = BATCH + "round_end", tickLimit = 60)
    public void theControlEndsWithTheRound(TestContext context) {
        Round round = new Round(context);
        Actor conductor = round.add("ce_conductor", Noellesroles.CONDUCTOR, 0.0, 0.0);
        Actor second = round.add("ce_second", Noellesroles.CONDUCTOR, 1.0, 0.0);
        round.add("ce_killer", WatheRoles.KILLER, -1.0, 0.0);
        BlockPos door = round.door(SPOT_A, WatheBlocks.SMALL_WOOD_DOOR);
        round.guard(() -> {
            ConductorDoorControlService.tryUse(conductor, true);
            check(round.control().isActive() && round.isOpen(door), "a control runs");
        });
        round.at(3, () -> {
            check(round.control().isActive() && round.game.isRunning(), "it runs while the round does");
            round.game.setGameStatus(GameWorldComponent.GameStatus.INACTIVE);
            check(!round.game.isRunning(), "the round is over");
        });
        round.finish(5, () -> {
            check(!round.control().isActive() && ConductorDoorControlService.mode(round.world) == DoorMode.NONE
                    && !ConductorDoorControlService.locksDoors(round.world), "the control ended with the round");
            ConductorDoorControlService.tryUse(second, true);
            check(!round.control().isActive() && cooldown(second, round.world.getTime()) == 0
                    && second.count(OPENED_KEY) == 1, "nothing is cast outside an ACTIVE round: " + second.heard);
        });
    }

    // ---- Helpers / 辅助 ----

    private static Verdict verdict(boolean conductor, boolean roundActive, boolean alive, boolean swallowed,
                                   boolean stunned, boolean blocked, boolean silenced, boolean ready, boolean running,
                                   boolean feared) {
        return ConductorRules.verdict(conductor, roundActive, alive, swallowed, stunned, blocked, silenced, ready,
                running, feared);
    }

    private static int cooldown(ServerPlayerEntity player, long now) {
        return ConductorComponent.KEY.get(player).cooldownRemaining(now);
    }

    private static BlockHitResult hit(BlockPos pos) {
        return new BlockHitResult(Vec3d.ofCenter(pos), Direction.WEST, pos, false);
    }

    /**
     * A real server player that never joins: no client behind its connection and no tick of its own. It keeps the
     * translation key of every chat or action-bar line sent to it.
     * 从不加入的真实服务端玩家：其连接背后没有客户端，自身也不执行 tick。它记下发给自己的每条聊天或动作栏文本的翻译键。
     */
    private static final class Actor extends ServerPlayerEntity {
        final List<String> heard = new ArrayList<>();

        Actor(ServerWorld world, String name) {
            super(world.getServer(), world, new GameProfile(UUID.randomUUID(), name), SyncedClientOptions.createDefault());
            new ListeningNetworkHandler(this, heard);
        }

        @Override
        public void tick() {
        }

        int count(String key) {
            return (int) heard.stream().filter(key::equals).count();
        }
    }

    /** Sends nothing; keeps the translation key of every chat or action-bar line. / 不发送；记下每条文本的翻译键。 */
    private static final class ListeningNetworkHandler extends ServerPlayNetworkHandler {
        private final List<String> heard;

        ListeningNetworkHandler(ServerPlayerEntity player, List<String> heard) {
            super(player.getServer(), new ClientConnection(NetworkSide.CLIENTBOUND), player,
                    ConnectedClientData.createDefault(player.getGameProfile(), false));
            this.heard = heard;
        }

        @Override
        public void send(Packet<?> packet, @Nullable PacketCallbacks callbacks) {
            if (packet instanceof GameMessageS2CPacket message
                    && message.content().getContent() instanceof TranslatableTextContent text) {
                heard.add(text.getKey());
            }
        }
    }

    /**
     * One faked ACTIVE round in classic mode that lasts across real ticks, its cast and its doors. The play area is a
     * box around the test structure, so the control's door scan finds these doors and no others. Everything it changes
     * is saved first and put back by {@link #close}, which every failing step runs before rethrowing.
     * 一场跨越真实刻的、原模式下伪造的 ACTIVE 对局，及其参与者与门。游玩区是围住测试结构的一个盒子，因此控制的扫门只会找到这些
     * 门。它改动的一切都先行保存，并由 {@link #close} 恢复；任一步骤失败时都会先执行它再重新抛出。
     */
    private static final class Round {
        final TestContext test;
        final ServerWorld world;
        final GameWorldComponent game;
        private final Vec3d centre;
        private final Map<UUID, ServerPlayerEntity> online;
        private final List<ServerPlayerEntity> playerList;
        private final NbtCompound gameBefore = new NbtCompound();
        private final NbtCompound resultsBefore = new NbtCompound();
        private final NbtCompound mapBefore = new NbtCompound();
        private final NbtCompound timeBefore = new NbtCompound();
        private final boolean healthModeBefore;
        private final List<Actor> cast = new ArrayList<>();
        private final List<BlockPos> placed = new ArrayList<>();
        private boolean closed;

        Round(TestContext test) {
            this.test = test;
            world = test.getWorld();
            game = GameWorldComponent.KEY.get(world);
            centre = Vec3d.ofBottomCenter(test.getAbsolutePos(new BlockPos(4, 2, 4)));
            online = onlinePlayers(world);
            playerList = world.getServer().getPlayerManager().getPlayerList();
            HealthModeComponent mode = HealthModeComponent.KEY.get(world.getServer().getScoreboard());
            // See BodyDamageGameTest.Round: a test may start inside the fade of Wathe's own stop at server start.
            // 见 BodyDamageGameTest.Round：测试可能在服务器启动时 Wathe 自身停止流程的淡出期间开始。
            if (game.getGameStatus() == GameWorldComponent.GameStatus.STOPPING && game.getRoles().isEmpty()) {
                game.setGameStatus(GameWorldComponent.GameStatus.INACTIVE);
            }
            check(!game.isRunning(), "no round runs when a test starts: " + game.getGameStatus());
            check(!ConductorDoorControlComponent.KEY.get(world).isActive(), "no control runs when a test starts");
            game.writeToNbt(gameBefore, world.getRegistryManager());
            GameRoundEndComponent.KEY.get(world.getScoreboard()).writeToNbt(resultsBefore, world.getRegistryManager());
            MapVariablesWorldComponent.KEY.get(world).writeToNbt(mapBefore, world.getRegistryManager());
            GameTimeComponent.KEY.get(world).writeToNbt(timeBefore, world.getRegistryManager());
            healthModeBefore = mode.isEnabled();
            guard(() -> {
                game.clearRoleMap();
                // Wathe kills living players under the play area's floor, and its murder loop ends a round without
                // time (NooseGameTest.Round). The door scan reads the same box.
                // Wathe 会杀死低于游戏区域底部的存活玩家，谋杀循环在回合时间耗尽时结束对局。扫门读取的是同一个盒子。
                MapVariablesWorldComponent.KEY.get(world).setPlayArea(new Box(centre, centre).expand(8.0));
                GameTimeComponent.KEY.get(world).setTime(GameConstants.getInTicks(10, 0));
                mode.setEnabled(false);
                game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
            });
        }

        Actor add(String name, Role role, double east, double south) {
            Actor[] made = new Actor[1];
            guard(() -> {
                Actor player = new Actor(world, name);
                cast.add(player);
                online.put(player.getUuid(), player);
                playerList.add(player);
                Vec3d at = centre.add(east, 0.0, south);
                player.refreshPositionAndAngles(at.x, at.y, at.z, 0.0F, 0.0F);
                world.onPlayerConnected(player);
                player.changeGameMode(GameMode.ADVENTURE);
                game.addRole(player, role);
                check(world.getPlayers().contains(player) && GameFunctions.isPlayerPlayingAndAlive(player)
                        && game.getRole(player) == role, name + " plays the faked round as " + role.identifier());
                made[0] = player;
            });
            return made[0];
        }

        /** A closed Wathe door facing east at a spot of the structure; returns its lower half. / 在结构内某处放一扇朝东的关着的门，返回下半格。 */
        BlockPos door(BlockPos spot, Block block) {
            BlockPos lower = test.getAbsolutePos(spot);
            guard(() -> {
                check(block instanceof SmallDoorBlock, block + " is a Wathe small door");
                placed.add(lower.up());
                placed.add(lower);
                BlockState state = block.getDefaultState().with(SmallDoorBlock.FACING, Direction.EAST);
                world.setBlockState(lower, state.with(SmallDoorBlock.HALF, DoubleBlockHalf.LOWER), QUIET);
                world.setBlockState(lower.up(), state.with(SmallDoorBlock.HALF, DoubleBlockHalf.UPPER), QUIET);
                check(MapVariablesWorldComponent.KEY.get(world).getPlayArea().contains(lower.toCenterPos()),
                        "the door is inside the play area");
                check(!entity(lower).isOpen() && !entity(lower).isBlasted() && !entity(lower).isJammed(),
                        "a new door is closed and whole");
            });
            return lower;
        }

        BlockPos block(BlockPos spot, Block block) {
            BlockPos pos = test.getAbsolutePos(spot);
            guard(() -> {
                placed.add(pos);
                world.setBlockState(pos, block.getDefaultState(), QUIET);
            });
            return pos;
        }

        SmallDoorBlockEntity entity(BlockPos lower) {
            if (world.getBlockEntity(lower) instanceof SmallDoorBlockEntity door) {
                return door;
            }
            throw new GameTestException("no door at " + lower + ": " + world.getBlockState(lower));
        }

        /** Open by the block entity and by both halves' block state. / 方块实体与上下两半的方块状态都为打开。 */
        boolean isOpen(BlockPos lower) {
            boolean entityOpen = entity(lower).isOpen();
            boolean lowerOpen = world.getBlockState(lower).get(SmallDoorBlock.OPEN);
            boolean upperOpen = world.getBlockState(lower.up()).get(SmallDoorBlock.OPEN);
            check(entityOpen == lowerOpen && entityOpen == upperOpen, "the door's halves agree at " + lower
                    + ": entity " + entityOpen + ", lower " + lowerOpen + ", upper " + upperOpen);
            return entityOpen;
        }

        String describe(BlockPos... doors) {
            StringBuilder text = new StringBuilder();
            for (BlockPos lower : doors) {
                SmallDoorBlockEntity door = entity(lower);
                text.append(world.getBlockState(lower).getBlock().getName().getString())
                        .append(door.isOpen() ? " open" : " closed").append(door.isBlasted() ? " broken" : "")
                        .append(door.isJammed() ? " jammed" : "").append(" countdown ").append(door.getCloseCountdown())
                        .append("; ");
            }
            return text.toString();
        }

        /** Wathe's own toggle, which asks nobody. / Wathe 自己的切换，不问任何人。 */
        void toggle(BlockPos lower) {
            SmallDoorBlock.toggleDoor(world.getBlockState(lower), world, entity(lower), lower);
        }

        ConductorDoorControlComponent control() {
            return ConductorDoorControlComponent.KEY.get(world);
        }

        /** The player's real right click. / 玩家真实的右键。 */
        ActionResult use(ServerPlayerEntity player, BlockPos pos) {
            return player.interactionManager.interactBlock(player, world, player.getMainHandStack(), Hand.MAIN_HAND,
                    hit(pos));
        }

        /** The use hook alone, which moves nothing. / 只调用使用钩子，不会动任何东西。 */
        ActionResult useEvent(ServerPlayerEntity player, BlockPos pos) {
            return UseBlockCallback.EVENT.invoker().interact(player, world, Hand.MAIN_HAND, hit(pos));
        }

        /** Wathe's door event as a caller that is no click raises it. / 以非点击调用方的方式触发 Wathe 的门事件。 */
        DoorInteraction.DoorInteractionResult doorEvent(ServerPlayerEntity player, BlockPos lower) {
            BlockState state = world.getBlockState(lower);
            return DoorInteraction.EVENT.invoker().onInteract(DoorInteraction.DoorInteractionContext.builder()
                    .world(world).pos(lower).lowerPos(lower).state(state).entity(entity(lower)).player(player)
                    .handItem(player.getMainHandStack())
                    .interactionType(entity(lower).isOpen() ? DoorInteraction.DoorInteractionType.CLOSE
                            : DoorInteraction.DoorInteractionType.OPEN)
                    .doorType(DoorInteraction.DoorType.fromBlock(state.getBlock())).build());
        }

        void guard(Runnable body) {
            try {
                body.run();
            } catch (RuntimeException | Error failure) {
                close();
                throw failure;
            }
        }

        /** A step that many ticks after the test began. / 测试开始若干刻之后的一步。 */
        void at(int delay, Runnable body) {
            test.waitAndRun(delay, () -> {
                if (!closed) {
                    guard(body);
                }
            });
        }

        /** The last step: the round is closed whatever it finds. / 最后一步：无论结果如何都关闭对局。 */
        void finish(int delay, Runnable body) {
            Runnable last = () -> {
                if (closed) {
                    return;
                }
                try {
                    body.run();
                } finally {
                    close();
                }
                test.complete();
            };
            if (delay <= 0) {
                last.run();
            } else {
                test.waitAndRun(delay, last);
            }
        }

        void close() {
            if (closed) {
                return;
            }
            closed = true;
            // No control and no door outlives its test. / 控制与门都不会留到测试之后。
            ConductorDoorControlService.clear(world);
            for (BlockPos pos : placed) {
                world.setBlockState(pos, Blocks.AIR.getDefaultState(), QUIET);
            }
            for (Actor actor : cast) {
                UUID uuid = actor.getUuid();
                world.getEntitiesByClass(PlayerBodyEntity.class, new Box(centre, centre).expand(24.0),
                        corpse -> !corpse.isRemoved() && uuid.equals(corpse.getPlayerUuid())).forEach(Entity::discard);
                online.remove(uuid, actor);
                playerList.remove(actor);
                world.removePlayer(actor, Entity.RemovalReason.DISCARDED);
            }
            game.clearRoleMap();
            game.readFromNbt(gameBefore, world.getRegistryManager());
            GameRoundEndComponent.KEY.get(world.getScoreboard()).readFromNbt(resultsBefore, world.getRegistryManager());
            MapVariablesWorldComponent.KEY.get(world).readFromNbt(mapBefore, world.getRegistryManager());
            GameTimeComponent.KEY.get(world).readFromNbt(timeBefore, world.getRegistryManager());
            HealthModeComponent.KEY.get(world.getServer().getScoreboard()).setEnabled(healthModeBefore);
            game.sync();
        }
    }

    /** Vanilla's index of online players by UUID ({@code PlayerManager#getPlayer}). / 原版按 UUID 索引的在线玩家表。 */
    @SuppressWarnings("unchecked")
    private static Map<UUID, ServerPlayerEntity> onlinePlayers(ServerWorld world) {
        try {
            Field field = PlayerManager.class.getDeclaredField("playerMap");
            field.setAccessible(true);
            return (Map<UUID, ServerPlayerEntity>) field.get(world.getServer().getPlayerManager());
        } catch (ReflectiveOperationException e) {
            throw new GameTestException("the player manager has no player map: " + e);
        }
    }

    private static void check(boolean condition, String what) {
        if (!condition) {
            throw new GameTestException(what);
        }
    }
}
