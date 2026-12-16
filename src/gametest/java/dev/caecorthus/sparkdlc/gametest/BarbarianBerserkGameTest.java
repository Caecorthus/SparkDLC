package dev.caecorthus.sparkdlc.gametest;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.SparkDlcDeathReasons;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.caecorthus.sparkdlc.attack.api.AttackOutcome;
import dev.caecorthus.sparkdlc.attack.api.Attacks;
import dev.caecorthus.sparkdlc.attack.api.DeathCause;
import dev.caecorthus.sparkdlc.faction.api.FactionIds;
import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.caecorthus.sparkdlc.health.BodyDamageRules;
import dev.caecorthus.sparkdlc.health.BodyHealthComponent;
import dev.caecorthus.sparkdlc.health.BodyHit;
import dev.caecorthus.sparkdlc.health.BodyPart;
import dev.caecorthus.sparkdlc.health.HealthModeComponent;
import dev.caecorthus.sparkdlc.item.barbarianknife.BarbarianKnifeItem;
import dev.caecorthus.sparkdlc.item.barbarianknife.BarbarianKnifeService;
import dev.caecorthus.sparkdlc.item.blade.BladeRules;
import dev.caecorthus.sparkdlc.mixin.wathe.GameWorldComponentAccessor;
import dev.caecorthus.sparkdlc.role.civilian.barbarian.BarbarianBerserkService;
import dev.caecorthus.sparkdlc.role.civilian.barbarian.BarbarianComponent;
import dev.caecorthus.sparkdlc.role.civilian.barbarian.BarbarianGunRules;
import dev.caecorthus.sparkdlc.role.civilian.barbarian.BarbarianProtection;
import dev.caecorthus.sparkdlc.role.civilian.barbarian.BarbarianRules;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.trait.civilian.police.PoliceRoleCategory;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.api.event.ResetPlayer;
import dev.doctor4t.wathe.cca.GameTimeComponent;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerPsychoComponent;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import dev.doctor4t.wathe.entity.PlayerBodyEntity;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.index.WatheItems;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.network.ClientConnection;
import net.minecraft.network.NetworkSide;
import net.minecraft.network.PacketCallbacks;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.common.SyncedClientOptions;
import net.minecraft.network.packet.s2c.play.GameMessageS2CPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.PlayerManager;
import net.minecraft.server.network.ConnectedClientData;
import net.minecraft.server.network.ServerPlayNetworkHandler;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;
import net.minecraft.text.TranslatableTextContent;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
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
import java.util.UUID;

/**
 * The Barbarian's berserk stream (owner 2026-12-09): the role's registration facts, the ground gun-pickup ban, the
 * wild guard (an attack by a player of another faction, a killer or a neutral, on a Barbarian holding 150 coins starts
 * the berserk form instead of landing, in both damage modes; fewer coins, a same-faction attacker, a forced kill and a
 * second attack are not stopped), the form itself
 * (Wathe psycho without armour, the Barbarian Blade in hand, Speed V, a displaced stack kept), its end (a death of its
 * own reason, once), and the Barbarian Blade as an item of no role (a plain Civilian stabs a Killer with it; its
 * cooldown, death cause, deletion and drop refusal).
 *
 * <p>The harness is that of {@code LoneWalkerCombatGameTest}: real server players that never join, online for the
 * test's span, a faked ACTIVE round in either damage mode, and a close that resets every player and puts every
 * global back.</p>
 *
 * 野人的魔了部分（所有者 2026-12-09）：职业的注册事实、禁止从地面捡枪、野性抵挡（其他阵营的玩家，杀手或中立，攻击持有 150 金币的
 * 野人时不落地而是开始魔了形态，两种伤害模式皆然；金币不足、同阵营的攻击者、强制击杀与第二次攻击都不被挡下）、形态本身（没有护甲的 Wathe 疯魔、手持野人利刃、
 * 速度 V、被挤出的物品保留）、形态的结束（以自己的死因死亡，且只有一次），以及作为不属于任何职业的物品的野人利刃（普通平民用它刺
 * 杀手；其冷却、死因、删除与拒绝丢弃）。
 *
 * <p>测试支架沿用 {@code LoneWalkerCombatGameTest}：从未加入的真实服务端玩家，在测试期间在线；任一伤害模式下伪造的 ACTIVE 对局；
 * 关闭时重置每名玩家并恢复所有全局状态。</p>
 */
public final class BarbarianBerserkGameTest implements FabricGameTest {
    private static final String BATCH = "barbarian_berserk";
    private static final String BERSERK_KEY = "message.sparkdlc.barbarian.berserk";
    private static final String BERSERK_END_KEY = "message.sparkdlc.barbarian.berserk_end";
    /** Facing east (+x). / 面朝东（+x）。 */
    private static final float EAST = -90.0F;
    private static final float PROBE_DAMAGE = 7.0F;

    // ---- Registration / 注册 ----

    /**
     * An ordinary innocent civilian in the identity colour, not a police role; the exact-role check names no other
     * role. / 普通的无辜平民，使用其身份色，不是警察职业；精确职业判定不涉及其他职业。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = BATCH)
    public void theBarbarianIsAPlainCivilianRole(TestContext context) {
        Role barbarian = SparkDlcRoles.barbarian();
        check(BarbarianRules.ROLE_ID.equals(barbarian.identifier()), "the role id: " + barbarian.identifier());
        check(WatheRoles.ROLES.contains(barbarian) && !WatheRoles.SPECIAL_ROLES.contains(barbarian),
                "an ordinary Wathe role");
        check(FactionIds.CIVILIAN.equals(SparkFactionApi.resolveBaseFaction(barbarian)) && barbarian.isInnocent()
                && !barbarian.canUseKiller(), "an innocent civilian");
        check(barbarian.color() == 0x6A4C30 && barbarian.color() == BarbarianRules.ROLE_COLOR,
                "the identity colour: " + Integer.toHexString(barbarian.color()));
        check(!PoliceRoleCategory.isPolice(barbarian), "not a police role");
        check(BarbarianRules.isBarbarian(barbarian), "the Barbarian is the Barbarian");
        for (Role other : List.of(WatheRoles.CIVILIAN, WatheRoles.KILLER, WatheRoles.VIGILANTE,
                SparkDlcRoles.loneWalker(), SparkDlcRoles.catKiller(), SparkDlcRoles.maidSakuya())) {
            check(!BarbarianRules.isBarbarian(other), other.identifier() + " is no Barbarian");
        }
        check(!BarbarianRules.isBarbarian(null), "no role is no Barbarian");
        check(SparkDlcDeathReasons.BARBARIAN_KNIFE.equals(Identifier.of("sparkdlc", "barbarian_knife"))
                        && SparkDlcDeathReasons.BARBARIAN_BERSERK_END.equals(Identifier.of("sparkdlc", "barbarian_berserk_end")),
                "the two death reasons");
        check(SparkTraitsApi.isTerminalDeathReason(SparkDlcDeathReasons.BARBARIAN_BERSERK_END)
                        && !SparkTraitsApi.isTerminalDeathReason(SparkDlcDeathReasons.BARBARIAN_KNIFE),
                "the form's end is trait-terminal, the blade's stab is not");
        context.complete();
    }

    /**
     * The pure decision of the wild guard: every condition is needed. / 野性抵挡的纯判定：每个条件都不可少。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = BATCH)
    public void theWildGuardNeedsEveryCondition(TestContext context) {
        int price = BarbarianRules.BERSERK_COINS;
        check(price == 150 && BarbarianRules.BERSERK_TICKS == 600 && BarbarianRules.BERSERK_SPEED_AMPLIFIER == 4,
                "150 coins, 30 s, Speed V");
        check(BarbarianProtection.stops(true, true, true, false, false, false, false, price), "all met: stopped");
        check(BarbarianProtection.stops(true, true, true, false, false, false, false, price + 500), "more coins too");
        check(!BarbarianProtection.stops(false, true, true, false, false, false, false, price), "no round");
        check(!BarbarianProtection.stops(true, false, true, false, false, false, false, price), "victim not alive");
        check(!BarbarianProtection.stops(true, true, false, false, false, false, false, price), "no attacker of another faction");
        check(!BarbarianProtection.stops(true, true, true, true, false, false, false, price), "forced");
        check(!BarbarianProtection.stops(true, true, true, false, true, false, false, price), "terminal reason");
        check(!BarbarianProtection.stops(true, true, true, false, false, true, false, price), "bleed-out");
        check(!BarbarianProtection.stops(true, true, true, false, false, false, true, price), "already in the form");
        check(!BarbarianProtection.stops(true, true, true, false, false, false, false, price - 1), "149 coins");
        context.complete();
    }

    // ---- Guns / 枪械 ----

    /**
     * A Barbarian walking over a dropped revolver leaves it; a Civilian picks it up; a creative Barbarian does too;
     * a dropped non-gun is picked up by the Barbarian.
     * 野人走过掉落的左轮不会捡起；平民会捡起；创造模式的野人也会；野人照常捡起掉落的非枪械物品。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = BATCH)
    public void aBarbarianLeavesGunsOnTheGround(TestContext context) {
        try (Table table = new Table(context, "gun")) {
            ServerPlayerEntity barbarian = table.join("barb", SparkDlcRoles.barbarian(), new BlockPos(1, 2, 1), EAST, null);
            ServerPlayerEntity civilian = table.join("civ", WatheRoles.CIVILIAN, new BlockPos(3, 2, 1), EAST, null);
            ServerPlayerEntity creative = table.join("crea", SparkDlcRoles.barbarian(), new BlockPos(5, 2, 1), EAST, null);
            table.begin(false);
            ItemStack gun = new ItemStack(WatheItems.REVOLVER);
            check(BarbarianGunRules.blocksPickup(barbarian, gun), "the rule refuses the Barbarian's pickup");
            check(!BarbarianGunRules.blocksPickup(civilian, gun), "the rule lets a Civilian pick it up");
            check(!BarbarianGunRules.blocksPickup(barbarian, new ItemStack(Items.APPLE)), "an apple is no gun");

            ItemEntity dropped = drop(table.world, barbarian, gun.copy());
            dropped.onPlayerCollision(barbarian);
            check(count(barbarian, WatheItems.REVOLVER) == 0 && !dropped.getStack().isEmpty(),
                    "the revolver stays on the ground under a Barbarian");
            dropped.discard();

            ItemEntity apple = drop(table.world, barbarian, new ItemStack(Items.APPLE));
            apple.onPlayerCollision(barbarian);
            check(count(barbarian, Items.APPLE) == 1, "a Barbarian picks an apple up");

            ItemEntity forCivilian = drop(table.world, civilian, gun.copy());
            forCivilian.onPlayerCollision(civilian);
            check(count(civilian, WatheItems.REVOLVER) == 1, "a Civilian picks the revolver up");

            creative.changeGameMode(GameMode.CREATIVE);
            check(!BarbarianGunRules.blocksPickup(creative, gun), "a creative Barbarian is exempt");
            ItemEntity forCreative = drop(table.world, creative, gun.copy());
            forCreative.onPlayerCollision(creative);
            check(count(creative, WatheItems.REVOLVER) == 1, "a creative Barbarian picks the revolver up");
            creative.changeGameMode(GameMode.SURVIVAL);
        }
        context.complete();
    }

    // ---- The wild guard and the form / 野性抵挡与形态 ----

    /**
     * Both modes: a Killer's knife attack on a Barbarian holding 150 coins is stopped; the Barbarian lives, keeps the
     * coins and is in the form (Wathe psycho for 30 s without armour, the blade in the main hand, Speed V, told so).
     * The next attack is not stopped; in classic mode it kills with the knife's cause, and the death clears the form.
     * 两种模式：杀手对持有 150 金币的野人的小刀攻击被挡下；野人存活、金币不变并进入形态（30 秒没有护甲的 Wathe 疯魔、主手持利刃、
     * 速度 V、收到提示）。下一次攻击不再被挡下；原模式下它以小刀的死因致死，死亡会清除形态。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = BATCH)
    public void aKillersAttackStartsTheFormOnceInBothModes(TestContext context) {
        for (boolean health : new boolean[]{false, true}) {
            try (Table table = new Table(context, "start_" + health)) {
                List<String> heard = new ArrayList<>();
                ServerPlayerEntity barbarian = table.join("barb", SparkDlcRoles.barbarian(), new BlockPos(1, 2, 1), EAST, heard);
                ServerPlayerEntity killer = table.join("killer", WatheRoles.KILLER, new BlockPos(3, 2, 1), 90.0F, null);
                table.begin(health);
                PlayerShopComponent.KEY.get(barbarian).setBalance(BarbarianRules.BERSERK_COINS);
                String mode = health ? "health mode: " : "classic mode: ";

                AttackOutcome first = knifeAttack(table, barbarian, killer);
                // A blocked attack reads ABSORBED (as Hiro's Return). / 被挡下的攻击记为 ABSORBED（与希罗的回归相同）。
                check(first == AttackOutcome.ABSORBED, mode + "the attack is blocked by the immunity: " + first);
                check(GameFunctions.isPlayerPlayingAndAlive(barbarian), mode + "the Barbarian lives");
                check(PlayerShopComponent.KEY.get(barbarian).getBalance() == BarbarianRules.BERSERK_COINS,
                        mode + "the coins are not spent");
                check(BarbarianBerserkService.inForm(barbarian)
                                && BarbarianComponent.KEY.get(barbarian).berserkEndTick()
                                == table.world.getTime() + BarbarianRules.BERSERK_TICKS
                                && BarbarianComponent.KEY.get(barbarian).isBerserk(),
                        mode + "the form runs for 30 s");
                PlayerPsychoComponent psycho = PlayerPsychoComponent.KEY.get(barbarian);
                check(psycho.getPsychoTicks() == BarbarianRules.BERSERK_TICKS && psycho.getArmour() == 0,
                        mode + "Wathe psycho for 30 s, no armour: " + psycho.getPsychoTicks() + " / " + psycho.getArmour());
                check(BarbarianKnifeItem.isBlade(barbarian.getMainHandStack())
                                && count(barbarian, SparkDlcItems.barbarianKnife()) == 1
                                && count(barbarian, WatheItems.BAT) == 0,
                        mode + "one blade in the main hand and no bat");
                StatusEffectInstance speed = barbarian.getStatusEffect(StatusEffects.SPEED);
                check(speed != null && speed.getAmplifier() == 4 && !speed.shouldShowParticles() && speed.shouldShowIcon(),
                        mode + "Speed V without particles: " + speed);
                check(heard.contains(BERSERK_KEY), mode + "the Barbarian is told: " + heard);

                AttackOutcome second = knifeAttack(table, barbarian, killer);
                check(second != AttackOutcome.VOIDED && second != AttackOutcome.ABSORBED,
                        mode + "the second attack is not stopped: " + second);
                if (!health) {
                    check(table.game.isPlayerDead(barbarian.getUuid()), mode + "the second attack kills");
                    checkCause(barbarian, GameConstants.DeathReasons.KNIFE, killer, mode + "the second attack");
                    check(!BarbarianBerserkService.inForm(barbarian) && psycho.getPsychoTicks() == 0
                                    && count(barbarian, SparkDlcItems.barbarianKnife()) == 0
                                    && barbarian.getStatusEffect(StatusEffects.SPEED) == null,
                            mode + "the death clears the form, the blade and the Speed");
                    // The end of the tick settles nothing more: one death. / 刻末不再结算任何东西：只有一次死亡。
                    tickService(table.world.getServer());
                    check(corpses(table, barbarian) == 1 && !heard.contains(BERSERK_END_KEY),
                            mode + "the real death is the only one: " + corpses(table, barbarian));
                }
            }
        }
        context.complete();
    }

    /**
     * Owner 2026-12-16: the attacker need not be a killer, only of another faction. A neutral's (the Lone Walker's)
     * knife attack on a Barbarian holding 150 coins is stopped and starts the form.
     * 所有者 2026-12-16：攻击者不必是杀手，只需阵营不同。中立（孤行者）对持有 150 金币的野人的小刀攻击被挡下并开始形态。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = BATCH)
    public void aNeutralsAttackStartsTheForm(TestContext context) {
        try (Table table = new Table(context, "neutral")) {
            ServerPlayerEntity barbarian = table.join("barb", SparkDlcRoles.barbarian(), new BlockPos(1, 2, 1), EAST, null);
            ServerPlayerEntity neutral = table.join("neutral", SparkDlcRoles.loneWalker(), new BlockPos(3, 2, 1), 90.0F, null);
            table.begin(false);
            PlayerShopComponent.KEY.get(barbarian).setBalance(BarbarianRules.BERSERK_COINS);
            check(FactionIds.NEUTRAL.equals(SparkFactionApi.resolveEffectiveFaction(neutral, table.game)),
                    "the attacker is a neutral");

            AttackOutcome outcome = knifeAttack(table, barbarian, neutral);
            check(outcome == AttackOutcome.ABSORBED, "the neutral's attack is blocked: " + outcome);
            check(GameFunctions.isPlayerPlayingAndAlive(barbarian) && BarbarianBerserkService.inForm(barbarian),
                    "the Barbarian lives and is in the form");
        }
        context.complete();
    }

    /**
     * Not stopped, and no form: 149 coins; a Civilian's attack (the same faction); a Killer's forced kill; a kill
     * nobody answers for.
     * 不被挡下，也没有形态：149 金币；平民的攻击（同阵营）；杀手的强制击杀；无人负责的击杀。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = BATCH)
    public void otherAttacksKillTheBarbarian(TestContext context) {
        for (int scenario = 0; scenario < 4; scenario++) {
            try (Table table = new Table(context, "other_" + scenario)) {
                ServerPlayerEntity barbarian = table.join("barb", SparkDlcRoles.barbarian(), new BlockPos(1, 2, 1), EAST, null);
                ServerPlayerEntity killer = table.join("killer", WatheRoles.KILLER, new BlockPos(3, 2, 1), 90.0F, null);
                ServerPlayerEntity civilian = table.join("civ", WatheRoles.CIVILIAN, new BlockPos(1, 2, 3), EAST, null);
                table.begin(false);
                PlayerShopComponent.KEY.get(barbarian).setBalance(scenario == 0 ? BarbarianRules.BERSERK_COINS - 1
                        : BarbarianRules.BERSERK_COINS);
                String what;
                switch (scenario) {
                    case 0 -> {
                        what = "149 coins";
                        GameFunctions.killPlayer(barbarian, true, killer, GameConstants.DeathReasons.KNIFE);
                    }
                    case 1 -> {
                        what = "a same-faction Civilian's attack";
                        GameFunctions.killPlayer(barbarian, true, civilian, GameConstants.DeathReasons.GUN);
                    }
                    case 2 -> {
                        what = "a forced kill";
                        GameFunctions.killPlayer(barbarian, true, killer, GameConstants.DeathReasons.KNIFE, true);
                    }
                    default -> {
                        what = "a kill nobody answers for";
                        GameFunctions.killPlayer(barbarian, true, null, GameConstants.DeathReasons.FELL_OUT_OF_TRAIN);
                    }
                }
                check(table.game.isPlayerDead(barbarian.getUuid()), what + " kills the Barbarian");
                check(!BarbarianBerserkService.inForm(barbarian)
                                && PlayerPsychoComponent.KEY.get(barbarian).getPsychoTicks() == 0
                                && count(barbarian, SparkDlcItems.barbarianKnife()) == 0,
                        what + " starts no form");
            }
        }
        context.complete();
    }

    /**
     * A Killer's attack on another role holding 150 coins lands as ever: the guard is the Barbarian's alone.
     * 杀手对持有 150 金币的其他职业的攻击照常落地：抵挡只属于野人。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = BATCH)
    public void otherRolesHaveNoWildGuard(TestContext context) {
        int n = 0;
        for (Role role : List.of(WatheRoles.CIVILIAN, WatheRoles.VIGILANTE, SparkDlcRoles.loneWalker())) {
            try (Table table = new Table(context, "norole_" + n++)) {
                ServerPlayerEntity victim = table.join("victim", role, new BlockPos(1, 2, 1), EAST, null);
                ServerPlayerEntity killer = table.join("killer", WatheRoles.KILLER, new BlockPos(3, 2, 1), 90.0F, null);
                table.begin(false);
                PlayerShopComponent.KEY.get(victim).setBalance(500);
                GameFunctions.killPlayer(victim, true, killer, GameConstants.DeathReasons.KNIFE);
                check(table.game.isPlayerDead(victim.getUuid()) && !BarbarianBerserkService.inForm(victim),
                        role.identifier() + " dies of the Killer's knife and has no form");
            }
        }
        context.complete();
    }

    /**
     * With a full hotbar the blade takes the selected slot and the stack that was there moves to the hidden main
     * inventory; nothing is lost. When the form is cleared the blade goes and the stack stays.
     * 快捷栏已满时利刃占用当前选中格，原来的物品移入隐藏的主背包；什么都不会丢失。形态被清除时利刃消失，那件物品仍在。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = BATCH)
    public void aFullHotbarKeepsTheDisplacedStack(TestContext context) {
        try (Table table = new Table(context, "full")) {
            ServerPlayerEntity barbarian = table.join("barb", SparkDlcRoles.barbarian(), new BlockPos(1, 2, 1), EAST, null);
            ServerPlayerEntity killer = table.join("killer", WatheRoles.KILLER, new BlockPos(3, 2, 1), 90.0F, null);
            table.begin(false);
            PlayerShopComponent.KEY.get(barbarian).setBalance(BarbarianRules.BERSERK_COINS);
            PlayerInventory inventory = barbarian.getInventory();
            for (int slot = 0; slot < PlayerInventory.getHotbarSize(); slot++) {
                inventory.setStack(slot, new ItemStack(slot == 4 ? Items.GOLDEN_APPLE : Items.APPLE));
            }
            inventory.selectedSlot = 4;
            GameFunctions.killPlayer(barbarian, true, killer, GameConstants.DeathReasons.KNIFE);
            check(BarbarianBerserkService.inForm(barbarian) && inventory.selectedSlot == 4
                    && BarbarianKnifeItem.isBlade(inventory.getStack(4)), "the blade is in the selected slot");
            check(count(barbarian, Items.GOLDEN_APPLE) == 1 && count(barbarian, Items.APPLE) == 8
                            && inventory.getStack(PlayerInventory.getHotbarSize()).isOf(Items.GOLDEN_APPLE),
                    "the displaced stack is kept in the main inventory");

            // A screen moved the blade within the hotbar: the end of the tick selects its slot again.
            // 界面操作把利刃在快捷栏内移走：刻末重新选中它所在的格。
            ItemStack blade = inventory.getStack(4);
            inventory.setStack(4, inventory.getStack(7));
            inventory.setStack(7, blade);
            barbarian.removeStatusEffect(StatusEffects.SPEED);
            tickService(table.world.getServer());
            check(inventory.selectedSlot == 7 && BarbarianKnifeItem.isBlade(barbarian.getMainHandStack()),
                    "the blade's slot is selected again: " + inventory.selectedSlot);
            check(barbarian.getStatusEffect(StatusEffects.SPEED) != null, "a removed Speed is renewed");

            // A role change ends the form without a death. / 身份变更不带死亡地结束形态。
            BarbarianBerserkService.clear(barbarian);
            check(!BarbarianBerserkService.inForm(barbarian) && count(barbarian, SparkDlcItems.barbarianKnife()) == 0
                            && PlayerPsychoComponent.KEY.get(barbarian).getPsychoTicks() == 0
                            && barbarian.getStatusEffect(StatusEffects.SPEED) == null
                            && GameFunctions.isPlayerPlayingAndAlive(barbarian),
                    "clearing ends the psycho, takes the blade and the Speed, and kills nobody");
            check(count(barbarian, Items.GOLDEN_APPLE) == 1 && count(barbarian, Items.APPLE) == 8, "the stacks stay");
            tickService(table.world.getServer());
            check(GameFunctions.isPlayerPlayingAndAlive(barbarian), "a cleared form does not run out later");
        }
        context.complete();
    }

    /**
     * The form runs out: the Barbarian dies of the berserk-end reason, credited to nobody, exactly once; the blade,
     * the Speed and the component are gone and the end line is shown.
     * 形态到时：野人死于魔了形态结束的死因，不记在任何人名下，且只有一次；利刃、速度与组件状态都清除，并显示结束提示。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = BATCH)
    public void theFormRunningOutKillsOnce(TestContext context) {
        for (boolean health : new boolean[]{false, true}) {
            try (Table table = new Table(context, "end_" + health)) {
                List<String> heard = new ArrayList<>();
                ServerPlayerEntity barbarian = table.join("barb", SparkDlcRoles.barbarian(), new BlockPos(1, 2, 1), EAST, heard);
                ServerPlayerEntity killer = table.join("killer", WatheRoles.KILLER, new BlockPos(3, 2, 1), 90.0F, null);
                table.begin(health);
                PlayerShopComponent.KEY.get(barbarian).setBalance(BarbarianRules.BERSERK_COINS);
                knifeAttack(table, barbarian, killer);
                check(BarbarianBerserkService.inForm(barbarian), "the form runs");
                PlayerPsychoComponent psycho = PlayerPsychoComponent.KEY.get(barbarian);

                // While the psycho runs the end of the tick kills nobody. / 疯魔进行中时刻末不杀任何人。
                tickService(table.world.getServer());
                check(GameFunctions.isPlayerPlayingAndAlive(barbarian), "alive while the form runs");

                // Wathe's own tick runs the timer out. / 由 Wathe 自己的刻把计时走完。
                psycho.setPsychoTicks(1);
                psycho.serverTick();
                check(psycho.getPsychoTicks() == 0 && GameFunctions.isPlayerPlayingAndAlive(barbarian),
                        "the psycho is over; the death waits for the end of the tick");
                tickService(table.world.getServer());
                check(table.game.isPlayerDead(barbarian.getUuid()), "the form's end kills the Barbarian");
                DeathCause cause = DeathCause.last(barbarian);
                check(cause != null && SparkDlcDeathReasons.BARBARIAN_BERSERK_END.equals(cause.rawReason())
                        && cause.attacker() == null, "the death is the form's own, credited to nobody: " + cause);
                check(!BarbarianBerserkService.inForm(barbarian) && count(barbarian, SparkDlcItems.barbarianKnife()) == 0
                        && barbarian.getStatusEffect(StatusEffects.SPEED) == null, "the form is cleared");
                check(heard.contains(BERSERK_END_KEY), "the end line is shown: " + heard);
                tickService(table.world.getServer());
                tickService(table.world.getServer());
                check(corpses(table, barbarian) == 1, "one death: " + corpses(table, barbarian));
            }
        }
        context.complete();
    }

    // ---- The Barbarian Blade, an item of no role / 野人利刃，不属于任何职业的物品 ----

    /**
     * Iron rule: a plain Civilian, in no form, stabs a Killer with the blade. Classic mode: the Killer dies of the
     * blade's own reason, credited to the Civilian. Health mode: a knife stab's 70 body points, the Killer lives.
     * Either way the blade is on its 6 s cooldown, and a stab during the cooldown does nothing.
     * 铁令：不在任何形态中的普通平民用利刃刺杀手。原模式：杀手死于利刃自己的死因，记在平民名下。血量模式：一次刀刺的 70 点部位
     * 伤害，杀手存活。两种模式下利刃都进入 6 秒冷却，冷却中的刺击无效。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = BATCH)
    public void anyHolderStabsWithTheBlade(TestContext context) {
        for (boolean health : new boolean[]{false, true}) {
            try (Table table = new Table(context, "blade_" + health)) {
                ServerPlayerEntity holder = table.join("holder", WatheRoles.CIVILIAN, new BlockPos(1, 2, 1), EAST, null);
                ServerPlayerEntity victim = table.join("victim", WatheRoles.KILLER, new BlockPos(3, 2, 1), 90.0F, null);
                ItemStack blade = new ItemStack(SparkDlcItems.barbarianKnife());
                holder.setStackInHand(Hand.MAIN_HAND, blade);
                check(blade.getMaxCount() == 1 && !blade.isDamageable(), "one per stack, no durability");
                check(BarbarianKnifeService.PROFILE.matches(blade)
                                && !BarbarianKnifeService.PROFILE.matches(new ItemStack(WatheItems.KNIFE)),
                        "the blade profile matches the blade and not the Wathe knife");
                table.begin(health);
                String mode = health ? "health mode: " : "classic mode: ";
                BodyHealthComponent body = BodyHealthComponent.KEY.get(victim);
                if (health) {
                    // Room for one stab on any part. / 让任何部位都容得下一刺。
                    body.scaleMaxAndFill(3.0);
                }
                int before = body.totalHealth();
                int max = blade.getMaxUseTime(holder);

                // A bare packet, and a release that is too short, do nothing. / 单独的数据包与过短的松手都无效。
                BarbarianKnifeService.use(holder, victim.getId());
                blade.onStoppedUsing(table.world, holder, max - 2);
                BarbarianKnifeService.use(holder, victim.getId());
                check(!table.game.isPlayerDead(victim.getUuid()) && body.totalHealth() == before
                                && !holder.getItemCooldownManager().isCoolingDown(blade.getItem()),
                        mode + "no stab without the full charge");
                check(!BarbarianKnifeService.chargedAtRelease(BarbarianRules.KNIFE_CHARGE_TICKS - 3)
                                && BarbarianKnifeService.chargedAtRelease(BarbarianRules.KNIFE_CHARGE_TICKS - 2)
                                && BarbarianKnifeService.chargedAtRelease(BarbarianRules.KNIFE_CHARGE_TICKS),
                        "the charge is 8 ticks with the release tolerance");

                blade.onStoppedUsing(table.world, holder, max - BarbarianRules.KNIFE_CHARGE_TICKS);
                BarbarianKnifeService.use(holder, victim.getId());
                check(holder.getItemCooldownManager().isCoolingDown(blade.getItem()),
                        mode + "the stab leaves the cooldown on the blade");
                float progress = holder.getItemCooldownManager().getCooldownProgress(blade.getItem(), 0.0F);
                check(progress > 0.98F && BarbarianRules.KNIFE_COOLDOWN_TICKS == 120,
                        mode + "a fresh 6 s cooldown: " + progress);
                if (health) {
                    check(!table.game.isPlayerDead(victim.getUuid()), mode + "the stab wounds, the Killer lives");
                    int lost = before - body.totalHealth();
                    check(lost == BodyDamageRules.fromVanilla(BladeRules.KNIFE_STAB_DAMAGE),
                            mode + "a knife stab's 70 body points, not " + lost);
                    // In the cooldown a charged release stabs nothing. / 冷却中蓄满的松手也刺不出。
                    blade.onStoppedUsing(table.world, holder, max - BarbarianRules.KNIFE_CHARGE_TICKS);
                    BarbarianKnifeService.use(holder, victim.getId());
                    check(before - body.totalHealth() == lost, mode + "no stab during the cooldown");
                } else {
                    check(table.game.isPlayerDead(victim.getUuid()), mode + "the stab kills the Killer");
                    checkCause(victim, SparkDlcDeathReasons.BARBARIAN_KNIFE, holder, mode + "the stab");
                    check(GameFunctions.isPlayerPlayingAndAlive(holder), mode + "no penalty for the holder");
                }
                check(count(holder, SparkDlcItems.barbarianKnife()) == 1, mode + "the blade is not used up");
            }
        }
        context.complete();
    }

    /**
     * The blade cannot be dropped, is deleted when its holder dies and at the round end, for a holder of any role.
     * 利刃不可丢弃，持有者死亡时与回合结束时删除，对任何职业的持有者都一样。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = BATCH)
    public void theBladeIsBoundToItsHolderAndDeleted(TestContext context) {
        try (Table table = new Table(context, "bound")) {
            ServerPlayerEntity holder = table.join("holder", WatheRoles.CIVILIAN, new BlockPos(1, 2, 1), EAST, null);
            ServerPlayerEntity other = table.join("other", WatheRoles.VIGILANTE, new BlockPos(5, 2, 1), EAST, null);
            ServerPlayerEntity killer = table.join("killer", WatheRoles.KILLER, new BlockPos(3, 2, 3), 90.0F, null);
            table.begin(false);
            holder.setStackInHand(Hand.MAIN_HAND, new ItemStack(SparkDlcItems.barbarianKnife()));
            other.getInventory().setStack(12, new ItemStack(SparkDlcItems.barbarianKnife()));

            ItemStack taken = holder.getInventory().removeStack(holder.getInventory().selectedSlot);
            ItemEntity dropped = holder.dropItem(taken, false, true);
            check(dropped == null && count(holder, SparkDlcItems.barbarianKnife()) == 1,
                    "a refused drop puts the blade back: " + count(holder, SparkDlcItems.barbarianKnife()));

            GameFunctions.killPlayer(holder, true, killer, GameConstants.DeathReasons.KNIFE);
            check(table.game.isPlayerDead(holder.getUuid()) && count(holder, SparkDlcItems.barbarianKnife()) == 0,
                    "the dead holder's blade is deleted");
            check(count(other, SparkDlcItems.barbarianKnife()) == 1, "a living holder keeps the blade");

            // The round-end listener's body, for one player. / 回合结束监听器对一名玩家执行的主体。
            invokeStatic(BarbarianKnifeService.class, "removeBlades", new Class<?>[]{ServerPlayerEntity.class}, other);
            check(count(other, SparkDlcItems.barbarianKnife()) == 0, "the round end deletes the blade");
        }
        context.complete();
    }

    // ---- Helpers / 辅助 ----

    /** A Killer's knife attack as one attack of the protocol, in either mode. / 杀手的一次小刀攻击，作为协议中的一次攻击，两种模式通用。 */
    private static AttackOutcome knifeAttack(Table table, ServerPlayerEntity victim, ServerPlayerEntity attacker) {
        BodyHit hit = BodyHit.of(victim, table.world.getDamageSources().playerAttack(attacker), attacker,
                        GameConstants.DeathReasons.KNIFE)
                .on(EnumSet.of(BodyPart.CHEST), PROBE_DAMAGE)
                .build();
        return Attacks.strike(hit, () -> GameFunctions.killPlayer(victim, true, attacker,
                GameConstants.DeathReasons.KNIFE));
    }

    /** The form service's end-of-tick step (package-private in production). / 形态服务的刻末步骤（生产代码中为包私有）。 */
    private static void tickService(MinecraftServer server) {
        invokeStatic(BarbarianBerserkService.class, "tick", new Class<?>[]{MinecraftServer.class}, server);
    }

    private static ItemEntity drop(ServerWorld world, ServerPlayerEntity at, ItemStack stack) {
        return new ItemEntity(world, at.getX(), at.getY(), at.getZ(), stack);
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

    /**
     * A package-private listener body of a service; reflection, since production keeps it package-private and the
     * rules forbid a test-only accessor. / 服务包私有的监听器主体；生产代码保持其包私有，规则又禁止只为测试添加访问器，因此通过
     * 反射调用。
     */
    private static void invokeStatic(Class<?> owner, String name, Class<?>[] types, Object... args) {
        try {
            Method method = owner.getDeclaredMethod(name, types);
            method.setAccessible(true);
            method.invoke(null, args);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(owner.getSimpleName() + "." + name + " failed or is gone; update this test", e);
        }
    }

    /**
     * One faked round and its players. Everything it changes is put back in {@link #close}.
     * 一场伪造的对局及其玩家。它改动的一切都在 {@link #close} 中恢复。
     */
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
        private final Map<UUID, ServerPlayerEntity> online;
        private final List<ServerPlayerEntity> players = new ArrayList<>();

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
            // See BodyDamageGameTest.Round: a test may start inside the fade of Wathe's own stop at server start.
            // 见 BodyDamageGameTest.Round：测试可能在服务器启动时 Wathe 自身停止的淡出期间开始。
            if (statusBefore == GameWorldComponent.GameStatus.STOPPING && game.getRoles().isEmpty()) {
                game.setGameStatus(GameWorldComponent.GameStatus.INACTIVE);
            }
            check(!game.isRunning(), "no round runs when a test starts: " + statusBefore);
        }

        /**
         * A new online survival player with {@code role}, its feet at {@code pos} of the test, looking along
         * {@code yaw}; {@code heard} collects the translation keys of what it is told.
         * 一名身份为 {@code role} 的新在线生存模式玩家，脚位于测试中的 {@code pos}，朝向 {@code yaw}；{@code heard} 收集其收到的
         * 文本的翻译键。
         */
        ServerPlayerEntity join(String who, Role role, BlockPos pos, float yaw, @Nullable List<String> heard) {
            UUID uuid = UUID.nameUUIDFromBytes(("sparkdlc-gametest-barbarian-" + name + "-" + who)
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
            for (ServerPlayerEntity player : players) {
                ResetPlayer.EVENT.invoker().onReset(player);
            }
            if (game.getGameStatus() != statusBefore) {
                game.setGameStatus(statusBefore);
            }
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

    /** Sends nothing; keeps the translation key of every chat or action-bar line. / 不发送；记下每条文本的翻译键。 */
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
