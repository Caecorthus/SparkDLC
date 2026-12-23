package dev.caecorthus.sparkdlc.gametest;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.SparkDlcDeathReasons;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.caecorthus.sparkdlc.cooldown.api.CooldownKind;
import dev.caecorthus.sparkdlc.cooldown.api.CooldownSlot;
import dev.caecorthus.sparkdlc.cooldown.api.ForcedCooldowns;
import dev.caecorthus.sparkdlc.entity.SphinxHaoFistEntity;
import dev.caecorthus.sparkdlc.health.BodyHealthComponent;
import dev.caecorthus.sparkdlc.health.HealthModeComponent;
import dev.caecorthus.sparkdlc.item.TimekeeperWatchItem;
import dev.caecorthus.sparkdlc.mixin.wathe.GameWorldComponentAccessor;
import dev.caecorthus.sparkdlc.role.civilian.detective.DetectiveCasePlayerComponent;
import dev.caecorthus.sparkdlc.role.civilian.detective.DetectiveCaseService;
import dev.caecorthus.sparkdlc.role.civilian.sherry.SherryComponent;
import dev.caecorthus.sparkdlc.role.civilian.sherry.SherryRules;
import dev.caecorthus.sparkdlc.role.civilian.timekeeper.TimekeeperWatchMode;
import dev.caecorthus.sparkdlc.role.jiahao.sphinxhao.SphinxHaoPlayerComponent;
import dev.caecorthus.sparkdlc.role.jiahao.sphinxhao.SphinxHaoRules;
import dev.caecorthus.sparkdlc.role.jiahao.sphinxhao.gun.SphinxHaoHandGunItem;
import dev.caecorthus.sparkdlc.role.neutral.pathogen.PathogenReviveService;
import dev.caecorthus.sparkdlc.role.neutral.pathogen.PathogenRules;
import dev.caecorthus.sparkdlc.role.neutral.pathogen.PathogenStrainComponent;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.trait.api.TraitIds;
import dev.caecorthus.sparkdlc.util.ExactItemCooldowns;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.api.event.KillPlayer;
import dev.doctor4t.wathe.cca.GameTimeComponent;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import dev.doctor4t.wathe.entity.PlayerBodyEntity;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.entity.Entity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.ItemCooldownManager;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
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
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;
import org.agmas.noellesroles.AbilityPlayerComponent;
import org.agmas.noellesroles.Noellesroles;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Items that work for whoever holds them (owner 2026-12-01: a standalone item is never bound to a role), each
 * used through its real server entry by a plain Civilian in a faked running round: the Dying Watch announces each
 * refresh to the whole world; the T-Virus raises a corpse as a
 * converted Pathogen; the Detective's magnifier files a corpse and questions a suspect into the holder's own folder,
 * and the kit and folder survive a role assignment; the Detective Badge is handed over, and when its holder is killed
 * the giver gets the note and the killer's reveal, which the giver's component keeps while a reveal at the 推演 pace
 * is dropped; the Big Dog Portrait punishes a killer near its carrier; and the 狮身豪 hand gun loads, wounds (health
 * mode on) and kills (health mode off) without paying hao. Each test also shows one gate that stayed: a dead user, a
 * creative giver, a carrier out of range, the killer's own portrait.
 *
 * <p>The harness is that of {@code RifleBodyDamageGameTest}: real server players that never join, put into the world
 * and, where the code under test asks the player manager, listed as online for the test's span; one server task per
 * test and a {@code finally} that puts every global back.</p>
 *
 * 谁持有谁能用的物品（所有者 2026-12-01：单独作为物品的东西永远不绑定角色），在伪造的进行中对局里由一名普通平民经各自真实的
 * 服务端入口使用：濒毁怀表刷新时通知全场；
 * T病毒让尸体复活为转化病原体；侦探的放大镜把尸体记入持有者自己的文件夹并审问一名嫌疑人，且道具与文件夹在身份
 * 分配后仍然保留；侦探徽章被赠出，其持有者被杀时赠送者获得纸条与对凶手的揭示，赠送者的组件保留该揭示，而推演节奏的揭示被清除；
 * 大狗画像惩罚在携带者附近杀人的凶手；狮身豪“手”枪可以装填、造成伤势（血量模式开启）与击杀（血量模式关闭），且不支付豪度值。
 * 每个测试还展示一条保留下来的门槛：已死亡的使用者、创造模式的赠送者、超出范围的携带者、凶手自己的画像。
 *
 * <p>测试支架沿用 {@code RifleBodyDamageGameTest}：从未加入的真实服务端玩家，被放入世界，并在被测代码询问玩家管理器时于测试
 * 期间列为在线；每个测试一个服务器任务，并在 {@code finally} 中把所有全局状态恢复原状。</p>
 */
public final class AnyHolderFiveItemsGameTest implements FabricGameTest {
    /** One pixel of the player model at scale 1. / 1 倍缩放下玩家模型的一个像素。 */
    private static final double PX = 1.875 / 32.0;
    /** Heights above the victim's soles at which a level shot meets the chest or a leg. / 水平射击命中胸部或腿部的高度。 */
    private static final double CHEST_UP = 20 * PX;
    private static final double LEG_UP = 6 * PX;
    private static final double LEG_SIDE = 2 * PX;
    private static final double SHOT_DISTANCE = 3.0;
    private static final String REVIVE_UNAVAILABLE = "message.sparkdlc.pathogen.revive_unavailable";
    private static final String REVIVE_DONE = "message.sparkdlc.pathogen.revive_done";
    private static final String OFFER_UNAVAILABLE = "message.sparkdlc.revive_offer.unavailable";
    private static final String CASE_RECORDED = "message.sparkdlc.detective.case_recorded";
    private static final String CLUE = "message.sparkdlc.detective.clue";
    private static final String BADGE_HANDED = "message.sparkdlc.sherry.badge.handed";
    private static final String BADGE_HOLDER_KILLED = "message.sparkdlc.sherry.badge.holder_killed";
    private static final String DOG_PUNISHED = "message.sparkdlc.noa.dog.punished";
    private static final String DOG_LOCKED = "message.sparkdlc.noa.dog.locked";
    private static final String FIST_MISS = "message.sparkdlc.sphinx_hao_hand_gun.miss";
    /** Every death Wathe committed while a {@link Stage} was open. / {@link Stage} 打开期间 Wathe 落定的每一次死亡。 */
    private static final List<Kill> KILLS = new ArrayList<>();
    private static boolean listening;
    private static boolean recording;

    private record Kill(ServerPlayerEntity victim, @Nullable ServerPlayerEntity killer, Identifier reason) {
    }

    // ---- Dying Watch / 濒毁怀表 ----

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aCiviliansWatchAnnouncesOnlySuccessfulRefreshesOnceToEveryone(TestContext context) {
        Stage stage = new Stage(context, false);
        try {
            List<String> receipts = new ArrayList<>();
            List<String> personal = new ArrayList<>();
            List<String> opponent = new ArrayList<>();
            List<String> spectator = new ArrayList<>();
            ServerPlayerEntity holder = stage.join("watch_user", WatheRoles.CIVILIAN, 0.0, 0.0, receipts);
            ServerPlayerEntity ally = stage.join("watch_ally", WatheRoles.CIVILIAN, 1.0, 0.0, personal);
            ServerPlayerEntity killer = stage.join("watch_killer", WatheRoles.KILLER, -1.0, 0.0, opponent);
            ServerPlayerEntity dead = stage.join("watch_dead", WatheRoles.CIVILIAN, 0.0, 1.0, spectator);
            stage.game.markPlayerDead(dead.getUuid());
            dead.changeGameMode(GameMode.SPECTATOR);
            for (ServerPlayerEntity player : List.of(holder, ally, killer, dead)) {
                player.getItemCooldownManager().set(Items.APPLE, 5 * 20);
                AbilityPlayerComponent.KEY.get(player).setCooldown(5 * 20);
            }
            PlayerShopComponent.KEY.get(holder).setBalance(300);
            ItemStack watch = new ItemStack(SparkDlcItems.dyingWatch());
            hold(holder, watch);

            watch.use(stage.world, holder, Hand.MAIN_HAND);
            watch.use(stage.world, holder, Hand.MAIN_HAND);
            TimekeeperWatchItem.setMode(watch, TimekeeperWatchMode.ABILITY_REFRESH);
            watch.use(stage.world, holder, Hand.MAIN_HAND);

            String prefix = "message.sparkdlc.dying_watch.";
            for (List<String> lines : List.of(receipts, personal, opponent, spectator)) {
                lines.removeIf(key -> !key.startsWith(prefix));
            }
            check(receipts.equals(List.of(prefix + "used", prefix + "cooldown", prefix + "used")),
                    "only the holder hears of the refused repeat: " + receipts);
            check(personal.equals(List.of(prefix + "item_refreshed", prefix + "ability_refreshed")),
                    "the living ally gets only the personal refresh notices: " + personal);
            List<String> anonymous = List.of(prefix + "item_announced", prefix + "ability_announced");
            check(opponent.equals(anonymous) && spectator.equals(anonymous),
                    "the killer and dead ally hear each successful mode once: " + opponent + ", " + spectator);
            check(!holder.getItemCooldownManager().isCoolingDown(Items.APPLE)
                            && AbilityPlayerComponent.KEY.get(holder).getCooldown() > 0,
                    "the holder refreshes only their own items");
            check(!ally.getItemCooldownManager().isCoolingDown(Items.APPLE)
                            && AbilityPlayerComponent.KEY.get(ally).getCooldown() == 0,
                    "the living ally receives both refreshes");
            for (ServerPlayerEntity listener : List.of(killer, dead)) {
                check(listener.getItemCooldownManager().isCoolingDown(Items.APPLE)
                                && AbilityPlayerComponent.KEY.get(listener).getCooldown() > 0,
                        "the announcement does not grant either refresh");
            }
        } finally {
            stage.restore();
        }
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void refundsAndRefreshesKeepACoveredFloorAndItsExtension(TestContext context) {
        ServerPlayerEntity player = newPlayer(context.getWorld(), "watch_refund", null);
        Item item = Items.APPLE;
        hold(player, new ItemStack(item));
        CooldownSlot slot = ForcedCooldowns.slots(player, CooldownKind.ITEM).getFirst();
        ItemCooldownManager manager = player.getItemCooldownManager();
        manager.set(item, 5 * 20);
        Object original = ExactItemCooldowns.liveEntry(manager, item);

        check(!ForcedCooldowns.raise(player, slot, 2 * 20), "the natural cooldown already covers the floor");
        check(ForcedCooldowns.extend(player, slot, 20) && ForcedCooldowns.itemRemainingTicks(player, item) == 6 * 20,
                "the extension follows the live cooldown, not the ready snapshot");
        check(ForcedCooldowns.shortenItemKeepingForced(player, item, 4 * 20) == 4 * 20
                        && ExactItemCooldowns.liveEntry(manager, item) == original,
                "a partial refund leaves some natural time on the same entry");

        // The kept part is read before the plain remove, so owner remove hooks still release natural timers.
        // 保留部分在普通 remove 之前读取，所属模组的 remove 钩子仍会释放自然计时。
        check(ForcedCooldowns.clearItemKeepingForced(player, item) == 3 * 20
                        && ForcedCooldowns.itemRemainingTicks(player, item) == 3 * 20
                        && ExactItemCooldowns.liveEntry(manager, item) != original,
                "a refresh keeps only the covered floor and the extension on a new entry");
        check(ForcedCooldowns.shortenItemKeepingForced(player, item, 20) == 3 * 20,
                "a refund cannot cut into the forced part");
        check(ForcedCooldowns.clearItemKeepingForced(player, item) == 3 * 20
                        && ForcedCooldowns.itemRemainingTicks(player, item) == 3 * 20,
                "a second refresh finds the forced part on the replacement entry");
        manager.remove(item);
        check(ForcedCooldowns.clearItemKeepingForced(player, item) == 0 && !manager.isCoolingDown(item),
                "a plain remove leaves nothing for a refresh to restore");
        context.complete();
    }

    // ---- T-Virus / T病毒 ----

    /**
     * A Civilian holding a T-Virus: refused while dead (the vial is kept); alive, the role-free gate lets the use through
     * to the dead player's consent (PR #32: {@code RevivalOffers}), which a fake player cannot receive, so the offer is
     * "unavailable" and the vial is still kept; the accepted revival, driven as the consent callback drives it, raises
     * the corpse: the dead player is a living converted Pathogen again and the vial is spent, and the round end no longer
     * settles them by the Impostor they held before dying.
     * 持有 T病毒的平民：死亡时被拒绝（药剂保留）；存活时不读身份的门槛放行，进入死者确认（PR #32：{@code RevivalOffers}），假玩家
     * 收不到确认框，因此邀请“无法发出”，药剂仍保留；按确认回调的方式执行“已接受”的复活后尸体站起：死者重新成为存活的转化病原体，
     * 药剂被消耗，回合结算也不再按其生前的内鬼词条判定。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aCivilianRaisesACorpseWithTheTVirus(TestContext context) {
        Stage stage = new Stage(context, false);
        try {
            List<String> heard = new ArrayList<>();
            ServerPlayerEntity user = stage.join("tv_user", WatheRoles.CIVILIAN, -1.0, 0.0, heard);
            ServerPlayerEntity dead = stage.join("tv_dead", WatheRoles.CIVILIAN, 1.0, 0.0, null);
            SparkTraitsApi.grantActiveTraitForRuntime(dead, TraitIds.IMPOSTOR);
            GameFunctions.killPlayer(dead, true, null, GameConstants.DeathReasons.GUN);
            PlayerBodyEntity body = stage.bodyOf(dead);
            check(stage.game.isPlayerDead(dead.getUuid()) && dead.isSpectator(), "the victim is dead and spectating");

            ItemStack vial = new ItemStack(SparkDlcItems.tVirus());
            hold(user, vial);
            stage.game.markPlayerDead(user.getUuid());
            ActionResult refused = vial.getItem().useOnEntity(vial, user, body, Hand.MAIN_HAND);
            check(refused == ActionResult.FAIL && vial.getCount() == 1 && heard.contains(REVIVE_UNAVAILABLE)
                    && stage.game.isPlayerDead(dead.getUuid()), "a dead holder revives nobody: " + refused + " " + heard);
            stage.alive(user);

            heard.clear();
            ActionResult offered = vial.getItem().useOnEntity(vial, user, body, Hand.MAIN_HAND);
            check(offered == ActionResult.FAIL && vial.getCount() == 1 && heard.contains(OFFER_UNAVAILABLE)
                    && !heard.contains(REVIVE_UNAVAILABLE) && stage.game.isPlayerDead(dead.getUuid()),
                    "a Civilian's T-Virus passes the gate to the consent step, spending nothing: " + offered + " "
                            + heard);
            heard.clear();
            check(acceptedRevival(user, body, vial) && vial.isEmpty(), "the accepted revival spends the vial: " + heard);
            check(GameFunctions.isPlayerPlayingAndAlive(dead) && !dead.isSpectator(), "the dead player lives again");
            check(PathogenRules.isPathogen(stage.game.getRole(dead))
                            && stage.game.getRole(dead) == Noellesroles.PATHOGEN
                            && PathogenStrainComponent.KEY.get(dead).isConverted(),
                    "and is a converted Pathogen: " + stage.game.getRole(dead));
            List<Identifier> settledBy = SparkTraitsApi.getRoundEndTraitIds(stage.world, dead.getUuid());
            check(settledBy.isEmpty(), "settled without the traits of the life that ended: " + settledBy);
            check(body.isRemoved() && heard.contains(REVIVE_DONE), "the corpse is gone and the user is told: " + heard);
            check(stage.game.getRole(user) == WatheRoles.CIVILIAN, "the user's role is untouched");
        } finally {
            stage.restore();
        }
        context.complete();
    }

    /**
     * The consent callback's accepted branch ({@code PathogenReviveService.handleTVirus(..., true)}), which a fake dead
     * player can never reach through the dialog; reflection, since production keeps it private and the rules forbid a
     * test-only accessor.
     * 确认回调的“已接受”分支（{@code PathogenReviveService.handleTVirus(..., true)}），假死者无法经确认框触发；生产代码保持其私有，
     * 规则又禁止只为测试添加访问器，因此通过反射调用。
     */
    private static boolean acceptedRevival(ServerPlayerEntity user, PlayerBodyEntity body, ItemStack dose) {
        try {
            java.lang.reflect.Method handle = PathogenReviveService.class.getDeclaredMethod("handleTVirus",
                    ServerPlayerEntity.class, PlayerBodyEntity.class, ItemStack.class, boolean.class);
            handle.setAccessible(true);
            return (boolean) handle.invoke(null, user, body, dose, true);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("PathogenReviveService.handleTVirus is gone; update this test", e);
        }
    }

    // ---- Detective kit / 侦探道具 ----

    /**
     * A Civilian holding the magnifier: files nothing while dead, then files the corpse into their own folder and
     * questions a suspect for the distance at the time of death; a role assignment afterwards takes neither the kit nor
     * the filed case, and the folder of a player who carries no kit is emptied as before.
     * 持有放大镜的平民：死亡时无法记录，随后把尸体记入自己的文件夹，并审问一名嫌疑人得到案发时的距离；之后的身份分配既不收走
     * 道具也不清除已记录的命案，而未携带道具的玩家的文件夹与以往一样被清空。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aCivilianInvestigatesWithTheMagnifier(TestContext context) {
        Stage stage = new Stage(context, false);
        try {
            List<String> heard = new ArrayList<>();
            ServerPlayerEntity user = stage.join("dt_user", WatheRoles.CIVILIAN, -2.0, 0.0, heard);
            ServerPlayerEntity dead = stage.join("dt_dead", WatheRoles.CIVILIAN, 0.0, 0.0, null);
            ServerPlayerEntity suspect = stage.join("dt_suspect", WatheRoles.CIVILIAN, 0.0, 2.0, null);
            GameFunctions.killPlayer(dead, true, null, GameConstants.DeathReasons.GUN);
            PlayerBodyEntity body = stage.bodyOf(dead);

            Item magnifier = SparkDlcItems.magnifier();
            ItemStack glass = new ItemStack(magnifier);
            hold(user, glass);
            user.getInventory().setStack(1, new ItemStack(SparkDlcItems.caseFolder()));
            DetectiveCasePlayerComponent folder = DetectiveCasePlayerComponent.KEY.get(user);
            check(DetectiveCaseService.canUseKit(user) && folder.getCases().isEmpty(), "a living Civilian may use the kit");

            stage.game.markPlayerDead(user.getUuid());
            check(!DetectiveCaseService.canUseKit(user), "a dead holder may not");
            magnifier.useOnEntity(glass, user, body, Hand.MAIN_HAND);
            check(folder.getCases().isEmpty() && !heard.contains(CASE_RECORDED), "a dead holder files nothing");
            stage.alive(user);

            magnifier.useOnEntity(glass, user, body, Hand.MAIN_HAND);
            check(folder.getCases().size() == 1 && folder.getSelectedCase() != null && heard.contains(CASE_RECORDED),
                    "a Civilian files the corpse: " + heard);
            check(!folder.getSelectedCase().getVictimName().isBlank(),
                    "the case names its victim: " + folder.getSelectedCase().getVictimName());

            DetectiveCaseService.handleInterrogate(user, suspect.getUuid());
            check(folder.getSelectedCase().getSuspects().size() == 1 && heard.contains(CLUE)
                            && user.getItemCooldownManager().isCoolingDown(magnifier),
                    "the suspect answers with a distance and the magnifier cools down: " + heard);

            // A role assignment inside the round: the kit and the case stay with a non-Detective who carries them.
            // 对局内的一次身份分配：携带道具的非侦探保留道具与命案。
            DetectiveCaseService.assignForRole(user, WatheRoles.CIVILIAN);
            check(user.getInventory().getStack(0) == glass && !glass.isEmpty()
                            && user.getInventory().getStack(1).isOf(SparkDlcItems.caseFolder())
                            && folder.getCases().size() == 1,
                    "a role assignment takes neither the kit nor the case");
            user.getInventory().clear();
            DetectiveCaseService.assignForRole(user, WatheRoles.CIVILIAN);
            check(folder.getCases().isEmpty(), "a non-Detective without the kit starts with an empty folder");
        } finally {
            DetectiveCaseService.clearRoundState(stage.world);
            stage.restore();
        }
        context.complete();
    }

    // ---- Detective Badge / 侦探徽章 ----

    /**
     * A Civilian holding Detective Badges: nothing is handed over in creative mode; then a badge goes to a living
     * player, whose killer starts being revealed to the giver, with the note. As a non-Sherry the giver's component
     * keeps the badge ledger over its own tick and over a role assignment, and drops a reveal at the 推演 pace.
     * 持有侦探徽章的平民：创造模式下无法赠出；随后徽章交给一名存活玩家，该玩家被杀后凶手开始对赠送者揭示，并发放纸条。赠送者并非
     * 雪莉，其组件在自身的刻与身份分配之后保留徽章记录，并清除推演节奏的揭示。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aCivilianHandsOverTheDetectiveBadge(TestContext context) {
        Stage stage = new Stage(context, false);
        try {
            List<String> heard = new ArrayList<>();
            ServerPlayerEntity giver = stage.join("sb_giver", WatheRoles.CIVILIAN, -2.0, 0.0, heard);
            ServerPlayerEntity holder = stage.join("sb_holder", WatheRoles.CIVILIAN, 0.0, 0.0, null);
            ServerPlayerEntity second = stage.join("sb_second", WatheRoles.CIVILIAN, 0.0, 2.0, null);
            ServerPlayerEntity killer = stage.join("sb_killer", WatheRoles.KILLER, 2.0, 0.0, null);
            SherryComponent ledger = SherryComponent.KEY.get(giver);
            ItemStack badges = new ItemStack(SparkDlcItems.sherryBadge(), 2);
            hold(giver, badges);

            giver.changeGameMode(GameMode.CREATIVE);
            handOver(stage, giver, holder);
            check(badges.getCount() == 2 && !ledger.isBadgeHolder(holder.getUuid()), "a creative giver hands nothing over");
            giver.changeGameMode(GameMode.SURVIVAL);

            handOver(stage, giver, holder);
            check(badges.getCount() == 1 && ledger.isBadgeHolder(holder.getUuid()) && heard.contains(BADGE_HANDED),
                    "a Civilian hands the badge over: " + heard);
            handOver(stage, giver, second);
            check(badges.isEmpty() && ledger.isBadgeHolder(second.getUuid()), "and a second one to another player");

            GameFunctions.killPlayer(holder, true, killer, GameConstants.DeathReasons.KNIFE);
            check(stage.game.isPlayerDead(holder.getUuid()), "the badge holder is dead");
            check(!ledger.isBadgeHolder(holder.getUuid()) && heard.contains(BADGE_HOLDER_KILLED)
                            && giver.getInventory().contains(stack -> stack.isOf(SparkDlcItems.sherryNote())),
                    "the giver gets the note for the dead holder: " + heard);
            check(ledger.getTrackedIntervalTicks(killer.getUuid()) == SherryRules.BADGE_REVEAL_INTERVAL_TICKS
                    && ledger.isRevealed(killer.getUuid()), "and the killer is revealed at the badge's pace");

            // The giver is no Sherry: the badge ledger outlives the component's own tick, a faster reveal does not.
            // 赠送者不是雪莉：徽章记录在组件自身的刻之后仍在，更快的揭示则不在。
            check(ledger.track(second.getUuid(), SherryRules.DEDUCTION_REVEAL_INTERVAL_TICKS), "a reveal at the 推演 pace");
            ledger.serverTick();
            check(ledger.isTracked(killer.getUuid()) && ledger.isBadgeHolder(second.getUuid()),
                    "a non-Sherry keeps the badge ledger over a tick");
            check(!ledger.isTracked(second.getUuid()) && ledger.getDeductionCooldownTicks() == 0,
                    "and holds nothing of her skills");
            ledger.assignForRole(WatheRoles.CIVILIAN);
            check(ledger.isTracked(killer.getUuid()) && ledger.isBadgeHolder(second.getUuid()),
                    "a role assignment inside the round keeps the badge ledger");

            // Her own state is untouched: a Sherry keeps a 推演 reveal over the same tick.
            // 她自己的状态不受影响：雪莉在同样的一刻之后保留推演的揭示。
            ServerPlayerEntity sherry = stage.join("sb_sherry", SparkDlcRoles.sherry(), -2.0, 2.0, null);
            SherryComponent hers = SherryComponent.KEY.get(sherry);
            check(hers.track(killer.getUuid(), SherryRules.DEDUCTION_REVEAL_INTERVAL_TICKS), "her deduction reveal");
            hers.serverTick();
            check(hers.getTrackedIntervalTicks(killer.getUuid()) == SherryRules.DEDUCTION_REVEAL_INTERVAL_TICKS,
                    "a Sherry keeps the reveal her 推演 bought");
        } finally {
            stage.restore();
        }
        context.complete();
    }

    // ---- Big Dog Portrait / 大狗画像 ----

    /**
     * A Civilian carrying the Big Dog Portrait: a kill out of range is not punished, a kill beside the carrier is, and
     * a killer is never punished by the portrait in their own inventory.
     * 携带大狗画像的平民：范围之外的击杀不受惩罚，携带者身边的击杀受惩罚，凶手绝不会被自己背包里的画像惩罚。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aCivilianCarryingTheBigDogPortraitPunishesAKiller(TestContext context) {
        Stage stage = new Stage(context, false);
        try {
            List<String> carrierHeard = new ArrayList<>();
            List<String> killerHeard = new ArrayList<>();
            ServerPlayerEntity carrier = stage.join("bd_carrier", WatheRoles.CIVILIAN, -2.0, 0.0, carrierHeard);
            ServerPlayerEntity victim = stage.join("bd_victim", WatheRoles.CIVILIAN, 0.0, 0.0, null);
            ServerPlayerEntity killer = stage.join("bd_killer", WatheRoles.KILLER, 2.0, 0.0, killerHeard);
            carrier.getInventory().setStack(5, new ItemStack(SparkDlcItems.bigDogPortrait()));

            // Twelve blocks above the kill: outside the dog's ten. / 在击杀上方十二格：超出大狗的十格。
            Vec3d beside = carrier.getPos();
            carrier.setPosition(beside.add(0.0, 12.0, 0.0));
            GameFunctions.killPlayer(victim, true, killer, GameConstants.DeathReasons.KNIFE);
            check(stage.game.isPlayerDead(victim.getUuid()) && !killer.hasStatusEffect(StatusEffects.SLOWNESS)
                    && !killerHeard.contains(DOG_PUNISHED), "a kill out of the dog's range is not punished");

            stage.reviveAt(victim, 0.0, 0.0);
            carrier.setPosition(beside);
            GameFunctions.killPlayer(victim, true, killer, GameConstants.DeathReasons.KNIFE);
            StatusEffectInstance slowness = killer.getStatusEffect(StatusEffects.SLOWNESS);
            check(stage.game.isPlayerDead(victim.getUuid()) && slowness != null && slowness.getAmplifier() == 3
                            && killer.hasStatusEffect(StatusEffects.BLINDNESS) && killerHeard.contains(DOG_PUNISHED),
                    "a Civilian's dog punishes the killer: " + slowness + " " + killerHeard);
            check(carrierHeard.contains(DOG_LOCKED), "and tells its carrier: " + carrierHeard);

            // The killer's own portrait and nobody else's: no dog turns on the one who carries it.
            // 只有凶手自己带着画像：没有大狗会盯上携带它的人。
            stage.reviveAt(victim, 0.0, 0.0);
            killer.clearStatusEffects();
            killerHeard.clear();
            carrier.getInventory().clear();
            killer.getInventory().setStack(5, new ItemStack(SparkDlcItems.bigDogPortrait()));
            GameFunctions.killPlayer(victim, true, killer, GameConstants.DeathReasons.KNIFE);
            check(stage.game.isPlayerDead(victim.getUuid()) && !killer.hasStatusEffect(StatusEffects.SLOWNESS)
                    && !killerHeard.contains(DOG_PUNISHED), "a killer's own portrait does not punish them");
        } finally {
            stage.restore();
        }
        context.complete();
    }

    // ---- 狮身豪 hand gun / 狮身豪“手”枪 ----

    /**
     * A Civilian holding the hand gun: refused while dead (the fist is not loaded); with health mode on a fist in the
     * leg wounds and gives the shooter the gun's Speed; with health mode off the fist kills with its own reason and
     * gives Speed and Glowing; a fist at nobody is a miss with its line. Hao, the Sphinx Hao's own purse, is never
     * paid to this shooter.
     * 持有“手”枪的平民：死亡时被拒绝（拳头不会被装填）；血量模式开启时打中腿部的拳头造成伤势，射手获得这把枪的速度；血量模式
     * 关闭时拳头以其自身的死因击杀，射手获得速度与发光；没有打中任何人的拳头算打空并带提示。豪度值是狮身豪自己的钱包，从不
     * 付给这名射手。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aCivilianFiresTheSphinxHaoHandGun(TestContext context) {
        Stage stage = new Stage(context, true);
        try {
            List<String> heard = new ArrayList<>();
            ServerPlayerEntity shooter = stage.outside("hg_shooter", WatheRoles.CIVILIAN, heard);
            ServerPlayerEntity victim = stage.join("hg_victim", WatheRoles.CIVILIAN, 1.0, 0.0, null);
            victim.setYaw(90.0F);
            victim.setHeadYaw(90.0F);
            victim.bodyYaw = 90.0F;
            SphinxHaoPlayerComponent purse = SphinxHaoPlayerComponent.KEY.get(shooter);
            BodyHealthComponent pool = BodyHealthComponent.KEY.get(victim);
            ItemStack gun = new ItemStack(SparkDlcItems.sphinxHaoHandGun());
            hold(shooter, gun);
            aim(shooter, victim, LEG_UP, LEG_SIDE);

            stage.game.markPlayerDead(shooter.getUuid());
            shooter.getInventory().setStack(1, new ItemStack(SparkDlcItems.sphinxHaoFistAmmo()));
            ActionResult refused = gun.getItem().use(stage.world, shooter, Hand.MAIN_HAND).getResult();
            check(refused == ActionResult.PASS && !SphinxHaoHandGunItem.isLoaded(gun)
                    && !shooter.getInventory().getStack(1).isEmpty(), "a dead holder loads nothing: " + refused);
            stage.alive(shooter);

            int[] whole = pool.snapshot();
            fireFist(stage, shooter, gun, heard);
            StatusEffectInstance speed = shooter.getStatusEffect(StatusEffects.SPEED);
            check(GameFunctions.isPlayerPlayingAndAlive(victim) && !Arrays.equals(pool.snapshot(), whole),
                    "health mode on: a Civilian's fist wounds the leg: " + Arrays.toString(pool.snapshot()));
            check(speed != null && speed.getAmplifier() == SphinxHaoRules.MISS_SPEED_AMPLIFIER
                            && !shooter.hasStatusEffect(StatusEffects.GLOWING) && !heard.contains(FIST_MISS),
                    "a wound gives the gun's Speed without the miss line: " + speed + " " + heard);
            check(purse.hao() == 0, "hao is not paid to a shooter who is no Sphinx Hao: " + purse.hao());

            stage.mode.setEnabled(false);
            pool.restoreAll();
            check(KILLS.isEmpty(), "the wound killed nobody: " + KILLS);
            aim(shooter, victim, CHEST_UP, 0.0);
            fireFist(stage, shooter, gun, heard);
            speed = shooter.getStatusEffect(StatusEffects.SPEED);
            check(stage.game.isPlayerDead(victim.getUuid()), "health mode off: a Civilian's fist kills");
            check(KILLS.size() == 1 && KILLS.get(0).victim() == victim && KILLS.get(0).killer() == shooter
                            && KILLS.get(0).reason() == SparkDlcDeathReasons.SPHINX_HAO_FIST,
                    "as the shooter's kill, with the fist's own reason: " + KILLS);
            check(speed != null && speed.getAmplifier() == SphinxHaoRules.KILL_SPEED_AMPLIFIER
                            && shooter.hasStatusEffect(StatusEffects.GLOWING) && !heard.contains(FIST_MISS),
                    "a kill gives Speed and Glowing: " + speed + " " + heard);

            fireFist(stage, shooter, gun, heard);
            speed = shooter.getStatusEffect(StatusEffects.SPEED);
            check(heard.contains(FIST_MISS) && speed != null
                            && speed.getAmplifier() == SphinxHaoRules.MISS_SPEED_AMPLIFIER && purse.hao() == 0,
                    "a fist at nobody is a miss, still without hao: " + heard + " " + purse.hao());
        } finally {
            stage.restore();
        }
        context.complete();
    }

    // ---- Helpers / 辅助 ----

    /** The badge's real entry: Fabric's use-entity event, as the interact packet fires it. / 徽章的真实入口：Fabric 的使用实体事件。 */
    private static void handOver(Stage stage, ServerPlayerEntity giver, ServerPlayerEntity target) {
        UseEntityCallback.EVENT.invoker().interact(giver, stage.world, Hand.MAIN_HAND, target, null);
    }

    /** Loads one fist from the inventory and fires it. / 从背包装填一发拳头并开火。 */
    private static void fireFist(Stage stage, ServerPlayerEntity shooter, ItemStack gun, List<String> heard) {
        shooter.clearStatusEffects();
        heard.clear();
        shooter.getInventory().setStack(1, new ItemStack(SparkDlcItems.sphinxHaoFistAmmo()));
        gun.getItem().use(stage.world, shooter, Hand.MAIN_HAND);
        check(shooter.getInventory().getStack(1).isEmpty() && SphinxHaoHandGunItem.isLoaded(gun), "the fist is loaded");
        gun.getItem().use(stage.world, shooter, Hand.MAIN_HAND);
        check(!SphinxHaoHandGunItem.isLoaded(gun), "the hand gun fired");
    }

    /**
     * Puts the shooter's eyes {@link #SHOT_DISTANCE} west of the victim, {@code up} above its soles and {@code side}
     * off its axis, looking level east. / 把射手的眼睛放在受害者以西 {@link #SHOT_DISTANCE} 处、高出其脚底 {@code up}、偏离其
     * 轴线 {@code side}，水平朝东看。
     */
    private static void aim(ServerPlayerEntity shooter, ServerPlayerEntity victim, double up, double side) {
        Vec3d eyes = victim.getPos().add(-SHOT_DISTANCE, up, side);
        shooter.setPosition(eyes.x, eyes.y - shooter.getStandingEyeHeight(), eyes.z);
        shooter.setYaw(-90.0F);
        shooter.setHeadYaw(-90.0F);
        shooter.setPitch(0.0F);
        check(shooter.getEyePos().distanceTo(eyes) < 1.0e-6, "the shooter's eyes are where the test put them");
    }

    private static void hold(ServerPlayerEntity player, ItemStack stack) {
        player.getInventory().selectedSlot = 0;
        player.getInventory().setStack(0, stack);
    }

    /**
     * One faked running round and its cast. Everything it changes is put back in {@link #restore}.
     * 一场伪造的进行中对局及其参与者。它改动的一切都在 {@link #restore} 中恢复。
     */
    private static final class Stage {
        final ServerWorld world;
        final GameWorldComponent game;
        final HealthModeComponent mode;
        /** Feet of a player at the middle of the test structure. / 位于测试结构中央的玩家脚底位置。 */
        final Vec3d centre;
        private final GameTimeComponent clock;
        private final Map<UUID, ServerPlayerEntity> online;
        private final List<ServerPlayerEntity> cast = new ArrayList<>();
        private final List<ServerPlayerEntity> inWorld = new ArrayList<>();
        private final GameWorldComponent.GameStatus statusBefore;
        private final boolean modeBefore;
        private final int timeBefore;
        private final int psychosBefore;
        private final boolean pvpBefore;

        Stage(TestContext context, boolean healthMode) {
            world = context.getWorld();
            game = GameWorldComponent.KEY.get(world);
            mode = HealthModeComponent.KEY.get(world.getServer().getScoreboard());
            clock = GameTimeComponent.KEY.get(world);
            online = onlinePlayers(world);
            statusBefore = game.getGameStatus();
            modeBefore = mode.isEnabled();
            timeBefore = clock.getTime();
            psychosBefore = game.getPsychosActive();
            pvpBefore = world.getServer().isPvpEnabled();
            centre = Vec3d.ofBottomCenter(context.getAbsolutePos(new BlockPos(4, 2, 4)));
            // See BodyDamageGameTest.Round: a test may start inside the fade of Wathe's own stop at server start.
            // 见 BodyDamageGameTest.Round：测试可能在服务器启动时 Wathe 自身停止流程的淡出期间开始。
            if (statusBefore == GameWorldComponent.GameStatus.STOPPING && game.getRoles().isEmpty()) {
                game.setGameStatus(GameWorldComponent.GameStatus.INACTIVE);
            }
            check(!game.isRunning(), "no round runs when a test starts: " + statusBefore);
            mode.setEnabled(healthMode);
            game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
            startRecording();
        }

        /**
         * A living participant standing {@code east} / {@code south} of the centre, in the world and listed as online.
         * 一名存活的参与者，站在中央以东 {@code east}、以南 {@code south} 处，位于世界中并被列为在线。
         */
        ServerPlayerEntity join(String name, Role role, double east, double south, @Nullable List<String> heard) {
            ServerPlayerEntity player = outside(name, role, heard);
            player.setPosition(centre.add(east, 0.0, south));
            check(world.spawnEntity(player) && world.getPlayers().contains(player), name + " is in the world");
            inWorld.add(player);
            online.put(player.getUuid(), player);
            return player;
        }

        /** A living participant who is not put into the world. / 一名不放入世界的存活参与者。 */
        ServerPlayerEntity outside(String name, Role role, @Nullable List<String> heard) {
            ServerPlayerEntity player = newPlayer(world, name, heard);
            player.setPosition(centre);
            game.addRole(player, role);
            cast.add(player);
            check(GameFunctions.isPlayerPlayingAndAlive(player), "the faked round counts " + name + " as alive");
            return player;
        }

        /** Takes a player off Wathe's dead list. / 把玩家移出 Wathe 的死亡名单。 */
        void alive(ServerPlayerEntity player) {
            ((GameWorldComponentAccessor) game).sparkdlc$getDeadPlayers().remove(player.getUuid());
            check(GameFunctions.isPlayerPlayingAndAlive(player), "the player is alive again");
        }

        /** Brings a killed player back, whole, at the given spot. / 让被杀的玩家完整地回到指定位置。 */
        void reviveAt(ServerPlayerEntity player, double east, double south) {
            bodiesOf(player).forEach(Entity::discard);
            player.changeGameMode(GameMode.SURVIVAL);
            player.setPosition(centre.add(east, 0.0, south));
            BodyHealthComponent.KEY.get(player).restoreAll();
            alive(player);
            check(!player.isSpectator(), "the revived player is no spectator");
        }

        PlayerBodyEntity bodyOf(ServerPlayerEntity player) {
            List<PlayerBodyEntity> bodies = bodiesOf(player);
            check(bodies.size() == 1, "one corpse of " + player.getGameProfile().getName() + ": " + bodies.size());
            return bodies.get(0);
        }

        List<PlayerBodyEntity> bodiesOf(ServerPlayerEntity player) {
            UUID uuid = player.getUuid();
            return world.getEntitiesByClass(PlayerBodyEntity.class, new Box(centre, centre).expand(24.0),
                    corpse -> !corpse.isRemoved() && uuid.equals(corpse.getPlayerUuid()));
        }

        void restore() {
            stopRecording();
            for (ServerPlayerEntity player : cast) {
                UUID uuid = player.getUuid();
                if (player.isUsingItem()) {
                    player.clearActiveItem();
                }
                bodiesOf(player).forEach(Entity::discard);
                online.remove(uuid, player);
                game.getRoles().remove(uuid);
                game.getGameProfiles().remove(uuid);
                ((GameWorldComponentAccessor) game).sparkdlc$getDeadPlayers().remove(uuid);
            }
            for (ServerPlayerEntity player : inWorld) {
                player.remove(Entity.RemovalReason.DISCARDED);
            }
            world.getEntitiesByClass(SphinxHaoFistEntity.class, new Box(centre, centre).expand(32.0), fist -> true)
                    .forEach(Entity::discard);
            if (game.getGameStatus() != statusBefore) {
                game.setGameStatus(statusBefore);
            }
            if (game.getPsychosActive() != psychosBefore) {
                game.setPsychosActive(psychosBefore);
            }
            mode.setEnabled(modeBefore);
            if (clock.getTime() != timeBefore) {
                clock.setTime(timeBefore);
            }
            world.getServer().setPvpEnabled(pvpBefore);
        }
    }

    /**
     * Records every death Wathe commits while a {@link Stage} is open. The listener is registered once and stays; it
     * does nothing outside a stage of this class.
     * 在 {@link Stage} 打开期间记录 Wathe 落定的每一次死亡。监听器只注册一次并一直保留；在本类的对局之外不做任何事。
     */
    private static synchronized void startRecording() {
        if (!listening) {
            listening = true;
            KillPlayer.AFTER.register((victim, killer, reason) -> {
                if (recording) {
                    KILLS.add(new Kill(victim, killer, reason));
                }
            });
        }
        recording = true;
        KILLS.clear();
    }

    private static synchronized void stopRecording() {
        recording = false;
        KILLS.clear();
    }

    /**
     * Vanilla's map of online players by UUID ({@code PlayerManager.getPlayer} reads it); see
     * {@code ProjectileBodyHitGameTest#onlinePlayers}. Read by its dev-runtime name; this source set never ships.
     * 原版按 UUID 索引的在线玩家表（{@code PlayerManager.getPlayer} 读取它）；见 {@code ProjectileBodyHitGameTest#onlinePlayers}。
     * 按开发运行时的名称读取；本源码集从不发布。
     */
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

    /**
     * A new server player, connected through a handler that sends nothing; with {@code heard} it also keeps the
     * translation key of every chat or action-bar line it is sent. See {@code BodyDamageGameTest#newPlayer}.
     * 一名新的服务端玩家，经由不发送任何数据的处理器连接；给出 {@code heard} 时还会记下发给它的每条聊天或动作栏文本的翻译键。
     * 见 {@code BodyDamageGameTest#newPlayer}。
     */
    private static ServerPlayerEntity newPlayer(ServerWorld world, String name, @Nullable List<String> heard) {
        UUID uuid = UUID.nameUUIDFromBytes(("sparkdlc-gametest-any-holder-five-" + name).getBytes(StandardCharsets.UTF_8));
        ServerPlayerEntity player = new ServerPlayerEntity(world.getServer(), world, new GameProfile(uuid, name),
                SyncedClientOptions.createDefault());
        new ListeningNetworkHandler(player, heard);
        check(player.networkHandler != null && !player.isSpectator() && !player.isCreative(),
                "a new server player is connected and in survival");
        return player;
    }

    /** Sends nothing; its superclass makes it the player's handler. / 不发送任何数据；其父类会把它设为该玩家的处理器。 */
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
        }
    }

    private static void check(boolean condition, String what) {
        if (!condition) {
            throw new GameTestException(what);
        }
    }
}
