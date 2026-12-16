package dev.caecorthus.sparkdlc.gamemode.rainvillage;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.caecorthus.sparkdlc.health.BodyDamageRules;
import dev.caecorthus.sparkdlc.health.BodyHealthComponent;
import dev.caecorthus.sparkdlc.health.HealthModeComponent;
import dev.caecorthus.sparkdlc.health.condition.BodyConditionService;
import dev.caecorthus.sparkdlc.health.vitality.VitalityService;
import dev.caecorthus.sparkdlc.mixin.wathe.GameWorldComponentAccessor;
import dev.caecorthus.sparkdlc.role.killer.magician.MagicianPlaybackEntity;
import dev.caecorthus.sparkdlc.role.killer.magician.MagicianPlaybackManager;
import dev.caecorthus.sparkdlc.role.killer.sackghost.GhostArt;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostClock;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostComponent;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostEscape;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostFormComponent;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostForms;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostRealmService;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostRules;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostVictimComponent;
import dev.caecorthus.sparkdlc.role.killer.sackghost.art.GhostArtUpkeep;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.entity.PlayerBodyEntity;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.entity.Entity;
import net.minecraft.entity.effect.StatusEffects;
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
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The Sack Ghost inside a Rain-Prayer Village round: it waits on the surface, has no substitute death, is wounded
 * rather than killed through its lying body, and never works against the other Vengeful Souls.
 * 祈雨村对局中的布袋鬼：在表世界中等待，没有替死，经由躺卧的本体受伤而不是被直接击杀，且从不对其他怨魂起作用。
 */
public final class RainVillageSackGhostGameTest implements FabricGameTest {
    private static final int HP = 2700;

    /** On the surface its clock stands still and nothing answers, art in hand or not; the underworld frees it. / 表世界中时钟停走、一切不应答，手持诡物亦然；进入里世界后恢复。 */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theSurfaceHoldsTheGhostAndEveryArt(TestContext context) {
        try (Stage stage = new Stage(context)) {
            ServerPlayerEntity ghost = stage.join("surface", SparkDlcRoles.sackGhost(), RainVillageSide.VENGEFUL_SOULS);
            stage.join("surface_op", WatheRoles.CIVILIAN, RainVillageSide.OPERATORS);
            stage.begin();
            stage.stage(ghost, 3);

            SackGhostRealmService.tryOpen(ghost);
            check(SackGhostClock.paused(ghost) && !SackGhostRealmService.isOpen(ghost), "no realm on the surface");
            check(!use(ghost, GhostArt.SHROUD) && ghost.getMainHandStack().getCount() == 1, "no art on the surface");

            stage.round.enterUnderworld();
            check(!SackGhostClock.paused(ghost) && use(ghost, GhostArt.SHROUD), "the underworld lets it cast");
            SackGhostRealmService.tryOpen(ghost);
            check(SackGhostRealmService.isOpen(ghost), "and open its realm");
        }
        context.complete();
    }

    /** A member dies of a weapon the substitute death answers elsewhere; its realm ends with it. / 成员死于在别处会被替死作答的武器；其里世界随之结束。 */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aMemberHasNoSubstituteDeath(TestContext context) {
        try (Stage stage = new Stage(context)) {
            ServerPlayerEntity member = stage.join("member", SparkDlcRoles.sackGhost(), RainVillageSide.VENGEFUL_SOULS);
            ServerPlayerEntity stranger = stage.join("stranger", SparkDlcRoles.sackGhost(), null);
            ServerPlayerEntity operator = stage.join("member_op", WatheRoles.CIVILIAN, RainVillageSide.OPERATORS);
            stage.begin();
            stage.round.enterUnderworld();
            stage.stage(member, 3);
            stage.stage(stranger, 3);
            SackGhostRealmService.tryOpen(member);

            // The realm's end is what a hit on the body leads to; kill past the realm form. / 越过里世界形态直接击杀。
            SackGhostForms.clear(member, SackGhostFormComponent.REALM);
            GameFunctions.killPlayer(member, true, operator, GameConstants.DeathReasons.KNIFE);
            check(!GameFunctions.isPlayerPlayingAndAlive(member) && !SackGhostForms.has(member, SackGhostFormComponent.SHADE),
                    "a member really dies");
            check(!SackGhostRealmService.isOpen(member), "and its realm ends");

            GameFunctions.killPlayer(stranger, true, operator, GameConstants.DeathReasons.KNIFE);
            check(GameFunctions.isPlayerPlayingAndAlive(stranger)
                    && SackGhostForms.has(stranger, SackGhostFormComponent.SHADE), "a ghost of no side still escapes");
        }
        context.complete();
    }

    /**
     * Weapons and vanilla damage on the lying body take points from a life that is one number, and the hit that uses
     * it up kills; the other souls miss it. / 作用于躺卧本体的武器与原版伤害从单一数值的生命中扣除点数，耗尽它的那一击才击杀；其他怨魂
     * 打不中它。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theLyingBodyPassesWoundsToTheGhostsLife(TestContext context) {
        try (Stage stage = new Stage(context)) {
            ServerPlayerEntity ghost = stage.join("body", SparkDlcRoles.sackGhost(), RainVillageSide.VENGEFUL_SOULS);
            ServerPlayerEntity soul = stage.join("body_soul", WatheRoles.CIVILIAN, RainVillageSide.VENGEFUL_SOULS);
            ServerPlayerEntity operator = stage.join("body_op", WatheRoles.CIVILIAN, RainVillageSide.OPERATORS);
            stage.begin();
            stage.round.enterUnderworld();
            stage.stage(ghost, 3);
            VitalityService.start(ghost, HP, 0);
            SackGhostRealmService.tryOpen(ghost);
            MagicianPlaybackEntity body = SackGhostRealmService.body(ghost);
            check(body != null, "the body lies there");

            knife(body, soul);
            check(!body.damage(stage.world.getDamageSources().playerAttack(soul), 10.0F), "a soul's arrow is not taken");
            check(VitalityService.hpOf(ghost) == HP, "its own side cannot hit it");

            knife(body, operator);
            int left = HP - SackGhostRules.BODY_HIT_POINTS;
            check(VitalityService.hpOf(ghost) == left && SackGhostRealmService.isOpen(ghost),
                    "a weapon takes fixed points: " + VitalityService.hpOf(ghost));
            check(body.damage(stage.world.getDamageSources().playerAttack(operator), 10.0F),
                    "an Operator's arrow is taken, so it is used up");
            left -= BodyDamageRules.fromVanilla(10.0F);
            check(VitalityService.hpOf(ghost) == left && GameFunctions.isPlayerPlayingAndAlive(ghost),
                    "vanilla damage takes its own: " + VitalityService.hpOf(ghost));

            VitalityService.start(ghost, SackGhostRules.BODY_HIT_POINTS, 0);
            knife(body, operator);
            check(!GameFunctions.isPlayerPlayingAndAlive(ghost) && !SackGhostRealmService.isOpen(ghost)
                    && body.isRemoved(), "the last points kill it and end the realm");
        }
        context.complete();
    }

    /** The realm opens over the Operators only; a soul keeps its sight and its legs. / 里世界只压向干员；怨魂保有视野与行动力。 */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theRealmSparesTheOtherSouls(TestContext context) {
        try (Stage stage = new Stage(context)) {
            ServerPlayerEntity ghost = stage.join("spare", SparkDlcRoles.sackGhost(), RainVillageSide.VENGEFUL_SOULS);
            ServerPlayerEntity soul = stage.join("spare_soul", WatheRoles.CIVILIAN, RainVillageSide.VENGEFUL_SOULS);
            ServerPlayerEntity operator = stage.join("spare_op", WatheRoles.CIVILIAN, RainVillageSide.OPERATORS);
            stage.begin();
            stage.round.enterUnderworld();
            stage.stage(ghost, 3);
            SackGhostRealmService.tryOpen(ghost);
            check(operator.hasStatusEffect(StatusEffects.DARKNESS), "an Operator is blinded");
            check(!soul.hasStatusEffect(StatusEffects.DARKNESS), "a soul is not");
        }
        context.complete();
    }

    /**
     * An Operator has no sanity: the Parasite drains the virtual health the realm melee drains, and kills when both
     * together have used it up. / 干员没有心情值：寄生吸取里世界近战所扣的虚拟血量，两者合计耗尽时击杀。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theParasiteFeedsOnAnOperatorsVirtualHealth(TestContext context) {
        try (Stage stage = new Stage(context)) {
            ServerPlayerEntity ghost = stage.join("feed", SparkDlcRoles.sackGhost(), RainVillageSide.VENGEFUL_SOULS);
            ServerPlayerEntity operator = stage.join("feed_op", SparkDlcRoles.operator(), RainVillageSide.OPERATORS);
            stage.begin();
            stage.round.enterUnderworld();
            stage.stage(ghost, 2);
            SackGhostComponent state = SackGhostComponent.KEY.get(ghost);
            int pulse = SackGhostRules.toVirtualDamage(GhostArt.PARASITE.baseSan());
            int pulses = 3;
            state.damageVirtualHealth(operator.getUuid(), SackGhostRules.VIRTUAL_HEALTH - pulses * pulse);

            check(use(ghost, GhostArt.PARASITE) && GhostArtUpkeep.isParasitized(operator), "the Parasite takes hold");
            int ticks = pulses * SackGhostRules.PARASITE_PULSE_INTERVAL_TICKS;
            for (int i = 1; i < ticks; i++) {
                GhostArtUpkeep.tick(stage.world.getServer());
            }
            check(GameFunctions.isPlayerPlayingAndAlive(operator)
                    && state.virtualHealth(operator.getUuid()) == pulse, "one pulse is left");
            GhostArtUpkeep.tick(stage.world.getServer());
            check(!GameFunctions.isPlayerPlayingAndAlive(operator), "the last pulse kills");
            check(state.virtualHealth(operator.getUuid()) == SackGhostRules.VIRTUAL_HEALTH,
                    "and whoever comes back starts from full");
        }
        context.complete();
    }

    // ==================== harness / 测试支架 ====================

    private static void knife(MagicianPlaybackEntity body, ServerPlayerEntity attacker) {
        MagicianPlaybackManager.endPuppet(body, attacker, GameConstants.DeathReasons.KNIFE, null);
    }

    private static boolean use(ServerPlayerEntity holder, GhostArt art) {
        holder.getInventory().selectedSlot = 0;
        holder.getInventory().setStack(0, new ItemStack(SparkDlcItems.ghostArt(art)));
        return holder.interactionManager.interactItem(holder, holder.getWorld(), holder.getMainHandStack(),
                Hand.MAIN_HAND).isAccepted();
    }

    private static void check(boolean condition, String what) {
        if (!condition) {
            throw new GameTestException(what);
        }
    }

    /**
     * A faked ACTIVE round of the mode: only its sides and phase exist, its game loop does not run. Players stand in
     * a row, each looking at the next. / 伪造的一局该模式 ACTIVE 对局：只有阵营与阶段，不运行其游戏循环。玩家站成一排，各自看向下一人。
     */
    private static final class Stage implements AutoCloseable {
        final ServerWorld world;
        final RainVillageRoundComponent round;
        private final GameWorldComponent game;
        private final HealthModeComponent mode;
        private final boolean modeBefore;
        private final GameWorldComponent.GameStatus statusBefore;
        private final Vec3d first;
        private final Map<UUID, RainVillageSide> sides = new LinkedHashMap<>();
        private final List<ServerPlayerEntity> cast = new ArrayList<>();

        Stage(TestContext context) {
            world = context.getWorld();
            round = RainVillageRoundComponent.KEY.get(world);
            game = GameWorldComponent.KEY.get(world);
            mode = HealthModeComponent.KEY.get(world.getServer().getScoreboard());
            modeBefore = mode.isEnabled();
            statusBefore = game.getGameStatus();
            first = Vec3d.ofBottomCenter(context.getAbsolutePos(new BlockPos(1, 2, 4)));
            if (statusBefore == GameWorldComponent.GameStatus.STOPPING && game.getRoles().isEmpty()) {
                game.setGameStatus(GameWorldComponent.GameStatus.INACTIVE);
            }
            check(!game.isRunning() && !round.active(), "no round runs when a test starts: " + statusBefore);
            mode.setEnabled(true);
            game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
        }

        ServerPlayerEntity join(String name, Role role, @Nullable RainVillageSide side) {
            UUID uuid = UUID.nameUUIDFromBytes(("sparkdlc-gametest-rain-sack-ghost-" + name)
                    .getBytes(StandardCharsets.UTF_8));
            ServerPlayerEntity player = new ServerPlayerEntity(world.getServer(), world, new GameProfile(uuid, name),
                    SyncedClientOptions.createDefault());
            new SilentNetworkHandler(player);
            player.refreshPositionAndAngles(first.x + 2.0 * cast.size(), first.y, first.z, -90.0F, 0.0F);
            player.setHeadYaw(-90.0F);
            game.addRole(player, role);
            cast.add(player);
            if (side != null) {
                sides.put(uuid, side);
            }
            check(world.spawnEntity(player), name + " is in the world");
            online().put(uuid, player);
            players().add(player);
            check(GameFunctions.isPlayerPlayingAndAlive(player), "the faked round counts " + name + " as alive");
            return player;
        }

        void begin() {
            round.begin(sides, 0);
        }

        void stage(ServerPlayerEntity ghost, int value) {
            SackGhostComponent state = SackGhostComponent.KEY.get(ghost);
            state.begin(8);
            state.setStage(value);
        }

        @Override
        public void close() {
            // INACTIVE while the realms are dropped: no execution, no teleport. / 清理里世界时置为 INACTIVE：不处决、不传送。
            game.setGameStatus(GameWorldComponent.GameStatus.INACTIVE);
            for (ServerPlayerEntity player : cast) {
                SackGhostRealmService.end(player, false);
                SackGhostEscape.end(player);
                GhostArtUpkeep.clear(player);
            }
            for (ServerPlayerEntity player : cast) {
                UUID uuid = player.getUuid();
                player.clearStatusEffects();
                VitalityService.end(player);
                BodyConditionService.reset(player);
                BodyHealthComponent.KEY.get(player).restoreAll();
                SackGhostComponent.KEY.get(player).clear();
                SackGhostFormComponent.KEY.get(player).clear();
                SackGhostVictimComponent.KEY.get(player).clear();
                online().remove(uuid, player);
                players().remove(player);
                game.getRoles().remove(uuid);
                game.getGameProfiles().remove(uuid);
                ((GameWorldComponentAccessor) game).sparkdlc$getDeadPlayers().remove(uuid);
                player.remove(Entity.RemovalReason.DISCARDED);
            }
            world.getEntitiesByClass(PlayerBodyEntity.class, new Box(first, first).expand(32.0),
                    corpse -> sides.containsKey(corpse.getPlayerUuid())).forEach(Entity::discard);
            round.clear();
            mode.setEnabled(modeBefore);
            game.setGameStatus(statusBefore);
        }

        @SuppressWarnings("unchecked")
        private Map<UUID, ServerPlayerEntity> online() {
            return (Map<UUID, ServerPlayerEntity>) playerManagerField("playerMap");
        }

        @SuppressWarnings("unchecked")
        private List<ServerPlayerEntity> players() {
            return (List<ServerPlayerEntity>) playerManagerField("players");
        }

        private Object playerManagerField(String name) {
            try {
                Field field = PlayerManager.class.getDeclaredField(name);
                field.setAccessible(true);
                return field.get(world.getServer().getPlayerManager());
            } catch (ReflectiveOperationException failure) {
                throw new GameTestException("the player manager has no " + name + ": " + failure);
            }
        }
    }

    /** Sends nothing. / 不发送任何数据包。 */
    private static final class SilentNetworkHandler extends ServerPlayNetworkHandler {
        SilentNetworkHandler(ServerPlayerEntity player) {
            super(player.getServer(), new ClientConnection(NetworkSide.CLIENTBOUND), player,
                    ConnectedClientData.createDefault(player.getGameProfile(), false));
        }

        @Override
        public void send(Packet<?> packet, @Nullable PacketCallbacks callbacks) {
        }
    }
}
