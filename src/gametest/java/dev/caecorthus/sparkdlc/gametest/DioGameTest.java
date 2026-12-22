package dev.caecorthus.sparkdlc.gametest;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.SparkDlcDeathReasons;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.caecorthus.sparkdlc.SparkDlcSounds;
import dev.caecorthus.sparkdlc.attack.api.AttackOutcome;
import dev.caecorthus.sparkdlc.attack.api.Attacks;
import dev.caecorthus.sparkdlc.attack.api.DeathCause;
import dev.caecorthus.sparkdlc.compat.noellesroles.NoellesRoleIds;
import dev.caecorthus.sparkdlc.cooldown.api.CooldownKind;
import dev.caecorthus.sparkdlc.cooldown.api.CooldownSlot;
import dev.caecorthus.sparkdlc.cooldown.api.ForcedCooldowns;
import dev.caecorthus.sparkdlc.faction.api.FactionIds;
import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.caecorthus.sparkdlc.health.BodyHealthComponent;
import dev.caecorthus.sparkdlc.health.BodyHit;
import dev.caecorthus.sparkdlc.health.BodyPart;
import dev.caecorthus.sparkdlc.health.HealthModeComponent;
import dev.caecorthus.sparkdlc.item.staticrope.StaticRopeRules;
import dev.caecorthus.sparkdlc.mixin.wathe.GameWorldComponentAccessor;
import dev.caecorthus.sparkdlc.role.civilian.decreemage.Decree;
import dev.caecorthus.sparkdlc.role.civilian.decreemage.DecreeDomainService;
import dev.caecorthus.sparkdlc.role.civilian.decreemage.Decrees;
import dev.caecorthus.sparkdlc.role.civilian.guardianangel.GuardianAngelEffects;
import dev.caecorthus.sparkdlc.role.killer.dio.DioCarnival;
import dev.caecorthus.sparkdlc.role.killer.dio.DioComponent;
import dev.caecorthus.sparkdlc.role.killer.dio.DioEntrance;
import dev.caecorthus.sparkdlc.role.killer.dio.DioFedBodyComponent;
import dev.caecorthus.sparkdlc.role.killer.dio.DioFeedPose;
import dev.caecorthus.sparkdlc.role.killer.dio.DioFeedService;
import dev.caecorthus.sparkdlc.role.killer.dio.DioRules;
import dev.caecorthus.sparkdlc.role.killer.dio.DioRules.FeedVerdict;
import dev.caecorthus.sparkdlc.role.killer.dio.DioRules.TimeStopVerdict;
import dev.caecorthus.sparkdlc.role.killer.dio.DioSunlightService;
import dev.caecorthus.sparkdlc.role.killer.dio.DioTimeStopService;
import dev.caecorthus.sparkdlc.sabotage.SabotageAccess;
import dev.caecorthus.sparkdlc.sound.EventSoundGroup;
import dev.caecorthus.sparkdlc.sound.EventSoundVolumeRules;
import dev.caecorthus.sparkdlc.timestop.TimeStopService;
import dev.caecorthus.sparkdlc.timestop.api.TimeStops;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.trait.api.TraitAssignmentReason;
import dev.caecorthus.sparkdlc.trait.api.TraitRemovalReason;
import dev.caecorthus.sparkdlc.trait.component.TraitPlayerComponent;
import dev.caecorthus.sparkdlc.trait.global.StandsFirmTrait;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.api.event.CanTargetBody;
import dev.doctor4t.wathe.api.event.ResetPlayer;
import dev.doctor4t.wathe.api.event.RoleAssigned;
import dev.doctor4t.wathe.cca.GameTimeComponent;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import dev.doctor4t.wathe.entity.PlayerBodyEntity;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.index.WatheEntities;
import dev.doctor4t.wathe.index.WatheItems;
import dev.doctor4t.wathe.util.ShopEntry;
import dev.doctor4t.wathe.util.ShopUtils;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.block.Blocks;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.attribute.EntityAttributeInstance;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.network.ClientConnection;
import net.minecraft.network.NetworkSide;
import net.minecraft.network.PacketCallbacks;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.common.SyncedClientOptions;
import net.minecraft.network.packet.s2c.play.GameMessageS2CPacket;
import net.minecraft.network.packet.s2c.play.OverlayMessageS2CPacket;
import net.minecraft.network.packet.s2c.play.PlaySoundS2CPacket;
import net.minecraft.registry.Registries;
import net.minecraft.server.PlayerManager;
import net.minecraft.server.network.ConnectedClientData;
import net.minecraft.server.network.ServerPlayNetworkHandler;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvent;
import net.minecraft.test.GameTest;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;
import net.minecraft.text.TranslatableTextContent;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * What belongs to Dio (owner 2026-12-09): the shop, the daylight burn, the corpse feeding and its charges, the time
 * stop on the shared key and the Final Carnival, in both damage modes where a death or a hit is involved, and the
 * entrance clip (2026-12-11). The deal with Jotaro is {@code DioJotaroPairingGameTest}'s.
 *
 * <p>The harness is that of {@code BarbarianBerserkGameTest}: real server players that never join (so nothing ticks
 * them: the tests tick the component, the burn's second and the Carnival's settle themselves), one server task per
 * test, a faked ACTIVE round, and a {@code close} that puts every global back, the server's tick manager included.
 * World time does not move inside one test, so a duration is checked as the absolute end tick it was given.</p>
 *
 * 属于迪奥的部分（所有者 2026-12-09）：商店、日光灼烧、吸食尸体及其充能、共享技能键上的时停，以及最后的狂欢；凡涉及死亡或受击的，
 * 两种伤害模式都测；还有出场语音（2026-12-11）。与承太郎的发牌由 {@code DioJotaroPairingGameTest} 负责。
 *
 * <p>测试支架沿用 {@code BarbarianBerserkGameTest}：从未加入的真实服务端玩家（因此没有任何东西会 tick 他们：组件、灼烧的每一秒与
 * 狂欢的结算都由测试自己驱动），每个测试一个服务器任务，伪造的 ACTIVE 回合，并在 {@code close} 中恢复所有全局状态，包括服务器的
 * tick 管理器。单个测试之内世界时间不会前进，因此时长以其得到的绝对结束刻来检查。</p>
 */
public final class DioGameTest implements FabricGameTest {
    private static final String BATCH = "dio";
    private static final float EAST = -90.0F;
    private static final float PROBE_DAMAGE = 7.0F;
    private static final BlockPos DIO_POS = new BlockPos(1, 2, 1);
    /** A body this listener refuses to everyone, set by one test for its span. / 此监听对所有人拒绝的尸体，由一个测试在其期间设置。 */
    private static volatile @Nullable UUID vetoedBody;

    static {
        CanTargetBody.EVENT.register((user, body) -> !body.getUuid().equals(vetoedBody));
    }

    // ---- Pure rules and registration / 纯规则与注册 ----

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = BATCH)
    public void theRulesCarryTheOwnersNumbers(TestContext context) {
        Role dio = SparkDlcRoles.dio();
        check(DioRules.ROLE_ID.equals(dio.identifier()) && DioRules.isDio(dio) && !DioRules.isDio(null),
                "the role id: " + dio.identifier());
        check(FactionIds.KILLER.equals(SparkFactionApi.resolveBaseFaction(dio)) && dio.canUseKiller(), "a killer");
        for (Role other : List.of(WatheRoles.CIVILIAN, WatheRoles.KILLER, SparkDlcRoles.maidSakuya(),
                SparkDlcRoles.jotaro())) {
            check(!DioRules.isDio(other), other.identifier() + " is no Dio");
        }
        check(DioRules.THROWING_KNIFE_PRICE == 120 && DioRules.THROWING_KNIFE_LATER_PRICE == 150
                && DioRules.LOCKPICK_PRICE == 50, "the shop's prices");
        check(DioRules.FEED_RANGE == 3.0D && DioRules.FEED_TICKS == 60 && DioRules.FEED_COINS == 30
                && DioRules.FEED_SPEED_TICKS == 100 && DioRules.FEED_SPEED_AMPLIFIER == 1, "the feed's numbers");
        for (int feed = 1; feed <= 16; feed++) {
            check(DioRules.feedGivesCharge(feed) == (feed % 3 == 1), "feeds 1, 4, 7... give a charge: " + feed);
            check(DioRules.feedUnlocksCarnival(feed) == (feed == 8), "the 8th feed unlocks the Carnival: " + feed);
        }
        check(DioRules.chargesAfterFeed(0, 1) == 1 && DioRules.chargesAfterFeed(1, 2) == 1
                && DioRules.chargesAfterFeed(1, 4) == 2 && DioRules.chargesAfterFeed(5, 7) == 5,
                "a charge per third feed, never more than five");
        check(DioRules.timeStopTicks(0) == 200 && DioRules.timeStopTicks(1) == 210 && DioRules.timeStopTicks(7) == 270
                && DioRules.TIME_STOP_COOLDOWN_TICKS == 300, "10 s + 0.5 s per earlier use, 15 s cooldown");
        check(DioRules.CARNIVAL_TICKS == 600 && DioRules.CARNIVAL_FEED_BONUS_TICKS == 600
                && DioRules.CARNIVAL_SPEED_BONUS == 0.30D && DioRules.SUN_LETHAL_SECONDS == 20, "the Carnival, the sun");

        check(DioRules.timeStopVerdict(true, true, true, false, false, false, false, true, 1, false)
                == TimeStopVerdict.TRY_START, "all met: start");
        check(DioRules.timeStopVerdict(false, true, true, false, false, false, false, true, 1, false)
                == TimeStopVerdict.REFUSE, "no Dio");
        check(DioRules.timeStopVerdict(true, false, true, false, false, false, false, true, 1, false)
                == TimeStopVerdict.REFUSE, "no round");
        check(DioRules.timeStopVerdict(true, true, false, false, false, false, false, true, 1, false)
                == TimeStopVerdict.REFUSE, "dead");
        check(DioRules.timeStopVerdict(true, true, true, true, false, false, false, true, 1, false)
                == TimeStopVerdict.REFUSE, "swallowed");
        check(DioRules.timeStopVerdict(true, true, true, false, true, false, false, true, 1, false)
                == TimeStopVerdict.REFUSE, "stunned");
        check(DioRules.timeStopVerdict(true, true, true, false, false, true, false, true, 1, false)
                == TimeStopVerdict.REFUSE, "role skills blocked");
        check(DioRules.timeStopVerdict(true, true, true, false, false, false, true, true, 1, false)
                == TimeStopVerdict.BUSY, "another stop runs");
        check(DioRules.timeStopVerdict(true, true, true, false, false, false, false, false, 1, false)
                == TimeStopVerdict.COOLING_DOWN, "cooling down");
        check(DioRules.timeStopVerdict(true, true, true, false, false, false, false, true, 0, false)
                == TimeStopVerdict.NO_CHARGE, "no charge");
        check(DioRules.timeStopVerdict(true, true, true, false, false, false, false, true, 1, true)
                == TimeStopVerdict.FEARED, "feared");

        check(DioRules.feedVerdict(true, true, true, false, false, true, true, false) == FeedVerdict.START, "feed");
        check(DioRules.feedVerdict(true, true, true, false, false, true, true, true) == FeedVerdict.EATEN, "eaten");
        check(DioRules.feedVerdict(true, true, true, false, false, true, false, false) != FeedVerdict.START, "too far");
        check(DioRules.feedVerdict(true, true, true, false, false, false, true, false) != FeedVerdict.START, "no real body");
        check(DioRules.feedVerdict(true, true, true, false, true, true, true, false) != FeedVerdict.START, "feeding");
        check(DioRules.feedVerdict(false, true, true, false, false, true, true, false) != FeedVerdict.START, "no Dio");

        check(DioRules.sunBurns(true, false, false) && !DioRules.sunBurns(false, false, false)
                && !DioRules.sunBurns(true, true, false) && !DioRules.sunBurns(true, false, true),
                "the sun burns by day, uncovered, outside a time stop");
        int[] total = new int[BodyPart.values().length];
        for (int second = 1; second <= DioRules.SUN_LETHAL_SECONDS; second++) {
            int[] points = DioRules.sunPoints(second);
            for (BodyPart part : BodyPart.values()) {
                total[part.ordinal()] += points[part.ordinal()];
            }
        }
        for (BodyPart part : BodyPart.values()) {
            check(total[part.ordinal()] == part.maxHealth(), "20 s of sun take " + part + " whole");
        }

        check(DioRules.carnivalAnswers(true, true, true, false, false, false, false, false, false), "a death is taken");
        check(!DioRules.carnivalAnswers(false, true, true, false, false, false, false, false, false), "no round");
        check(!DioRules.carnivalAnswers(true, false, true, false, false, false, false, false, false), "not alive");
        check(!DioRules.carnivalAnswers(true, true, false, false, false, false, false, false, false), "locked");
        check(!DioRules.carnivalAnswers(true, true, true, true, false, false, false, false, false), "spent");
        check(!DioRules.carnivalAnswers(true, true, true, false, true, false, false, false, false), "running");
        check(!DioRules.carnivalAnswers(true, true, true, false, false, true, false, false, false), "forced");
        check(!DioRules.carnivalAnswers(true, true, true, false, false, false, true, false, false), "terminal");
        check(!DioRules.carnivalAnswers(true, true, true, false, false, false, false, true, false), "positional");
        check(!DioRules.carnivalAnswers(true, true, true, false, false, false, false, false, true), "swallowed");

        check(SparkDlcDeathReasons.DIO_SUNLIGHT.equals(Identifier.of("sparkdlc", "dio_sunlight"))
                && SparkDlcDeathReasons.DIO_FINAL_CARNIVAL_END.equals(Identifier.of("sparkdlc", "dio_final_carnival_end")),
                "the two death reasons");
        check(SparkTraitsApi.isTerminalDeathReason(SparkDlcDeathReasons.DIO_FINAL_CARNIVAL_END)
                && !SparkTraitsApi.isTerminalDeathReason(SparkDlcDeathReasons.DIO_SUNLIGHT),
                "the Carnival's end is trait-terminal, the burn is not");
        context.complete();
    }

    // ---- Shop / 商店 ----

    /**
     * Dio's shop lists the Throwing Knives, the lockpick at Wathe's 50 and the static rope deployer in that order;
     * no row sells a blackout, under any id
     * (owner 2026-12-11: the lights sabotage lives on the killer tablet, which Dio has as a killer); the knife rows open
     * after a 45 s opening cooldown (owner 2026-12-12); buying hands out the real item for its price; no other role has
     * Dio's own rows. The first knife of a round costs 120 and every later one 150 (owner 2026-12-16): the 120 row is sold
     * out after one knife, the 150 row after it goes on selling.
     * 迪奥的商店依次是飞刀、按 Wathe 价格卖 50 的撬锁器和静力绳放置器；没有任何出售停电的
     * 行，无论用什么 id（所有者 2026-12-11：灯光破坏在杀手平板上，迪奥作为杀手拥有它）；飞刀条目有 45 秒开局冷却（所有者
     * 2026-12-12）；购买按价发放真实物品；其他职业没有迪奥的专属条目。每局第一把飞刀 120，之后每把 150（所有者 2026-12-16）：
     * 120 的一行卖出一把后售罄，其后 150 的一行继续出售。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = BATCH)
    public void theShopSellsTheKnifeAndTheLockpickAndNoBlackout(TestContext context) {
        try (Table table = new Table(context, "shop")) {
            ServerPlayerEntity dio = table.join("dio", SparkDlcRoles.dio(), DIO_POS, EAST, null);
            ServerPlayerEntity killer = table.join("killer", WatheRoles.KILLER, new BlockPos(3, 2, 1), EAST, null);
            ServerPlayerEntity civilian = table.join("civ", WatheRoles.CIVILIAN, new BlockPos(5, 2, 1), EAST, null);
            table.begin(false);
            List<ShopEntry> entries = ShopUtils.getShopEntriesForPlayer(dio);
            List<String> ids = entries.stream().map(ShopEntry::id).toList();
            check(ids.equals(List.of(DioRules.THROWING_KNIFE_ENTRY_ID, DioRules.THROWING_KNIFE_LATER_ENTRY_ID,
                            DioRules.LOCKPICK_ENTRY_ID, StaticRopeRules.SHOP_ENTRY_ID)),
                    "exactly the four rows, in order: " + ids);
            check(entries.get(0).price() == 120 && entries.get(1).price() == 150 && entries.get(2).price() == 50,
                    "the prices: " + entries.stream().map(ShopEntry::price).toList());
            check(entries.get(0).maxStock() == 1 && !entries.get(1).hasStockLimit(),
                    "one knife at 120, any number at 150 (owner 2026-12-16)");
            check(entries.get(0).stack().isOf(SparkDlcItems.throwingKnife())
                    && entries.get(1).stack().isOf(SparkDlcItems.throwingKnife())
                    && entries.get(2).stack().isOf(WatheItems.LOCKPICK), "the real items");
            check(entries.stream().noneMatch(entry -> entry.stack().isOf(WatheItems.BLACKOUT)),
                    "no row of Dio's shop sells a blackout: " + ids);
            check(SabotageAccess.hasSabotageIdentity(dio), "Dio has the sabotage page of the killer tablet");
            for (ServerPlayerEntity other : List.of(killer, civilian)) {
                List<String> otherIds = ShopUtils.getShopEntriesForPlayer(other).stream().map(ShopEntry::id).toList();
                check(!otherIds.contains(DioRules.THROWING_KNIFE_ENTRY_ID)
                                && !otherIds.contains(DioRules.THROWING_KNIFE_LATER_ENTRY_ID)
                                && !otherIds.contains(DioRules.LOCKPICK_ENTRY_ID),
                        other.getNameForScoreboard() + " has none of Dio's rows: " + otherIds);
            }
            check(DioRules.THROWING_KNIFE_OPENING_COOLDOWN_TICKS == 900
                    && entries.get(0).initialCooldownTicks() == DioRules.THROWING_KNIFE_OPENING_COOLDOWN_TICKS
                    && entries.get(1).initialCooldownTicks() == DioRules.THROWING_KNIFE_OPENING_COOLDOWN_TICKS
                    && entries.get(2).initialCooldownTicks() == 0,
                    "a 45 s opening cooldown on the knife rows only (owner 2026-12-12)");
            PlayerShopComponent shop = PlayerShopComponent.KEY.get(dio);
            shop.initializeShop(entries);
            shop.setBalance(500);
            check(shop.getRemainingCooldown(DioRules.THROWING_KNIFE_ENTRY_ID) == 900
                    && shop.getRemainingCooldown(DioRules.THROWING_KNIFE_LATER_ENTRY_ID) == 900
                    && !shop.isOnCooldown(DioRules.LOCKPICK_ENTRY_ID), "the opening cooldown starts with the shop");
            shop.tryBuy(0);
            shop.tryBuy(1);
            check(shop.getBalance() == 500 && count(dio, SparkDlcItems.throwingKnife()) == 0,
                    "no knife in the first 45 s, from either row: " + shop.getBalance());
            for (int tick = 0; tick < DioRules.THROWING_KNIFE_OPENING_COOLDOWN_TICKS; tick++) {
                shop.serverTick();
            }
            check(!shop.isOnCooldown(DioRules.THROWING_KNIFE_ENTRY_ID)
                    && !shop.isOnCooldown(DioRules.THROWING_KNIFE_LATER_ENTRY_ID), "the opening cooldown runs out");
            shop.tryBuy(0);
            check(shop.getBalance() == 380 && count(dio, SparkDlcItems.throwingKnife()) == 1,
                    "the first knife costs 120 and is the real item: " + shop.getBalance());
            shop.tryBuy(0);
            check(shop.getBalance() == 380 && count(dio, SparkDlcItems.throwingKnife()) == 1
                    && !shop.isInStock(DioRules.THROWING_KNIFE_ENTRY_ID),
                    "the 120 row is sold out after one knife: " + shop.getBalance());
            shop.tryBuy(1);
            shop.tryBuy(1);
            check(shop.getBalance() == 80 && count(dio, SparkDlcItems.throwingKnife()) == 3,
                    "every later knife costs 150: " + shop.getBalance());
            shop.tryBuy(2);
            check(shop.getBalance() == 30 && count(dio, WatheItems.LOCKPICK) == 1,
                    "the lockpick costs 50: " + shop.getBalance());
            shop.tryBuy(3);
            check(shop.getBalance() == 5 && count(dio, SparkDlcItems.staticRopeDeployer()) == 1,
                    "the static rope deployer costs 25: " + shop.getBalance());
        }
        context.complete();
    }

    // ---- Feeding / 吸食 ----

    /**
     * A feed: an empty main hand on a real body in reach starts a 3 s channel that marks the body, roots Dio and lays
     * him down; when it ends he has one feed, 30 coins, Speed II for 5 s and, on feeds 1, 4 and 7, a charge. A body is
     * fed on once; a body whose owner lives, a vetoed body and a body out of reach are refused; nobody else feeds.
     * 一次吸食：主手为空、对距离之内的真实尸体使用，开始 3 秒引导：标记尸体、定住迪奥并让他趴下；结束时他有一次吸食、30 金币、
     * 5 秒速度 II，并在第 1、4、7 次得到一次充能。每具尸体只能吸一次；主人还活着的尸体、被否决的尸体与够不着的尸体都被拒绝；
     * 其他人不能吸食。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = BATCH)
    public void feedingPaysCoinsSpeedAndCharges(TestContext context) {
        try (Table table = new Table(context, "feed")) {
            List<String> heard = new ArrayList<>();
            ServerPlayerEntity dio = table.join("dio", SparkDlcRoles.dio(), DIO_POS, EAST, heard);
            ServerPlayerEntity civilian = table.join("civ", WatheRoles.CIVILIAN, new BlockPos(1, 2, 3), EAST, null);
            table.begin(false);
            DioComponent state = DioComponent.KEY.get(dio);
            PlayerShopComponent shop = PlayerShopComponent.KEY.get(dio);
            shop.setBalance(0);
            PlayerBodyEntity first = table.body(new BlockPos(2, 2, 1), true);

            // An item in the main hand: the role's action is not asked. / 主手有物品：不询问职业动作。
            dio.setStackInHand(Hand.MAIN_HAND, new ItemStack(Items.STICK));
            UseEntityCallback.EVENT.invoker().interact(dio, table.world, Hand.MAIN_HAND, first, new EntityHitResult(first));
            check(!state.isFeeding() && !DioFedBodyComponent.isFed(first), "a full hand does not feed");
            dio.setStackInHand(Hand.MAIN_HAND, ItemStack.EMPTY);

            check(DioFeedService.tryFeed(civilian, first) == ActionResult.PASS && !DioFedBodyComponent.isFed(first)
                    && !DioComponent.KEY.get(civilian).isFeeding(), "a Civilian does not feed");

            // 禁止释放技能 (Decree Mage, 2026-12-09): inside such a domain no feed starts and the body stays unfed.
            // “禁止释放技能”（律令法师，2026-12-09）：在该领域内不会开始吸食，尸体保持未被吸食。
            DecreeDomainService.cast(civilian, Decree.SKILL);
            check(Decrees.isRestricted(dio, Decree.SKILL), "Dio stands bound in the domain");
            check(DioFeedService.tryFeed(dio, first) == ActionResult.PASS && !state.isFeeding()
                    && !DioFedBodyComponent.isFed(first), "a Dio bound by 禁止释放技能 starts no feed");
            DecreeDomainService.end(civilian.getUuid());
            DecreeDomainService.tick(table.world);

            ActionResult used = UseEntityCallback.EVENT.invoker().interact(dio, table.world, Hand.MAIN_HAND, first,
                    new EntityHitResult(first));
            check(used == ActionResult.SUCCESS && state.isFeeding() && state.feedTicksLeft() == 60,
                    "an empty hand starts the 3 s channel: " + used);
            check(DioFedBodyComponent.isFed(first) && !first.isRemoved(), "the body is marked and stays");
            check(dio.getAttributeValue(EntityAttributes.GENERIC_MOVEMENT_SPEED) == 0.0D && DioFeedPose.holds(dio),
                    "Dio is rooted and held down: " + dio.getAttributeValue(EntityAttributes.GENERIC_MOVEMENT_SPEED));
            check(heard.contains("message.sparkdlc.dio.feed.start"), "he is told: " + heard);
            PlayerBodyEntity second = table.body(new BlockPos(2, 2, 2), true);
            check(DioFeedService.tryFeed(dio, second) == ActionResult.PASS && !DioFedBodyComponent.isFed(second),
                    "no second feed while one runs");
            for (int tick = 0; tick < 59; tick++) {
                state.serverTick();
            }
            check(state.isFeeding() && state.feeds() == 0 && shop.getBalance() == 0, "nothing before the 3 s are over");
            state.serverTick();
            check(!state.isFeeding() && state.feeds() == 1 && shop.getBalance() == 30, "one feed, 30 coins");
            check(state.charges() == 1, "the first feed gives a charge");
            StatusEffectInstance speed = dio.getStatusEffect(StatusEffects.SPEED);
            check(speed != null && speed.getAmplifier() == 1 && speed.getDuration() == 100, "Speed II for 5 s: " + speed);
            check(dio.getAttributeInstance(EntityAttributes.GENERIC_MOVEMENT_SPEED)
                    .getModifier(DioRules.FEED_ROOT_MODIFIER_ID) == null && !DioFeedPose.holds(dio), "he is free again");
            check(heard.contains("message.sparkdlc.dio.feed.complete")
                    && heard.contains("message.sparkdlc.dio.time_stop.unlocked"), "he is told: " + heard);

            check(DioFeedService.tryFeed(dio, first) == ActionResult.FAIL && !state.isFeeding() && state.feeds() == 1
                    && heard.contains("message.sparkdlc.dio.feed.eaten"), "a body is fed on once");

            PlayerBodyEntity fake = table.body(new BlockPos(2, 2, 2), false);
            check(DioFeedService.tryFeed(dio, fake) == ActionResult.PASS && !DioFedBodyComponent.isFed(fake),
                    "a body whose owner is not dead is refused");
            PlayerBodyEntity vetoed = table.body(new BlockPos(2, 2, 2), true);
            vetoedBody = vetoed.getUuid();
            try {
                check(DioFeedService.tryFeed(dio, vetoed) == ActionResult.PASS && !DioFedBodyComponent.isFed(vetoed),
                        "a body another feature keeps from targeting is refused");
            } finally {
                vetoedBody = null;
            }
            PlayerBodyEntity far = table.body(new BlockPos(6, 2, 1), true);
            check(DioFeedService.tryFeed(dio, far) == ActionResult.PASS && !DioFedBodyComponent.isFed(far),
                    "a body 5 blocks away is out of reach");

            // Feeds 2 to 8: charges at 4 and 7, the Carnival at 8. / 第 2 到 8 次：第 4、7 次充能，第 8 次解锁狂欢。
            for (int feed = 2; feed <= 8; feed++) {
                feed(table, dio);
                check(state.feeds() == feed && shop.getBalance() == 30 * feed, "feed " + feed + " pays");
                check(state.charges() == (feed + 2) / 3, "charges after feed " + feed + ": " + state.charges());
                check(state.carnivalUnlocked() == (feed >= 8), "the Carnival unlocks at 8: " + feed);
            }
            check(heard.contains("message.sparkdlc.dio.final_carnival.unlocked"), "the unlock is announced: " + heard);
            for (int feed = 9; feed <= 16; feed++) {
                feed(table, dio);
            }
            check(state.feeds() == 16 && state.charges() == 5, "never more than five charges: " + state.charges());
        }
        context.complete();
    }

    // ---- Time stop / 时停 ----

    /**
     * The skill needs a charge and no cooldown; a start spends one charge, lasts 10 s + 0.5 s per earlier use and sets
     * the cooldown 15 s of world time ahead (world time stands in the stop, so it runs from the stop's end); a press
     * during any time stop is refused, told so and spends nothing; the stop ends with its owner's death.
     * 技能需要一次充能且不在冷却；成功开始会花费一次充能，持续 10 秒 + 此前每次使用 0.5 秒，并把冷却设在 15 秒世界时间之后（时停中
     * 世界时间静止，因此从时停结束算起）；任何时停期间的按键都被拒绝、得到提示且不花费任何东西；时停随发起者的死亡而结束。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = BATCH)
    public void theTimeStopSpendsAChargeAndGrowsWithEveryUse(TestContext context) {
        try (Table table = new Table(context, "stop")) {
            List<String> heard = new ArrayList<>();
            List<String> otherHeard = new ArrayList<>();
            ServerPlayerEntity dio = table.join("dio", SparkDlcRoles.dio(), DIO_POS, EAST, heard);
            ServerPlayerEntity other = table.join("other", SparkDlcRoles.dio(), new BlockPos(3, 2, 1), EAST, otherHeard);
            ServerPlayerEntity civilian = table.join("civ", WatheRoles.CIVILIAN, new BlockPos(5, 2, 1), EAST, null);
            table.begin(false);
            DioComponent state = DioComponent.KEY.get(dio);
            DioComponent otherState = DioComponent.KEY.get(other);
            long now = table.world.getTime();

            DioTimeStopService.tryUse(civilian);
            check(!TimeStops.isActive(dio), "a Civilian's press does nothing");
            DioTimeStopService.tryUse(dio);
            check(!TimeStops.isActive(dio) && heard.contains("message.sparkdlc.dio.time_stop.no_charges"),
                    "no charge, no time stop: " + heard);

            for (int feed = 0; feed < 4; feed++) {
                state.recordFeed();
                otherState.recordFeed();
            }
            check(state.charges() == 2 && otherState.charges() == 2, "two charges each");
            DioTimeStopService.tryUse(dio);
            check(TimeStops.isActive(dio) && TimeStops.remainingTicks(dio) == 200, "10 s: " + TimeStops.remainingTicks(dio));
            check(state.charges() == 1 && state.uses() == 1 && state.timeStopReadyTick() == now + 300,
                    "one charge spent, the cooldown 15 s of world time ahead");
            check(table.world.getServer().getTickManager().isFrozen(), "world time stands while the stop runs");
            check(!TimeStops.isFrozen(dio) && TimeStops.isFrozen(civilian), "Dio moves in his own stop, a Civilian does not");

            DioTimeStopService.tryUse(other);
            check(otherState.charges() == 2 && otherState.uses() == 0 && otherState.timeStopReadyTick() == 0L
                    && otherHeard.contains("message.sparkdlc.dio.time_stop.busy"),
                    "another Dio's press during the stop is refused for free: " + otherHeard);
            DioTimeStopService.tryUse(dio);
            check(state.charges() == 1 && state.uses() == 1 && heard.contains("message.sparkdlc.dio.time_stop.busy"),
                    "and so is his own");

            TimeStopService.endOn(table.world.getServer());
            check(!TimeStops.isActive(dio), "the stop is over");
            DioTimeStopService.tryUse(dio);
            check(!TimeStops.isActive(dio) && state.charges() == 1
                    && heard.contains("message.sparkdlc.dio.time_stop.cooldown"), "cooling down: " + heard);

            CooldownSlot slot = ForcedCooldowns.slots(dio, CooldownKind.ROLE_SKILL).stream()
                    .filter(candidate -> DioRules.TIME_STOP_SKILL_ID.equals(candidate.id())).findFirst()
                    .orElseThrow(() -> new GameTestException("Dio has the time-stop slot"));
            check(slot.nominalTicks().orElse(-1) == 300, "a 15 s nominal");
            check(ForcedCooldowns.slots(civilian, CooldownKind.ROLE_SKILL).stream()
                    .noneMatch(candidate -> DioRules.TIME_STOP_SKILL_ID.equals(candidate.id())), "a Civilian has no such slot");
            check(ForcedCooldowns.raise(dio, slot, 900) && state.timeStopCooldownRemaining(now) == 900
                    && state.charges() == 1, "a forced cooldown raises the ready tick and leaves the charges");

            state.setTimeStopReadyTick(0L);
            DioTimeStopService.tryUse(dio);
            check(TimeStops.isActive(dio) && TimeStops.remainingTicks(dio) == 210 && state.charges() == 0
                    && state.uses() == 2, "the second use lasts 10.5 s: " + TimeStops.remainingTicks(dio));

            GameFunctions.killPlayer(dio, true, null, GameConstants.DeathReasons.GUN, true);
            TimeStopService.tick(table.world.getServer());
            check(!TimeStops.isActive(other), "the stop ends with its owner's death");
        }
        context.complete();
    }

    /**
     * Owner 2026-12-12 ("计时员应该能在迪奥时停中移动（神父不行）"): the Time Keeper moves in Dio's time stop, the Priest and
     * a Civilian freeze; in the Maid Sakuya's stop the Time Keeper freezes too.
     * 所有者 2026-12-12（“计时员应该能在迪奥时停中移动（神父不行）”）：计时员能在迪奥的时停中行动，神父与平民被冻结；在女仆长咲夜的
     * 时停中计时员同样被冻结。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = BATCH)
    public void theTimeKeeperMovesInDiosStopAndThePriestDoesNot(TestContext context) {
        Role timeKeeper = WatheRoles.getRole(NoellesRoleIds.TIMEKEEPER);
        check(timeKeeper != null, "the Time Keeper role is registered");
        check(DioRules.movesInDiosTimeStop(timeKeeper, SparkDlcRoles.dio()), "the rule admits the Time Keeper");
        check(!DioRules.movesInDiosTimeStop(SparkDlcRoles.priest(), SparkDlcRoles.dio()), "never the Priest");
        check(!DioRules.movesInDiosTimeStop(WatheRoles.CIVILIAN, SparkDlcRoles.dio()), "nor a Civilian");
        check(!DioRules.movesInDiosTimeStop(timeKeeper, SparkDlcRoles.maidSakuya())
                && !DioRules.movesInDiosTimeStop(timeKeeper, null), "only in Dio's stops");
        try (Table table = new Table(context, "keeper")) {
            ServerPlayerEntity dio = table.join("dio", SparkDlcRoles.dio(), DIO_POS, EAST, null);
            ServerPlayerEntity keeper = table.join("keeper", timeKeeper, new BlockPos(3, 2, 1), EAST, null);
            ServerPlayerEntity priest = table.join("priest", SparkDlcRoles.priest(), new BlockPos(5, 2, 1), EAST, null);
            ServerPlayerEntity civilian = table.join("civ", WatheRoles.CIVILIAN, new BlockPos(1, 2, 3), EAST, null);
            ServerPlayerEntity sakuya = table.join("sakuya", SparkDlcRoles.maidSakuya(), new BlockPos(3, 2, 3), EAST,
                    null);
            table.listAll();
            table.begin(false);

            check(TimeStops.start(dio, 100, net.minecraft.text.Text.literal("test")), "Dio's time stop starts");
            check(!TimeStops.isFrozen(dio) && !TimeStops.isFrozen(keeper), "Dio and the Time Keeper move");
            check(TimeStops.isFrozen(priest) && TimeStops.isFrozen(civilian), "the Priest and a Civilian freeze");
            TimeStopService.endOn(table.world.getServer());

            check(TimeStops.start(sakuya, 100, net.minecraft.text.Text.literal("test")), "the Maid Sakuya's stop starts");
            check(TimeStops.isFrozen(keeper) && TimeStops.isFrozen(dio), "the Time Keeper freezes in anyone else's stop");
            TimeStopService.endOn(table.world.getServer());
        }
        context.complete();
    }

    // ---- Daylight / 日光 ----

    /**
     * Classic mode. Under the open sky by day Dio is set alight and dies at the 20th second, of the sun, with no
     * killer. A roof (glass too) and the night count the exposure down; a barrier is no roof; a time stop holds the
     * count; a Civilian is never burned.
     * 原模式。白天在露天之下，迪奥被点燃并在第 20 秒死亡，死于日光，没有凶手。屋顶（玻璃也算）与夜晚让暴露计数回落；屏障不算屋顶；
     * 时停让计数保持不变；平民永远不会被灼烧。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = BATCH)
    public void daylightKillsAnUncoveredDioAtTwentySeconds(TestContext context) {
        BlockPos roof = new BlockPos(DIO_POS.getX(), 6, DIO_POS.getZ());
        try (Table table = new Table(context, "sun")) {
            ServerPlayerEntity dio = table.join("dio", SparkDlcRoles.dio(), DIO_POS, EAST, null);
            ServerPlayerEntity civilian = table.join("civ", WatheRoles.CIVILIAN, new BlockPos(3, 2, 1), EAST, null);
            ServerPlayerEntity sakuya = table.join("sakuya", SparkDlcRoles.maidSakuya(), new BlockPos(5, 2, 1), EAST, null);
            table.begin(false);
            DioComponent state = DioComponent.KEY.get(dio);

            for (int second = 0; second < 25; second++) {
                DioSunlightService.second(civilian, true);
            }
            check(GameFunctions.isPlayerPlayingAndAlive(civilian) && DioComponent.KEY.get(civilian).sunExposure() == 0
                    && civilian.getFireTicks() <= 0, "the sun does nothing to a Civilian");

            for (int second = 1; second <= 5; second++) {
                DioSunlightService.second(dio, true);
            }
            check(state.sunExposure() == 5 && dio.getFireTicks() > 0, "5 s of sun: alight, counted: " + state.sunExposure());
            DioSunlightService.second(dio, false);
            check(state.sunExposure() == 4, "the night counts down");

            context.setBlockState(roof, Blocks.STONE);
            DioSunlightService.second(dio, true);
            check(state.sunExposure() == 3, "a roof counts down");
            context.setBlockState(roof, Blocks.GLASS);
            DioSunlightService.second(dio, true);
            check(state.sunExposure() == 2, "glass is a roof");
            context.setBlockState(roof, Blocks.BARRIER);
            DioSunlightService.second(dio, true);
            check(state.sunExposure() == 3, "a barrier is no roof");
            context.setBlockState(roof, Blocks.AIR);

            check(TimeStops.start(sakuya, 100, net.minecraft.text.Text.literal("test")), "a time stop starts");
            DioSunlightService.second(dio, true);
            DioSunlightService.second(dio, false);
            check(state.sunExposure() == 3, "a time stop holds the count: " + state.sunExposure());
            TimeStopService.endOn(table.world.getServer());

            for (int second = 4; second <= 19; second++) {
                DioSunlightService.second(dio, true);
            }
            check(state.sunExposure() == 19 && GameFunctions.isPlayerPlayingAndAlive(dio), "19 s: still alive");
            DioSunlightService.second(dio, true);
            check(table.game.isPlayerDead(dio.getUuid()), "the 20th second kills");
            DeathCause cause = DeathCause.last(dio);
            check(cause != null && SparkDlcDeathReasons.DIO_SUNLIGHT.equals(cause.weapon()) && cause.attacker() == null,
                    "a death by daylight with no killer: " + cause);
        } finally {
            context.setBlockState(roof, Blocks.AIR);
        }
        context.complete();
    }

    /**
     * Health mode. Every second of sun wounds the pool with no armour asked, 20 s empty a fresh pool and kill; shade
     * wounds nothing.
     * 血量模式。日晒的每一秒都无视护甲地伤害血量池，20 秒耗尽完整的血量池并致死；阴影中不造成伤害。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = BATCH)
    public void daylightWoundsThePoolEverySecond(TestContext context) {
        try (Table table = new Table(context, "sunpool")) {
            ServerPlayerEntity dio = table.join("dio", SparkDlcRoles.dio(), DIO_POS, EAST, null);
            table.begin(true);
            BodyHealthComponent body = BodyHealthComponent.KEY.get(dio);
            body.restoreAll();
            int whole = body.totalHealth();
            check(Attacks.landsOnPool(dio, null, SparkDlcDeathReasons.DIO_SUNLIGHT), "the pool covers Dio");
            DioSunlightService.second(dio, false);
            check(body.totalHealth() == whole, "the night wounds nothing");
            int before = whole;
            for (int second = 1; second <= 19; second++) {
                DioSunlightService.second(dio, true);
                check(body.totalHealth() < before || second == 1 && body.totalHealth() <= before,
                        "second " + second + " wounds: " + body.totalHealth() + " after " + before);
                before = body.totalHealth();
                check(GameFunctions.isPlayerPlayingAndAlive(dio), "alive after " + second + " s");
            }
            check(before < whole / 4, "19 s leave little: " + before + " of " + whole);
            DioSunlightService.second(dio, true);
            check(table.game.isPlayerDead(dio.getUuid()), "the 20th second kills");
            DeathCause cause = DeathCause.last(dio);
            check(cause != null && SparkDlcDeathReasons.DIO_SUNLIGHT.equals(cause.weapon()) && cause.attacker() == null,
                    "a death by daylight with no killer: " + cause);
        }
        context.complete();
    }

    /** The burn's death starts the Carnival like any attack's, in both modes. / 两种模式下，灼烧致死与任何攻击一样会开启狂欢。 */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = BATCH)
    public void theBurnStartsTheCarnivalInBothModes(TestContext context) {
        for (boolean health : new boolean[]{false, true}) {
            try (Table table = new Table(context, "sunsave_" + health)) {
                ServerPlayerEntity dio = table.join("dio", SparkDlcRoles.dio(), DIO_POS, EAST, null);
                table.begin(health);
                BodyHealthComponent.KEY.get(dio).restoreAll();
                DioComponent state = unlocked(dio);
                for (int second = 1; second <= 20; second++) {
                    DioSunlightService.second(dio, true);
                }
                String mode = health ? "health mode: " : "classic mode: ";
                check(GameFunctions.isPlayerPlayingAndAlive(dio) && state.carnivalActive() && state.carnivalSpent(),
                        mode + "the 20th second starts the Carnival instead");
                check(state.sunExposure() == 0, mode + "the count starts again: " + state.sunExposure());
            }
        }
        context.complete();
    }

    // ---- The Final Carnival / 最后的狂欢 ----

    /**
     * In both modes alike: a lethal attack on a shielded Dio with 8 feeds starts 30 s of temporary life with +30 %
     * speed, the Carnival is spent before the shield (the layer stays) and the blocked hit never lands; a feed started
     * in it adds 30 s; the next attack that lands kills him, shield or not.
     * 两种模式下相同：对带护盾、吸食 8 次的迪奥的致命攻击开启 30 秒临时生命与 +30% 速度，狂欢先于护盾被用掉（护盾层保留），被挡下的
     * 那一击不会落下；其间开始一次吸食增加 30 秒；下一次落下的攻击无论有无护盾都会杀死他。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = BATCH)
    public void theCarnivalSavesOnceAndTheNextHitKillsInBothModes(TestContext context) {
        for (boolean health : new boolean[]{false, true}) {
            try (Table table = new Table(context, "carnival_" + health)) {
                List<String> heard = new ArrayList<>();
                ServerPlayerEntity dio = table.join("dio", SparkDlcRoles.dio(), DIO_POS, EAST, heard);
                ServerPlayerEntity killer = table.join("civ", WatheRoles.VIGILANTE, new BlockPos(3, 2, 1), 90.0F, null);
                table.begin(health);
                String mode = health ? "health mode: " : "classic mode: ";
                BodyHealthComponent body = BodyHealthComponent.KEY.get(dio);
                body.restoreAll();
                int whole = body.totalHealth();
                DioComponent state = DioComponent.KEY.get(dio);
                long now = table.world.getTime();

                for (int feed = 0; feed < 7; feed++) {
                    state.recordFeed();
                }
                check(!state.carnivalReady(), mode + "7 feeds do not unlock it");
                state.recordFeed();
                check(state.carnivalReady() && !DioCarnival.active(dio), mode + "8 feeds do");

                dio.addStatusEffect(new StatusEffectInstance(GuardianAngelEffects.guardianShield(), 200));
                AttackOutcome first = lethalAttack(table, dio, killer);
                check(GameFunctions.isPlayerPlayingAndAlive(dio) && !table.game.isPlayerDead(dio.getUuid()),
                        mode + "the death is taken over");
                check(DioCarnival.active(dio) && state.carnivalSpent() && !state.carnivalReady()
                        && state.carnivalEndTick() == now + 600, mode + "30 s of temporary life");
                EntityAttributeInstance speed = dio.getAttributeInstance(EntityAttributes.GENERIC_MOVEMENT_SPEED);
                EntityAttributeModifier bonus = speed.getModifier(DioRules.CARNIVAL_SPEED_MODIFIER_ID);
                check(bonus != null && bonus.value() == 0.30D
                        && bonus.operation() == EntityAttributeModifier.Operation.ADD_MULTIPLIED_TOTAL,
                        mode + "+30 % speed as an attribute modifier: " + bonus);
                check(heard.contains("message.sparkdlc.dio.final_carnival.activate"), mode + "he is told: " + heard);
                check(corpses(table, dio) == 0, mode + "no corpse");
                check(first == AttackOutcome.ABSORBED, mode + "the attack is blocked by the Carnival: " + first);
                check(dio.hasStatusEffect(GuardianAngelEffects.guardianShield()),
                        mode + "the Carnival is spent before the shield: no layer is spent");
                check(body.totalHealth() == whole && !body.isLethal(), mode + "the blocked hit never lands: "
                        + body.totalHealth() + " of " + whole);

                PlayerBodyEntity corpse = table.body(new BlockPos(2, 2, 1), true);
                check(DioFeedService.tryFeed(dio, corpse) == ActionResult.SUCCESS
                        && state.carnivalEndTick() == now + 1200
                        && heard.contains("message.sparkdlc.dio.final_carnival.extended"),
                        mode + "a feed started adds 30 s: " + (state.carnivalEndTick() - now));

                dio.addStatusEffect(new StatusEffectInstance(GuardianAngelEffects.guardianShield(), 200));
                check(!Attacks.landsOnPool(dio, killer, GameConstants.DeathReasons.KNIFE), mode + "the pool is out");
                AttackOutcome second = knifeAttack(table, dio, killer);
                check(table.game.isPlayerDead(dio.getUuid()), mode + "a 7-point stab on a shielded Dio kills: " + second);
                checkCause(dio, GameConstants.DeathReasons.KNIFE, killer, mode + "the stab");
                check(!DioCarnival.active(dio) && speed.getModifier(DioRules.CARNIVAL_SPEED_MODIFIER_ID) == null
                        && !state.isFeeding(), mode + "the death ends the Carnival and the feed");
                settle(dio);
                check(corpses(table, dio) == 1 && !heard.contains("message.sparkdlc.dio.final_carnival.ended"),
                        mode + "the real death is the only one");
            }
        }
        context.complete();
    }

    /**
     * A ready Carnival changes nothing for a hit that would not kill: in health mode a 7-point stab on a shielded Dio
     * with 8 feeds ends exactly as on a shielded Dio with none (the shield takes it and is spent, the pool is whole,
     * the Carnival stays ready). In classic mode every attack is a kill, so the same stab starts the Carnival and
     * leaves the shield.
     * 就绪的狂欢对不致命的受击没有任何影响：血量模式下，对带护盾、吸食 8 次的迪奥的 7 点刺击与对带护盾、未吸食的迪奥的结局完全
     * 相同（护盾接下并被消耗，血量池完好，狂欢仍然就绪）。原模式下每次攻击都是击杀，因此同样的刺击开启狂欢并保留护盾。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = BATCH)
    public void aReadyCarnivalLeavesAWoundToTheShields(TestContext context) {
        for (boolean health : new boolean[]{false, true}) {
            try (Table table = new Table(context, "scratch_" + health)) {
                ServerPlayerEntity dio = table.join("dio", SparkDlcRoles.dio(), DIO_POS, EAST, null);
                ServerPlayerEntity plain = table.join("plain", SparkDlcRoles.dio(), new BlockPos(1, 2, 3), EAST, null);
                ServerPlayerEntity killer = table.join("civ", WatheRoles.VIGILANTE, new BlockPos(3, 2, 1), 90.0F, null);
                table.begin(health);
                String mode = health ? "health mode: " : "classic mode: ";
                DioComponent state = unlocked(dio);
                for (ServerPlayerEntity victim : List.of(dio, plain)) {
                    BodyHealthComponent.KEY.get(victim).restoreAll();
                    victim.addStatusEffect(new StatusEffectInstance(GuardianAngelEffects.guardianShield(), 200));
                }
                int whole = BodyHealthComponent.KEY.get(dio).totalHealth();
                AttackOutcome onPlain = knifeAttack(table, plain, killer);
                AttackOutcome onReady = knifeAttack(table, dio, killer);
                check(onPlain == AttackOutcome.ABSORBED && GameFunctions.isPlayerPlayingAndAlive(plain)
                        && !plain.hasStatusEffect(GuardianAngelEffects.guardianShield()),
                        mode + "a Dio without the Carnival: the shield takes the stab and is spent: " + onPlain);
                check(onReady == AttackOutcome.ABSORBED && GameFunctions.isPlayerPlayingAndAlive(dio),
                        mode + "the stab on the ready Dio is stopped: " + onReady);
                check(BodyHealthComponent.KEY.get(dio).totalHealth() == whole, mode + "his pool is whole");
                if (health) {
                    check(!dio.hasStatusEffect(GuardianAngelEffects.guardianShield()) && state.carnivalReady()
                            && !DioCarnival.active(dio),
                            mode + "a wound is the shield's, as without the Carnival, which stays ready");
                } else {
                    check(dio.hasStatusEffect(GuardianAngelEffects.guardianShield()) && DioCarnival.active(dio),
                            mode + "every classic attack is a kill: the Carnival answers it before the shield");
                }
            }
        }
        context.complete();
    }

    /**
     * In both modes alike, on a shielded Dio living on the temporary life: the immunities still decide who may hurt
     * him. A teammate's stab that Stands Firm voids and a stab the faction core's veto refuses do not kill him, end
     * nothing and spend no shield layer; the first stab that no immunity stops kills him through the shield.
     * 两种模式下相同，对象是靠临时生命活着、带护盾的迪奥：免疫仍然决定谁能伤害他。被立场坚定判为无效的队友刺击，以及被阵营核心
     * 否决拒绝的刺击，都不会杀死他、不结束任何东西、也不消耗任何护盾层；第一次没有任何免疫拦下的刺击穿过护盾杀死他。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = BATCH)
    public void theImmunitiesStillAnswerDuringTheCarnival(TestContext context) {
        registerVeto();
        for (boolean health : new boolean[]{false, true}) {
            try (Table table = new Table(context, "veto_" + health)) {
                ServerPlayerEntity dio = table.join("dio", SparkDlcRoles.dio(), DIO_POS, EAST, null);
                ServerPlayerEntity mate = table.join("mate", WatheRoles.KILLER, new BlockPos(1, 2, 3), EAST, null);
                ServerPlayerEntity foe = table.join("civ", WatheRoles.VIGILANTE, new BlockPos(3, 2, 1), 90.0F, null);
                table.begin(health);
                String mode = health ? "health mode: " : "classic mode: ";
                BodyHealthComponent.KEY.get(dio).restoreAll();
                DioComponent state = unlocked(dio);
                lethalAttack(table, dio, foe);
                check(DioCarnival.active(dio) && GameFunctions.isPlayerPlayingAndAlive(dio), mode + "the Carnival runs");
                dio.addStatusEffect(new StatusEffectInstance(GuardianAngelEffects.guardianShield(), 200));
                try {
                    TraitPlayerComponent.KEY.get(dio).setActiveTraits(List.of(StandsFirmTrait.ID),
                            TraitAssignmentReason.INTERNAL);
                    AttackOutcome own = knifeAttack(table, dio, mate);
                    check(own == AttackOutcome.VOIDED && GameFunctions.isPlayerPlayingAndAlive(dio)
                            && DioCarnival.active(dio), mode + "Stands Firm voids a teammate's stab: " + own);
                    check(dio.hasStatusEffect(GuardianAngelEffects.guardianShield()),
                            mode + "a voided stab spends no shield layer");
                    TraitPlayerComponent.KEY.get(dio).clearActiveTraits(TraitRemovalReason.INTERNAL);

                    VETOED.add(dio.getUuid());
                    AttackOutcome refused = knifeAttack(table, dio, foe);
                    check(refused == AttackOutcome.VOIDED && GameFunctions.isPlayerPlayingAndAlive(dio)
                            && DioCarnival.active(dio), mode + "the faction veto refuses the stab: " + refused);
                    check(dio.hasStatusEffect(GuardianAngelEffects.guardianShield()),
                            mode + "a refused stab spends no shield layer");
                    VETOED.remove(dio.getUuid());

                    AttackOutcome landed = knifeAttack(table, dio, foe);
                    check(table.game.isPlayerDead(dio.getUuid()) && !state.carnivalActive(),
                            mode + "the stab no immunity stops kills through the shield: " + landed);
                    checkCause(dio, GameConstants.DeathReasons.KNIFE, foe, mode + "the stab");
                } finally {
                    VETOED.remove(dio.getUuid());
                    TraitPlayerComponent.KEY.get(dio).clearActiveTraits(TraitRemovalReason.INTERNAL);
                }
            }
        }
        context.complete();
    }

    /**
     * A flag left on a player who is no Dio never matters: a Civilian with the Carnival's end tick set stays on the
     * pool, and his shield answers as ever.
     * 留在不是迪奥的玩家身上的标记永远不起作用：设有狂欢结束时刻的平民仍在血量池上，他的护盾照常作答。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = BATCH)
    public void aStaleCarnivalOnAnotherRoleChangesNothing(TestContext context) {
        for (boolean health : new boolean[]{false, true}) {
            try (Table table = new Table(context, "stale_" + health)) {
                ServerPlayerEntity victim = table.join("victim", WatheRoles.CIVILIAN, DIO_POS, EAST, null);
                ServerPlayerEntity killer = table.join("killer", WatheRoles.KILLER, new BlockPos(3, 2, 1), 90.0F, null);
                table.begin(health);
                String mode = health ? "health mode: " : "classic mode: ";
                BodyHealthComponent.KEY.get(victim).restoreAll();
                DioComponent.KEY.get(victim).startCarnival(table.world.getTime() + 600);
                check(Attacks.landsOnPool(victim, killer, GameConstants.DeathReasons.KNIFE) == health,
                        mode + "the stale flag keeps nobody off the pool");
                victim.addStatusEffect(new StatusEffectInstance(GuardianAngelEffects.guardianShield(), 200));
                AttackOutcome outcome = knifeAttack(table, victim, killer);
                check(outcome == AttackOutcome.ABSORBED && GameFunctions.isPlayerPlayingAndAlive(victim)
                        && !victim.hasStatusEffect(GuardianAngelEffects.guardianShield()),
                        mode + "his shield takes the stab: " + outcome);
            }
        }
        context.complete();
    }

    /**
     * When the 30 s are over Dio dies of the Carnival's end with no killer and every state of the role cleared; a Dio
     * given the role again in the same round gets no second Carnival.
     * 30 秒结束时迪奥死于狂欢结束，没有凶手，职业的全部状态被清空；同一局中再次得到该职业的迪奥不会有第二次狂欢。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = BATCH)
    public void theCarnivalEndsInDeathAndComesOncePerRound(TestContext context) {
        try (Table table = new Table(context, "timeout")) {
            List<String> heard = new ArrayList<>();
            ServerPlayerEntity dio = table.join("dio", SparkDlcRoles.dio(), DIO_POS, EAST, heard);
            ServerPlayerEntity again = table.join("again", SparkDlcRoles.dio(), new BlockPos(1, 2, 3), EAST, null);
            ServerPlayerEntity killer = table.join("killer", WatheRoles.VIGILANTE, new BlockPos(3, 2, 1), 90.0F, null);
            table.begin(false);
            DioComponent state = unlocked(dio);
            knifeAttack(table, dio, killer);
            check(DioCarnival.active(dio), "the Carnival runs");
            settle(dio);
            check(GameFunctions.isPlayerPlayingAndAlive(dio) && DioCarnival.active(dio), "nothing before the time is up");
            state.extendCarnival(-DioRules.CARNIVAL_TICKS);
            check(state.carnivalRemaining(table.world.getTime()) == 0, "the time is up");
            settle(dio);
            check(table.game.isPlayerDead(dio.getUuid()), "the end kills");
            DeathCause cause = DeathCause.last(dio);
            check(cause != null && SparkDlcDeathReasons.DIO_FINAL_CARNIVAL_END.equals(cause.weapon())
                    && cause.attacker() == null, "a death by the Carnival's end with no killer: " + cause);
            check(heard.contains("message.sparkdlc.dio.final_carnival.ended"), "he is told: " + heard);
            check(state.feeds() == 0 && state.charges() == 0 && !state.carnivalUnlocked() && !state.carnivalActive()
                    && state.carnivalSpent(), "every state is cleared, 'used this round' stays");
            check(dio.getAttributeInstance(EntityAttributes.GENERIC_MOVEMENT_SPEED)
                    .getModifier(DioRules.CARNIVAL_SPEED_MODIFIER_ID) == null, "the speed is gone");

            DioComponent second = unlocked(again);
            knifeAttack(table, again, killer);
            check(DioCarnival.active(again), "the other Dio's Carnival runs");
            RoleAssigned.EVENT.invoker().assignRole(again, SparkDlcRoles.dio());
            check(!DioCarnival.active(again) && second.feeds() == 0 && second.carnivalSpent(),
                    "a new assignment clears the role's state and keeps 'used this round'");
            for (int feed = 0; feed < 8; feed++) {
                second.recordFeed();
            }
            check(!second.carnivalUnlocked() && !second.carnivalReady(), "8 more feeds unlock no second Carnival");
            knifeAttack(table, again, killer);
            check(table.game.isPlayerDead(again.getUuid()), "the next death is real");
            ResetPlayer.EVENT.invoker().onReset(again);
            check(!second.carnivalSpent(), "Wathe's reset clears 'used this round'");
        }
        context.complete();
    }

    /**
     * A forced kill, a trait-terminal reason and a death of position are not taken over; a Dio below 8 feeds and any
     * other role die as before.
     * 强制击杀、词条终结死因与位置性死亡都不会被接管；吸食不足 8 次的迪奥以及其他任何职业都照常死亡。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = BATCH)
    public void theCarnivalLeavesFinalDeathsAndOtherRolesAlone(TestContext context) {
        Identifier[] reasons = {GameConstants.DeathReasons.GUN, SparkDlcDeathReasons.BARBARIAN_BERSERK_END,
                GameConstants.DeathReasons.FELL_OUT_OF_TRAIN};
        for (int scenario = 0; scenario < 5; scenario++) {
            try (Table table = new Table(context, "final_" + scenario)) {
                Role role = scenario == 4 ? WatheRoles.CIVILIAN : SparkDlcRoles.dio();
                ServerPlayerEntity victim = table.join("victim", role, DIO_POS, EAST, null);
                ServerPlayerEntity killer = table.join("killer", WatheRoles.VIGILANTE, new BlockPos(3, 2, 1), 90.0F, null);
                table.begin(false);
                DioComponent state = DioComponent.KEY.get(victim);
                String what;
                switch (scenario) {
                    case 0 -> {
                        unlocked(victim);
                        GameFunctions.killPlayer(victim, true, killer, reasons[0], true);
                        what = "a forced kill";
                    }
                    case 1 -> {
                        unlocked(victim);
                        GameFunctions.killPlayer(victim, true, null, reasons[1]);
                        what = "a trait-terminal reason";
                    }
                    case 2 -> {
                        unlocked(victim);
                        GameFunctions.killPlayer(victim, true, null, reasons[2]);
                        what = "a fall from the train";
                    }
                    case 3 -> {
                        for (int feed = 0; feed < 7; feed++) {
                            state.recordFeed();
                        }
                        knifeAttack(table, victim, killer);
                        what = "a Dio with 7 feeds";
                    }
                    default -> {
                        // A Civilian never has the flags; set what a test can set and it still changes nothing.
                        // 平民永远不会有这些标记；即便设上测试能设的，也不会改变任何事。
                        unlocked(victim);
                        knifeAttack(table, victim, killer);
                        what = "a Civilian";
                    }
                }
                check(table.game.isPlayerDead(victim.getUuid()) && !DioCarnival.active(victim), what + " dies");
            }
        }
        context.complete();
    }

    // ---- Entrance / 出场 ----

    /**
     * The entrance clip is its own sound event with its own event-volume group; the sounds that were there keep theirs.
     * 出场语音是独立的声音事件，有自己的事件音量分组；原有的声音仍属于各自的分组。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = BATCH)
    public void theEntranceClipIsRegisteredWithItsOwnVolumeGroup(TestContext context) {
        Identifier eventId = SparkDLC.id("ambient.dio_entrance");
        check(eventId.equals(SparkDlcSounds.DIO_ENTRANCE_ID), "the clip's event id is sparkdlc:ambient.dio_entrance");
        SoundEvent registered = Registries.SOUND_EVENT.get(eventId);
        check(registered != null && registered == SparkDlcSounds.DIO_ENTRANCE && eventId.equals(registered.getId()),
                "the clip's sound event is registered under its id");
        check(EventSoundVolumeRules.groupFor(eventId, null) == EventSoundGroup.DIO_ENTRANCE,
                "the event id belongs to the entrance group");
        check(EventSoundVolumeRules.groupFor(null, SparkDLC.id("ambient/dio_entrance")) == EventSoundGroup.DIO_ENTRANCE,
                "the sound file belongs to the entrance group");
        check("dio_entrance".equals(EventSoundGroup.DIO_ENTRANCE.serializedName())
                        && EventSoundGroup.fromSerialized("dio_entrance") == EventSoundGroup.DIO_ENTRANCE
                        && "option.sparkdlc.event_sound_volume.dio_entrance"
                        .equals(EventSoundGroup.DIO_ENTRANCE.translationKey()),
                "the group is saved as dio_entrance and named by its option key");
        check(EventSoundVolumeRules.groupFor(SparkDlcSounds.SACK_GHOST_REALM_MUSIC_ID, null)
                == EventSoundGroup.SACK_GHOST_REALM_MUSIC, "the Sack Ghost's music keeps its group");
        check(DioRules.ENTRANCE_DELAY_TICKS == 160 && DioRules.ENTRANCE_VOLUME == 0.5F,
                "8 s after the deal at half volume, as in StarRailExpress");
        context.complete();
    }

    /**
     * A round with a Dio: nothing for 159 ticks, then every player of the world hears the clip once, in the players
     * category at half volume, and nothing after.
     * 有迪奥的对局：前 159 刻没有任何声音，随后该世界的每名玩家听到一次语音，玩家分类、半音量，此后不再有。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = BATCH)
    public void aRoundWithADioPlaysTheClipToEveryoneAfterEightSeconds(TestContext context) {
        try (Table table = new Table(context, "entrance")) {
            List<String> dioHeard = new ArrayList<>();
            List<String> jotaroHeard = new ArrayList<>();
            List<String> civilianHeard = new ArrayList<>();
            table.join("dio", SparkDlcRoles.dio(), DIO_POS, EAST, dioHeard);
            table.join("jotaro", SparkDlcRoles.jotaro(), new BlockPos(3, 2, 1), EAST, jotaroHeard);
            table.join("civ", WatheRoles.CIVILIAN, new BlockPos(5, 2, 1), EAST, civilianHeard);
            table.begin(false);
            DioEntrance.begin(table.world);
            for (int tick = 1; tick < DioRules.ENTRANCE_DELAY_TICKS; tick++) {
                DioEntrance.tick(table.world);
            }
            check(clips(dioHeard) == 0 && clips(jotaroHeard) == 0 && clips(civilianHeard) == 0,
                    "nothing is played before the 8 s are over");
            DioEntrance.tick(table.world);
            String clip = "sound sparkdlc:ambient.dio_entrance player 0.5 1.0";
            for (List<String> heard : List.of(dioHeard, jotaroHeard, civilianHeard)) {
                check(clips(heard) == 1 && heard.contains(clip), "everyone hears the clip once: " + heard);
            }
            for (int tick = 0; tick < DioRules.ENTRANCE_DELAY_TICKS * 2; tick++) {
                DioEntrance.tick(table.world);
            }
            check(clips(dioHeard) == 1 && clips(jotaroHeard) == 1 && clips(civilianHeard) == 1,
                    "the clip is played once a round");
        }
        context.complete();
    }

    /**
     * No Dio, no clip; a round that is stopping when the 8 s are over, or that was finalized before, plays none
     * either, and the next round starts its own countdown.
     * 没有迪奥就没有语音；8 秒结束时正在停止的对局，或在此之前已被结算的对局，同样不播放，下一局会开始自己的倒计时。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = BATCH)
    public void aRoundWithoutADioOrAlreadyOverPlaysNothing(TestContext context) {
        try (Table table = new Table(context, "no_dio")) {
            List<String> heard = new ArrayList<>();
            table.join("jotaro", SparkDlcRoles.jotaro(), DIO_POS, EAST, heard);
            table.join("killer", WatheRoles.KILLER, new BlockPos(3, 2, 1), EAST, heard);
            table.begin(false);
            DioEntrance.begin(table.world);
            for (int tick = 0; tick < DioRules.ENTRANCE_DELAY_TICKS * 2; tick++) {
                DioEntrance.tick(table.world);
            }
            check(clips(heard) == 0, "a round without a Dio plays nothing: " + heard);
        }
        try (Table table = new Table(context, "over")) {
            List<String> heard = new ArrayList<>();
            table.join("dio", SparkDlcRoles.dio(), DIO_POS, EAST, heard);
            table.join("jotaro", SparkDlcRoles.jotaro(), new BlockPos(3, 2, 1), EAST, heard);
            table.begin(false);

            DioEntrance.begin(table.world);
            table.game.setGameStatus(GameWorldComponent.GameStatus.STOPPING);
            for (int tick = 0; tick < DioRules.ENTRANCE_DELAY_TICKS * 2; tick++) {
                DioEntrance.tick(table.world);
            }
            check(clips(heard) == 0, "a round that is stopping plays nothing: " + heard);

            table.game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
            DioEntrance.begin(table.world);
            DioEntrance.cancel(table.world);
            for (int tick = 0; tick < DioRules.ENTRANCE_DELAY_TICKS * 2; tick++) {
                DioEntrance.tick(table.world);
            }
            check(clips(heard) == 0, "a finalized round plays nothing: " + heard);

            DioEntrance.begin(table.world);
            for (int tick = 0; tick < DioRules.ENTRANCE_DELAY_TICKS; tick++) {
                DioEntrance.tick(table.world);
            }
            check(clips(heard) == 2, "the next round plays it to both players: " + heard);
        }
        context.complete();
    }

    // ---- Helpers / 辅助 ----

    /** How many sounds {@code heard} holds. / {@code heard} 中记录的声音数量。 */
    private static int clips(List<String> heard) {
        int clips = 0;
        for (String line : heard) {
            if (line.startsWith("sound ")) {
                clips++;
            }
        }
        return clips;
    }

    /** Targets the test's faction-core policy refuses to be affected. / 测试的阵营核心策略拒绝被影响的目标。 */
    private static final Set<UUID> VETOED = ConcurrentHashMap.newKeySet();
    private static boolean vetoRegistered;

    /** A policy of the faction core's veto, as a role feature registers one; it stays for the server's life and refuses nothing while {@link #VETOED} is empty. / 阵营核心否决的一条策略，与职业功能注册的方式相同；它在服务器生命周期内一直存在，{@link #VETOED} 为空时不拒绝任何东西。 */
    private static synchronized void registerVeto() {
        if (!vetoRegistered) {
            vetoRegistered = true;
            SparkFactionApi.registerPlayerAffectPolicy((actor, target, action, game) -> !VETOED.contains(target.getUuid()));
        }
    }

    /** Eight recorded feeds: the Carnival is ready. / 记下八次吸食：狂欢就绪。 */
    private static DioComponent unlocked(ServerPlayerEntity player) {
        DioComponent state = DioComponent.KEY.get(player);
        for (int feed = 0; feed < 8; feed++) {
            state.recordFeed();
        }
        return state;
    }

    /** One whole feed on a new body beside Dio. / 对迪奥身旁一具新尸体完成一次完整吸食。 */
    private static void feed(Table table, ServerPlayerEntity dio) {
        PlayerBodyEntity body = table.body(new BlockPos(2, 2, 1), true);
        check(DioFeedService.tryFeed(dio, body) == ActionResult.SUCCESS, "the feed starts");
        DioComponent state = DioComponent.KEY.get(dio);
        for (int tick = 0; tick < DioRules.FEED_TICKS; tick++) {
            state.serverTick();
        }
        check(!state.isFeeding(), "the feed is over");
    }

    private static void settle(ServerPlayerEntity player) {
        invokeStatic(DioCarnival.class, "settle", new Class<?>[]{ServerPlayerEntity.class}, player);
    }

    private static AttackOutcome knifeAttack(Table table, ServerPlayerEntity victim, ServerPlayerEntity attacker) {
        BodyHit hit = BodyHit.of(victim, table.world.getDamageSources().playerAttack(attacker), attacker,
                        GameConstants.DeathReasons.KNIFE)
                .on(EnumSet.of(BodyPart.CHEST), PROBE_DAMAGE)
                .build();
        return Attacks.strike(hit, () -> GameFunctions.killPlayer(victim, true, attacker,
                GameConstants.DeathReasons.KNIFE));
    }

    /** An attack that kills in either mode: the whole pool at once. / 在任一模式下都致命的攻击：一次打空整个血量池。 */
    private static AttackOutcome lethalAttack(Table table, ServerPlayerEntity victim, ServerPlayerEntity attacker) {
        BodyHit hit = BodyHit.of(victim, table.world.getDamageSources().playerAttack(attacker), attacker,
                        GameConstants.DeathReasons.KNIFE)
                .unarmoredOnEachPart(BodyHealthComponent.KEY.get(victim).maxSnapshot())
                .build();
        return Attacks.strike(hit, () -> GameFunctions.killPlayer(victim, true, attacker,
                GameConstants.DeathReasons.KNIFE));
    }

    private static int corpses(Table table, ServerPlayerEntity player) {
        UUID uuid = player.getUuid();
        return table.world.getEntitiesByClass(PlayerBodyEntity.class, new Box(player.getPos(), player.getPos()).expand(24.0),
                corpse -> !corpse.isRemoved() && uuid.equals(corpse.getPlayerUuid())).size();
    }

    private static void checkCause(ServerPlayerEntity victim, Identifier weapon, ServerPlayerEntity attacker, String what) {
        DeathCause cause = DeathCause.last(victim);
        check(cause != null && weapon.equals(cause.weapon()) && cause.attacker() == attacker,
                what + ": the death is the weapon's, credited to its user: " + cause);
    }

    private static int count(ServerPlayerEntity player, Item item) {
        int count = 0;
        for (int slot = 0; slot < player.getInventory().size(); slot++) {
            ItemStack stack = player.getInventory().getStack(slot);
            if (stack.isOf(item)) {
                count += stack.getCount();
            }
        }
        return count;
    }

    private static void invokeStatic(Class<?> owner, String name, Class<?>[] types, Object... args) {
        try {
            Method method = owner.getDeclaredMethod(name, types);
            method.setAccessible(true);
            method.invoke(null, args);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(owner.getSimpleName() + "." + name + " failed or is gone; update this test", e);
        }
    }

    private static final class Table implements AutoCloseable {
        final ServerWorld world;
        final GameWorldComponent game;
        private final TestContext context;
        private final String name;
        private final HealthModeComponent mode;
        private final GameTimeComponent clock;
        private final GameWorldComponent.GameStatus statusBefore;
        private final boolean modeBefore;
        private final int timeBefore;
        private final boolean tickFrozenBefore;
        private final Map<UUID, ServerPlayerEntity> online;
        private final List<ServerPlayerEntity> players = new ArrayList<>();
        private final List<UUID> owners = new ArrayList<>();
        private final List<ServerPlayerEntity> listed = new ArrayList<>();

        Table(TestContext context, String name) {
            this.context = context;
            this.name = name;
            world = context.getWorld();
            game = GameWorldComponent.KEY.get(world);
            mode = HealthModeComponent.KEY.get(world.getServer().getScoreboard());
            clock = GameTimeComponent.KEY.get(world);
            online = onlinePlayers(world);
            statusBefore = game.getGameStatus();
            modeBefore = mode.isEnabled();
            timeBefore = clock.getTime();
            tickFrozenBefore = world.getServer().getTickManager().isFrozen();
            // See BodyDamageGameTest.Round: a test may start inside the fade of Wathe's own stop at server start.
            // 见 BodyDamageGameTest.Round：测试可能在服务器启动时 Wathe 自身停止的淡出期间开始。
            if (statusBefore == GameWorldComponent.GameStatus.STOPPING && game.getRoles().isEmpty()) {
                game.setGameStatus(GameWorldComponent.GameStatus.INACTIVE);
            }
            check(!game.isRunning(), "no round runs when a test starts: " + statusBefore);
        }

        /**
         * A new online survival player with {@code role}, its feet at {@code pos} of the test, looking along
         * {@code yaw}; {@code heard} collects the translation keys of what it is told and a {@code sound ...} line for
         * every sound it is sent.
         * 一名身份为 {@code role} 的新在线生存模式玩家，脚位于测试中的 {@code pos}，朝向 {@code yaw}；{@code heard} 收集其收到的
         * 文本的翻译键，并为发给它的每个声音记下一行 {@code sound ...}。
         */
        ServerPlayerEntity join(String who, Role role, BlockPos pos, float yaw, @Nullable List<String> heard) {
            UUID uuid = UUID.nameUUIDFromBytes(("sparkdlc-gametest-dio-" + name + "-" + who)
                    .getBytes(StandardCharsets.UTF_8));
            String shown = name + "_" + who;
            ServerPlayerEntity player = new ServerPlayerEntity(world.getServer(), world,
                    new GameProfile(uuid, shown.substring(0, Math.min(16, shown.length()))),
                    SyncedClientOptions.createDefault());
            new ListeningNetworkHandler(player, heard);
            player.changeGameMode(GameMode.SURVIVAL);
            player.setPosition(Vec3d.ofBottomCenter(context.getAbsolutePos(pos)));
            player.setYaw(yaw);
            player.setHeadYaw(yaw);
            player.bodyYaw = yaw;
            player.setPitch(0.0F);
            player.prevYaw = yaw;
            player.prevPitch = 0.0F;
            player.prevHeadYaw = yaw;
            world.onPlayerConnected(player);
            online.put(uuid, player);
            game.addRole(player, role);
            players.add(player);
            return player;
        }

        /**
         * A body in the test structure; {@code dead} lists its owner (nobody online) as dead in the round, which is
         * what makes a body real.
         * 测试结构内的一具尸体；{@code dead} 把它的主人（不在线的某人）列为本局已死亡，这正是尸体为真的条件。
         */
        PlayerBodyEntity body(BlockPos pos, boolean dead) {
            PlayerBodyEntity body = WatheEntities.PLAYER_BODY.create(world);
            check(body != null, "a body entity");
            UUID owner = UUID.randomUUID();
            body.setPlayerUuid(owner);
            body.setPosition(Vec3d.ofBottomCenter(context.getAbsolutePos(pos)));
            check(world.spawnEntity(body), "the body is in the world");
            owners.add(owner);
            if (dead) {
                ((GameWorldComponentAccessor) game).sparkdlc$getDeadPlayers().add(owner);
            }
            return body;
        }

        /**
         * Also lists the table's players in the player manager's player list, which a time stop walks to ask the
         * mover rules (a real player is always there); {@link #close} takes them out again.
         * 同时把本桌玩家列入玩家管理器的玩家列表；时停会遍历该列表询问可行动规则（真实玩家总在其中）；{@link #close} 会再移除。
         */
        void listAll() {
            List<ServerPlayerEntity> list = playerList(world);
            for (ServerPlayerEntity player : players) {
                if (!list.contains(player)) {
                    list.add(player);
                    listed.add(player);
                }
            }
        }

        void begin(boolean healthMode) {
            mode.setEnabled(healthMode);
            game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
            for (ServerPlayerEntity player : players) {
                check(GameFunctions.isPlayerPlayingAndAlive(player),
                        player.getNameForScoreboard() + " plays in the faked round");
            }
        }

        @Override
        public void close() {
            // A test that started a time stop must not leave the server's tick manager frozen for the next one.
            // 开始过时停的测试不得让服务器的 tick 管理器在下一个测试时仍处于冻结。
            TimeStopService.endOn(world.getServer());
            world.getServer().getTickManager().setFrozen(tickFrozenBefore);
            for (ServerPlayerEntity player : players) {
                ResetPlayer.EVENT.invoker().onReset(player);
            }
            if (game.getGameStatus() != statusBefore) {
                game.setGameStatus(statusBefore);
            }
            playerList(world).removeAll(listed);
            for (ServerPlayerEntity player : players) {
                UUID uuid = player.getUuid();
                game.getRoles().remove(uuid);
                game.getGameProfiles().remove(uuid);
                ((GameWorldComponentAccessor) game).sparkdlc$getDeadPlayers().remove(uuid);
                BodyHealthComponent.KEY.get(player).restoreAll();
                PlayerShopComponent.KEY.get(player).setBalance(0);
                online.remove(uuid, player);
                world.removePlayer(player, Entity.RemovalReason.DISCARDED);
            }
            ((GameWorldComponentAccessor) game).sparkdlc$getDeadPlayers().removeAll(owners);
            Vec3d origin = Vec3d.of(context.getAbsolutePos(BlockPos.ORIGIN));
            world.getEntitiesByClass(PlayerBodyEntity.class, new Box(origin, origin).expand(48.0),
                    corpse -> true).forEach(Entity::discard);
            world.getEntitiesByClass(ItemEntity.class, new Box(origin, origin).expand(48.0),
                    item -> true).forEach(Entity::discard);
            mode.setEnabled(modeBefore);
            if (clock.getTime() != timeBefore) {
                clock.setTime(timeBefore);
            }
        }
    }

    /** The player manager's player list. / 玩家管理器的玩家列表。 */
    @SuppressWarnings("unchecked")
    private static List<ServerPlayerEntity> playerList(ServerWorld world) {
        try {
            Field field = PlayerManager.class.getDeclaredField("players");
            field.setAccessible(true);
            return (List<ServerPlayerEntity>) field.get(world.getServer().getPlayerManager());
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException("PlayerManager#players is not reachable", failure);
        }
    }

    /** The player manager's online players, so lookups by UUID find the table. / 玩家管理器的在线玩家表。 */
    @SuppressWarnings("unchecked")
    private static Map<UUID, ServerPlayerEntity> onlinePlayers(ServerWorld world) {
        try {
            Field field = PlayerManager.class.getDeclaredField("playerMap");
            field.setAccessible(true);
            return (Map<UUID, ServerPlayerEntity>) field.get(world.getServer().getPlayerManager());
        } catch (ReflectiveOperationException failure) {
            throw new GameTestException("the player manager has no player map: " + failure);
        }
    }

    /**
     * Sends nothing; keeps the translation key of every chat or action-bar line, and every sound as
     * {@code sound <event id> <category> <volume> <pitch>}.
     * 不发送；记下每条文本的翻译键，并把每个声音记为 {@code sound <事件 id> <分类> <音量> <音高>}。
     */
    private static final class ListeningNetworkHandler extends ServerPlayNetworkHandler {
        private final @Nullable List<String> heard;

        ListeningNetworkHandler(ServerPlayerEntity player, @Nullable List<String> heard) {
            super(player.getServer(), new ClientConnection(NetworkSide.CLIENTBOUND), player,
                    ConnectedClientData.createDefault(player.getGameProfile(), false));
            this.heard = heard;
        }

        @Override
        public void send(Packet<?> packet, @Nullable PacketCallbacks callbacks) {
            if (heard != null && packet instanceof GameMessageS2CPacket message
                    && message.content().getContent() instanceof TranslatableTextContent text) {
                heard.add(text.getKey());
            }
            if (heard != null && packet instanceof PlaySoundS2CPacket sound) {
                heard.add("sound " + sound.getSound().getIdAsString() + " " + sound.getCategory().getName() + " "
                        + sound.getVolume() + " " + sound.getPitch());
            }
            if (heard != null && packet instanceof OverlayMessageS2CPacket overlay
                    && overlay.text().getContent() instanceof TranslatableTextContent text) {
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
