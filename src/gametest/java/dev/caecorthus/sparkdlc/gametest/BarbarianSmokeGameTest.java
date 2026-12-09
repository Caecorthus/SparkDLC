package dev.caecorthus.sparkdlc.gametest;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.caecorthus.sparkdlc.cooldown.api.CooldownKind;
import dev.caecorthus.sparkdlc.cooldown.api.CooldownSlot;
import dev.caecorthus.sparkdlc.cooldown.api.ForcedCooldowns;
import dev.caecorthus.sparkdlc.mixin.wathe.GameWorldComponentAccessor;
import dev.caecorthus.sparkdlc.role.civilian.barbarian.BarbarianComponent;
import dev.caecorthus.sparkdlc.role.civilian.barbarian.BarbarianRules;
import dev.caecorthus.sparkdlc.role.civilian.barbarian.BarbarianSmokeEntity;
import dev.caecorthus.sparkdlc.role.civilian.barbarian.BarbarianSmokeRules;
import dev.caecorthus.sparkdlc.role.civilian.barbarian.BarbarianSmokeRules.Verdict;
import dev.caecorthus.sparkdlc.role.civilian.barbarian.BarbarianSmokeService;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.api.event.GameEvents;
import dev.doctor4t.wathe.api.event.RoleAssigned;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import dev.doctor4t.wathe.entity.PlayerBodyEntity;
import dev.doctor4t.wathe.game.GameFunctions;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.entity.Entity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.network.ClientConnection;
import net.minecraft.network.NetworkSide;
import net.minecraft.network.PacketCallbacks;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.common.SyncedClientOptions;
import net.minecraft.network.packet.s2c.play.GameMessageS2CPacket;
import net.minecraft.predicate.entity.EntityPredicates;
import net.minecraft.server.PlayerManager;
import net.minecraft.server.network.ConnectedClientData;
import net.minecraft.server.network.ServerPlayNetworkHandler;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;
import net.minecraft.text.TranslatableTextContent;
import net.minecraft.util.TypeFilter;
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
import java.util.UUID;

/**
 * The Barbarian's Smoke Breath (owner 2026-12-09): the request's gates as a pure matrix, the price (100 coins, taken
 * only for a ball that was spawned), the 60 s cooldown, the smoke ball itself (radius 6 at the caster, Blindness for
 * every living role holder whose eyes are inside, the caster included, gone after 7 s, outside an ACTIVE round and at
 * round end) and the forced-cooldown store.
 *
 * <p>The harness is that of {@code MaidSakuyaGameTest}: real server players that never join, put into the world and
 * listed as online for the test's span, one server task per test and a {@code finally} that puts every global back.
 * A test ticks the ball by hand, so a whole lifetime fits into its one server task.</p>
 *
 * 野人的烟雾吐息（所有者 2026-12-09）：以纯矩阵验证请求门槛，价格（100 金币，只有烟雾球确实生成才扣）、60 秒冷却、烟雾球本身
 * （在施放者处、半径 6，让眼睛在其中的每名存活职业持有者失明，包括施放者；7 秒后、ACTIVE 回合之外以及回合结束时消失），以及强制
 * 冷却存储。
 *
 * <p>测试支架沿用 {@code MaidSakuyaGameTest}：从未加入的真实服务端玩家，被放入世界并在测试期间列为在线；每个测试一个服务器
 * 任务，并在 {@code finally} 中恢复所有全局状态。测试手动 tick 烟雾球，因此整个寿命都能放进它的一个服务器任务里。</p>
 */
public final class BarbarianSmokeGameTest implements FabricGameTest {
    // ---- Pure rules / 纯规则 ----

    /**
     * Role, round, liveness and control refuse silently; then the cooldown, Fear and the coins, in that order.
     * 职业、回合、存活与受控静默拒绝；其后依次是冷却、恐惧与金币。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theVerdictMatrix(TestContext context) {
        check(verdict(true, true, true, false, false, false, true, false, true) == Verdict.USE, "everything in order");
        check(verdict(false, true, true, false, false, false, true, false, true) == Verdict.REFUSE, "not the role");
        check(verdict(true, false, true, false, false, false, true, false, true) == Verdict.REFUSE, "no ACTIVE round");
        check(verdict(true, true, false, false, false, false, true, false, true) == Verdict.REFUSE, "not alive");
        check(verdict(true, true, true, true, false, false, true, false, true) == Verdict.REFUSE, "swallowed");
        check(verdict(true, true, true, false, true, false, true, false, true) == Verdict.REFUSE, "stunned");
        check(verdict(true, true, true, false, false, true, true, false, true) == Verdict.REFUSE, "trait-blocked");
        check(verdict(true, true, true, false, false, false, false, true, false) == Verdict.COOLING_DOWN,
                "the cooldown comes before Fear and the coins");
        check(verdict(true, true, true, false, false, false, true, true, false) == Verdict.FEARED,
                "Fear comes before the coins");
        check(verdict(true, true, true, false, false, false, true, false, false) == Verdict.NO_COINS, "no coins");
        check(verdict(true, true, true, true, false, false, false, true, false) == Verdict.REFUSE,
                "a locked player is refused silently whatever else holds");

        check(!BarbarianSmokeRules.expired(139, 140) && BarbarianSmokeRules.expired(140, 140), "140 ticks of life");
        check(BarbarianSmokeRules.renewsEffect(1) && !BarbarianSmokeRules.renewsEffect(2)
                && !BarbarianSmokeRules.renewsEffect(10) && BarbarianSmokeRules.renewsEffect(11),
                "Blindness on the first tick, then every 10");
        check(BarbarianSmokeRules.inside(36.0, 6.0) && !BarbarianSmokeRules.inside(36.01, 6.0), "radius inclusive");

        check(BarbarianSmokeRules.blinds(true, true, false, false, true, false, false, false), "anyone inside");
        check(BarbarianSmokeRules.blinds(true, true, false, true, true, true, true, false),
                "the caster, even an active Vendetta");
        check(!BarbarianSmokeRules.blinds(false, true, false, false, true, false, false, false), "no role holder");
        check(!BarbarianSmokeRules.blinds(true, false, false, false, true, false, false, false), "eyes outside");
        check(!BarbarianSmokeRules.blinds(true, true, true, false, true, false, false, false), "Last Escape");
        check(!BarbarianSmokeRules.blinds(true, true, false, false, true, true, false, false)
                && !BarbarianSmokeRules.blinds(true, true, false, false, true, false, true, false)
                && BarbarianSmokeRules.blinds(true, true, false, false, true, true, true, true),
                "Vendetta isolation, but for the exact pair");
        check(BarbarianSmokeRules.blinds(true, true, false, false, false, false, false, false)
                && !BarbarianSmokeRules.blinds(true, true, false, false, false, false, true, false),
                "a caster who left: only an active Vendetta target is isolated");
        context.complete();
    }

    // ---- The request / 请求 ----

    /**
     * Without 100 coins the Barbarian is told the price; nothing is spent, no cooldown starts, no ball appears.
     * 不足 100 金币时野人会得到价格提示；不扣钱、不进冷却、不出现烟雾球。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void withoutCoinsNothingHappens(TestContext context) {
        Stage stage = new Stage(context);
        try {
            List<String> heard = new ArrayList<>();
            ServerPlayerEntity barbarian = stage.join("bn_poor", SparkDlcRoles.barbarian(), 0.0, 0.0, heard);
            PlayerShopComponent shop = PlayerShopComponent.KEY.get(barbarian);
            shop.setBalance(BarbarianRules.SMOKE_COST - 1);
            BarbarianSmokeService.tryUse(barbarian);
            check(heard.contains(BarbarianSmokeService.NO_COINS_KEY), "told the price: " + heard);
            check(shop.getBalance() == BarbarianRules.SMOKE_COST - 1, "nothing spent: " + shop.getBalance());
            check(BarbarianComponent.KEY.get(barbarian).smokeReadyTick() == 0L, "no cooldown");
            check(smokes(stage.world).isEmpty(), "no smoke ball");
        } finally {
            stage.restore();
        }
        context.complete();
    }

    /**
     * With 100 coins: the coins go, the 60 s cooldown starts, one ball of radius 6 stands at the caster (+0.5), and the
     * Barbarian reads the action-bar line. A second press, coins or not, is told the cooldown and changes nothing.
     * 有 100 金币时：扣掉金币、开始 60 秒冷却、施放者处（+0.5）出现一个半径 6 的烟雾球，野人看到动作栏提示。第二次按键无论有没有
     * 金币都只得到冷却提示，什么都不改变。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aBreathCostsTheCoinsAndStartsTheCooldown(TestContext context) {
        Stage stage = new Stage(context);
        try {
            List<String> heard = new ArrayList<>();
            ServerPlayerEntity barbarian = stage.join("bu_rich", SparkDlcRoles.barbarian(), 0.0, 0.0, heard);
            PlayerShopComponent shop = PlayerShopComponent.KEY.get(barbarian);
            BarbarianComponent state = BarbarianComponent.KEY.get(barbarian);
            check(state.smokeReadyTick() == 0L, "no opening cooldown");
            shop.setBalance(BarbarianRules.SMOKE_COST);
            long now = stage.world.getTime();
            BarbarianSmokeService.tryUse(barbarian);
            check(shop.getBalance() == 0, "100 coins spent: " + shop.getBalance());
            check(state.smokeReadyTick() == now + 1200L && BarbarianRules.SMOKE_COOLDOWN_TICKS == 1200,
                    "60 s of cooldown: " + (state.smokeReadyTick() - now));
            check(heard.contains(BarbarianSmokeService.USED_KEY), "the action-bar line: " + heard);
            List<? extends BarbarianSmokeEntity> smokes = smokes(stage.world);
            check(smokes.size() == 1, "one smoke ball: " + smokes.size());
            BarbarianSmokeEntity smoke = smokes.getFirst();
            check(smoke.getPos().squaredDistanceTo(barbarian.getPos().add(0.0, 0.5, 0.0)) < 1.0E-6,
                    "at the caster, half a block up: " + smoke.getPos());
            check(smoke.radius() == 6.0F && smoke.maxLifetime() == 140, "radius 6 for 7 s: " + smoke.radius());

            shop.setBalance(BarbarianRules.SMOKE_COST);
            BarbarianSmokeService.tryUse(barbarian);
            check(heard.contains(BarbarianSmokeService.COOLDOWN_KEY)
                    && !heard.contains(BarbarianSmokeService.NO_COINS_KEY), "a second press is told the cooldown: " + heard);
            check(shop.getBalance() == BarbarianRules.SMOKE_COST && state.smokeReadyTick() == now + 1200L
                    && smokes(stage.world).size() == 1, "and changes nothing");

            RoleAssigned.EVENT.invoker().assignRole(barbarian, SparkDlcRoles.barbarian());
            check(state.smokeReadyTick() == 0L, "a role assignment clears the cooldown");
        } finally {
            stage.restore();
        }
        context.complete();
    }

    /**
     * Another role's press, a dead Barbarian's and one outside an ACTIVE round do nothing at all, with coins in hand.
     * 其他职业的按键、已死亡野人的按键与 ACTIVE 回合之外的按键，即使有金币也什么都不会发生。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void refusedRequestsDoNothing(TestContext context) {
        Stage stage = new Stage(context);
        try {
            List<ServerPlayerEntity> refused = new ArrayList<>();
            for (Role other : List.of(WatheRoles.CIVILIAN, WatheRoles.VIGILANTE, WatheRoles.KILLER,
                    SparkDlcRoles.maidSakuya())) {
                refused.add(stage.join("br_" + other.identifier().getPath(), other, 0.0, 2.0, null));
            }
            ServerPlayerEntity dead = stage.join("br_dead", SparkDlcRoles.barbarian(), 2.0, 0.0, null);
            ServerPlayerEntity idle = stage.join("br_idle", SparkDlcRoles.barbarian(), 0.0, -2.0, null);
            refused.add(dead);
            refused.add(idle);
            for (ServerPlayerEntity player : refused) {
                PlayerShopComponent.KEY.get(player).setBalance(500);
            }
            stage.game.markPlayerDead(dead.getUuid());
            for (ServerPlayerEntity player : refused) {
                if (player == idle) {
                    stage.game.setGameStatus(GameWorldComponent.GameStatus.STARTING);
                }
                BarbarianSmokeService.tryUse(player);
                stage.game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
                check(PlayerShopComponent.KEY.get(player).getBalance() == 500
                                && BarbarianComponent.KEY.get(player).smokeReadyTick() == 0L,
                        player.getGameProfile().getName() + " is refused for free");
            }
            check(smokes(stage.world).isEmpty(), "no smoke ball");
        } finally {
            stage.restore();
        }
        context.complete();
    }

    // ---- The smoke ball / 烟雾球 ----

    /**
     * On its first tick the ball blinds everyone whose eyes are inside, whatever their faction and the caster included,
     * with StarRailExpress's effect (Blindness I for 30 ticks, ambient, no particles, icon). A player outside, a dead
     * player and a spectator inside are left alone.
     * 烟雾球在第一刻让眼睛在其中的所有人失明，不分阵营，包括施放者，效果与 StarRailExpress 相同（失明 I，30 刻，环境效果、无粒子、
     * 显示图标）。烟雾外的玩家、烟雾内的死者与旁观者不受影响。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theSmokeBlindsEveryoneInsideAndNobodyElse(TestContext context) {
        Stage stage = new Stage(context);
        try {
            ServerPlayerEntity barbarian = stage.join("bb_caster", SparkDlcRoles.barbarian(), 0.0, 0.0, null);
            ServerPlayerEntity civilian = stage.join("bb_civilian", WatheRoles.CIVILIAN, 3.0, 0.0, null);
            ServerPlayerEntity killer = stage.join("bb_killer", WatheRoles.KILLER, 0.0, -5.0, null);
            ServerPlayerEntity outside = stage.join("bb_outside", WatheRoles.CIVILIAN, 8.0, 0.0, null);
            ServerPlayerEntity dead = stage.join("bb_dead", WatheRoles.CIVILIAN, -2.0, 0.0, null);
            ServerPlayerEntity spectator = stage.join("bb_spectator", WatheRoles.CIVILIAN, 0.0, 2.0, null);
            stage.game.markPlayerDead(dead.getUuid());
            spectator.changeGameMode(GameMode.SPECTATOR);
            check(spectator.isSpectator(), "the spectator spectates");

            BarbarianSmokeEntity smoke = BarbarianSmokeEntity.spawn(stage.world, barbarian);
            check(smoke != null, "the ball spawned");
            check(smoke.contains(killer.getEyePos()) && !smoke.contains(outside.getEyePos()),
                    "5 blocks away is inside, 8 is outside");
            check(!barbarian.hasStatusEffect(StatusEffects.BLINDNESS), "nothing before the ball's first tick");
            smoke.tick();
            for (ServerPlayerEntity inside : List.of(barbarian, civilian, killer)) {
                StatusEffectInstance blindness = inside.getStatusEffect(StatusEffects.BLINDNESS);
                String name = inside.getGameProfile().getName();
                check(blindness != null, name + " is blinded");
                check(blindness.getAmplifier() == 0 && blindness.getDuration() == BarbarianRules.SMOKE_EFFECT_TICKS
                        && blindness.isAmbient() && !blindness.shouldShowParticles() && blindness.shouldShowIcon(),
                        name + " has StarRailExpress's Blindness: " + blindness);
            }
            for (ServerPlayerEntity spared : List.of(outside, dead, spectator)) {
                check(!spared.hasStatusEffect(StatusEffects.BLINDNESS),
                        spared.getGameProfile().getName() + " is not blinded");
            }

            // Someone who walks in is blinded at the next renewal, not before. / 走进来的人在下一次刷新时失明，而不是之前。
            outside.setPosition(stage.centre.add(-3.0, 0.0, 0.0));
            for (int tick = 2; tick <= BarbarianRules.SMOKE_EFFECT_INTERVAL_TICKS; tick++) {
                smoke.tick();
            }
            check(!outside.hasStatusEffect(StatusEffects.BLINDNESS), "not between two renewals");
            smoke.tick();
            check(outside.hasStatusEffect(StatusEffects.BLINDNESS), "blinded at the renewal after walking in");
        } finally {
            stage.restore();
        }
        context.complete();
    }

    /**
     * The ball lives 7 s of an ACTIVE round: still there after 139 ticks, gone on the 140th; gone on its first tick
     * outside an ACTIVE round; swept at round end.
     * 烟雾球在 ACTIVE 回合中存在 7 秒：139 刻后仍在，第 140 刻消失；在 ACTIVE 回合之外的第一刻消失；回合结束时被清扫。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theSmokeEndsAfterSevenSecondsAndWithTheRound(TestContext context) {
        Stage stage = new Stage(context);
        try {
            ServerPlayerEntity barbarian = stage.join("bl_caster", SparkDlcRoles.barbarian(), 0.0, 0.0, null);
            BarbarianSmokeEntity timed = BarbarianSmokeEntity.spawn(stage.world, barbarian);
            check(timed != null && BarbarianRules.SMOKE_TICKS == 140, "a 7 s ball");
            for (int tick = 1; tick < BarbarianRules.SMOKE_TICKS; tick++) {
                timed.tick();
            }
            check(!timed.isRemoved() && timed.livedTicks() == 139, "still there after 139 ticks");
            timed.tick();
            check(timed.isRemoved(), "gone on the 140th tick");

            BarbarianSmokeEntity stopped = BarbarianSmokeEntity.spawn(stage.world, barbarian);
            check(stopped != null, "a second ball");
            stage.game.setGameStatus(GameWorldComponent.GameStatus.STOPPING);
            stopped.tick();
            stage.game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
            check(stopped.isRemoved(), "gone on its first tick outside an ACTIVE round");

            BarbarianSmokeEntity swept = BarbarianSmokeEntity.spawn(stage.world, barbarian);
            check(swept != null && smokes(stage.world).size() == 1, "a third ball");
            GameEvents.ON_FINISH_FINALIZE.invoker().onFinishFinalize(stage.world, stage.game);
            check(swept.isRemoved() && smokes(stage.world).isEmpty(), "swept at round end");
        } finally {
            stage.restore();
        }
        context.complete();
    }

    // ---- Forced cooldown / 强制冷却 ----

    /**
     * The forced-cooldown store {@code sparkdlc:barbarian_smoke_breath} is a Barbarian's slot only, with the 60 s
     * nominal, and a forced cooldown raises the ready tick.
     * 强制冷却存储 {@code sparkdlc:barbarian_smoke_breath} 只是野人的槽位，标准冷却 60 秒，强制冷却会推后就绪刻。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theForcedCooldownStoreIsTheBarbariansAlone(TestContext context) {
        Stage stage = new Stage(context);
        try {
            ServerPlayerEntity barbarian = stage.join("bf_barbarian", SparkDlcRoles.barbarian(), -2.0, 0.0, null);
            ServerPlayerEntity civilian = stage.join("bf_civilian", WatheRoles.CIVILIAN, 2.0, 0.0, null);
            CooldownSlot slot = ForcedCooldowns.slots(barbarian, CooldownKind.ROLE_SKILL).stream()
                    .filter(candidate -> BarbarianRules.SMOKE_SKILL_ID.equals(candidate.id())).findFirst()
                    .orElseThrow(() -> new GameTestException("the Barbarian has the Smoke Breath slot"));
            check(slot.nominalTicks().orElse(-1) == BarbarianRules.SMOKE_COOLDOWN_TICKS, "a 60 s nominal");
            check(ForcedCooldowns.slots(civilian, CooldownKind.ROLE_SKILL).stream()
                    .noneMatch(candidate -> BarbarianRules.SMOKE_SKILL_ID.equals(candidate.id())),
                    "a Civilian has no such slot");
            check(ForcedCooldowns.raise(barbarian, slot, 600), "a forced cooldown writes");
            check(BarbarianComponent.KEY.get(barbarian).smokeReadyTick() == stage.world.getTime() + 600L,
                    "and raises the ready tick");
        } finally {
            stage.restore();
        }
        context.complete();
    }

    // ---- Helpers / 辅助 ----

    private static Verdict verdict(boolean barbarian, boolean roundActive, boolean alive, boolean swallowed,
                                   boolean stunned, boolean blocked, boolean ready, boolean feared, boolean coins) {
        return BarbarianSmokeRules.verdict(barbarian, roundActive, alive, swallowed, stunned, blocked, ready, feared,
                coins);
    }

    private static List<? extends BarbarianSmokeEntity> smokes(ServerWorld world) {
        return world.getEntitiesByType(TypeFilter.instanceOf(BarbarianSmokeEntity.class), EntityPredicates.VALID_ENTITY);
    }

    /**
     * One faked running round and its cast. Everything it changes is put back in {@link #restore}.
     * 一场伪造的进行中对局及其参与者。它改动的一切都在 {@link #restore} 中恢复。
     */
    private static final class Stage {
        final ServerWorld world;
        final GameWorldComponent game;
        final Vec3d centre;
        private final Map<UUID, ServerPlayerEntity> online;
        private final List<ServerPlayerEntity> playerList;
        private final List<ServerPlayerEntity> cast = new ArrayList<>();
        private final GameWorldComponent.GameStatus statusBefore;

        Stage(TestContext context) {
            world = context.getWorld();
            game = GameWorldComponent.KEY.get(world);
            online = onlinePlayers(world);
            playerList = playerList(world);
            statusBefore = game.getGameStatus();
            centre = Vec3d.ofBottomCenter(context.getAbsolutePos(new BlockPos(4, 2, 4)));
            // See BodyDamageGameTest.Round: a test may start inside the fade of Wathe's own stop at server start.
            // 见 BodyDamageGameTest.Round：测试可能在服务器启动时 Wathe 自身停止流程的淡出期间开始。
            if (statusBefore == GameWorldComponent.GameStatus.STOPPING && game.getRoles().isEmpty()) {
                game.setGameStatus(GameWorldComponent.GameStatus.INACTIVE);
            }
            check(!game.isRunning(), "no round runs when a test starts: " + statusBefore);
            game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
        }

        ServerPlayerEntity join(String name, Role role, double east, double south, @Nullable List<String> heard) {
            ServerPlayerEntity player = newPlayer(world, name, heard);
            player.setPosition(centre.add(east, 0.0, south));
            game.addRole(player, role);
            cast.add(player);
            check(world.spawnEntity(player) && world.getPlayers().contains(player), name + " is in the world");
            online.put(player.getUuid(), player);
            playerList.add(player);
            check(GameFunctions.isPlayerPlayingAndAlive(player), "the faked round counts " + name + " as alive");
            return player;
        }

        void restore() {
            // No smoke ball outlives its test. / 烟雾球不会留到测试之后。
            BarbarianSmokeEntity.discardAll(world);
            for (ServerPlayerEntity player : cast) {
                UUID uuid = player.getUuid();
                world.getEntitiesByClass(PlayerBodyEntity.class, new Box(centre, centre).expand(24.0),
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
        }
    }

    /** Vanilla's list of online players ({@code PlayerManager#getPlayerList}). / 原版在线玩家列表。 */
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

    private static ServerPlayerEntity newPlayer(ServerWorld world, String name, @Nullable List<String> heard) {
        UUID uuid = UUID.nameUUIDFromBytes(("sparkdlc-gametest-barbarian-smoke-" + name).getBytes(StandardCharsets.UTF_8));
        ServerPlayerEntity player = new ServerPlayerEntity(world.getServer(), world, new GameProfile(uuid, name),
                SyncedClientOptions.createDefault());
        new ListeningNetworkHandler(player, heard);
        check(player.networkHandler != null && !player.isSpectator() && !player.isCreative(),
                "a new server player is connected and in survival");
        return player;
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
