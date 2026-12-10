package dev.caecorthus.sparkdlc.gametest;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.attack.api.AttackOutcome;
import dev.caecorthus.sparkdlc.attack.api.AttackScope;
import dev.caecorthus.sparkdlc.attack.api.Attacks;
import dev.caecorthus.sparkdlc.attack.api.Protections;
import dev.caecorthus.sparkdlc.gametest.parity.BarbarianProtectionParityFixture;
import dev.caecorthus.sparkdlc.gametest.parity.BellRingerLayerParityFixture;
import dev.caecorthus.sparkdlc.gametest.parity.StowawayShieldParityFixture;
import dev.caecorthus.sparkdlc.gametest.parity.CatKillerProtectionParityFixture;
import dev.caecorthus.sparkdlc.gametest.parity.DecreeMurderParityFixture;
import dev.caecorthus.sparkdlc.gametest.parity.DioCarnivalSaveParityFixture;
import dev.caecorthus.sparkdlc.gametest.parity.FurandoruProtectionParityFixture;
import dev.caecorthus.sparkdlc.gametest.parity.SackGhostFormParityFixture;
import dev.caecorthus.sparkdlc.gametest.parity.RemiliaServantProtectionParityFixture;
import dev.caecorthus.sparkdlc.gametest.parity.CharonPardonParityFixture;
import dev.caecorthus.sparkdlc.gametest.parity.CurtainShieldParityFixture;
import dev.caecorthus.sparkdlc.gametest.parity.DemocracyShieldParityFixture;
import dev.caecorthus.sparkdlc.gametest.parity.DormantFiendParityFixture;
import dev.caecorthus.sparkdlc.gametest.parity.FactionVetoParityFixture;
import dev.caecorthus.sparkdlc.gametest.parity.GuardianAngelShieldParityFixture;
import dev.caecorthus.sparkdlc.gametest.parity.HannaInterruptParityFixture;
import dev.caecorthus.sparkdlc.gametest.parity.HiroReturnParityFixture;
import dev.caecorthus.sparkdlc.gametest.parity.IronManWhiskeyParityFixture;
import dev.caecorthus.sparkdlc.gametest.parity.JesterFakeCorpseParityFixture;
import dev.caecorthus.sparkdlc.gametest.parity.JesterStasisParityFixture;
import dev.caecorthus.sparkdlc.gametest.parity.JudgeSentenceParityFixture;
import dev.caecorthus.sparkdlc.gametest.parity.KnightDuelInterferenceParityFixture;
import dev.caecorthus.sparkdlc.gametest.parity.LastEscapeParityFixture;
import dev.caecorthus.sparkdlc.gametest.parity.NinjaParryParityFixture;
import dev.caecorthus.sparkdlc.gametest.parity.OtherworldShieldParityFixture;
import dev.caecorthus.sparkdlc.gametest.parity.OtherworldTargetVoidParityFixture;
import dev.caecorthus.sparkdlc.gametest.parity.PigGodChaseFreezeParityFixture;
import dev.caecorthus.sparkdlc.gametest.parity.RivalBladesEvasionParityFixture;
import dev.caecorthus.sparkdlc.gametest.parity.ProtectionParityFixture;
import dev.caecorthus.sparkdlc.gametest.parity.PsychoArmourParityFixture;
import dev.caecorthus.sparkdlc.gametest.parity.RavenCrowKillLinkParityFixture;
import dev.caecorthus.sparkdlc.gametest.parity.RopeInterruptParityFixture;
import dev.caecorthus.sparkdlc.gametest.parity.StandsFirmParityFixture;
import dev.caecorthus.sparkdlc.health.BodyHealthComponent;
import dev.caecorthus.sparkdlc.health.BodyHit;
import dev.caecorthus.sparkdlc.health.BodyPart;
import dev.caecorthus.sparkdlc.health.HealthModeComponent;
import dev.caecorthus.sparkdlc.health.condition.BodyConditionService;
import dev.caecorthus.sparkdlc.health.medical.MedicalEffects;
import dev.caecorthus.sparkdlc.item.rope.RopeStrangleService;
import dev.caecorthus.sparkdlc.mixin.wathe.GameWorldComponentAccessor;
import dev.caecorthus.sparkdlc.role.civilian.bear.ricochet.BearRicochetService;
import dev.caecorthus.sparkdlc.role.civilian.hanna.HannaFloatService;
import dev.caecorthus.sparkdlc.role.civilian.knight.duel.KnightDuelInterference;
import dev.caecorthus.sparkdlc.role.killer.blackraven.crow.hit.BlackRavenCrowTargets;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.cca.GameTimeComponent;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.entity.PlayerBodyEntity;
import dev.doctor4t.wathe.game.GameFunctions;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.entity.Entity;
import net.minecraft.network.ClientConnection;
import net.minecraft.network.NetworkSide;
import net.minecraft.network.PacketCallbacks;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.common.SyncedClientOptions;
import net.minecraft.server.network.ConnectedClientData;
import net.minecraft.server.network.ServerPlayNetworkHandler;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * The two-mode parity test of the attack protocol (owner 2026-12-03: one protocol so that health mode and classic
 * mode cannot drift apart). Every registered protection answers the same attack the same way with health mode off and
 * on: a fixture ({@link ProtectionParityFixture}) arms a fresh victim, the same knife attack goes through
 * {@code Attacks.strike} in each mode, and the two results must match: whether the attack was stopped, and whether
 * the protection still stands; once as it is, once piercing one layer. A protection registered without a fixture fails
 * {@link #everyProtectionHasAFixture} unless it is listed in {@link #EXEMPT} with the reason, so a new protection
 * cannot join the registry untested in one of the modes.
 * 攻击协议的双模式对照测试（所有者 2026-12-03：一套协议，使血量模式与原模式无法再各走各的）。每一项已注册的保护在血量模式关闭与
 * 开启时对同一次攻击的答复相同：夹具（{@link ProtectionParityFixture}）为新的受害者布置保护，同一次小刀攻击在两种模式下各经
 * {@code Attacks.strike} 走一遍，两次结果必须一致：攻击是否被挡下，保护是否仍在；分别以原样与穿透一层各测一次。注册了却没有夹具的
 * 保护会让 {@link #everyProtectionHasAFixture} 失败，除非它列在 {@link #EXEMPT} 中并写明理由，因此新的保护无法在某一种模式下未经
 * 测试就进入登记表。
 */
public final class ModeParityGameTest implements FabricGameTest {
    /** A knife hit's worth on the pool: it lands, and only a protection stops it. / 血量池上一次小刀受击的分量。 */
    private static final float PROBE_DAMAGE = 7.0F;

    /** One fixture per protection, made fresh for every run. / 每项保护一个夹具，每次运行都新建。 */
    private static final List<Supplier<ProtectionParityFixture>> FIXTURES = List.of(
            // Immunities, in registry order. / 免疫，按登记顺序。
            LastEscapeParityFixture::new,
            JudgeSentenceParityFixture::new,
            HiroReturnParityFixture::new,
            FactionVetoParityFixture::new,
            JesterFakeCorpseParityFixture::new,
            KnightDuelInterferenceParityFixture::new,
            RavenCrowKillLinkParityFixture::new,
            RopeInterruptParityFixture::new,
            OtherworldTargetVoidParityFixture::new,
            DioCarnivalSaveParityFixture::new,
            DormantFiendParityFixture::new,
            CharonPardonParityFixture::new,
            HannaInterruptParityFixture::new,
            JesterStasisParityFixture::new,
            StandsFirmParityFixture::new,
            PigGodChaseFreezeParityFixture::new,
            RivalBladesEvasionParityFixture::new,
            CatKillerProtectionParityFixture::new,
            RemiliaServantProtectionParityFixture::new,
            FurandoruProtectionParityFixture::new,
            SackGhostFormParityFixture::new,
            BarbarianProtectionParityFixture::new,
            DecreeMurderParityFixture::new,
            // Shields and native layers, in registry order. / 护盾与原生护盾层，按登记顺序。
            DemocracyShieldParityFixture::new,
            IronManWhiskeyParityFixture::new,
            NinjaParryParityFixture::new,
            GuardianAngelShieldParityFixture::new,
            StowawayShieldParityFixture::new,
            OtherworldShieldParityFixture::new,
            CurtainShieldParityFixture::new,
            BellRingerLayerParityFixture::new,
            PsychoArmourParityFixture::new);

    /**
     * Protections that answer every attack without voiding it (they react and let it go on). / 对每次攻击都作出反应却从不判其
     * 无效的保护。
     */
    private static final Set<Identifier> NEVER_STOPS = Set.of(KnightDuelInterference.PROTECTION,
            BlackRavenCrowTargets.KILL_LINK_PROTECTION, RopeStrangleService.INTERRUPT_PROTECTION,
            HannaFloatService.INTERRUPT_PROTECTION);

    /** Protections not checked here, each with the reason. / 不在此检查的保护及理由。 */
    private static final Map<Identifier, String> EXEMPT = new LinkedHashMap<>();

    static {
        EXEMPT.put(MedicalEffects.RESISTANCE_PROTECTION,
                "pool-only by design: it scales a hit's damage, and a classic attack is a whole kill with none to scale");
        EXEMPT.put(BearRicochetService.RICOCHET_PROTECTION,
                "a 25 % roll whose two modes differ by owner design (2026-11-30): classic deflects the whole kill, the "
                        + "pool scales only the head's share; covered by its own tests");
    }

    /**
     * Every protection in the registry has a fixture or a listed reason, and every fixture and exemption names a
     * registered protection. / 登记表中的每一项保护都有夹具或列出的理由；每个夹具与豁免都对应一项已注册的保护。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void everyProtectionHasAFixture(TestContext context) {
        Set<Identifier> registered = new TreeSet<>();
        for (AttackScope.Stage stage : AttackScope.Stage.values()) {
            registered.addAll(Protections.ids(stage));
        }
        Set<Identifier> covered = new TreeSet<>();
        for (Supplier<ProtectionParityFixture> make : FIXTURES) {
            Identifier id = make.get().protection();
            check(registered.contains(id), "the fixture's protection is registered: " + id);
            check(covered.add(id), "one fixture per protection: " + id);
        }
        for (Identifier id : EXEMPT.keySet()) {
            check(registered.contains(id), "the exemption names a registered protection: " + id);
            check(!covered.contains(id), "an exempt protection has no fixture: " + id);
        }
        List<String> missing = new ArrayList<>();
        for (Identifier id : registered) {
            // Test-only rules of other game tests are registered under their own namespace.
            // 其他游戏测试的测试专用规则注册在它们自己的命名空间下。
            if (!covered.contains(id) && !EXEMPT.containsKey(id) && !"sparkdlc_gametest".equals(id.getNamespace())) {
                missing.add(id.toString());
            }
        }
        check(missing.isEmpty(), "a protection without a two-mode fixture (add one, or an exemption with its reason): "
                + missing);
        context.complete();
    }

    /**
     * The same attack, classic and on the pool, ends alike for every protection, as it is and piercing one layer; as it
     * is, the classic attack is stopped by every protection that stops attacks at all.
     * 对每一项保护，同一次攻击在原模式与血量池上的结局相同，原样与穿透一层皆然；原样时，凡是会挡下攻击的保护都在原模式下挡下了它。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, tickLimit = 400)
    public void everyProtectionAnswersAlikeInBothModes(TestContext context) {
        List<String> differences = new ArrayList<>();
        for (Supplier<ProtectionParityFixture> make : FIXTURES) {
            for (int pierce = 0; pierce <= 1; pierce++) {
                Result classic = attack(context, make.get(), false, pierce);
                Result pool = attack(context, make.get(), true, pierce);
                Identifier id = classic.id();
                if (pierce == 0 && classic.stopped() == NEVER_STOPS.contains(id)) {
                    differences.add(id + ": classic " + (classic.stopped() ? "stops" : "lets through")
                            + " the attack it should " + (classic.stopped() ? "let through" : "stop"));
                }
                if (classic.stopped() != pool.stopped() || classic.standing() != pool.standing()) {
                    differences.add(id + " pierce " + pierce + ": classic " + classic + ", pool " + pool);
                }
            }
        }
        check(differences.isEmpty(), "the modes answer differently: " + differences);
        context.complete();
    }

    /** What became of one attack. / 一次攻击的结局。 */
    private record Result(Identifier id, boolean stopped, boolean standing) {
        @Override
        public String toString() {
            return (stopped ? "stopped" : "through") + (standing ? ", standing" : ", spent");
        }
    }

    private static Result attack(TestContext context, ProtectionParityFixture fixture, boolean pool, int pierce) {
        Identifier id = fixture.protection();
        Round round = new Round(context, "mp_" + id.getPath() + (pool ? "_p" : "_c") + pierce);
        try {
            round.begin(pool);
            ServerPlayerEntity victim = round.victim;
            @Nullable ServerPlayerEntity attacker = fixture.needsAttacker() ? round.attacker : null;
            fixture.arm(context, victim, attacker);
            Identifier reason = fixture.probeReason();
            BodyHit probe = BodyHit.of(victim, attacker == null ? round.world.getDamageSources().generic()
                            : round.world.getDamageSources().playerAttack(attacker), attacker, reason)
                    .on(EnumSet.of(BodyPart.CHEST), PROBE_DAMAGE)
                    .piercing(pierce)
                    .build();
            AttackOutcome outcome = Attacks.strike(probe, () -> GameFunctions.killPlayer(victim, true, attacker, reason));
            // A native classic hook that stops a kill (NoellesRoles' stasis) is not recorded on the classic attack, whose
            // outcome then reads LETHAL: in classic mode the victim's survival says it.
            // 原模式下挡下击杀的原生钩子（NoellesRoles 的禁锢）不记录在原模式攻击上，其结局记为 LETHAL：原模式下以受害者是否存活为准。
            boolean stopped = outcome == AttackOutcome.VOIDED || outcome == AttackOutcome.ABSORBED
                    || !pool && GameFunctions.isPlayerPlayingAndAlive(victim);
            return new Result(id, stopped, fixture.standing(victim));
        } finally {
            if (fixture instanceof AutoCloseable closeable) {
                try {
                    closeable.close();
                } catch (Exception failure) {
                    throw new GameTestException("closing the fixture of " + id + ": " + failure);
                }
            }
            round.restore();
        }
    }

    // ---- Harness (see ImmunityParityGameTest) / 测试支架（见 ImmunityParityGameTest） ----

    private static final class Round {
        final ServerWorld world;
        final GameWorldComponent game;
        final HealthModeComponent mode;
        final ServerPlayerEntity attacker;
        final ServerPlayerEntity victim;
        private final GameTimeComponent clock;
        private final GameWorldComponent.GameStatus statusBefore;
        private final boolean modeBefore;
        private final int timeBefore;
        private final int psychosBefore;

        Round(TestContext context, String name) {
            world = context.getWorld();
            game = GameWorldComponent.KEY.get(world);
            mode = HealthModeComponent.KEY.get(world.getServer().getScoreboard());
            clock = GameTimeComponent.KEY.get(world);
            statusBefore = game.getGameStatus();
            modeBefore = mode.isEnabled();
            timeBefore = clock.getTime();
            psychosBefore = game.getPsychosActive();
            attacker = newPlayer(context, name + "_a");
            victim = newPlayer(context, name + "_v");
            Vec3d feet = Vec3d.ofBottomCenter(context.getAbsolutePos(new BlockPos(1, 2, 1)));
            victim.setPosition(feet);
            attacker.setPosition(feet.add(-2.0, 0.0, 0.0));
            if (statusBefore == GameWorldComponent.GameStatus.STOPPING && game.getRoles().isEmpty()) {
                game.setGameStatus(GameWorldComponent.GameStatus.INACTIVE);
            }
            check(!game.isRunning(), "no round runs when a parity run starts: " + statusBefore);
        }

        void begin(boolean healthMode) {
            mode.setEnabled(healthMode);
            game.addRole(attacker, WatheRoles.KILLER);
            game.addRole(victim, WatheRoles.CIVILIAN);
            game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
            check(GameFunctions.isPlayerPlayingAndAlive(victim) && GameFunctions.isPlayerPlayingAndAlive(attacker),
                    "the faked round counts both players as alive");
        }

        void restore() {
            for (ServerPlayerEntity player : List.of(attacker, victim)) {
                BodyConditionService.reset(player);
                BodyHealthComponent.KEY.get(player).restoreAll();
            }
            if (game.getGameStatus() != statusBefore) {
                game.setGameStatus(statusBefore);
            }
            for (ServerPlayerEntity player : List.of(attacker, victim)) {
                UUID uuid = player.getUuid();
                game.getRoles().remove(uuid);
                game.getGameProfiles().remove(uuid);
                ((GameWorldComponentAccessor) game).sparkdlc$getDeadPlayers().remove(uuid);
                world.getEntitiesByClass(PlayerBodyEntity.class, new Box(player.getPos(), player.getPos()).expand(16.0),
                        corpse -> uuid.equals(corpse.getPlayerUuid())).forEach(Entity::discard);
            }
            if (game.getPsychosActive() != psychosBefore) {
                game.setPsychosActive(psychosBefore);
            }
            mode.setEnabled(modeBefore);
            if (clock.getTime() != timeBefore) {
                clock.setTime(timeBefore);
            }
        }
    }

    private static ServerPlayerEntity newPlayer(TestContext context, String name) {
        ServerWorld world = context.getWorld();
        String profileName = name.length() > 16 ? name.substring(name.length() - 16) : name;
        UUID uuid = UUID.nameUUIDFromBytes(("sparkdlc-gametest-mode-parity-" + name).getBytes(StandardCharsets.UTF_8));
        ServerPlayerEntity player = new ServerPlayerEntity(world.getServer(), world, new GameProfile(uuid, profileName),
                SyncedClientOptions.createDefault());
        new DeafNetworkHandler(player);
        return player;
    }

    /** Sends nothing; its superclass makes it the player's handler. / 不发送任何数据；其父类使它成为该玩家的处理器。 */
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
