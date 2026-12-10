package dev.caecorthus.sparkdlc.gametest;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.caecorthus.sparkdlc.mixin.wathe.GameWorldComponentAccessor;
import dev.caecorthus.sparkdlc.role.civilian.decreemage.Decree;
import dev.caecorthus.sparkdlc.role.civilian.decreemage.DecreeDomainService;
import dev.caecorthus.sparkdlc.role.civilian.decreemage.DecreeHands;
import dev.caecorthus.sparkdlc.role.civilian.decreemage.Decrees;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.event.GameEvents;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerStaminaComponent;
import dev.doctor4t.wathe.cca.TrainWorldComponent;
import dev.doctor4t.wathe.entity.PlayerBodyEntity;
import dev.doctor4t.wathe.game.GameFunctions;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.fabricmc.fabric.api.message.v1.ServerMessageEvents;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.network.ClientConnection;
import net.minecraft.network.NetworkSide;
import net.minecraft.network.PacketCallbacks;
import net.minecraft.network.message.MessageType;
import net.minecraft.network.message.SignedMessage;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.common.SyncedClientOptions;
import net.minecraft.network.packet.c2s.play.ButtonClickC2SPacket;
import net.minecraft.network.packet.c2s.play.ClickSlotC2SPacket;
import net.minecraft.network.packet.c2s.play.PickFromInventoryC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerActionC2SPacket;
import net.minecraft.network.packet.c2s.play.UpdateSelectedSlotC2SPacket;
import net.minecraft.network.packet.s2c.play.GameMessageS2CPacket;
import net.minecraft.network.packet.s2c.play.UpdateSelectedSlotS2CPacket;
import net.minecraft.screen.GenericContainerScreenHandler;
import net.minecraft.screen.SimpleNamedScreenHandlerFactory;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.server.PlayerManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ConnectedClientData;
import net.minecraft.server.network.ServerPlayNetworkHandler;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.stat.Stats;
import net.minecraft.test.GameTest;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;
import net.minecraft.text.Text;
import net.minecraft.text.TranslatableTextContent;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The Decree Mage's decrees of body and hands (owner 2026-12-09): 禁止移动 (no jump), 禁止疾跑, 禁止盲视 (no new
 * Blindness or Darkness, 禁止光明's included), 禁止切换物品 (selected slot, pick-item, off-hand swap, drop, the clicks
 * that touch a hand), 禁止打开背包 (clicks, buttons, containers) and 禁止发言 (the chat gate and the voice rule's
 * predicate). In every case a player outside the domain, of the same role, is untouched, and the bound one is free
 * again when the domain ends. The server's real packet handlers are driven; they run on the server thread here, where
 * {@code forceMainThread} lets them through.
 *
 * <p>The harness is that of {@code DecreeMageGameTest}: real server players that never join, one server task per test
 * and a {@code finally} that puts every global back; the world tick of the domain service is called by hand.</p>
 *
 * 律令法师约束身体与双手的律令（所有者 2026-12-09）：“禁止移动”（不能跳跃）、“禁止疾跑”、“禁止盲视”（不再获得新的失明或黑暗，包括
 * “禁止光明”带来的）、“禁止切换物品”（选中槽位、选取物品、换手、丢弃、触及手中物品的点击）、“禁止打开背包”（点击、按钮、容器）与
 * “禁止发言”（聊天门槛与语音规则的谓词）。每种情况下，领域外同职业的玩家不受影响，领域结束后被约束者恢复自由。测试驱动服务端真实的
 * 数据包处理方法；它们在这里运行于服务端线程，{@code forceMainThread} 直接放行。
 *
 * <p>测试支架沿用 {@code DecreeMageGameTest}：从未加入的真实服务端玩家，每个测试一个服务器任务，并在 {@code finally} 中恢复所有全局
 * 状态；领域服务的世界刻由手动调用。</p>
 */
public final class DecreeHandsGameTest implements FabricGameTest {
    /** Slot ids of the player's own screen handler. / 玩家自身界面处理器中的槽位编号。 */
    private static final int HANDLER_BACKPACK_FIRST = 9;
    private static final int HANDLER_HOTBAR_FIRST = 36;
    private static final int HANDLER_OFF_HAND = 45;

    /** 禁止移动: no jump for the bound; 禁止疾跑: no sprint starts and a running one is cleared. */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void noJumpAndNoSprint(TestContext context) {
        Stage stage = new Stage(context);
        try {
            ServerPlayerEntity mage = stage.join("dhj_mage", SparkDlcRoles.decreeMage(), 0.0, 0.0, null);
            ServerPlayerEntity bound = stage.join("dhj_bound", SparkDlcRoles.tomatoHead(), 2.0, 0.0, null);
            ServerPlayerEntity free = stage.join("dhj_free", SparkDlcRoles.tomatoHead(), 0.0, 0.0, null);
            free.setPosition(stage.centre.add(0.0, 0.0, 16.0));

            check(jumps(bound) && jumps(free), "everybody jumps before the decree");
            stage.open(mage, Decree.MOVEMENT);
            check(DecreeHands.refusesJump(bound) && DecreeHands.refusesJump(mage) && !DecreeHands.refusesJump(free),
                    "MOVEMENT binds those inside, the mage included");
            bound.setVelocity(Vec3d.ZERO);
            check(!jumps(bound) && bound.getVelocity().y == 0.0, "a bound player's jump does nothing: "
                    + bound.getVelocity());
            check(jumps(free), "a player outside jumps");
            bound.setSprinting(true);
            check(bound.isSprinting(), "MOVEMENT is no sprint ban");
            bound.setSprinting(false);
            stage.end(mage);
            check(jumps(bound), "and jumps again after the domain");

            // Full stamina, so Wathe's own sprint limit clears nobody's sprint in the ticks below.
            // 体力充足，下面的 tick 中 Wathe 自己的疾跑限制不会清除任何人的疾跑。
            for (ServerPlayerEntity runner : List.of(bound, free)) {
                PlayerStaminaComponent stamina = PlayerStaminaComponent.KEY.get(runner);
                stamina.setSprintingTicks(200.0F);
                stamina.setExhausted(false);
            }
            free.setSprinting(true);
            bound.setSprinting(true);
            bound.tickMovement();
            check(bound.isSprinting() && free.isSprinting(), "everybody sprints before the decree");
            stage.open(mage, Decree.SPRINT);
            check(bound.isSprinting(), "the decree itself waits for the player's own tick");
            bound.tickMovement();
            free.tickMovement();
            check(!bound.isSprinting() && free.isSprinting(), "a running sprint is cleared inside, not outside");
            bound.setSprinting(true);
            check(!bound.isSprinting(), "and no sprint starts");
            check(jumps(bound), "SPRINT is no jump ban");
            stage.end(mage);
            bound.setSprinting(true);
            check(bound.isSprinting(), "free to sprint after the domain");
        } finally {
            stage.restore();
        }
        context.complete();
    }

    /** 禁止盲视: Blindness and Darkness are refused and removed, 禁止光明's included; everything else lands. */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void noNewBlindness(TestContext context) {
        Stage stage = new Stage(context);
        try {
            ServerPlayerEntity lightMage = stage.join("dhb_light", SparkDlcRoles.decreeMage(), 0.0, 0.0, null);
            ServerPlayerEntity sightMage = stage.join("dhb_sight", SparkDlcRoles.decreeMage(), 20.0, 0.0, null);
            // 10 blocks from both mages; the other stands 5 blocks behind the first mage, 25 from the second.
            // 距两位法师各 10 格；另一人站在第一位法师身后 5 格，距第二位 25 格。
            ServerPlayerEntity both = stage.join("dhb_both", SparkDlcRoles.tomatoHead(), 10.0, 0.0, null);
            ServerPlayerEntity lightOnly = stage.join("dhb_lightonly", SparkDlcRoles.tomatoHead(), -5.0, 0.0, null);

            check(both.addStatusEffect(blindness(200)) && both.addStatusEffect(darkness(200)),
                    "Blindness and Darkness land before the decree");
            stage.open(sightMage, Decree.BLINDNESS);
            check(Decrees.isRestricted(both, Decree.BLINDNESS) && !Decrees.isRestricted(lightOnly, Decree.BLINDNESS),
                    "BLINDNESS binds only those within 15 blocks of its mage");
            check(!both.hasStatusEffect(StatusEffects.BLINDNESS) && !both.hasStatusEffect(StatusEffects.DARKNESS),
                    "what was there is removed");
            check(!both.addStatusEffect(blindness(200)) && !both.addStatusEffect(darkness(200), lightOnly)
                    && !both.hasStatusEffect(StatusEffects.BLINDNESS) && !both.hasStatusEffect(StatusEffects.DARKNESS),
                    "new Blindness and Darkness are refused, from any source");
            check(both.addStatusEffect(new StatusEffectInstance(StatusEffects.WEAKNESS, 200))
                    && both.hasStatusEffect(StatusEffects.WEAKNESS), "another effect lands as ever");
            check(lightOnly.addStatusEffect(blindness(40)) && lightOnly.removeStatusEffect(StatusEffects.BLINDNESS),
                    "a player outside is blinded as ever");

            stage.open(lightMage, Decree.LIGHT);
            check(Decrees.isRestricted(both, Decree.LIGHT) && Decrees.isRestricted(lightOnly, Decree.LIGHT),
                    "LIGHT binds both");
            check(lightOnly.hasStatusEffect(StatusEffects.BLINDNESS) && lightOnly.hasStatusEffect(StatusEffects.DARKNESS),
                    "LIGHT darkens the player BLINDNESS does not bind");
            check(!both.hasStatusEffect(StatusEffects.BLINDNESS) && !both.hasStatusEffect(StatusEffects.DARKNESS),
                    "and not the one it binds");
            DecreeDomainService.tick(stage.world);
            check(!both.hasStatusEffect(StatusEffects.BLINDNESS) && !both.hasStatusEffect(StatusEffects.DARKNESS),
                    "nor a tick later");

            stage.end(sightMage);
            check(both.hasStatusEffect(StatusEffects.BLINDNESS) && both.hasStatusEffect(StatusEffects.DARKNESS),
                    "when BLINDNESS ends, the LIGHT that still runs lands at once");
            stage.end(lightMage);
            check(!both.hasStatusEffect(StatusEffects.BLINDNESS) && both.addStatusEffect(blindness(40)),
                    "and after both the player is blinded as ever");
        } finally {
            stage.restore();
        }
        context.complete();
    }

    /** 禁止切换物品: the selected slot, pick-item, the off-hand swap, the drop and the clicks that touch a hand. */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void noSwitchingTheHeldItem(TestContext context) {
        Stage stage = new Stage(context);
        // Wathe itself refuses drops and hand swaps of living players while the train HUD is on; it is turned off here
        // so that every refusal below is the decree's own.
        // 列车 HUD 开启时 Wathe 自身会拒绝存活玩家的丢弃与换手；这里将其关闭，使下面的每次拒绝都来自律令本身。
        TrainWorldComponent train = TrainWorldComponent.KEY.get(stage.world);
        boolean hudBefore = train.hasHud();
        try {
            train.setHud(false);
            List<String> heard = new ArrayList<>();
            ServerPlayerEntity mage = stage.join("dhh_mage", SparkDlcRoles.decreeMage(), 0.0, 0.0, null);
            ServerPlayerEntity bound = stage.join("dhh_bound", SparkDlcRoles.tomatoHead(), 2.0, 0.0, heard);
            ServerPlayerEntity free = stage.join("dhh_free", SparkDlcRoles.tomatoHead(), 0.0, 0.0, null);
            free.setPosition(stage.centre.add(0.0, 0.0, 16.0));
            for (ServerPlayerEntity player : List.of(bound, free)) {
                player.getInventory().selectedSlot = 0;
                player.getInventory().setStack(0, new ItemStack(Items.STONE, 3));
                player.getInventory().setStack(1, new ItemStack(Items.STICK));
                player.getInventory().setStack(9, new ItemStack(Items.DIRT));
            }

            // The free player first: every action below is allowed in the faked round, so a refusal is the decree's.
            // 先看自由玩家：下列每个动作在伪造对局中都被允许，因此拒绝只能来自律令。
            stage.open(mage, Decree.HOTBAR);
            check(DecreeHands.locksHands(bound) && !DecreeHands.locksHands(free), "HOTBAR binds those inside");
            select(free, 1);
            check(free.getInventory().selectedSlot == 1, "a player outside switches slots");
            select(free, 0);
            act(free, PlayerActionC2SPacket.Action.SWAP_ITEM_WITH_OFFHAND);
            check(free.getOffHandStack().isOf(Items.STONE) && free.getMainHandStack().isEmpty(),
                    "a player outside swaps hands");
            act(free, PlayerActionC2SPacket.Action.SWAP_ITEM_WITH_OFFHAND);
            act(free, PlayerActionC2SPacket.Action.DROP_ITEM);
            check(free.getMainHandStack().getCount() == 2, "a player outside drops: " + free.getMainHandStack());
            click(free, HANDLER_HOTBAR_FIRST, 0, SlotActionType.PICKUP);
            check(free.currentScreenHandler.getCursorStack().isOf(Items.STONE), "a player outside clicks the held slot");
            click(free, HANDLER_HOTBAR_FIRST, 0, SlotActionType.PICKUP);

            sent(bound).clear();
            heard.clear();
            select(bound, 1);
            check(bound.getInventory().selectedSlot == 0, "a bound player's slot switch is refused");
            check(sent(bound).stream().anyMatch(packet -> packet instanceof UpdateSelectedSlotS2CPacket back
                    && back.getSlot() == 0), "and the selected slot is sent back");
            check(heard.contains(Decrees.BLOCKED_KEY), "and the player is told: " + heard);
            sent(bound).clear();
            select(bound, 0);
            check(sent(bound).stream().noneMatch(packet -> packet instanceof UpdateSelectedSlotS2CPacket),
                    "a request for the slot already selected is no switch");

            bound.networkHandler.onPickFromInventory(new PickFromInventoryC2SPacket(9));
            check(bound.getInventory().selectedSlot == 0 && bound.getMainHandStack().isOf(Items.STONE)
                    && bound.getInventory().getStack(9).isOf(Items.DIRT), "pick-item is refused");
            act(bound, PlayerActionC2SPacket.Action.SWAP_ITEM_WITH_OFFHAND);
            check(bound.getMainHandStack().isOf(Items.STONE) && bound.getOffHandStack().isEmpty(),
                    "the off-hand swap is refused");
            act(bound, PlayerActionC2SPacket.Action.DROP_ITEM);
            act(bound, PlayerActionC2SPacket.Action.DROP_ALL_ITEMS);
            check(bound.getMainHandStack().getCount() == 3, "both drops are refused: " + bound.getMainHandStack());

            click(bound, HANDLER_HOTBAR_FIRST, 0, SlotActionType.PICKUP);
            check(bound.currentScreenHandler.getCursorStack().isEmpty() && bound.getMainHandStack().getCount() == 3,
                    "a click on the selected slot is refused");
            click(bound, HANDLER_OFF_HAND, 0, SlotActionType.PICKUP);
            click(bound, HANDLER_BACKPACK_FIRST, 0, SlotActionType.SWAP);
            click(bound, HANDLER_BACKPACK_FIRST, 0, SlotActionType.QUICK_MOVE);
            click(bound, HANDLER_HOTBAR_FIRST, 1, SlotActionType.THROW);
            check(bound.getMainHandStack().getCount() == 3 && bound.getInventory().getStack(9).isOf(Items.DIRT)
                    && bound.getOffHandStack().isEmpty(), "so are the off-hand slot, a number-key swap, a shift-click "
                    + "and a throw from the held slot");
            click(bound, HANDLER_HOTBAR_FIRST + 1, 0, SlotActionType.PICKUP);
            check(bound.currentScreenHandler.getCursorStack().isOf(Items.STICK),
                    "a click on another slot is no switch: HOTBAR is no inventory ban");
            click(bound, HANDLER_HOTBAR_FIRST + 1, 0, SlotActionType.PICKUP);
            check(bound.getInventory().getStack(1).isOf(Items.STICK), "and back");

            stage.end(mage);
            select(bound, 1);
            check(bound.getInventory().selectedSlot == 1, "free to switch after the domain");
        } finally {
            train.setHud(hudBefore);
            // What the free player dropped. / 自由玩家丢出的物品。
            stage.world.getEntitiesByClass(ItemEntity.class, new Box(stage.centre, stage.centre).expand(24.0),
                    item -> item.getStack().isOf(Items.STONE)).forEach(Entity::discard);
            stage.restore();
        }
        context.complete();
    }

    /** 禁止打开背包: no click, no button, no container; an open container is closed. */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void noInventory(TestContext context) {
        Stage stage = new Stage(context);
        try {
            List<String> heard = new ArrayList<>();
            ServerPlayerEntity mage = stage.join("dhi_mage", SparkDlcRoles.decreeMage(), 0.0, 0.0, null);
            ServerPlayerEntity bound = stage.join("dhi_bound", SparkDlcRoles.tomatoHead(), 2.0, 0.0, heard);
            ServerPlayerEntity free = stage.join("dhi_free", SparkDlcRoles.tomatoHead(), 0.0, 0.0, null);
            free.setPosition(stage.centre.add(0.0, 0.0, 16.0));
            for (ServerPlayerEntity player : List.of(bound, free)) {
                player.getInventory().selectedSlot = 0;
                player.getInventory().setStack(1, new ItemStack(Items.STICK));
            }
            check(opensChest(bound) && bound.currentScreenHandler != bound.playerScreenHandler,
                    "a container opens before the decree");

            stage.open(mage, Decree.INVENTORY);
            check(DecreeHands.locksInventory(bound) && !DecreeHands.locksInventory(free), "INVENTORY binds those inside");
            check(bound.currentScreenHandler == bound.playerScreenHandler, "the open container is closed");
            heard.clear();
            check(!opensChest(bound) && bound.currentScreenHandler == bound.playerScreenHandler,
                    "and none opens");
            check(heard.contains(Decrees.BLOCKED_KEY), "and the player is told: " + heard);
            click(bound, HANDLER_HOTBAR_FIRST + 1, 0, SlotActionType.PICKUP);
            check(bound.currentScreenHandler.getCursorStack().isEmpty() && bound.getInventory().getStack(1)
                    .isOf(Items.STICK), "a click in the own inventory is refused");
            bound.networkHandler.onButtonClick(new ButtonClickC2SPacket(bound.currentScreenHandler.syncId, 0));
            select(bound, 1);
            check(bound.getInventory().selectedSlot == 1, "INVENTORY is no slot lock");

            check(opensChest(free) && free.currentScreenHandler != free.playerScreenHandler,
                    "a player outside opens a container");
            DecreeDomainService.tick(stage.world);
            check(free.currentScreenHandler != free.playerScreenHandler, "and it stays open");
            free.closeHandledScreen();
            click(free, HANDLER_HOTBAR_FIRST + 1, 0, SlotActionType.PICKUP);
            check(free.currentScreenHandler.getCursorStack().isOf(Items.STICK), "and clicks in the inventory");

            stage.end(mage);
            check(opensChest(bound), "free to open a container after the domain");
            bound.closeHandledScreen();
            click(bound, HANDLER_HOTBAR_FIRST + 1, 0, SlotActionType.PICKUP);
            check(bound.currentScreenHandler.getCursorStack().isOf(Items.STICK), "and to click");
        } finally {
            stage.restore();
        }
        context.complete();
    }

    /** 禁止发言: the server's chat gate refuses and the voice rule's predicate mutes; outside, neither. */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void noSpeech(TestContext context) {
        Stage stage = new Stage(context);
        try {
            List<String> heard = new ArrayList<>();
            ServerPlayerEntity mage = stage.join("dhs_mage", SparkDlcRoles.decreeMage(), 0.0, 0.0, null);
            ServerPlayerEntity bound = stage.join("dhs_bound", SparkDlcRoles.tomatoHead(), 2.0, 0.0, heard);
            ServerPlayerEntity free = stage.join("dhs_free", SparkDlcRoles.tomatoHead(), 0.0, 0.0, null);
            free.setPosition(stage.centre.add(0.0, 0.0, 16.0));
            check(mayChat(bound) && mayChat(free) && !DecreeHands.isSilenced(bound), "everybody speaks before");

            stage.open(mage, Decree.SPEECH);
            check(DecreeHands.isSilenced(bound) && DecreeHands.isSilenced(mage) && !DecreeHands.isSilenced(free),
                    "the voice rule mutes those inside, the mage included");
            heard.clear();
            check(!mayChat(bound), "the chat gate refuses a bound player");
            check(heard.contains(Decrees.BLOCKED_KEY), "and the player is told: " + heard);
            check(!mayCommandMessage(bound.getCommandSource()), "/me and /say are refused as well");
            check(mayChat(free) && mayCommandMessage(free.getCommandSource()), "a player outside chats");
            check(mayCommandMessage(stage.world.getServer().getCommandSource()), "the console is never silenced");

            stage.end(mage);
            check(mayChat(bound) && mayCommandMessage(bound.getCommandSource()) && !DecreeHands.isSilenced(bound),
                    "free to speak after the domain");
        } finally {
            stage.restore();
        }
        context.complete();
    }

    // ---- Drivers / 驱动 ----

    /** A jump as the player class counts it: its statistic rises only when {@code jump()} was not refused. */
    private static boolean jumps(ServerPlayerEntity player) {
        var jump = Stats.CUSTOM.getOrCreateStat(Stats.JUMP);
        int before = player.getStatHandler().getStat(jump);
        player.jump();
        return player.getStatHandler().getStat(jump) > before;
    }

    private static StatusEffectInstance blindness(int ticks) {
        return new StatusEffectInstance(StatusEffects.BLINDNESS, ticks);
    }

    private static StatusEffectInstance darkness(int ticks) {
        return new StatusEffectInstance(StatusEffects.DARKNESS, ticks);
    }

    private static void select(ServerPlayerEntity player, int slot) {
        player.networkHandler.onUpdateSelectedSlot(new UpdateSelectedSlotC2SPacket(slot));
    }

    private static void act(ServerPlayerEntity player, PlayerActionC2SPacket.Action action) {
        player.networkHandler.onPlayerAction(new PlayerActionC2SPacket(action, BlockPos.ORIGIN, Direction.DOWN));
    }

    /** A slot click as the client sends it, with the handler's current revision. / 客户端发送的槽位点击，带界面处理器当前的修订号。 */
    private static void click(ServerPlayerEntity player, int slot, int button, SlotActionType action) {
        player.networkHandler.onClickSlot(new ClickSlotC2SPacket(player.currentScreenHandler.syncId,
                player.currentScreenHandler.getRevision(), slot, button, action, ItemStack.EMPTY,
                new Int2ObjectOpenHashMap<>()));
    }

    private static boolean opensChest(ServerPlayerEntity player) {
        return player.openHandledScreen(new SimpleNamedScreenHandlerFactory(
                (syncId, inventory, opener) -> GenericContainerScreenHandler.createGeneric9x3(syncId, inventory),
                Text.literal("chest"))).isPresent();
    }

    private static boolean mayChat(ServerPlayerEntity player) {
        return ServerMessageEvents.ALLOW_CHAT_MESSAGE.invoker().allowChatMessage(
                SignedMessage.ofUnsigned(player.getUuid(), "hello"), player,
                MessageType.params(MessageType.CHAT, player));
    }

    private static boolean mayCommandMessage(ServerCommandSource source) {
        return ServerMessageEvents.ALLOW_COMMAND_MESSAGE.invoker().allowCommandMessage(
                SignedMessage.ofUnsigned("hello"), source, MessageType.params(MessageType.SAY_COMMAND, source));
    }

    private static List<Packet<?>> sent(ServerPlayerEntity player) {
        return ((ListeningNetworkHandler) player.networkHandler).sent;
    }

    /**
     * One faked running round and its cast. Everything it changes is put back in {@link #restore}.
     * 一场伪造的进行中对局及其参与者。它改动的一切都在 {@link #restore} 中恢复。
     */
    private static final class Stage {
        final ServerWorld world;
        final GameWorldComponent game;
        final Vec3d centre;
        private final Map<UUID, ServerPlayerEntity> online;
        private final List<ServerPlayerEntity> playerList;
        private final List<ServerPlayerEntity> cast = new ArrayList<>();
        private final GameWorldComponent.GameStatus statusBefore;

        Stage(TestContext context) {
            world = context.getWorld();
            game = GameWorldComponent.KEY.get(world);
            online = onlinePlayers(world);
            playerList = playerList(world);
            statusBefore = game.getGameStatus();
            centre = Vec3d.ofBottomCenter(context.getAbsolutePos(new BlockPos(4, 2, 4)));
            // See BodyDamageGameTest.Round: a test may start inside the fade of Wathe's own stop at server start.
            // 见 BodyDamageGameTest.Round：测试可能在服务器启动时 Wathe 自身停止流程的淡出期间开始。
            if (statusBefore == GameWorldComponent.GameStatus.STOPPING && game.getRoles().isEmpty()) {
                game.setGameStatus(GameWorldComponent.GameStatus.INACTIVE);
            }
            check(!game.isRunning(), "no round runs when a test starts: " + statusBefore);
            check(DecreeDomainService.activeDomains().isEmpty(), "no domain is left over from another test");
            game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
        }

        /** Opens the mage's domain for ten seconds; everyone inside is bound at once. / 展开法师的领域十秒；其中所有人立即被约束。 */
        void open(ServerPlayerEntity mage, Decree decree) {
            DecreeDomainService.open(mage, decree, world.getTime() + 200L);
        }

        /** Ends the mage's domain and frees its players, as the end of the tick does. / 结束法师的领域并像刻末那样解除约束。 */
        void end(ServerPlayerEntity mage) {
            DecreeDomainService.end(mage.getUuid());
            DecreeDomainService.tick(world);
        }

        Box area() {
            return new Box(centre, centre).expand(24.0);
        }

        ServerPlayerEntity join(String name, Role role, double east, double south, @Nullable List<String> heard) {
            ServerPlayerEntity player = newPlayer(world, name, heard);
            player.setPosition(centre.add(east, 0.0, south));
            game.addRole(player, role);
            cast.add(player);
            check(world.spawnEntity(player) && world.getPlayers().contains(player), name + " is in the world");
            online.put(player.getUuid(), player);
            playerList.add(player);
            check(GameFunctions.isPlayerPlayingAndAlive(player), "the faked round counts " + name + " as alive");
            return player;
        }

        void restore() {
            // Ends every domain of this world and frees its players while they are still there.
            // 在玩家仍在场时结束本世界的所有领域并解除约束。
            GameEvents.ON_FINISH_FINALIZE.invoker().onFinishFinalize(world, game);
            for (ServerPlayerEntity player : cast) {
                UUID uuid = player.getUuid();
                DecreeDomainService.end(uuid);
                world.getEntitiesByClass(PlayerBodyEntity.class, area(),
                        corpse -> !corpse.isRemoved() && uuid.equals(corpse.getPlayerUuid())).forEach(Entity::discard);
                online.remove(uuid, player);
                playerList.remove(player);
                game.getRoles().remove(uuid);
                game.getGameProfiles().remove(uuid);
                ((GameWorldComponentAccessor) game).sparkdlc$getDeadPlayers().remove(uuid);
                player.remove(Entity.RemovalReason.DISCARDED);
            }
            DecreeDomainService.tick(world);
            if (game.getGameStatus() != statusBefore) {
                game.setGameStatus(statusBefore);
            }
        }
    }

    @SuppressWarnings("unchecked")
    private static List<ServerPlayerEntity> playerList(ServerWorld world) {
        try {
            Field field = PlayerManager.class.getDeclaredField("players");
            field.setAccessible(true);
            return (List<ServerPlayerEntity>) field.get(world.getServer().getPlayerManager());
        } catch (ReflectiveOperationException e) {
            throw new GameTestException("the player manager has no player list: " + e);
        }
    }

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

    private static ServerPlayerEntity newPlayer(ServerWorld world, String name, @Nullable List<String> heard) {
        UUID uuid = UUID.nameUUIDFromBytes(("sparkdlc-gametest-decree-hands-" + name).getBytes(StandardCharsets.UTF_8));
        ServerPlayerEntity player = new ServerPlayerEntity(world.getServer(), world, new GameProfile(uuid, name),
                SyncedClientOptions.createDefault());
        new ListeningNetworkHandler(player, heard);
        check(player.networkHandler != null && !player.isSpectator() && !player.isCreative(),
                "a new server player is connected and in survival");
        return player;
    }

    /** Sends nothing; keeps the translation key of every chat or action-bar line. / 不发送；记下每条文本的翻译键。 */
    private static final class ListeningNetworkHandler extends ServerPlayNetworkHandler {
        private final @Nullable List<String> heard;
        final List<Packet<?>> sent = new ArrayList<>();

        ListeningNetworkHandler(ServerPlayerEntity player, @Nullable List<String> heard) {
            super(player.getServer(), new ClientConnection(NetworkSide.CLIENTBOUND), player,
                    ConnectedClientData.createDefault(player.getGameProfile(), false));
            this.heard = heard;
        }

        @Override
        public void send(Packet<?> packet, @Nullable PacketCallbacks callbacks) {
            sent.add(packet);
            if (heard != null && packet instanceof GameMessageS2CPacket message
                    && message.content().getContent() instanceof TranslatableTextContent text) {
                heard.add(text.getKey());
            }
        }
    }

    private static void check(boolean condition, String what) {
        if (!condition) {
            throw new GameTestException(what);
        }
    }
}
