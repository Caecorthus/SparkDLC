package dev.caecorthus.sparkdlc.gametest;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.SparkDlcEntities;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.caecorthus.sparkdlc.cooldown.api.CooldownKind;
import dev.caecorthus.sparkdlc.cooldown.api.CooldownSlot;
import dev.caecorthus.sparkdlc.cooldown.api.ForcedCooldowns;
import dev.caecorthus.sparkdlc.entity.TomatoProjectileEntity;
import dev.caecorthus.sparkdlc.health.HealthModeComponent;
import dev.caecorthus.sparkdlc.health.hitbox.BodyHitboxes;
import dev.caecorthus.sparkdlc.item.tomato.TomatoEffects;
import dev.caecorthus.sparkdlc.item.tomato.TomatoRules;
import dev.caecorthus.sparkdlc.item.tomato.TomatoThrows;
import dev.caecorthus.sparkdlc.item.tomato.TomatoVictimComponent;
import dev.caecorthus.sparkdlc.mixin.wathe.GameWorldComponentAccessor;
import dev.caecorthus.sparkdlc.role.civilian.controlexpert.ControlExpertStun;
import dev.caecorthus.sparkdlc.role.civilian.tomatohead.TomatoForm;
import dev.caecorthus.sparkdlc.role.civilian.tomatohead.TomatoHeadComponent;
import dev.caecorthus.sparkdlc.role.civilian.tomatohead.TomatoHeadPunchService;
import dev.caecorthus.sparkdlc.role.civilian.tomatohead.TomatoHeadRules;
import dev.caecorthus.sparkdlc.role.civilian.tomatohead.TomatoHeadRules.Verdict;
import dev.caecorthus.sparkdlc.role.civilian.tomatohead.TomatoHeadTransformService;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.api.event.GameEvents;
import dev.doctor4t.wathe.api.event.RoleAssigned;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import dev.doctor4t.wathe.entity.PlayerBodyEntity;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.index.WatheItems;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.block.Blocks;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityPose;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.network.ClientConnection;
import net.minecraft.network.NetworkSide;
import net.minecraft.network.PacketCallbacks;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.common.SyncedClientOptions;
import net.minecraft.network.packet.c2s.play.PlayerActionC2SPacket;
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
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The Tomato Head (特码头, owner 2026-12-09) and the Tomato (西红柿, an item of no role): the transform's gates, price
 * and cooldown, the tomato form (small box, input hold, shrunken part hitboxes, its ends), the step-on trip, the
 * knockback any player's left click gives, the tomato dropped at death, and the Tomato thrown by players of other
 * roles: the hit that hands it over with the sauce, the landing as a ground item, the walk-over with its graces, and
 * nothing of it outside an ACTIVE round. Nothing here hurts anyone, in either damage mode.
 *
 * <p>The harness is that of {@code BarbarianSmokeGameTest}: real server players that never join, one server task per
 * test and a {@code finally} that puts every global back. World time stands still inside a test, so entities are
 * ticked by hand and the time gates are also checked as pure rules.</p>
 *
 * 特码头（所有者 2026-12-09）与西红柿（不属于任何职业的物品）：变身的门槛、价格与冷却，西红柿形态（小碰撞箱、输入定身、缩小的部位
 * 判定箱、各种结束方式），踩踏绊倒，任何玩家左键造成的击退，死亡时掉落的西红柿，以及由其他职业的玩家投出的西红柿：砸中后交给对方并
 * 糊上番茄酱、落地成为掉落物、走过触发及其宽限，以及 ACTIVE 回合之外这一切都不发生。两种伤害模式下这里都不会伤害任何人。
 *
 * <p>测试支架沿用 {@code BarbarianSmokeGameTest}：从未加入的真实服务端玩家，每个测试一个服务器任务，并在 {@code finally} 中恢复
 * 所有全局状态。测试内世界时间静止，因此实体由手动 tick 推进，时间门槛同时以纯规则验证。</p>
 */
public final class TomatoHeadGameTest implements FabricGameTest {
    // ---- Pure rules / 纯规则 ----

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void thePureRules(TestContext context) {
        check(verdict(true, true, true, false, false, false, false, true, false, true) == Verdict.USE, "in order");
        check(verdict(false, true, true, false, false, false, false, true, false, true) == Verdict.REFUSE, "role");
        check(verdict(true, false, true, false, false, false, false, true, false, true) == Verdict.REFUSE, "round");
        check(verdict(true, true, false, false, false, false, false, true, false, true) == Verdict.REFUSE, "alive");
        check(verdict(true, true, true, true, false, false, false, true, false, true) == Verdict.REFUSE, "swallowed");
        check(verdict(true, true, true, false, true, false, false, true, false, true) == Verdict.REFUSE, "stunned");
        check(verdict(true, true, true, false, false, true, false, true, false, true) == Verdict.REFUSE, "trait");
        check(verdict(true, true, true, false, false, false, true, true, false, true) == Verdict.REFUSE,
                "already a tomato");
        check(verdict(true, true, true, false, false, false, false, false, true, false) == Verdict.COOLING_DOWN,
                "the cooldown comes before Fear and the coins");
        check(verdict(true, true, true, false, false, false, false, true, true, false) == Verdict.FEARED,
                "Fear comes before the coins");
        check(verdict(true, true, true, false, false, false, false, true, false, false) == Verdict.NO_COINS, "coins");

        check(TomatoHeadRules.TRANSFORM_COST == 100 && TomatoHeadRules.TRANSFORM_COOLDOWN_TICKS == 1800
                && TomatoHeadRules.FORM_TICKS == 600 && TomatoHeadRules.STEP_TRIP_TICKS == 60, "100 coins, 90/30/3 s");
        check(TomatoRules.COOLDOWN_TICKS == 400 && TomatoRules.GROUND_TRIP_TICKS == 40
                && TomatoRules.SAUCE_TICKS == 60, "20 s, 2 s, 3 s");

        check(TomatoHeadRules.punchKnocksBack(true, true, true, true, false, false, false, true), "a bare click");
        check(!TomatoHeadRules.punchKnocksBack(false, true, true, true, false, false, false, true), "not the role");
        check(!TomatoHeadRules.punchKnocksBack(true, false, true, true, false, false, false, true), "no round");
        check(!TomatoHeadRules.punchKnocksBack(true, true, false, true, false, false, false, true), "attacker out");
        check(!TomatoHeadRules.punchKnocksBack(true, true, true, false, false, false, false, true), "victim out");
        check(!TomatoHeadRules.punchKnocksBack(true, true, true, true, true, false, false, true), "oneself");
        check(!TomatoHeadRules.punchKnocksBack(true, true, true, true, false, true, false, true),
                "a click Wathe lets through is the weapon's");
        check(!TomatoHeadRules.punchKnocksBack(true, true, true, true, false, false, true, true),
                "a melee weapon's click is the weapon's");
        check(!TomatoHeadRules.punchKnocksBack(true, true, true, true, false, false, false, false), "the 8-tick gate");

        check(TomatoHeadRules.stepTrips(false, true, false, true, true), "a walker on the tomato");
        check(!TomatoHeadRules.stepTrips(true, true, false, true, true), "not the tomato itself");
        check(!TomatoHeadRules.stepTrips(false, false, false, true, true), "not a non-participant");
        check(!TomatoHeadRules.stepTrips(false, true, true, true, true), "not another tomato");
        check(!TomatoHeadRules.stepTrips(false, true, false, false, true), "not from afar");
        check(!TomatoHeadRules.stepTrips(false, true, false, true, false), "not twice within 3 s");

        check(!TomatoRules.walkOverTrips(7, false, false, true) && TomatoRules.walkOverTrips(8, false, false, true),
                "8 ticks of landing grace");
        check(!TomatoRules.walkOverTrips(19, true, false, true) && TomatoRules.walkOverTrips(20, true, false, true),
                "20 for the thrower");
        check(!TomatoRules.walkOverTrips(40, false, true, true), "a held walker is spared");
        check(!TomatoRules.walkOverTrips(40, false, false, false), "no free slot, no trip");

        check(TomatoHeadRules.hiddenFromInstinct(true, true, true), "a tomato is hidden from a living killer");
        check(!TomatoHeadRules.hiddenFromInstinct(false, true, true)
                && !TomatoHeadRules.hiddenFromInstinct(true, false, true)
                && !TomatoHeadRules.hiddenFromInstinct(true, true, false), "and from nobody else");
        context.complete();
    }

    // ---- The transform / 变身 ----

    /** No coins: told the price, nothing happens. 100 coins: spent, 90 s cooldown, 30 s form; a second press does nothing. */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theTransformCostsCoinsAndStartsTheForm(TestContext context) {
        Stage stage = new Stage(context, false);
        try {
            List<String> heard = new ArrayList<>();
            ServerPlayerEntity tomato = stage.join("th_cast", SparkDlcRoles.tomatoHead(), 0.0, 0.0, heard);
            PlayerShopComponent shop = PlayerShopComponent.KEY.get(tomato);
            TomatoHeadComponent state = TomatoHeadComponent.KEY.get(tomato);
            shop.setBalance(TomatoHeadRules.TRANSFORM_COST - 1);
            TomatoHeadTransformService.tryUse(tomato);
            check(heard.contains(TomatoHeadTransformService.NO_COINS_KEY), "told the price: " + heard);
            check(shop.getBalance() == 99 && state.readyTick() == 0L && !TomatoForm.isInForm(tomato),
                    "nothing spent, no cooldown, no form");

            shop.setBalance(TomatoHeadRules.TRANSFORM_COST + 50);
            long now = stage.world.getTime();
            TomatoHeadTransformService.tryUse(tomato);
            check(shop.getBalance() == 50, "100 coins spent: " + shop.getBalance());
            check(state.readyTick() == now + 1800L, "90 s of cooldown from the cast: " + (state.readyTick() - now));
            check(state.formEndTick() == now + 600L && TomatoForm.isInForm(tomato)
                    && TomatoForm.ticksLeft(tomato) == 600, "30 s of form: " + (state.formEndTick() - now));
            check(heard.contains(TomatoHeadTransformService.USED_KEY), "the action-bar line: " + heard);

            heard.clear();
            shop.setBalance(500);
            TomatoHeadTransformService.tryUse(tomato);
            check(shop.getBalance() == 500 && state.formEndTick() == now + 600L && state.readyTick() == now + 1800L
                    && heard.isEmpty(), "a tomato's press does nothing: " + heard);

            // Out of the form but still cooling down: told the cooldown. / 离开形态但仍在冷却：得到冷却提示。
            TomatoHeadTransformService.end(tomato, false);
            TomatoHeadTransformService.tryUse(tomato);
            check(heard.contains(TomatoHeadTransformService.COOLDOWN_KEY) && shop.getBalance() == 500
                    && !TomatoForm.isInForm(tomato), "told the cooldown: " + heard);

            RoleAssigned.EVENT.invoker().assignRole(tomato, SparkDlcRoles.tomatoHead());
            check(state.readyTick() == 0L, "a role assignment clears the cooldown");
        } finally {
            stage.restore();
        }
        context.complete();
    }

    /** Another role, a dead Tomato Head and one outside an ACTIVE round are refused for free. */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void refusedRequestsDoNothing(TestContext context) {
        Stage stage = new Stage(context, false);
        try {
            List<ServerPlayerEntity> refused = new ArrayList<>();
            for (Role other : List.of(WatheRoles.CIVILIAN, WatheRoles.KILLER, SparkDlcRoles.barbarian())) {
                refused.add(stage.join("tr_" + other.identifier().getPath(), other, 0.0, 2.0, null));
            }
            ServerPlayerEntity dead = stage.join("tr_dead", SparkDlcRoles.tomatoHead(), 2.0, 0.0, null);
            ServerPlayerEntity idle = stage.join("tr_idle", SparkDlcRoles.tomatoHead(), 0.0, -2.0, null);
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
                TomatoHeadTransformService.tryUse(player);
                stage.game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
                check(PlayerShopComponent.KEY.get(player).getBalance() == 500
                                && TomatoHeadComponent.KEY.get(player).readyTick() == 0L
                                && !TomatoForm.isInForm(player),
                        player.getGameProfile().getName() + " is refused for free");
            }
        } finally {
            stage.restore();
        }
        context.complete();
    }

    /** The forced-cooldown store is the Tomato Head's alone, 90 s nominal, and raises the ready tick. */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theForcedCooldownStoreIsTheTomatoHeadsAlone(TestContext context) {
        Stage stage = new Stage(context, false);
        try {
            ServerPlayerEntity tomato = stage.join("tf_tomato", SparkDlcRoles.tomatoHead(), -2.0, 0.0, null);
            ServerPlayerEntity civilian = stage.join("tf_civilian", WatheRoles.CIVILIAN, 2.0, 0.0, null);
            CooldownSlot slot = ForcedCooldowns.slots(tomato, CooldownKind.ROLE_SKILL).stream()
                    .filter(candidate -> TomatoHeadRules.TRANSFORM_SKILL_ID.equals(candidate.id())).findFirst()
                    .orElseThrow(() -> new GameTestException("the Tomato Head has the transform slot"));
            check(slot.nominalTicks().orElse(-1) == TomatoHeadRules.TRANSFORM_COOLDOWN_TICKS, "a 90 s nominal");
            check(ForcedCooldowns.slots(civilian, CooldownKind.ROLE_SKILL).stream()
                    .noneMatch(candidate -> TomatoHeadRules.TRANSFORM_SKILL_ID.equals(candidate.id())),
                    "a Civilian has no such slot");
            check(ForcedCooldowns.raise(tomato, slot, 600), "a forced cooldown writes");
            check(TomatoHeadComponent.KEY.get(tomato).readyTick() == stage.world.getTime() + 600L,
                    "and raises the ready tick");
        } finally {
            stage.restore();
        }
        context.complete();
    }

    // ---- The form / 形态 ----

    /**
     * In the form: the 0.25 box with eyes at 0.18, the input hold (no item use, no throw), part hitboxes shrunk to the
     * tomato. Out of it everything is back. In both damage modes.
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theFormShrinksAndHoldsThePlayer(TestContext context) {
        for (boolean healthMode : new boolean[]{false, true}) {
            Stage stage = new Stage(context, healthMode);
            try {
                String tag = healthMode ? "_h" : "";
                ServerPlayerEntity tomato = stage.join("to_form" + tag, SparkDlcRoles.tomatoHead(), 0.0, 0.0, null);
                ServerPlayerEntity civilian = stage.join("to_other" + tag, WatheRoles.CIVILIAN, 3.0, 0.0, null);
                check(Math.abs(tomato.getDimensions(EntityPose.STANDING).height() - 1.8F) < 1.0E-4, "a player first");
                check(!ControlExpertStun.isStunned(tomato), "not held first");
                double fullScale = BodyHitboxes.poseOf(tomato, 0.0F).scale();

                long now = stage.world.getTime();
                tomato.setVelocity(0.3, 0.4, 0.2);
                TomatoHeadTransformService.start(tomato, now + TomatoHeadRules.FORM_TICKS);
                check(TomatoForm.isInForm(tomato) && !TomatoForm.isInForm(civilian), "only the caster is a tomato");
                for (EntityPose pose : List.of(EntityPose.STANDING, EntityPose.CROUCHING, EntityPose.SWIMMING)) {
                    check(tomato.getDimensions(pose).width() == 0.25F && tomato.getDimensions(pose).height() == 0.25F
                            && tomato.getDimensions(pose).eyeHeight() == 0.18F, "the tomato's box in " + pose);
                }
                Box box = tomato.getBoundingBox();
                check(Math.abs(box.getLengthX() - 0.25) < 1.0E-4 && Math.abs(box.getLengthY() - 0.25) < 1.0E-4,
                        "the live box is refreshed: " + box);
                check(Math.abs(tomato.getStandingEyeHeight() - 0.18F) < 1.0E-4, "eyes at 0.18");
                check(tomato.getVelocity().x == 0.0 && tomato.getVelocity().z == 0.0 && tomato.getVelocity().y == 0.0,
                        "stopped where it stands: " + tomato.getVelocity());
                check(ControlExpertStun.isStunned(tomato) && !ControlExpertStun.isStunned(civilian),
                        "the input hold is the tomato's alone");
                check(UseItemCallback.EVENT.invoker().interact(tomato, stage.world, Hand.MAIN_HAND).getResult()
                        != ActionResult.PASS, "a tomato uses no item");
                check(Math.abs(BodyHitboxes.poseOf(tomato, 0.0F).scale() - fullScale * 0.25 / 1.8) < 1.0E-6,
                        "the part hitboxes shrink to the tomato: " + BodyHitboxes.poseOf(tomato, 0.0F).scale());
                check(BodyHitboxes.poseOf(civilian, 0.0F).scale() == fullScale, "nobody else's do");

                // A tomato throws no Tomato and picks nothing up. / 西红柿不能投出西红柿，也捡不起东西。
                hold(tomato, new ItemStack(SparkDlcItems.tomato()));
                drop(tomato);
                check(tomato.getMainHandStack().isOf(SparkDlcItems.tomato()) && projectiles(stage).isEmpty()
                        && groundTomatoes(stage).isEmpty(), "the tomato keeps its Tomato");
                tomato.getInventory().clear();
                ItemEntity bread = new ItemEntity(stage.world, tomato.getX(), tomato.getY(), tomato.getZ(),
                        new ItemStack(Items.BREAD));
                bread.setPickupDelay(0);
                check(stage.world.spawnEntity(bread), "bread on the ground");
                bread.onPlayerCollision(tomato);
                check(!bread.isRemoved() && tomato.getInventory().isEmpty(), "a tomato picks nothing up");
                bread.discard();

                TomatoHeadTransformService.end(tomato, false);
                check(!TomatoForm.isInForm(tomato) && !ControlExpertStun.isStunned(tomato)
                        && Math.abs(tomato.getBoundingBox().getLengthY() - 1.8) < 1.0E-4
                        && BodyHitboxes.poseOf(tomato, 0.0F).scale() == fullScale, "a player again");
            } finally {
                stage.restore();
            }
        }
        context.complete();
    }

    /** The form ends at its end tick with the line, and silently on a role change, a death and the round's end. */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theFormEnds(TestContext context) {
        Stage stage = new Stage(context, false);
        try {
            List<String> heard = new ArrayList<>();
            ServerPlayerEntity tomato = stage.join("te_tomato", SparkDlcRoles.tomatoHead(), 0.0, 0.0, heard);
            TomatoHeadComponent state = TomatoHeadComponent.KEY.get(tomato);
            long now = stage.world.getTime();

            TomatoHeadTransformService.start(tomato, now + 1);
            TomatoHeadTransformService.tick(stage.world.getServer());
            check(TomatoForm.isInForm(tomato) && heard.isEmpty(), "one tick left: still a tomato");
            TomatoHeadTransformService.start(tomato, now);
            TomatoHeadTransformService.tick(stage.world.getServer());
            check(state.formEndTick() == 0L && heard.contains(TomatoHeadTransformService.FORM_END_KEY),
                    "at its end tick the form ends with the line: " + heard);
            check(Math.abs(tomato.getBoundingBox().getLengthY() - 1.8) < 1.0E-4, "full size again");

            heard.clear();
            TomatoHeadTransformService.start(tomato, now + 600);
            RoleAssigned.EVENT.invoker().assignRole(tomato, SparkDlcRoles.tomatoHead());
            check(state.formEndTick() == 0L && heard.isEmpty(), "a role assignment ends it silently");

            TomatoHeadTransformService.start(tomato, now + 600);
            stage.game.addRole(tomato, WatheRoles.CIVILIAN);
            TomatoHeadTransformService.tick(stage.world.getServer());
            check(state.formEndTick() == 0L && heard.isEmpty(), "so does no longer being a Tomato Head");
            stage.game.addRole(tomato, SparkDlcRoles.tomatoHead());

            TomatoHeadTransformService.start(tomato, now + 600);
            GameEvents.ON_FINISH_FINALIZE.invoker().onFinishFinalize(stage.world, stage.game);
            check(state.formEndTick() == 0L && heard.isEmpty(), "and the round's end");

            TomatoHeadTransformService.start(tomato, now + 600);
            GameFunctions.killPlayer(tomato, true, null, GameConstants.DeathReasons.GENERIC);
            check(!GameFunctions.isPlayerPlayingAndAlive(tomato), "the tomato died");
            check(state.formEndTick() == 0L, "a death ends the form");
        } finally {
            stage.restore();
        }
        context.complete();
    }

    /** Whoever stands on a tomato trips for 3 s, once; the tomato itself, a far player and another tomato do not. */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void steppingOnATomatoTrips(TestContext context) {
        for (boolean healthMode : new boolean[]{false, true}) {
            Stage stage = new Stage(context, healthMode);
            try {
                String tag = healthMode ? "_h" : "";
                List<String> heard = new ArrayList<>();
                ServerPlayerEntity tomato = stage.join("ts_tomato" + tag, SparkDlcRoles.tomatoHead(), 0.0, 0.0, null);
                ServerPlayerEntity walker = stage.join("ts_walker" + tag, WatheRoles.KILLER, 0.3, 0.0, heard);
                ServerPlayerEntity far = stage.join("ts_far" + tag, WatheRoles.CIVILIAN, 3.0, 0.0, null);
                ServerPlayerEntity other = stage.join("ts_other" + tag, SparkDlcRoles.tomatoHead(), -0.3, 0.0, null);
                ServerPlayerEntity dead = stage.join("ts_dead" + tag, WatheRoles.CIVILIAN, 0.0, 0.3, null);
                stage.game.markPlayerDead(dead.getUuid());
                long now = stage.world.getTime();
                float health = walker.getHealth();
                TomatoHeadTransformService.start(tomato, now + 600);
                TomatoHeadTransformService.start(other, now + 600);
                TomatoHeadTransformService.tick(stage.world.getServer());

                TomatoVictimComponent fallen = TomatoVictimComponent.KEY.get(walker);
                check(fallen.tripEndTick() == now + 60L && TomatoEffects.isTripped(walker),
                        "the walker lies for 3 s: " + (fallen.tripEndTick() - now));
                StatusEffectInstance slowness = walker.getStatusEffect(StatusEffects.SLOWNESS);
                check(slowness != null && slowness.getAmplifier() == 3 && slowness.getDuration() == 60,
                        "Slowness IV for 3 s: " + slowness);
                check(walker.getPose() == EntityPose.SWIMMING, "in the crawl pose: " + walker.getPose());
                check(Collections.frequency(heard, TomatoEffects.TRIPPED_KEY) == 1, "told once: " + heard);
                check(walker.getHealth() == health && GameFunctions.isPlayerPlayingAndAlive(walker), "and unhurt");
                for (ServerPlayerEntity spared : List.of(tomato, far, other, dead)) {
                    check(!TomatoEffects.isTripped(spared), spared.getGameProfile().getName() + " does not trip");
                }

                TomatoHeadTransformService.tick(stage.world.getServer());
                check(Collections.frequency(heard, TomatoEffects.TRIPPED_KEY) == 1
                        && fallen.tripEndTick() == now + 60L, "not again within the 3 s: " + heard);

                // A Wathe reset stands the walker up. / Wathe 重置让行人站起来。
                dev.doctor4t.wathe.api.event.ResetPlayer.EVENT.invoker().onReset(walker);
                check(!TomatoEffects.isTripped(walker), "a reset ends the trip");
            } finally {
                stage.restore();
            }
        }
        context.complete();
    }

    // ---- The knockback / 击退 ----

    /**
     * Any role's bare left click knocks a Tomato Head back, away from the attacker, once per 8 ticks and without
     * damage; a tomato-form Tomato Head too. A weapon's click, a click on another role and a click outside an ACTIVE
     * round are not the knockback's.
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void anyoneKnocksATomatoHeadBack(TestContext context) {
        for (boolean healthMode : new boolean[]{false, true}) {
            Stage stage = new Stage(context, healthMode);
            try {
                String tag = healthMode ? "_h" : "";
                ServerPlayerEntity tomato = stage.join("tp_tomato" + tag, SparkDlcRoles.tomatoHead(), 1.0, 0.0, null);
                ServerPlayerEntity civilian = stage.join("tp_civ" + tag, WatheRoles.CIVILIAN, 0.0, 0.0, null);
                ServerPlayerEntity killer = stage.join("tp_kil" + tag, WatheRoles.KILLER, 0.0, 1.0, null);
                ServerPlayerEntity armed = stage.join("tp_armed" + tag, WatheRoles.KILLER, 0.0, -1.0, null);
                float health = tomato.getHealth();

                tomato.setVelocity(Vec3d.ZERO);
                check(AttackEntityCallback.EVENT.invoker().interact(civilian, stage.world, Hand.MAIN_HAND, tomato,
                        null) == ActionResult.SUCCESS, "a Civilian's bare click is taken by the knockback");
                Vec3d pushed = tomato.getVelocity();
                check(pushed.x > 0.3 && Math.abs(pushed.z) < 1.0E-6, "pushed east, away from the attacker: " + pushed);
                check(tomato.getHealth() == health && GameFunctions.isPlayerPlayingAndAlive(tomato), "unhurt");

                tomato.setVelocity(Vec3d.ZERO);
                check(!TomatoHeadPunchService.punch(civilian, stage.world, tomato)
                        && tomato.getVelocity().equals(Vec3d.ZERO), "the same attacker waits 8 ticks");
                check(TomatoHeadPunchService.punch(killer, stage.world, tomato) && tomato.getVelocity().x > 0.1
                        && tomato.getVelocity().z < -0.1, "a Killer's click knocks back too: " + tomato.getVelocity());

                // A weapon's left click stays the weapon's. / 武器的左键仍归武器。
                hold(armed, new ItemStack(WatheItems.KNIFE));
                tomato.setVelocity(Vec3d.ZERO);
                check(!TomatoHeadPunchService.punch(armed, stage.world, tomato)
                        && tomato.getVelocity().equals(Vec3d.ZERO), "Wathe's knife is no knockback");
                hold(armed, new ItemStack(SparkDlcItems.barbarianKnife()));
                check(!TomatoHeadPunchService.punch(armed, stage.world, tomato)
                        && tomato.getVelocity().equals(Vec3d.ZERO), "nor is another blade");
                // A plain item in hand is a bare click. / 手持普通物品等同空手。
                hold(armed, new ItemStack(Items.BREAD));
                check(TomatoHeadPunchService.punch(armed, stage.world, tomato), "bread in hand still knocks back");

                // Only a Tomato Head is knocked back. / 只有特码头会被击退。
                civilian.setVelocity(Vec3d.ZERO);
                check(!TomatoHeadPunchService.punch(killer, stage.world, civilian)
                        && civilian.getVelocity().equals(Vec3d.ZERO), "a Civilian is not knocked back");

                // In tomato form too, and a tomato knocks nobody back. / 西红柿形态同样会被击退，而西红柿不能击退别人。
                ServerPlayerEntity second = stage.join("tp_second" + tag, WatheRoles.CIVILIAN, 2.0, 0.0, null);
                ServerPlayerEntity victim = stage.join("tp_victim" + tag, SparkDlcRoles.tomatoHead(), 1.0, 2.0, null);
                TomatoHeadTransformService.start(tomato, stage.world.getTime() + 600);
                tomato.setVelocity(Vec3d.ZERO);
                check(TomatoHeadPunchService.punch(second, stage.world, tomato) && tomato.getVelocity().x < -0.3,
                        "a tomato is knocked back, west this time: " + tomato.getVelocity());
                victim.setVelocity(Vec3d.ZERO);
                AttackEntityCallback.EVENT.invoker().interact(tomato, stage.world, Hand.MAIN_HAND, victim, null);
                check(victim.getVelocity().equals(Vec3d.ZERO), "a tomato's own click does nothing");
                TomatoHeadTransformService.end(tomato, false);

                // Not outside an ACTIVE round. / ACTIVE 回合之外不生效。
                stage.game.setGameStatus(GameWorldComponent.GameStatus.STARTING);
                tomato.setVelocity(Vec3d.ZERO);
                boolean outside = TomatoHeadPunchService.punch(second, stage.world, tomato);
                stage.game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
                check(!outside && tomato.getVelocity().equals(Vec3d.ZERO), "nothing outside an ACTIVE round");
            } finally {
                stage.restore();
            }
        }
        context.complete();
    }

    // ---- Death / 死亡 ----

    /** A dead Tomato Head leaves one Tomato on the ground, remembered as its own; another role leaves none. */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aDeadTomatoHeadDropsOneTomato(TestContext context) {
        for (boolean healthMode : new boolean[]{false, true}) {
            Stage stage = new Stage(context, healthMode);
            try {
                String tag = healthMode ? "_h" : "";
                ServerPlayerEntity tomato = stage.join("td_tomato" + tag, SparkDlcRoles.tomatoHead(), 0.0, 0.0, null);
                ServerPlayerEntity civilian = stage.join("td_civ" + tag, WatheRoles.CIVILIAN, 3.0, 0.0, null);
                ServerPlayerEntity killer = stage.join("td_kil" + tag, WatheRoles.KILLER, -3.0, 0.0, null);
                Vec3d feet = tomato.getPos();
                GameFunctions.killPlayer(civilian, true, killer, GameConstants.DeathReasons.KNIFE);
                check(!GameFunctions.isPlayerPlayingAndAlive(civilian) && groundTomatoes(stage).isEmpty(),
                        "a Civilian's death drops nothing");
                GameFunctions.killPlayer(tomato, true, killer, GameConstants.DeathReasons.KNIFE);
                check(!GameFunctions.isPlayerPlayingAndAlive(tomato), "the Tomato Head died");
                List<ItemEntity> dropped = groundTomatoes(stage);
                check(dropped.size() == 1 && dropped.getFirst().getStack().getCount() == 1,
                        "one Tomato on the ground: " + dropped.size());
                check(dropped.getFirst().getPos().squaredDistanceTo(feet.add(0.0, 0.2, 0.0)) < 1.0E-6,
                        "at the feet, 0.2 up: " + dropped.getFirst().getPos());
                check(dropped.getFirst().getOwner() == tomato, "remembered as the dead player's");
            } finally {
                stage.restore();
            }
        }
        context.complete();
    }

    // ---- The Tomato, an item of no role / 西红柿：不属于任何职业的物品 ----

    /**
     * Iron rule: players of other roles (a Civilian, a Killer) throw the Tomato with the drop key: it leaves the hand,
     * flies from the eyes and starts the 20 s cooldown; while cooling down the next one stays in the hand.
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void playersOfOtherRolesThrowTheTomato(TestContext context) {
        for (boolean healthMode : new boolean[]{false, true}) {
            Stage stage = new Stage(context, healthMode);
            try {
                for (Role role : List.of(WatheRoles.CIVILIAN, WatheRoles.KILLER)) {
                    String tag = role.identifier().getPath() + (healthMode ? "_h" : "");
                    ServerPlayerEntity thrower = stage.join("tt_" + tag, role, -2.0,
                            role == WatheRoles.CIVILIAN ? -2.0 : 2.0, null);
                    hold(thrower, new ItemStack(SparkDlcItems.tomato()));
                    aimEast(thrower);
                    check(TomatoRules.mayThrow(thrower, thrower.getMainHandStack()), tag + " may throw");
                    drop(thrower);
                    check(thrower.getMainHandStack().isEmpty(), tag + ": the Tomato left the hand");
                    List<TomatoProjectileEntity> flying = projectiles(stage).stream()
                            .filter(projectile -> projectile.getOwner() == thrower).toList();
                    check(flying.size() == 1, tag + ": one Tomato flies: " + flying.size());
                    TomatoProjectileEntity projectile = flying.getFirst();
                    check(projectile.getPos().squaredDistanceTo(thrower.getEyePos()) < 1.0E-6, tag + ": from the eyes");
                    check(projectile.getVelocity().x > 2.0 && projectile.getVelocity().length() > 2.2
                            && projectile.getVelocity().length() < 2.5, tag + ": east at 2.35: " + projectile.getVelocity());
                    check(projectile.getStack().isOf(SparkDlcItems.tomato()), tag + ": drawn as the Tomato");
                    check(thrower.getItemCooldownManager().isCoolingDown(SparkDlcItems.tomato()),
                            tag + ": the 20 s cooldown runs");
                    check(groundTomatoes(stage).isEmpty(), tag + ": nothing was dropped");
                    check(stage.game.getRole(thrower) == role, tag + ": the role is untouched");
                    projectile.discard();

                    // Cooling down: the drop key neither throws nor drops. / 冷却中：丢弃键既不投出也不丢下。
                    hold(thrower, new ItemStack(SparkDlcItems.tomato()));
                    drop(thrower);
                    check(thrower.getMainHandStack().isOf(SparkDlcItems.tomato()) && projectiles(stage).isEmpty()
                            && groundTomatoes(stage).isEmpty(), tag + ": a cooling Tomato stays in the hand");
                }
            } finally {
                stage.restore();
            }
        }
        context.complete();
    }

    /**
     * A flying Tomato that hits a participant: they get it, 3 s of sauce, both cooldowns, no damage; with no free
     * slot it lands at their feet. It never hits its own thrower.
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aHitHandsTheTomatoOver(TestContext context) {
        for (boolean healthMode : new boolean[]{false, true}) {
            Stage stage = new Stage(context, healthMode);
            try {
                String tag = healthMode ? "_h" : "";
                ServerPlayerEntity thrower = stage.join("th_thrower" + tag, WatheRoles.KILLER, -2.0, 0.0, null);
                ServerPlayerEntity target = stage.join("th_target" + tag, WatheRoles.CIVILIAN, 2.0, 0.0, null);
                float health = target.getHealth();
                long now = stage.world.getTime();
                TomatoProjectileEntity projectile = projectileAt(stage, thrower,
                        target.getPos().add(-1.0, 1.0, 0.0), new Vec3d(2.0, 0.0, 0.0));
                projectile.tick();
                check(projectile.isRemoved(), "the Tomato is spent");
                check(target.getInventory().count(SparkDlcItems.tomato()) == 1, "the target holds the Tomato");
                check(TomatoEffects.sauceTicksLeft(target) == 60
                        && TomatoVictimComponent.KEY.get(target).sauceEndTick() == now + 60L, "3 s of tomato sauce");
                check(TomatoEffects.sauceTicksLeft(thrower) == 0 && !TomatoEffects.isTripped(target),
                        "sauce for the target only, and no trip");
                check(target.getItemCooldownManager().isCoolingDown(SparkDlcItems.tomato())
                        && thrower.getItemCooldownManager().isCoolingDown(SparkDlcItems.tomato()),
                        "both cool down");
                check(target.getHealth() == health && GameFunctions.isPlayerPlayingAndAlive(target), "nobody is hurt");
                check(groundTomatoes(stage).isEmpty(), "nothing on the ground");

                // No free slot: at the target's feet. / 没有空位：掉在目标脚下。
                for (int slot = 0; slot < target.getInventory().size(); slot++) {
                    target.getInventory().setStack(slot, new ItemStack(Items.BREAD));
                }
                projectileAt(stage, thrower, target.getPos().add(-1.0, 1.0, 0.0), new Vec3d(2.0, 0.0, 0.0)).tick();
                List<ItemEntity> ground = groundTomatoes(stage);
                check(ground.size() == 1 && ground.getFirst().getPos().squaredDistanceTo(target.getPos()) < 1.0E-6
                        && ground.getFirst().getOwner() == thrower, "a full target gets it at the feet: " + ground);
                ground.getFirst().discard();

                // Its own thrower is never hit. / 永远不会命中投掷者自己。
                TomatoProjectileEntity own = projectileAt(stage, thrower, thrower.getPos().add(-1.0, 1.0, 0.0),
                        new Vec3d(0.5, 0.0, 0.0));
                own.tick();
                check(!own.isRemoved() && thrower.getInventory().count(SparkDlcItems.tomato()) == 0,
                        "the Tomato flies through its thrower");
                own.discard();

                // A Wathe reset wipes the sauce. / Wathe 重置清除番茄酱。
                dev.doctor4t.wathe.api.event.ResetPlayer.EVENT.invoker().onReset(target);
                check(TomatoEffects.sauceTicksLeft(target) == 0, "a reset wipes the sauce");
            } finally {
                stage.restore();
            }
        }
        context.complete();
    }

    /** A miss lands as a ground Tomato at the impact, with 0.15 of the velocity, remembering the thrower. */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aMissLandsAsAGroundTomato(TestContext context) {
        Stage stage = new Stage(context, false);
        try {
            ServerPlayerEntity thrower = stage.join("tm_thrower", WatheRoles.CIVILIAN, -2.0, 0.0, null);
            BlockPos wall = new BlockPos(6, 3, 4);
            context.setBlockState(wall, Blocks.STONE);
            Vec3d face = Vec3d.ofCenter(context.getAbsolutePos(wall));
            TomatoProjectileEntity projectile = projectileAt(stage, thrower, face.add(-1.5, 0.0, 0.0),
                    new Vec3d(2.0, 0.0, 0.0));
            projectile.tick();
            context.setBlockState(wall, Blocks.AIR);
            check(projectile.isRemoved(), "the Tomato is spent");
            List<ItemEntity> ground = groundTomatoes(stage);
            check(ground.size() == 1, "one ground Tomato: " + ground.size());
            ItemEntity item = ground.getFirst();
            check(item.getOwner() == thrower, "it remembers the thrower");
            check(Math.abs(item.getVelocity().x - 0.3) < 1.0E-6, "0.15 of the velocity: " + item.getVelocity());
            check(Math.abs(item.getX() - (face.x - 0.5 - 0.135)) < 1.0E-6 && Math.abs(item.getY() - face.y) < 1.0E-6,
                    "at the impact, clear of the wall: " + item.getPos());
            check(thrower.getInventory().count(SparkDlcItems.tomato()) == 0, "nobody got it");

            // The round's end removes a Tomato still in the air. / 回合结束时移除仍在空中的西红柿。
            TomatoProjectileEntity flying = projectileAt(stage, thrower, stage.centre.add(0.0, 3.0, 0.0), Vec3d.ZERO);
            GameEvents.ON_FINISH_FINALIZE.invoker().onFinishFinalize(stage.world, stage.game);
            check(flying.isRemoved(), "swept at round end");
        } finally {
            stage.restore();
        }
        context.complete();
    }

    /**
     * Walking over a ground Tomato: nothing during the landing grace (8 ticks, 20 for the thrower), then a 2 s trip,
     * the pickup and the 20 s cooldown for walker and thrower. A walker of any role; a tomato-form player and a full
     * inventory leave it lying; outside an ACTIVE round it is an ordinary pickup.
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void walkingOverAGroundTomatoTrips(TestContext context) {
        for (boolean healthMode : new boolean[]{false, true}) {
            Stage stage = new Stage(context, healthMode);
            try {
                String tag = healthMode ? "_h" : "";
                List<String> heard = new ArrayList<>();
                ServerPlayerEntity thrower = stage.join("tw_thrower" + tag, WatheRoles.CIVILIAN, -3.0, 0.0, null);
                ServerPlayerEntity walker = stage.join("tw_walker" + tag, WatheRoles.KILLER, 0.0, 0.0, heard);
                ServerPlayerEntity form = stage.join("tw_form" + tag, SparkDlcRoles.tomatoHead(), 0.0, 2.0, null);
                float health = walker.getHealth();
                long now = stage.world.getTime();
                ItemEntity item = TomatoThrows.spawnGroundDrop(stage.world, stage.centre.add(0.0, 1.0, 0.0),
                        Vec3d.ZERO, thrower);
                check(item != null, "a ground Tomato");

                age(item, 7);
                item.onPlayerCollision(walker);
                check(!item.isRemoved() && !TomatoEffects.isTripped(walker)
                        && walker.getInventory().count(SparkDlcItems.tomato()) == 0, "nothing in the landing grace");
                age(item, 8);
                item.onPlayerCollision(thrower);
                check(!item.isRemoved() && !TomatoEffects.isTripped(thrower)
                        && thrower.getInventory().count(SparkDlcItems.tomato()) == 0,
                        "the thrower has a longer grace");

                // A tomato-form player and a full walker leave it lying. / 西红柿形态的玩家与背包已满的行人会把它留在原地。
                TomatoHeadTransformService.start(form, now + 600);
                item.onPlayerCollision(form);
                check(!item.isRemoved() && !TomatoEffects.isTripped(form), "a tomato does not trip over a Tomato");
                TomatoHeadTransformService.end(form, false);
                for (int slot = 0; slot < walker.getInventory().size(); slot++) {
                    walker.getInventory().setStack(slot, new ItemStack(Items.BREAD));
                }
                item.onPlayerCollision(walker);
                check(!item.isRemoved() && !TomatoEffects.isTripped(walker), "a full walker steps over it");
                walker.getInventory().clear();

                item.onPlayerCollision(walker);
                check(item.isRemoved(), "the Tomato is taken");
                check(walker.getInventory().count(SparkDlcItems.tomato()) == 1, "by the walker");
                check(TomatoVictimComponent.KEY.get(walker).tripEndTick() == now + 40L
                        && walker.getPose() == EntityPose.SWIMMING, "who lies for 2 s");
                StatusEffectInstance slowness = walker.getStatusEffect(StatusEffects.SLOWNESS);
                check(slowness != null && slowness.getAmplifier() == 3 && slowness.getDuration() == 40,
                        "with Slowness IV: " + slowness);
                check(Collections.frequency(heard, TomatoEffects.TRIPPED_KEY) == 1, "told once: " + heard);
                check(walker.getItemCooldownManager().isCoolingDown(SparkDlcItems.tomato())
                        && thrower.getItemCooldownManager().isCoolingDown(SparkDlcItems.tomato()),
                        "walker and thrower cool down");
                check(walker.getHealth() == health && GameFunctions.isPlayerPlayingAndAlive(walker), "unhurt");
                check(TomatoEffects.sauceTicksLeft(walker) == 0, "no sauce from a trip");

                // The thrower trips over its own Tomato after 20 ticks. / 投掷者在 20 刻后也会被自己的西红柿绊倒。
                ItemEntity own = TomatoThrows.spawnGroundDrop(stage.world, stage.centre.add(0.0, 1.0, 0.0),
                        Vec3d.ZERO, thrower);
                age(own, 20);
                own.onPlayerCollision(thrower);
                check(own.isRemoved() && TomatoEffects.isTripped(thrower)
                        && thrower.getInventory().count(SparkDlcItems.tomato()) == 1, "the thrower trips after 20");

                // Outside an ACTIVE round: an ordinary item. / ACTIVE 回合之外：普通物品。
                ServerPlayerEntity late = stage.join("tw_late" + tag, WatheRoles.CIVILIAN, 0.0, -2.0, null);
                ItemEntity plain = TomatoThrows.spawnGroundDrop(stage.world, stage.centre.add(0.0, 1.0, 0.0),
                        Vec3d.ZERO, thrower);
                age(plain, 20);
                stage.game.setGameStatus(GameWorldComponent.GameStatus.STARTING);
                boolean taken = TomatoThrows.walkOver(late, plain);
                boolean mayThrow = TomatoRules.mayThrow(late, new ItemStack(SparkDlcItems.tomato()));
                stage.game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
                check(!taken && !plain.isRemoved() && !TomatoEffects.isTripped(late)
                        && !late.getItemCooldownManager().isCoolingDown(SparkDlcItems.tomato()),
                        "no tomato rule outside an ACTIVE round");
                check(!mayThrow, "and no throw");
                plain.discard();
            } finally {
                stage.restore();
            }
        }
        context.complete();
    }

    // ---- Helpers / 辅助 ----

    private static Verdict verdict(boolean role, boolean round, boolean alive, boolean swallowed, boolean stunned,
                                   boolean blocked, boolean inForm, boolean ready, boolean feared, boolean coins) {
        return TomatoHeadRules.verdict(role, round, alive, swallowed, stunned, blocked, inForm, ready, feared, coins);
    }

    private static void hold(ServerPlayerEntity player, ItemStack stack) {
        player.getInventory().selectedSlot = 0;
        player.getInventory().setStack(0, stack);
    }

    private static void aimEast(ServerPlayerEntity player) {
        float yaw = -90.0F;
        player.setYaw(yaw);
        player.setHeadYaw(yaw);
        player.prevYaw = yaw;
        player.setPitch(0.0F);
        player.prevPitch = 0.0F;
    }

    /** The drop key, as the client sends it. / 客户端发送的丢弃键动作。 */
    private static void drop(ServerPlayerEntity player) {
        player.networkHandler.onPlayerAction(new PlayerActionC2SPacket(PlayerActionC2SPacket.Action.DROP_ITEM,
                BlockPos.ORIGIN, Direction.DOWN));
    }

    /** Ages a ground item to {@code ticks} by ticking it. / 通过 tick 让掉落物的年龄达到 {@code ticks}。 */
    private static void age(ItemEntity item, int ticks) {
        while (item.getItemAge() < ticks) {
            item.tick();
        }
        check(!item.isRemoved() && item.getItemAge() == ticks, "the item is " + ticks + " ticks old");
    }

    private static TomatoProjectileEntity projectileAt(Stage stage, ServerPlayerEntity thrower, Vec3d at,
                                                       Vec3d motion) {
        TomatoProjectileEntity projectile = new TomatoProjectileEntity(stage.world, thrower);
        projectile.setItem(new ItemStack(SparkDlcItems.tomato()));
        projectile.setPosition(at);
        projectile.setVelocity(motion);
        check(stage.world.spawnEntity(projectile), "the Tomato is in the world");
        return projectile;
    }

    private static List<TomatoProjectileEntity> projectiles(Stage stage) {
        return stage.world.getEntitiesByClass(TomatoProjectileEntity.class, stage.area(),
                projectile -> !projectile.isRemoved());
    }

    private static List<ItemEntity> groundTomatoes(Stage stage) {
        return stage.world.getEntitiesByClass(ItemEntity.class, stage.area(),
                item -> !item.isRemoved() && TomatoRules.isTomato(item.getStack()));
    }

    /**
     * One faked running round and its cast. Everything it changes is put back in {@link #restore}.
     * 一场伪造的进行中对局及其参与者。它改动的一切都在 {@link #restore} 中恢复。
     */
    private static final class Stage {
        final ServerWorld world;
        final GameWorldComponent game;
        final HealthModeComponent mode;
        final Vec3d centre;
        private final Map<UUID, ServerPlayerEntity> online;
        private final List<ServerPlayerEntity> playerList;
        private final List<ServerPlayerEntity> cast = new ArrayList<>();
        private final GameWorldComponent.GameStatus statusBefore;
        private final boolean modeBefore;

        Stage(TestContext context, boolean healthMode) {
            world = context.getWorld();
            game = GameWorldComponent.KEY.get(world);
            mode = HealthModeComponent.KEY.get(world.getServer().getScoreboard());
            online = onlinePlayers(world);
            playerList = playerList(world);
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
            // No tomato outlives its test. / 西红柿不会留到测试之后。
            world.getEntitiesByType(SparkDlcEntities.tomatoProjectile(), area(), entity -> true)
                    .forEach(Entity::discard);
            world.getEntitiesByClass(ItemEntity.class, area(), item -> TomatoRules.isTomato(item.getStack()))
                    .forEach(Entity::discard);
            for (ServerPlayerEntity player : cast) {
                UUID uuid = player.getUuid();
                TomatoHeadTransformService.end(player, false);
                world.getEntitiesByClass(PlayerBodyEntity.class, area(),
                        corpse -> !corpse.isRemoved() && uuid.equals(corpse.getPlayerUuid())).forEach(Entity::discard);
                online.remove(uuid, player);
                playerList.remove(player);
                game.getRoles().remove(uuid);
                game.getGameProfiles().remove(uuid);
                ((GameWorldComponentAccessor) game).sparkdlc$getDeadPlayers().remove(uuid);
                player.remove(Entity.RemovalReason.DISCARDED);
            }
            // Clears the punch gates and the running-form table. / 清空击退门槛与进行中形态表。
            GameEvents.ON_FINISH_FINALIZE.invoker().onFinishFinalize(world, game);
            if (mode.isEnabled() != modeBefore) {
                mode.setEnabled(modeBefore);
            }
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
        UUID uuid = UUID.nameUUIDFromBytes(("sparkdlc-gametest-tomato-head-" + name).getBytes(StandardCharsets.UTF_8));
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
