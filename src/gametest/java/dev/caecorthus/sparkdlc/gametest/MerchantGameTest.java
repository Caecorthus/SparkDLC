package dev.caecorthus.sparkdlc.gametest;

import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.caecorthus.sparkdlc.block.vending.VendingCurrency;
import dev.caecorthus.sparkdlc.block.vending.VendingOffer;
import dev.caecorthus.sparkdlc.component.WitchPlayerComponent;
import dev.caecorthus.sparkdlc.merchant.MerchantComponent;
import dev.caecorthus.sparkdlc.merchant.MerchantReplay;
import dev.caecorthus.sparkdlc.merchant.MerchantService;
import dev.caecorthus.sparkdlc.net.BuyFromMerchantC2SPacket;
import dev.caecorthus.sparkdlc.net.MerchantViewS2CPacket;
import dev.caecorthus.sparkdlc.net.SaveMerchantC2SPacket;
import dev.caecorthus.sparkdlc.net.VendingMachineViewS2CPacket;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import dev.doctor4t.wathe.record.GameRecordEvent;
import dev.doctor4t.wathe.record.GameRecordManager;
import dev.doctor4t.wathe.record.GameRecordTypes;
import dev.doctor4t.wathe.record.replay.ReplayRegistry;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.passive.VillagerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.ClientConnection;
import net.minecraft.network.NetworkSide;
import net.minecraft.network.PacketCallbacks;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.play.PlayerInteractEntityC2SPacket;
import net.minecraft.network.packet.s2c.common.CustomPayloadS2CPacket;
import net.minecraft.screen.NamedScreenHandlerFactory;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ConnectedClientData;
import net.minecraft.server.network.ServerPlayNetworkHandler;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;
import net.minecraft.text.Text;
import net.minecraft.text.TranslatableTextContent;
import net.minecraft.util.Hand;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.Difficulty;
import net.minecraft.world.GameMode;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.OptionalInt;
import java.util.UUID;
import java.util.concurrent.locks.LockSupport;

/**
 * Merchants on a real server: the click, the purchase, the copy of a map and the command. What editing and buying do
 * beyond finding the mob is the vending machine's and tested there ({@link VendingMachineGameTest}).
 * 在真实服务器上检查商人：点击、购买、地图副本与命令。除找到该生物之外，编辑与购买的行为都属于售货机，并在那里测试
 * （{@link VendingMachineGameTest}）。
 */
public final class MerchantGameTest implements FabricGameTest {
    static final Vec3d STALL = new Vec3d(2.5, 1.0, 2.5);
    /** In front of the stall, within every player's reach. / 摊位前方，在任何玩家的交互距离之内。 */
    static final Vec3d NEAR = new Vec3d(2.5, 1.0, 4.5);
    /** Far outside the structure, out of reach. / 远在结构之外，超出交互距离。 */
    private static final Vec3d FAR = new Vec3d(2.5, 1.0, 40.5);

    static final VendingOffer COINS =
            new VendingOffer(new ItemStack(Items.BREAD, 3), VendingCurrency.COIN, 5);
    static final VendingOffer MANA =
            new VendingOffer(new ItemStack(Items.APPLE, 2), VendingCurrency.MANA, 3);

    /**
     * Any role buys, a killer here and a civilian elsewhere, in the currency of the offer, and the round's record
     * names the currency: coins as a shop purchase of Wathe's, mana as the merchant's own event.
     * 任何职业都能以商品所用的货币购买（这里是杀手，其他测试里是平民），对局记录写明货币：金币记为 Wathe 的商店购买，魔力记为商人
     * 自己的事件。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void anyRoleBuysWithCoinsAndManaAndTheRecordNamesThem(TestContext context) {
        ServerWorld world = context.getWorld();
        VillagerEntity merchant = merchant(context, COINS, MANA);
        TestPlayer buyer = player(context, "merchant-killer", 0, GameMode.ADVENTURE);
        inRound(buyer, WatheRoles.KILLER, () -> {
            PlayerShopComponent shop = PlayerShopComponent.KEY.get(buyer);
            WitchPlayerComponent witch = WitchPlayerComponent.KEY.get(buyer);
            shop.setBalance(12);
            witch.setMana(10);
            GameRecordManager.startMatch(world, GameWorldComponent.KEY.get(world));
            try {
                MerchantService.buy(buyer, new BuyFromMerchantC2SPacket(merchant.getId(), 0, COINS));
                MerchantService.buy(buyer, new BuyFromMerchantC2SPacket(merchant.getId(), 1, MANA));
                check(buyer.getInventory().count(Items.BREAD) == 3 && buyer.getInventory().count(Items.APPLE) == 2,
                        "both goods were handed over");
                check(shop.getBalance() == 7 && witch.getMana() == 7,
                        "each price was charged once, in its own currency: " + shop.getBalance() + " coins, "
                                + witch.getMana() + " mana");
                GameRecordManager.MatchRecord match = GameRecordManager.getCurrentMatch();
                check(recorded(match, GameRecordTypes.SHOP_PURCHASE).size() == 1, "one coin purchase is recorded");
                List<GameRecordEvent> other = recorded(match, MerchantReplay.PURCHASE_EVENT_TYPE);
                check(other.size() == 1, "one mana purchase is recorded");
                Text line = ReplayRegistry.getFormatter(MerchantReplay.PURCHASE_EVENT_TYPE)
                        .format(other.getFirst(), match, world);
                check(line != null && line.getContent() instanceof TranslatableTextContent content
                                && content.getArg(2) instanceof Text price
                                && price.getContent() instanceof TranslatableTextContent named
                                && named.getKey().endsWith(".mana"),
                        "the replay line names mana: " + line);
            } finally {
                GameRecordManager.endMatch(world);
            }
        });
        context.complete();
    }

    /** Too poor, out of reach, changed goods, not bound any more: nothing is sold or charged. / 钱不够、够不到、货品已变、已解除绑定：什么都不卖，也不扣费。 */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aPurchaseTheServerCannotConfirmIsRefused(TestContext context) {
        VillagerEntity merchant = merchant(context, COINS, MANA);
        TestPlayer buyer = player(context, "merchant-buyer", 0, GameMode.ADVENTURE);
        ViewHandler views = new ViewHandler(buyer);
        PlayerShopComponent shop = PlayerShopComponent.KEY.get(buyer);
        BuyFromMerchantC2SPacket buy = new BuyFromMerchantC2SPacket(merchant.getId(), 0, COINS);
        inRound(buyer, WatheRoles.CIVILIAN, () -> {
            shop.setBalance(4);
            MerchantService.buy(buyer, buy);
            check("gui.sparkdlc.vending_machine.notice.not_enough".equals(views.lastNotice()),
                    "four coins are not five: " + views.lastNotice());

            shop.setBalance(50);
            stand(context, buyer, FAR);
            MerchantService.buy(buyer, buy);
            check(views.opened.size() == 1, "a purchase out of reach is not even answered");

            stand(context, buyer, NEAR);
            stock(context, merchant, MANA, COINS);
            MerchantService.buy(buyer, buy);
            check("gui.sparkdlc.vending_machine.notice.changed".equals(views.lastNotice()),
                    "another offer stands in that slot now: " + views.lastNotice());

            stock(context, merchant, COINS);
            MerchantComponent.KEY.get(merchant).unbind();
            MerchantService.buy(buyer, buy);
            check(shop.getBalance() == 50 && buyer.getInventory().isEmpty(), "a refused purchase sold or charged something");
        });
        context.complete();
    }

    /**
     * In a round a villager is scenery, a bound one a shop. Both packets a right-click can send
     * open one screen between them, never vanilla trading. Only a creative operator who sneaks
     * with an empty hand gets the editor.
     * 对局中村民是布景，绑定后的村民是商店。一次右键可能发送的两个数据包合起来只打开一个界面，绝不打开原版交易。只有空手潜行的
     * 创造模式管理员会得到编辑界面。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aClickInARoundOpensABoundVillagersShopOnce(TestContext context) {
        VillagerEntity merchant = merchant(context, COINS);
        VillagerEntity plain = villager(context);
        TestPlayer visitor = player(context, "merchant-visitor", 0, GameMode.ADVENTURE);
        ViewHandler views = new ViewHandler(visitor);
        inRound(visitor, WatheRoles.CIVILIAN, () -> {
            views.click(plain, false);
            check(views.opened.isEmpty() && visitor.currentScreenHandler == visitor.playerScreenHandler,
                    "an unbound villager stays locked during a round");
            // Goods in the hand make no difference to a buyer. / 手里拿着东西对买家没有影响。
            visitor.setStackInHand(Hand.MAIN_HAND, new ItemStack(Items.BREAD));
            views.click(merchant, true);
            check(views.opened.equals(List.of(VendingMachineViewS2CPacket.Mode.OPEN_SHOP)),
                    "one click opens the shop once: " + views.opened);
            check(visitor.currentScreenHandler == visitor.playerScreenHandler, "vanilla trading opened");
        });

        TestPlayer operator = player(context, "merchant-operator", 2, GameMode.CREATIVE);
        ViewHandler editor = new ViewHandler(operator);
        editor.click(merchant, false);
        editor.click(merchant, true);
        check(editor.opened.equals(List.of(VendingMachineViewS2CPacket.Mode.OPEN_SHOP,
                VendingMachineViewS2CPacket.Mode.OPEN_EDITOR)), "only a sneaking operator edits: " + editor.opened);
        context.complete();
    }

    /** The binding is in the entity's own NBT, which is what a map copy restores; an unbound mob saves nothing. / 绑定位于实体自身的 NBT 中，地图副本恢复的正是它；未绑定的生物什么都不保存。 */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theMerchantSurvivesACopyOfTheEntity(TestContext context) {
        VillagerEntity merchant = merchant(context, COINS, VendingOffer.EMPTY, MANA);
        Entity copy = copyOf(context.getWorld(), merchant);
        check(MerchantComponent.isMerchant(copy), "the copy is a merchant");
        List<VendingOffer> goods = MerchantComponent.KEY.get(copy).offers();
        check(goods.size() == 3 && goods.get(0).sameAs(COINS) && goods.get(1).isEmpty() && goods.get(2).sameAs(MANA),
                "the copy sells the same goods in the same slots: " + goods);
        check(copy.isInvulnerable() && ((MobEntity) copy).isAiDisabled(), "the copy stays where it stands");
        check(!MerchantComponent.isMerchant(copyOf(context.getWorld(), villager(context))), "an ordinary villager is no merchant");
        context.complete();
    }

    /** The command binds a mob as it is and gives it back as it was. / 命令原样绑定生物，解除后恢复原状。 */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theCommandBindsAndUnbinds(TestContext context) {
        VillagerEntity villager = villager(context);
        TestPlayer operator = player(context, "merchant-binder", 4, GameMode.CREATIVE);
        ViewHandler views = new ViewHandler(operator);
        String id = villager.getUuidAsString();
        check(!run(operator, "sparkdlc merchant unbind " + id), "an ordinary villager cannot be unbound");
        check(run(operator, "sparkdlc merchant bind " + id) && MerchantComponent.isMerchant(villager)
                && villager.isInvulnerable() && villager.isAiDisabled() && villager.isPersistent(), "bind");
        check(views.opened.equals(List.of(VendingMachineViewS2CPacket.Mode.OPEN_EDITOR)), "bind opens the editor");
        check(!run(operator, "sparkdlc merchant bind " + id), "a merchant cannot be bound again");
        check(run(operator, "sparkdlc merchant unbind " + id) && !MerchantComponent.isMerchant(villager)
                && !villager.isInvulnerable() && !villager.isAiDisabled(), "unbind");
        TestPlayer guest = player(context, "merchant-guest", 0, GameMode.CREATIVE);
        check(!run(guest, "sparkdlc merchant bind " + id), "a player without the admin node binds nothing");
        context.complete();
    }

    /** Wathe makes every round's server Peaceful: a bound zombie stays there, an ordinary one goes. / Wathe 会把每局的服务器设为和平难度：绑定的僵尸保留，普通僵尸消失。 */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aHostileMerchantStaysInPeaceful(TestContext context) {
        MinecraftServer server = context.getWorld().getServer();
        MobEntity merchant = context.spawnEntity(EntityType.ZOMBIE, STALL);
        MobEntity plain = context.spawnEntity(EntityType.ZOMBIE, STALL);
        MerchantComponent.KEY.get(merchant).bind();
        Difficulty before = context.getWorld().getDifficulty();
        server.setDifficulty(Difficulty.PEACEFUL, true);
        try {
            merchant.checkDespawn();
            plain.checkDespawn();
        } finally {
            server.setDifficulty(before, true);
        }
        check(plain.isRemoved(), "an ordinary zombie stayed in Peaceful");
        check(!merchant.isRemoved(), "Peaceful removed a merchant");
        context.complete();
    }

    /**
     * Two loaded copies of a map hold the same mob under one UUID: the command acts on the one in its own world, here
     * the later of the two, which vanilla's lookup does not reach.
     * 两个已加载的地图副本以同一 UUID 持有同一生物：命令作用于其所在世界中的那一个；这里是两者中靠后的世界，原版的查找到不了它。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, tickLimit = 1200)
    public void theCommandActsOnTheMobOfItsOwnWorld(TestContext context) {
        ServerWorld other = context.getWorld().getServer().getWorld(World.NETHER);
        VillagerEntity first = villager(context);
        Entity twin = copyOf(other, first);
        twin.setNoGravity(true);
        twin.refreshPositionAndAngles(8.5, 100.0, 8.5, 0.0F, 0.0F);
        other.setChunkForced(0, 0, true);
        other.getChunk(0, 0);
        check(other.spawnEntity(twin), "the twin did not spawn");
        context.createTimedTaskRunner()
                // The twin can be looked up some ticks after its chunk was asked for. / 请求区块数刻之后才能查找到它。
                .createAndAdd(() -> await(other.getEntity(first.getUuid()) == twin, "the other world has no twin"))
                .createAndAddReported(() -> {
                    ServerCommandSource source = other.getServer().getCommandSource().withWorld(other).withSilent();
                    boolean bound = run(source, "sparkdlc merchant bind " + first.getUuidAsString());
                    boolean here = MerchantComponent.isMerchant(twin) && !MerchantComponent.isMerchant(first);
                    twin.discard();
                    other.setChunkForced(0, 0, false);
                    check(bound && here, "the command did not bind the mob of its own world");
                })
                .completeIfSuccessful();
    }

    // -----------------------------------------------------------------------------------------------------------------

    /** Keeps the merchant views the server sends its player, and sends nothing. / 记下服务端发给该玩家的商人视图，不发送任何数据。 */
    static final class ViewHandler extends ServerPlayNetworkHandler {
        final List<VendingMachineViewS2CPacket.Mode> opened = new ArrayList<>();
        /** Every other packet by its name, so a test sees a screen of another mod. / 其余每个数据包的名字，让测试看到其他模组的界面。 */
        final List<String> others = new ArrayList<>();
        private @Nullable Text notice;

        ViewHandler(ServerPlayerEntity player) {
            super(player.getServer(), new ClientConnection(NetworkSide.CLIENTBOUND), player,
                    ConnectedClientData.createDefault(player.getGameProfile(), false));
        }

        @Override
        public void send(Packet<?> packet, @Nullable PacketCallbacks callbacks) {
            if (packet instanceof CustomPayloadS2CPacket custom && custom.payload() instanceof MerchantViewS2CPacket view) {
                opened.add(view.mode());
                notice = view.notice().orElse(null);
            } else {
                others.add(packet instanceof CustomPayloadS2CPacket custom
                        ? custom.payload().getId().id().toString() : packet.getClass().getSimpleName());
            }
        }

        /** Both packets a right-click can send. / 一次右键可能发送的两个数据包。 */
        void click(Entity target, boolean sneaking) {
            onPlayerInteractEntity(PlayerInteractEntityC2SPacket.interactAt(target, sneaking, Hand.MAIN_HAND, Vec3d.ZERO));
            onPlayerInteractEntity(PlayerInteractEntityC2SPacket.interact(target, sneaking, Hand.MAIN_HAND));
        }

        @Nullable String lastNotice() {
            return notice != null && notice.getContent() instanceof TranslatableTextContent content
                    ? content.getKey() : null;
        }
    }

    /** A fake player with a chosen permission level, as in {@link VendingMachineGameTest}. / 具有指定权限等级的假玩家，与 {@link VendingMachineGameTest} 相同。 */
    static final class TestPlayer extends FakePlayer {
        private final int permissionLevel;
        /** How many container screens were opened for it. / 为它打开过多少个容器界面。 */
        int screens;

        private TestPlayer(ServerWorld world, GameProfile profile, int permissionLevel) {
            super(world, profile);
            this.permissionLevel = permissionLevel;
        }

        @Override
        protected int getPermissionLevel() {
            return permissionLevel;
        }

        @Override
        public OptionalInt openHandledScreen(@Nullable NamedScreenHandlerFactory factory) {
            screens++;
            return OptionalInt.empty();
        }
    }

    static TestPlayer player(TestContext context, String name, int permissionLevel, GameMode mode) {
        TestPlayer player = new TestPlayer(context.getWorld(), new GameProfile(UUID.randomUUID(), name), permissionLevel);
        player.changeGameMode(mode);
        stand(context, player, NEAR);
        return player;
    }

    static void stand(TestContext context, ServerPlayerEntity player, Vec3d relative) {
        Vec3d pos = context.getAbsolute(relative);
        player.refreshPositionAndAngles(pos.x, pos.y, pos.z, 180.0F, 0.0F);
    }

    private static VillagerEntity villager(TestContext context) {
        return context.spawnEntity(EntityType.VILLAGER, STALL);
    }

    private static VillagerEntity merchant(TestContext context, VendingOffer... offers) {
        VillagerEntity villager = villager(context);
        MerchantComponent.KEY.get(villager).bind();
        stock(context, villager, offers);
        return villager;
    }

    /** Stocks the merchant through the editor's own path. / 经由编辑界面自身的路径进货。 */
    static void stock(TestContext context, MobEntity merchant, VendingOffer... offers) {
        TestPlayer operator = player(context, "merchant-stock", 2, GameMode.CREATIVE);
        MerchantService.save(operator, new SaveMerchantC2SPacket(merchant.getId(), 0, offers.length, List.of(offers)));
        check(MerchantComponent.KEY.get(merchant).offers().size() == offers.length, "the merchant was not stocked");
    }

    private static Entity copyOf(ServerWorld world, Entity entity) {
        Entity copy = EntityType.VILLAGER.create(world);
        copy.readNbt(entity.writeNbt(new NbtCompound()));
        return copy;
    }

    static boolean run(ServerPlayerEntity player, String command) {
        return run(player.getCommandSource(), command);
    }

    static boolean run(ServerCommandSource source, String command) {
        try {
            return source.getServer().getCommandManager().getDispatcher().execute(command, source) > 0;
        } catch (CommandSyntaxException refused) {
            return false;
        }
    }

    private static List<GameRecordEvent> recorded(GameRecordManager.MatchRecord match, String type) {
        return match.getEvents().stream().filter(event -> type.equals(event.type())).toList();
    }

    /** One server task, so no tick and no other test sees the round ({@link VendingMachineGameTest}). / 全部在同一个服务器任务内，因此没有任何 tick 或其他测试会看到这局对局（{@link VendingMachineGameTest}）。 */
    static void inRound(ServerPlayerEntity player, Role role, Runnable body) {
        GameWorldComponent game = GameWorldComponent.KEY.get(player.getServerWorld());
        GameWorldComponent.GameStatus before = game.getGameStatus();
        game.addRole(player.getUuid(), role);
        game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
        try {
            body.run();
        } finally {
            game.getRoles().remove(player.getUuid());
            game.setGameStatus(before);
        }
    }

    /**
     * A check the task runner repeats every tick. The test server ticks without a pause while chunks load in real time,
     * so each failed try gives the loading a moment.
     * 由任务执行器每 tick 重试的检查。测试服务器不间断地 tick，而区块加载需要真实时间，因此每次未通过都给加载留出片刻。
     */
    static void await(boolean condition, String rule) {
        if (!condition) {
            LockSupport.parkNanos(2_000_000L);
        }
        check(condition, rule);
    }

    static void check(boolean condition, String rule) {
        if (!condition) {
            throw new GameTestException(rule);
        }
    }
}
