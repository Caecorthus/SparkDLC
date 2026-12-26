package dev.caecorthus.sparkdlc.gametest;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.SparkDlcDeathReasons;
import dev.caecorthus.sparkdlc.attack.api.AttackOutcome;
import dev.caecorthus.sparkdlc.attack.api.Attacks;
import dev.caecorthus.sparkdlc.health.BodyHealthComponent;
import dev.caecorthus.sparkdlc.health.BodyHit;
import dev.caecorthus.sparkdlc.health.BodyPart;
import dev.caecorthus.sparkdlc.health.HealthModeComponent;
import dev.caecorthus.sparkdlc.item.rivallongblade.RivalLongbladeItem;
import dev.caecorthus.sparkdlc.mixin.wathe.GameWorldComponentAccessor;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.RivalBladesCombatInputs;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.RivalBladesPlayerComponent;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.RivalBladesRules;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.RivalDuelService;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.RivalDuelWorldComponent;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.RivalDuelWorldComponent.Choice;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.RivalDuelWorldComponent.Duellist;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.RivalDuelWorldComponent.Phase;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.combat.RivalBladeClashes;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.combat.RivalBladeCombat;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.api.event.KillPlayer;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerPsychoComponent;
import dev.doctor4t.wathe.entity.GrenadeEntity;
import dev.doctor4t.wathe.entity.PlayerBodyEntity;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.index.WatheEntities;
import dev.doctor4t.wathe.index.WatheItems;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.network.ClientConnection;
import net.minecraft.network.NetworkSide;
import net.minecraft.network.PacketCallbacks;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.common.SyncedClientOptions;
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
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.level.ServerWorldProperties;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The Rival Longblade's combat: the four combo steps on the body pool, the combo window, parry into clash and the
 * clash's outcome, the dodge's i-frames, the heavy strike's tier, the gun clash, and the blank blade for a player of an
 * unrelated role. Every blow goes through the server's attack routing ({@code AttackEntityCallback}), as a client's
 * attack packet does. The duel is set up by its rows and components only, on players of Wathe's own roles, so nothing
 * here depends on the Rival Blades role.
 * 对立长刀的战斗：四段连招在部位血量池上的伤害、连招窗口、格挡转拼刀与拼刀结局、闪避无敌帧、破阵重击的阶位、枪击拼刀，以及无关职业的
 * 玩家使用白板长刀。每一击都经过服务端的攻击分派（{@code AttackEntityCallback}），与客户端的攻击包相同。决斗只由配对行与组件
 * 搭建，参与者是 Wathe 自身职业的玩家，因此这里不依赖对立双刃职业。
 */
public final class RivalBladesCombatGameTest implements FabricGameTest {
    private static final double PX = 1.875 / 32.0;
    private static final double LEG_UP = 6 * PX;
    private static final List<Kill> KILLS = new ArrayList<>();
    private static boolean listening;
    private static boolean recording;

    private record Kill(ServerPlayerEntity victim, @Nullable ServerPlayerEntity killer, Identifier reason) {
    }

    /**
     * Health mode: the four steps land 6, 7, 8 (the step-3 lunge, already in reach) and 10 vanilla points, ×10 on the
     * pool, each a wound; the step advances and wraps. / 血量模式：四段依次落下 6、7、8（第 3 段突进，已在距离内）与 10 原版点，
     * 在血量池上 ×10，均为伤势；段数前进并回绕。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theFourStepsLandOnThePool(TestContext context) {
        Stage stage = new Stage(context, "rbc_combo");
        try {
            stage.begin(true);
            RivalBladesPlayerComponent state = RivalBladesPlayerComponent.KEY.get(stage.attacker);
            int[] expected = {6, 7, 8, 10};
            for (int step = 0; step < 4; step++) {
                stage.victimBody.restoreAll();
                stage.aim(LEG_UP);
                check(state.comboStep() == step, "the next step is " + step + ": " + state.comboStep());
                check(stage.strike() == ActionResult.FAIL, "the vanilla attack is always cancelled");
                check(stage.poolLost() == expected[step] * 10,
                        "step " + step + " lands " + expected[step] * 10 + " points: " + stage.poolLost());
                check(stage.kills().isEmpty() && GameFunctions.isPlayerPlayingAndAlive(stage.victim),
                        "step " + step + " only wounds");
            }
            check(state.comboStep() == 0, "the combo wraps after the cleave");
        } finally {
            stage.restore();
        }
        context.complete();
    }

    /**
     * A step after the 3 s window starts the combo again at the first step. / 3 秒窗口过后的一击从第一段重新开始。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theComboResetsAfterItsWindow(TestContext context) {
        Stage stage = new Stage(context, "rbc_reset");
        try {
            stage.begin(true);
            RivalBladesPlayerComponent state = RivalBladesPlayerComponent.KEY.get(stage.attacker);
            state.setComboStep(3);
            state.setComboResetAt(stage.world.getTime() - 1);
            stage.aim(LEG_UP);
            stage.strike();
            check(stage.poolLost() == RivalBladesRules.COMBO_DAMAGE[0] * 10,
                    "the first step's damage after the window: " + stage.poolLost());
            check(state.comboStep() == 1, "the combo goes on from the first step: " + state.comboStep());
        } finally {
            stage.restore();
        }
        context.complete();
    }

    /**
     * Dodge: refused below tier I; at tier I it gives i-frames and its cooldown, and a blow inside them does nothing.
     * 闪避：阶位 I 以下被拒绝；阶位 I 时获得无敌帧与冷却，无敌帧内的一击无效。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aDodgeVoidsABlowInsideItsIFrames(TestContext context) {
        Stage stage = new Stage(context, "rbc_dodge");
        try {
            stage.begin(true);
            RivalBladesPlayerComponent dodger = RivalBladesPlayerComponent.KEY.get(stage.victim);
            long now = stage.world.getTime();
            RivalBladesCombatInputs.dodge(stage.victim);
            check(!dodger.inDodgeIFrames(now) && dodger.dodgeReadyTick() == 0L, "no dodge before tier I");
            dodger.setTier(RivalBladesRules.DODGE_MIN_TIER);
            RivalBladesCombatInputs.dodge(stage.victim);
            check(dodger.inDodgeIFrames(now), "the dodge gives i-frames");
            check(dodger.dodgeCooldownRemaining(now) == RivalBladesRules.DODGE_COOLDOWN_TICKS, "and its cooldown");
            stage.aim(LEG_UP);
            stage.strike();
            check(stage.poolLost() == 0 && stage.kills().isEmpty(), "a blow into the i-frames does nothing");
        } finally {
            stage.restore();
        }
        context.complete();
    }

    /**
     * The heavy strike: nothing below tier IV (no cooldown spent); at tier IV it strikes the rival in front with 16
     * points on the struck part, staggers it and spends its cooldown. Health mode is off: a DUELING duellist is on the
     * body pool all the same (the duel's coverage rule), so the strike wounds.
     * 破阵重击：阶位 IV 以下什么也不发生（不消耗冷却）；阶位 IV 时以 16 点击中前方宿敌的被击部位、使其僵直并消耗冷却。血量模式关闭：
     * 决斗中的决斗者仍由部位血量池覆盖（决斗的覆盖规则），因此这一击造成伤势。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theHeavyStrikeNeedsTierFour(TestContext context) {
        Stage stage = new Stage(context, "rbc_heavy");
        try {
            stage.begin(false);
            RivalBladesPlayerComponent state = RivalBladesPlayerComponent.KEY.get(stage.attacker);
            state.setTier(RivalBladesRules.HEAVY_MIN_TIER - 1);
            stage.aim(LEG_UP);
            RivalBladesCombatInputs.heavy(stage.attacker);
            check(state.heavyReadyTick() == 0L && stage.kills().isEmpty(), "no heavy strike below tier IV");
            state.setTier(RivalBladesRules.HEAVY_MIN_TIER);
            RivalBladesCombatInputs.heavy(stage.attacker);
            check(state.heavyCooldownRemaining(stage.world.getTime()) == RivalBladesRules.HEAVY_COOLDOWN_TICKS,
                    "the heavy strike spends its cooldown");
            check(stage.poolLost() == RivalBladesRules.HEAVY_DAMAGE * 10,
                    "the heavy strike lands on the duellist's pool with health mode off: " + stage.poolLost());
            check(stage.kills().isEmpty() && GameFunctions.isPlayerPlayingAndAlive(stage.victim),
                    "the heavy strike on a leg wounds");
            check(RivalBladesPlayerComponent.KEY.get(stage.victim).staggered(stage.world.getTime()),
                    "the heavy strike staggers the rival");
        } finally {
            stage.restore();
        }
        context.complete();
    }

    /**
     * A rival's gun shot into an open parry starts a clash and is held; into the i-frames it is voided.
     * 宿敌的一枪打在打开的格挡上会开始拼刀并被挡下；打在无敌帧内则无效。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aGunShotIntoAParryStartsAClash(TestContext context) {
        Stage stage = new Stage(context, "rbc_gun");
        try {
            stage.begin(true);
            check(RivalBladeCombat.tryStartParry(stage.victim), "the parry opens");
            check(stage.shoot() == AttackOutcome.ABSORBED, "the shot into the parry is held");
            check(RivalBladeClashes.isInClash(stage.attacker) && RivalBladeClashes.isInClash(stage.victim)
                    && RivalBladesPlayerComponent.KEY.get(stage.victim).inClash(), "and starts a clash");
            check(stage.poolLost() == 0, "the held shot does no damage");
            RivalBladeCombat.tryStartParry(stage.attacker);
            check(RivalBladeClashes.isInClash(stage.attacker), "a right click in a clash is its input, not a parry");
        } finally {
            stage.restore();
        }
        context.complete();
    }

    /**
     * Parry into clash: a blow into a fresh (perfect) parry starts a clash leaning to the parrier and does no damage; a
     * click in the clash is an input, never a blow. The parrier then alternates A and B (after a wrong press the other
     * key is the right one, so the gauge keeps moving its way) until it wins: the attacker is staggered and takes the
     * 14-point blow (shields from the duel's death-saver pay for it), and both get the clash cooldown. The world clock
     * is stepped two ticks per press (the clash's input rate) inside this one test tick and put back afterwards.
     * 格挡转拼刀：打在刚打开（完美）格挡上的一击开始一场向格挡方倾斜的拼刀，不造成伤害；拼刀中的点击是输入而非攻击。随后格挡方交替
     * 按 A 和 B（按错之后另一个键就是对的，因此角力值一直向它移动）直到获胜：攻击者被僵直并承受 14 点的一击（由决斗死亡
     * 拯救的护盾承担），双方都进入拼刀冷却。在这一个测试刻内，每次按键把世界时钟推进两刻（拼刀的输入频率），之后再恢复。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aBlowIntoAParryClashesAndTheParrierWins(TestContext context) {
        Stage stage = new Stage(context, "rbc_clash");
        ServerWorldProperties clock = (ServerWorldProperties) stage.world.getLevelProperties();
        long timeBefore = clock.getTime();
        try {
            stage.begin(false);
            check(RivalBladeCombat.tryStartParry(stage.victim), "the parry opens");
            stage.aim(LEG_UP);
            stage.strike();
            check(RivalBladeClashes.isInClash(stage.attacker) && RivalBladeClashes.isInClash(stage.victim),
                    "the blow into the parry starts a clash");
            check(stage.kills().isEmpty() && GameFunctions.isPlayerPlayingAndAlive(stage.victim),
                    "the blow does no damage");
            // The parrier's click is its side's input A, never a blow. / 格挡方的点击是其一方的 A 键，绝不是攻击。
            RivalBladeCombat.onAwakenedAttack(stage.victim, stage.attacker);
            check(stage.kills().isEmpty(), "a click in the clash is an input, never a blow");
            // Shields enough for the losing blow, so the duel's death-saver keeps the loser alive.
            // 护盾足够承受落败的一击，决斗的死亡拯救让败者活下来。
            RivalBladesPlayerComponent loser = RivalBladesPlayerComponent.KEY.get(stage.attacker);
            loser.setShields(10);
            for (int press = 1; press < 60 && RivalBladeClashes.isInClash(stage.victim); press++) {
                clock.setTime(clock.getTime() + RivalBladesRules.CLASH_INPUT_RATE_TICKS);
                RivalBladeClashes.handleInput(stage.victim,
                        press % 2 == 0 ? RivalBladesRules.CLASH_INPUT_A : RivalBladesRules.CLASH_INPUT_B);
            }
            long now = stage.world.getTime();
            check(!RivalBladeClashes.isInClash(stage.attacker) && !RivalBladeClashes.isInClash(stage.victim),
                    "the parrier's presses win the clash");
            check(stage.kills().isEmpty() && GameFunctions.isPlayerPlayingAndAlive(stage.attacker)
                    && loser.shields() < 10, "the clash's losing blow costs the loser shields: " + loser.shields());
            RivalBladesPlayerComponent winner = RivalBladesPlayerComponent.KEY.get(stage.victim);
            check(loser.staggerUntil() > now, "the loser is staggered");
            check(!winner.inClash() && winner.clashCooldownUntil() == now + RivalBladesRules.CLASH_COOLDOWN_TICKS,
                    "the winner waits for the next clash");
        } finally {
            clock.setTime(timeBefore);
            stage.restore();
        }
        context.complete();
    }

    /**
     * The awakened blade does nothing between players who are no duel pair, whatever their roles.
     * 觉醒长刀在不是决斗配对的玩家之间什么也不做，无论其职业。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theAwakenedBladeDoesNothingOutsideAPair(TestContext context) {
        Stage stage = new Stage(context, "rbc_nopair");
        try {
            stage.begin(false);
            stage.unpair();
            stage.aim(LEG_UP);
            check(stage.strike() == ActionResult.FAIL, "the vanilla attack is cancelled");
            check(stage.kills().isEmpty() && GameFunctions.isPlayerPlayingAndAlive(stage.victim),
                    "the awakened blade hurts nobody outside a pair");
        } finally {
            stage.restore();
        }
        context.complete();
    }

    /**
     * Any-holder test: a Civilian with a blank longblade, no duellist at all, kills a Killer with a full-charge blow in
     * classic mode, and the blade then waits 30 s; an uncharged blow does nothing.
     * 任意持有者测试：一名平民（根本不是决斗者）持白板长刀，在原模式下以满蓄力一击杀死杀手，随后这把刀等待 30 秒；未蓄力的一击无效。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aCivilianKillsWithTheBlankBlade(TestContext context) {
        Stage stage = new Stage(context, "rbc_blank");
        try {
            stage.begin(false, WatheRoles.CIVILIAN, WatheRoles.KILLER);
            stage.unpair();
            ItemStack blank = RivalLongbladeItem.createBlank();
            stage.attacker.getInventory().setStack(0, blank);
            stage.aim(LEG_UP);
            stage.strike(false);
            check(stage.kills().isEmpty(), "an uncharged blow does nothing");
            check(stage.strike() == ActionResult.FAIL, "the vanilla attack is cancelled");
            stage.checkKilledBy(stage.victim, stage.attacker, SparkDlcDeathReasons.RIVAL_LONGBLADE,
                    "the blank blade's blow");
            check(stage.attacker.getItemCooldownManager().isCoolingDown(blank.getItem()),
                    "the blank blade waits after its kill");
        } finally {
            stage.restore();
        }
        context.complete();
    }

    /**
     * Owner 2026-12-16: only a kill starts the blank blade's wait. A full-charge blow that a shield takes (Wathe's
     * psycho armour here) kills nobody and leaves the blade ready; the next blow kills and the blade waits.
     * 所有者 2026-12-16：白板长刀只有击杀才进入冷却。被护盾（此处为 Wathe 的狂暴护甲）接下的满蓄力一击不杀人，刀仍可立刻再用；
     * 下一击杀死对方，刀才进入冷却。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aShieldBreakLeavesTheBlankBladeReady(TestContext context) {
        Stage stage = new Stage(context, "rbc_blank_shield");
        try {
            stage.begin(false, WatheRoles.CIVILIAN, WatheRoles.KILLER);
            stage.unpair();
            ItemStack blank = RivalLongbladeItem.createBlank();
            stage.attacker.getInventory().setStack(0, blank);
            PlayerPsychoComponent psycho = PlayerPsychoComponent.KEY.get(stage.victim);
            psycho.psychoTicks = 200;
            psycho.armour = 1;
            stage.aim(LEG_UP);

            stage.strike();
            check(psycho.getArmour() == 0, "the shield took the blow: " + psycho.getArmour());
            check(stage.kills().isEmpty() && GameFunctions.isPlayerPlayingAndAlive(stage.victim),
                    "a blow a shield took kills nobody");
            check(!stage.attacker.getItemCooldownManager().isCoolingDown(blank.getItem()),
                    "a shield break starts no cooldown");

            stage.strike();
            stage.checkKilledBy(stage.victim, stage.attacker, SparkDlcDeathReasons.RIVAL_LONGBLADE,
                    "the blow after the shield");
            check(stage.attacker.getItemCooldownManager().isCoolingDown(blank.getItem()),
                    "the blank blade waits after its kill");
        } finally {
            stage.restore();
        }
        context.complete();
    }

    /** Only a grenade thrown after victory can hit a bystander. / 只有胜出后才投出的手雷能伤及旁人。 */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aGrenadeInFlightStaysInsideTheDuelAfterVictory(TestContext context) {
        Stage stage = new Stage(context, "rbc_blast");
        try {
            ServerPlayerEntity bystander = newPlayer(stage.world, "rbc_blast_o");
            bystander.setPosition(stage.feet.add(0.0, 0.0, 5.0));
            stage.cast.add(bystander);
            stage.attacker.setPosition(stage.feet.add(-2.0, 0.0, 0.0));
            stage.begin(false);
            stage.game.addRole(bystander, WatheRoles.CIVILIAN);
            GrenadeEntity grenade = throwGrenade(stage.attacker);
            GameFunctions.killPlayer(stage.victim, true, stage.attacker, SparkDlcDeathReasons.RIVAL_LONGBLADE);
            check(RivalDuelWorldComponent.phase(stage.attacker) == Phase.WON_PENDING, "the duel ended before impact");
            detonateAt(grenade, bystander);
            check(GameFunctions.isPlayerPlayingAndAlive(bystander), "a duel grenade killed a bystander after victory");

            stage.attacker.getItemCooldownManager().remove(WatheItems.GRENADE);
            detonateAt(throwGrenade(stage.attacker), bystander);
            check(stage.game.isPlayerDead(bystander.getUuid()), "a new throw at the same spot should kill");
        } finally {
            stage.world.getEntitiesByType(WatheEntities.GRENADE,
                    grenade -> grenade.getOwner() == stage.attacker).forEach(Entity::discard);
            stage.restore();
        }
        context.complete();
    }

    private static GrenadeEntity throwGrenade(ServerPlayerEntity thrower) {
        thrower.setStackInHand(Hand.MAIN_HAND, new ItemStack(WatheItems.GRENADE));
        check(thrower.interactionManager.interactItem(thrower, thrower.getWorld(), thrower.getMainHandStack(),
                Hand.MAIN_HAND).isAccepted(), "the grenade was thrown");
        return thrower.getServerWorld().getEntitiesByType(WatheEntities.GRENADE,
                grenade -> grenade.getOwner() == thrower).getFirst();
    }

    private static void detonateAt(GrenadeEntity grenade, ServerPlayerEntity target) {
        grenade.setPosition(target.getPos().add(-1.0, 0.8, 0.0));
        grenade.setVelocity(1.0, 0.0, 0.0);
        grenade.tick();
        check(grenade.isRemoved(), "the grenade detonated on contact");
    }

    // ---- Harness / 测试支架 ----

    /** A faked running round with an attacker two blocks west of a victim facing it, both paired. / 伪造的对局。 */
    private static final class Stage {
        final ServerWorld world;
        final GameWorldComponent game;
        final HealthModeComponent mode;
        final ServerPlayerEntity attacker;
        final ServerPlayerEntity victim;
        final BodyHealthComponent victimBody;
        final List<ServerPlayerEntity> cast;
        final Vec3d feet;
        private final Map<UUID, ServerPlayerEntity> online;
        private final List<ServerPlayerEntity> playerList;
        private final GameWorldComponent.GameStatus statusBefore;
        private final boolean modeBefore;
        private boolean restored;

        Stage(TestContext context, String name) {
            world = context.getWorld();
            game = GameWorldComponent.KEY.get(world);
            mode = HealthModeComponent.KEY.get(world.getServer().getScoreboard());
            online = onlinePlayers(world);
            playerList = playerList(world);
            statusBefore = game.getGameStatus();
            modeBefore = mode.isEnabled();
            if (statusBefore == GameWorldComponent.GameStatus.STOPPING && game.getRoles().isEmpty()) {
                game.setGameStatus(GameWorldComponent.GameStatus.INACTIVE);
            }
            check(!game.isRunning(), "no round runs when a test starts: " + statusBefore);
            feet = Vec3d.ofBottomCenter(context.getAbsolutePos(new BlockPos(4, 2, 4)));
            attacker = newPlayer(world, name + "_a");
            victim = newPlayer(world, name + "_v");
            cast = new ArrayList<>(List.of(attacker, victim));
            victimBody = BodyHealthComponent.KEY.get(victim);
            startRecording();
        }

        void begin(boolean healthMode) {
            begin(healthMode, WatheRoles.KILLER, WatheRoles.CIVILIAN);
        }

        void begin(boolean healthMode, Role attackerRole, Role victimRole) {
            mode.setEnabled(healthMode);
            victim.setPosition(feet);
            victim.setYaw(90.0F);
            victim.setHeadYaw(90.0F);
            victim.bodyYaw = 90.0F;
            victim.setPitch(0.0F);
            for (ServerPlayerEntity player : cast) {
                check(world.spawnEntity(player), player.getName().getString() + " is in the world");
                online.put(player.getUuid(), player);
                playerList.add(player);
            }
            game.addRole(attacker, attackerRole);
            game.addRole(victim, victimRole);
            game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
            check(GameFunctions.isPlayerPlayingAndAlive(attacker) && GameFunctions.isPlayerPlayingAndAlive(victim),
                    "the faked round counts both players as alive");
            RivalDuelWorldComponent duel = RivalDuelWorldComponent.KEY.get(world);
            duel.put(new Duellist(attacker.getUuid(), victim.getUuid(), RivalBladesRules.SIDE_CRIMSON, Phase.DUELING,
                    Choice.NONE, true));
            duel.put(new Duellist(victim.getUuid(), attacker.getUuid(), RivalBladesRules.SIDE_AZURE, Phase.DUELING,
                    Choice.NONE, true));
            attacker.getInventory().selectedSlot = 0;
            attacker.getInventory().setStack(0, RivalLongbladeItem.createAwakened());
            victim.getInventory().selectedSlot = 0;
            victim.getInventory().setStack(0, RivalLongbladeItem.createAwakened());
        }

        void unpair() {
            RivalDuelWorldComponent duel = RivalDuelWorldComponent.KEY.get(world);
            duel.remove(attacker.getUuid());
            duel.remove(victim.getUuid());
        }

        /** The attacker's eyes two blocks west of the victim, looking at {@code targetUp} above its soles. */
        void aim(double targetUp) {
            double eyeUp = 28 * PX;
            Vec3d eyes = new Vec3d(feet.x - 2.0, feet.y + eyeUp, feet.z + 2 * PX);
            attacker.setPosition(eyes.x, eyes.y - attacker.getStandingEyeHeight(), eyes.z);
            attacker.setYaw(-90.0F);
            attacker.setHeadYaw(-90.0F);
            attacker.setPitch((float) Math.toDegrees(Math.atan2(eyeUp - targetUp, 2.0)));
            attacker.setVelocity(Vec3d.ZERO);
        }

        ActionResult strike() {
            return strike(true);
        }

        /** The server half of a client's attack packet, fully charged or not. / 客户端攻击包的服务端部分。 */
        ActionResult strike(boolean charged) {
            charge(attacker, charged ? 100 : 0);
            return AttackEntityCallback.EVENT.invoker().interact(attacker, world, Hand.MAIN_HAND, victim, null);
        }

        /** A Wathe gun shot of the attacker at the victim's chest. / 攻击者对受害者胸部的一枪。 */
        AttackOutcome shoot() {
            Identifier reason = GameConstants.DeathReasons.GUN;
            return Attacks.strike(BodyHit.of(victim, world.getDamageSources().playerAttack(attacker), attacker, reason)
                            .on(java.util.EnumSet.of(BodyPart.CHEST), 10.0F).build(),
                    () -> GameFunctions.killPlayer(victim, true, attacker, reason));
        }

        int poolLost() {
            return victimBody.totalMaxHealth() - victimBody.totalHealth();
        }

        List<Kill> kills() {
            return KILLS;
        }

        void checkKilledBy(ServerPlayerEntity dead, ServerPlayerEntity killer, Identifier reason, String what) {
            check(game.isPlayerDead(dead.getUuid()), what + ": the victim is dead");
            check(!KILLS.isEmpty() && KILLS.get(0).victim() == dead && KILLS.get(0).killer() == killer
                    && reason.equals(KILLS.get(0).reason()), what + ": killed by " + killer.getName().getString()
                    + " with " + reason + ": " + KILLS);
        }

        void restore() {
            if (restored) {
                return;
            }
            restored = true;
            stopRecording();
            RivalDuelService.clearRound(world);
            for (ServerPlayerEntity player : cast) {
                UUID uuid = player.getUuid();
                BodyHealthComponent.KEY.get(player).restoreAll();
                world.getEntitiesByClass(PlayerBodyEntity.class, new Box(feet, feet).expand(24.0),
                        corpse -> !corpse.isRemoved() && uuid.equals(corpse.getPlayerUuid())).forEach(Entity::discard);
                online.remove(uuid, player);
                playerList.remove(player);
                game.getRoles().remove(uuid);
                game.getGameProfiles().remove(uuid);
                ((GameWorldComponentAccessor) game).sparkdlc$getDeadPlayers().remove(uuid);
                player.remove(Entity.RemovalReason.DISCARDED);
            }
            if (game.getGameStatus() != statusBefore) {
                game.setGameStatus(statusBefore);
            }
            mode.setEnabled(modeBefore);
        }
    }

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

    private static void charge(ServerPlayerEntity player, int ticks) {
        try {
            Field field = LivingEntity.class.getDeclaredField("lastAttackedTicks");
            field.setAccessible(true);
            field.setInt(player, ticks);
        } catch (ReflectiveOperationException failure) {
            throw new GameTestException("cannot charge the attack of the test player: " + failure);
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

    private static ServerPlayerEntity newPlayer(ServerWorld world, String name) {
        UUID uuid = UUID.nameUUIDFromBytes(("sparkdlc-gametest-rival-combat-" + name).getBytes(StandardCharsets.UTF_8));
        ServerPlayerEntity player = new ServerPlayerEntity(world.getServer(), world, new GameProfile(uuid, name),
                SyncedClientOptions.createDefault());
        new DeafNetworkHandler(player);
        check(player.networkHandler != null && !player.isSpectator() && !player.isCreative(),
                "a new server player is connected and in survival");
        return player;
    }

    /** Sends nothing. / 不发送任何数据。 */
    private static final class DeafNetworkHandler extends ServerPlayNetworkHandler {
        DeafNetworkHandler(ServerPlayerEntity player) {
            super(player.getServer(), new ClientConnection(NetworkSide.CLIENTBOUND), player,
                    ConnectedClientData.createDefault(player.getGameProfile(), false));
        }

        @Override
        public void send(Packet<?> packet, @Nullable PacketCallbacks callbacks) {
        }
    }

    private static void check(boolean condition, String what) {
        if (!condition) {
            throw new GameTestException(what);
        }
    }
}
