package dev.caecorthus.sparkdlc.role.civilian.judge;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.caecorthus.sparkdlc.attack.api.AttackOutcome;
import dev.caecorthus.sparkdlc.attack.api.Attacks;
import dev.caecorthus.sparkdlc.health.BodyDamageRules;
import dev.caecorthus.sparkdlc.health.BodyDamageService;
import dev.caecorthus.sparkdlc.health.BodyHealthComponent;
import dev.caecorthus.sparkdlc.health.BodyHit;
import dev.caecorthus.sparkdlc.health.BodyPart;
import dev.caecorthus.sparkdlc.health.HealthModeComponent;
import dev.caecorthus.sparkdlc.health.condition.BodyConditionService;
import dev.caecorthus.sparkdlc.health.hitbox.BodyHitboxRules;
import dev.caecorthus.sparkdlc.health.hitbox.BodyHitboxes;
import dev.caecorthus.sparkdlc.item.m16a4.M16A4Item;
import dev.caecorthus.sparkdlc.item.m16a4.M16A4Rules;
import dev.caecorthus.sparkdlc.mixin.wathe.GameWorldComponentAccessor;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostComponent;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostRealmService;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import dev.doctor4t.wathe.entity.PlayerBodyEntity;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.ItemEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.network.ClientConnection;
import net.minecraft.network.NetworkSide;
import net.minecraft.network.PacketCallbacks;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.common.SyncedClientOptions;
import net.minecraft.network.packet.s2c.play.GameMessageS2CPacket;
import net.minecraft.network.packet.s2c.play.PlaySoundS2CPacket;
import net.minecraft.network.packet.s2c.play.TitleS2CPacket;
import net.minecraft.server.PlayerManager;
import net.minecraft.server.network.ConnectedClientData;
import net.minecraft.server.network.ServerPlayNetworkHandler;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvents;
import net.minecraft.test.GameTest;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;
import net.minecraft.text.TranslatableTextContent;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.level.ServerWorldProperties;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * The Judge's sentences (owner's 2026-12-07 rework), through the feature's real entry ({@link JudgeRuntime#confirmSelection}
 * on a selection session the component opened): a judgment costs 50 whatever the verdict, and its sentence follows the
 * defendant's kills this round (none acquits, 1 reveals for 10 s, 2-3 reveal for 20 s and ban kills for 5 s, 4-7 reveal
 * and ban for 30 s, 8 and more condemn: revealed for the rest of the round, and the Judge receives an M16A4 that hits
 * only the condemned); a refused judgment (a defendant still under a sentence, a balance below the cost) is free; the
 * kill ban voids the banned player's attacks in both damage modes until it ends; the condemned-only rifle works the
 * same for a holder of any role (the iron rule: an item is never bound to a role) and its rounds pass through everyone
 * who is not condemned; and the round ledger survives its saved form, including a round saved before the rework.
 *
 * <p>The harness is that of the other role tests: real server players behind a handler that only listens (it keeps
 * the translation keys, titles and anvil sounds a player is sent), put into the test world and into the server's
 * online lookup the Judge uses to find a defendant, a faked running round, one server task per test, and a
 * {@code finally} that puts the round status, the health-mode switch, the world clock and the Judge ledger back.</p>
 *
 * 大法官的刑罚（所有者 2026-12-07 重做），经由该功能的真实入口（在组件打开的选择会话上调用 {@link JudgeRuntime#confirmSelection}）
 * 检验：无论判决如何，每次审判花费 50；刑罚取决于被告本局的击杀数（0 次无罪；1 次透视 10 秒；2–3 次透视 20 秒并禁杀 5 秒；
 * 4–7 次透视并禁杀 30 秒；8 次及以上判为死囚：本局剩余时间透视，法官获得一把只能击中死囚的 M16A4）；被拒绝的审判（被告仍在刑期中、
 * 余额不足）不收费；禁杀在结束前于两种伤害模式下都使被禁者的攻击无效；只打死囚的步枪对任何职业的持有者都一样（铁令：物品永不
 * 绑定职业），其子弹穿过所有非死囚；回合账本经存档形式往返后保持不变，包括重做之前保存的回合。
 *
 * <p>测试支架与其他职业测试相同：真实的服务端玩家，其处理器只负责收听（记下发给该玩家的翻译键、标题与铁砧音效），被放入测试世界
 * 以及法官用来查找被告的服务端在线索引；伪造的进行中对局；每个测试一个服务器任务；并在 {@code finally} 中恢复对局状态、血量模式
 * 开关、世界时钟与法官账本。</p>
 */
public final class JudgeSentenceGameTest implements FabricGameTest {
    /** One pixel of the player model at scale 1. / 1 倍缩放下玩家模型的一个像素。 */
    private static final double PX = 1.875 / 32.0;
    /** The height above the soles at which a level shot passes the chest. / 水平射击穿过胸部时距脚底的高度。 */
    private static final double CHEST_UP = 20 * PX;
    /** Targets face west (-X), towards the shooter. / 目标面朝西（-X），朝向射手。 */
    private static final float TARGET_YAW = 90.0F;
    /** The shooter looks east (+X), level. / 射手水平朝东（+X）看。 */
    private static final float SHOOTER_YAW = -90.0F;
    /** What the listening handler writes for the verdict's anvil crash. / 收听处理器为判决的铁砧巨响记下的内容。 */
    private static final String ANVIL = "sound:anvil_land";
    private static final String TITLE_PREFIX = "title:";
    private static final String JUDGE_KEY = "message.sparkdlc.judge.";
    private static final String DEATH_TITLE = TITLE_PREFIX + "title.sparkdlc.judge.death_sentence";

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void realmGhostIsListedAndSentenced(TestContext context) {
        Court court = new Court(context, "realm");
        ServerPlayerEntity ghost = court.join("ghost", SparkDlcRoles.sackGhost(), 3, 1);
        try {
            ServerPlayerEntity judge = court.join("judge", SparkDlcRoles.judge(), 1, 1);
            ServerPlayerEntity other = court.join("other", WatheRoles.CIVILIAN, 2, 1);
            court.begin(false);
            court.kills(ghost, 2);
            SackGhostComponent state = SackGhostComponent.KEY.get(ghost);
            state.begin(8);
            state.setStage(3);
            SackGhostRealmService.tryOpen(ghost);
            check(SackGhostRealmService.isOpen(ghost), "the realm is open");
            check(JudgeRuntime.canSelect(judge, ghost) && JudgeRuntime.canSelect(judge, other)
                    && !JudgeRuntime.canSelect(judge, judge), "both defendants are listed, never the Judge");
            PlayerShopComponent shop = PlayerShopComponent.KEY.get(judge);
            shop.setBalance(100);
            court.judge(judge, ghost);
            check(court.component.isSentenced(ghost.getUuid()) && shop.getBalance() == 50,
                    "the realm ghost receives a medium sentence for one payment");
        } finally {
            SackGhostRealmService.end(ghost, false);
            court.close();
        }
        context.complete();
    }

    // ---- Tiers / 刑罚档位 ----

    /**
     * Each tier through the real judgment: defendants with 0, 1, 2, 4 and 8 kills cost the Judge 50 each; 0 acquits
     * (nothing seen, nothing banned, nobody hears a thing), 1 reveals for 200 ticks, 2 reveals for 400 ticks and bans
     * kills for 100 (the ban ends first, the reveal goes on), 4 reveals and bans for 600, 8 condemns (revealed for good,
     * no ban) with a title for everyone and the condemned-only M16A4 in the Judge's inventory, which no lower tier
     * gives. Every guilty verdict is heard by every player as an anvil, and the defendant is told.
     * 经由真实审判检验每一档：击杀数为 0、1、2、4、8 的被告各让法官花费 50；0 次无罪（无人透视、无禁杀、谁也听不到任何声音），1 次
     * 透视 200 刻，2 次透视 400 刻并禁杀 100 刻（禁杀先结束，透视继续），4 次透视并禁杀 600 刻，8 次判为死囚（永久透视、无禁杀），
     * 所有人看到标题，法官物品栏中出现只打死囚的 M16A4，更低的档位都不给。每次有罪判决所有玩家都会听到铁砧声，被告会收到提示。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void eachTierFollowsTheDefendantsKills(TestContext context) {
        for (int kills = 0; kills <= 12; kills++) {
            JudgeRules.Sentence expected = kills == 0 ? JudgeRules.Sentence.ACQUITTED
                    : kills == 1 ? JudgeRules.Sentence.LIGHT
                    : kills <= 3 ? JudgeRules.Sentence.MEDIUM
                    : kills <= 7 ? JudgeRules.Sentence.HEAVY
                    : JudgeRules.Sentence.DEATH;
            check(JudgeRules.sentenceFor(kills) == expected,
                    kills + " kills: expected " + expected + " but was " + JudgeRules.sentenceFor(kills));
        }
        check(JudgeRules.JUDGMENT_COST == 50, "a judgment costs 50: " + JudgeRules.JUDGMENT_COST);

        Court court = new Court(context, "tiers");
        try {
            ServerPlayerEntity judge = court.join("judge", SparkDlcRoles.judge(), 1, 1);
            ServerPlayerEntity innocent = court.join("d0", WatheRoles.CIVILIAN, 2, 1);
            ServerPlayerEntity light = court.join("d1", WatheRoles.CIVILIAN, 3, 1);
            ServerPlayerEntity medium = court.join("d2", WatheRoles.KILLER, 4, 1);
            ServerPlayerEntity heavy = court.join("d4", WatheRoles.KILLER, 5, 1);
            ServerPlayerEntity doomed = court.join("d8", WatheRoles.KILLER, 6, 1);
            court.begin(false);
            court.kills(light, 1);
            court.kills(medium, 2);
            court.kills(heavy, 4);
            court.kills(doomed, 8);
            PlayerShopComponent shop = PlayerShopComponent.KEY.get(judge);
            shop.setBalance(250);
            JudgeWorldComponent component = court.component;
            JudgeRoundState state = component.state();
            long now = court.world.getTime();

            // 0 kills: acquitted, charged. / 0 次：无罪，扣费。
            court.judge(judge, innocent);
            check(shop.getBalance() == 200, "an acquittal still costs 50: " + shop.getBalance());
            check(court.heard(judge).contains(JUDGE_KEY + "not_guilty"), "the Judge hears the acquittal: "
                    + court.heard(judge));
            check(!component.isRevealed(innocent.getUuid()) && !component.isSentenced(innocent.getUuid())
                    && !component.isCondemned(innocent.getUuid()), "an acquitted player is neither seen nor banned");
            court.checkNobodyHeard(ANVIL, "an acquittal");
            check(court.heard(innocent).isEmpty(), "an acquitted player is told nothing: " + court.heard(innocent));
            check(court.rifles(judge) == 0, "an acquittal gives no rifle");

            // 1 kill: revealed for 10 s, no ban. / 1 次：透视 10 秒，无禁杀。
            court.judge(judge, light);
            check(shop.getBalance() == 150, "a light sentence costs 50: " + shop.getBalance());
            check(court.heard(judge).contains(JUDGE_KEY + "sentenced"), "the Judge hears the light sentence: "
                    + court.heard(judge));
            check(component.isRevealed(light.getUuid()) && !component.isSentenced(light.getUuid())
                    && !JudgeRuntime.blocksKill(court.world, light.getUuid(), innocent.getUuid())
                    && !component.isCondemned(light.getUuid()), "one kill reveals and does not ban");
            check(state.remainingRevealTicks(light.getUuid(), now) == 200, "the reveal lasts 200 ticks: "
                    + state.remainingRevealTicks(light.getUuid(), now));
            check(state.isRevealed(light.getUuid(), now + 199) && !state.isRevealed(light.getUuid(), now + 200),
                    "the light reveal ends at 200 ticks");
            court.checkEveryoneHeard(ANVIL, "a light sentence");
            check(court.heard(light).contains(JUDGE_KEY + "defendant.sentenced"), "the defendant is told: "
                    + court.heard(light));
            court.checkNobodyHeard(DEATH_TITLE, "a light sentence");
            check(court.rifles(judge) == 0, "a light sentence gives no rifle");

            // 2 kills: revealed for 20 s, banned for 5 s. / 2 次：透视 20 秒，禁杀 5 秒。
            court.judge(judge, medium);
            check(shop.getBalance() == 100, "a medium sentence costs 50: " + shop.getBalance());
            check(court.heard(judge).contains(JUDGE_KEY + "sentenced_ban"), "the Judge hears the ban: "
                    + court.heard(judge));
            check(court.heard(medium).contains(JUDGE_KEY + "defendant.sentenced_ban"), "the defendant is told of the "
                    + "ban: " + court.heard(medium));
            check(component.isRevealed(medium.getUuid()) && component.isSentenced(medium.getUuid())
                    && JudgeRuntime.blocksKill(court.world, medium.getUuid(), innocent.getUuid())
                    && !component.isCondemned(medium.getUuid()), "two kills reveal and ban");
            check(state.remainingRevealTicks(medium.getUuid(), now) == 400
                    && state.remainingBanTicks(medium.getUuid(), now) == 100, "reveal 400, ban 100: "
                    + state.remainingRevealTicks(medium.getUuid(), now) + ", "
                    + state.remainingBanTicks(medium.getUuid(), now));
            court.checkEveryoneHeard(ANVIL, "a medium sentence");
            // The ban ends after 100 ticks while the reveal lasts 400, on the world clock the component reads.
            // 禁杀在 100 刻后结束，而透视持续 400 刻，以组件读取的世界时钟为准。
            court.at(now + 99);
            check(component.isSentenced(medium.getUuid()), "still banned at 99 ticks");
            court.at(now + 100);
            check(!component.isSentenced(medium.getUuid())
                    && !JudgeRuntime.blocksKill(court.world, medium.getUuid(), innocent.getUuid())
                    && component.isRevealed(medium.getUuid()), "at 100 ticks the ban is over and the reveal goes on");
            court.at(now + 399);
            check(component.isRevealed(medium.getUuid()), "still revealed at 399 ticks");
            court.at(now + 400);
            check(!component.isRevealed(medium.getUuid()), "the reveal is over at 400 ticks");
            court.at(now);
            check(court.rifles(judge) == 0, "a medium sentence gives no rifle");

            // 4 kills: revealed and banned for 30 s. / 4 次：透视并禁杀 30 秒。
            court.judge(judge, heavy);
            check(shop.getBalance() == 50, "a heavy sentence costs 50: " + shop.getBalance());
            check(component.isRevealed(heavy.getUuid()) && component.isSentenced(heavy.getUuid())
                    && !component.isCondemned(heavy.getUuid()), "four kills reveal and ban");
            check(state.remainingRevealTicks(heavy.getUuid(), now) == 600
                    && state.remainingBanTicks(heavy.getUuid(), now) == 600, "reveal 600, ban 600: "
                    + state.remainingRevealTicks(heavy.getUuid(), now) + ", "
                    + state.remainingBanTicks(heavy.getUuid(), now));
            check(state.isBanned(heavy.getUuid(), now + 599) && !state.isBanned(heavy.getUuid(), now + 600)
                    && !state.isRevealed(heavy.getUuid(), now + 600), "the heavy sentence ends at 600 ticks");
            court.checkEveryoneHeard(ANVIL, "a heavy sentence");
            court.checkNobodyHeard(DEATH_TITLE, "a heavy sentence");
            check(court.rifles(judge) == 0, "a heavy sentence gives no rifle");

            // 8 kills: condemned. / 8 次：死囚。
            court.judge(judge, doomed);
            check(shop.getBalance() == 0, "a death sentence costs 50: " + shop.getBalance());
            check(court.heard(judge).contains(JUDGE_KEY + "condemned"), "the Judge hears the death sentence: "
                    + court.heard(judge));
            check(court.heard(doomed).contains(JUDGE_KEY + "defendant.condemned"), "the condemned is told: "
                    + court.heard(doomed));
            check(component.isCondemned(doomed.getUuid()) && JudgeRuntime.isCondemned(court.world, doomed.getUuid())
                    && component.isRevealed(doomed.getUuid()) && !component.isSentenced(doomed.getUuid())
                    && !JudgeRuntime.blocksKill(court.world, doomed.getUuid(), innocent.getUuid()),
                    "eight kills condemn: revealed, not banned");
            check(state.isRevealed(doomed.getUuid(), now + 1_000_000L), "the condemned stays revealed for the round");
            check(!component.isCondemned(heavy.getUuid()) && !component.isCondemned(innocent.getUuid()),
                    "nobody else is condemned");
            court.checkEveryoneHeard(ANVIL, "a death sentence");
            court.checkEveryoneHeard(DEATH_TITLE, "a death sentence");
            check(court.rifles(judge) == 1, "the Judge receives one rifle: " + court.rifles(judge));
            ItemStack rifle = court.rifle(judge);
            check(rifle.isOf(SparkDlcItems.m16a4()) && M16A4Item.isCondemnedOnly(rifle),
                    "the Judge's new rifle is a condemned-only M16A4: " + rifle);
            check(!M16A4Item.isCondemnedOnly(new ItemStack(SparkDlcItems.m16a4())), "a plain M16A4 is not marked");
        } finally {
            court.close();
        }
        context.complete();
    }

    // ---- Refusals / 拒绝 ----

    /**
     * A refused judgment is free: a defendant still revealed, or condemned, is "already sentenced" and the balance
     * stays; once a timed reveal runs out the defendant may be judged (and charged) again, a condemned one never; a
     * balance below 50 is "insufficient" and nothing is applied, while exactly 50 pays.
     * 被拒绝的审判免费：仍被透视或已是死囚的被告属于“已判刑”，余额不变；限时透视结束后可再次审判该被告（并扣费），死囚则永远不行；
     * 余额低于 50 时“余额不足”，什么也不执行，恰好 50 则可以支付。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aRefusedJudgmentIsFree(TestContext context) {
        Court court = new Court(context, "refusals");
        try {
            ServerPlayerEntity judge = court.join("judge", SparkDlcRoles.judge(), 1, 1);
            ServerPlayerEntity light = court.join("light", WatheRoles.CIVILIAN, 2, 1);
            ServerPlayerEntity doomed = court.join("doomed", WatheRoles.KILLER, 3, 1);
            ServerPlayerEntity medium = court.join("medium", WatheRoles.KILLER, 4, 1);
            ServerPlayerEntity innocent = court.join("innocent", WatheRoles.CIVILIAN, 5, 1);
            court.begin(false);
            court.kills(light, 1);
            court.kills(doomed, 8);
            court.kills(medium, 2);
            PlayerShopComponent shop = PlayerShopComponent.KEY.get(judge);
            JudgeWorldComponent component = court.component;
            JudgeRoundState state = component.state();
            long now = court.world.getTime();
            shop.setBalance(150);

            JudgeSelectionSessions sessions = component.sessions();
            UUID old = sessions.open(judge.getUuid(), state.match(), List.of(innocent.getUuid()), now - 5L)
                    .orElseThrow().nonce();
            UUID current = sessions.open(judge.getUuid(), state.match(), List.of(light.getUuid(), innocent.getUuid()), now)
                    .orElseThrow().nonce();
            JudgeRuntime.confirmSelection(judge, old, innocent.getUuid());
            check(shop.getBalance() == 150, "a stale click cannot charge or spend the replacement");
            JudgeRuntime.confirmSelection(judge, current, light.getUuid());
            check(shop.getBalance() == 100 && component.isRevealed(light.getUuid()), "the first judgment is charged");
            JudgeRuntime.confirmSelection(judge, current, innocent.getUuid());
            check(shop.getBalance() == 100, "a second choice on the same window cannot buy another judgment");
            court.judge(judge, light);
            check(shop.getBalance() == 100, "judging a revealed player again is free: " + shop.getBalance());
            check(court.heard(judge).contains(JUDGE_KEY + "already_sentenced"), "the Judge hears why: "
                    + court.heard(judge));
            court.checkNobodyHeard(ANVIL, "a refused judgment");
            check(state.remainingRevealTicks(light.getUuid(), now) == 200, "the refusal does not renew the reveal");

            court.judge(judge, doomed);
            check(shop.getBalance() == 50 && component.isCondemned(doomed.getUuid()), "the death sentence is charged");
            court.judge(judge, doomed);
            check(shop.getBalance() == 50, "judging a condemned player again is free: " + shop.getBalance());
            check(court.heard(judge).contains(JUDGE_KEY + "already_sentenced"), "the Judge hears why: "
                    + court.heard(judge));
            check(court.rifles(judge) == 1, "a refused judgment gives no second rifle: " + court.rifles(judge));

            // Once the light reveal has run out the defendant may be judged again; the condemned never.
            // 轻刑透视结束后可再次审判该被告；死囚则永远不行。
            court.at(now + JudgeRules.Sentence.LIGHT.revealTicks());
            check(!component.isRevealed(light.getUuid()) && component.isRevealed(doomed.getUuid()),
                    "the light reveal is over, the condemned is still seen");
            court.judge(judge, doomed);
            check(shop.getBalance() == 50 && court.heard(judge).contains(JUDGE_KEY + "already_sentenced"),
                    "the condemned stays under sentence: " + shop.getBalance());
            court.judge(judge, light);
            check(shop.getBalance() == 0 && component.isRevealed(light.getUuid()),
                    "an expired sentence can be judged again, and is charged: " + shop.getBalance());

            // Below the cost: refused, nothing applied. / 低于费用：拒绝，什么也不执行。
            shop.setBalance(JudgeRules.JUDGMENT_COST - 1);
            court.judge(judge, medium);
            check(shop.getBalance() == JudgeRules.JUDGMENT_COST - 1, "a refused judgment for money is free: "
                    + shop.getBalance());
            check(court.heard(judge).contains(JUDGE_KEY + "insufficient_money"), "the Judge hears why: "
                    + court.heard(judge));
            check(!component.isRevealed(medium.getUuid()) && !component.isSentenced(medium.getUuid()),
                    "an unpaid judgment applies nothing");
            court.checkNobodyHeard(ANVIL, "an unpaid judgment");
            court.judge(judge, innocent);
            check(shop.getBalance() == JudgeRules.JUDGMENT_COST - 1
                    && court.heard(judge).contains(JUDGE_KEY + "insufficient_money"),
                    "an unpaid acquittal is free too: " + shop.getBalance());

            shop.setBalance(JudgeRules.JUDGMENT_COST);
            court.judge(judge, innocent);
            check(shop.getBalance() == 0 && court.heard(judge).contains(JUDGE_KEY + "not_guilty"),
                    "exactly the cost pays for a judgment: " + shop.getBalance());
        } finally {
            court.close();
        }
        context.complete();
    }

    // ---- The kill ban / 禁杀 ----

    /**
     * The kill ban of a real judgment (two kills: 5 s) voids the banned player's attack in classic mode and on the
     * pool, and keeps doing so to its last tick; once it ends (the reveal still running) the same attack wounds on the
     * pool and kills in classic mode.
     * 真实审判的禁杀（2 次击杀：5 秒）在原模式与血量池上都使被禁者的攻击无效，直到最后一刻；结束后（透视仍在）同一次攻击在血量池上
     * 造成伤势，在原模式下击杀。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theKillBanVoidsTheBannedPlayersAttacksUntilItEnds(TestContext context) {
        Court court = new Court(context, "ban");
        try {
            ServerPlayerEntity judge = court.join("judge", SparkDlcRoles.judge(), 1, 1);
            ServerPlayerEntity attacker = court.join("attacker", WatheRoles.KILLER, 3, 1);
            ServerPlayerEntity victim = court.join("victim", WatheRoles.CIVILIAN, 5, 1);
            court.begin(false);
            court.kills(attacker, 2);
            PlayerShopComponent.KEY.get(judge).setBalance(JudgeRules.JUDGMENT_COST);
            long now = court.world.getTime();
            court.judge(judge, attacker);
            check(court.component.isSentenced(attacker.getUuid()) && !court.component.isSentenced(victim.getUuid()),
                    "the attacker, and only the attacker, is banned");
            BodyHealthComponent body = BodyHealthComponent.KEY.get(victim);
            int[] whole = body.snapshot();

            court.mode.setEnabled(false);
            AttackOutcome classic = strike(attacker, victim);
            check(classic == AttackOutcome.VOIDED && GameFunctions.isPlayerPlayingAndAlive(victim),
                    "classic: the banned attacker's kill is voided: " + classic);
            court.mode.setEnabled(true);
            AttackOutcome pool = strike(attacker, victim);
            check(pool == AttackOutcome.VOIDED && Arrays.equals(body.snapshot(), whole),
                    "pool: the banned attacker's hit is voided: " + pool + " " + Arrays.toString(body.snapshot()));

            court.at(now + JudgeRules.Sentence.MEDIUM.banTicks() - 1);
            pool = strike(attacker, victim);
            check(pool == AttackOutcome.VOIDED && Arrays.equals(body.snapshot(), whole),
                    "pool: the ban holds to its last tick: " + pool);

            court.at(now + JudgeRules.Sentence.MEDIUM.banTicks());
            check(!court.component.isSentenced(attacker.getUuid()) && court.component.isRevealed(attacker.getUuid()),
                    "the ban is over, the reveal goes on");
            pool = strike(attacker, victim);
            check(pool == AttackOutcome.WOUNDED && body.health(BodyPart.CHEST) < whole[BodyPart.CHEST.ordinal()]
                    && GameFunctions.isPlayerPlayingAndAlive(victim), "pool: after the ban the hit wounds: " + pool);
            court.mode.setEnabled(false);
            classic = strike(attacker, victim);
            check(classic == AttackOutcome.LETHAL && !GameFunctions.isPlayerPlayingAndAlive(victim),
                    "classic: after the ban the attack kills: " + classic);
        } finally {
            court.close();
        }
        context.complete();
    }

    // ---- The condemned-only rifle / 只打死囚的步枪 ----

    /**
     * Health mode. The rifle a death sentence gave the Judge, passed to a Civilian (an item is never bound to a role):
     * with only a non-condemned player in the line of fire its round touches nobody; with the condemned behind that
     * player the round goes through the front player and wounds the condemned; a plain M16A4 fired the same way hits
     * the front player.
     * 血量模式。死刑给法官的步枪交给一名平民（物品永不绑定职业）：射线上只有非死囚时，子弹谁也碰不到；死囚站在该玩家身后时，子弹穿过
     * 前面的玩家，打伤死囚；以同样方式开火的普通 M16A4 打中前面的玩家。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theCondemnedOnlyRifleWoundsOnlyTheCondemned(TestContext context) {
        Court court = new Court(context, "rifle_pool");
        try {
            Range range = court.range();
            court.begin(true);
            ItemStack rifle = court.condemnWithTheJudgesRifle(range);
            BodyHealthComponent front = BodyHealthComponent.KEY.get(range.front);
            BodyHealthComponent doomed = BodyHealthComponent.KEY.get(range.doomed);
            int[] whole = front.snapshot();
            // A vest on both keeps one round a wound, so the pool shows where it landed. / 两人都穿防弹衣，使一发只是伤势，
            // 血量池便能显示它落在哪里。
            range.front.equipStack(EquipmentSlot.CHEST, new ItemStack(SparkDlcItems.bodyguardVest()));
            range.doomed.equipStack(EquipmentSlot.CHEST, new ItemStack(SparkDlcItems.bodyguardVest()));

            // Only a non-condemned player in the line of fire. / 射线上只有非死囚。
            range.doomedAside();
            check(range.aim() == BodyPart.CHEST, "the shot passes the front player's chest");
            pull(range.shooter, rifle);
            check(Arrays.equals(front.snapshot(), whole) && Arrays.equals(doomed.snapshot(), whole),
                    "a condemned-only round touches no one who is not condemned: " + Arrays.toString(front.snapshot()));

            // The condemned behind the front player. / 死囚站在前面玩家身后。
            range.doomedInLine();
            int[] expected = expected(range.doomed, BodyPart.CHEST, M16A4Rules.ROUND_DAMAGE);
            check(!BodyDamageRules.isLethal(expected), "one round through the vest is a wound: "
                    + Arrays.toString(expected));
            pull(range.shooter, rifle);
            check(Arrays.equals(front.snapshot(), whole), "the round passes through the front player: "
                    + Arrays.toString(front.snapshot()));
            check(Arrays.equals(doomed.snapshot(), expected), "the round wounds the condemned's chest: expected "
                    + Arrays.toString(expected) + " but was " + Arrays.toString(doomed.snapshot()));
            check(GameFunctions.isPlayerPlayingAndAlive(range.doomed), "one round only wounds");

            // A plain M16A4 the same way: the front player is hit (no regression). / 普通 M16A4 同样开火：打中前面的玩家。
            ItemStack plain = new ItemStack(SparkDlcItems.m16a4());
            hold(range.shooter, plain);
            int[] doomedBefore = doomed.snapshot();
            int[] frontExpected = expected(range.front, BodyPart.CHEST, M16A4Rules.ROUND_DAMAGE);
            check(!BodyDamageRules.isLethal(frontExpected), "the plain round through the vest is a wound");
            pull(range.shooter, plain);
            check(Arrays.equals(front.snapshot(), frontExpected), "a plain M16A4 hits the front player: expected "
                    + Arrays.toString(frontExpected) + " but was " + Arrays.toString(front.snapshot()));
            check(Arrays.equals(doomed.snapshot(), doomedBefore), "the plain round stops at the front player");
        } finally {
            court.close();
        }
        context.complete();
    }

    /**
     * Classic mode, the same range: with only a non-condemned player in the line of fire the condemned-only round kills
     * nobody; with the condemned behind it kills the condemned and the front player lives; a plain M16A4 kills the
     * front player.
     * 原模式，同一靶场：射线上只有非死囚时，只打死囚的子弹谁也杀不了；死囚站在后面时它杀死死囚，前面的玩家存活；普通 M16A4 杀死前面
     * 的玩家。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theCondemnedOnlyRifleKillsOnlyTheCondemned(TestContext context) {
        Court court = new Court(context, "rifle_classic");
        try {
            Range range = court.range();
            court.begin(false);
            ItemStack rifle = court.condemnWithTheJudgesRifle(range);

            range.doomedAside();
            check(range.aim() == BodyPart.CHEST, "the shot passes the front player's chest");
            pull(range.shooter, rifle);
            check(GameFunctions.isPlayerPlayingAndAlive(range.front) && GameFunctions.isPlayerPlayingAndAlive(range.doomed),
                    "a condemned-only round kills no one who is not condemned");

            range.doomedInLine();
            pull(range.shooter, rifle);
            check(GameFunctions.isPlayerPlayingAndAlive(range.front), "the front player lives");
            check(!GameFunctions.isPlayerPlayingAndAlive(range.doomed), "the condemned is killed");

            ItemStack plain = new ItemStack(SparkDlcItems.m16a4());
            hold(range.shooter, plain);
            pull(range.shooter, plain);
            check(!GameFunctions.isPlayerPlayingAndAlive(range.front), "a plain M16A4 kills the front player");
        } finally {
            court.close();
        }
        context.complete();
    }

    // ---- The saved form / 存档形式 ----

    /**
     * The ledger survives its saved form: match, kills, timed reveals, kill bans and the condemned come back from the
     * tag (each player under the new keys, none under the old ones). A round saved before the rework, with one
     * {@code SentenceExpiry} per player, reads as a reveal and a ban of that length; a player saved with the new keys
     * ignores an old one beside them.
     * 账本经存档形式往返后保持不变：对局、击杀、限时透视、禁杀与死囚都从标签中恢复（每名玩家使用新键，没有旧键）。重做之前保存的回合
     * 每名玩家只有一个 {@code SentenceExpiry}，读出为同样时长的透视与禁杀；带新键保存的玩家忽略同时存在的旧键。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theLedgerSurvivesItsSavedForm(TestContext context) {
        Court court = new Court(context, "nbt");
        try {
            court.begin(false);
            JudgeWorldComponent component = court.component;
            JudgeRoundState state = component.state();
            UUID medium = uuid("nbt_medium");
            UUID doomed = uuid("nbt_doomed");
            UUID innocent = uuid("nbt_innocent");
            UUID match = uuid("nbt_match");
            long now = court.world.getTime();
            state.begin(match, List.of(medium, doomed, innocent, Court.FALLEN));
            for (int i = 0; i < 2; i++) {
                check(state.recordKill(medium, Court.FALLEN), "a kill is recorded");
            }
            for (int i = 0; i < 8; i++) {
                check(state.recordKill(doomed, Court.FALLEN), "a kill is recorded");
            }
            JudgeRoundState.Judgment mediumVerdict = state.judge(medium, now, JudgeRules.JUDGMENT_COST);
            JudgeRoundState.Judgment doomedVerdict = state.judge(doomed, now, JudgeRules.JUDGMENT_COST);
            JudgeRoundState.Judgment innocentVerdict = state.judge(innocent, now, JudgeRules.JUDGMENT_COST);
            check(mediumVerdict.verdict() == JudgeRoundState.Verdict.SENTENCED
                    && mediumVerdict.sentence() == JudgeRules.Sentence.MEDIUM
                    && doomedVerdict.verdict() == JudgeRoundState.Verdict.SENTENCED
                    && doomedVerdict.sentence() == JudgeRules.Sentence.DEATH
                    && innocentVerdict.verdict() == JudgeRoundState.Verdict.ACQUITTED
                    && innocentVerdict.cost() == JudgeRules.JUDGMENT_COST,
                    "the verdicts: " + mediumVerdict + ", " + doomedVerdict + ", " + innocentVerdict);

            Map<UUID, Integer> kills = state.kills();
            Map<UUID, Long> reveals = state.reveals();
            Map<UUID, Long> bans = state.bans();
            Set<UUID> condemned = state.condemned();
            Set<UUID> participants = state.participants();
            NbtCompound tag = new NbtCompound();
            // A key of the saved form before the rework, which a new save drops. / 重做之前的存档键，新的存档会去掉它。
            tag.putInt("OpeningParticipants", 4);
            component.writeToNbt(tag, court.world.getRegistryManager());
            check(!tag.contains("OpeningParticipants"), "the save drops the old opening count");
            NbtList saved = tag.getList("Players", NbtElement.COMPOUND_TYPE);
            check(saved.size() == 4, "one entry per participant: " + saved.size());
            for (NbtElement element : saved) {
                NbtCompound player = (NbtCompound) element;
                check(player.contains("RevealExpiry") && player.contains("BanExpiry") && player.contains("Condemned")
                        && !player.contains("SentenceExpiry"), "a player is saved under the new keys: " + player);
            }

            state.clear();
            check(!component.isRevealed(medium) && !component.isCondemned(doomed), "the cleared ledger is empty");
            component.readFromNbt(tag, court.world.getRegistryManager());
            check(match.equals(state.match()) && participants.equals(state.participants())
                    && kills.equals(state.kills()) && reveals.equals(state.reveals()) && bans.equals(state.bans())
                    && condemned.equals(state.condemned()), "the ledger comes back whole: " + tag);
            check(component.isRevealed(medium) && component.isSentenced(medium) && !component.isCondemned(medium)
                    && state.remainingRevealTicks(medium, now) == 400 && state.remainingBanTicks(medium, now) == 100,
                    "the medium sentence comes back");
            check(component.isCondemned(doomed) && component.isRevealed(doomed) && !component.isSentenced(doomed),
                    "the condemned comes back");
            check(!component.isRevealed(innocent) && !component.isSentenced(innocent)
                    && !component.isCondemned(innocent), "the acquitted comes back clean");

            // A round saved before the rework. / 重做之前保存的回合。
            UUID oldMatch = uuid("nbt_old_match");
            UUID sentenced = uuid("nbt_old_sentenced");
            UUID bystander = uuid("nbt_old_bystander");
            UUID mixed = uuid("nbt_mixed");
            NbtCompound legacy = new NbtCompound();
            legacy.putUuid("Match", oldMatch);
            legacy.putInt("OpeningParticipants", 3);
            NbtList players = new NbtList();
            players.add(entry(sentenced, 1, compound -> compound.putLong("SentenceExpiry", now + 600L)));
            players.add(entry(bystander, 0, compound -> compound.putLong("SentenceExpiry", 0L)));
            players.add(entry(mixed, 0, compound -> {
                compound.putLong("RevealExpiry", now + 200L);
                compound.putLong("SentenceExpiry", now + 600L);
            }));
            legacy.put("Players", players);
            component.readFromNbt(legacy, court.world.getRegistryManager());
            check(oldMatch.equals(state.match()) && state.kills(sentenced) == 1, "the old round is read");
            check(component.isRevealed(sentenced) && component.isSentenced(sentenced)
                    && !component.isCondemned(sentenced)
                    && state.remainingRevealTicks(sentenced, now) == 600
                    && state.remainingBanTicks(sentenced, now) == 600,
                    "an old sentence reads as a 600-tick reveal and ban: reveal "
                            + state.remainingRevealTicks(sentenced, now) + ", ban "
                            + state.remainingBanTicks(sentenced, now));
            check(!component.isRevealed(bystander) && !component.isSentenced(bystander),
                    "an old entry without a sentence reads clean");
            check(component.isRevealed(mixed) && !component.isSentenced(mixed)
                    && state.remainingRevealTicks(mixed, now) == 200,
                    "new keys win over an old one beside them");
            NbtCompound rewritten = new NbtCompound();
            component.writeToNbt(rewritten, court.world.getRegistryManager());
            check(!rewritten.contains("OpeningParticipants"), "the rewrite drops the old opening count");
            for (NbtElement element : rewritten.getList("Players", NbtElement.COMPOUND_TYPE)) {
                NbtCompound player = (NbtCompound) element;
                check(!player.contains("SentenceExpiry"), "the rewrite drops the old key: " + player);
                if (sentenced.equals(player.getUuid("Player"))) {
                    check(player.getLong("RevealExpiry") == now + 600L && player.getLong("BanExpiry") == now + 600L,
                            "the old sentence is rewritten as both parts: " + player);
                }
            }
        } finally {
            court.close();
        }
        context.complete();
    }

    // ---- Helpers / 辅助方法 ----

    private interface Writer {
        void write(NbtCompound compound);
    }

    private static NbtCompound entry(UUID player, int kills, Writer sentence) {
        NbtCompound compound = new NbtCompound();
        compound.putUuid("Player", player);
        compound.putInt("Kills", kills);
        sentence.write(compound);
        return compound;
    }

    private static UUID uuid(String name) {
        return UUID.nameUUIDFromBytes(("sparkdlc-gametest-judge-" + name).getBytes(StandardCharsets.UTF_8));
    }

    /**
     * One knife attack by {@code attacker} on {@code victim}'s chest through the attack core, with the attacker's
     * kill as its classic landing. / {@code attacker} 对 {@code victim} 胸部的一次小刀攻击，经由攻击核心，原模式落地为攻击者的击杀。
     */
    private static AttackOutcome strike(ServerPlayerEntity attacker, ServerPlayerEntity victim) {
        BodyHit hit = BodyHit.of(victim, victim.getServerWorld().getDamageSources().playerAttack(attacker), attacker,
                GameConstants.DeathReasons.KNIFE).on(EnumSet.of(BodyPart.CHEST), 7.0F).build();
        return Attacks.strike(hit, () -> GameFunctions.killPlayer(victim, true, attacker,
                GameConstants.DeathReasons.KNIFE));
    }

    /**
     * The pool after a hit of {@code amount} on {@code part} through what {@code victim} wears, by the pure rules.
     * 按纯规则，经 {@code victim} 所穿护甲对 {@code part} 造成 {@code amount} 之后的血量池。
     */
    private static int[] expected(ServerPlayerEntity victim, BodyPart part, float amount) {
        int[] health = BodyHealthComponent.KEY.get(victim).snapshot();
        float[] passThrough = BodyDamageService.armorPassThrough(victim, amount);
        if (passThrough == null) {
            BodyDamageRules.apply(health, EnumSet.of(part), BodyDamageRules.fromVanilla(amount));
        } else {
            BodyDamageRules.apply(health, EnumSet.of(part), BodyDamageRules.fromVanilla(amount), passThrough);
        }
        return health;
    }

    private static void hold(ServerPlayerEntity shooter, ItemStack stack) {
        if (shooter.isUsingItem()) {
            shooter.clearActiveItem();
        }
        shooter.getInventory().selectedSlot = 0;
        shooter.getInventory().setStack(0, stack);
    }

    /**
     * One trigger pull of the main-hand M16A4 through its use, as the server handles the use key: a fresh pull whose
     * first round leaves at once; checks that a round was fired (so a target it spares was spared by the round, not by
     * a refused trigger). / 经由使用键对主手 M16A4 扣一次扳机（与服务端处理使用键相同）：新的一次扣扳机，第一发立即出膛；检查确实
     * 打出了一发（因此被放过的目标是子弹放过的，而不是扳机被拒）。
     */
    private static void pull(ServerPlayerEntity shooter, ItemStack rifle) {
        if (shooter.isUsingItem()) {
            shooter.clearActiveItem();
        }
        M16A4Item.setAmmo(rifle, M16A4Rules.MAGAZINE_SIZE);
        M16A4Item.setBurst(rifle, 0);
        roundDueNow(shooter);
        rifle.getItem().use(shooter.getServerWorld(), shooter, Hand.MAIN_HAND);
        check(M16A4Item.getAmmo(rifle) == M16A4Rules.MAGAZINE_SIZE - 1, "the trigger pull fired a round");
    }

    private static void roundDueNow(ServerPlayerEntity shooter) {
        try {
            Method set = Class.forName("dev.caecorthus.sparkdlc.item.m16a4.M16A4Service")
                    .getDeclaredMethod("setNextRoundAt", ServerPlayerEntity.class, double.class);
            set.setAccessible(true);
            set.invoke(null, shooter, 0.0D);
        } catch (ReflectiveOperationException failure) {
            throw new GameTestException("cannot make the next M16A4 round due: " + failure);
        }
    }

    private static void check(boolean condition, String what) {
        if (!condition) {
            throw new GameTestException(what);
        }
    }

    // ---- Harness / 测试支架 ----

    /**
     * The rifle range of the two rifle tests, along +X at row z = 4: the shooter's eyes at x = 1.5, a front player at
     * x = 4.5 and the condemned at x = 6.5 (or aside, at z = 1.5), the targets facing the shooter.
     * 两个步枪测试的靶场，沿 +X、位于 z = 4 一行：射手的眼睛在 x = 1.5，前面的玩家在 x = 4.5，死囚在 x = 6.5（或站到一旁的 z = 1.5），
     * 目标面朝射手。
     */
    private static final class Range {
        final Court court;
        final ServerPlayerEntity judge;
        final ServerPlayerEntity shooter;
        final ServerPlayerEntity front;
        final ServerPlayerEntity doomed;
        final Vec3d frontFeet;
        final Vec3d doomedFeet;

        Range(Court court) {
            this.court = court;
            judge = court.join("judge", SparkDlcRoles.judge(), 1, 6);
            shooter = court.join("shooter", WatheRoles.CIVILIAN, 1, 4);
            front = court.join("front", WatheRoles.CIVILIAN, 4, 4);
            doomed = court.join("doomed", WatheRoles.KILLER, 6, 4);
            frontFeet = court.feet(4, 4);
            doomedFeet = court.feet(6, 4);
            face(front, frontFeet);
            doomedInLine();
        }

        void doomedInLine() {
            face(doomed, doomedFeet);
        }

        void doomedAside() {
            face(doomed, court.feet(6, 1));
        }

        /**
         * Puts the shooter's eyes level with the front player's chest, five blocks west of the condemned's place, looking
         * east; checks that no block stands in the way and returns the part the look meets on the front player.
         * 把射手的眼睛放在与前面玩家胸部同高、死囚位置以西五格处，朝东看；检查没有方块挡路，并返回该视线在前面玩家身上遇到的部位。
         */
        BodyPart aim() {
            Vec3d eyes = new Vec3d(doomedFeet.x - 5.0, frontFeet.y + CHEST_UP, frontFeet.z);
            shooter.setPosition(eyes.x, eyes.y - shooter.getStandingEyeHeight(), eyes.z);
            shooter.setYaw(SHOOTER_YAW);
            shooter.setHeadYaw(SHOOTER_YAW);
            shooter.setPitch(0.0F);
            check(shooter.getEyePos().distanceTo(eyes) < 1.0e-6, "the shooter's eyes are where the test put them");
            Vec3d end = eyes.add(shooter.getRotationVec(1.0F).multiply(7.0));
            BlockHitResult block = court.world.raycast(new RaycastContext(eyes, end,
                    RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, shooter));
            check(block.getType() == HitResult.Type.MISS || block.getPos().x > doomedFeet.x + 0.5,
                    "nothing blocks the shot: " + block.getBlockPos());
            return BodyHitboxRules.resolve(BodyHitboxes.currentPose(front), eyes, end).part();
        }

        private static void face(ServerPlayerEntity player, Vec3d feet) {
            player.setPosition(feet);
            player.setYaw(TARGET_YAW);
            player.setHeadYaw(TARGET_YAW);
            player.bodyYaw = TARGET_YAW;
            player.setPitch(0.0F);
        }
    }

    /**
     * A faked running round of the test's own players, with the Judge's ledger begun over them. Nothing global is
     * touched before {@link #begin}; {@link #close} puts back the round status, the health-mode switch, the world clock,
     * the psycho counter and the Judge ledger, and takes the players out of the round, the world and the online lookup.
     * 由测试自己的玩家组成的伪造进行中对局，法官账本以他们开局。在 {@link #begin} 之前不触碰任何全局状态；{@link #close} 恢复对局状态、
     * 血量模式开关、世界时钟、狂暴计数与法官账本，并把玩家移出对局、世界与在线索引。
     */
    private static final class Court implements AutoCloseable {
        /** A participant every recorded kill names as its victim. / 每次记录的击杀都以其为受害者的参与者。 */
        static final UUID FALLEN = uuid("fallen");

        final TestContext context;
        final String name;
        final ServerWorld world;
        final GameWorldComponent game;
        final HealthModeComponent mode;
        final JudgeWorldComponent component;
        final List<ServerPlayerEntity> players = new ArrayList<>();
        private final Map<UUID, Ear> ears = new HashMap<>();
        private final Map<UUID, ServerPlayerEntity> online;
        private final ServerWorldProperties clock;
        private final NbtCompound ledgerBefore = new NbtCompound();
        private final GameWorldComponent.GameStatus statusBefore;
        private final boolean modeBefore;
        private final long timeBefore;
        private final int psychosBefore;

        @SuppressWarnings("unchecked")
        Court(TestContext context, String name) {
            this.context = context;
            this.name = name;
            world = context.getWorld();
            game = GameWorldComponent.KEY.get(world);
            mode = HealthModeComponent.KEY.get(world.getServer().getScoreboard());
            component = JudgeWorldComponent.KEY.get(world);
            clock = (ServerWorldProperties) world.getLevelProperties();
            statusBefore = game.getGameStatus();
            modeBefore = mode.isEnabled();
            timeBefore = world.getTime();
            psychosBefore = game.getPsychosActive();
            try {
                // Connectionless players join the online lookup the Judge finds a defendant in, without a login.
                // 无连接的测试玩家登记到法官查找被告所用的在线索引，不走登录。
                Field field = PlayerManager.class.getDeclaredField("playerMap");
                field.setAccessible(true);
                online = (Map<UUID, ServerPlayerEntity>) field.get(world.getServer().getPlayerManager());
            } catch (ReflectiveOperationException failure) {
                throw new GameTestException("PlayerManager#playerMap is not reachable: " + failure);
            }
            // See BodyDamageGameTest.Round: a test may start inside the fade of Wathe's own stop at server start.
            // 见 BodyDamageGameTest.Round：测试可能在服务器启动时 Wathe 自身停止流程的淡出期间开始。
            if (statusBefore == GameWorldComponent.GameStatus.STOPPING && game.getRoles().isEmpty()) {
                game.setGameStatus(GameWorldComponent.GameStatus.INACTIVE);
            }
            check(!game.isRunning(), "no round runs when a test starts: " + statusBefore);
            component.writeToNbt(ledgerBefore, world.getRegistryManager());
        }

        /** A new player of {@code role}, in the world and online, standing at the block (x, 2, z). / 一名 {@code role} 的新玩家，位于世界中且在线，站在方块 (x, 2, z) 上。 */
        ServerPlayerEntity join(String who, Role role, int x, int z) {
            String profileName = (name + "_" + who).length() > 16 ? who : name + "_" + who;
            ServerPlayerEntity player = new ServerPlayerEntity(world.getServer(), world,
                    new GameProfile(uuid(name + "_" + who), profileName), SyncedClientOptions.createDefault());
            Ear ear = new Ear(player);
            ears.put(player.getUuid(), ear);
            check(player.networkHandler == ear && !player.isSpectator() && !player.isCreative(),
                    "a new server player is connected and in survival");
            player.setPosition(feet(x, z));
            check(world.spawnEntity(player) && world.getPlayers().contains(player), "the player is in the world");
            players.add(player);
            online.put(player.getUuid(), player);
            game.addRole(player, role);
            return player;
        }

        /** The middle of the floor of block (x, 2, z) of the structure. / 结构中方块 (x, 2, z) 底面的中点。 */
        Vec3d feet(int x, int z) {
            return Vec3d.ofBottomCenter(context.getAbsolutePos(new BlockPos(x, 2, z)));
        }

        Range range() {
            return new Range(this);
        }

        /** Starts the faked round and the Judge's ledger over the court's players. / 开始伪造的对局，并以法庭的玩家开启法官账本。 */
        void begin(boolean healthMode) {
            mode.setEnabled(healthMode);
            game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
            List<UUID> roster = new ArrayList<>();
            for (ServerPlayerEntity player : players) {
                roster.add(player.getUuid());
                check(GameFunctions.isPlayerPlayingAndAlive(player), "the faked round counts " + player.getName()
                        .getString() + " as alive");
            }
            roster.add(FALLEN);
            component.state().begin(uuid(name + "_match"), roster);
            check(component.state().active(), "the Judge's ledger is open");
        }

        /** Records {@code count} kills of {@code killer}, all of {@link #FALLEN}. / 为 {@code killer} 记录 {@code count} 次击杀，受害者都是 {@link #FALLEN}。 */
        void kills(ServerPlayerEntity killer, int count) {
            JudgeRoundState state = component.state();
            state.admit(FALLEN);
            for (int i = 0; i < count; i++) {
                check(state.recordKill(killer.getUuid(), FALLEN), "a kill is recorded");
            }
            check(state.kills(killer.getUuid()) == count, "the defendant has " + count + " kills");
        }

        /**
         * One judgment of {@code target} by {@code judge}, as the client confirms a selection: a fresh selection session
         * over every other court player, then its confirmation. Clears what everyone heard before.
         * {@code judge} 对 {@code target} 的一次审判，与客户端确认选择相同：先开启一次包含法庭其他所有玩家的全新选择会话，再确认它。
         * 在此之前清空每个人听到的内容。
         */
        void judge(ServerPlayerEntity judge, ServerPlayerEntity target) {
            ears.values().forEach(ear -> ear.heard.clear());
            JudgeSelectionSessions sessions = component.sessions();
            // A session reopened within its interval is refused; the test's judgments come in one tick.
            // 在间隔内重新打开的会话会被拒绝；测试的各次审判都在同一刻内进行。
            sessions.invalidate(judge.getUuid());
            List<UUID> targets = players.stream().filter(player -> player != judge).map(Entity::getUuid).toList();
            JudgeSelectionSessions.Session session = sessions.open(judge.getUuid(), component.state().match(),
                    targets, world.getTime()).orElseThrow(() -> new GameTestException("no selection session opens"));
            JudgeRuntime.confirmSelection(judge, session.nonce(), target.getUuid());
        }

        /**
         * The Judge condemns the range's condemned through a real judgment, and the death sentence's rifle moves from
         * the Judge's inventory to the Civilian shooter's main hand. / 法官通过真实审判把靶场中的死囚判处死刑，死刑步枪从法官的
         * 物品栏移到平民射手的主手。
         */
        ItemStack condemnWithTheJudgesRifle(Range range) {
            kills(range.doomed, 8);
            PlayerShopComponent.KEY.get(range.judge).setBalance(JudgeRules.JUDGMENT_COST);
            judge(range.judge, range.doomed);
            check(component.isCondemned(range.doomed.getUuid()) && !component.isCondemned(range.front.getUuid())
                    && !component.isCondemned(range.shooter.getUuid()), "only the range's condemned is condemned");
            ItemStack rifle = rifle(range.judge);
            check(M16A4Item.isCondemnedOnly(rifle), "the Judge received the condemned-only rifle");
            range.judge.getInventory().removeOne(rifle);
            check(rifles(range.judge) == 0, "the rifle left the Judge");
            check(!JudgeRules.isJudge(game.getRole(range.shooter)), "the shooter is no Judge: " + game.getRole(range.shooter));
            hold(range.shooter, rifle);
            return rifle;
        }

        /** How many M16A4s {@code player} carries. / {@code player} 携带的 M16A4 数量。 */
        int rifles(ServerPlayerEntity player) {
            int count = 0;
            for (int slot = 0; slot < player.getInventory().size(); slot++) {
                if (player.getInventory().getStack(slot).isOf(SparkDlcItems.m16a4())) {
                    count++;
                }
            }
            return count;
        }

        ItemStack rifle(ServerPlayerEntity player) {
            for (int slot = 0; slot < player.getInventory().size(); slot++) {
                ItemStack stack = player.getInventory().getStack(slot);
                if (stack.isOf(SparkDlcItems.m16a4())) {
                    return stack;
                }
            }
            throw new GameTestException(player.getName().getString() + " carries no M16A4");
        }

        List<String> heard(ServerPlayerEntity player) {
            return ears.get(player.getUuid()).heard;
        }

        void checkEveryoneHeard(String what, String after) {
            for (ServerPlayerEntity player : players) {
                check(heard(player).contains(what), player.getName().getString() + " hears " + what + " after "
                        + after + ": " + heard(player));
            }
        }

        void checkNobodyHeard(String what, String after) {
            for (ServerPlayerEntity player : players) {
                check(!heard(player).contains(what), player.getName().getString() + " hears no " + what + " after "
                        + after + ": " + heard(player));
            }
        }

        /** Sets the world clock the Judge reads to {@code time}; {@link #close} puts it back. / 把法官读取的世界时钟设为 {@code time}；{@link #close} 会还原。 */
        void at(long time) {
            clock.setTime(time);
            check(world.getTime() == time, "the world clock reads " + time);
        }

        @Override
        public void close() {
            clock.setTime(timeBefore);
            for (ServerPlayerEntity player : players) {
                if (player.isUsingItem()) {
                    player.clearActiveItem();
                }
                BodyConditionService.reset(player);
                BodyHealthComponent.KEY.get(player).restoreAll();
            }
            if (game.getGameStatus() != statusBefore) {
                game.setGameStatus(statusBefore);
            }
            for (ServerPlayerEntity player : players) {
                UUID uuid = player.getUuid();
                game.getRoles().remove(uuid);
                game.getGameProfiles().remove(uuid);
                ((GameWorldComponentAccessor) game).sparkdlc$getDeadPlayers().remove(uuid);
                online.remove(uuid, player);
            }
            Box area = new Box(context.getAbsolutePos(BlockPos.ORIGIN)).expand(16.0);
            world.getEntitiesByClass(Entity.class, area,
                    entity -> entity instanceof PlayerBodyEntity || entity instanceof ItemEntity).forEach(Entity::discard);
            for (ServerPlayerEntity player : players) {
                if (!player.isRemoved()) {
                    player.remove(Entity.RemovalReason.DISCARDED);
                }
            }
            if (game.getPsychosActive() != psychosBefore) {
                game.setPsychosActive(psychosBefore);
            }
            mode.setEnabled(modeBefore);
            component.readFromNbt(ledgerBefore, world.getRegistryManager());
            component.sync();
        }
    }

    /**
     * A handler that sends nothing and keeps what its player is told: the translation key of each chat or action-bar
     * line, each title's key ({@code title:} first) and the anvil crash. Its superclass makes it the player's handler.
     * 不发送任何数据、只记下其玩家收到的内容的处理器：每条聊天或动作栏文本的翻译键、每个标题的键（前缀 {@code title:}）以及铁砧巨响。
     * 其父类会把它设为该玩家的处理器。
     */
    private static final class Ear extends ServerPlayNetworkHandler {
        final List<String> heard = new ArrayList<>();

        Ear(ServerPlayerEntity player) {
            super(player.getServer(), new ClientConnection(NetworkSide.CLIENTBOUND), player,
                    ConnectedClientData.createDefault(player.getGameProfile(), false));
        }

        @Override
        public void send(Packet<?> packet, @Nullable PacketCallbacks callbacks) {
            // A packet sent from inside the superclass constructor comes before the list exists.
            // 父类构造器内部发送的数据包早于列表的创建。
            if (heard == null) {
                return;
            }
            if (packet instanceof GameMessageS2CPacket message
                    && message.content().getContent() instanceof TranslatableTextContent text) {
                heard.add(text.getKey());
            } else if (packet instanceof TitleS2CPacket title
                    && title.text().getContent() instanceof TranslatableTextContent text) {
                heard.add(TITLE_PREFIX + text.getKey());
            } else if (packet instanceof PlaySoundS2CPacket sound
                    && sound.getSound().value() == SoundEvents.BLOCK_ANVIL_LAND) {
                heard.add(ANVIL);
            }
        }
    }
}
