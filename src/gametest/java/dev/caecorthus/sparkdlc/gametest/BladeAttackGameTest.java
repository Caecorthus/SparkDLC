package dev.caecorthus.sparkdlc.gametest;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.caecorthus.sparkdlc.attack.ClassicAttack;
import dev.caecorthus.sparkdlc.attack.api.Attack;
import dev.caecorthus.sparkdlc.attack.api.AttackOutcome;
import dev.caecorthus.sparkdlc.attack.api.AttackScope;
import dev.caecorthus.sparkdlc.attack.api.ProtectionAnswer;
import dev.caecorthus.sparkdlc.attack.api.Protections;
import dev.caecorthus.sparkdlc.health.BodyHealthComponent;
import dev.caecorthus.sparkdlc.health.BodyHealthRules;
import dev.caecorthus.sparkdlc.health.BodyHit;
import dev.caecorthus.sparkdlc.health.BodyPart;
import dev.caecorthus.sparkdlc.health.HealthModeComponent;
import dev.caecorthus.sparkdlc.health.condition.BodyConditionComponent;
import dev.caecorthus.sparkdlc.health.condition.BodyConditionRules;
import dev.caecorthus.sparkdlc.health.condition.BodyConditionService;
import dev.caecorthus.sparkdlc.item.blade.BladeStance;
import dev.caecorthus.sparkdlc.item.knife.WatheKnife;
import dev.caecorthus.sparkdlc.item.roundbow.RoundBowItem;
import dev.caecorthus.sparkdlc.mixin.wathe.GameWorldComponentAccessor;
import dev.caecorthus.sparkdlc.role.civilian.detective.DetectiveCombat;
import dev.caecorthus.sparkdlc.role.civilian.guardianangel.GuardianAngelEffects;
import dev.caecorthus.sparkdlc.role.civilian.xiake.XiaKe;
import dev.caecorthus.sparkdlc.role.killer.dream.DreamRole;
import dev.caecorthus.sparkdlc.role.killer.dream.DreamStrengthFixture;
import dev.caecorthus.sparkdlc.role.killer.partyanimal.PartyAnimalRules;
import dev.caecorthus.sparkdlc.role.killer.partyanimal.PartygoerBite;
import dev.caecorthus.sparkdlc.util.ExactItemCooldowns;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.api.event.KillPlayer;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.entity.PlayerBodyEntity;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.index.WatheItems;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.projectile.ArrowEntity;
import net.minecraft.entity.projectile.PersistentProjectileEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.network.ClientConnection;
import net.minecraft.network.NetworkSide;
import net.minecraft.network.PacketCallbacks;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.common.SyncedClientOptions;
import net.minecraft.network.packet.s2c.play.EntityVelocityUpdateS2CPacket;
import net.minecraft.server.PlayerManager;
import net.minecraft.server.network.ConnectedClientData;
import net.minecraft.server.network.ServerPlayNetworkHandler;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.TypedActionResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * The blade-and-melee family as attacks of the attack core (2026-12-03, mode parity): each weapon builds one attack and
 * strikes through {@code Attacks.strike}, so a classic kill runs as the attack the weapon declared and a pool hit is
 * judged by the protections as that same attack; what the weapon owes is paid once, at once or by the bleed-out of the
 * wound it leaves (owner ruling 5); a stand-in keeps its outright kill in both modes; owner ruling 2's four weapons deal
 * damage on the pool, keep their marks, and work for a holder of any role (AGENTS.md); owner ruling 4's brewed strength
 * pierces one layer in classic mode too. A test witness (an immunity that passes, a {@code KillPlayer.BEFORE} listener
 * that answers nothing) records, for the watched victims only, the attack the pool judged and the attack open around
 * each kill.
 * 刀刃与近战一族作为攻击核心的攻击（2026-12-03，模式互通）：每件武器构造一次攻击并经 {@code Attacks.strike} 出手，因此原模式击杀
 * 作为武器声明的那次攻击执行，血量池受击被各项保护当作同一次攻击评判；武器欠下的东西只支付一次，立即或在它留下的伤口流血致死时
 * 支付（所有者裁决 5）；替身在两种模式下都保持直接击杀；所有者裁决 2 的四件武器在血量池上造成伤害、保留其标记，且任何职业的持有者
 * 都能使用（AGENTS.md）；所有者裁决 4 的药水力量在原模式下同样击穿一层。测试见证者（一项放行的免疫、一个不作答的
 * {@code KillPlayer.BEFORE} 监听器）只为被观察的受害者记录血量池评判的攻击，以及每次击杀外围打开的攻击。
 */
public final class BladeAttackGameTest implements FabricGameTest {
    private static final Identifier WITNESS = Identifier.of("sparkdlc_gametest", "blade_attack_witness");
    private static final Set<UUID> WATCHED = ConcurrentHashMap.newKeySet();
    /** The attacks the pool judged for a watched victim. / 血量池为被观察的受害者评判的攻击。 */
    private static final List<Attack> JUDGED = new CopyOnWriteArrayList<>();
    /** The attack open around each kill of a watched victim (null for none). / 被观察受害者每次击杀外围打开的攻击。 */
    private static final List<@Nullable Attack> KILLS = new CopyOnWriteArrayList<>();
    private static boolean registered;

    private static final double PX = 1.875 / 32.0;
    private static final double STRIKE_DISTANCE = 2.0;
    private static final float VICTIM_YAW = 90.0F;
    private static final float STRIKER_YAW = -90.0F;
    private static final double CHEST_UP = 20 * PX;
    private static final double LEG_UP = 6 * PX;
    private static final int WHOLE = BodyHealthRules.TOTAL_MAX;

    /**
     * The blade family ({@code BladeStrike.Stab}, here the Wathe knife's): a classic stab is the kill of the attack it
     * declared and pays its cost and its death consequence once; on the pool a stab that wounds pays nothing then, and a
     * lethal one kills inside its own landing and pays both once; a stab through a stand-in is the outright kill with
     * health mode on too, the pool untouched.
     * 刀刃一族（{@code BladeStrike.Stab}，此处为 Wathe 小刀的）：原模式的一刺是它所声明攻击的击杀，代价与死亡后果各付一次；血量池上
     * 只造成伤势的一刺当时什么都不付，致命的一刺在其自身的落下之中击杀并两者各付一次；经由替身的一刺在血量模式开启时同样是直接击杀，
     * 血量池不受影响。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aStabIsOneAttackInEitherModeAndPaysOnce(TestContext context) {
        Round round = new Round(context, "stab");
        try {
            ServerPlayerEntity attacker = round.attacker;
            int[] paid = {0};
            int[] died = {0};

            round.begin(false, WatheRoles.KILLER);
            ServerPlayerEntity first = round.extra(0);
            AttackOutcome classic = WatheKnife.stab(attacker, first)
                    .whenKillIsPaid(() -> paid[0]++)
                    .whenVictimDies(() -> died[0]++)
                    .strike(() -> GameFunctions.killPlayer(first, true, attacker, GameConstants.DeathReasons.KNIFE));
            check(classic == AttackOutcome.LETHAL && round.dead(first) && paid[0] == 1 && died[0] == 1,
                    "a classic stab kills and pays once: " + classic + ", paid " + paid[0] + ", died " + died[0]);
            checkDeclared(lastKill(), GameConstants.DeathReasons.KNIFE, attacker, "the classic stab's kill");
            check(JUDGED.isEmpty(), "no pool judged the classic stab");

            round.mode.setEnabled(true);
            ServerPlayerEntity victim = round.victim;
            round.aim(LEG_UP);
            AttackOutcome wound = WatheKnife.stab(attacker, victim)
                    .whenKillIsPaid(() -> paid[0]++)
                    .whenVictimDies(() -> died[0]++)
                    .strike(() -> GameFunctions.killPlayer(victim, true, attacker, GameConstants.DeathReasons.KNIFE));
            check(wound == AttackOutcome.WOUNDED && !round.dead(victim) && round.body.totalHealth() == WHOLE - 70
                            && paid[0] == 1 && died[0] == 1,
                    "a stab at a leg wounds for 70 and pays nothing yet: " + wound + ", total "
                            + round.body.totalHealth());
            check(JUDGED.size() == 1 && JUDGED.get(0) instanceof BodyHit hit
                            && hit.deathReason() == GameConstants.DeathReasons.KNIFE && hit.killer() == attacker,
                    "the pool judged the stab as the knife's attack: " + JUDGED);

            for (BodyPart part : BodyPart.values()) {
                round.body.setHealth(part, 1);
            }
            AttackOutcome lethal = WatheKnife.stab(attacker, victim)
                    .whenKillIsPaid(() -> paid[0]++)
                    .whenVictimDies(() -> died[0]++)
                    .strike(() -> GameFunctions.killPlayer(victim, true, attacker, GameConstants.DeathReasons.KNIFE));
            check(lethal == AttackOutcome.LETHAL && round.dead(victim) && paid[0] == 2 && died[0] == 2,
                    "a lethal stab kills and pays once: " + lethal + ", paid " + paid[0] + ", died " + died[0]);
            check(lastKill() == JUDGED.get(JUDGED.size() - 1),
                    "the kill runs inside the landing of the very hit the pool judged: " + lastKill());

            ServerPlayerEntity crowOwner = round.extra(1);
            int judged = JUDGED.size();
            AttackOutcome outright = WatheKnife.stab(attacker, crowOwner)
                    .throughStandIn(true)
                    .whenKillIsPaid(() -> paid[0]++)
                    .strike(() -> GameFunctions.killPlayer(crowOwner, true, attacker,
                            GameConstants.DeathReasons.KNIFE));
            check(outright == AttackOutcome.LETHAL && round.dead(crowOwner) && paid[0] == 3 && JUDGED.size() == judged,
                    "a stab through a stand-in is the outright kill with health mode on: " + outright);
            checkDeclared(lastKill(), GameConstants.DeathReasons.KNIFE, attacker, "the stand-in's kill");
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * The melee family: a fully charged bat swing (its player-attack takeover, {@code WatheBat.strike}) is the kill of
     * the attack it declared in classic mode, a hit of 10 the pool judged as the bat's on a leg with health mode on; a
     * Partygoer's bite is an attack, its last bite a forced kill that is none.
     * 近战一族：满蓄力球棒的一挥（其玩家攻击接管，{@code WatheBat.strike}）在原模式下是它所声明攻击的击杀，血量模式开启时是血量池
     * 当作球棒攻击评判的、打在腿上的一次 10 点受击；派对客的一口是一次攻击，最后一口则是并非攻击的强制击杀。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theBatAndTheBiteAreOneAttackInEitherMode(TestContext context) {
        Round round = new Round(context, "melee");
        try {
            ServerPlayerEntity attacker = round.attacker;
            round.begin(false, WatheRoles.KILLER);
            attacker.setStackInHand(Hand.MAIN_HAND, new ItemStack(WatheItems.BAT));
            ServerPlayerEntity first = round.extra(0);
            charge(attacker);
            attacker.attack(first);
            check(round.dead(first), "a classic full-charge swing kills");
            checkDeclared(lastKill(), GameConstants.DeathReasons.BAT, attacker, "the classic swing's kill");

            ServerPlayerEntity prey = round.extra(1);
            PartygoerBite.bite(attacker, prey, attacker, false);
            check(round.dead(prey), "a classic bite kills");
            checkDeclared(lastKill(), PartyAnimalRules.DEATH_REASON_EATEN, attacker, "the classic bite's kill");
            ServerPlayerEntity eaten = round.extra(2);
            PartygoerBite.bite(attacker, eaten, attacker, true);
            check(round.dead(eaten) && lastKill() instanceof ClassicAttack last && last.declared() == null
                            && last.forced(),
                    "the last bite is a forced kill and no declared attack: " + lastKill());

            round.mode.setEnabled(true);
            round.aim(LEG_UP);
            charge(attacker);
            attacker.attack(round.victim);
            check(!round.dead(round.victim) && round.body.totalHealth() == WHOLE - 100,
                    "a swing at a leg on the pool wounds for 100: " + round.body.totalHealth());
            check(JUDGED.size() == 1 && JUDGED.get(0) instanceof BodyHit hit
                            && hit.deathReason() == GameConstants.DeathReasons.BAT && hit.killer() == attacker,
                    "the pool judged the swing as the bat's attack: " + JUDGED);
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * A bleed-out pays a blade's kill consequences (owner ruling 5): a knife stab at the chest only wounds and pays
     * nothing; the chest bleeds; when that bleeding kills, what the stab declared it owes is paid then, once.
     * 流血致死支付刀刃的击杀后果（所有者裁决 5）：刺向胸部的一刀只造成伤势、什么都不付；胸部出血；当这处出血致死时，这一刺声明的
     * 欠账在那时支付，仅一次。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aBleedOutPaysTheStabsConsequencesOnce(TestContext context) {
        Round round = new Round(context, "bleed");
        Map<UUID, ServerPlayerEntity> online = onlinePlayers(round.world);
        try {
            ServerPlayerEntity attacker = round.attacker;
            ServerPlayerEntity victim = round.victim;
            round.begin(true, WatheRoles.KILLER);
            online.put(attacker.getUuid(), attacker);
            int[] paid = {0};
            int[] died = {0};
            round.aim(CHEST_UP);
            AttackOutcome stab = WatheKnife.stab(attacker, victim)
                    .whenKillIsPaid(() -> paid[0]++)
                    .whenVictimDies(() -> died[0]++)
                    .strike(() -> GameFunctions.killPlayer(victim, true, attacker, GameConstants.DeathReasons.KNIFE));
            check(stab == AttackOutcome.WOUNDED && paid[0] == 0 && died[0] == 0
                            && round.body.health(BodyPart.CHEST) < BodyPart.CHEST.maxHealth(),
                    "the stab only wounds the chest and pays nothing yet: " + stab);
            BodyConditionService.settleWounds();
            BodyConditionComponent condition = BodyConditionComponent.KEY.get(victim);
            check(condition.isBleeding(BodyPart.CHEST) && condition.owesOnBleedOut(BodyPart.CHEST),
                    "the chest bleeds, owing the stab's consequences");
            round.body.setHealth(BodyPart.CHEST, 1);
            int interval = BodyConditionRules.bleedInterval(condition.bleedingTier(BodyPart.CHEST));
            for (int tick = 0; tick < interval && GameFunctions.isPlayerPlayingAndAlive(victim); tick++) {
                BodyConditionService.tick(victim);
            }
            check(!GameFunctions.isPlayerPlayingAndAlive(victim), "the victim bled out");
            check(paid[0] == 1 && died[0] == 1, "the bleed-out pays the stab's consequences once: paid " + paid[0]
                    + ", died " + died[0]);
        } finally {
            online.remove(round.attacker.getUuid());
            round.restore();
        }
        context.complete();
    }

    /**
     * Owner ruling 2 and the iron rule: a Civilian holding the Detective bow, the Dream bow, the Dream axe or the Blade
     * of Justice uses it. On the pool a poison arrow from either bow deals 8.5 on the leg its flight enters; the axe's
     * first hit only marks and its second deals 9.0; the blade's first hit deals 0.5 and slows, its second within the
     * window a 7.0 stab; each is judged by the pool as that weapon's attack. In classic mode the second hit of the axe
     * and of the blade kill, the blade then cooling down for 30 s once.
     * 所有者裁决 2 与铁令：持有侦探之弓、巨幕之弓、巨幕之斧或正义之刃的平民都能使用它。血量池上任一张弓的毒箭对其飞行轨迹进入的腿造成
     * 8.5；斧的第一击只做标记、第二击造成 9.0；刃的第一击造成 0.5 并减速，窗口内的第二击是一次 7.0 的刺击；每一下都被血量池当作该
     * 武器的攻击评判。原模式下斧与刃的第二击击杀，刃随后进入 30 秒冷却，只设一次。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theFourDamageWeaponsWorkForAnyHolder(TestContext context) {
        Round round = new Round(context, "ruling2");
        // The hurt feedback of the axe and the blade must deal no vanilla damage (PR #44), so vanilla damage between
        // these players has to be possible at all: PvP on, the join protection over.
        // 斧与刃的受击反馈不得造成原版伤害（PR #44），因此这些玩家之间必须确实能造成原版伤害：开启 PvP，结束进服保护。
        boolean pvpBefore = round.world.getServer().isPvpEnabled();
        try {
            round.world.getServer().setPvpEnabled(true);
            ServerPlayerEntity holder = round.attacker;
            ServerPlayerEntity victim = round.victim;
            round.begin(true, WatheRoles.CIVILIAN);
            endJoinProtection(victim);

            // The Detective bow draws for a Civilian, and its arrow lands for the bow's damage.
            // 平民能拉开侦探之弓，其箭按弓的伤害落下。
            holder.setStackInHand(Hand.MAIN_HAND, new ItemStack(SparkDlcItems.detectiveBow()));
            holder.getInventory().insertStack(new ItemStack(SparkDlcItems.poisonArrow()));
            TypedActionResult<ItemStack> drawn = holder.getMainHandStack().use(round.world, holder, Hand.MAIN_HAND);
            check(drawn.getResult().isAccepted() && holder.isUsingItem(), "a Civilian draws the Detective bow");
            holder.clearActiveItem();
            DetectiveCombat.recordKill(victim, round.extra(0));
            DetectiveCombat.hit(holder, victim, round.arrowAtLeg(SparkDlcItems.detectiveBow()));
            checkHit(round, 85, DetectiveCombat.ARROW, holder, "the Detective bow's arrow");

            round.body.restoreAll();
            DreamRole.arrowHit(holder, victim, round.arrowAtLeg(SparkDlcItems.dreamBow()));
            checkHit(round, 85, DreamRole.ARROW_DEATH, holder, "the Dream bow's arrow");
            check(holder.getItemCooldownManager().isCoolingDown(SparkDlcItems.dreamBow()),
                    "the Dream bow cools down for its holder");

            round.body.restoreAll();
            holder.setStackInHand(Hand.MAIN_HAND, new ItemStack(SparkDlcItems.dreamAxe()));
            round.aim(LEG_UP);
            victim.timeUntilRegen = 0;
            check(round.swing() == ActionResult.SUCCESS && round.body.totalHealth() == WHOLE && JUDGED.isEmpty(),
                    "the axe's first hit only marks: " + round.body.totalHealth());
            // Its hurt feedback (PR #44) calls no vanilla damage: no invulnerability frames, nothing on the pool.
            // 它的受击反馈（PR #44）不调用原版伤害：没有无敌帧，也不落到血量池上。
            check(victim.timeUntilRegen == 0, "the axe's mark leaves no invulnerability frames");
            round.swing();
            checkHit(round, 90, DreamRole.AXE_DEATH, holder, "the Dream axe's second hit");

            round.body.restoreAll();
            holder.setStackInHand(Hand.MAIN_HAND, new ItemStack(SparkDlcItems.bladeOfJustice()));
            round.swing();
            checkHit(round, 5, XiaKe.BLADE, holder, "the Blade of Justice's first hit");
            check(victim.hasStatusEffect(StatusEffects.SLOWNESS), "the first hit slows, as in classic mode");
            round.swing();
            check(round.body.totalHealth() == WHOLE - 75 && !round.dead(victim) && JUDGED.size() == 1,
                    "the second hit within the window is a 7.0 stab: " + round.body.totalHealth());
            check(ExactItemCooldowns.remainingTicks(holder, SparkDlcItems.bladeOfJustice()) == 0,
                    "a wound starts no blade cooldown");

            round.mode.setEnabled(false);
            ServerPlayerEntity axed = round.extra(1);
            round.place(axed);
            holder.setStackInHand(Hand.MAIN_HAND, new ItemStack(SparkDlcItems.dreamAxe()));
            endJoinProtection(axed);
            axed.timeUntilRegen = 0;
            round.swingAt(axed);
            check(!round.dead(axed), "in classic mode the axe's first hit only marks");
            check(axed.timeUntilRegen == 0, "in classic mode the axe's mark calls no vanilla damage");
            round.swingAt(axed);
            check(round.dead(axed), "in classic mode the axe's second hit kills");
            checkDeclared(lastKill(), DreamRole.AXE_DEATH, holder, "the axe's classic kill");

            ServerPlayerEntity bladed = round.extra(2);
            round.place(bladed);
            holder.setStackInHand(Hand.MAIN_HAND, new ItemStack(SparkDlcItems.bladeOfJustice()));
            endJoinProtection(bladed);
            bladed.timeUntilRegen = 0;
            float health = bladed.getHealth();
            round.swingAt(bladed);
            check(!round.dead(bladed), "in classic mode the blade's first hit never kills");
            check(bladed.timeUntilRegen == 0 && bladed.getHealth() == health,
                    "in classic mode the blade's first hit calls no vanilla damage");
            round.swingAt(bladed);
            check(round.dead(bladed), "in classic mode the blade's second hit kills");
            checkDeclared(lastKill(), XiaKe.BLADE, holder, "the blade's classic kill");
            check(ExactItemCooldowns.remainingTicks(holder, SparkDlcItems.bladeOfJustice()) == 600,
                    "the kill starts the 30 s blade cooldown");
        } finally {
            round.world.getServer().setPvpEnabled(pvpBefore);
            round.restore();
        }
        context.complete();
    }

    /**
     * Owner ruling 4 in classic mode: the Dream's brewed strength is a pierce floor of every attack he makes that is not
     * forced, so his classic axe kill pierces the Guardian Angel's shield (spent, the victim dead); without the strength
     * the same shield takes it whole.
     * 原模式下的所有者裁决 4：巨幕的药水力量是他发起的每一次非强制攻击的穿透下限，因此他在原模式下的斧杀击穿守护天使的护盾（护盾被
     * 消耗、受害者死亡）；没有力量时同一护盾把它整个接下。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theDreamsStrengthPiercesOneLayerInClassicMode(TestContext context) {
        Round round = new Round(context, "strength");
        try {
            ServerPlayerEntity dream = round.attacker;
            round.begin(false, WatheRoles.getRole(DreamRole.ID));
            ServerPlayerEntity target = round.extra(0);
            check(ClassicAttack.open(target, dream, DreamRole.AXE_DEATH, false, null).pierce() == 0,
                    "without the strength a classic attack of his pierces nothing");
            DreamStrengthFixture.grant(dream);
            check(ClassicAttack.open(target, dream, DreamRole.AXE_DEATH, false, null).pierce() == 1
                            && ClassicAttack.open(target, dream, DreamRole.AXE_DEATH, true, null).pierce() == 0,
                    "with the strength each unforced classic attack of his pierces one layer");

            round.place(target);
            target.addStatusEffect(new StatusEffectInstance(GuardianAngelEffects.guardianShield(), 200));
            dream.setStackInHand(Hand.MAIN_HAND, new ItemStack(SparkDlcItems.dreamAxe()));
            round.swingAt(target);
            round.swingAt(target);
            check(round.dead(target) && !target.hasStatusEffect(GuardianAngelEffects.guardianShield()),
                    "the strong axe pierces the shield, spending it, and kills");
        } finally {
            round.restore();
        }
        context.complete();
    }

    /** The native player attack must reach both knockback and the blade's pool rule. / 普通攻击必须能进入击退与刀具伤害流程。 */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void outlawKnifeLeftClick(TestContext context) {
        for (boolean pool : new boolean[]{false, true}) {
            Round round = new Round(context, pool ? "out_h" : "out_c");
            boolean pvp = round.world.getServer().isPvpEnabled();
            try {
                round.world.getServer().setPvpEnabled(true);
                round.begin(pool, SparkDlcRoles.loneWalker());
                endJoinProtection(round.victim);
                round.attacker.setStackInHand(Hand.MAIN_HAND, new ItemStack(SparkDlcItems.outlawKnife()));
                check(round.swing() == ActionResult.PASS, "ordinary left click reaches the native attack");
                round.attacker.attack(round.victim);
                check(round.victim.hurtTime > 0 && ((DeafNetworkHandler) round.victim.networkHandler).knockedBack,
                        "the victim takes a hit and receives a nonzero knockback");
                if (pool) checkHit(round, 1, GameConstants.DeathReasons.KNIFE, round.attacker, "plain Outlaw Knife");
                else check(!round.dead(round.victim), "a plain classic click is not a stab");
            } finally {
                round.world.getServer().setPvpEnabled(pvp);
                round.restore();
            }
        }
        context.complete();
    }

    private static void checkHit(Round round, int points, Identifier reason, ServerPlayerEntity killer, String what) {
        check(round.body.totalHealth() == WHOLE - points && !round.dead(round.victim),
                what + " deals " + points + " on the pool: " + (WHOLE - round.body.totalHealth()));
        check(!JUDGED.isEmpty() && JUDGED.get(JUDGED.size() - 1) instanceof BodyHit hit
                        && reason.equals(hit.deathReason()) && hit.killer() == killer,
                what + " is judged as its weapon's attack: " + JUDGED);
        JUDGED.clear();
    }

    /** The kill ran as the attack a weapon declared through Attacks.strike. / 击杀作为武器经 Attacks.strike 声明的攻击执行。 */
    private static void checkDeclared(@Nullable Attack kill, Identifier reason, ServerPlayerEntity killer, String what) {
        check(kill instanceof ClassicAttack classic && classic.declared() instanceof BodyHit hit
                        && reason.equals(hit.deathReason()) && hit.killer() == killer,
                what + " is the attack its weapon declared: " + kill);
    }

    private static @Nullable Attack lastKill() {
        check(!KILLS.isEmpty(), "a kill ran");
        return KILLS.get(KILLS.size() - 1);
    }

    private static synchronized void registerWitness() {
        if (registered) {
            return;
        }
        registered = true;
        Protections.registerImmunity(WITNESS, attack -> {
            if (WATCHED.contains(attack.victim().getUuid())) {
                JUDGED.add(attack);
            }
            return ProtectionAnswer.pass();
        });
        KillPlayer.BEFORE.register((victim, killer, reason) -> {
            if (WATCHED.contains(victim.getUuid())) {
                KILLS.add(AttackScope.current(victim));
            }
            return null;
        });
    }

    /**
     * A faked running round around a fresh attacker and a fresh victim standing in the test structure, with extra
     * players made on demand; {@link #restore} puts everything back. / 围绕一名新建攻击者与一名站在测试结构内的新建受害者
     * 伪造的进行中对局，另按需新建玩家；{@link #restore} 会恢复一切。
     */
    private static final class Round {
        final TestContext context;
        final String name;
        final ServerWorld world;
        final GameWorldComponent game;
        final HealthModeComponent mode;
        final ServerPlayerEntity attacker;
        final ServerPlayerEntity victim;
        final BodyHealthComponent body;
        final Vec3d feet;
        final List<ServerPlayerEntity> extras = new ArrayList<>();
        private final GameWorldComponent.GameStatus statusBefore;
        private final boolean modeBefore;

        Round(TestContext context, String name) {
            registerWitness();
            this.context = context;
            this.name = name;
            world = context.getWorld();
            game = GameWorldComponent.KEY.get(world);
            mode = HealthModeComponent.KEY.get(world.getServer().getScoreboard());
            statusBefore = game.getGameStatus();
            modeBefore = mode.isEnabled();
            attacker = newPlayer(context, name + "_attacker");
            victim = newPlayer(context, name + "_victim");
            feet = Vec3d.ofBottomCenter(context.getAbsolutePos(new BlockPos(3, 2, 1)));
            stand(victim, feet);
            body = BodyHealthComponent.KEY.get(victim);
            if (statusBefore == GameWorldComponent.GameStatus.STOPPING && game.getRoles().isEmpty()) {
                game.setGameStatus(GameWorldComponent.GameStatus.INACTIVE);
            }
            check(!game.isRunning(), "no round runs when a test starts: " + statusBefore);
            JUDGED.clear();
            KILLS.clear();
        }

        void begin(boolean healthMode, Role attackerRole) {
            mode.setEnabled(healthMode);
            game.addRole(attacker, attackerRole);
            game.addRole(victim, WatheRoles.CIVILIAN);
            game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
            WATCHED.add(victim.getUuid());
            check(GameFunctions.isPlayerPlayingAndAlive(victim), "the faked round counts the victim as alive");
        }

        /** The {@code index}th extra victim, a Civilian of the round, made on first use. / 第 {@code index} 名额外受害者。 */
        ServerPlayerEntity extra(int index) {
            while (extras.size() <= index) {
                ServerPlayerEntity player = newPlayer(context, name + "_extra" + extras.size());
                player.setPosition(feet.add(0.0, 0.0, 3.0 + 2.0 * extras.size()));
                game.addRole(player, WatheRoles.CIVILIAN);
                WATCHED.add(player.getUuid());
                extras.add(player);
            }
            return extras.get(index);
        }

        /** Puts {@code target} where the victim stands (the victim steps aside). / 把 {@code target} 放到受害者所站之处。 */
        void place(ServerPlayerEntity target) {
            victim.setPosition(feet.add(0.0, 0.0, -3.0));
            stand(target, feet);
        }

        void aim(double targetUp) {
            BladeAttackGameTest.aim(attacker, feet, targetUp);
        }

        /** A charged left-click of the attacker at the victim. / 攻击者对受害者的一次蓄满的左键。 */
        ActionResult swing() {
            return swingAt(victim);
        }

        ActionResult swingAt(ServerPlayerEntity target) {
            aim(LEG_UP);
            charge(attacker);
            return AttackEntityCallback.EVENT.invoker().interact(attacker, world, Hand.MAIN_HAND, target, null);
        }

        /**
         * A poison arrow of {@code bow} shot by the attacker, one step of flight from striking the victim's near leg.
         * 攻击者用 {@code bow} 射出的一支毒箭，距离击中受害者近侧的腿还有一步飞行。
         */
        PersistentProjectileEntity arrowAtLeg(Item bow) {
            PersistentProjectileEntity arrow = new ArrowEntity(world, attacker,
                    new ItemStack(SparkDlcItems.poisonArrow()), new ItemStack(bow));
            arrow.setPosition(feet.x - 1.0, feet.y + LEG_UP, feet.z + 2 * PX);
            arrow.setVelocity(new Vec3d(1.0, 0.0, 0.0));
            return arrow;
        }

        boolean dead(ServerPlayerEntity player) {
            return game.isPlayerDead(player.getUuid());
        }

        void restore() {
            List<ServerPlayerEntity> everyone = new ArrayList<>(List.of(attacker, victim));
            everyone.addAll(extras);
            for (ServerPlayerEntity player : everyone) {
                WATCHED.remove(player.getUuid());
                BodyConditionService.reset(player);
                BodyHealthComponent.KEY.get(player).restoreAll();
                player.removeStatusEffect(GuardianAngelEffects.guardianShield());
                player.clearActiveItem();
                BladeStance.end(player);
            }
            JUDGED.clear();
            KILLS.clear();
            if (game.getGameStatus() != statusBefore) {
                game.setGameStatus(statusBefore);
            }
            for (ServerPlayerEntity player : everyone) {
                UUID uuid = player.getUuid();
                game.getRoles().remove(uuid);
                game.getGameProfiles().remove(uuid);
                ((GameWorldComponentAccessor) game).sparkdlc$getDeadPlayers().remove(uuid);
                world.getEntitiesByClass(PlayerBodyEntity.class, new Box(feet, feet).expand(16.0),
                        corpse -> uuid.equals(corpse.getPlayerUuid())).forEach(Entity::discard);
            }
            mode.setEnabled(modeBefore);
        }
    }

    private static void stand(ServerPlayerEntity player, Vec3d feet) {
        player.setPosition(feet);
        player.setYaw(VICTIM_YAW);
        player.setHeadYaw(VICTIM_YAW);
        player.bodyYaw = VICTIM_YAW;
        player.setPitch(0.0F);
    }

    /** See {@code KnifeBladeGameTest#aim}. / 见 {@code KnifeBladeGameTest#aim}。 */
    private static void aim(ServerPlayerEntity attacker, Vec3d feet, double targetUp) {
        double eyeUp = 28 * PX;
        Vec3d eyes = new Vec3d(feet.x - STRIKE_DISTANCE, feet.y + eyeUp, feet.z + 2 * PX);
        attacker.setPosition(eyes.x, eyes.y - attacker.getStandingEyeHeight(), eyes.z);
        attacker.setYaw(STRIKER_YAW);
        attacker.setHeadYaw(STRIKER_YAW);
        attacker.setPitch((float) Math.toDegrees(Math.atan2(eyeUp - targetUp, STRIKE_DISTANCE)));
        attacker.prevYaw = attacker.getYaw();
        attacker.prevHeadYaw = attacker.getYaw();
        attacker.prevPitch = attacker.getPitch();
    }

    private static void charge(ServerPlayerEntity player) {
        try {
            Field ticks = LivingEntity.class.getDeclaredField("lastAttackedTicks");
            ticks.setAccessible(true);
            ticks.setInt(player, 100);
        } catch (ReflectiveOperationException failure) {
            throw new GameTestException("cannot charge the attack of the test player: " + failure);
        }
        check(player.getAttackCooldownProgress(0.5F) >= 1.0F, "the attack is fully charged");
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

    private static ServerPlayerEntity newPlayer(TestContext context, String name) {
        ServerWorld world = context.getWorld();
        UUID uuid = UUID.nameUUIDFromBytes(("sparkdlc-gametest-blade-attack-" + name).getBytes(StandardCharsets.UTF_8));
        ServerPlayerEntity player = new ServerPlayerEntity(world.getServer(), world, new GameProfile(uuid, name),
                SyncedClientOptions.createDefault());
        new DeafNetworkHandler(player);
        player.changeGameMode(GameMode.SURVIVAL);
        return player;
    }

    /** Sends nothing; its superclass makes it the player's handler. / 不发送任何数据；其父类使它成为该玩家的处理器。 */
    private static final class DeafNetworkHandler extends ServerPlayNetworkHandler {
        private boolean knockedBack;

        DeafNetworkHandler(ServerPlayerEntity player) {
            super(player.getServer(), new ClientConnection(NetworkSide.CLIENTBOUND), player,
                    ConnectedClientData.createDefault(player.getGameProfile(), false));
        }

        @Override
        public void send(Packet<?> packet, @Nullable PacketCallbacks callbacks) {
            if (packet instanceof EntityVelocityUpdateS2CPacket motion
                    && (motion.getVelocityX() != 0.0 || motion.getVelocityZ() != 0.0)) {
                knockedBack = true;
            }
        }
    }

    /** See {@code BladeWeaponsGameTest#endJoinProtection}. / 见 {@code BladeWeaponsGameTest#endJoinProtection}。 */
    private static void endJoinProtection(ServerPlayerEntity player) {
        try {
            Field ticks = ServerPlayerEntity.class.getDeclaredField("joinInvulnerabilityTicks");
            ticks.setAccessible(true);
            ticks.setInt(player, 0);
        } catch (ReflectiveOperationException failure) {
            throw new GameTestException("cannot end the join protection of the test player: " + failure);
        }
    }

    private static void check(boolean condition, String what) {
        if (!condition) {
            throw new GameTestException(what);
        }
    }
}
