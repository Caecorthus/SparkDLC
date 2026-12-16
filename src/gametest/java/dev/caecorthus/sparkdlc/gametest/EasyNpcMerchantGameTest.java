package dev.caecorthus.sparkdlc.gametest;

import dev.caecorthus.sparkdlc.block.vending.VendingOffer;
import dev.caecorthus.sparkdlc.component.WitchPlayerComponent;
import dev.caecorthus.sparkdlc.gametest.MerchantGameTest.TestPlayer;
import dev.caecorthus.sparkdlc.gametest.MerchantGameTest.ViewHandler;
import dev.caecorthus.sparkdlc.merchant.MerchantComponent;
import dev.caecorthus.sparkdlc.net.BuyFromMerchantC2SPacket;
import dev.caecorthus.sparkdlc.net.VendingMachineViewS2CPacket;
import dev.caecorthus.sparkdlc.role.special.operator.OperatorRole;
import dev.caecorthus.sparkdlc.round.mapreset.slime.NativeSlimeWorld;
import dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeMapSnapshot;
import dev.caecorthus.sparkdlc.round.mapreset.slime.storage.SlimeTemplateStore;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.entity.Entity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.damage.DamageSources;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.item.Items;
import net.minecraft.network.packet.c2s.common.CustomPayloadC2SPacket;
import net.minecraft.registry.Registries;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import static dev.caecorthus.sparkdlc.gametest.MerchantGameTest.await;
import static dev.caecorthus.sparkdlc.gametest.MerchantGameTest.check;
import static dev.caecorthus.sparkdlc.gametest.MerchantGameTest.run;

/**
 * Merchants that are NPCs of the real Easy NPC mod. Runs only with {@code -PeasyNpc}, which puts the mod on the
 * runtime ({@code build.gradle}); nothing here is compiled against it, so it is driven by entity ids, entity NBT and
 * its commands, as a map maker drives it.
 * 由真实的 Easy NPC 模组的 NPC 充当的商人。只在带 {@code -PeasyNpc} 时运行，该参数把模组加入运行环境（{@code build.gradle}）；
 * 这里没有任何代码针对它编译，因此与地图作者一样，通过实体 id、实体 NBT 与它的命令来使用它。
 */
public final class EasyNpcMerchantGameTest implements FabricGameTest {
    private static final String HUMANOID = "easy_npc:humanoid";
    private static final String VILLAGER = "easy_npc:villager";
    /** The NPC next to whoever runs the command, as the documentation writes it. / 命令执行者身旁的 NPC，写法与文档一致。 */
    private static final String NEAREST = "@e[type=easy_npc:humanoid,distance=..5,limit=1,sort=nearest]";

    private static final String TALKS = "{ActionData:{ActionEventSet:{ON_INTERACTION:[{Type:\"OPEN_DEFAULT_DIALOG\"}]}},"
            + "DialogData:{DialogDataSet:[{Label:\"hi\",Name:\"hi\",Texts:[{Text:\"hi\"}]}],Type:\"STANDARD\"}}";
    private static final String TRADES = "{ActionData:{ActionEventSet:{ON_INTERACTION:[{Type:\"OPEN_TRADING_SCREEN\"}]}},"
            + "TradingData:{TradingDataSet:{MaxUses:64,Type:\"BASIC\"}},Offers:{Inventory:{},Recipes:{Recipes:[{"
            + "buy:{id:\"minecraft:emerald\",count:1},sell:{id:\"minecraft:bread\",count:1},maxUses:64}]}}}";
    private static final String ATTACKABLE =
            "{EntityAttribute:{IsAttackableByPlayers:1b,IsAttackableByMonsters:1b,IsInvulnerable:0b}}";

    private static final String DIALOG_PACKET = "easy_npc:open_menu_callback_message";
    private static final int COPY_TICK_LIMIT = 20000;

    /** Bound, the NPC's own dialog stays shut and it sells to any role, through the packets a client sends. / 绑定后，NPC 自己的对话不再打开，并通过客户端发送的数据包卖给任何职业。 */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "easy_npc")
    public void aTalkingNpcSellsToAnOperatorInsteadOfTalking(TestContext context) {
        MobEntity npc = summon(context, HUMANOID, TALKS);
        Visit before = visit(context, npc, WatheRoles.CIVILIAN, false);
        check(before.views.others.contains(DIALOG_PACKET), "the unbound NPC does not talk, so this proves nothing: "
                + before.views.others);
        sellsTo(context, npc, OperatorRole.ROLE);
        context.complete();
    }

    /** The same for an NPC that extends the vanilla villager, which a round locks until it is bound. / 继承原版村民的 NPC 同样如此；在绑定之前，对局会锁定它。 */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "easy_npc")
    public void aTradingVillagerNpcSellsToAKillerInsteadOfTrading(TestContext context) {
        MobEntity npc = summon(context, VILLAGER, TRADES);
        TestPlayer customer = MerchantGameTest.player(context, "npc-customer", 0, GameMode.ADVENTURE);
        new ViewHandler(customer).click(npc, false);
        check(customer.screens > 0, "the unbound NPC does not trade, so this proves nothing");
        check(visit(context, npc, WatheRoles.CIVILIAN, false).player.screens == 0, "a round leaves an unbound villager open");
        sellsTo(context, npc, WatheRoles.KILLER);
        context.complete();
    }

    /** Easy NPC decides about damage by its own switches; a merchant is safe whatever they say, and stands still. / Easy NPC 按自己的开关决定是否受伤；无论开关如何，商人都是安全的，并且站着不动。 */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "easy_npc", tickLimit = 400)
    public void aBoundNpcIsNeitherHurtNorMoved(TestContext context) {
        MobEntity npc = summon(context, HUMANOID, ATTACKABLE);
        TestPlayer attacker = MerchantGameTest.player(context, "npc-attacker", 0, GameMode.SURVIVAL);
        DamageSources sources = context.getWorld().getDamageSources();
        check(npc.damage(sources.playerAttack(attacker), 1.0F), "the NPC cannot be attacked, so this proves nothing");
        bind(context, npc);
        float health = npc.getHealth();
        for (DamageSource source : List.of(sources.playerAttack(attacker), sources.generic(), sources.inFire(),
                sources.explosion(attacker, attacker))) {
            npc.timeUntilRegen = 0;
            check(!npc.damage(source, 5.0F) && npc.getHealth() == health, "hurt by " + source.getName());
        }
        context.waitAndRun(20, () -> {
            Vec3d stands = npc.getPos();
            context.waitAndRun(200, () -> {
                check(npc.isAlive() && npc.getPos().equals(stands), "moved from " + stands + " to " + npc.getPos());
                context.complete();
            });
        });
    }

    /**
     * Two loaded copies of a map each hold the NPC with its goods, the round reset leaves it, and deleting it in an
     * editing copy that is thrown away takes it from that copy only: not from the others, not from the next one.
     * 地图的两个已加载副本各自持有带着货品的 NPC，对局重置会留下它；在随后被丢弃的编辑副本中删除它，只影响那个副本：其他副本与下一个副本都不受影响。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "easy_npc_copies", tickLimit = COPY_TICK_LIMIT)
    public void everyCopyOfTheMapKeepsTheNpcAndItsGoods(TestContext context) {
        MobEntity npc = summon(context, HUMANOID, TALKS);
        bind(context, npc);
        Copies copies = new Copies(context.getWorld(), npc);
        context.createTimedTaskRunner()
                .createAndAddReported(() -> {
                    copies.capture();
                    copies.open(false);
                    copies.open(true);
                })
                .createAndAdd(() -> await(copies.holds(0) && copies.holds(1), "a copy has no NPC"))
                .expectMinDurationAndRun(40, () -> {
                    copies.checkGoods(0);
                    copies.checkGoods(1);
                    GameFunctions.finalizeGame(copies.world(0));
                    ServerCommandSource editor = context.getWorld().getServer().getCommandSource().withSilent()
                            .withWorld(copies.world(1)).withPosition(npc.getPos());
                    check(run(editor, "easy_npc delete " + NEAREST), "the NPC was not deleted");
                })
                .expectMinDurationAndRun(40, () -> {
                    check(!copies.holds(1), "the NPC is still in the editing copy");
                    check(copies.holds(0) && npc.isAlive(), "the delete reached another world");
                    copies.checkGoods(0);
                    copies.close(1);
                    copies.open(false);
                })
                .createAndAdd(() -> await(copies.holds(2), "the next copy has no NPC"))
                .expectMinDurationAndRun(40, () -> {
                    check(copies.holds(2), "the next copy lost the NPC again");
                    copies.checkGoods(2);
                    copies.close(2);
                    check(copies.holds(0), "closing one copy took the NPC from another");
                    copies.close(0);
                })
                .completeIfSuccessful();
    }

    /** The commands under "Placing a merchant with Easy NPC" in {@code docs/roles/CONTEXT.md}, as written there. / {@code docs/roles/CONTEXT.md} 中“Placing a merchant with Easy NPC”一条里的命令，与其写法一致。 */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "easy_npc")
    public void theDocumentedCommandsWork(TestContext context) {
        TestPlayer author = MerchantGameTest.player(context, "npc-author", 4, GameMode.CREATIVE);
        new ViewHandler(author);
        for (String command : List.of(
                "summon easy_npc:humanoid ~ ~ ~",
                "easy_npc name set " + NEAREST + " \"药铺老板\"",
                "easy_npc skin set variant " + NEAREST + " FARMER_01",
                "easy_npc rotate " + NEAREST + " 180",
                "sparkdlc merchant bind " + NEAREST,
                "sparkdlc merchant edit " + NEAREST,
                "sparkdlc merchant unbind " + NEAREST,
                "easy_npc delete " + NEAREST)) {
            check(run(author, command), "/" + command);
        }
        context.complete();
    }

    // -----------------------------------------------------------------------------------------------------------------

    private record Visit(TestPlayer player, ViewHandler views) {
    }

    /** One right-click on the NPC in a round. / 对局中对 NPC 的一次右键点击。 */
    private static Visit visit(TestContext context, MobEntity npc, Role role, boolean buys) {
        TestPlayer player = MerchantGameTest.player(context, "npc-visitor", 0, GameMode.ADVENTURE);
        ViewHandler views = new ViewHandler(player);
        MerchantGameTest.inRound(player, role, () -> {
            views.click(npc, false);
            if (buys) {
                check(views.opened.equals(List.of(VendingMachineViewS2CPacket.Mode.OPEN_SHOP)) && views.others.isEmpty()
                        && player.screens == 0, "one click opens our shop alone: " + views.opened + views.others);
                buyBoth(player, views, npc);
            }
        });
        return new Visit(player, views);
    }

    private static void sellsTo(TestContext context, MobEntity npc, Role role) {
        bind(context, npc);
        visit(context, npc, role, true);
    }

    private static void buyBoth(TestPlayer player, ViewHandler views, MobEntity npc) {
        PlayerShopComponent.KEY.get(player).setBalance(12);
        WitchPlayerComponent.KEY.get(player).setMana(10);
        views.onCustomPayload(new CustomPayloadC2SPacket(
                new BuyFromMerchantC2SPacket(npc.getId(), 0, MerchantGameTest.COINS)));
        views.onCustomPayload(new CustomPayloadC2SPacket(
                new BuyFromMerchantC2SPacket(npc.getId(), 2, MerchantGameTest.MANA)));
        check(player.getInventory().count(Items.BREAD) == 3 && player.getInventory().count(Items.APPLE) == 2,
                "both goods were handed over: " + views.lastNotice());
        check(PlayerShopComponent.KEY.get(player).getBalance() == 7 && WitchPlayerComponent.KEY.get(player).getMana() == 7,
                "each price was charged once, in its own currency");
    }

    /** {@code /summon} at the stall, then the NPC that stands there. / 在摊位处执行 {@code /summon}，然后取得站在那里的 NPC。 */
    private static MobEntity summon(TestContext context, String type, String nbt) {
        Vec3d stall = context.getAbsolute(MerchantGameTest.STALL);
        ServerCommandSource source = context.getWorld().getServer().getCommandSource().withSilent()
                .withWorld(context.getWorld()).withPosition(stall);
        check(run(source, String.format(Locale.ROOT, "summon %s ~ ~ ~ %s", type, nbt)), "summon " + type);
        for (Entity entity : context.getWorld().iterateEntities()) {
            if (entity.getPos().equals(stall) && entity instanceof MobEntity mob
                    && Registries.ENTITY_TYPE.getId(mob.getType()).equals(Identifier.of(type))) {
                return mob;
            }
        }
        throw new IllegalStateException("No " + type + " stands at " + stall);
    }

    private static void bind(TestContext context, MobEntity npc) {
        TestPlayer author = MerchantGameTest.player(context, "npc-binder", 4, GameMode.CREATIVE);
        new ViewHandler(author);
        check(run(author, "sparkdlc merchant bind " + npc.getUuidAsString()), "bind");
        MerchantGameTest.stock(context, npc, MerchantGameTest.COINS, VendingOffer.EMPTY, MerchantGameTest.MANA);
    }

    /** Copies of the test world made by the mod's own map storage. / 由模组自身的地图存储制作的测试世界副本。 */
    private static final class Copies {
        private final ServerWorld source;
        private final UUID npc;
        private final ChunkPos chunk;
        private final String mapId;
        private final List<NativeSlimeWorld> worlds = new ArrayList<>();
        private SlimeTemplateStore store;

        Copies(ServerWorld source, MobEntity npc) {
            this.source = source;
            this.npc = npc.getUuid();
            this.chunk = npc.getChunkPos();
            this.mapId = source.getRegistryKey().getValue().toString();
        }

        void capture() {
            try {
                store = new SlimeTemplateStore(Files.createTempDirectory("sparkdlc-easy-npc-").resolve("templates"));
                SlimeMapSnapshot.capture(source).write(store);
            } catch (IOException failure) {
                throw new UncheckedIOException(failure);
            }
        }

        void open(boolean editor) {
            try {
                SlimeTemplateStore.Archive archive = store.open(mapId);
                NativeSlimeWorld copy = editor
                        ? NativeSlimeWorld.createEditor(source.getServer(), source.getRegistryKey(), archive)
                        : NativeSlimeWorld.create(source.getServer(), source.getRegistryKey(), archive);
                copy.activate();
                // The copy inherits the list of forced chunks without their tickets: take the chunk off it first.
                // 副本继承了强制加载区块的列表，但没有对应的票据：先把该区块从列表中移除。
                copy.world().setChunkForced(chunk.x, chunk.z, false);
                copy.world().setChunkForced(chunk.x, chunk.z, true);
                worlds.add(copy);
            } catch (IOException failure) {
                throw new UncheckedIOException(failure);
            }
        }

        ServerWorld world(int index) {
            return worlds.get(index).world();
        }

        boolean holds(int index) {
            return world(index).getEntity(npc) != null;
        }

        void checkGoods(int index) {
            List<VendingOffer> goods = MerchantComponent.KEY.get(world(index).getEntity(npc)).offers();
            check(goods.size() == 3 && goods.get(0).sameAs(MerchantGameTest.COINS) && goods.get(1).isEmpty()
                    && goods.get(2).sameAs(MerchantGameTest.MANA), "copy " + index + " sells " + goods);
        }

        void close(int index) {
            try {
                worlds.get(index).close();
            } catch (IOException failure) {
                throw new UncheckedIOException(failure);
            }
        }
    }
}
