package dev.caecorthus.sparkdlc.gametest;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.SparkDlcDeathReasons;
import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.caecorthus.sparkdlc.health.BodyDamageService;
import dev.caecorthus.sparkdlc.health.BodyHealthComponent;
import dev.caecorthus.sparkdlc.attack.api.AttackOutcome;
import dev.caecorthus.sparkdlc.attack.api.DeathCause;
import dev.caecorthus.sparkdlc.health.BodyPart;
import dev.caecorthus.sparkdlc.health.HealthModeComponent;
import dev.caecorthus.sparkdlc.health.condition.BodyConditionComponent;
import dev.caecorthus.sparkdlc.health.condition.BodyConditionRules;
import dev.caecorthus.sparkdlc.health.condition.BodyConditionService;
import dev.caecorthus.sparkdlc.health.condition.BodyConditions;
import dev.caecorthus.sparkdlc.item.blade.BladeStanceComponent;
import dev.caecorthus.sparkdlc.item.knife.WatheKnife;
import dev.caecorthus.sparkdlc.mixin.wathe.GameWorldComponentAccessor;
import dev.caecorthus.sparkdlc.role.civilian.knight.KnightRules;
import dev.caecorthus.sparkdlc.role.civilian.veteran.VeteranKnifeComponent;
import dev.caecorthus.sparkdlc.role.civilian.veteran.VeteranKnifeService;
import dev.caecorthus.sparkdlc.role.civilian.veteran.VeteranRules;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.api.event.KillPlayer;
import dev.doctor4t.wathe.cca.GameTimeComponent;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerMoodComponent;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import dev.doctor4t.wathe.entity.PlayerBodyEntity;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.index.WatheItems;
import dev.doctor4t.wathe.util.GunShootPayload;
import dev.doctor4t.wathe.util.KnifeStabPayload;
import dev.doctor4t.wathe.util.Scheduler;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.fabricmc.fabric.api.networking.v1.PacketSender;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.ClientConnection;
import net.minecraft.network.NetworkSide;
import net.minecraft.network.PacketCallbacks;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.common.SyncedClientOptions;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.PlayerManager;
import net.minecraft.server.network.ConnectedClientData;
import net.minecraft.server.network.ServerPlayNetworkHandler;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * A bleed-out credited to an attacker costs that attacker what the kill would have cost (owner 2026-12-02): the hit
 * that started the bleeding hands over the kill consequences its weapon declared ({@code BodyConditions.oweOnBleedOut})
 * and the bleed tick that really kills pays them, once, while the death stays {@code sparkdlc:bleed_out}. Each test
 * fakes a running round around fresh server players, lands the real hit through the weapon's own receiver (Wathe's gun
 * and knife packets), rolls the wounds of the tick with the service's own roller (the hits are heavy enough that the
 * roll is positive whatever the random number), and then ticks the victim's conditions until the bleeding kills.
 * Wathe's revolver: an innocent who wounded an innocent is punished at the bleed-out exactly as for an instant kill
 * (the backfire, else the queued gun drop and {@code wathe:shot_innocent}); a good shooter whose victim was a killer
 * pays nothing. The knife: the kill cooldown is paid on the knife item, in hand or not; a Veteran's count is spent, the
 * Veteran's knife reward is paid and its 小脑 rule applies. Nothing is paid when the bleeding stopped (treatment, time),
 * when somebody else killed the victim first, or when another hit took the bleeding over. A saved bleeding keeps its
 * credit and its cause and owes nothing; a save older than the cause loads and bleeds out as before.
 *
 * 记在攻击者名下的流血致死，让该攻击者付出这次击杀本应付出的代价（所有者 2026-12-02）：引发出血的那一击所属的武器交出它的击杀
 * 后果（{@code BodyConditions.oweOnBleedOut}），真正致死的那次出血跳伤支付它们，仅一次，而死因仍是 {@code sparkdlc:bleed_out}。
 * 每个测试围绕新建的服务端玩家伪造一局进行中的对局，通过武器自己的接收器（Wathe 的枪械与小刀数据包）落下真实的一击，用服务自己
 * 的掷骰器对本刻的伤口掷骰（这些受击足够重，无论随机数如何出血骰都为正），然后推进受害者的伤病状态直到流血致死。Wathe 的左轮：
 * 打伤好人的好人在流血致死时受到与当场击杀完全相同的惩罚（走火，否则排入缴枪与 {@code wathe:shot_innocent}）；受害者是杀手的
 * 好人射手什么都不付。小刀：击杀冷却记在小刀这件物品上，无论是否在手中；老兵的次数被扣除、老兵的刀杀奖励照付、小脑规则照常适用。
 * 出血已止住（治疗、时间）、别人先杀死了受害者，或另一击接手了出血时，什么都不支付。保存的出血保留归属与起因但不欠任何后果；
 * 早于“起因”的存档可以读入，并像以往一样流血致死。
 */
public final class BleedOutConsequenceGameTest implements FabricGameTest {
    /** One pixel of the player model at scale 1. / 1 倍缩放下玩家模型的一个像素。 */
    private static final double PX = 1.875 / 32.0;
    private static final double STRIKE_DISTANCE = 2.0;
    private static final float VICTIM_YAW = 90.0F;
    private static final float STRIKER_YAW = -90.0F;
    private static final double CHEST_UP = 20 * PX;
    /** A whole chest. / 完好的胸部。 */
    private static final int CHEST = 85;

    private static final Map<UUID, Death> DEATHS = new HashMap<>();
    private static boolean listening;

    /**
     * One committed death: its killer, its reason, and the wound's reason as a kill listener reads it during the kill
     * ({@code DeathCause.of(victim, reason).weapon()}). / 一次落定的死亡：击杀者、死因，以及击杀监听器在击杀期间读到的伤口死因。
     */
    private record Death(@Nullable UUID killer, Identifier reason, Identifier woundReason) {
    }

    /**
     * An innocent's revolver shot wounds an innocent behind a leather chestplate: nothing happens at the shot. The
     * victim bleeds out, credited to the shooter: with a certain backfire the shooter dies of
     * {@code wathe:gun_backfire} and nothing is queued, as for an instant kill.
     * 好人的左轮隔着皮革胸甲打伤好人：开枪时什么都不发生。受害者流血而死并记在射手名下：走火必然发生时，射手死于
     * {@code wathe:gun_backfire}，且不排入任何任务，与当场击杀相同。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void anInnocentWhoseVictimBleedsOutBackfiresAsForAKill(TestContext context) {
        Round round = new Round(context, "backfire", WatheItems.REVOLVER);
        try {
            round.begin(WatheRoles.CIVILIAN, WatheRoles.CIVILIAN);
            round.game.setShootInnocentPunishment(GameWorldComponent.ShootInnocentPunishment.KILL_SHOOTER);
            round.game.setBackfireChance(1.0F);
            round.woundWithTheRevolver();

            List<Scheduler.ScheduledTask> queued = round.queuing(() -> round.bleedOut(BodyPart.CHEST));
            round.checkBledOut(round.attacker, GameConstants.DeathReasons.GUN);
            check(round.game.isPlayerDead(round.attacker.getUuid()), "the bleed-out backfires on the innocent shooter");
            round.checkBody(round.attacker, GameConstants.DeathReasons.GUN_BACKFIRE);
            check(queued.isEmpty(), "a backfire queues nothing else: " + queued.size());
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * The same wound with no backfire: the bleed-out queues Wathe's own gun-drop task, the one an instant kill
     * queues, and four ticks later it takes the revolver and kills the innocent shooter with
     * {@code wathe:shot_innocent}.
     * 同样的伤口但不走火：流血致死排入 Wathe 自己的缴枪任务（即当场击杀所排入的那一个），四刻之后它收走左轮并以
     * {@code wathe:shot_innocent} 击杀好人射手。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void anInnocentWhoseVictimBleedsOutLosesTheGunAndDies(TestContext context) {
        Round round = new Round(context, "gun_drop", WatheItems.REVOLVER);
        try {
            round.begin(WatheRoles.CIVILIAN, WatheRoles.CIVILIAN);
            round.game.setShootInnocentPunishment(GameWorldComponent.ShootInnocentPunishment.KILL_SHOOTER);
            round.game.setBackfireChance(0.0F);
            round.woundWithTheRevolver();

            List<Scheduler.ScheduledTask> queued = round.queuing(() -> round.bleedOut(BodyPart.CHEST));
            round.checkBledOut(round.attacker, GameConstants.DeathReasons.GUN);
            check(GameFunctions.isPlayerPlayingAndAlive(round.attacker) && round.holds(WatheItems.REVOLVER),
                    "no backfire at chance 0: the punishment waits its four ticks");
            check(queued.size() == 1, "the bleed-out queues Wathe's gun drop: " + queued.size());
            round.run(queued.get(0));
            check(!round.attacker.getInventory().contains(new ItemStack(WatheItems.REVOLVER)),
                    "the gun drop takes the revolver");
            check(round.game.isPlayerDead(round.attacker.getUuid()), "and kills the innocent shooter");
            round.checkBody(round.attacker, GameConstants.DeathReasons.SHOT_INNOCENT);
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * A good shooter whose victim was a killer owes nothing, and the killer's bleed-out costs nothing.
     * 受害者是杀手的好人射手不欠任何后果，杀手流血而死也不让他付出任何代价。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aGoodShooterWhoseKillerVictimBleedsOutPaysNothing(TestContext context) {
        Round round = new Round(context, "killer_victim", WatheItems.REVOLVER);
        try {
            round.begin(WatheRoles.CIVILIAN, WatheRoles.KILLER);
            round.game.setShootInnocentPunishment(GameWorldComponent.ShootInnocentPunishment.KILL_SHOOTER);
            round.game.setBackfireChance(1.0F);
            round.victim.equipStack(EquipmentSlot.CHEST, new ItemStack(Items.LEATHER_CHESTPLATE));
            round.shoot();
            round.roll();
            check(round.condition.isBleeding(BodyPart.CHEST)
                            && round.attacker.getUuid().equals(round.condition.credit(BodyPart.CHEST)),
                    "the killer bleeds, credited to the shooter");
            check(!round.condition.owesOnBleedOut(BodyPart.CHEST), "a shot at a killer owes nothing");

            List<Scheduler.ScheduledTask> queued = round.queuing(() -> round.bleedOut(BodyPart.CHEST));
            round.checkBledOut(round.attacker, GameConstants.DeathReasons.GUN);
            check(GameFunctions.isPlayerPlayingAndAlive(round.attacker) && round.holds(WatheItems.REVOLVER)
                    && queued.isEmpty(), "the killer's bleed-out costs the good shooter nothing: " + queued.size());
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * The Knight's wrong derringer shot (2026-12-03, mode parity: its sanity cost is declared on the shot's attack): a
     * derringer shot at a good player behind leather wounds and costs the Knight no sanity then; when the victim bleeds
     * out of it, credited to the Knight, the whole sanity bar is paid, as for an instant kill.
     * 骑士的德林加误射（2026-12-03，模式互通：其理智代价声明在这一枪的攻击上）：德林加隔着皮革射向好人，造成伤势，当时骑士不损失
     * 理智；受害者因它流血而死、记在骑士名下时，支付整条理智，与当场击杀相同。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theKnightsWrongDerringerShotCostsSanityAtTheBleedOut(TestContext context) {
        Round round = new Round(context, "knight", WatheItems.DERRINGER);
        try {
            round.begin(SparkDlcRoles.knight(), WatheRoles.CIVILIAN);
            PlayerMoodComponent mood = PlayerMoodComponent.KEY.get(round.attacker);
            mood.setMood(1.0F);
            round.victim.equipStack(EquipmentSlot.CHEST, new ItemStack(Items.LEATHER_CHESTPLATE));
            round.shoot();
            int lost = CHEST - round.body.health(BodyPart.CHEST);
            check(lost >= (int) BodyConditionRules.BLEED_POINTS_PER_TIER && round.body.health(BodyPart.CHEST) > 0
                            && GameFunctions.isPlayerPlayingAndAlive(round.victim),
                    "the derringer wounds the chest heavily behind leather: lost " + lost);
            check(Math.abs(mood.getMood() - 1.0F) < 1.0e-4F, "a wound costs the Knight no sanity: " + mood.getMood());
            round.roll();
            check(round.condition.isBleeding(BodyPart.CHEST)
                            && round.attacker.getUuid().equals(round.condition.credit(BodyPart.CHEST))
                            && round.condition.owesOnBleedOut(BodyPart.CHEST),
                    "the chest bleeds, credited to the Knight, owing the shot's sanity cost");

            round.bleedOut(BodyPart.CHEST);
            round.checkBledOut(round.attacker, GameConstants.DeathReasons.GUN);
            check(Math.abs(mood.getMood() - (1.0F - KnightRules.WRONG_KILL_MOOD_COST)) < 1.0e-4F,
                    "the bleed-out costs the Knight the sanity of a good kill: " + mood.getMood());
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * A knife stab the victim survives pays no cooldown; when the victim bleeds out of it the knife's kill cooldown
     * is paid, on the knife item, although the knife is no longer in hand.
     * 受害者承受住的一刺不付冷却；受害者因它流血而死时，小刀的击杀冷却记在小刀这件物品上，尽管刀已不在手中。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aKnifeWoundThatBleedsOutPaysTheKnifeCooldown(TestContext context) {
        Round round = new Round(context, "knife", WatheItems.KNIFE);
        try {
            round.begin(WatheRoles.KILLER, WatheRoles.CIVILIAN);
            round.woundWithTheKnife();
            check(!round.cooling(WatheItems.KNIFE), "a stab the victim survived pays no cooldown");

            // The knife leaves the hand before the death. / 刀在死亡之前离开手中。
            round.attacker.getInventory().setStack(5, round.attacker.getInventory().removeStack(0));
            check(round.attacker.getMainHandStack().isEmpty(), "the hand is empty");
            round.bleedOut(BodyPart.CHEST);
            round.checkBledOut(round.attacker, GameConstants.DeathReasons.KNIFE);
            check(round.cooling(WatheItems.KNIFE), "the bleed-out pays the knife's kill cooldown");
            check(GameFunctions.isPlayerPlayingAndAlive(round.attacker), "a killer's kill costs nothing else");
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * The Veteran's uses count kills: a stab a killer survives spends none, that killer's bleed-out spends one and
     * pays the Veteran's knife reward, and costs nothing else.
     * 老兵的次数按击杀计：杀手承受住的一刺不扣次数，该杀手流血而死时扣除一次并支付老兵的刀杀奖励，除此之外不付出任何代价。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theVeteransCountIsSpentByABleedOut(TestContext context) {
        Round round = new Round(context, "veteran", WatheItems.KNIFE);
        try {
            round.begin(WatheRoles.VETERAN, WatheRoles.KILLER);
            VeteranKnifeService.assignForRole(round.attacker, WatheRoles.VETERAN);
            VeteranKnifeComponent uses = VeteranKnifeComponent.KEY.get(round.attacker);
            PlayerShopComponent purse = PlayerShopComponent.KEY.get(round.attacker);
            int before = purse.getBalance();
            round.woundWithTheKnife();
            check(uses.getStabUsesLeft() == 2 && purse.getBalance() == before, "a stab the killer survived spends no use");

            round.bleedOut(BodyPart.CHEST);
            round.checkBledOut(round.attacker, GameConstants.DeathReasons.KNIFE);
            check(uses.getStabUsesLeft() == 1, "the bleed-out spent one use: " + uses.getStabUsesLeft());
            int paid = purse.getBalance() - before;
            check(paid >= VeteranRules.NON_INNOCENT_KILL_REWARD && paid < 2 * VeteranRules.NON_INNOCENT_KILL_REWARD,
                    "the bleed-out pays the knife reward once: " + paid);
            check(GameFunctions.isPlayerPlayingAndAlive(round.attacker) && !round.cooling(WatheItems.KNIFE),
                    "killing a killer costs the Veteran nothing else");
        } finally {
            VeteranKnifeService.reset(round.attacker);
            round.restore();
        }
        context.complete();
    }

    /**
     * A good player who bleeds out of the Veteran's stab costs the Veteran what the kill costs: the Veteran dies of
     * {@code wathe:shot_innocent}.
     * 因老兵的一刺流血而死的好人，让老兵付出击杀的代价：老兵死于 {@code wathe:shot_innocent}。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theVeteranWhoseGoodVictimBleedsOutDies(TestContext context) {
        Round round = new Round(context, "veteran_innocent", WatheItems.KNIFE);
        try {
            round.begin(WatheRoles.VETERAN, WatheRoles.CIVILIAN);
            VeteranKnifeService.assignForRole(round.attacker, WatheRoles.VETERAN);
            round.woundWithTheKnife();
            check(GameFunctions.isPlayerPlayingAndAlive(round.attacker), "a stab the civilian survived punishes nobody");

            round.bleedOut(BodyPart.CHEST);
            round.checkBledOut(round.attacker, GameConstants.DeathReasons.KNIFE);
            check(round.game.isPlayerDead(round.attacker.getUuid()), "the Veteran whose good victim bled out dies too");
            round.checkBody(round.attacker, GameConstants.DeathReasons.SHOT_INNOCENT);
            check(VeteranKnifeComponent.KEY.get(round.attacker).getStabUsesLeft() == 1, "and the use is spent");
        } finally {
            VeteranKnifeService.reset(round.attacker);
            round.restore();
        }
        context.complete();
    }

    /**
     * A bleeding that is treated, or that stops by itself, owes nothing any more: a later death of the victim pays no
     * cooldown.
     * 经过治疗或自行止住的出血不再欠任何后果：受害者之后的死亡不付冷却。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aBleedingThatStoppedOwesNothing(TestContext context) {
        Round round = new Round(context, "stopped", WatheItems.KNIFE);
        try {
            round.begin(WatheRoles.KILLER, WatheRoles.CIVILIAN);
            round.woundWithTheKnife();
            check(BodyConditions.stopAllBleeding(round.victim), "the bleeding is treated");
            check(!round.condition.owesOnBleedOut(BodyPart.CHEST) && round.condition.credit(BodyPart.CHEST) == null
                    && round.condition.cause(BodyPart.CHEST) == null, "a treated part owes nothing");

            // Moderate bleeding stops by itself after 60 s; the pool is kept whole so that it does not kill first.
            // 中等出血 60 秒后自行止住；保持血量池完好，使其不会先致死。
            round.body.restoreAll();
            round.stance.serverTick();
            round.woundWithTheKnife();
            int stop = BodyConditionRules.bleedSelfStopTicks(round.condition.bleedingTier(BodyPart.CHEST));
            check(stop > 0, "the stab's bleeding stops by itself: tier " + round.condition.bleedingTier(BodyPart.CHEST));
            for (int tick = 0; tick < stop; tick++) {
                round.body.restoreAll();
                BodyConditionService.tick(round.victim);
            }
            check(GameFunctions.isPlayerPlayingAndAlive(round.victim) && !round.condition.isBleeding(BodyPart.CHEST)
                    && !round.condition.owesOnBleedOut(BodyPart.CHEST), "the bleeding stopped by itself and owes nothing");

            GameFunctions.killPlayer(round.victim, true, null, GameConstants.DeathReasons.GENERIC);
            check(round.game.isPlayerDead(round.victim.getUuid()) && !round.cooling(WatheItems.KNIFE),
                    "a later death pays no cooldown");
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * A victim a third player kills directly while it bleeds: the bleeding's debt is not paid, then or later.
     * 流血期间被第三名玩家直接击杀的受害者：出血欠下的后果当时与之后都不会支付。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aDirectKillByAnotherLeavesTheDebtUnpaid(TestContext context) {
        Round round = new Round(context, "third", WatheItems.KNIFE);
        try {
            round.begin(WatheRoles.KILLER, WatheRoles.CIVILIAN);
            round.woundWithTheKnife();
            GameFunctions.killPlayer(round.victim, true, round.third, GameConstants.DeathReasons.GUN);
            Death death = DEATHS.get(round.victim.getUuid());
            check(round.game.isPlayerDead(round.victim.getUuid()) && death != null
                            && round.third.getUuid().equals(death.killer())
                            && GameConstants.DeathReasons.GUN.equals(death.reason())
                            && GameConstants.DeathReasons.GUN.equals(death.woundReason()),
                    "the third player's kill is its own: " + death);
            check(round.condition.isClear(), "the death clears the conditions and the debt");
            check(!round.cooling(WatheItems.KNIFE), "the knife pays nothing for somebody else's kill");

            round.revive(round.victim);
            round.body.setHealth(BodyPart.CHEST, 1);
            for (int tick = 0; tick < 200; tick++) {
                BodyConditionService.tick(round.victim);
            }
            check(GameFunctions.isPlayerPlayingAndAlive(round.victim) && !round.cooling(WatheItems.KNIFE),
                    "nothing bleeds and nothing is paid afterwards");
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * A later hit by somebody else that worsens the part takes credit, cause and debt over: the bleed-out is the
     * other player's, and the knife pays nothing.
     * 之后由别人落下、让该部位加重的一击，把归属、起因与欠下的后果一并接手：流血致死算在那名玩家名下，小刀什么都不付。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aLaterHitByAnotherTakesTheBleedingOver(TestContext context) {
        Round round = new Round(context, "taken_over", WatheItems.KNIFE);
        try {
            round.begin(WatheRoles.KILLER, WatheRoles.CIVILIAN);
            round.woundWithTheKnife();
            round.body.restoreAll();
            AttackOutcome outcome = BodyDamageService.damageThroughArmor(round.victim, EnumSet.of(BodyPart.CHEST), 4.0F,
                    round.world.getDamageSources().playerAttack(round.third), round.third,
                    GameConstants.DeathReasons.GUN);
            check(outcome == AttackOutcome.WOUNDED, "the third player's 40 points wound the chest: " + outcome);
            round.roll();
            check(round.third.getUuid().equals(round.condition.credit(BodyPart.CHEST))
                            && GameConstants.DeathReasons.GUN.equals(round.condition.cause(BodyPart.CHEST))
                            && !round.condition.owesOnBleedOut(BodyPart.CHEST),
                    "the later hit owns credit and cause and owes nothing");

            round.bleedOut(BodyPart.CHEST);
            round.checkBledOut(round.third, GameConstants.DeathReasons.GUN);
            check(!round.cooling(WatheItems.KNIFE), "the knife pays nothing for a bleeding somebody else took over");
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * Saving and loading a bleeding part keeps its credit and its cause; the debt is live code and is not saved, so
     * the loaded bleeding kills as a knife wound's bleed-out, credited, and pays nothing. A save older than the cause
     * loads, and its bleed-out has no wound reason.
     * 保存并读入一个出血部位会保留其归属与起因；欠下的后果是运行中的代码，不会保存，因此读入的出血以刀伤流血致死的形式击杀并
     * 记名，但不支付任何后果。早于“起因”的存档可以读入，其流血致死没有伤口死因。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aSavedBleedingKeepsItsCauseAndOwesNothing(TestContext context) {
        Round round = new Round(context, "saved", WatheItems.KNIFE);
        try {
            round.begin(WatheRoles.KILLER, WatheRoles.CIVILIAN);
            round.woundWithTheKnife();
            NbtCompound saved = new NbtCompound();
            round.condition.writeToNbt(saved, round.world.getRegistryManager());
            NbtCompound chest = saved.getCompound("Bleeding").getCompound(BodyPart.CHEST.id());
            check(GameConstants.DeathReasons.KNIFE.toString().equals(chest.getString("Cause")),
                    "the cause is saved with the part: " + saved);

            round.condition.readFromNbt(saved, round.world.getRegistryManager());
            check(round.condition.isBleeding(BodyPart.CHEST)
                            && round.attacker.getUuid().equals(round.condition.credit(BodyPart.CHEST))
                            && GameConstants.DeathReasons.KNIFE.equals(round.condition.cause(BodyPart.CHEST)),
                    "a loaded part keeps its credit and its cause");
            check(!round.condition.owesOnBleedOut(BodyPart.CHEST), "the debt is not saved");
            round.bleedOut(BodyPart.CHEST);
            round.checkBledOut(round.attacker, GameConstants.DeathReasons.KNIFE);
            check(!round.cooling(WatheItems.KNIFE), "a loaded bleeding pays no cooldown");

            // A save older than the cause: the same part without the key. / 早于“起因”的存档：同一部位但没有该键。
            chest.remove("Cause");
            round.revive(round.victim);
            round.condition.readFromNbt(saved, round.world.getRegistryManager());
            check(round.condition.isBleeding(BodyPart.CHEST)
                            && round.attacker.getUuid().equals(round.condition.credit(BodyPart.CHEST))
                            && round.condition.cause(BodyPart.CHEST) == null
                            && !round.condition.owesOnBleedOut(BodyPart.CHEST),
                    "an older save loads with its credit and no cause");
            round.bleedOut(BodyPart.CHEST);
            round.checkBledOut(round.attacker, SparkDlcDeathReasons.BLEED_OUT);
            check(!round.cooling(WatheItems.KNIFE), "an older save's bleed-out pays nothing");
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * A faked running round with health mode on around a fresh attacker holding {@code held} in its selected hotbar
     * slot, a fresh victim standing in the test structure and in the world, and a fresh third player. The attacker
     * and the third player are listed as online for the round's span (a bleed-out is credited only to an online
     * player). {@link #restore} puts everything back.
     * 围绕一名新建攻击者（其选中的快捷栏格中持有 {@code held}）、一名站在测试结构内并已进入世界的新建受害者，以及一名新建的
     * 第三名玩家伪造的、开启血量模式的进行中对局。攻击者与第三名玩家在对局期间被列为在线（流血致死只记在在线玩家名下）。
     * {@link #restore} 会恢复一切。
     */
    private static final class Round {
        final ServerWorld world;
        final GameWorldComponent game;
        final HealthModeComponent mode;
        final ServerPlayerEntity attacker;
        final ServerPlayerEntity victim;
        final ServerPlayerEntity third;
        final BodyHealthComponent body;
        final BodyConditionComponent condition;
        final BladeStanceComponent stance;
        final Vec3d feet;
        private final GameTimeComponent clock;
        private final GameWorldComponent.GameStatus statusBefore;
        private final boolean modeBefore;
        private final int timeBefore;
        private final int psychosBefore;
        private final float backfireBefore;
        private final GameWorldComponent.ShootInnocentPunishment punishmentBefore;
        private final List<Scheduler.ScheduledTask> queued = new ArrayList<>();

        Round(TestContext context, String name, Item held) {
            listen();
            world = context.getWorld();
            game = GameWorldComponent.KEY.get(world);
            mode = HealthModeComponent.KEY.get(world.getServer().getScoreboard());
            clock = GameTimeComponent.KEY.get(world);
            statusBefore = game.getGameStatus();
            modeBefore = mode.isEnabled();
            timeBefore = clock.getTime();
            psychosBefore = game.getPsychosActive();
            backfireBefore = game.getBackfireChance();
            punishmentBefore = game.getShootInnocentPunishment();
            attacker = newPlayer(context, name + "_attacker");
            victim = newPlayer(context, name + "_victim");
            third = newPlayer(context, name + "_third");
            feet = stand(context, victim);
            body = BodyHealthComponent.KEY.get(victim);
            condition = BodyConditionComponent.KEY.get(victim);
            stance = BladeStanceComponent.KEY.get(attacker);
            attacker.getInventory().selectedSlot = 0;
            attacker.getInventory().setStack(0, new ItemStack(held));
            aim(attacker, feet, CHEST_UP);
            // See BodyDamageGameTest.Round. / 见 BodyDamageGameTest.Round。
            if (statusBefore == GameWorldComponent.GameStatus.STOPPING && game.getRoles().isEmpty()) {
                game.setGameStatus(GameWorldComponent.GameStatus.INACTIVE);
            }
            check(!game.isRunning(), "no round runs when a test starts: " + statusBefore);
        }

        void begin(Role attackerRole, Role victimRole) {
            mode.setEnabled(true);
            game.addRole(attacker, attackerRole);
            game.addRole(victim, victimRole);
            game.addRole(third, WatheRoles.KILLER);
            game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
            check(world.spawnEntity(victim) && world.getEntityById(victim.getId()) == victim,
                    "the victim is in the world");
            Map<UUID, ServerPlayerEntity> online = onlinePlayers(world);
            online.put(attacker.getUuid(), attacker);
            online.put(third.getUuid(), third);
            DEATHS.remove(victim.getUuid());
            check(game.isRunning() && GameFunctions.isPlayerPlayingAndAlive(attacker)
                    && GameFunctions.isPlayerPlayingAndAlive(victim), "the faked round counts both players as alive");
        }

        /** The attacker's Wathe gun packet at the victim. / 攻击者对受害者发出的 Wathe 枪械数据包。 */
        void shoot() {
            new GunShootPayload.Receiver().receive(new GunShootPayload(victim.getId()), new Sender(attacker));
        }

        /** Rolls the wounds of this tick with the service's own roller. / 用服务自己的掷骰器对本刻的伤口掷骰。 */
        void roll() {
            BodyConditionService.settleWounds();
        }

        /**
         * An innocent's revolver shot at the chest behind a leather chestplate, which the victim survives and which
         * costs the shooter nothing then; the wound is heavy enough to bleed whatever the roll, and the shot owes its
         * punishment. / 好人的左轮隔着皮革胸甲射向胸部：受害者承受住这一枪，射手当时什么都不付；伤口足够重，无论掷骰结果如何都会
         * 出血，而这一枪欠下它的惩罚。
         */
        void woundWithTheRevolver() {
            victim.equipStack(EquipmentSlot.CHEST, new ItemStack(Items.LEATHER_CHESTPLATE));
            List<Scheduler.ScheduledTask> atTheShot = queuing(this::shoot);
            int lost = CHEST - body.health(BodyPart.CHEST);
            check(lost >= (int) BodyConditionRules.BLEED_POINTS_PER_TIER && body.health(BodyPart.CHEST) > 0,
                    "the shot wounds the chest heavily behind leather: lost " + lost);
            check(atTheShot.isEmpty() && GameFunctions.isPlayerPlayingAndAlive(attacker) && holds(WatheItems.REVOLVER),
                    "a wound costs the shooter nothing at the shot: " + atTheShot.size());
            roll();
            check(condition.isBleeding(BodyPart.CHEST) && attacker.getUuid().equals(condition.credit(BodyPart.CHEST))
                            && GameConstants.DeathReasons.GUN.equals(condition.cause(BodyPart.CHEST)),
                    "the chest bleeds, credited to the shooter, a gun's wound");
            check(condition.owesOnBleedOut(BodyPart.CHEST), "the shot owes its punishment on a bleed-out");
        }

        /**
         * A stance stab of the attacker's main-hand knife at the chest, which the victim survives with 15 of 85: the
         * 70 points roll moderate bleeding whatever the random number, credited to the attacker, a knife's wound, and
         * the stab owes what a kill costs. / 攻击者主手小刀在架势中刺向胸部的一刺，受害者以 85 中的 15 点承受住：70 点无论
         * 随机数如何都掷出中等出血，记在攻击者名下，属于刀伤，而这一刺欠下一次击杀的代价。
         */
        void woundWithTheKnife() {
            attacker.interactionManager.interactItem(attacker, world, attacker.getMainHandStack(), Hand.MAIN_HAND);
            if (attacker.isUsingItem()) {
                setUseTicks(attacker, WatheKnife.WINDUP_TICKS);
                stance.serverTick();
            }
            check(stance.isActive(), "the stance is raised");
            new KnifeStabPayload.Receiver().receive(new KnifeStabPayload(victim.getId()), new Sender(attacker));
            check(body.health(BodyPart.CHEST) == 15 && GameFunctions.isPlayerPlayingAndAlive(victim),
                    "the stab leaves the chest at 15: " + body.health(BodyPart.CHEST));
            roll();
            check(condition.bleedingTier(BodyPart.CHEST) == 2
                            && attacker.getUuid().equals(condition.credit(BodyPart.CHEST))
                            && GameConstants.DeathReasons.KNIFE.equals(condition.cause(BodyPart.CHEST)),
                    "the chest bleeds moderately, credited to the attacker, a knife's wound: tier "
                            + condition.bleedingTier(BodyPart.CHEST));
            check(condition.owesOnBleedOut(BodyPart.CHEST), "the stab owes what a kill costs on a bleed-out");
        }

        /**
         * Leaves the chest one point and ticks the victim's conditions until {@code part}'s bleeding kills.
         * 让胸部只剩 1 点，并推进受害者的伤病状态，直到 {@code part} 的出血致死。
         */
        void bleedOut(BodyPart part) {
            check(condition.isBleeding(part), part + " bleeds");
            body.setHealth(BodyPart.CHEST, 1);
            int interval = BodyConditionRules.bleedInterval(condition.bleedingTier(part));
            for (int tick = 0; tick < interval && GameFunctions.isPlayerPlayingAndAlive(victim); tick++) {
                BodyConditionService.tick(victim);
            }
        }

        /**
         * The victim died of {@code sparkdlc:bleed_out}, credited to {@code killer}, and a kill listener read
         * {@code woundReason} as the reason of the wound behind it; the conditions are cleared.
         * 受害者死于 {@code sparkdlc:bleed_out}，记在 {@code killer} 名下，击杀监听器读到其背后伤口的死因为 {@code woundReason}；
         * 伤病状态已清空。
         */
        void checkBledOut(ServerPlayerEntity killer, Identifier woundReason) {
            Death death = DEATHS.get(victim.getUuid());
            check(game.isPlayerDead(victim.getUuid()) && death != null, "the victim bled out: " + death);
            check(SparkDlcDeathReasons.BLEED_OUT.equals(death.reason()) && killer.getUuid().equals(death.killer()),
                    "the death is a bleed-out credited to the attacker: " + death);
            check(woundReason.equals(death.woundReason()), "the wound behind it: " + death);
            checkBody(victim, SparkDlcDeathReasons.BLEED_OUT);
            check(condition.isClear(), "the death clears the conditions");
        }

        /** {@code action}, returning the tasks it queued on Wathe's {@code Scheduler}. / 执行 {@code action} 并返回其排入的任务。 */
        List<Scheduler.ScheduledTask> queuing(Runnable action) {
            List<Scheduler.ScheduledTask> before = List.copyOf(tasks());
            action.run();
            List<Scheduler.ScheduledTask> added = new ArrayList<>(tasks());
            added.removeAll(before);
            queued.addAll(added);
            return added;
        }

        /** Lets a four-tick task of Wathe's scheduler come due now. / 让 Wathe 调度器中一个四刻的任务现在到期。 */
        void run(Scheduler.ScheduledTask task) {
            for (int tick = 0; tick < 4; tick++) {
                if (task.tick()) {
                    break;
                }
            }
            task.cancel();
        }

        boolean holds(Item item) {
            return attacker.getMainHandStack().isOf(item);
        }

        boolean cooling(Item item) {
            return attacker.getItemCooldownManager().isCoolingDown(item);
        }

        /** Brings a dead player back into the round, whole and in place. / 让死亡的玩家回到对局，状态完整并回到原位。 */
        void revive(ServerPlayerEntity player) {
            ((GameWorldComponentAccessor) game).sparkdlc$getDeadPlayers().remove(player.getUuid());
            bodiesOf(player).forEach(Entity::discard);
            player.changeGameMode(GameMode.SURVIVAL);
            player.setPosition(feet);
            BodyHealthComponent.KEY.get(player).restoreAll();
            DEATHS.remove(player.getUuid());
            check(GameFunctions.isPlayerPlayingAndAlive(player) && !player.isSpectator(), "the revived player is alive");
        }

        List<PlayerBodyEntity> bodiesOf(ServerPlayerEntity player) {
            UUID uuid = player.getUuid();
            return world.getEntitiesByClass(PlayerBodyEntity.class, new Box(feet, feet).expand(16.0),
                    corpse -> uuid.equals(corpse.getPlayerUuid()));
        }

        void checkBody(ServerPlayerEntity dead, Identifier reason) {
            List<PlayerBodyEntity> bodies = bodiesOf(dead);
            check(bodies.size() == 1, "the death leaves one body: " + bodies.size());
            check(reason.equals(bodies.get(0).getDeathReason()),
                    "the body's death reason: " + bodies.get(0).getDeathReason());
        }

        void restore() {
            queued.forEach(Scheduler.ScheduledTask::cancel);
            Map<UUID, ServerPlayerEntity> online = onlinePlayers(world);
            online.remove(attacker.getUuid(), attacker);
            online.remove(third.getUuid(), third);
            if (game.getGameStatus() != statusBefore) {
                game.setGameStatus(statusBefore);
            }
            for (ServerPlayerEntity player : List.of(attacker, victim, third)) {
                BodyConditionService.reset(player);
                game.getRoles().remove(player.getUuid());
                game.getGameProfiles().remove(player.getUuid());
                ((GameWorldComponentAccessor) game).sparkdlc$getDeadPlayers().remove(player.getUuid());
                bodiesOf(player).forEach(Entity::discard);
                DEATHS.remove(player.getUuid());
            }
            // What the deaths and the gun drop left on the floor. / 死亡与缴枪掉在地上的物品。
            world.getEntitiesByClass(ItemEntity.class, new Box(feet, feet).expand(16.0), item -> true)
                    .forEach(Entity::discard);
            victim.remove(Entity.RemovalReason.DISCARDED);
            if (game.getPsychosActive() != psychosBefore) {
                game.setPsychosActive(psychosBefore);
            }
            game.setBackfireChance(backfireBefore);
            game.setShootInnocentPunishment(punishmentBefore);
            mode.setEnabled(modeBefore);
            if (clock.getTime() != timeBefore) {
                clock.setTime(timeBefore);
            }
        }
    }

    /**
     * Records every committed death with the wound reason a kill listener reads while the kill runs; registered once.
     * 记录每一次落定的死亡，以及击杀监听器在击杀执行期间读到的伤口死因；只注册一次。
     */
    private static synchronized void listen() {
        if (listening) {
            return;
        }
        listening = true;
        KillPlayer.AFTER.register((victim, killer, reason) -> DEATHS.put(victim.getUuid(),
                new Death(killer == null ? null : killer.getUuid(), reason,
                        DeathCause.of(victim, reason).weapon())));
    }

    /** See {@code ProjectileBodyHitGameTest#onlinePlayers}. / 见 {@code ProjectileBodyHitGameTest#onlinePlayers}。 */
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

    @SuppressWarnings("unchecked")
    private static List<Scheduler.ScheduledTask> tasks() {
        try {
            Field tasks = Scheduler.class.getDeclaredField("TASKS");
            tasks.setAccessible(true);
            return (List<Scheduler.ScheduledTask>) tasks.get(null);
        } catch (ReflectiveOperationException failure) {
            throw new GameTestException("cannot read Wathe's scheduler: " + failure);
        }
    }

    /** The context of a packet {@code player} sent. / {@code player} 所发数据包的上下文。 */
    private record Sender(ServerPlayerEntity player) implements ServerPlayNetworking.Context {
        @Override
        public MinecraftServer server() {
            return player.getServer();
        }

        @Override
        public PacketSender responseSender() {
            return ServerPlayNetworking.getSender(player);
        }
    }

    /** See {@code BodyDamageGameTest#newPlayer}. / 见 {@code BodyDamageGameTest#newPlayer}。 */
    private static ServerPlayerEntity newPlayer(TestContext context, String name) {
        ServerWorld world = context.getWorld();
        UUID uuid = UUID.nameUUIDFromBytes(("sparkdlc-gametest-bleed-out-" + name).getBytes(StandardCharsets.UTF_8));
        ServerPlayerEntity player = new ServerPlayerEntity(world.getServer(), world, new GameProfile(uuid, name),
                SyncedClientOptions.createDefault());
        new DeafNetworkHandler(player);
        check(player.networkHandler != null && !player.isSpectator() && !player.isCreative(),
                "a new server player is connected and in survival");
        return player;
    }

    /** Sends nothing; its superclass makes it the player's handler. / 不发送任何数据；其父类会把它设为该玩家的处理器。 */
    private static final class DeafNetworkHandler extends ServerPlayNetworkHandler {
        DeafNetworkHandler(ServerPlayerEntity player) {
            super(player.getServer(), new ClientConnection(NetworkSide.CLIENTBOUND), player,
                    ConnectedClientData.createDefault(player.getGameProfile(), false));
        }

        @Override
        public void send(Packet<?> packet, @Nullable PacketCallbacks callbacks) {
        }
    }

    /** See {@code KnifeBladeGameTest#setUseTicks}. / 见 {@code KnifeBladeGameTest#setUseTicks}。 */
    private static void setUseTicks(ServerPlayerEntity player, int ticks) {
        try {
            Field left = LivingEntity.class.getDeclaredField("itemUseTimeLeft");
            left.setAccessible(true);
            left.setInt(player, player.getActiveItem().getMaxUseTime(player) - ticks);
        } catch (ReflectiveOperationException failure) {
            throw new GameTestException("cannot age the item use of the test player: " + failure);
        }
        check(player.getItemUseTime() == ticks, "the item use is " + player.getItemUseTime() + " ticks old");
    }

    /** Stands the player in the test structure, facing west. / 让玩家站在测试结构中，面朝西。 */
    private static Vec3d stand(TestContext context, ServerPlayerEntity player) {
        Vec3d feet = Vec3d.ofBottomCenter(context.getAbsolutePos(new BlockPos(4, 2, 4)));
        player.setPosition(feet);
        player.setYaw(VICTIM_YAW);
        player.setHeadYaw(VICTIM_YAW);
        player.bodyYaw = VICTIM_YAW;
        player.setPitch(0.0F);
        return feet;
    }

    /** See {@code KnifeBladeGameTest#aim}. / 见 {@code KnifeBladeGameTest#aim}。 */
    private static void aim(ServerPlayerEntity attacker, Vec3d feet, double targetUp) {
        double eyeUp = 28 * PX;
        Vec3d eyes = new Vec3d(feet.x - STRIKE_DISTANCE, feet.y + eyeUp, feet.z + 2 * PX);
        attacker.setPosition(eyes.x, eyes.y - attacker.getStandingEyeHeight(), eyes.z);
        attacker.setYaw(STRIKER_YAW);
        attacker.setHeadYaw(STRIKER_YAW);
        // A positive pitch looks down. / 俯仰角为正表示向下看。
        float pitch = (float) Math.toDegrees(Math.atan2(eyeUp - targetUp, STRIKE_DISTANCE));
        attacker.setPitch(pitch);
        attacker.prevYaw = STRIKER_YAW;
        attacker.prevHeadYaw = STRIKER_YAW;
        attacker.prevPitch = pitch;
        check(attacker.getEyePos().distanceTo(eyes) < 1.0e-6, "the attacker's eyes are where the test put them");
    }

    private static void check(boolean condition, String what) {
        if (!condition) {
            throw new GameTestException(what);
        }
    }
}
