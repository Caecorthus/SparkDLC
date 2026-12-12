package dev.caecorthus.sparkdlc.gametest;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.SparkDlcDeathReasons;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.caecorthus.sparkdlc.health.BodyHealthComponent;
import dev.caecorthus.sparkdlc.health.BodyHealthRules;
import dev.caecorthus.sparkdlc.health.HealthModeComponent;
import dev.caecorthus.sparkdlc.item.areagrenade.AreaGrenadeAreas;
import dev.caecorthus.sparkdlc.item.areagrenade.AreaGrenadeEffects;
import dev.caecorthus.sparkdlc.item.areagrenade.AreaGrenadeEntity;
import dev.caecorthus.sparkdlc.item.areagrenade.AreaGrenadeKind;
import dev.caecorthus.sparkdlc.item.areagrenade.AreaGrenadeRules;
import dev.caecorthus.sparkdlc.mixin.wathe.GameWorldComponentAccessor;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.api.event.KillPlayer;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.entity.PlayerBodyEntity;
import dev.doctor4t.wathe.game.GameFunctions;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.entity.Entity;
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
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The Slime and Incendiary Grenades work for whoever holds them (owner 2026-12-01: a standalone item is never bound to
 * a role): every thrower here is a plain Civilian or a Killer. A release throws; the grenade lands and opens its area.
 * The slime slows and grounds the players inside, never the thrower; the incendiary kills a player standing 2 s inside
 * in classic mode (credited to the thrower, {@code sparkdlc:incendiary_grenade}) and burns the pool every 5 ticks in
 * health mode (a full base pool dies on the 8th burn). A player outside the radius, and one a faction policy shields
 * from the thrower, are untouched.
 *
 * <p>The harness is that of {@code ThrowingKnifeGameTest}: real server players that never join, put into the world and
 * listed as online for the test's span; each test runs in one server task (so no other test of the batch sees its fake
 * round) and a {@code finally} puts every global back. The grenade is flown and the areas are stepped by hand, the
 * areas through their own end-of-world-tick step {@link AreaGrenadeAreas#tick}.</p>
 *
 * 粘液弹与燃烧弹谁持有谁能用（所有者 2026-12-01：单独作为物品的东西永远不绑定角色）：这里的投掷者都是普通平民或杀手。松手即投出；
 * 手雷落地并打开区域。粘液让区域内的玩家变慢且跳不起来，从不影响投掷者；燃烧弹在原模式下杀死在区域内站满 2 秒的玩家（记在投掷者
 * 名下，死因 {@code sparkdlc:incendiary_grenade}），血量模式下每 5 刻灼烧一次血量池（满额基础血量池在第 8 次灼烧时死亡）。半径之外的
 * 玩家，以及阵营策略保护、使投掷者无法影响的玩家，都不受影响。
 *
 * <p>测试支架沿用 {@code ThrowingKnifeGameTest}：从未加入的真实服务端玩家，被放入世界并在测试期间列为在线；每个测试在一个服务器
 * 任务中运行（同批次的其他测试看不到它伪造的对局），并在 {@code finally} 中恢复所有全局状态。手雷的飞行与区域的推进都由手动驱动，
 * 区域经其自身的世界刻末步骤 {@link AreaGrenadeAreas#tick} 推进。</p>
 */
public final class AreaGrenadeGameTest implements FabricGameTest {
    private static final int FULL_POOL = BodyHealthRules.TOTAL_MAX;
    /** Every death Wathe committed while a {@link Stage} was open. / {@link Stage} 打开期间 Wathe 落定的每一次死亡。 */
    private static final List<Kill> KILLS = new ArrayList<>();
    /** Targets the test policy shields from every area grenade. / 测试策略使其免受区域手雷影响的目标。 */
    private static final Set<UUID> SHIELDED = ConcurrentHashMap.newKeySet();
    private static boolean listening;
    private static boolean recording;
    private static boolean policyRegistered;

    private record Kill(ServerPlayerEntity victim, @Nullable ServerPlayerEntity killer, Identifier reason) {
    }

    // ---- Any holder / 任何持有者 ----

    /**
     * A Civilian and a Killer throw a Slime Grenade at their feet: it leaves the hand, lands, and the target beside
     * them is slowed and cannot jump while the thrower, inside too, is not. / 平民与杀手把粘液弹扔在脚下：它离手、落地，
     * 身旁的目标变慢且跳不起来，同样在区域内的投掷者则不受影响。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aCivilianAndAKillerThrowTheSlimeGrenade(TestContext context) {
        Stage stage = new Stage(context, false);
        try {
            for (Role role : List.of(WatheRoles.CIVILIAN, WatheRoles.KILLER)) {
                String tag = role == WatheRoles.CIVILIAN ? "civ" : "kil";
                double south = throwRowOffset(role);
                ServerPlayerEntity thrower = stage.join("sg_" + tag + "_thrower", role, 0.0, south);
                ServerPlayerEntity target = stage.join("sg_" + tag + "_target", WatheRoles.CIVILIAN, 2.0, south);
                throwAtFeet(stage, thrower, SparkDlcItems.slimeGrenade(), AreaGrenadeKind.SLIME);
                AreaGrenadeAreas.tick(stage.world);
                checkSlimed(target, true, role.identifier() + "'s slime: the target");
                checkSlimed(thrower, false, role.identifier() + "'s slime: the thrower");
                check(stage.game.getRole(thrower) == role, "the thrower's role is untouched");
                stage.clearAreas();
            }
        } finally {
            stage.restore();
        }
        context.complete();
    }

    /**
     * A Civilian and a Killer throw an Incendiary Grenade at their feet: 2 s later (classic mode) the target beside them
     * is dead, as the thrower's kill with {@code sparkdlc:incendiary_grenade}; the thrower, inside too, lives.
     * 平民与杀手把燃烧弹扔在脚下：2 秒后（原模式）身旁的目标死亡，作为投掷者以 {@code sparkdlc:incendiary_grenade} 造成的击杀；
     * 同样在区域内的投掷者活着。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aCivilianAndAKillerThrowTheIncendiaryGrenade(TestContext context) {
        Stage stage = new Stage(context, false);
        try {
            for (Role role : List.of(WatheRoles.CIVILIAN, WatheRoles.KILLER)) {
                String tag = role == WatheRoles.CIVILIAN ? "civ" : "kil";
                double south = throwRowOffset(role);
                ServerPlayerEntity thrower = stage.join("ig_" + tag + "_thrower", role, 0.0, south);
                ServerPlayerEntity target = stage.join("ig_" + tag + "_target", WatheRoles.CIVILIAN, 2.0, south);
                throwAtFeet(stage, thrower, SparkDlcItems.incendiaryGrenade(), AreaGrenadeKind.INCENDIARY);
                KILLS.clear();
                step(stage, AreaGrenadeRules.FIRE_LETHAL_TICKS);
                check(KILLS.size() == 1 && KILLS.get(0).victim() == target && KILLS.get(0).killer() == thrower
                                && KILLS.get(0).reason() == SparkDlcDeathReasons.INCENDIARY_GRENADE,
                        role.identifier() + "'s fire kills the target as the thrower's kill: " + KILLS);
                check(GameFunctions.isPlayerPlayingAndAlive(thrower), "the thrower is never burned by his own fire");
                check(stage.game.getRole(thrower) == role, "the thrower's role is untouched");
                stage.clearAreas();
            }
        } finally {
            stage.restore();
        }
        context.complete();
    }

    // ---- Slime area / 粘液区域 ----

    /**
     * The slime touches players within 4 blocks only, never its thrower, and nobody a faction policy shields from the
     * thrower; it keeps them slowed while they stay and lets go when it is gone. / 粘液只作用于 4 格以内的玩家，从不作用于
     * 投掷者，也不作用于阵营策略使投掷者无法影响的人；人在区域内时持续减速，区域消失后不再施加。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theSlimeTouchesOnlyWhoItMay(TestContext context) {
        Stage stage = new Stage(context, false);
        try {
            ServerPlayerEntity thrower = stage.join("sa_thrower", WatheRoles.CIVILIAN, 0.0, 0.0);
            ServerPlayerEntity inside = stage.join("sa_inside", WatheRoles.KILLER, 3.5, 0.0);
            ServerPlayerEntity outside = stage.join("sa_outside", WatheRoles.CIVILIAN, 4.5, 0.0);
            ServerPlayerEntity shielded = stage.join("sa_shielded", WatheRoles.CIVILIAN, -2.0, 0.0);
            stage.shield(shielded);
            AreaGrenadeAreas.open(stage.world, AreaGrenadeKind.SLIME, stage.centre, thrower.getUuid());
            AreaGrenadeAreas.tick(stage.world);
            checkSlimed(inside, true, "a player 3.5 blocks away");
            checkSlimed(outside, false, "a player 4.5 blocks away");
            checkSlimed(thrower, false, "the thrower");
            checkSlimed(shielded, false, "a player the faction core shields from the thrower");
            StatusEffectInstance slowness = inside.getStatusEffect(StatusEffects.SLOWNESS);
            check(slowness != null && slowness.getAmplifier() == AreaGrenadeRules.SLIME_SLOWNESS_AMPLIFIER
                            && slowness.getDuration() == AreaGrenadeRules.SLIME_EFFECT_TICKS,
                    "Slowness III for 20 ticks: " + slowness);
            check(inside.getAttributeValue(EntityAttributes.GENERIC_JUMP_STRENGTH) == 0.0D,
                    "the slimed player cannot jump: " + inside.getAttributeValue(EntityAttributes.GENERIC_JUMP_STRENGTH));
            check(outside.getAttributeValue(EntityAttributes.GENERIC_JUMP_STRENGTH) > 0.0D,
                    "a player outside still jumps");

            // The area lives 8 s: stepped past its end, it gives nothing more. / 区域存活 8 秒：推进到其结束之后，不再施加任何效果。
            step(stage, AreaGrenadeRules.SLIME_AREA_TICKS);
            inside.removeStatusEffect(StatusEffects.SLOWNESS);
            inside.removeStatusEffect(AreaGrenadeEffects.slimed());
            step(stage, AreaGrenadeRules.SLIME_INTERVAL_TICKS);
            checkSlimed(inside, false, "after 8 s the area is gone");
            check(inside.getAttributeValue(EntityAttributes.GENERIC_JUMP_STRENGTH) > 0.0D,
                    "the jump is back with the effect gone");
        } finally {
            stage.restore();
        }
        context.complete();
    }

    /**
     * A thrower who died but is still online is still the actor the faction veto is asked about (a duel's isolation
     * keeps holding), and {@link AreaGrenadeAreas#closeAreasOf} takes his areas away.
     * 已死但仍在线的投掷者仍是阵营否决所询问的行为人（决斗隔离继续有效），{@link AreaGrenadeAreas#closeAreasOf} 会移除他的区域。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aDeadThrowersAreaStillAsksTheVetoAndCanBeClosed(TestContext context) {
        Stage stage = new Stage(context, false);
        try {
            ServerPlayerEntity thrower = stage.join("sd_thrower", WatheRoles.CIVILIAN, 0.0, 0.0);
            ServerPlayerEntity inside = stage.join("sd_inside", WatheRoles.KILLER, 2.0, 0.0);
            ServerPlayerEntity shielded = stage.join("sd_shielded", WatheRoles.CIVILIAN, -2.0, 0.0);
            stage.shield(shielded);
            AreaGrenadeAreas.open(stage.world, AreaGrenadeKind.SLIME, stage.centre, thrower.getUuid());
            ((GameWorldComponentAccessor) stage.game).sparkdlc$getDeadPlayers().add(thrower.getUuid());
            check(!GameFunctions.isPlayerPlayingAndAlive(thrower), "the thrower is dead");
            AreaGrenadeAreas.tick(stage.world);
            checkSlimed(inside, true, "a player inside the dead thrower's area");
            checkSlimed(shielded, false, "a player the faction core shields from the dead thrower");

            inside.removeStatusEffect(StatusEffects.SLOWNESS);
            inside.removeStatusEffect(AreaGrenadeEffects.slimed());
            AreaGrenadeAreas.closeAreasOf(stage.world, thrower.getUuid());
            step(stage, AreaGrenadeRules.SLIME_INTERVAL_TICKS);
            checkSlimed(inside, false, "the closed area");
        } finally {
            stage.restore();
        }
        context.complete();
    }

    // ---- Incendiary area / 燃烧区域 ----

    /**
     * Classic mode: 39 ticks inside is survived, the 40th is the thrower's kill; the thrower, a player outside the
     * radius and a shielded player inside live. / 原模式：在区域内 39 刻还活着，第 40 刻即投掷者的击杀；投掷者、半径之外的
     * 玩家与区域内受保护的玩家都活着。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theFireKillsAfterTwoSecondsInClassicMode(TestContext context) {
        Stage stage = new Stage(context, false);
        try {
            ServerPlayerEntity thrower = stage.join("fc_thrower", WatheRoles.KILLER, 0.0, 0.0);
            ServerPlayerEntity target = stage.join("fc_target", WatheRoles.CIVILIAN, 2.0, 0.0);
            ServerPlayerEntity outside = stage.join("fc_outside", WatheRoles.CIVILIAN, 0.0, 4.5);
            ServerPlayerEntity shielded = stage.join("fc_shielded", WatheRoles.CIVILIAN, -2.0, 0.0);
            stage.shield(shielded);
            AreaGrenadeAreas.open(stage.world, AreaGrenadeKind.INCENDIARY, stage.centre, thrower.getUuid());
            KILLS.clear();
            step(stage, AreaGrenadeRules.FIRE_LETHAL_TICKS - 1);
            check(KILLS.isEmpty() && GameFunctions.isPlayerPlayingAndAlive(target), "39 ticks inside: alive");
            check(target.getFireTicks() > 0, "the target is visibly on fire");
            check(outside.getFireTicks() <= 0 && shielded.getFireTicks() <= 0 && thrower.getFireTicks() <= 0,
                    "nobody else burns");
            step(stage, 1);
            check(KILLS.size() == 1 && KILLS.get(0).victim() == target && KILLS.get(0).killer() == thrower
                            && KILLS.get(0).reason() == SparkDlcDeathReasons.INCENDIARY_GRENADE,
                    "the 40th tick is the thrower's kill: " + KILLS);
            step(stage, AreaGrenadeRules.FIRE_LETHAL_TICKS);
            check(KILLS.size() == 1, "nobody else dies: " + KILLS);
            for (ServerPlayerEntity alive : List.of(thrower, outside, shielded)) {
                check(GameFunctions.isPlayerPlayingAndAlive(alive), alive.getName().getString() + " lives");
            }
        } finally {
            stage.restore();
        }
        context.complete();
    }

    /**
     * Health mode: every 5 ticks inside burns every part by {@link AreaGrenadeRules#burnPoints} (56 points on the first
     * burn), and a full base pool dies on the 8th burn, at 40 ticks, by the grenade's kill; the thrower's and an outside
     * player's pools stay full. / 血量模式：在区域内每 5 刻按 {@link AreaGrenadeRules#burnPoints} 灼烧每个部位（第一次 56 点），
     * 满额基础血量池在第 8 次灼烧、即第 40 刻经手雷的击杀死亡；投掷者与区域外玩家的血量池保持满额。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theFireBurnsThePoolInHealthMode(TestContext context) {
        Stage stage = new Stage(context, true);
        try {
            ServerPlayerEntity thrower = stage.join("fh_thrower", WatheRoles.CIVILIAN, 0.0, 0.0);
            ServerPlayerEntity target = stage.join("fh_target", WatheRoles.CIVILIAN, 2.0, 0.0);
            ServerPlayerEntity outside = stage.join("fh_outside", WatheRoles.CIVILIAN, 0.0, -4.5);
            BodyHealthComponent body = BodyHealthComponent.KEY.get(target);
            check(body.totalHealth() == FULL_POOL, "the target starts full");
            int firstBurn = Arrays.stream(AreaGrenadeRules.burnPoints(AreaGrenadeRules.FIRE_BURN_INTERVAL_TICKS)).sum();
            check(firstBurn == 56, "the first burn is 1/8 of each part's base maximum, rounded down: " + firstBurn);
            int[] total = new int[BodyHealthRules.baseMax().length];
            for (int burn = 1; burn <= AreaGrenadeRules.FIRE_BURNS_TO_LETHAL; burn++) {
                int[] points = AreaGrenadeRules.burnPoints(burn * AreaGrenadeRules.FIRE_BURN_INTERVAL_TICKS);
                for (int part = 0; part < total.length; part++) {
                    total[part] += points[part];
                }
            }
            check(Arrays.equals(total, BodyHealthRules.baseMax()),
                    "8 burns take exactly every part's base maximum: " + Arrays.toString(total));

            AreaGrenadeAreas.open(stage.world, AreaGrenadeKind.INCENDIARY, stage.centre, thrower.getUuid());
            KILLS.clear();
            step(stage, AreaGrenadeRules.FIRE_BURN_INTERVAL_TICKS - 1);
            check(body.totalHealth() == FULL_POOL, "no burn before the 5th tick");
            step(stage, 1);
            check(body.totalHealth() == FULL_POOL - firstBurn,
                    "the 5th tick burns " + firstBurn + ": " + Arrays.toString(body.snapshot()));
            check(KILLS.isEmpty() && GameFunctions.isPlayerPlayingAndAlive(target), "one burn kills nobody");
            step(stage, AreaGrenadeRules.FIRE_LETHAL_TICKS - 2 * AreaGrenadeRules.FIRE_BURN_INTERVAL_TICKS);
            check(KILLS.isEmpty() && GameFunctions.isPlayerPlayingAndAlive(target), "7 burns kill nobody: "
                    + Arrays.toString(body.snapshot()));
            step(stage, AreaGrenadeRules.FIRE_BURN_INTERVAL_TICKS);
            check(KILLS.size() == 1 && KILLS.get(0).victim() == target && KILLS.get(0).killer() == thrower
                            && KILLS.get(0).reason() == SparkDlcDeathReasons.INCENDIARY_GRENADE,
                    "the 8th burn is the thrower's kill: " + KILLS);
            check(BodyHealthComponent.KEY.get(thrower).totalHealth() == FULL_POOL
                            && BodyHealthComponent.KEY.get(outside).totalHealth() == FULL_POOL,
                    "the thrower and the player outside are not burned");
        } finally {
            stage.restore();
        }
        context.complete();
    }

    // ---- Helpers / 辅助 ----

    // Rows 1 and 6 stay inside the 8x8 structure and more than four blocks apart. Outside it, the random
    // test origin can put a throw in a chunk where entity queries cannot see it.
    // 第 1 和第 6 行都在 8×8 结构内，间距超过四格。结构外的投掷物可能因测试起点随机而落入实体查询不可见的区块。
    private static double throwRowOffset(Role role) {
        return role == WatheRoles.CIVILIAN ? -3.0 : 2.0;
    }

    private static void checkSlimed(ServerPlayerEntity player, boolean expected, String who) {
        boolean slowed = player.hasStatusEffect(StatusEffects.SLOWNESS);
        boolean grounded = player.hasStatusEffect(AreaGrenadeEffects.slimed());
        check(slowed == expected && grounded == expected,
                who + (expected ? " is slowed and slimed" : " is untouched") + ": slowness=" + slowed
                        + " slimed=" + grounded);
    }

    /**
     * Puts a stone under {@code thrower}, aims straight down, raises the grenade and lets go at once, then flies it until
     * it lands; the grenade must have left the hand and landed. / 在 {@code thrower} 脚下放一块石头，正对下方，举起手雷并立即
     * 松手，然后让它飞到落地；手雷必须已离手并落地。
     */
    private static void throwAtFeet(Stage stage, ServerPlayerEntity thrower, Item item, AreaGrenadeKind kind) {
        check(stage.structure.contains(thrower.getPos()),
                "thrower at " + thrower.getPos() + " is outside the test structure " + stage.structure);
        stage.floorUnder(thrower);
        ItemStack stack = new ItemStack(item, 2);
        thrower.getInventory().selectedSlot = 0;
        thrower.getInventory().setStack(0, stack);
        thrower.setPitch(90.0F);
        thrower.prevPitch = 90.0F;
        TypedActionResult<ItemStack> raise = stack.use(stage.world, thrower, Hand.MAIN_HAND);
        check(raise.getResult().isAccepted() && thrower.isUsingItem() && thrower.getActiveItem() == stack,
                "the grenade is raised: " + raise.getResult());
        thrower.stopUsingItem();
        check(!thrower.isUsingItem() && stack.getCount() == 1, "one grenade left the hand: " + stack.getCount());
        List<AreaGrenadeEntity> flying = stage.world.getEntitiesByClass(AreaGrenadeEntity.class,
                new Box(thrower.getPos(), thrower.getPos()).expand(4.0), grenade -> !grenade.isRemoved()
                        && grenade.getOwner() == thrower);
        check(flying.size() == 1 && flying.get(0).kind() == kind, "one " + kind + " grenade flies: " + flying);
        AreaGrenadeEntity grenade = flying.get(0);
        for (int tick = 0; tick < 40 && !grenade.isRemoved(); tick++) {
            grenade.tick();
        }
        check(grenade.isRemoved(), "the grenade landed");
    }

    /** {@code ticks} end-of-world-tick steps of the areas. / 区域的 {@code ticks} 次世界刻末步骤。 */
    private static void step(Stage stage, int ticks) {
        for (int tick = 0; tick < ticks; tick++) {
            AreaGrenadeAreas.tick(stage.world);
        }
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
        final Box structure;
        private final Map<UUID, ServerPlayerEntity> online;
        private final List<ServerPlayerEntity> cast = new ArrayList<>();
        private final Map<BlockPos, BlockState> floors = new LinkedHashMap<>();
        private final GameWorldComponent.GameStatus statusBefore;
        private final boolean modeBefore;

        Stage(TestContext context, boolean healthMode) {
            world = context.getWorld();
            game = GameWorldComponent.KEY.get(world);
            mode = HealthModeComponent.KEY.get(world.getServer().getScoreboard());
            online = onlinePlayers(world);
            statusBefore = game.getGameStatus();
            modeBefore = mode.isEnabled();
            structure = context.getTestBox();
            centre = Vec3d.ofBottomCenter(context.getAbsolutePos(new BlockPos(4, 2, 4)));
            // See BodyDamageGameTest.Round: a test may start inside the fade of Wathe's own stop at server start.
            // 见 BodyDamageGameTest.Round：测试可能在服务器启动时 Wathe 自身停止流程的淡出期间开始。
            if (statusBefore == GameWorldComponent.GameStatus.STOPPING && game.getRoles().isEmpty()) {
                game.setGameStatus(GameWorldComponent.GameStatus.INACTIVE);
            }
            check(!game.isRunning(), "no round runs when a test starts: " + statusBefore);
            mode.setEnabled(healthMode);
            clearAreas();
            game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
            startRecording();
            registerPolicy();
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

        /** The test policy shields {@code player} from every area grenade. / 测试策略使 {@code player} 免受区域手雷影响。 */
        void shield(ServerPlayerEntity player) {
            SHIELDED.add(player.getUuid());
        }

        /** A stone block under {@code player}'s feet, put back in {@link #restore}. / 玩家脚下的一块石头。 */
        void floorUnder(ServerPlayerEntity player) {
            BlockPos below = BlockPos.ofFloored(player.getX(), player.getY() - 0.5D, player.getZ());
            floors.putIfAbsent(below, world.getBlockState(below));
            world.setBlockState(below, Blocks.STONE.getDefaultState());
        }

        /**
         * Drops every live area of the world: one area step with no round running clears them all.
         * 移除世界中所有存活的区域：在没有对局进行时推进一步区域即可全部清除。
         */
        void clearAreas() {
            GameWorldComponent.GameStatus status = game.getGameStatus();
            game.setGameStatus(GameWorldComponent.GameStatus.INACTIVE);
            AreaGrenadeAreas.tick(world);
            game.setGameStatus(status);
        }

        void restore() {
            stopRecording();
            clearAreas();
            world.getEntitiesByClass(AreaGrenadeEntity.class, new Box(centre, centre).expand(48.0),
                    grenade -> cast.contains(grenade.getOwner())).forEach(Entity::discard);
            for (Map.Entry<BlockPos, BlockState> floor : floors.entrySet()) {
                world.setBlockState(floor.getKey(), floor.getValue());
            }
            for (ServerPlayerEntity player : cast) {
                UUID uuid = player.getUuid();
                SHIELDED.remove(uuid);
                if (player.isUsingItem()) {
                    player.clearActiveItem();
                }
                player.clearStatusEffects();
                player.setFireTicks(0);
                world.getEntitiesByClass(PlayerBodyEntity.class, new Box(centre, centre).expand(24.0),
                        corpse -> !corpse.isRemoved() && uuid.equals(corpse.getPlayerUuid())).forEach(Entity::discard);
                BodyHealthComponent.KEY.get(player).restoreAll();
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
        }
    }

    /**
     * A policy that only ever refuses the two grenades' actions on {@link #SHIELDED} players: what a role's
     * {@code PlayerAffectPolicy} (a duellist's items only on his rival) would do. / 只对 {@link #SHIELDED} 玩家拒绝两种手雷
     * 行为的策略：即某个职业的 {@code PlayerAffectPolicy}（决斗者的道具只作用于宿敌）会做的事。
     */
    private static synchronized void registerPolicy() {
        if (policyRegistered) {
            return;
        }
        policyRegistered = true;
        Identifier slime = SparkDLC.id("slime_grenade");
        SparkFactionApi.registerPlayerAffectPolicy((actor, target, action, game) ->
                !SHIELDED.contains(target.getUuid())
                        || !(action.equals(slime) || action.equals(SparkDlcDeathReasons.INCENDIARY_GRENADE)));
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
        UUID uuid = UUID.nameUUIDFromBytes(("sparkdlc-gametest-area-grenade-" + name).getBytes(StandardCharsets.UTF_8));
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
