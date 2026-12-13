package dev.caecorthus.sparkdlc.gametest;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.caecorthus.sparkdlc.cooldown.api.CooldownKind;
import dev.caecorthus.sparkdlc.cooldown.api.CooldownSlot;
import dev.caecorthus.sparkdlc.cooldown.api.ForcedCooldowns;
import dev.caecorthus.sparkdlc.economy.RoleEconomyRules;
import dev.caecorthus.sparkdlc.faction.api.FactionIds;
import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.caecorthus.sparkdlc.mixin.wathe.GameWorldComponentAccessor;
import dev.caecorthus.sparkdlc.role.civilian.decreemage.Decree;
import dev.caecorthus.sparkdlc.role.civilian.decreemage.DecreeBoundComponent;
import dev.caecorthus.sparkdlc.role.civilian.decreemage.DecreeCastC2SPayload;
import dev.caecorthus.sparkdlc.role.civilian.decreemage.DecreeDomain;
import dev.caecorthus.sparkdlc.role.civilian.decreemage.DecreeDomainService;
import dev.caecorthus.sparkdlc.role.civilian.decreemage.DecreeEffects;
import dev.caecorthus.sparkdlc.role.civilian.decreemage.DecreeHands;
import dev.caecorthus.sparkdlc.role.civilian.decreemage.DecreeImpactS2CPayload;
import dev.caecorthus.sparkdlc.role.civilian.decreemage.DecreeMageCastService;
import dev.caecorthus.sparkdlc.role.civilian.decreemage.DecreeMageComponent;
import dev.caecorthus.sparkdlc.role.civilian.decreemage.DecreeMageRules;
import dev.caecorthus.sparkdlc.role.civilian.decreemage.DecreeMageRules.Verdict;
import dev.caecorthus.sparkdlc.role.civilian.decreemage.Decrees;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.api.event.GameEvents;
import dev.doctor4t.wathe.api.event.ResetPlayer;
import dev.doctor4t.wathe.api.event.RoleAssigned;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import dev.doctor4t.wathe.entity.PlayerBodyEntity;
import dev.doctor4t.wathe.game.GameConstants;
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
import net.minecraft.server.PlayerManager;
import net.minecraft.server.network.ConnectedClientData;
import net.minecraft.server.network.ServerPlayNetworkHandler;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;
import net.minecraft.text.TranslatableTextContent;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The Decree Mage (律令法师, owner 2026-12-09), its foundation: the word list with its prices and durations, the cast's
 * gates, price, cooldowns and once-per-round rule, the domain (who it binds, the spared 禁止光明 caster, entering and
 * leaving, its ends, the replacement by a new cast), the state every restriction reads ({@code Decrees}), the leased
 * status effects with what they give back, 禁止盲视 beating 禁止光明, and 禁止释放技能 as a role-skill block.
 *
 * <p>The harness is that of {@code TomatoHeadGameTest}: real server players that never join, one server task per test
 * and a {@code finally} that puts every global back. World time stands still inside a test, so the world tick of the
 * domain service is called by hand and an end tick is set directly where time would have to pass.</p>
 *
 * 律令法师（所有者 2026-12-09）的基础部分：词库及其价格与时长，施放的门槛、价格、冷却与每局一次，领域（约束谁、被豁免的“禁止光明”
 * 施法者、进入与离开、各种结束、被新施放取代），所有限制读取的状态（{@code Decrees}），短租状态效果及其归还，“禁止盲视”压过“禁止光明”，
 * 以及作为职业技能封锁的“禁止释放技能”。
 *
 * <p>测试支架沿用 {@code TomatoHeadGameTest}：从未加入的真实服务端玩家，每个测试一个服务器任务，并在 {@code finally} 中恢复所有全局
 * 状态。测试内世界时间静止，因此领域服务的世界刻由手动调用，需要时间流逝之处直接设置结束刻。</p>
 */
public final class DecreeMageGameTest implements FabricGameTest {
    // ---- Pure rules / 纯规则 ----

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void thePureRules(TestContext context) {
        List<String> ids = List.of("murder", "movement", "speech", "teleport", "invisibility", "item_use",
                "inventory", "skill", "morph", "gun", "knife", "blindness", "sprint", "revival", "hotbar", "light");
        check(Decree.values().length == 16, "sixteen decrees: " + Decree.values().length);
        for (Decree decree : Decree.values()) {
            int i = decree.ordinal();
            // Owner 2026-12-12: every decree 150 coins and 15 s. / 所有者 2026-12-12：每条律令 150 金币、15 秒。
            check(decree.id().equals(ids.get(i)) && decree.cost() == 150, decree + " is " + ids.get(i) + " for 150: "
                    + decree.id() + " " + decree.cost());
            check(decree.durationTicks() == 300, decree + " lasts " + decree.durationTicks());
            check(Decree.byId(decree.id()) == decree && Decree.byOrdinal(i) == decree
                    && decree.translationKey().equals("decree.sparkdlc." + decree.id())
                    && decree.id().length() <= Decree.MAX_ID_LENGTH, decree + " is found by its id");
        }
        check(Decree.byId("MURDER") == null && Decree.byId("") == null && Decree.byId(null) == null
                && Decree.byId("杀人") == null && Decree.byOrdinal(-1) == null && Decree.byOrdinal(16) == null,
                "only an exact id is a decree");

        check(Decree.RADIUS == 15, "15 blocks");
        check(Decree.MOVEMENT.contains(0.0, true) && Decree.MOVEMENT.contains(225.0, false)
                && !Decree.MOVEMENT.contains(225.0001, false), "a sphere of 15 blocks, the edge included");
        check(!Decree.MOVEMENT.contains(-1.0, false) && !Decree.MOVEMENT.contains(Double.NaN, false)
                && !Decree.MOVEMENT.contains(Double.POSITIVE_INFINITY, false), "no nonsense distance is inside");
        check(!Decree.LIGHT.contains(0.0, true) && Decree.LIGHT.contains(0.0, false)
                && Decree.LIGHT.contains(225.0, false), "LIGHT spares its caster and nobody else");
        for (Decree decree : Decree.values()) {
            check(decree.contains(100.0, true) == (decree != Decree.LIGHT), decree + " binds its caster");
        }
        UUID mage = UUID.randomUUID();
        check(!new DecreeDomain(mage, Decree.LIGHT, 10L).binds(mage)
                && new DecreeDomain(mage, Decree.LIGHT, 10L).binds(UUID.randomUUID())
                && new DecreeDomain(mage, Decree.MURDER, 10L).binds(mage), "the domain says the same");
        check(new DecreeDomain(mage, Decree.MURDER, 10L).runsAt(9L) && !new DecreeDomain(mage, Decree.MURDER, 10L)
                .runsAt(10L) && new DecreeDomain(mage, Decree.MURDER, 10L).ticksLeft(4L) == 6, "it runs to its end tick");

        check(verdict(true, true, true, false, false, false, true, false, true, true, true) == Verdict.CAST, "in order");
        check(verdict(false, true, true, false, false, false, true, false, true, true, true) == Verdict.REFUSE, "role");
        check(verdict(true, false, true, false, false, false, true, false, true, true, true) == Verdict.REFUSE, "round");
        check(verdict(true, true, false, false, false, false, true, false, true, true, true) == Verdict.REFUSE, "alive");
        check(verdict(true, true, true, true, false, false, true, false, true, true, true) == Verdict.REFUSE, "swallowed");
        check(verdict(true, true, true, false, true, false, true, false, true, true, true) == Verdict.REFUSE, "stunned");
        check(verdict(true, true, true, false, false, true, true, false, true, true, true) == Verdict.REFUSE,
                "role skills blocked");
        check(verdict(true, true, true, false, false, false, false, true, false, false, false) == Verdict.COOLING_DOWN,
                "the cooldown comes before everything that speaks");
        check(verdict(true, true, true, false, false, false, true, true, false, false, false) == Verdict.FEARED,
                "then Fear");
        check(verdict(true, true, true, false, false, false, true, false, false, false, false)
                == Verdict.UNKNOWN_DECREE, "then the word");
        check(verdict(true, true, true, false, false, false, true, false, true, false, false) == Verdict.ALREADY_USED,
                "then once per round");
        check(verdict(true, true, true, false, false, false, true, false, true, true, false) == Verdict.NO_COINS,
                "then the coins");
        check(DecreeMageRules.OPENING_COOLDOWN_TICKS == 1600 && DecreeMageRules.CAST_COOLDOWN_TICKS == 1300,
                "80 s at the start, 65 s after a decree");
        check(DecreeCastC2SPayload.PAYLOAD_ID.toString().equals("sparkdlc:decree_cast")
                && DecreeImpactS2CPayload.PAYLOAD_ID.toString().equals("sparkdlc:decree_impact")
                && DecreeEffects.RANGE_ID.toString().equals("sparkdlc:decree_range")
                && DecreeMageComponent.KEY.getId().toString().equals("sparkdlc:decree_mage_player")
                && DecreeBoundComponent.KEY.getId().toString().equals("sparkdlc:decree_bound"), "the published ids");
        context.complete();
    }

    /** A civilian with good-role money and the StarRailExpress colour. */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theRoleIsACivilianWithCoins(TestContext context) {
        Role role = SparkDlcRoles.decreeMage();
        check(role != null && DecreeMageRules.ROLE_ID.equals(role.identifier())
                && "sparkdlc:decree_mage".equals(role.identifier().toString()), "registered as sparkdlc:decree_mage");
        check(role.color() == 0xEED796 && DecreeMageRules.isDecreeMage(role)
                && !DecreeMageRules.isDecreeMage(WatheRoles.CIVILIAN) && !DecreeMageRules.isDecreeMage(null),
                "StarRailExpress's colour, and its own role only");
        check(FactionIds.CIVILIAN.equals(SparkFactionApi.resolveBaseFaction(role)), "a civilian: "
                + SparkFactionApi.resolveBaseFaction(role));
        check(WatheRoles.ROLES.contains(role), "in Wathe's role list");
        check(RoleEconomyRules.isGoodMoneyRole(role), "good-role money: 0 at the start, +50 per task");
        context.complete();
    }

    // ---- The cast / 施放 ----

    /** The opening cooldown, the price, the 65 s, the used mark, and every refusal that speaks. */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aCastCostsCoinsAndIsOncePerRound(TestContext context) {
        Stage stage = new Stage(context);
        try {
            List<String> heard = new ArrayList<>();
            ServerPlayerEntity mage = stage.join("dc_mage", SparkDlcRoles.decreeMage(), 0.0, 0.0, heard);
            PlayerShopComponent shop = PlayerShopComponent.KEY.get(mage);
            DecreeMageComponent state = DecreeMageComponent.KEY.get(mage);
            long now = stage.world.getTime();

            // Dealt the role: 80 s before the first decree. / 抽到职业：80 秒后才能颁布第一条律令。
            state.markUsed(Decree.GUN);
            RoleAssigned.EVENT.invoker().assignRole(mage, SparkDlcRoles.decreeMage());
            check(state.readyTick() == now + 1600L && state.usedMask() == 0, "80 s opening cooldown, nothing used: "
                    + (state.readyTick() - now));
            shop.setBalance(1000);
            DecreeMageCastService.tryCast(mage, "movement");
            check(heard.contains(DecreeMageCastService.COOLDOWN_KEY) && shop.getBalance() == 1000
                    && DecreeDomainService.activeDomains().isEmpty(), "told the cooldown, nothing spent: " + heard);

            heard.clear();
            state.setReadyTick(0L);
            shop.setBalance(Decree.MOVEMENT.cost() - 1);
            DecreeMageCastService.tryCast(mage, "movement");
            check(heard.contains(DecreeMageCastService.FUNDS_KEY) && shop.getBalance() == 149
                    && state.readyTick() == 0L && !state.isUsed(Decree.MOVEMENT)
                    && DecreeDomainService.activeDomains().isEmpty(), "one coin short: nothing happens: " + heard);

            heard.clear();
            DecreeMageCastService.tryCast(mage, "移动");
            DecreeMageCastService.tryCast(mage, null);
            check(heard.equals(List.of(DecreeMageCastService.INVALID_KEY, DecreeMageCastService.INVALID_KEY))
                    && shop.getBalance() == 149 && state.readyTick() == 0L, "only an id of the list is a decree: " + heard);

            heard.clear();
            shop.setBalance(Decree.MOVEMENT.cost() + 50);
            DecreeMageCastService.tryCast(mage, "movement");
            check(shop.getBalance() == 50, "150 coins spent: " + shop.getBalance());
            check(state.readyTick() == now + 1300L, "65 s of cooldown from the cast: " + (state.readyTick() - now));
            check(state.isUsed(Decree.MOVEMENT) && state.usedMask() == 1 << Decree.MOVEMENT.ordinal(),
                    "marked used: " + state.usedMask());
            check(DecreeDomainService.activeDomains().equals(List.of(
                    new DecreeDomain(mage.getUuid(), Decree.MOVEMENT, now + 300L))), "a 15 s domain: "
                    + DecreeDomainService.activeDomains());
            check(Decrees.isRestricted(mage, Decree.MOVEMENT), "bound in the very tick of the cast");
            check(heard.isEmpty(), "no line for a decree that was issued: " + heard);

            // Ready again: the same decree is refused, another one is not. / 再次就绪：同一条律令被拒绝，另一条可以。
            state.setReadyTick(0L);
            shop.setBalance(1000);
            DecreeMageCastService.tryCast(mage, "movement");
            check(heard.contains(DecreeMageCastService.USED_KEY) && shop.getBalance() == 1000
                    && state.readyTick() == 0L, "once per round: " + heard);
            DecreeMageCastService.tryCast(mage, "murder");
            check(shop.getBalance() == 850 && state.isUsed(Decree.MURDER) && state.isUsed(Decree.MOVEMENT)
                    && DecreeDomainService.activeDomains().equals(List.of(
                            new DecreeDomain(mage.getUuid(), Decree.MURDER, now + 300L))),
                    "150 coins for 15 s without killing, in place of the old domain: "
                            + DecreeDomainService.activeDomains());

            ResetPlayer.EVENT.invoker().onReset(mage);
            check(state.readyTick() == 0L && state.usedMask() == 0 && DecreeDomainService.activeDomains().isEmpty(),
                    "a Wathe reset forgets the cooldown, the used decrees and the domain");
        } finally {
            stage.restore();
        }
        context.complete();
    }

    /** Another role, a dead Decree Mage and one outside an ACTIVE round are refused for free, without a word. */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void refusedRequestsDoNothing(TestContext context) {
        Stage stage = new Stage(context);
        try {
            List<String> heard = new ArrayList<>();
            List<ServerPlayerEntity> refused = new ArrayList<>();
            for (Role other : List.of(WatheRoles.CIVILIAN, WatheRoles.KILLER, SparkDlcRoles.tomatoHead())) {
                refused.add(stage.join("dr_" + other.identifier().getPath(), other, 0.0, 2.0, heard));
            }
            ServerPlayerEntity dead = stage.join("dr_dead", SparkDlcRoles.decreeMage(), 2.0, 0.0, heard);
            ServerPlayerEntity idle = stage.join("dr_idle", SparkDlcRoles.decreeMage(), 0.0, -2.0, heard);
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
                DecreeMageCastService.tryCast(player, "speech");
                stage.game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
                check(PlayerShopComponent.KEY.get(player).getBalance() == 500
                                && DecreeMageComponent.KEY.get(player).readyTick() == 0L
                                && DecreeMageComponent.KEY.get(player).usedMask() == 0
                                && DecreeDomainService.activeDomains().isEmpty() && heard.isEmpty(),
                        player.getGameProfile().getName() + " is refused for free: " + heard);
            }
        } finally {
            stage.restore();
        }
        context.complete();
    }

    /** The forced-cooldown store is the Decree Mage's alone, 65 s nominal, and raises the ready tick. */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theForcedCooldownStoreIsTheDecreeMagesAlone(TestContext context) {
        Stage stage = new Stage(context);
        try {
            ServerPlayerEntity mage = stage.join("df_mage", SparkDlcRoles.decreeMage(), -2.0, 0.0, null);
            ServerPlayerEntity civilian = stage.join("df_civilian", WatheRoles.CIVILIAN, 2.0, 0.0, null);
            CooldownSlot slot = ForcedCooldowns.slots(mage, CooldownKind.ROLE_SKILL).stream()
                    .filter(candidate -> DecreeMageRules.CAST_SKILL_ID.equals(candidate.id())).findFirst()
                    .orElseThrow(() -> new GameTestException("the Decree Mage has the cast slot"));
            check(slot.nominalTicks().orElse(-1) == DecreeMageRules.CAST_COOLDOWN_TICKS, "a 65 s nominal");
            check(ForcedCooldowns.slots(civilian, CooldownKind.ROLE_SKILL).stream()
                    .noneMatch(candidate -> DecreeMageRules.CAST_SKILL_ID.equals(candidate.id())),
                    "a Civilian has no such slot");
            check(ForcedCooldowns.raise(mage, slot, 600), "a forced cooldown writes");
            check(DecreeMageComponent.KEY.get(mage).readyTick() == stage.world.getTime() + 600L,
                    "and raises the ready tick");
        } finally {
            stage.restore();
        }
        context.complete();
    }

    // ---- The domain / 领域 ----

    /**
     * 禁止移动: the caster and a nearby player of another role are bound and slowed (Slowness IV) and carry the
     * marker; a player 16 blocks away, a dead one and a spectator are not. Leaving frees, and the Slowness a player
     * had before comes back.
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aDomainBindsWhoStandsInIt(TestContext context) {
        Stage stage = new Stage(context);
        try {
            ServerPlayerEntity mage = stage.join("db_mage", SparkDlcRoles.decreeMage(), 0.0, 0.0, null);
            ServerPlayerEntity near = stage.join("db_near", WatheRoles.KILLER, 2.0, 0.0, null);
            ServerPlayerEntity edge = stage.join("db_edge", WatheRoles.CIVILIAN, 0.0, 0.0, null);
            ServerPlayerEntity far = stage.join("db_far", WatheRoles.CIVILIAN, 0.0, 0.0, null);
            ServerPlayerEntity dead = stage.join("db_dead", WatheRoles.CIVILIAN, -1.0, 0.0, null);
            edge.setPosition(stage.centre.add(15.0, 0.0, 0.0));
            far.setPosition(stage.centre.add(15.01, 0.0, 0.0));
            stage.game.markPlayerDead(dead.getUuid());
            // Slowness I for 30 s from somewhere else. / 来自别处的 30 秒缓慢 I。
            near.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 600, 0));
            long now = stage.world.getTime();

            DecreeDomainService.cast(mage, Decree.MOVEMENT);
            DecreeDomain domain = new DecreeDomain(mage.getUuid(), Decree.MOVEMENT, now + 300L);
            for (ServerPlayerEntity bound : List.of(mage, near, edge)) {
                String name = bound.getGameProfile().getName();
                check(Decrees.isRestricted(bound, Decree.MOVEMENT) && Decrees.isInAnyDomain(bound)
                        && Decrees.domainsAround(bound).equals(List.of(domain)), name + " is bound at once: "
                        + Decrees.domainsAround(bound));
                check(!Decrees.isRestricted(bound, Decree.MURDER) && !Decrees.isRestricted(bound, Decree.SPRINT),
                        name + " is bound by this decree only");
                StatusEffectInstance slowness = bound.getStatusEffect(StatusEffects.SLOWNESS);
                check(slowness != null && slowness.getAmplifier() == 3, name + " has Slowness IV: " + slowness);
                StatusEffectInstance marker = bound.getStatusEffect(DecreeEffects.range());
                check(marker != null && marker.getDuration() == 300 && marker.shouldShowIcon()
                        && !marker.shouldShowParticles(), name + " carries the marker for the domain's time: " + marker);
            }
            for (ServerPlayerEntity free : List.of(far, dead)) {
                String name = free.getGameProfile().getName();
                check(!Decrees.isRestricted(free, Decree.MOVEMENT) && Decrees.domainsAround(free).isEmpty()
                        && !Decrees.isInAnyDomain(free) && !free.hasStatusEffect(StatusEffects.SLOWNESS)
                        && !free.hasStatusEffect(DecreeEffects.range()), name + " is in no domain");
            }
            check(DecreeDomainService.isRestrictedAt(stage.world, stage.centre.add(0.0, 15.0, 0.0), Decree.MOVEMENT)
                    && !DecreeDomainService.isRestrictedAt(stage.world, stage.centre.add(0.0, 15.01, 0.0),
                    Decree.MOVEMENT)
                    && !DecreeDomainService.isRestrictedAt(stage.world, stage.centre, Decree.MURDER)
                    && !DecreeDomainService.isRestrictedAt(null, stage.centre, Decree.MOVEMENT)
                    && DecreeDomainService.isRestrictedAt(stage.world, dead.getPos(), Decree.MOVEMENT),
                    "a place is judged by distance alone, a dead player's place too");

            // The tick changes nothing for who stays. / 留在原地的人，世界刻不改变任何东西。
            DecreeDomainService.tick(stage.world);
            check(Decrees.isRestricted(near, Decree.MOVEMENT) && Decrees.isRestricted(mage, Decree.MOVEMENT)
                    && DecreeDomainService.activeDomains().equals(List.of(domain)), "still bound after a tick");

            // Leaving frees; entering binds. / 离开即解除；进入即受约束。
            near.setPosition(stage.centre.add(0.0, 0.0, 15.5));
            far.setPosition(stage.centre.add(0.0, 0.0, 14.5));
            DecreeDomainService.tick(stage.world);
            check(!Decrees.isRestricted(near, Decree.MOVEMENT) && Decrees.domainsAround(near).isEmpty()
                    && !near.hasStatusEffect(DecreeEffects.range()), "who walks out is free");
            StatusEffectInstance back = near.getStatusEffect(StatusEffects.SLOWNESS);
            check(back != null && back.getAmplifier() == 0 && back.getDuration() == 600,
                    "and has the Slowness I of before again: " + back);
            check(Decrees.isRestricted(far, Decree.MOVEMENT) && far.hasStatusEffect(DecreeEffects.range())
                    && far.getStatusEffect(StatusEffects.SLOWNESS) != null
                    && far.getStatusEffect(StatusEffects.SLOWNESS).getAmplifier() == 3, "who walks in is bound");

            // The domain follows its caster. / 领域跟随施法者移动。
            mage.setPosition(stage.centre.add(0.0, 0.0, 15.5));
            DecreeDomainService.tick(stage.world);
            check(Decrees.isRestricted(near, Decree.MOVEMENT) && Decrees.isRestricted(far, Decree.MOVEMENT)
                    && !Decrees.isRestricted(edge, Decree.MOVEMENT) && !edge.hasStatusEffect(StatusEffects.SLOWNESS),
                    "the domain moves with the mage");
            mage.setPosition(stage.centre);

            // A spectator is in no domain. / 旁观者不在任何领域内。
            far.interactionManager.changeGameMode(net.minecraft.world.GameMode.SPECTATOR);
            DecreeDomainService.tick(stage.world);
            check(!Decrees.isRestricted(far, Decree.MOVEMENT) && !far.hasStatusEffect(StatusEffects.SLOWNESS),
                    "a spectator is freed");
        } finally {
            stage.restore();
        }
        context.complete();
    }

    /**
     * 禁止光明 spares its caster (who still stands in the domain and carries the marker) and blinds and darkens the
     * others; a second mage's 禁止盲视 over it takes both effects away and keeps them away; when it ends they return.
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void lightSparesItsCasterAndBlindnessBeatsLight(TestContext context) {
        Stage stage = new Stage(context);
        try {
            ServerPlayerEntity mage = stage.join("dl_mage", SparkDlcRoles.decreeMage(), 0.0, 0.0, null);
            ServerPlayerEntity second = stage.join("dl_second", SparkDlcRoles.decreeMage(), -2.0, 0.0, null);
            ServerPlayerEntity other = stage.join("dl_other", WatheRoles.CIVILIAN, 2.0, 0.0, null);
            long now = stage.world.getTime();

            DecreeDomainService.cast(mage, Decree.LIGHT);
            DecreeDomain light = new DecreeDomain(mage.getUuid(), Decree.LIGHT, now + 300L);
            check(!Decrees.isRestricted(mage, Decree.LIGHT) && Decrees.domainsAround(mage).equals(List.of(light))
                    && Decrees.isInAnyDomain(mage), "the caster stands in its domain, unbound");
            check(!mage.hasStatusEffect(StatusEffects.BLINDNESS) && !mage.hasStatusEffect(StatusEffects.DARKNESS)
                    && mage.hasStatusEffect(DecreeEffects.range()), "it keeps its sight and carries the marker");
            for (ServerPlayerEntity bound : List.of(other, second)) {
                check(Decrees.isRestricted(bound, Decree.LIGHT) && bound.hasStatusEffect(StatusEffects.BLINDNESS)
                        && bound.hasStatusEffect(StatusEffects.DARKNESS), bound.getGameProfile().getName()
                        + " is blind and in the dark");
                // Owner 2026-12-12: and has no instinct. / 所有者 2026-12-12：也没有本能。
                check(DecreeHands.blocksInstinct(bound), bound.getGameProfile().getName() + " has no instinct");
            }
            check(!DecreeHands.blocksInstinct(mage), "the caster keeps his instinct");

            // Domains of two mages overlap. / 两位法师的领域重叠。
            DecreeDomainService.cast(second, Decree.BLINDNESS);
            DecreeDomain clear = new DecreeDomain(second.getUuid(), Decree.BLINDNESS, now + 300L);
            check(DecreeDomainService.activeDomains().equals(List.of(light, clear)), "two domains: "
                    + DecreeDomainService.activeDomains());
            check(Decrees.domainsAround(other).equals(List.of(light, clear)) && Decrees.isRestricted(other, Decree.LIGHT)
                    && Decrees.isRestricted(other, Decree.BLINDNESS), "the other stands in both");
            check(!other.hasStatusEffect(StatusEffects.BLINDNESS) && !other.hasStatusEffect(StatusEffects.DARKNESS)
                    && !second.hasStatusEffect(StatusEffects.BLINDNESS)
                    && !second.hasStatusEffect(StatusEffects.DARKNESS), "BLINDNESS takes both effects away");
            check(DecreeHands.blocksInstinct(other), "but not the instinct block");
            DecreeDomainService.tick(stage.world);
            check(!other.hasStatusEffect(StatusEffects.BLINDNESS) && !other.hasStatusEffect(StatusEffects.DARKNESS),
                    "and LIGHT does not put them back");
            // Blindness from anywhere goes while it holds. / 领域生效期间，任何来源的失明都会被清除。
            other.addStatusEffect(new StatusEffectInstance(StatusEffects.BLINDNESS, 400, 0));
            DecreeDomainService.tick(stage.world);
            check(!other.hasStatusEffect(StatusEffects.BLINDNESS), "any Blindness is cleared");

            // BLINDNESS ends, LIGHT goes on: dark again. / “禁止盲视”结束而“禁止光明”继续：重新变暗。
            DecreeDomainService.end(second.getUuid());
            DecreeDomainService.tick(stage.world);
            check(other.hasStatusEffect(StatusEffects.BLINDNESS) && other.hasStatusEffect(StatusEffects.DARKNESS)
                    && !Decrees.isRestricted(other, Decree.BLINDNESS), "LIGHT alone darkens again");
            DecreeDomainService.end(mage.getUuid());
            DecreeDomainService.tick(stage.world);
            check(!other.hasStatusEffect(StatusEffects.BLINDNESS) && !other.hasStatusEffect(StatusEffects.DARKNESS)
                    && !other.hasStatusEffect(DecreeEffects.range()) && Decrees.domainsAround(other).isEmpty()
                    && !mage.hasStatusEffect(DecreeEffects.range()), "and its end takes everything off");
            check(!DecreeHands.blocksInstinct(other) && !DecreeHands.blocksInstinct(second), "instinct comes back");
        } finally {
            stage.restore();
        }
        context.complete();
    }

    /** 禁止释放技能 turns every role skill of a bound player off, the mage's own next decree included. */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theSkillDecreeBlocksRoleSkills(TestContext context) {
        Stage stage = new Stage(context);
        try {
            List<String> heard = new ArrayList<>();
            ServerPlayerEntity mage = stage.join("ds_mage", SparkDlcRoles.decreeMage(), 0.0, 0.0, heard);
            ServerPlayerEntity other = stage.join("ds_other", SparkDlcRoles.tomatoHead(), 2.0, 0.0, null);
            ServerPlayerEntity far = stage.join("ds_far", SparkDlcRoles.tomatoHead(), 0.0, 0.0, null);
            far.setPosition(stage.centre.add(0.0, 0.0, 16.0));
            check(!SparkTraitsApi.isRoleSkillBlocked(mage) && !SparkTraitsApi.isRoleSkillBlocked(other),
                    "nothing blocked before");
            PlayerShopComponent.KEY.get(mage).setBalance(1000);
            DecreeMageCastService.tryCast(mage, "skill");
            check(Decrees.isRestricted(mage, Decree.SKILL) && Decrees.isRestricted(other, Decree.SKILL),
                    "both stand in the SKILL domain");
            check(SparkTraitsApi.isRoleSkillBlocked(mage) && SparkTraitsApi.isRoleSkillBlocked(other)
                    && SparkTraitsApi.isRoleSkillBlockedByRule(other) && !SparkTraitsApi.isRoleSkillBlocked(far),
                    "role skills are off inside, not outside");

            DecreeMageComponent.KEY.get(mage).setReadyTick(0L);
            DecreeMageCastService.tryCast(mage, "sprint");
            check(PlayerShopComponent.KEY.get(mage).getBalance() == 1000 - Decree.SKILL.cost()
                    && !DecreeMageComponent.KEY.get(mage).isUsed(Decree.SPRINT) && heard.isEmpty()
                    && DecreeDomainService.domainOf(mage.getUuid()).decree() == Decree.SKILL,
                    "the mage's own next decree is refused without a word: " + heard);

            DecreeDomainService.end(mage.getUuid());
            DecreeDomainService.tick(stage.world);
            check(!SparkTraitsApi.isRoleSkillBlocked(mage) && !SparkTraitsApi.isRoleSkillBlocked(other),
                    "and on again when the domain ends");
        } finally {
            stage.restore();
        }
        context.complete();
    }

    /**
     * A domain ends at its end tick, when its caster dies, changes role or is dealt a role, at a Wathe reset, when the
     * round is no longer ACTIVE and at the round's end; a new decree by the same mage replaces it.
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aDomainEnds(TestContext context) {
        Stage stage = new Stage(context);
        try {
            ServerPlayerEntity mage = stage.join("de_mage", SparkDlcRoles.decreeMage(), 0.0, 0.0, null);
            ServerPlayerEntity other = stage.join("de_other", WatheRoles.CIVILIAN, 2.0, 0.0, null);
            long now = stage.world.getTime();

            DecreeDomainService.open(mage, Decree.SPRINT, now + 1);
            DecreeDomainService.tick(stage.world);
            check(Decrees.isRestricted(other, Decree.SPRINT) && DecreeDomainService.activeDomains().size() == 1,
                    "one tick left: still bound");
            DecreeDomainService.open(mage, Decree.SPRINT, now);
            check(!Decrees.isRestricted(other, Decree.SPRINT) && !Decrees.isRestricted(mage, Decree.SPRINT),
                    "at its end tick a domain restricts nobody");
            DecreeDomainService.tick(stage.world);
            check(DecreeDomainService.activeDomains().isEmpty() && Decrees.domainsAround(other).isEmpty()
                    && Decrees.domainsAround(mage).isEmpty() && !other.hasStatusEffect(DecreeEffects.range()),
                    "and the tick drops it");

            // A new decree replaces the old domain. / 新律令取代旧领域。
            DecreeDomainService.cast(mage, Decree.SPRINT);
            DecreeDomainService.cast(mage, Decree.HOTBAR);
            DecreeDomain hotbar = new DecreeDomain(mage.getUuid(), Decree.HOTBAR, now + 300L);
            check(DecreeDomainService.activeDomains().equals(List.of(hotbar))
                    && Decrees.domainsAround(other).equals(List.of(hotbar)) && !Decrees.isRestricted(other, Decree.SPRINT)
                    && Decrees.isRestricted(other, Decree.HOTBAR) && hotbar.equals(DecreeDomainService.domainOf(
                    mage.getUuid())), "a recast replaces the domain: " + DecreeDomainService.activeDomains());

            // No longer a Decree Mage. / 不再是律令法师。
            stage.game.addRole(mage, WatheRoles.CIVILIAN);
            DecreeDomainService.tick(stage.world);
            check(DecreeDomainService.activeDomains().isEmpty() && !Decrees.isRestricted(other, Decree.HOTBAR)
                    && !Decrees.isRestricted(mage, Decree.HOTBAR), "a role change ends it");
            stage.game.addRole(mage, SparkDlcRoles.decreeMage());

            DecreeDomainService.cast(mage, Decree.HOTBAR);
            RoleAssigned.EVENT.invoker().assignRole(mage, SparkDlcRoles.decreeMage());
            check(DecreeDomainService.activeDomains().isEmpty(), "a role assignment ends it");
            DecreeDomainService.tick(stage.world);
            check(!Decrees.isRestricted(other, Decree.HOTBAR), "and the tick frees who was bound");

            DecreeDomainService.cast(mage, Decree.HOTBAR);
            stage.game.setGameStatus(GameWorldComponent.GameStatus.STOPPING);
            DecreeDomainService.tick(stage.world);
            stage.game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
            check(DecreeDomainService.activeDomains().isEmpty() && !Decrees.isRestricted(other, Decree.HOTBAR),
                    "a round that is no longer ACTIVE ends it");

            DecreeDomainService.cast(mage, Decree.MOVEMENT);
            GameEvents.ON_FINISH_FINALIZE.invoker().onFinishFinalize(stage.world, stage.game);
            check(DecreeDomainService.activeDomains().isEmpty() && !Decrees.isRestricted(other, Decree.MOVEMENT)
                    && !other.hasStatusEffect(StatusEffects.SLOWNESS) && !other.hasStatusEffect(DecreeEffects.range())
                    && !mage.hasStatusEffect(StatusEffects.SLOWNESS), "the round's end frees everyone at once");

            DecreeDomainService.cast(mage, Decree.MOVEMENT);
            ResetPlayer.EVENT.invoker().onReset(other);
            check(!Decrees.isRestricted(other, Decree.MOVEMENT) && !other.hasStatusEffect(StatusEffects.SLOWNESS)
                    && DecreeDomainService.activeDomains().size() == 1, "a reset frees that player at once");
            ResetPlayer.EVENT.invoker().onReset(mage);
            check(DecreeDomainService.activeDomains().isEmpty() && !Decrees.isRestricted(mage, Decree.MOVEMENT)
                    && !mage.hasStatusEffect(StatusEffects.SLOWNESS), "the caster's reset ends the domain");

            // The caster dies. / 施法者死亡。
            DecreeDomainService.cast(mage, Decree.MURDER);
            check(Decrees.isRestricted(other, Decree.MURDER), "bound before the death");
            GameFunctions.killPlayer(mage, true, null, GameConstants.DeathReasons.GENERIC);
            check(!GameFunctions.isPlayerPlayingAndAlive(mage), "the mage died");
            DecreeDomainService.tick(stage.world);
            check(DecreeDomainService.activeDomains().isEmpty() && !Decrees.isRestricted(other, Decree.MURDER)
                    && Decrees.domainsAround(mage).isEmpty() && !other.hasStatusEffect(DecreeEffects.range()),
                    "the caster's death ends the domain");
        } finally {
            stage.restore();
        }
        context.complete();
    }

    // ---- Helpers / 辅助 ----

    private static Verdict verdict(boolean role, boolean round, boolean alive, boolean swallowed, boolean stunned,
                                   boolean blocked, boolean ready, boolean feared, boolean known, boolean unused,
                                   boolean coins) {
        return DecreeMageRules.verdict(role, round, alive, swallowed, stunned, blocked, ready, feared, known, unused,
                coins);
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
            check(DecreeDomainService.activeDomains().isEmpty(), "no domain is left over from another test");
            game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
        }

        Box area() {
            return new Box(centre, centre).expand(24.0);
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
            // Ends every domain of this world and frees its players while they are still there.
            // 在玩家仍在场时结束本世界的所有领域并解除约束。
            GameEvents.ON_FINISH_FINALIZE.invoker().onFinishFinalize(world, game);
            for (ServerPlayerEntity player : cast) {
                UUID uuid = player.getUuid();
                DecreeDomainService.end(uuid);
                world.getEntitiesByClass(PlayerBodyEntity.class, area(),
                        corpse -> !corpse.isRemoved() && uuid.equals(corpse.getPlayerUuid())).forEach(Entity::discard);
                online.remove(uuid, player);
                playerList.remove(player);
                game.getRoles().remove(uuid);
                game.getGameProfiles().remove(uuid);
                ((GameWorldComponentAccessor) game).sparkdlc$getDeadPlayers().remove(uuid);
                player.remove(Entity.RemovalReason.DISCARDED);
            }
            DecreeDomainService.tick(world);
            if (game.getGameStatus() != statusBefore) {
                game.setGameStatus(statusBefore);
            }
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

    private static ServerPlayerEntity newPlayer(ServerWorld world, String name, @Nullable List<String> heard) {
        UUID uuid = UUID.nameUUIDFromBytes(("sparkdlc-gametest-decree-mage-" + name).getBytes(StandardCharsets.UTF_8));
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
