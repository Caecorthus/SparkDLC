package dev.caecorthus.sparkdlc.gametest;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.SparkDlcDeathReasons;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.caecorthus.sparkdlc.entity.ThrowingKnifeEntity;
import dev.caecorthus.sparkdlc.health.BodyDamageRules;
import dev.caecorthus.sparkdlc.health.BodyDamageService;
import dev.caecorthus.sparkdlc.health.BodyHealthComponent;
import dev.caecorthus.sparkdlc.health.BodyHealthRules;
import dev.caecorthus.sparkdlc.health.BodyPart;
import dev.caecorthus.sparkdlc.health.HealthModeComponent;
import dev.caecorthus.sparkdlc.health.condition.BodyConditionComponent;
import dev.caecorthus.sparkdlc.health.condition.BodyConditionRules;
import dev.caecorthus.sparkdlc.health.condition.BodyConditionService;
import dev.caecorthus.sparkdlc.health.hitbox.BodyHitboxRules;
import dev.caecorthus.sparkdlc.health.hitbox.BodyHitboxes;
import dev.caecorthus.sparkdlc.item.blade.BladeRules;
import dev.caecorthus.sparkdlc.item.knife.WatheKnife;
import dev.caecorthus.sparkdlc.item.shisiye.ShisiyeItem;
import dev.caecorthus.sparkdlc.item.throwingknife.ThrowingKnifeRules;
import dev.caecorthus.sparkdlc.mixin.wathe.GameWorldComponentAccessor;
import dev.caecorthus.sparkdlc.role.civilian.guardianangel.GuardianAngelEffects;
import dev.caecorthus.sparkdlc.role.civilian.saint.SaintKarmaService;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.api.event.KillPlayer;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.entity.PlayerBodyEntity;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.item.CocktailItem;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.projectile.PersistentProjectileEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.network.ClientConnection;
import net.minecraft.network.NetworkSide;
import net.minecraft.network.PacketCallbacks;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.common.SyncedClientOptions;
import net.minecraft.network.packet.c2s.play.PlayerActionC2SPacket;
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
import net.minecraft.util.TypedActionResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The Maid Sakuya's two shop items work for whoever holds them (owner 2026-12-01: a standalone item is never bound to a
 * role); every thrower and drinker here is a plain Civilian or a Killer. 十四夜 is a Wathe cocktail that leaves the hand
 * and gives Speed X for 20 s. The Throwing Knife is a Wathe knife to its use key (owner 2026-12-11: a charged release
 * throws nothing; its stab is checked in {@code KnifeBladeGameTest}) and flies on the drop key (the vanilla drop action
 * through the real network handler), leaves the hand, cannot be picked up, and its hit is one attack: an outright kill
 * in classic mode credited to the thrower with {@code sparkdlc:throwing_knife}, and in health mode 1.5 times a knife
 * stab (10.5) on the part its flight enters (a leg is wounded, the head dies by the knife's own kill). Outside the
 * round the drop key throws nothing.
 *
 * <p>Friendly fire (owner 2026-12-11, {@code InnocentKillPunishment}): a thrower of the civilian side whose knife really
 * kills a player of the civilian side dies of {@code wathe:shot_innocent} right after, with no killer; the rule reads
 * the two sides, never the role (one Maid Sakuya throws here to show it). A killer's knife, a knife that kills a
 * killer, a wound and a hit a shield took cost the thrower nothing; a wound that bleeds out costs him then.</p>
 *
 * <p>The harness is that of {@code ApprenticeWandGameTest}: real server players that never join, put into the world
 * and listed as online for the test's span; each test runs in one server task and a {@code finally} puts every global
 * back. A thrown knife is flown by ticking it by hand, as {@code ProjectileBodyHitGameTest} flies the shuriken.</p>
 *
 * 女仆长咲夜商店里的两件物品谁持有谁能用（所有者 2026-12-01：单独作为物品的东西永远不绑定角色）；这里的投掷者与饮用者都是普通
 * 平民或杀手。十四夜是 Wathe 的鸡尾酒，喝完离手并给予 20 秒速度 X。飞刀的使用键是 Wathe 小刀的（所有者 2026-12-11：蓄满松手
 * 不投出任何东西；其刺击在 {@code KnifeBladeGameTest} 中检验），按丢弃键时飞出（经真实网络处理器的原版丢弃动作），离手、无法
 * 拾取，其命中是一次攻击：原模式下直接击杀，记在投掷者名下，死因 {@code sparkdlc:throwing_knife}；血量模式下对其飞行轨迹进入的
 * 部位造成小刀刺击的 1.5 倍（10.5）（腿部受伤，头部经飞刀自身的击杀致死）。对局之外按丢弃键不会投出任何东西。
 *
 * <p>误杀（所有者 2026-12-11，{@code InnocentKillPunishment}）：平民一方的投掷者的飞刀真正杀死平民一方的玩家后，投掷者随即死于
 * {@code wathe:shot_innocent}，没有击杀者；规则只读取双方阵营，从不读取职业（这里有一名女仆长咲夜投掷以证明这一点）。杀手的飞刀、
 * 杀死杀手的飞刀、伤势以及被护盾接下的命中都不让投掷者付出代价；流血致死的伤口则在那时让他付出代价。</p>
 *
 * <p>测试支架沿用 {@code ApprenticeWandGameTest}：从未加入的真实服务端玩家，被放入世界并在测试期间列为在线；每个测试在一个服务器
 * 任务中运行，并在 {@code finally} 中恢复所有全局状态。投出的飞刀由手动 tick 驱动飞行，与 {@code ProjectileBodyHitGameTest}
 * 驱动手里剑的方式相同。</p>
 */
public final class ThrowingKnifeGameTest implements FabricGameTest {
    private static final int FULL_POOL = BodyHealthRules.TOTAL_MAX;
    private static final double LEG_HEIGHT = 0.35;
    private static final double ABDOMEN_HEIGHT = 0.85;
    private static final double HEAD_HEIGHT = 1.62;
    /** Every death Wathe committed while a {@link Stage} was open. / {@link Stage} 打开期间 Wathe 落定的每一次死亡。 */
    private static final List<Kill> KILLS = new ArrayList<>();
    private static boolean listening;
    private static boolean recording;

    private record Kill(ServerPlayerEntity victim, @Nullable ServerPlayerEntity killer, Identifier reason) {
    }

    // ---- 十四夜 / Shisiye ----

    /**
     * A Civilian and a Killer drink 十四夜: Speed X (amplifier 9) for 400 ticks, the glass is gone, and it is a Wathe
     * cocktail. / 平民与杀手喝下十四夜：400 刻速度 X（等级参数 9），杯子没了，且它是 Wathe 的鸡尾酒。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aCivilianAndAKillerDrinkShisiye(TestContext context) {
        Stage stage = new Stage(context, false);
        try {
            check(SparkDlcItems.shisiye() instanceof CocktailItem, "十四夜 is a Wathe cocktail");
            for (Role role : List.of(WatheRoles.CIVILIAN, WatheRoles.KILLER)) {
                ServerPlayerEntity drinker = stage.join("drink_" + role.identifier().getPath(), role, 0.0, 0.0);
                ItemStack drink = new ItemStack(SparkDlcItems.shisiye());
                hold(drinker, drink);
                TypedActionResult<ItemStack> sip = drink.use(stage.world, drinker, Hand.MAIN_HAND);
                check(sip.getResult().isAccepted() && drinker.isUsingItem(), role.identifier() + " starts drinking");
                drinker.clearActiveItem();
                drink.finishUsing(stage.world, drinker);
                StatusEffectInstance speed = drinker.getStatusEffect(StatusEffects.SPEED);
                check(speed != null && speed.getAmplifier() == ShisiyeItem.SPEED_AMPLIFIER && speed.getAmplifier() == 9
                                && speed.getDuration() == 400,
                        role.identifier() + " gets Speed X for 20 s: " + speed);
                check(drink.isEmpty() && drinker.getMainHandStack().isEmpty(), "the glass is drunk up");
                check(stage.game.getRole(drinker) == role, "the drinker's role is untouched");
                drinker.removeStatusEffect(StatusEffects.SPEED);
            }
        } finally {
            stage.restore();
        }
        context.complete();
    }

    // ---- Throwing Knife, a release keeps it, the drop key throws it / 飞刀，松手留在手中，丢弃键投出 ----

    /**
     * Health mode off: a Civilian's and a Killer's knife kill outright; the Civilian, who killed a Civilian, dies of
     * {@code shot_innocent} right after, the Killer lives. / 血量模式关闭：平民与杀手的飞刀直接击杀；杀死平民的平民随即死于
     * {@code shot_innocent}，杀手活着。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aCivilianAndAKillerThrowTheKnifeInClassicMode(TestContext context) {
        throwByOtherRoles(context, false);
    }

    /**
     * Health mode on: a knife at the head still kills, by the knife's own kill, and the friendly-fire rule is the same.
     * 血量模式开启：打中头部的飞刀仍然经飞刀自身的击杀致死，误杀规则相同。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aCivilianAndAKillerThrowTheKnifeInHealthMode(TestContext context) {
        throwByOtherRoles(context, true);
    }

    private static void throwByOtherRoles(TestContext context, boolean healthMode) {
        Stage stage = new Stage(context, healthMode);
        try {
            for (Role role : List.of(WatheRoles.CIVILIAN, WatheRoles.KILLER)) {
                String tag = (role == WatheRoles.CIVILIAN ? "civ" : "kil") + (healthMode ? "_h" : "");
                double south = role == WatheRoles.CIVILIAN ? -2.0 : 2.0;
                ServerPlayerEntity thrower = stage.join("tk_" + tag + "_thrower", role, -2.0, south);
                ServerPlayerEntity target = stage.join("tk_" + tag + "_target", WatheRoles.CIVILIAN, 2.0, south);
                ItemStack knife = new ItemStack(SparkDlcItems.throwingKnife());
                hold(thrower, knife);
                aimEast(thrower);

                // A charged release is a Wathe knife's (owner 2026-12-11): nothing flies, the knife stays.
                // 蓄满松手是 Wathe 小刀的松手（所有者 2026-12-11）：什么都没飞出去，飞刀留在手中。
                release(thrower, WatheKnife.WINDUP_TICKS);
                check(knives(stage, thrower).isEmpty() && thrower.getMainHandStack() == knife && knife.getCount() == 1,
                        role.identifier() + ": a charged release throws nothing");

                KILLS.clear();
                drop(thrower);
                check(thrower.getMainHandStack().isEmpty(), role.identifier() + ": the knife left the hand");
                ThrowingKnifeEntity thrown = onlyKnife(stage, thrower);
                check(thrown.pickupType == PersistentProjectileEntity.PickupPermission.DISALLOWED,
                        "nobody can pick a thrown knife up");
                fly(thrown);
                check(stage.game.isPlayerDead(target.getUuid()), role.identifier() + "'s knife kills the target"
                        + (healthMode ? " in health mode" : " in classic mode"));
                check(!KILLS.isEmpty() && knifeKill(KILLS.get(0), target, thrower),
                        "as the thrower's kill with the knife's own reason: " + KILLS);
                if (role == WatheRoles.CIVILIAN) {
                    // Friendly fire: the target first, then the thrower, of shot_innocent and by nobody.
                    // 误杀：先是目标，然后是投掷者，死于 shot_innocent，没有击杀者。
                    check(KILLS.size() == 2 && punished(KILLS.get(1), thrower),
                            "a Civilian who killed a Civilian dies of shot_innocent right after: " + KILLS);
                    check(stage.game.isPlayerDead(thrower.getUuid()), "the Civilian thrower is dead");
                } else {
                    check(KILLS.size() == 1 && GameFunctions.isPlayerPlayingAndAlive(thrower),
                            "a Killer's knife is never punished: " + KILLS);
                }
                check(stage.game.getRole(thrower) == role, "the thrower's role is untouched");
            }
        } finally {
            stage.restore();
        }
        context.complete();
    }

    // ---- Throwing Knife, drop key / 飞刀，丢弃键 ----

    /**
     * A Civilian's drop key throws the knife in the main hand (no item entity, the hand is empty) and it kills; outside
     * an active round the same key throws nothing. The target is a Killer, so the thrower is still alive (no friendly
     * fire) when the key is pressed again. / 平民按丢弃键投出主手的飞刀（没有掉落物，手里空了）并击杀；不在进行中的
     * 对局时同一个键不会投出任何东西。目标是杀手，因此再次按键时投掷者仍然活着（没有误杀）。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aCiviliansDropKeyThrowsTheKnife(TestContext context) {
        Stage stage = new Stage(context, false);
        try {
            ServerPlayerEntity thrower = stage.join("q_thrower", WatheRoles.CIVILIAN, -2.0, 0.0);
            ServerPlayerEntity target = stage.join("q_target", WatheRoles.KILLER, 2.0, 0.0);
            hold(thrower, new ItemStack(SparkDlcItems.throwingKnife()));
            aimEast(thrower);
            KILLS.clear();
            drop(thrower);
            check(thrower.getMainHandStack().isEmpty(), "the drop key took the knife from the hand");
            ThrowingKnifeEntity thrown = onlyKnife(stage, thrower);
            fly(thrown);
            check(KILLS.size() == 1 && knifeKill(KILLS.get(0), target, thrower),
                    "the drop-key knife kills as the thrower's: " + KILLS);
            check(GameFunctions.isPlayerPlayingAndAlive(thrower), "a Civilian who killed a Killer lives");

            // Outside an active round: no throw. / 不在进行中的对局：不投掷。
            stage.game.setGameStatus(GameWorldComponent.GameStatus.INACTIVE);
            hold(thrower, new ItemStack(SparkDlcItems.throwingKnife()));
            drop(thrower);
            check(knives(stage, thrower).isEmpty(), "the drop key throws nothing outside an active round");
        } finally {
            stage.restore();
        }
        context.complete();
    }

    /**
     * Hellfire holds the knife (owner 2026-12-16: "迪奥击杀圣徒后不应该能丢出飞刀"): a Killer burning for killing the
     * Saint, whose carried knife the Hellfire keeps on cooldown, throws nothing on the drop key and keeps the knife; once
     * the Hellfire is over the same key throws it. No role is read (the holder is no Dio), and the knife's own cooldown,
     * a stab's on this item, alone stops no throw.
     * 业火锁住飞刀（所有者 2026-12-16：“迪奥击杀圣徒后不应该能丢出飞刀”）：因击杀圣徒而被业火灼烧的杀手，其携带的飞刀被业火保持在
     * 冷却中，按丢弃键什么都投不出去，飞刀留在手里；业火结束后同一个键把它投出。不读取职业（持有者不是迪奥）；仅有飞刀自身的冷却
     * （刺击记在本物品上的冷却）不阻止投掷。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aBurningHolderThrowsNoKnifeUntilTheHellfireIsOver(TestContext context) {
        Stage stage = new Stage(context, false);
        ServerPlayerEntity thrower = null;
        try {
            thrower = stage.join("hf_thrower", WatheRoles.KILLER, -2.0, 0.0);
            Item knife = SparkDlcItems.throwingKnife();
            aimEast(thrower);

            hold(thrower, new ItemStack(knife));
            thrower.getItemCooldownManager().set(knife, 10 * 20);
            drop(thrower);
            check(thrower.getMainHandStack().isEmpty(), "a knife that is merely cooling down is thrown");
            onlyKnife(stage, thrower).discard();
            thrower.getItemCooldownManager().remove(knife);

            ItemStack held = new ItemStack(knife);
            hold(thrower, held);
            check(SaintKarmaService.inflict(thrower, 5 * 20) && thrower.getItemCooldownManager().isCoolingDown(knife),
                    "Hellfire puts the carried knife on cooldown");
            drop(thrower);
            check(knives(stage, thrower).isEmpty() && thrower.getMainHandStack() == held && held.getCount() == 1,
                    "a burning holder throws nothing and keeps the knife");

            SaintKarmaService.clear(thrower);
            drop(thrower);
            check(thrower.getMainHandStack().isEmpty(), "the knife leaves the hand once the Hellfire is over");
            onlyKnife(stage, thrower);
        } finally {
            if (thrower != null) {
                SaintKarmaService.clear(thrower);
            }
            stage.restore();
        }
        context.complete();
    }

    // ---- Throwing Knife on the body-health pool / 血量池上的飞刀 ----

    /**
     * Health mode: a knife at the legs lands 10.5 (1.5 knife stabs) on the leg it enters and kills nobody; a knife at
     * the head kills by the knife's own kill. The victim is a Killer: what a Civilian victim costs the thrower is
     * {@link #aCiviliansKnifeIsPunishedOnlyForAKillInHealthMode}. / 血量模式：打向腿部的飞刀对其进入的腿造成 10.5（1.5 倍
     * 小刀刺击），不致死；打向头部的飞刀经飞刀自身的击杀致死。受害者是杀手：平民受害者让投掷者付出的代价见
     * {@link #aCiviliansKnifeIsPunishedOnlyForAKillInHealthMode}。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aKnifeLandsOnThePartItsFlightEnters(TestContext context) {
        Stage stage = new Stage(context, true);
        try {
            ServerPlayerEntity thrower = stage.join("pool_thrower", WatheRoles.CIVILIAN, -6.0, 0.0);
            ServerPlayerEntity victim = stage.join("pool_victim", WatheRoles.KILLER, 2.0, 0.0);
            BodyHealthComponent body = BodyHealthComponent.KEY.get(victim);
            check(ThrowingKnifeRules.DAMAGE == 10.5F && ThrowingKnifeRules.DAMAGE == BladeRules.KNIFE_STAB_DAMAGE * 1.5F,
                    "a thrown knife deals 1.5 knife stabs: " + ThrowingKnifeRules.DAMAGE);
            Vec3d motion = new Vec3d(0.0, 0.0, -2.5);

            Vec3d at = victim.getPos().add(0.1, LEG_HEIGHT, 2.0);
            BodyPart leg = BodyHitboxRules.resolve(BodyHitboxes.currentPose(victim), at.subtract(motion),
                    at.add(motion)).part();
            check(leg == BodyPart.LEFT_LEG || leg == BodyPart.RIGHT_LEG, "a knife at knee height strikes " + leg);
            int[] expected = expected(victim, leg, ThrowingKnifeRules.DAMAGE);
            KILLS.clear();
            fly(knifeAt(stage, thrower, at, motion));
            check(Arrays.equals(body.snapshot(), expected), "a knife in the leg: expected "
                    + Arrays.toString(expected) + " but was " + Arrays.toString(body.snapshot()));
            check(KILLS.isEmpty() && GameFunctions.isPlayerPlayingAndAlive(victim), "a wounded victim died");
            check(body.totalHealth() < FULL_POOL, "the leg took nothing");

            fly(knifeAt(stage, thrower, victim.getPos().add(0.0, HEAD_HEIGHT, 2.0), motion));
            check(KILLS.size() == 1 && knifeKill(KILLS.get(0), victim, thrower),
                    "a knife in the head kills by the knife's own kill: " + KILLS);
            check(GameFunctions.isPlayerPlayingAndAlive(thrower), "a Civilian who killed a Killer lives");
        } finally {
            stage.restore();
        }
        context.complete();
    }

    // ---- Friendly fire / 误杀 ----

    /**
     * The rule reads the two sides, never the role: a Civilian's knife that kills a Killer costs nothing (one kill, the
     * thrower lives); a Maid Sakuya's knife that kills a Civilian kills her too, of {@code shot_innocent} and by nobody.
     * 规则只读取双方阵营，从不读取职业：平民的飞刀杀死杀手不付出任何代价（一次击杀，投掷者活着）；女仆长咲夜的飞刀杀死平民后，
     * 她也随之死于 {@code shot_innocent}，没有击杀者。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theFriendlyFireRuleReadsTheSidesNotTheRoles(TestContext context) {
        Stage stage = new Stage(context, false);
        try {
            Vec3d motion = new Vec3d(0.0, 0.0, -2.5);
            ServerPlayerEntity civilian = stage.join("ff_civilian", WatheRoles.CIVILIAN, -6.0, -2.0);
            ServerPlayerEntity killer = stage.join("ff_killer", WatheRoles.KILLER, -2.0, 0.0);
            KILLS.clear();
            fly(knifeAt(stage, civilian, killer.getPos().add(0.0, HEAD_HEIGHT, 2.0), motion));
            check(KILLS.size() == 1 && knifeKill(KILLS.get(0), killer, civilian),
                    "a Civilian's knife kills a Killer, and nobody else dies: " + KILLS);
            check(GameFunctions.isPlayerPlayingAndAlive(civilian), "a Civilian who killed a Killer lives");

            ServerPlayerEntity sakuya = stage.join("ff_sakuya", SparkDlcRoles.maidSakuya(), -6.0, 2.0);
            ServerPlayerEntity victim = stage.join("ff_victim", WatheRoles.CIVILIAN, 2.0, 0.0);
            KILLS.clear();
            fly(knifeAt(stage, sakuya, victim.getPos().add(0.0, HEAD_HEIGHT, 2.0), motion));
            check(KILLS.size() == 2 && knifeKill(KILLS.get(0), victim, sakuya) && punished(KILLS.get(1), sakuya),
                    "a Maid Sakuya who killed a Civilian dies of shot_innocent right after: " + KILLS);
            check(stage.game.isPlayerDead(sakuya.getUuid()) && stage.game.isPlayerDead(victim.getUuid()),
                    "both are dead");
            check(GameFunctions.isPlayerPlayingAndAlive(civilian), "the other thrower is untouched");
        } finally {
            stage.restore();
        }
        context.complete();
    }

    /**
     * Health mode, a Civilian's knife on a Civilian: the knife in the leg wounds, nobody dies and nothing is paid; the
     * knife in the head kills, and only then the thrower dies of {@code shot_innocent}. / 血量模式，平民的飞刀打中平民：
     * 打中腿部只造成伤势，无人死亡，也不付出任何代价；打中头部致死，此时投掷者才死于 {@code shot_innocent}。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aCiviliansKnifeIsPunishedOnlyForAKillInHealthMode(TestContext context) {
        Stage stage = new Stage(context, true);
        try {
            ServerPlayerEntity thrower = stage.join("fh_thrower", WatheRoles.CIVILIAN, -6.0, 0.0);
            ServerPlayerEntity victim = stage.join("fh_victim", WatheRoles.CIVILIAN, 2.0, 0.0);
            BodyHealthComponent body = BodyHealthComponent.KEY.get(victim);
            Vec3d motion = new Vec3d(0.0, 0.0, -2.5);

            KILLS.clear();
            fly(knifeAt(stage, thrower, victim.getPos().add(0.1, LEG_HEIGHT, 2.0), motion));
            check(body.totalHealth() < FULL_POOL, "the knife in the leg landed");
            check(KILLS.isEmpty() && GameFunctions.isPlayerPlayingAndAlive(victim)
                            && GameFunctions.isPlayerPlayingAndAlive(thrower),
                    "a wound kills nobody and costs the thrower nothing: " + KILLS);

            fly(knifeAt(stage, thrower, victim.getPos().add(0.0, HEAD_HEIGHT, 2.0), motion));
            check(KILLS.size() == 2 && knifeKill(KILLS.get(0), victim, thrower) && punished(KILLS.get(1), thrower),
                    "the knife in the head kills, then the thrower dies of shot_innocent: " + KILLS);
            check(stage.game.isPlayerDead(thrower.getUuid()), "the Civilian thrower is dead");
        } finally {
            stage.restore();
        }
        context.complete();
    }

    /**
     * Health mode, the late path: a knife in the abdomen of a Civilian whose pool is doubled (as a feature that scales
     * the pool does) wounds it heavily without destroying it, so the wound bleeds whatever the roll and owes the
     * punishment; nothing is paid at the hit. When that bleeding kills, the death is a bleed-out credited to the thrower,
     * and the thrower dies of {@code shot_innocent}.
     * 血量模式下迟到的路径：飞刀打中血量池翻倍（与缩放血量池的功能相同）的平民的腹部，造成重伤但不打废它，因此无论掷骰结果如何
     * 伤口都会出血，并欠下惩罚；命中时不付出任何代价。该出血致死时，死亡是记在投掷者名下的流血致死，投掷者死于
     * {@code shot_innocent}。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aCiviliansKnifeWoundThatBleedsOutIsPunishedThen(TestContext context) {
        Stage stage = new Stage(context, true);
        try {
            ServerPlayerEntity thrower = stage.join("fb_thrower", WatheRoles.CIVILIAN, -6.0, 0.0);
            ServerPlayerEntity victim = stage.join("fb_victim", WatheRoles.CIVILIAN, 2.0, 0.0);
            BodyHealthComponent body = BodyHealthComponent.KEY.get(victim);
            BodyConditionComponent condition = BodyConditionComponent.KEY.get(victim);
            body.scaleMaxAndFill(2.0);
            Vec3d motion = new Vec3d(0.0, 0.0, -2.5);
            Vec3d at = victim.getPos().add(0.0, ABDOMEN_HEIGHT, 2.0);
            BodyPart struck = BodyHitboxRules.resolve(BodyHitboxes.currentPose(victim), at.subtract(motion),
                    at.add(motion)).part();
            check(struck == BodyPart.ABDOMEN, "a knife at belly height strikes " + struck);
            int before = body.health(BodyPart.ABDOMEN);

            KILLS.clear();
            fly(knifeAt(stage, thrower, at, motion));
            int lost = before - body.health(BodyPart.ABDOMEN);
            check(lost >= (int) BodyConditionRules.BLEED_POINTS_PER_TIER && body.health(BodyPart.ABDOMEN) > 0,
                    "the knife wounds the abdomen heavily without destroying it: lost " + lost);
            // The wounds of this tick, rolled with the service's own roller. / 用服务自己的掷骰器对本刻的伤口掷骰。
            BodyConditionService.settleWounds();
            check(condition.isBleeding(BodyPart.ABDOMEN)
                            && thrower.getUuid().equals(condition.credit(BodyPart.ABDOMEN)),
                    "the abdomen bleeds, credited to the thrower");
            check(condition.owesOnBleedOut(BodyPart.ABDOMEN), "the wound owes the punishment on a bleed-out");
            check(KILLS.isEmpty() && GameFunctions.isPlayerPlayingAndAlive(thrower),
                    "a wound costs the thrower nothing at the hit: " + KILLS);

            // One point of chest left: the abdomen's next bleed tick kills. / 胸部只剩 1 点：腹部的下一次出血跳伤致死。
            body.setHealth(BodyPart.CHEST, 1);
            int interval = BodyConditionRules.bleedInterval(condition.bleedingTier(BodyPart.ABDOMEN));
            for (int tick = 0; tick < interval && GameFunctions.isPlayerPlayingAndAlive(victim); tick++) {
                BodyConditionService.tick(victim);
            }
            check(KILLS.size() == 2 && KILLS.get(0).victim() == victim && KILLS.get(0).killer() == thrower
                            && SparkDlcDeathReasons.BLEED_OUT.equals(KILLS.get(0).reason())
                            && punished(KILLS.get(1), thrower),
                    "the victim bleeds out as the thrower's, then the thrower dies of shot_innocent: " + KILLS);
            check(stage.game.isPlayerDead(thrower.getUuid()), "the Civilian thrower is dead");
        } finally {
            stage.restore();
        }
        context.complete();
    }

    /** Health mode off: a shield takes the knife, nobody dies, nothing is paid. / 血量模式关闭：护盾接下飞刀，无人死亡，不付代价。 */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aCivilianSavedByAShieldCostsTheThrowerNothingInClassicMode(TestContext context) {
        throwAtAShieldedCivilian(context, false);
    }

    /** Health mode on: the same, and the pool stays whole. / 血量模式开启：相同，且血量池完好。 */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aCivilianSavedByAShieldCostsTheThrowerNothingInHealthMode(TestContext context) {
        throwAtAShieldedCivilian(context, true);
    }

    /**
     * A Civilian's knife at the head of a Civilian who carries the Guardian Angel's shield: the shield takes the whole
     * attack and is spent, nobody dies and the thrower pays nothing; the next knife, with the shield gone, kills, and
     * then the thrower dies of {@code shot_innocent}. / 平民的飞刀打向带有守护天使护盾的平民的头部：护盾接下整次攻击并被
     * 消耗，无人死亡，投掷者不付出任何代价；护盾没了之后的下一把飞刀致死，此时投掷者死于 {@code shot_innocent}。
     */
    private static void throwAtAShieldedCivilian(TestContext context, boolean healthMode) {
        Stage stage = new Stage(context, healthMode);
        try {
            String tag = healthMode ? "fs_h" : "fs";
            ServerPlayerEntity thrower = stage.join(tag + "_thrower", WatheRoles.CIVILIAN, -6.0, 0.0);
            ServerPlayerEntity victim = stage.join(tag + "_victim", WatheRoles.CIVILIAN, 2.0, 0.0);
            Vec3d motion = new Vec3d(0.0, 0.0, -2.5);
            Vec3d head = victim.getPos().add(0.0, HEAD_HEIGHT, 2.0);
            victim.addStatusEffect(new StatusEffectInstance(GuardianAngelEffects.guardianShield(), 200));
            check(victim.hasStatusEffect(GuardianAngelEffects.guardianShield()), "the victim carries the shield");

            KILLS.clear();
            fly(knifeAt(stage, thrower, head, motion));
            check(!victim.hasStatusEffect(GuardianAngelEffects.guardianShield()),
                    "the shield took the knife and is spent");
            check(KILLS.isEmpty() && GameFunctions.isPlayerPlayingAndAlive(victim)
                            && GameFunctions.isPlayerPlayingAndAlive(thrower),
                    "a saved victim costs the thrower nothing: " + KILLS);
            check(BodyHealthComponent.KEY.get(victim).totalHealth() == FULL_POOL, "the victim's pool is whole");

            fly(knifeAt(stage, thrower, head, motion));
            check(KILLS.size() == 2 && knifeKill(KILLS.get(0), victim, thrower) && punished(KILLS.get(1), thrower),
                    "with the shield gone the knife kills, then the thrower dies of shot_innocent: " + KILLS);
        } finally {
            stage.restore();
        }
        context.complete();
    }

    // ---- Helpers / 辅助 ----

    /** {@code victim} killed by {@code thrower} with the knife's own reason. / {@code victim} 被 {@code thrower} 以飞刀自身的死因击杀。 */
    private static boolean knifeKill(Kill kill, ServerPlayerEntity victim, ServerPlayerEntity thrower) {
        return kill.victim() == victim && kill.killer() == thrower
                && kill.reason() == SparkDlcDeathReasons.THROWING_KNIFE;
    }

    /**
     * The friendly-fire punishment of {@code thrower}: dead of Wathe's {@code shot_innocent}, by nobody.
     * {@code thrower} 的误杀惩罚：死于 Wathe 的 {@code shot_innocent}，没有击杀者。
     */
    private static boolean punished(Kill kill, ServerPlayerEntity thrower) {
        return kill.victim() == thrower && kill.killer() == null
                && GameConstants.DeathReasons.SHOT_INNOCENT.equals(kill.reason());
    }

    /**
     * One charge and release as a player's: the knife's own {@code use} raises it, the use time left is wound forward
     * by {@code heldTicks} and {@code stopUsingItem} releases. / 按玩家的方式蓄力并松开一次：飞刀自身的 {@code use} 举起它，
     * 剩余使用时间向前拨 {@code heldTicks}，再由 {@code stopUsingItem} 松手。
     */
    private static void release(ServerPlayerEntity thrower, int heldTicks) {
        ItemStack knife = thrower.getMainHandStack();
        TypedActionResult<ItemStack> charge = knife.use(thrower.getServerWorld(), thrower, Hand.MAIN_HAND);
        check(charge.getResult().isAccepted() && thrower.isUsingItem() && thrower.getActiveItem() == knife,
                "the knife is raised: " + charge.getResult());
        setUseTimeLeft(thrower, thrower.getItemUseTimeLeft() - heldTicks);
        thrower.stopUsingItem();
        check(!thrower.isUsingItem(), "the knife is let go");
    }

    /** The drop key, as the client sends it. / 丢弃键，与客户端发送的一致。 */
    private static void drop(ServerPlayerEntity player) {
        player.networkHandler.onPlayerAction(new PlayerActionC2SPacket(PlayerActionC2SPacket.Action.DROP_ITEM,
                BlockPos.ORIGIN, Direction.DOWN));
    }

    private static ThrowingKnifeEntity knifeAt(Stage stage, ServerPlayerEntity thrower, Vec3d at, Vec3d motion) {
        ThrowingKnifeEntity knife = new ThrowingKnifeEntity(stage.world, thrower,
                new ItemStack(SparkDlcItems.throwingKnife()));
        knife.setPosition(at);
        knife.setVelocity(motion);
        check(stage.world.spawnEntity(knife), "the knife is in the world");
        return knife;
    }

    /** Ticks a knife until it is gone (at most two seconds), then takes it away. / 让飞刀飞到消失（最多两秒），随后移除。 */
    private static void fly(ThrowingKnifeEntity knife) {
        for (int tick = 0; tick < 40 && !knife.isRemoved(); tick++) {
            knife.tick();
        }
        if (!knife.isRemoved()) {
            knife.discard();
        }
    }

    private static List<ThrowingKnifeEntity> knives(Stage stage, ServerPlayerEntity thrower) {
        return stage.world.getEntitiesByClass(ThrowingKnifeEntity.class, new Box(stage.centre, stage.centre).expand(16.0),
                knife -> !knife.isRemoved() && knife.getOwner() == thrower);
    }

    private static ThrowingKnifeEntity onlyKnife(Stage stage, ServerPlayerEntity thrower) {
        List<ThrowingKnifeEntity> knives = knives(stage, thrower);
        check(knives.size() == 1, "one knife flies: " + knives);
        return knives.get(0);
    }

    /** The pool after {@code amount} on {@code part} through what {@code victim} wears now. / 承受后的血量池。 */
    private static int[] expected(ServerPlayerEntity victim, BodyPart part, float amount) {
        int[] pool = BodyHealthComponent.KEY.get(victim).snapshot();
        float[] passThrough = BodyDamageService.armorPassThrough(victim, amount);
        if (passThrough == null) {
            BodyDamageRules.apply(pool, EnumSet.of(part), BodyDamageRules.fromVanilla(amount));
        } else {
            BodyDamageRules.apply(pool, EnumSet.of(part), BodyDamageRules.fromVanilla(amount), passThrough);
        }
        return pool;
    }

    /** See {@code ApprenticeWandGameTest#setUseTimeLeft}. / 见 {@code ApprenticeWandGameTest#setUseTimeLeft}。 */
    private static void setUseTimeLeft(LivingEntity entity, int ticks) {
        try {
            Field field = LivingEntity.class.getDeclaredField("itemUseTimeLeft");
            field.setAccessible(true);
            field.setInt(entity, ticks);
        } catch (ReflectiveOperationException e) {
            throw new GameTestException("LivingEntity has no itemUseTimeLeft: " + e);
        }
    }

    private static void hold(ServerPlayerEntity player, ItemStack stack) {
        player.getInventory().selectedSlot = 0;
        player.getInventory().setStack(0, stack);
    }

    /** Level east, along the line to a player standing east. / 水平朝东，对准站在东边的玩家。 */
    private static void aimEast(ServerPlayerEntity player) {
        float yaw = -90.0F;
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
        private final GameWorldComponent.GameStatus statusBefore;
        private final boolean modeBefore;
        private final boolean pvpBefore;

        Stage(TestContext context, boolean healthMode) {
            world = context.getWorld();
            game = GameWorldComponent.KEY.get(world);
            mode = HealthModeComponent.KEY.get(world.getServer().getScoreboard());
            online = onlinePlayers(world);
            statusBefore = game.getGameStatus();
            modeBefore = mode.isEnabled();
            pvpBefore = world.getServer().isPvpEnabled();
            centre = Vec3d.ofBottomCenter(context.getAbsolutePos(new BlockPos(4, 2, 4)));
            // See BodyDamageGameTest.Round: a test may start inside the fade of Wathe's own stop at server start.
            // 见 BodyDamageGameTest.Round：测试可能在服务器启动时 Wathe 自身停止流程的淡出期间开始。
            if (statusBefore == GameWorldComponent.GameStatus.STOPPING && game.getRoles().isEmpty()) {
                game.setGameStatus(GameWorldComponent.GameStatus.INACTIVE);
            }
            check(!game.isRunning(), "no round runs when a test starts: " + statusBefore);
            mode.setEnabled(healthMode);
            // Vanilla's projectiles ask whether the thrower may hurt the player at all. / 原版投射物会询问投掷者能否伤害该玩家。
            world.getServer().setPvpEnabled(true);
            game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
            startRecording();
        }

        /** A living participant standing {@code east} / {@code south} of the centre. / 站在中央东南偏移处的存活参与者。 */
        ServerPlayerEntity join(String name, Role role, double east, double south) {
            ServerPlayerEntity player = newPlayer(world, name);
            player.setPosition(centre.add(east, 0.0, south));
            game.addRole(player, role);
            cast.add(player);
            check(world.spawnEntity(player) && world.getPlayers().contains(player), name + " is in the world");
            online.put(player.getUuid(), player);
            check(GameFunctions.isPlayerPlayingAndAlive(player), "the faked round counts " + name + " as alive");
            return player;
        }

        void restore() {
            stopRecording();
            // Only what this stage left: its cast's knives, in flight or dropped. / 只清理本舞台留下的东西：其参与者的飞刀，飞行中或掉落的。
            world.getEntitiesByClass(ThrowingKnifeEntity.class, new Box(centre, centre).expand(48.0),
                    knife -> cast.contains(knife.getOwner())).forEach(Entity::discard);
            world.getEntitiesByClass(net.minecraft.entity.ItemEntity.class, new Box(centre, centre).expand(8.0),
                    item -> ThrowingKnifeRules.isKnife(item.getStack())).forEach(Entity::discard);
            for (ServerPlayerEntity player : cast) {
                UUID uuid = player.getUuid();
                if (player.isUsingItem()) {
                    player.clearActiveItem();
                }
                world.getEntitiesByClass(PlayerBodyEntity.class, new Box(centre, centre).expand(24.0),
                        corpse -> !corpse.isRemoved() && uuid.equals(corpse.getPlayerUuid())).forEach(Entity::discard);
                BodyConditionService.reset(player);
                BodyHealthComponent.KEY.get(player).restoreAll();
                player.removeStatusEffect(GuardianAngelEffects.guardianShield());
                online.remove(uuid, player);
                game.getRoles().remove(uuid);
                game.getGameProfiles().remove(uuid);
                ((GameWorldComponentAccessor) game).sparkdlc$getDeadPlayers().remove(uuid);
                player.remove(Entity.RemovalReason.DISCARDED);
            }
            if (game.getGameStatus() != statusBefore) {
                game.setGameStatus(statusBefore);
            }
            mode.setEnabled(modeBefore);
            world.getServer().setPvpEnabled(pvpBefore);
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

    private static ServerPlayerEntity newPlayer(ServerWorld world, String name) {
        UUID uuid = UUID.nameUUIDFromBytes(("sparkdlc-gametest-throwing-knife-" + name).getBytes(StandardCharsets.UTF_8));
        ServerPlayerEntity player = new ServerPlayerEntity(world.getServer(), world, new GameProfile(uuid, name),
                SyncedClientOptions.createDefault());
        new SilentNetworkHandler(player);
        check(player.networkHandler != null && !player.isSpectator() && !player.isCreative(),
                "a new server player is connected and in survival");
        return player;
    }

    /** Sends nothing; its superclass makes it the player's handler. / 不发送任何数据；其父类会把它设为该玩家的处理器。 */
    private static final class SilentNetworkHandler extends ServerPlayNetworkHandler {
        SilentNetworkHandler(ServerPlayerEntity player) {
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
