package dev.caecorthus.sparkdlc.gametest;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.SparkDlcDeathReasons;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.caecorthus.sparkdlc.command.settings.GameSettingsCommandRules;
import dev.caecorthus.sparkdlc.command.settings.RoleListCategories;
import dev.caecorthus.sparkdlc.faction.api.FactionIds;
import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.caecorthus.sparkdlc.health.BodyHealthComponent;
import dev.caecorthus.sparkdlc.health.HealthModeComponent;
import dev.caecorthus.sparkdlc.item.apprenticewand.ApprenticeWandFields;
import dev.caecorthus.sparkdlc.item.apprenticewand.ApprenticeWandRules;
import dev.caecorthus.sparkdlc.item.apprenticewand.ApprenticeWandSpellRules;
import dev.caecorthus.sparkdlc.item.apprenticewand.ApprenticeWandState;
import dev.caecorthus.sparkdlc.item.apprenticewand.ApprenticeWands;
import dev.caecorthus.sparkdlc.item.apprenticewand.WandSpell;
import dev.caecorthus.sparkdlc.item.firepoker.FirePokerFallAttributionService;
import dev.caecorthus.sparkdlc.mixin.wathe.GameWorldComponentAccessor;
import dev.caecorthus.sparkdlc.role.civilian.magicapprentice.MagicApprenticeLoadoutService;
import dev.caecorthus.sparkdlc.role.civilian.magicapprentice.MagicApprenticeRules;
import dev.caecorthus.sparkdlc.role.civilian.magicapprentice.MagicApprenticeShopRules;
import dev.caecorthus.sparkdlc.trait.api.TraitAssignmentReason;
import dev.caecorthus.sparkdlc.trait.civilian.CivilianTraits;
import dev.caecorthus.sparkdlc.trait.civilian.depression.DepressionTraitService;
import dev.caecorthus.sparkdlc.trait.component.TraitPlayerComponent;
import dev.caecorthus.sparkdlc.util.ExactItemCooldowns;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.api.event.KillPlayer;
import dev.doctor4t.wathe.api.event.RoleAssigned;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerPoisonComponent;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import dev.doctor4t.wathe.entity.PlayerBodyEntity;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.index.WatheItems;
import dev.doctor4t.wathe.util.ShopEntry;
import dev.doctor4t.wathe.util.ShopUtils;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.block.Blocks;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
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
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.TypedActionResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.level.ServerWorldProperties;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * The Apprentice Wand works for whoever holds it (owner 2026-12-01: a standalone item is never bound to a role) and
 * the Magic Apprentice keeps what belongs to the role. A Civilian and a Killer charge and release a wand at a player
 * in front: the Fireball kills (health mode off and on), spends 5 mana and starts the 12 s cooldown; too little mana
 * does nothing; a ray that misses still spends, a gust at nobody does not; the Frostball slows and does not kill;
 * Poison goes through a wall the Fireball stops at; a holder's death turns every wand into a dropped revolver; mana
 * regenerates +15 on the 30 s beat up to 100 while a living participant carries it. Friendly fire (2026-12-11,
 * StarRailExpress's 小脑): a holder of the civilian side whose wand kills a player of the civilian side (the Fireball,
 * the Fire field, the Poison running out, a gust off the train) dies of {@code wathe:shot_innocent}; a Killer holder,
 * a Killer victim, a hit a shield took, a poison somebody else replaced and a fall the wand did not cause punish
 * nobody. The role's own parts: the spell
 * shop unlocks the bit on the buyer's wand and charges coins (no wand: refused, nothing charged, and no other role
 * sees the entries), the starter wand comes once at round start and on a mid-round assignment, and
 * {@code listRoles} puts the role in its own crossover section.
 *
 * <p>The harness is that of {@code AnyHolderFiveItemsGameTest}: real server players that never join, put into the
 * world and listed as online for the test's span; each test runs in one server task and a {@code finally} puts every
 * global back. A cast is driven as a player's: the wand's own {@code use} starts the charge, the use time left is
 * wound forward by the charge (the field a client's held ticks would count down) and {@code stopUsingItem} releases.</p>
 *
 * 见习法杖谁持有谁能用（所有者 2026-12-01：单独作为物品的东西永远不绑定角色），而属于魔法学徒职业的部分仍归职业。平民与杀手
 * 对准面前的玩家蓄力并松开：火球术击杀（血量模式关闭与开启），花费 5 点魔力并进入 12 秒冷却；魔力不够什么都不发生；射线未命中
 * 也会花费，气流没对着任何人则不花费；冰球术减速且不致死；毒术能穿过挡住火球术的墙；持有者死亡时每根法杖都变成一把掉落的左轮；
 * 存活参与者携带时魔力每 30 秒节拍 +15，封顶 100。误杀惩罚（2026-12-11，即 StarRailExpress 的小脑）：平民一方的持有者用法杖
 * 杀死平民一方的玩家（火球术、火焰域、毒术毒发、气流推下车）时死于 {@code wathe:shot_innocent}；杀手持有者、杀手受害者、被护盾
 * 接下的一击、被别人替换的毒以及不是法杖造成的坠落都不惩罚任何人。职业自身的部分：法术商店在购买者的法杖上解锁该位并扣金币（没有法杖：拒绝且
 * 不扣钱，其他职业看不到这些条目）；开局与局中分配时各发一根开局法杖且只发一根；{@code listRoles} 把该职业列在独立的联动分区。
 *
 * <p>测试支架沿用 {@code AnyHolderFiveItemsGameTest}：从未加入的真实服务端玩家，被放入世界并在测试期间列为在线；每个测试在一个
 * 服务器任务中运行，并在 {@code finally} 中恢复所有全局状态。施法按玩家的方式驱动：法杖自身的 {@code use} 开始蓄力，把剩余使用
 * 时间按蓄力时长向前拨（即客户端按住时会递减的字段），再由 {@code stopUsingItem} 松手。</p>
 */
public final class ApprenticeWandGameTest implements FabricGameTest {
    private static final String NOT_ENOUGH_MANA = "message.sparkdlc.apprentice_wand.not_enough_mana";
    private static final String NOBODY_IN_RANGE = "message.sparkdlc.apprentice_wand.nobody_in_range";
    private static final String CROSSOVER_HEADER = "commands.sparkdlc.listroles.crossover.starrail";
    /** Every death Wathe committed while a {@link Stage} was open. / {@link Stage} 打开期间 Wathe 落定的每一次死亡。 */
    private static final List<Kill> KILLS = new ArrayList<>();
    private static boolean listening;
    private static boolean recording;

    private record Kill(ServerPlayerEntity victim, @Nullable ServerPlayerEntity killer, Identifier reason) {
    }

    // ---- Fireball, any holder / 火球术，任何持有者 ----

    /** Health mode off: a Civilian's and a Killer's Fireball kill outright. / 血量模式关闭：平民与杀手的火球术直接击杀。 */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aCivilianAndAKillerCastTheFireballInClassicMode(TestContext context) {
        fireballByOtherRoles(context, false);
    }

    /** Health mode on: the Fireball is still an outright kill. / 血量模式开启：火球术仍然直接击杀。 */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aCivilianAndAKillerCastTheFireballInHealthMode(TestContext context) {
        fireballByOtherRoles(context, true);
    }

    private static void fireballByOtherRoles(TestContext context, boolean healthMode) {
        Stage stage = new Stage(context, healthMode);
        try {
            for (Role role : List.of(WatheRoles.CIVILIAN, WatheRoles.KILLER)) {
                String tag = role == WatheRoles.CIVILIAN ? "civ" : "kil";
                // Each pair on its own line, so the first pair never stands in the second one's ray.
                // 每一对站在各自的线上，第一对永远不会挡在第二对的射线上。
                double south = role == WatheRoles.CIVILIAN ? -2.0 : 2.0;
                ServerPlayerEntity caster = stage.join("fb_" + tag + "_caster" + (healthMode ? "_h" : ""), role, -2.0,
                        south, null);
                ServerPlayerEntity target = stage.join("fb_" + tag + "_target" + (healthMode ? "_h" : ""),
                        WatheRoles.CIVILIAN, 2.0, south, null);
                check(!MagicApprenticeRules.isMagicApprentice(stage.game.getRole(caster)), "the caster is no Magic Apprentice");
                ItemStack wand = new ItemStack(SparkDlcItems.apprenticeWand());
                hold(caster, wand);
                aimEast(caster);
                check(ApprenticeWands.state(wand).equals(ApprenticeWandState.INITIAL)
                        && ApprenticeWands.state(wand).selectedSpell() == WandSpell.FIREBALL, "a fresh wand holds the Fireball");

                // Released before the 0.3 s charge: nothing. / 未蓄满 0.3 秒就松手：什么都不发生。
                release(caster, ApprenticeWandRules.CHARGE_TICKS - 1);
                check(GameFunctions.isPlayerPlayingAndAlive(target) && mana(wand) == ApprenticeWandRules.MAX_MANA
                        && !coolingDown(caster), role.identifier() + ": an early release casts nothing");

                KILLS.clear();
                release(caster, ApprenticeWandRules.CHARGE_TICKS);
                check(stage.game.isPlayerDead(target.getUuid()), role.identifier() + "'s Fireball kills the target"
                        + (healthMode ? " in health mode" : " in classic mode"));
                check(!KILLS.isEmpty() && KILLS.get(0).victim() == target && KILLS.get(0).killer() == caster
                                && SparkDlcDeathReasons.APPRENTICE_FIREBALL.equals(KILLS.get(0).reason()),
                        "as the caster's kill with the Fireball's reason: " + KILLS);
                if (role == WatheRoles.CIVILIAN) {
                    // Friendly fire (2026-12-11): the civilian-side caster pays for the civilian-side target right
                    // after it, with Wathe's shot_innocent and no killer. The wand died with its holder (a revolver
                    // lies there instead), so its mana and cooldown are nobody's to read any more.
                    // 误杀惩罚（2026-12-11）：平民一方的施法者紧随平民一方的目标之后偿命，死因为 Wathe 的 shot_innocent、没有凶手。
                    // 法杖随持有者一同结束（原地留下一把左轮），其魔力与冷却已无人可读。
                    check(KILLS.size() == 2 && KILLS.get(1).victim() == caster && KILLS.get(1).killer() == null
                                    && GameConstants.DeathReasons.SHOT_INNOCENT.equals(KILLS.get(1).reason()),
                            "then the Civilian caster dies of shot_innocent, nobody's kill: " + KILLS);
                    check(stage.game.isPlayerDead(caster.getUuid()), "the Civilian caster is dead");
                    check(wands(caster) == 0 && dropped(stage, caster, WatheItems.REVOLVER) == 1
                                    && dropped(stage, caster, SparkDlcItems.apprenticeWand()) == 0,
                            "and the wand became a revolver: " + dropped(stage, caster, WatheItems.REVOLVER));
                } else {
                    check(KILLS.size() == 1 && GameFunctions.isPlayerPlayingAndAlive(caster),
                            "a Killer's Fireball on a Civilian is no friendly fire: " + KILLS);
                    check(mana(wand) == ApprenticeWandRules.MAX_MANA - WandSpell.FIREBALL.manaCost(),
                            "the cast spends 5 mana: " + mana(wand));
                    check(ExactItemCooldowns.remainingTicks(caster, wand.getItem()) == ApprenticeWandRules.COOLDOWN_TICKS,
                            "and starts the 12 s cooldown: " + ExactItemCooldowns.remainingTicks(caster, wand.getItem()));

                    // Cooling down: the wand does not even charge. / 冷却中：法杖连蓄力都不会开始。
                    TypedActionResult<ItemStack> cooling = wand.use(stage.world, caster, Hand.MAIN_HAND);
                    check(!caster.isUsingItem() && !cooling.getResult().isAccepted(), "a cooling wand does not charge");
                    check(wands(caster) == 1, "and the Killer keeps the wand");
                }
                check(stage.game.getRole(caster) == role, "the caster's role is untouched");
                // The next pair starts with no revolver lying about. / 下一对开始时地上没有左轮。
                discardDrops(stage);
            }
        } finally {
            discardDrops(stage);
            stage.restore();
        }
        context.complete();
    }

    // ---- Friendly fire / 误杀惩罚 ----

    /**
     * The Fire field: a player who burns in it for 5 s dies as the living caster's kill, and not a tick earlier. A
     * Civilian caster then dies of {@code shot_innocent} for a Civilian victim; a Killer caster does not.
     * 火焰域：在其中燃烧满 5 秒的玩家死亡，记为存活施法者的击杀，早一刻都不会。受害者是平民时，平民施法者随后死于
     * {@code shot_innocent}；杀手施法者不会。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aCivilianCastersFireFieldKillIsPunishedAndAKillersIsNot(TestContext context) {
        Stage stage = new Stage(context, false);
        try {
            for (Role role : List.of(WatheRoles.CIVILIAN, WatheRoles.KILLER)) {
                boolean civilian = role == WatheRoles.CIVILIAN;
                String tag = civilian ? "civ" : "kil";
                // Each pair on its own line, 4 blocks apart: outside the other pair's 2-block field.
                // 每一对站在各自的线上，相距 4 格：在另一对半径 2 格的领域之外。
                double south = civilian ? -2.0 : 2.0;
                ServerPlayerEntity caster = stage.join("ff_" + tag + "_caster", role, -2.0, south, null);
                ServerPlayerEntity target = stage.join("ff_" + tag + "_target", WatheRoles.CIVILIAN, 2.0, south, null);

                KILLS.clear();
                ItemStack wand = castEast(caster, WandSpell.FIRE_FIELD);
                check(mana(wand) == ApprenticeWandRules.MAX_MANA - WandSpell.FIRE_FIELD.manaCost() && coolingDown(caster),
                        "the Fire field opens at the target's feet for 75 mana: " + mana(wand));

                tickFields(stage, ApprenticeWandRules.FIRE_FIELD_KILL_TICKS - 1);
                check(GameFunctions.isPlayerPlayingAndAlive(target) && GameFunctions.isPlayerPlayingAndAlive(caster)
                        && KILLS.isEmpty(), role.identifier() + ": a tick short of 5 s nobody has died: " + KILLS);
                tickFields(stage, 1);
                check(stage.game.isPlayerDead(target.getUuid()), role.identifier() + "'s Fire field kills at 5 s");
                check(!KILLS.isEmpty() && KILLS.get(0).victim() == target && KILLS.get(0).killer() == caster
                                && SparkDlcDeathReasons.APPRENTICE_FIRE_FIELD.equals(KILLS.get(0).reason()),
                        "as the living caster's kill with the Fire field's reason: " + KILLS);
                if (civilian) {
                    check(KILLS.size() == 2, "the Civilian caster's death follows the victim's: " + KILLS);
                    checkPunished(stage, caster, "a Civilian burnt by a Civilian's Fire field");
                    check(KILLS.get(1).victim() == caster, "the victim first, then the caster: " + KILLS);
                    check(wands(caster) == 0 && dropped(stage, caster, WatheItems.REVOLVER) == 1,
                            "and the dead caster's wand became a revolver");
                } else {
                    check(KILLS.size() == 1 && GameFunctions.isPlayerPlayingAndAlive(caster) && wands(caster) == 1,
                            "a Killer's Fire field on a Civilian is no friendly fire: " + KILLS);
                }
                discardDrops(stage);
            }
        } finally {
            try {
                clearFields(stage);
            } finally {
                discardDrops(stage);
                stage.restore();
            }
        }
        context.complete();
    }

    /**
     * The Poison spell's Wathe poison running out: the target dies of {@code wathe:poison} as the caster's kill. A
     * Civilian caster then dies of {@code shot_innocent} for a Civilian target; a Killer caster does not.
     * 毒术造成的 Wathe 中毒毒发：目标死于 {@code wathe:poison}，记为施法者的击杀。目标是平民时，平民施法者随后死于
     * {@code shot_innocent}；杀手施法者不会。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aCivilianCastersPoisonRunningOutIsPunishedAndAKillersIsNot(TestContext context) {
        Stage stage = new Stage(context, false);
        try {
            for (Role role : List.of(WatheRoles.CIVILIAN, WatheRoles.KILLER)) {
                boolean civilian = role == WatheRoles.CIVILIAN;
                String tag = civilian ? "civ" : "kil";
                double south = civilian ? -2.0 : 2.0;
                ServerPlayerEntity caster = stage.join("po_" + tag + "_caster", role, -2.0, south, null);
                ServerPlayerEntity target = stage.join("po_" + tag + "_target", WatheRoles.CIVILIAN, 2.0, south, null);

                KILLS.clear();
                castEast(caster, WandSpell.POISON);
                PlayerPoisonComponent poison = PlayerPoisonComponent.KEY.get(target);
                check(poison.poisonTicks == ApprenticeWandRules.POISON_TICKS && caster.getUuid().equals(poison.poisoner),
                        role.identifier() + "'s Poison poisons the target: " + poison.poisonTicks);
                check(KILLS.isEmpty() && GameFunctions.isPlayerPlayingAndAlive(caster),
                        "poisoning alone punishes nobody: " + KILLS);

                runOut(poison);
                check(stage.game.isPlayerDead(target.getUuid()), "the poison runs out and kills the target");
                Kill death = deathOf(target);
                check(death.killer() == caster && GameConstants.DeathReasons.POISON.equals(death.reason()),
                        "of wathe:poison, as the caster's kill: " + death);
                if (civilian) {
                    // The punishment is settled inside the victim's KillPlayer.AFTER, so the two deaths are recorded
                    // in either order. / 惩罚在受害者的 KillPlayer.AFTER 之内结算，因此两次死亡的记录顺序不定。
                    check(KILLS.size() == 2, "the target and the Civilian caster die: " + KILLS);
                    checkPunished(stage, caster, "a Civilian poisoned to death by a Civilian's wand");
                    check(wands(caster) == 0 && dropped(stage, caster, WatheItems.REVOLVER) == 1,
                            "and the dead caster's wand became a revolver");
                } else {
                    check(KILLS.size() == 1 && GameFunctions.isPlayerPlayingAndAlive(caster) && wands(caster) == 1,
                            "a Killer's Poison on a Civilian is no friendly fire: " + KILLS);
                }
                discardDrops(stage);
            }
        } finally {
            discardDrops(stage);
            stage.restore();
        }
        context.complete();
    }

    /**
     * A target the wand poisoned whom somebody else poisons again: Wathe keeps the latest poisoner only, so the death
     * is that poisoner's and the wand's Civilian caster is not punished for it.
     * 被法杖下毒的目标又被别人下毒：Wathe 只保留最近的下毒者，因此这次死亡算那名下毒者的，法杖的平民施法者不为此受罚。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aPoisonSomebodyElseReplacedIsNotTheWands(TestContext context) {
        Stage stage = new Stage(context, false);
        try {
            ServerPlayerEntity caster = stage.join("pr_caster", WatheRoles.CIVILIAN, -2.0, 0.0, null);
            ServerPlayerEntity target = stage.join("pr_target", WatheRoles.CIVILIAN, 2.0, 0.0, null);
            // Behind the caster, off the ray. / 在施法者身后，不在射线上。
            ServerPlayerEntity other = stage.join("pr_other", WatheRoles.KILLER, -4.0, 3.0, null);

            castEast(caster, WandSpell.POISON);
            PlayerPoisonComponent poison = PlayerPoisonComponent.KEY.get(target);
            check(poison.poisonTicks == ApprenticeWandRules.POISON_TICKS && caster.getUuid().equals(poison.poisoner),
                    "the wand poisons the target first: " + poison.poisonTicks);

            // Wathe's own entry, as a poisoned plate would: the Killer is the poisoner now.
            // Wathe 自身的入口，如同一盘下了毒的食物：现在下毒者是杀手。
            poison.setPoisonTicks(40, other.getUuid(), GameConstants.PoisonSources.FOOD);
            check(poison.poisonTicks == 40 && other.getUuid().equals(poison.poisoner),
                    "the Killer's poison replaces the wand's: " + poison.poisonTicks + " " + poison.poisoner);

            KILLS.clear();
            runOut(poison);
            check(stage.game.isPlayerDead(target.getUuid()), "the replaced poison kills the target");
            Kill death = deathOf(target);
            check(death.killer() == other && GameConstants.DeathReasons.POISON.equals(death.reason()),
                    "as the later poisoner's kill: " + death);
            check(KILLS.size() == 1 && GameFunctions.isPlayerPlayingAndAlive(caster) && wands(caster) == 1,
                    "the wand's caster is not punished for a death that is no longer the wand's: " + KILLS);
        } finally {
            discardDrops(stage);
            stage.restore();
        }
        context.complete();
    }

    /**
     * The gust off the train: a pushed player's {@code fell_out_of_train} death inside the push window is the caster's
     * kill, credited to the wand. A Civilian caster then dies of {@code shot_innocent} for a Civilian victim; a Killer
     * caster does not. The fall is settled as Wathe's world tick settles it, through
     * {@code FirePokerFallAttributionService.resolveFallKill} (what {@code FirePokerFallKillMixin} turns Wathe's kill
     * call into), with Wathe's own arguments: no body, no killer.
     * 气流把人推下车：被推玩家在推击窗口内的 {@code fell_out_of_train} 死亡是施法者的击杀，记给法杖。受害者是平民时，平民施法者
     * 随后死于 {@code shot_innocent}；杀手施法者不会。坠落按 Wathe 世界刻的方式结算：经
     * {@code FirePokerFallAttributionService.resolveFallKill}（即 {@code FirePokerFallKillMixin} 把 Wathe 的击杀调用改成的那个入口），
     * 使用 Wathe 自己的参数：不生成尸体，没有凶手。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aGustOffTheTrainIsPunishedForACivilianCasterOnly(TestContext context) {
        Stage stage = new Stage(context, false);
        try {
            for (Role role : List.of(WatheRoles.CIVILIAN, WatheRoles.KILLER)) {
                boolean civilian = role == WatheRoles.CIVILIAN;
                String tag = civilian ? "civ" : "kil";
                double south = civilian ? -2.0 : 2.0;
                ServerPlayerEntity caster = stage.join("gu_" + tag + "_caster", role, -2.0, south, null);
                ServerPlayerEntity target = stage.join("gu_" + tag + "_target", WatheRoles.CIVILIAN, 2.0, south, null);

                KILLS.clear();
                ItemStack wand = castEast(caster, WandSpell.KNOCKBACK);
                check(target.velocityModified
                                && mana(wand) == ApprenticeWandRules.MAX_MANA - WandSpell.KNOCKBACK.manaCost(),
                        role.identifier() + "'s gust pushes the target: " + mana(wand));
                check(KILLS.isEmpty() && GameFunctions.isPlayerPlayingAndAlive(caster),
                        "the push alone punishes nobody: " + KILLS);

                FirePokerFallAttributionService.resolveFallKill(target, false, null,
                        GameConstants.DeathReasons.FELL_OUT_OF_TRAIN);
                check(stage.game.isPlayerDead(target.getUuid()), "the pushed target falls out of the train");
                Kill death = deathOf(target);
                check(death.killer() == caster && GameConstants.DeathReasons.FELL_OUT_OF_TRAIN.equals(death.reason()),
                        "a fall credited to the caster who pushed: " + death);
                if (civilian) {
                    // Settled inside the victim's KillPlayer.AFTER: the two deaths are recorded in either order.
                    // 在受害者的 KillPlayer.AFTER 之内结算：两次死亡的记录顺序不定。
                    check(KILLS.size() == 2, "the target and the Civilian caster die: " + KILLS);
                    checkPunished(stage, caster, "a Civilian pushed off the train by a Civilian's gust");
                    check(wands(caster) == 0 && dropped(stage, caster, WatheItems.REVOLVER) == 1,
                            "and the dead caster's wand became a revolver");
                } else {
                    check(KILLS.size() == 1 && GameFunctions.isPlayerPlayingAndAlive(caster) && wands(caster) == 1,
                            "a Killer's gust on a Civilian is no friendly fire: " + KILLS);
                }
                discardDrops(stage);
            }
        } finally {
            discardDrops(stage);
            stage.restore();
        }
        context.complete();
    }

    /**
     * A fall the wand did not cause punishes nobody: with no push recorded the fall is nobody's kill; and when a
     * Civilian's Fire Poker pushes after the wand's gust, the latest push takes the credit, so the fall is the Fire
     * Poker's and the wand's Civilian caster is not punished.
     * 不是法杖造成的坠落不惩罚任何人：没有推击记录时坠落不算任何人的击杀；平民的烧火棍在法杖的气流之后再推一次时，最近一次推击
     * 取得归属，因此这次坠落算烧火棍的，法杖的平民施法者不受罚。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aFallTheWandDidNotCausePunishesNobody(TestContext context) {
        Stage stage = new Stage(context, false);
        try {
            ServerPlayerEntity caster = stage.join("fl_caster", WatheRoles.CIVILIAN, -2.0, 0.0, null);
            // Both behind the caster, out of its gust. / 两人都在施法者身后，气流之外。
            ServerPlayerEntity poker = stage.join("fl_poker", WatheRoles.CIVILIAN, -4.0, 0.0, null);
            ServerPlayerEntity unpushed = stage.join("fl_unpushed", WatheRoles.CIVILIAN, -4.0, 2.0, null);
            ItemStack wand = new ItemStack(SparkDlcItems.apprenticeWand());
            hold(caster, wand);

            KILLS.clear();
            FirePokerFallAttributionService.resolveFallKill(unpushed, false, null,
                    GameConstants.DeathReasons.FELL_OUT_OF_TRAIN);
            check(stage.game.isPlayerDead(unpushed.getUuid()), "a player nobody pushed falls out of the train");
            Kill alone = deathOf(unpushed);
            check(alone.killer() == null && GameConstants.DeathReasons.FELL_OUT_OF_TRAIN.equals(alone.reason()),
                    "nobody's kill: " + alone);
            check(KILLS.size() == 1 && GameFunctions.isPlayerPlayingAndAlive(caster) && wands(caster) == 1,
                    "and the wand's holder standing by is not punished: " + KILLS);

            ServerPlayerEntity target = stage.join("fl_target", WatheRoles.CIVILIAN, 2.0, 0.0, null);
            ApprenticeWands.setState(wand, select(ApprenticeWandState.INITIAL, WandSpell.KNOCKBACK));
            aimEast(caster);
            release(caster, ApprenticeWandRules.CHARGE_TICKS);
            check(target.velocityModified && mana(wand) == ApprenticeWandRules.MAX_MANA - WandSpell.KNOCKBACK.manaCost()
                            && poker.getVelocity().lengthSquared() < 1.0e-6,
                    "the gust pushes the target and nobody behind the caster: " + mana(wand) + " " + poker.getVelocity());
            FirePokerFallAttributionService.recordPush(poker, target, SparkDlcItems.firePoker());

            KILLS.clear();
            FirePokerFallAttributionService.resolveFallKill(target, false, null,
                    GameConstants.DeathReasons.FELL_OUT_OF_TRAIN);
            check(stage.game.isPlayerDead(target.getUuid()), "the target pushed twice falls out of the train");
            Kill death = deathOf(target);
            check(death.killer() == poker && GameConstants.DeathReasons.FELL_OUT_OF_TRAIN.equals(death.reason()),
                    "a fall credited to the later push, the Fire Poker's: " + death);
            check(KILLS.size() == 1 && GameFunctions.isPlayerPlayingAndAlive(caster) && wands(caster) == 1
                            && GameFunctions.isPlayerPlayingAndAlive(poker),
                    "the wand's caster is not punished for the Fire Poker's fall: " + KILLS);
        } finally {
            discardDrops(stage);
            stage.restore();
        }
        context.complete();
    }

    /**
     * A Civilian caster's Fireball on a Killer: one death, the Killer's, and no punishment.
     * 平民施法者的火球术命中杀手：只有杀手这一次死亡，没有惩罚。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aCivilianCastersFireballOnAKillerIsNotPunished(TestContext context) {
        Stage stage = new Stage(context, false);
        try {
            ServerPlayerEntity caster = stage.join("fk_caster", WatheRoles.CIVILIAN, -2.0, 0.0, null);
            ServerPlayerEntity target = stage.join("fk_target", WatheRoles.KILLER, 2.0, 0.0, null);

            KILLS.clear();
            ItemStack wand = castEast(caster, WandSpell.FIREBALL);
            check(stage.game.isPlayerDead(target.getUuid()), "the Civilian's Fireball kills the Killer");
            check(KILLS.size() == 1 && KILLS.get(0).victim() == target && KILLS.get(0).killer() == caster
                            && SparkDlcDeathReasons.APPRENTICE_FIREBALL.equals(KILLS.get(0).reason()),
                    "the only death is the Killer's, the caster's kill: " + KILLS);
            check(GameFunctions.isPlayerPlayingAndAlive(caster) && wands(caster) == 1,
                    "killing a Killer is no friendly fire: the caster lives and keeps the wand");
            check(mana(wand) == ApprenticeWandRules.MAX_MANA - WandSpell.FIREBALL.manaCost() && coolingDown(caster),
                    "the cast costs what it always costs: " + mana(wand));
        } finally {
            discardDrops(stage);
            stage.restore();
        }
        context.complete();
    }

    /**
     * A Fireball a shield layer takes kills nobody, so nobody is punished; the next one, with the layer spent, kills
     * the Civilian target and the Civilian caster pays for it.
     * 被一层护盾接下的火球术不致死，因此无人受罚；护盾耗尽后的下一发杀死平民目标，平民施法者为此偿命。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aFireballAShieldTakesIsNotPunished(TestContext context) {
        Stage stage = new Stage(context, false);
        ServerPlayerEntity shielded = null;
        try {
            ServerPlayerEntity caster = stage.join("sd_caster", WatheRoles.CIVILIAN, -2.0, 0.0, null);
            ServerPlayerEntity target = stage.join("sd_target", WatheRoles.CIVILIAN, 2.0, 0.0, null);
            shielded = target;
            ScriptedLayers.give(target, 1);

            KILLS.clear();
            ItemStack wand = castEast(caster, WandSpell.FIREBALL);
            check(ScriptedLayers.left(target) == 0, "the layer takes the Fireball: " + ScriptedLayers.left(target));
            check(KILLS.isEmpty() && GameFunctions.isPlayerPlayingAndAlive(target)
                            && GameFunctions.isPlayerPlayingAndAlive(caster) && wands(caster) == 1,
                    "nobody died, so nobody is punished: " + KILLS);
            check(mana(wand) == ApprenticeWandRules.MAX_MANA - WandSpell.FIREBALL.manaCost() && coolingDown(caster),
                    "the absorbed cast still costs its mana and cooldown: " + mana(wand));

            caster.getItemCooldownManager().remove(wand.getItem());
            release(caster, ApprenticeWandRules.CHARGE_TICKS);
            check(stage.game.isPlayerDead(target.getUuid()), "with the layer spent the next Fireball kills");
            check(KILLS.size() == 2 && KILLS.get(0).victim() == target && KILLS.get(0).killer() == caster,
                    "the target and then the caster die: " + KILLS);
            checkPunished(stage, caster, "a Civilian killed by a Civilian's Fireball once unshielded");
        } finally {
            if (shielded != null) {
                ScriptedLayers.clear(shielded);
            }
            discardDrops(stage);
            stage.restore();
        }
        context.complete();
    }

    /**
     * A fresh wand with {@code spell} unlocked and selected, held, aimed east and cast once; returns the wand.
     * 一根解锁并选中 {@code spell} 的新法杖：拿在手上、朝东瞄准并施放一次；返回该法杖。
     */
    private static ItemStack castEast(ServerPlayerEntity caster, WandSpell spell) {
        ItemStack wand = new ItemStack(SparkDlcItems.apprenticeWand());
        ApprenticeWands.setState(wand, select(ApprenticeWandState.INITIAL, spell));
        hold(caster, wand);
        aimEast(caster);
        release(caster, ApprenticeWandRules.CHARGE_TICKS);
        return wand;
    }

    /**
     * Ticks Wathe's poison component as the server does each tick, until the poison has run out.
     * 像服务端每刻那样推进 Wathe 的中毒组件，直到毒发。
     */
    private static void runOut(PlayerPoisonComponent poison) {
        check(poison.poisonTicks > 0, "there is a poison to run out: " + poison.poisonTicks);
        for (int guard = 0; poison.poisonTicks > 0 && guard <= ApprenticeWandRules.POISON_TICKS; guard++) {
            poison.serverTick();
        }
        check(poison.poisonTicks <= 0, "the poison has run out: " + poison.poisonTicks);
    }

    /**
     * {@code ticks} end-of-tick steps of the wand's fields: {@code ApprenticeWandFields.tick}, the body of its
     * {@code END_WORLD_TICK} listener; reflection, since production keeps it private and the rules forbid a test-only
     * accessor (the {@link #grantRoundStartWands} precedent). Firing Fabric's {@code END_WORLD_TICK} itself would step
     * every other end-of-tick service of the mod on this faked round, and waiting 100 real ticks would leave the faked
     * round running under the other tests.
     * 法杖领域的 {@code ticks} 次刻末推进：即其 {@code END_WORLD_TICK} 监听器的主体 {@code ApprenticeWandFields.tick}；生产代码保持
     * 其私有，规则又禁止只为测试添加访问器，因此通过反射调用（沿用 {@link #grantRoundStartWands} 先例）。直接触发 Fabric 的
     * {@code END_WORLD_TICK} 会让本模组其他所有刻末服务在这场伪造对局上推进，而等待 100 个真实刻会让伪造对局在其他测试进行期间
     * 一直开着。
     */
    private static void tickFields(Stage stage, int ticks) {
        try {
            Method tick = ApprenticeWandFields.class.getDeclaredMethod("tick", ServerWorld.class);
            tick.setAccessible(true);
            for (int i = 0; i < ticks; i++) {
                tick.invoke(null, stage.world);
            }
        } catch (InvocationTargetException e) {
            throw new IllegalStateException("a step of the wand's fields failed", e.getCause());
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("ApprenticeWandFields.tick is gone; update this test", e);
        }
    }

    /**
     * Drops every live field of the world: one field step with no round running clears them all (the way
     * {@code AreaGrenadeGameTest} clears its areas).
     * 移除世界中所有存活的领域：在没有对局进行时推进一步即可全部清除（与 {@code AreaGrenadeGameTest} 清除区域的方式相同）。
     */
    private static void clearFields(Stage stage) {
        GameWorldComponent.GameStatus status = stage.game.getGameStatus();
        stage.game.setGameStatus(GameWorldComponent.GameStatus.INACTIVE);
        try {
            tickFields(stage, 1);
        } finally {
            stage.game.setGameStatus(status);
        }
    }

    /**
     * The one death of {@code victim} recorded since {@link #KILLS} was last cleared.
     * 自上次清空 {@link #KILLS} 以来记录到的 {@code victim} 的唯一一次死亡。
     */
    private static Kill deathOf(ServerPlayerEntity victim) {
        List<Kill> deaths = KILLS.stream().filter(kill -> kill.victim() == victim).toList();
        check(deaths.size() == 1, victim.getGameProfile().getName() + " died once: " + KILLS);
        return deaths.get(0);
    }

    /**
     * The friendly-fire punishment: {@code caster} is dead, of Wathe's {@code shot_innocent} and as nobody's kill.
     * 误杀惩罚：{@code caster} 已死，死因为 Wathe 的 {@code shot_innocent}，且不算任何人的击杀。
     */
    private static void checkPunished(Stage stage, ServerPlayerEntity caster, String what) {
        check(stage.game.isPlayerDead(caster.getUuid()), what + ": the caster dies too");
        Kill death = deathOf(caster);
        check(death.killer() == null && GameConstants.DeathReasons.SHOT_INNOCENT.equals(death.reason()),
                what + ": the caster dies of shot_innocent, nobody's kill: " + death);
    }

    // ---- Mana and misses / 魔力与未命中 ----

    /**
     * Too little mana: the release is refused with its line, nothing is spent and no cooldown starts. A Fireball at
     * nobody is still a cast (mana and cooldown); a gust with nobody in the cone is none (nothing spent), and with a
     * player in it pushes that player away and costs 50.
     * 魔力不够：松手被拒绝并提示，不花费、不冷却。对着空处的火球术仍算施放（扣魔力并冷却）；扇形内没人的气流不算施放（不花费），
     * 扇形内有人时把对方推开并花费 50。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void manaGatesTheCastAndOnlyARayMissCosts(TestContext context) {
        Stage stage = new Stage(context, false);
        try {
            List<String> heard = new ArrayList<>();
            ServerPlayerEntity caster = stage.join("mn_caster", WatheRoles.CIVILIAN, -2.0, 0.0, heard);
            ServerPlayerEntity target = stage.join("mn_target", WatheRoles.CIVILIAN, 2.0, 0.0, null);
            ItemStack wand = new ItemStack(SparkDlcItems.apprenticeWand());
            hold(caster, wand);
            aimEast(caster);

            ApprenticeWands.setState(wand, ApprenticeWandState.INITIAL.withMana(WandSpell.FIREBALL.manaCost() - 1));
            release(caster, ApprenticeWandRules.CHARGE_TICKS);
            check(GameFunctions.isPlayerPlayingAndAlive(target), "too little mana: the target lives");
            check(mana(wand) == WandSpell.FIREBALL.manaCost() - 1 && !coolingDown(caster) && heard.contains(NOT_ENOUGH_MANA),
                    "nothing spent, no cooldown, and the holder is told: " + mana(wand) + " " + heard);

            // A Fireball at nobody (looking west, away from the target). / 对着空处的火球术（朝西，背对目标）。
            ApprenticeWands.setState(wand, ApprenticeWandState.INITIAL);
            aim(caster, 90.0F);
            release(caster, ApprenticeWandRules.CHARGE_TICKS);
            check(GameFunctions.isPlayerPlayingAndAlive(target), "the miss hits nobody");
            check(mana(wand) == ApprenticeWandRules.MAX_MANA - WandSpell.FIREBALL.manaCost() && coolingDown(caster),
                    "a ray that misses still spends its mana and cools down: " + mana(wand));

            // The gust at nobody, then at the target. / 气流先对着空处，再对着目标。
            caster.getItemCooldownManager().remove(wand.getItem());
            ApprenticeWands.setState(wand, select(ApprenticeWandState.INITIAL, WandSpell.KNOCKBACK));
            heard.clear();
            release(caster, ApprenticeWandRules.CHARGE_TICKS);
            check(mana(wand) == ApprenticeWandRules.MAX_MANA && !coolingDown(caster) && heard.contains(NOBODY_IN_RANGE),
                    "a gust with nobody in its cone spends nothing: " + mana(wand) + " " + heard);
            check(target.getVelocity().lengthSquared() < 1.0e-6, "and pushes nobody: " + target.getVelocity());

            aimEast(caster);
            release(caster, ApprenticeWandRules.CHARGE_TICKS);
            Vec3d push = target.getVelocity();
            double speed = ApprenticeWandSpellRules.gustHorizontalSpeed(ApprenticeWandRules.GUST_PUSH_BLOCKS,
                    ApprenticeWandSpellRules.GUST_LIFT);
            check(speed > 0.0 && Math.abs(push.x - speed) < 1.0e-6 && Math.abs(push.z) < 1.0e-6
                            && Math.abs(push.y - ApprenticeWandSpellRules.GUST_LIFT) < 1.0e-6 && target.velocityModified,
                    "the gust pushes the target straight away from the caster: " + push);
            check(mana(wand) == ApprenticeWandRules.MAX_MANA - WandSpell.KNOCKBACK.manaCost() && coolingDown(caster),
                    "and costs 50 mana with the cooldown: " + mana(wand));
            check(GameFunctions.isPlayerPlayingAndAlive(target), "the gust itself kills nobody");
        } finally {
            stage.restore();
        }
        context.complete();
    }

    // ---- Frostball and Poison / 冰球术与毒术 ----

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void frostballExpiresDuringDepressionFakeDeath(TestContext context) throws ReflectiveOperationException {
        Stage stage = new Stage(context, false);
        ServerWorldProperties clock = (ServerWorldProperties) stage.world.getLevelProperties();
        long timeBefore = clock.getTime();
        try {
            ServerPlayerEntity killer = stage.join("ice_killer", WatheRoles.KILLER, -2.0, 0.0, null);
            ServerPlayerEntity target = stage.join("ice_target", WatheRoles.CIVILIAN, 2.0, 0.0, null);
            TraitPlayerComponent.KEY.get(target).setActiveTraits(List.of(CivilianTraits.DEPRESSION),
                    TraitAssignmentReason.INTERNAL);
            double speed = target.getAttributeValue(EntityAttributes.GENERIC_MOVEMENT_SPEED);
            castEast(killer, WandSpell.FROSTBALL);
            check(target.getAttributeValue(EntityAttributes.GENERIC_MOVEMENT_SPEED) < speed, "Frostball slowed the target");
            GameFunctions.killPlayer(target, false, killer, GameConstants.DeathReasons.KNIFE);
            check(DepressionTraitService.isPending(target), "Depression intercepted the kill");
            Method tick = DepressionTraitService.class.getDeclaredMethod("tickWorld", ServerWorld.class);
            tick.setAccessible(true);
            for (int i = 1; i <= DepressionTraitService.FAKE_DEATH_TICKS; i++) {
                clock.setTime(timeBefore + i);
                target.baseTick();
                tick.invoke(null, stage.world);
            }
            check(DepressionTraitService.isPsychoActive(target), "Depression entered rage");
            StatusEffectInstance slow = target.getStatusEffect(StatusEffects.SLOWNESS);
            GameFunctions.resetPlayer(target);
            check(slow == null, "expired Frostball returned after fake death: " + slow);
            check(!target.hasStatusEffect(StatusEffects.SLOWNESS)
                    && target.getAttributeValue(EntityAttributes.GENERIC_MOVEMENT_SPEED) == speed,
                    "no Slowness or speed penalty after round reset");
        } finally {
            clock.setTime(timeBefore);
            stage.restore();
        }
        context.complete();
    }

    /**
     * The Frostball gives Slowness II and Mining Fatigue V for 5 s and kills nobody. Behind a wall the Fireball stops
     * at the wall (a miss that still costs), and Poison goes through it: Wathe poison of 240 ticks from the caster.
     * 冰球术给予 5 秒缓慢 II 与挖掘疲劳 V，不致死。墙后的目标：火球术停在墙上（未命中但仍花费），毒术穿墙：施法者造成的 240 刻 Wathe
     * 中毒。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void frostballSlowsAndPoisonGoesThroughAWall(TestContext context) {
        Stage stage = new Stage(context, false);
        List<BlockPos> wall = List.of(new BlockPos(4, 2, 4), new BlockPos(4, 3, 4), new BlockPos(4, 4, 4));
        try {
            ServerPlayerEntity caster = stage.join("fp_caster", WatheRoles.CIVILIAN, -2.0, 0.0, null);
            ServerPlayerEntity target = stage.join("fp_target", WatheRoles.CIVILIAN, 2.0, 0.0, null);
            ItemStack wand = new ItemStack(SparkDlcItems.apprenticeWand());
            hold(caster, wand);
            aimEast(caster);

            ApprenticeWands.setState(wand, select(ApprenticeWandState.INITIAL, WandSpell.FROSTBALL));
            release(caster, ApprenticeWandRules.CHARGE_TICKS);
            StatusEffectInstance slowness = target.getStatusEffect(StatusEffects.SLOWNESS);
            StatusEffectInstance fatigue = target.getStatusEffect(StatusEffects.MINING_FATIGUE);
            check(slowness != null && slowness.getAmplifier() == 1 && slowness.getDuration() == ApprenticeWandRules.FROST_TICKS,
                    "the Frostball gives Slowness II for 5 s: " + slowness);
            check(fatigue != null && fatigue.getAmplifier() == 4 && fatigue.getDuration() == ApprenticeWandRules.FROST_TICKS,
                    "and Mining Fatigue V for 5 s: " + fatigue);
            check(GameFunctions.isPlayerPlayingAndAlive(target), "and does not kill");
            check(mana(wand) == ApprenticeWandRules.MAX_MANA - WandSpell.FROSTBALL.manaCost() && coolingDown(caster),
                    "a Frostball costs 5 and cools down: " + mana(wand));

            for (BlockPos pos : wall) {
                context.setBlockState(pos, Blocks.STONE.getDefaultState());
            }
            caster.getItemCooldownManager().remove(wand.getItem());
            ApprenticeWands.setState(wand, ApprenticeWandState.INITIAL);
            release(caster, ApprenticeWandRules.CHARGE_TICKS);
            check(GameFunctions.isPlayerPlayingAndAlive(target), "the Fireball stops at the wall");
            check(mana(wand) == ApprenticeWandRules.MAX_MANA - WandSpell.FIREBALL.manaCost() && coolingDown(caster),
                    "and is a miss that still costs: " + mana(wand));

            caster.getItemCooldownManager().remove(wand.getItem());
            ApprenticeWands.setState(wand, select(ApprenticeWandState.INITIAL, WandSpell.POISON));
            PlayerPoisonComponent poison = PlayerPoisonComponent.KEY.get(target);
            check(poison.poisonTicks <= 0, "the target starts unpoisoned: " + poison.poisonTicks);
            release(caster, ApprenticeWandRules.CHARGE_TICKS);
            check(poison.poisonTicks == ApprenticeWandRules.POISON_TICKS && caster.getUuid().equals(poison.poisoner),
                    "Poison goes through the wall: 240 ticks of Wathe poison from the caster: " + poison.poisonTicks);
            check(GameFunctions.isPlayerPlayingAndAlive(target), "the poison has not run out yet");
            check(mana(wand) == ApprenticeWandRules.MAX_MANA - WandSpell.POISON.manaCost() && coolingDown(caster),
                    "Poison costs 50 and cools down: " + mana(wand));
            poison.reset();
        } finally {
            for (BlockPos pos : wall) {
                context.setBlockState(pos, Blocks.AIR.getDefaultState());
            }
            stage.restore();
        }
        context.complete();
    }

    // ---- Death / 死亡 ----

    /**
     * A Civilian carrying two wands (hotbar and main inventory) dies: both wands are gone, none lies on the ground, and
     * two Wathe revolvers are dropped. The same for a Killer with one wand.
     * 携带两根法杖（快捷栏与背包）的平民死亡：两根法杖都消失，地上没有法杖，并掉落两把 Wathe 左轮。携带一根法杖的杀手同理。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aHoldersDeathTurnsEachWandIntoARevolver(TestContext context) {
        Stage stage = new Stage(context, false);
        try {
            ServerPlayerEntity civilian = stage.join("dt_civilian", WatheRoles.CIVILIAN, -2.0, 0.0, null);
            ServerPlayerEntity killer = stage.join("dt_killer", WatheRoles.KILLER, 2.0, 2.0, null);
            stage.join("dt_witness", WatheRoles.CIVILIAN, 0.0, -2.0, null);
            civilian.getInventory().setStack(0, new ItemStack(SparkDlcItems.apprenticeWand()));
            civilian.getInventory().setStack(20, new ItemStack(SparkDlcItems.apprenticeWand()));
            killer.getInventory().setStack(3, new ItemStack(SparkDlcItems.apprenticeWand()));

            GameFunctions.killPlayer(civilian, true, killer, GameConstants.DeathReasons.KNIFE);
            check(stage.game.isPlayerDead(civilian.getUuid()), "the Civilian is dead");
            check(wands(civilian) == 0, "the Civilian's wands are gone: " + wands(civilian));
            check(dropped(stage, civilian, WatheItems.REVOLVER) == 2,
                    "two revolvers lie by the Civilian: " + dropped(stage, civilian, WatheItems.REVOLVER));
            check(dropped(stage, civilian, SparkDlcItems.apprenticeWand()) == 0, "and no wand");
            discardDrops(stage);

            GameFunctions.killPlayer(killer, true, null, GameConstants.DeathReasons.GUN);
            check(stage.game.isPlayerDead(killer.getUuid()), "the Killer is dead");
            check(wands(killer) == 0 && dropped(stage, killer, WatheItems.REVOLVER) == 1
                            && dropped(stage, killer, SparkDlcItems.apprenticeWand()) == 0,
                    "the Killer's one wand becomes one revolver: " + dropped(stage, killer, WatheItems.REVOLVER));
        } finally {
            discardDrops(stage);
            stage.restore();
        }
        context.complete();
    }

    // ---- Regeneration / 魔力回复 ----

    /**
     * +15 mana on the 30 s beat while a living participant (a Civilian) carries the wand anywhere in the inventory,
     * nothing off the beat, capped at 100; a dead carrier and a round that is not running regenerate nothing.
     * 存活参与者（平民）把法杖放在背包任意位置时，每 30 秒节拍 +15 魔力，节拍之外不回复，封顶 100；已死亡的携带者与未进行的对局
     * 都不回复。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void manaRegeneratesOnTheBeatUpToTheCap(TestContext context) {
        Stage stage = new Stage(context, false);
        ServerWorldProperties clock = (ServerWorldProperties) stage.world.getLevelProperties();
        long timeBefore = clock.getTime();
        try {
            ServerPlayerEntity carrier = stage.join("rg_carrier", WatheRoles.CIVILIAN, 0.0, 0.0, null);
            ItemStack wand = new ItemStack(SparkDlcItems.apprenticeWand());
            carrier.getInventory().setStack(12, wand);
            long beat = (timeBefore / ApprenticeWandRules.REGEN_INTERVAL_TICKS + 1) * ApprenticeWandRules.REGEN_INTERVAL_TICKS;

            ApprenticeWands.setState(wand, ApprenticeWandState.INITIAL.withMana(50));
            clock.setTime(beat + 1);
            wand.inventoryTick(stage.world, carrier, 12, false);
            check(mana(wand) == 50, "nothing off the beat: " + mana(wand));
            clock.setTime(beat);
            wand.inventoryTick(stage.world, carrier, 12, false);
            check(mana(wand) == 50 + ApprenticeWandRules.REGEN_AMOUNT, "+15 on the beat: " + mana(wand));

            ApprenticeWands.setState(wand, ApprenticeWandState.INITIAL.withMana(95));
            wand.inventoryTick(stage.world, carrier, 12, false);
            check(mana(wand) == ApprenticeWandRules.MAX_MANA, "capped at 100: " + mana(wand));
            wand.inventoryTick(stage.world, carrier, 12, false);
            check(mana(wand) == ApprenticeWandRules.MAX_MANA, "and stays there: " + mana(wand));

            ApprenticeWands.setState(wand, ApprenticeWandState.INITIAL.withMana(50));
            stage.game.markPlayerDead(carrier.getUuid());
            wand.inventoryTick(stage.world, carrier, 12, false);
            check(mana(wand) == 50, "a dead carrier regenerates nothing: " + mana(wand));
            stage.alive(carrier);

            stage.game.setGameStatus(GameWorldComponent.GameStatus.INACTIVE);
            wand.inventoryTick(stage.world, carrier, 12, false);
            check(mana(wand) == 50, "nor does a carrier outside a running round: " + mana(wand));
        } finally {
            clock.setTime(timeBefore);
            stage.restore();
        }
        context.complete();
    }

    // ---- Shop / 商店 ----

    /**
     * The Magic Apprentice's spell shop: buying the Frostball unlocks its bit on the buyer's wand and charges 50 coins;
     * buying it again is refused for free; a Magic Apprentice without a wand is refused and not charged; a Civilian's
     * shop has none of these entries.
     * 魔法学徒的法术商店：购买冰球术在购买者的法杖上解锁该位并扣 50 金币；再次购买被拒绝且不扣钱；没有法杖的魔法学徒被拒绝且不扣钱；
     * 平民的商店里没有这些条目。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theSpellShopUnlocksOnTheWandAndChargesCoins(TestContext context) {
        Stage stage = new Stage(context, false);
        try {
            Role apprentice = SparkDlcRoles.magicApprentice();
            List<String> heard = new ArrayList<>();
            ServerPlayerEntity buyer = stage.join("sh_buyer", apprentice, -2.0, 0.0, heard);
            List<String> emptyHeard = new ArrayList<>();
            ServerPlayerEntity empty = stage.join("sh_empty", apprentice, 2.0, 0.0, emptyHeard);
            ServerPlayerEntity civilian = stage.join("sh_civilian", WatheRoles.CIVILIAN, 0.0, 2.0, null);
            ItemStack wand = new ItemStack(SparkDlcItems.apprenticeWand());
            buyer.getInventory().setStack(7, wand);
            String frostId = MagicApprenticeShopRules.entries().get(0).id();
            check(MagicApprenticeShopRules.entries().get(0).spell() == WandSpell.FROSTBALL, "the first entry is the Frostball");

            Set<String> civilianIds = new HashSet<>();
            ShopUtils.getShopEntriesForPlayer(civilian).forEach(entry -> civilianIds.add(entry.id()));
            for (MagicApprenticeShopRules.EntrySpec spec : MagicApprenticeShopRules.entries()) {
                check(!civilianIds.contains(spec.id()), "a Civilian's shop has no " + spec.id());
            }

            PlayerShopComponent shop = PlayerShopComponent.KEY.get(buyer);
            int frostIndex = shopIndex(buyer, shop, frostId);
            shop.setBalance(1000);
            shop.tryBuy(frostIndex);
            check(ApprenticeWands.state(wand).isUnlocked(WandSpell.FROSTBALL),
                    "the purchase unlocks the Frostball on the buyer's wand: " + ApprenticeWands.state(wand));
            check(shop.getBalance() == 1000 - MagicApprenticeRules.price(WandSpell.FROSTBALL),
                    "and charges its price: " + shop.getBalance());
            check(ApprenticeWands.state(wand).mana() == ApprenticeWandRules.MAX_MANA
                    && ApprenticeWands.state(wand).selectedSpell() == WandSpell.FIREBALL, "the rest of the wand is untouched");

            heard.clear();
            shop.tryBuy(shopIndex(buyer, shop, frostId));
            check(shop.getBalance() == 1000 - MagicApprenticeRules.price(WandSpell.FROSTBALL)
                            && heard.contains(MagicApprenticeShopRules.ALREADY_LEARNED_KEY),
                    "a spell already learned is refused for free: " + shop.getBalance() + " " + heard);

            int poisonIndex = shopIndex(buyer, shop, MagicApprenticeShopRules.entries().get(1).id());
            shop.tryBuy(poisonIndex);
            check(ApprenticeWands.state(wand).isUnlocked(WandSpell.POISON) && shop.getBalance()
                            == 1000 - MagicApprenticeRules.price(WandSpell.FROSTBALL) - MagicApprenticeRules.price(WandSpell.POISON),
                    "Poison is bought for 150: " + shop.getBalance());

            PlayerShopComponent emptyShop = PlayerShopComponent.KEY.get(empty);
            int emptyIndex = shopIndex(empty, emptyShop, frostId);
            emptyShop.setBalance(1000);
            emptyShop.tryBuy(emptyIndex);
            check(emptyShop.getBalance() == 1000 && emptyHeard.contains(MagicApprenticeShopRules.NO_WAND_KEY),
                    "a Magic Apprentice without a wand is refused and not charged: " + emptyShop.getBalance() + " "
                            + emptyHeard);
            check(wands(empty) == 0, "and is given no wand");
        } finally {
            stage.restore();
        }
        context.complete();
    }

    private static int shopIndex(ServerPlayerEntity player, PlayerShopComponent shop, String id) {
        List<ShopEntry> entries = ShopUtils.getShopEntriesForPlayer(player);
        shop.initializeShop(entries);
        for (int i = 0; i < entries.size(); i++) {
            if (entries.get(i).id().equals(id)) {
                return i;
            }
        }
        throw new GameTestException("the Magic Apprentice's shop lists " + id + ": "
                + entries.stream().map(ShopEntry::id).toList());
    }

    // ---- listRoles / 职业列表 ----

    /**
     * {@code /wathe gameSettings listRoles}: the Cat Necromancer and the Cat Killer (2026-12-09, killers, so first in
     * {@code WatheRoles.ROLES}), then the Magic Apprentice, the Maid Sakuya, the Rival Blades and the Lone Walker
     * (2026-12-08), are the toggleable 【联动-残月】 section, after the faction sections and before the special roles, and
     * in no faction section although they have a base faction (killer, killer, civilian, civilian, neutral, neutral);
     * every other ordinary role is listed once, in the section of its base faction.
     * {@code /wathe gameSettings listRoles}：猫娘召唤师与猫娘杀手（2026-12-09，杀手职业，在 WatheRoles.ROLES 中排在前面），以及
     * 魔法学徒、女仆长咲夜、对立双刃与孤行者（2026-12-08），构成可切换的【联动-残月】分区，在各阵营分区之后、特殊职业之前；虽然
     * 它们各有基础阵营（杀手、杀手、平民、平民、中立、中立），却不在任何阵营分区中；其他每个普通职业只列一次，列在其基础阵营的分区中。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void listRolesPutsTheMagicApprenticeInItsOwnSection(TestContext context) {
        Role apprentice = SparkDlcRoles.magicApprentice();
        Role sakuya = SparkDlcRoles.maidSakuya();
        Role rivalBlades = SparkDlcRoles.rivalBlades();
        Role catNecromancer = SparkDlcRoles.catNecromancer();
        Role catKiller = SparkDlcRoles.catKiller();
        Role loneWalker = SparkDlcRoles.loneWalker();
        Role remilia = SparkDlcRoles.remilia();
        Role remiliaServant = SparkDlcRoles.remiliaServant();
        Role furandoru = SparkDlcRoles.furandoru();
        // The Sack Ghost (2026-12-09), a killer: after Remilia's servant. / 布袋鬼（2026-12-09），杀手：排在大小姐的仆从之后。
        Role sackGhost = SparkDlcRoles.sackGhost();
        // The section follows WatheRoles.ROLES (the assassin-guess order): the Barbarian (2026-12-09) stands in its
        // leading civilian block, right after the Fruit Vendor, so it comes out first; then the killer roles, then
        // the later civilian and neutral ones.
        // 分区沿用 WatheRoles.ROLES 的顺序（刺客猜测顺序）：野人（2026-12-09）位于开头的平民段、紧随水果商，因此排在最前；
        // 然后是杀手职业，再后是靠后的平民与中立职业。
        // The Tomato Head (2026-12-09) follows the Barbarian in that block. / 特码头（2026-12-09）在该段中紧随野人。
        // Dio (2026-12-09), a killer: after the Sack Ghost. Jotaro (2026-12-09), police side: after the Maid Sakuya.
        // The Priest (2026-12-09), a civilian: after the Tomato Head.
        // 迪奥（2026-12-09），杀手：排在布袋鬼之后。承太郎（2026-12-09），警察一侧：排在女仆长咲夜之后。
        // 神父（2026-12-09），平民：紧随特码头。
        // The Decree Mage (2026-12-09), a civilian: after the Priest. / 律令法师（2026-12-09），平民：紧随神父。
        Role dio = SparkDlcRoles.dio();
        Role jotaro = SparkDlcRoles.jotaro();
        List<Role> crossoverRoles = List.of(SparkDlcRoles.barbarian(), SparkDlcRoles.tomatoHead(),
                SparkDlcRoles.priest(), SparkDlcRoles.decreeMage(), catNecromancer, catKiller, remilia, remiliaServant,
                sackGhost, dio, apprentice, sakuya, jotaro, rivalBlades, loneWalker, furandoru);
        check(FactionIds.CIVILIAN.equals(SparkFactionApi.resolveBaseFaction(apprentice))
                        && FactionIds.CIVILIAN.equals(SparkFactionApi.resolveBaseFaction(sakuya)),
                "the Magic Apprentice's base faction is the civilian one: " + SparkFactionApi.resolveBaseFaction(apprentice));
        List<GameSettingsCommandRules.RoleListSection> sections =
                GameSettingsCommandRules.roleListSections(WatheRoles.ROLES, WatheRoles.SPECIAL_ROLES, role -> true);

        List<GameSettingsCommandRules.RoleListSection> crossover = sections.stream()
                .filter(section -> RoleListCategories.CROSSOVER_STARRAIL.id().equals(section.factionId())).toList();
        check(crossover.size() == 1, "one crossover section: " + crossover.size());
        GameSettingsCommandRules.RoleListSection own = crossover.get(0);
        check(own.toggleable() && CROSSOVER_HEADER.equals(own.headerTranslationKey())
                        && own.entries().stream().map(GameSettingsCommandRules.RoleListEntry::role).toList()
                                .equals(crossoverRoles)
                        && own.entries().stream().allMatch(GameSettingsCommandRules.RoleListEntry::toggleable)
                        && own.entries().get(0).clickCommand().contains("enableRole barbarian")
                        && own.entries().get(1).clickCommand().contains("enableRole tomato_head")
                        && own.entries().get(2).clickCommand().contains("enableRole priest")
                        && own.entries().get(3).clickCommand().contains("enableRole decree_mage")
                        && own.entries().get(4).clickCommand().contains("enableRole cat_necromancer")
                        && own.entries().get(5).clickCommand().contains("enableRole cat_killer")
                        && own.entries().get(6).clickCommand().contains("enableRole remilia")
                        && own.entries().get(7).clickCommand().contains("enableRole remilia_blood_servant")
                        && own.entries().get(8).clickCommand().contains("enableRole sack_ghost")
                        && own.entries().get(9).clickCommand().contains("enableRole dio")
                        && own.entries().get(10).clickCommand().contains("enableRole magic_apprentice")
                        && own.entries().get(11).clickCommand().contains("enableRole maid_sakuya")
                        && own.entries().get(12).clickCommand().contains("enableRole jotaro")
                        && own.entries().get(13).clickCommand().contains("enableRole rival_blades")
                        && own.entries().get(14).clickCommand().contains("enableRole lone_walker")
                        && own.entries().get(15).clickCommand().contains("enableRole furandoru"),
                "the crossover section lists the Barbarian, the Tomato Head, the Priest, the Decree Mage, the Cat "
                        + "Necromancer, the Cat Killer, Remilia, her servant, the Sack Ghost, Dio, the Magic Apprentice, "
                        + "the Maid Sakuya, Jotaro, the Rival Blades, the Lone Walker, then the Devil's Sister, toggleable: "
                        + own);

        int ownIndex = sections.indexOf(own);
        int lastFaction = -1;
        Map<Role, Integer> seen = new java.util.HashMap<>();
        for (int i = 0; i < sections.size(); i++) {
            GameSettingsCommandRules.RoleListSection section = sections.get(i);
            if (section.factionId() == null) {
                check(i == sections.size() - 1 && !section.toggleable(), "the special roles come last, fixed");
                continue;
            }
            if (section == own) {
                continue;
            }
            lastFaction = Math.max(lastFaction, i);
            for (GameSettingsCommandRules.RoleListEntry entry : section.entries()) {
                check(!crossoverRoles.contains(entry.role()),
                        "the crossover roles are in no faction section: " + section.factionId());
                check(section.factionId().equals(SparkFactionApi.resolveBaseFaction(entry.role())),
                        entry.role().identifier() + " is listed under its base faction, not " + section.factionId());
                seen.merge(entry.role(), 1, Integer::sum);
            }
        }
        check(ownIndex > lastFaction, "the crossover section follows the faction sections");
        for (Role role : WatheRoles.ROLES) {
            if (crossoverRoles.contains(role) || WatheRoles.SPECIAL_ROLES.contains(role)) {
                continue;
            }
            check(seen.getOrDefault(role, 0) == 1, role.identifier() + " is listed once: " + seen.get(role));
        }
        check(seen.size() + crossoverRoles.size() == WatheRoles.ROLES.stream().filter(role -> !WatheRoles.SPECIAL_ROLES.contains(role)).count(),
                "no other role left its faction section: " + seen.size());
        context.complete();
    }

    // ---- Starter wand / 开局法杖 ----

    /** Only the starter Fireball waits 60 s, even after switching spells. / 只有开局火球术需等待 60 秒，切换法术也不能跳过。 */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void starterFireballWaitsSixtySeconds(TestContext context) {
        Stage stage = new Stage(context, false);
        ServerWorldProperties clock = (ServerWorldProperties) stage.world.getLevelProperties();
        long start = clock.getTime();
        try {
            ServerPlayerEntity caster = stage.join("sw_caster", SparkDlcRoles.magicApprentice(), -2.0, 0.0, null);
            ServerPlayerEntity target = stage.join("sw_target", WatheRoles.KILLER, 2.0, 0.0, null);
            grantRoundStartWands(stage);
            ItemStack wand = firstWand(caster);
            hold(caster, wand);
            aimEast(caster);
            check(!wand.use(stage.world, caster, Hand.MAIN_HAND).getResult().isAccepted() && !caster.isUsingItem(),
                    "the starter Fireball cannot charge at round start");

            ApprenticeWands.setState(wand, select(ApprenticeWands.state(wand), WandSpell.FROSTBALL));
            release(caster, ApprenticeWandRules.CHARGE_TICKS);
            check(target.hasStatusEffect(StatusEffects.SLOWNESS), "the opening delay does not block Frostball");
            ApprenticeWands.setState(wand, ApprenticeWands.state(wand).cycle());
            caster.getItemCooldownManager().remove(wand.getItem());
            clock.setTime(start + 60 * 20 - 1);
            wand.getItem().onStoppedUsing(wand, stage.world, caster,
                    wand.getMaxUseTime(caster) - ApprenticeWandRules.CHARGE_TICKS);
            check(GameFunctions.isPlayerPlayingAndAlive(target) && mana(wand) == 95 && !coolingDown(caster),
                    "the server refuses a charged Fireball one tick early without spending mana or starting a cooldown");

            clock.setTime(start + 60 * 20);
            release(caster, ApprenticeWandRules.CHARGE_TICKS);
            check(stage.game.isPlayerDead(target.getUuid()) && ExactItemCooldowns.remainingTicks(caster, wand.getItem()) == 12 * 20,
                    "at 60 s the Fireball kills and starts the normal 12 s cooldown");
        } finally {
            clock.setTime(start);
            stage.restore();
        }
        context.complete();
    }

    /**
     * The round-start grant gives a living Magic Apprentice one wand and never a second; a Civilian and a dead Magic
     * Apprentice get none. A mid-round assignment to the Magic Apprentice gives one wand once; a living holder whose
     * role changes to another keeps the wand.
     * 开局发放给存活的魔法学徒一根法杖，且绝不发第二根；平民与已死亡的魔法学徒都没有。局中被分配为魔法学徒时发一根且只发一次；
     * 存活持有者的职业变为其他职业时保留法杖。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theStarterWandComesOnce(TestContext context) {
        Stage stage = new Stage(context, false);
        try {
            Role apprentice = SparkDlcRoles.magicApprentice();
            ServerPlayerEntity first = stage.join("sw_first", apprentice, -2.0, 0.0, null);
            ServerPlayerEntity dead = stage.join("sw_dead", apprentice, 2.0, 0.0, null);
            ServerPlayerEntity civilian = stage.join("sw_civilian", WatheRoles.CIVILIAN, 0.0, 2.0, null);
            stage.game.markPlayerDead(dead.getUuid());

            grantRoundStartWands(stage);
            check(wands(first) == 1, "a living Magic Apprentice starts with one wand: " + wands(first));
            check(ApprenticeWands.state(firstWand(first)).equals(ApprenticeWandState.INITIAL), "a fresh wand");
            check(wands(dead) == 0 && wands(civilian) == 0, "a dead Magic Apprentice and a Civilian get none");
            grantRoundStartWands(stage);
            check(wands(first) == 1, "never a second one: " + wands(first));

            ServerPlayerEntity late = stage.join("sw_late", WatheRoles.CIVILIAN, 0.0, -2.0, null);
            stage.game.addRole(late, apprentice);
            RoleAssigned.EVENT.invoker().assignRole(late, apprentice);
            check(wands(late) == 1, "a mid-round Magic Apprentice gets one wand: " + wands(late));
            RoleAssigned.EVENT.invoker().assignRole(late, apprentice);
            check(wands(late) == 1, "and no second one: " + wands(late));

            stage.game.addRole(late, WatheRoles.CIVILIAN);
            RoleAssigned.EVENT.invoker().assignRole(late, WatheRoles.CIVILIAN);
            check(wands(late) == 1, "a living holder whose role changes keeps the wand");

            RoleAssigned.EVENT.invoker().assignRole(dead, apprentice);
            check(wands(dead) == 0, "a dead player assigned mid-round gets none");
        } finally {
            stage.restore();
        }
        context.complete();
    }

    /**
     * {@code MagicApprenticeLoadoutService.grantRoundStartWands}, the round-start listener's body; reflection, since
     * production keeps it package-private and the rules forbid a test-only accessor. Firing all of Wathe's
     * {@code ON_FINISH_INITIALIZE} would run every other round-start listener on this faked round.
     * 开局监听器的主体；生产代码保持其包私有，规则又禁止只为测试添加访问器，因此通过反射调用。触发 Wathe 全部的
     * {@code ON_FINISH_INITIALIZE} 会让其他所有开局监听器在这场伪造对局上运行。
     */
    private static void grantRoundStartWands(Stage stage) {
        try {
            Method grant = MagicApprenticeLoadoutService.class.getDeclaredMethod("grantRoundStartWands",
                    ServerWorld.class, GameWorldComponent.class);
            grant.setAccessible(true);
            grant.invoke(null, stage.world, stage.game);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("MagicApprenticeLoadoutService.grantRoundStartWands is gone; update this test", e);
        }
    }

    // ---- Helpers / 辅助 ----

    /**
     * One charge and release as a player's: the wand's own {@code use} starts the charge, the use time left is wound
     * forward by {@code heldTicks} and {@code stopUsingItem} releases (vanilla then calls {@code onStoppedUsing}).
     * 按玩家的方式蓄力并松开一次：法杖自身的 {@code use} 开始蓄力，剩余使用时间向前拨 {@code heldTicks}，再由
     * {@code stopUsingItem} 松手（原版随后调用 {@code onStoppedUsing}）。
     */
    private static void release(ServerPlayerEntity caster, int heldTicks) {
        ItemStack wand = caster.getMainHandStack();
        TypedActionResult<ItemStack> charge = wand.use(caster.getServerWorld(), caster, Hand.MAIN_HAND);
        check(charge.getResult().isAccepted() && caster.isUsingItem() && caster.getActiveItem() == wand,
                "the wand starts charging: " + charge.getResult());
        setUseTimeLeft(caster, caster.getItemUseTimeLeft() - heldTicks);
        caster.stopUsingItem();
        check(!caster.isUsingItem(), "the wand is released");
    }

    /**
     * Vanilla's use time left ({@code LivingEntity#itemUseTimeLeft}, counted down each tick an item is held); read by
     * its dev-runtime name, this source set never ships.
     * 原版的剩余使用时间（按住物品时每刻递减）；按开发运行时的名称读取，本源码集从不发布。
     */
    private static void setUseTimeLeft(LivingEntity entity, int ticks) {
        try {
            Field field = LivingEntity.class.getDeclaredField("itemUseTimeLeft");
            field.setAccessible(true);
            field.setInt(entity, ticks);
        } catch (ReflectiveOperationException e) {
            throw new GameTestException("LivingEntity has no itemUseTimeLeft: " + e);
        }
    }

    private static ApprenticeWandState select(ApprenticeWandState state, WandSpell spell) {
        return new ApprenticeWandState(state.mana(), state.unlock(spell).unlockedMask(), spell.ordinal());
    }

    private static int mana(ItemStack wand) {
        return ApprenticeWands.state(wand).mana();
    }

    private static boolean coolingDown(ServerPlayerEntity caster) {
        return caster.getItemCooldownManager().isCoolingDown(SparkDlcItems.apprenticeWand());
    }

    private static int wands(ServerPlayerEntity player) {
        int count = 0;
        for (int slot = 0; slot < player.getInventory().size(); slot++) {
            ItemStack stack = player.getInventory().getStack(slot);
            if (ApprenticeWands.isWand(stack)) {
                count += stack.getCount();
            }
        }
        return count;
    }

    private static ItemStack firstWand(ServerPlayerEntity player) {
        for (int slot = 0; slot < player.getInventory().size(); slot++) {
            ItemStack stack = player.getInventory().getStack(slot);
            if (ApprenticeWands.isWand(stack)) {
                return stack;
            }
        }
        throw new GameTestException("no wand");
    }

    private static int dropped(Stage stage, ServerPlayerEntity near, Item item) {
        int count = 0;
        for (ItemEntity entity : stage.world.getEntitiesByClass(ItemEntity.class, near.getBoundingBox().expand(4.0),
                entity -> !entity.isRemoved() && entity.getStack().isOf(item))) {
            count += entity.getStack().getCount();
        }
        return count;
    }

    private static void discardDrops(Stage stage) {
        stage.world.getEntitiesByClass(ItemEntity.class, new Box(stage.centre, stage.centre).expand(16.0), entity -> true)
                .forEach(Entity::discard);
    }

    private static void hold(ServerPlayerEntity player, ItemStack stack) {
        player.getInventory().selectedSlot = 0;
        player.getInventory().setStack(0, stack);
    }

    /** Level east, along the line to a player standing 4 blocks east. / 水平朝东，对准东边 4 格处站立的玩家。 */
    private static void aimEast(ServerPlayerEntity player) {
        aim(player, -90.0F);
    }

    private static void aim(ServerPlayerEntity player, float yaw) {
        player.setYaw(yaw);
        player.setHeadYaw(yaw);
        player.prevYaw = yaw;
        player.setPitch(0.0F);
        player.prevPitch = 0.0F;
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
        private final Map<UUID, ServerPlayerEntity> online;
        private final List<ServerPlayerEntity> cast = new ArrayList<>();
        private final List<ServerPlayerEntity> inWorld = new ArrayList<>();
        private final GameWorldComponent.GameStatus statusBefore;
        private final boolean modeBefore;

        Stage(TestContext context, boolean healthMode) {
            world = context.getWorld();
            game = GameWorldComponent.KEY.get(world);
            mode = HealthModeComponent.KEY.get(world.getServer().getScoreboard());
            online = onlinePlayers(world);
            statusBefore = game.getGameStatus();
            modeBefore = mode.isEnabled();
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
            ServerPlayerEntity player = newPlayer(world, name, heard);
            player.setPosition(centre.add(east, 0.0, south));
            game.addRole(player, role);
            cast.add(player);
            check(world.spawnEntity(player) && world.getPlayers().contains(player), name + " is in the world");
            inWorld.add(player);
            online.put(player.getUuid(), player);
            check(GameFunctions.isPlayerPlayingAndAlive(player), "the faked round counts " + name + " as alive");
            return player;
        }

        /** Takes a player off Wathe's dead list. / 把玩家移出 Wathe 的死亡名单。 */
        void alive(ServerPlayerEntity player) {
            ((GameWorldComponentAccessor) game).sparkdlc$getDeadPlayers().remove(player.getUuid());
            check(GameFunctions.isPlayerPlayingAndAlive(player), "the player is alive again");
        }

        void restore() {
            stopRecording();
            for (ServerPlayerEntity player : cast) {
                UUID uuid = player.getUuid();
                if (player.isUsingItem()) {
                    player.clearActiveItem();
                }
                world.getEntitiesByClass(PlayerBodyEntity.class, new Box(centre, centre).expand(24.0),
                        corpse -> !corpse.isRemoved() && uuid.equals(corpse.getPlayerUuid())).forEach(Entity::discard);
                BodyHealthComponent.KEY.get(player).restoreAll();
                online.remove(uuid, player);
                game.getRoles().remove(uuid);
                game.getGameProfiles().remove(uuid);
                ((GameWorldComponentAccessor) game).sparkdlc$getDeadPlayers().remove(uuid);
            }
            for (ServerPlayerEntity player : inWorld) {
                player.remove(Entity.RemovalReason.DISCARDED);
            }
            if (game.getGameStatus() != statusBefore) {
                game.setGameStatus(statusBefore);
            }
            mode.setEnabled(modeBefore);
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

    /** Vanilla's map of online players by UUID; see {@code AnyHolderFiveItemsGameTest#onlinePlayers}. / 原版在线玩家表。 */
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
     * translation key of every chat or action-bar line it is sent.
     * 一名新的服务端玩家，经由不发送任何数据的处理器连接；给出 {@code heard} 时还会记下发给它的每条聊天或动作栏文本的翻译键。
     */
    private static ServerPlayerEntity newPlayer(ServerWorld world, String name, @Nullable List<String> heard) {
        UUID uuid = UUID.nameUUIDFromBytes(("sparkdlc-gametest-apprentice-wand-" + name).getBytes(StandardCharsets.UTF_8));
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
