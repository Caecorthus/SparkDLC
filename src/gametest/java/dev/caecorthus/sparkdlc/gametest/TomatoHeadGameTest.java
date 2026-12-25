package dev.caecorthus.sparkdlc.gametest;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.SparkDlcEntities;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.caecorthus.sparkdlc.attack.api.AttackOutcome;
import dev.caecorthus.sparkdlc.attack.api.Attacks;
import dev.caecorthus.sparkdlc.attack.api.DeathCause;
import dev.caecorthus.sparkdlc.cooldown.api.CooldownKind;
import dev.caecorthus.sparkdlc.cooldown.api.CooldownSlot;
import dev.caecorthus.sparkdlc.cooldown.api.ForcedCooldowns;
import dev.caecorthus.sparkdlc.entity.TomatoProjectileEntity;
import dev.caecorthus.sparkdlc.health.BodyHealthComponent;
import dev.caecorthus.sparkdlc.health.BodyHit;
import dev.caecorthus.sparkdlc.health.BodyPart;
import dev.caecorthus.sparkdlc.health.HealthModeComponent;
import dev.caecorthus.sparkdlc.health.condition.BodyConditionComponent;
import dev.caecorthus.sparkdlc.health.condition.BodyConditionRules;
import dev.caecorthus.sparkdlc.health.condition.BodyConditionService;
import dev.caecorthus.sparkdlc.health.hitbox.BodyHitboxRules;
import dev.caecorthus.sparkdlc.health.hitbox.BodyHitboxes;
import dev.caecorthus.sparkdlc.health.hitbox.BodyPartHit;
import dev.caecorthus.sparkdlc.health.hitbox.PlayerHitVolumes;
import dev.caecorthus.sparkdlc.item.firepoker.FirePokerFallAttributionService;
import dev.caecorthus.sparkdlc.item.rivallongblade.RivalLongbladeItem;
import dev.caecorthus.sparkdlc.item.tomato.TomatoEffects;
import dev.caecorthus.sparkdlc.item.tomato.TomatoRules;
import dev.caecorthus.sparkdlc.item.tomato.TomatoThrows;
import dev.caecorthus.sparkdlc.item.tomato.TomatoVictimComponent;
import dev.caecorthus.sparkdlc.mixin.wathe.GameWorldComponentAccessor;
import dev.caecorthus.sparkdlc.role.civilian.controlexpert.ControlExpertStatusComponent;
import dev.caecorthus.sparkdlc.role.civilian.controlexpert.ControlExpertStun;
import dev.caecorthus.sparkdlc.role.civilian.controlexpert.ControlExpertStunRules;
import dev.caecorthus.sparkdlc.role.civilian.tomatohead.TomatoForm;
import dev.caecorthus.sparkdlc.role.civilian.tomatohead.TomatoHeadComponent;
import dev.caecorthus.sparkdlc.role.civilian.tomatohead.TomatoHeadPunchService;
import dev.caecorthus.sparkdlc.role.civilian.tomatohead.TomatoHeadRules;
import dev.caecorthus.sparkdlc.role.civilian.tomatohead.TomatoHeadRules.Verdict;
import dev.caecorthus.sparkdlc.role.civilian.tomatohead.TomatoHeadTransformService;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.trait.civilian.laststand.LastStandService;
import dev.caecorthus.sparkdlc.trait.civilian.laststand.LastStandTrait;
import dev.caecorthus.sparkdlc.trait.component.TraitWorldComponent;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.api.event.GameEvents;
import dev.doctor4t.wathe.api.event.RoleAssigned;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerMoodComponent;
import dev.doctor4t.wathe.cca.TrainWorldComponent;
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
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.projectile.ProjectileUtil;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.network.ClientConnection;
import net.minecraft.network.NetworkSide;
import net.minecraft.network.PacketCallbacks;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.common.SyncedClientOptions;
import net.minecraft.network.packet.c2s.play.PlayerActionC2SPacket;
import net.minecraft.network.packet.s2c.play.EntityDamageS2CPacket;
import net.minecraft.network.packet.s2c.play.GameMessageS2CPacket;
import net.minecraft.screen.slot.SlotActionType;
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
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.level.ServerWorldProperties;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The Tomato Head (特码头, owner 2026-12-09) and the Tomato (西红柿, an item of no role): the transform's gates, price
 * and cooldown, the tomato form (small box, input and walking hold, its one hit volume, its ends and where they leave
 * the player), the step-on trip, the
 * knockback any player's left click gives, the tomato dropped at death, and the Tomato thrown by players of other
 * roles: the hit that hands it over with the sauce, the landing as a ground item, the walk-over with its graces, and
 * nothing of it outside an ACTIVE round. Only the direct punch damages the health pool.
 *
 * <p>The harness is that of {@code BarbarianSmokeGameTest}: real server players that never join, one server task per
 * test and a {@code finally} that puts every global back. World time stands still inside a test, so entities are
 * ticked by hand and the time gates are also checked as pure rules.</p>
 *
 * 特码头（所有者 2026-12-09）与西红柿（不属于任何职业的物品）：变身的门槛、价格与冷却，西红柿形态（小碰撞箱、输入与行走定身、唯一的
 * 命中体积、各种结束方式及结束后玩家的位置），踩踏绊倒，任何玩家左键造成的击退，死亡时掉落的西红柿，以及由其他职业的玩家投出的西红柿：砸中后交给对方并
 * 糊上番茄酱、落地成为掉落物、走过触发及其宽限，以及 ACTIVE 回合之外这一切都不发生。只有直接打人会扣部位血量。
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

        // The light hold's keys: what a tomato may still press. / 轻定身的按键：西红柿仍可按下的键。
        check(lightKey("key.categories.multiplayer", "key.chat") && lightKey("key.categories.multiplayer", "key.command")
                && lightKey("key.categories.multiplayer", "key.playerlist"), "chat, command and the player list");
        check(lightKey("key.categories.misc", "key.screenshot") && lightKey("key.categories.misc", "key.fullscreen"),
                "screenshot and the other miscellaneous keys");
        check(lightKey(ControlExpertStunRules.EXEMPT_KEY_CATEGORY, "key.push_to_talk"), "voice, as under every stun");
        check(!lightKey("key.categories.misc", "key.togglePerspective"), "not the perspective: the form forces its own");
        for (String key : List.of("key.forward", "key.back", "key.left", "key.right", "key.jump", "key.sneak",
                "key.sprint")) {
            check(!lightKey("key.categories.movement", key), "no movement: " + key);
        }
        for (String key : List.of("key.attack", "key.use", "key.pickItem")) {
            check(!lightKey("key.categories.gameplay", key), "no gameplay key: " + key);
        }
        for (String key : List.of("key.inventory", "key.drop", "key.swapOffhand", "key.hotbar.1", "key.hotbar.9")) {
            check(!lightKey("key.categories.inventory", key), "no inventory key: " + key);
        }
        check(!lightKey("category.wathe.keybinds", "key.sparkdlc.hotbar_wheel")
                && !lightKey("category.wathe.keybinds", "key.noellesroles.ability")
                && !lightKey("key.categories.creative", "key.saveToolbarActivator") && !lightKey(null, null),
                "no mod key (skills, the hotbar wheel), no creative key, no unknown key");
        check(!ControlExpertStunRules.isExemptKeyCategory("key.categories.multiplayer")
                && !ControlExpertStunRules.isExemptKeyCategory("key.categories.misc")
                && ControlExpertStunRules.isExemptKeyCategory(ControlExpertStunRules.EXEMPT_KEY_CATEGORY),
                "a full stun lets through the voice category alone, as before");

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
     * In the form: the 0.25 box with eyes at 0.18, the input hold (no item use, no throw; a light hold), the walking
     * hold on the server, one hit volume. Out of it everything is back. In both damage modes.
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
                double walkingSpeed = tomato.getAttributeValue(EntityAttributes.GENERIC_MOVEMENT_SPEED);
                check(BodyHitboxes.poseOf(tomato, 0.0F).whole() == null && walkingSpeed > 0.0
                        && !TomatoHeadTransformService.isWalkingHeld(tomato), "a figure that walks first");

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
                check(ControlExpertStun.isLightHold(tomato) && !ControlExpertStun.isLightHold(civilian),
                        "a light hold: chat and the player list stay");
                // A full stun on top is a full hold again. / 叠加完整眩晕后恢复为完整定身。
                ControlExpertStatusComponent.KEY.get(tomato).stun(20);
                check(ControlExpertStun.isStunned(tomato) && !ControlExpertStun.isLightHold(tomato),
                        "a stunned tomato is fully held");
                ControlExpertStatusComponent.KEY.get(tomato).clear();
                check(ControlExpertStun.isLightHold(tomato), "and lightly again when the stun is gone");
                // The server's own "cannot move": walking speed 0, whatever else is on the attribute.
                // 服务端自己的“无法移动”：无论属性上还有什么，行走速度都是 0。
                check(TomatoHeadTransformService.isWalkingHeld(tomato)
                        && tomato.getAttributeValue(EntityAttributes.GENERIC_MOVEMENT_SPEED) == 0.0
                        && !TomatoHeadTransformService.isWalkingHeld(civilian), "the tomato cannot walk");
                tomato.setSprinting(true);
                check(tomato.getAttributeValue(EntityAttributes.GENERIC_MOVEMENT_SPEED) == 0.0,
                        "nor sprint: " + tomato.getAttributeValue(EntityAttributes.GENERIC_MOVEMENT_SPEED));
                tomato.setSprinting(false);
                // One hit volume, the vanilla box, in place of the nine parts. / 一个命中体积（原版碰撞箱）取代九个部位。
                Box whole = BodyHitboxes.poseOf(tomato, 0.0F).whole();
                check(whole != null && Math.abs(whole.getLengthX() - 0.25) < 1.0E-6
                        && Math.abs(whole.getLengthY() - 0.25) < 1.0E-6 && Math.abs(whole.minY) < 1.0E-9
                        && Math.abs(whole.minX + 0.125) < 1.0E-6, "the tomato's one hit volume is its box: " + whole);
                check(BodyHitboxRules.boxes(BodyHitboxes.currentPose(tomato)).size() == 1
                        && BodyHitboxRules.boxes(BodyHitboxes.currentPose(tomato)).getFirst().part() == BodyPart.CHEST,
                        "counted as the chest");
                check(BodyHitboxes.poseOf(civilian, 0.0F).whole() == null
                        && BodyHitboxRules.boxes(BodyHitboxes.currentPose(civilian)).size() == 9, "nobody else's");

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
                // Bread is no Tomato, so the Tomato's own walk-over rule passes: what refuses here is the form's pickup
                // lock (ItemEntityTomatoFormPickupMixin) alone.
                // 面包不是西红柿，西红柿自己的走过规则放行：这里拒绝拾取的只有形态的拾取锁（ItemEntityTomatoFormPickupMixin）。
                check(!TomatoThrows.walkOver(tomato, bread), "the Tomato's rule does not answer for bread");
                bread.onPlayerCollision(tomato);
                check(!bread.isRemoved() && tomato.getInventory().isEmpty(), "a tomato picks nothing up");

                TomatoHeadTransformService.end(tomato, false);
                check(!TomatoForm.isInForm(tomato) && !ControlExpertStun.isStunned(tomato)
                        && !ControlExpertStun.isLightHold(tomato)
                        && Math.abs(tomato.getBoundingBox().getLengthY() - 1.8) < 1.0E-4
                        && BodyHitboxes.poseOf(tomato, 0.0F).whole() == null, "a player again");
                check(!TomatoHeadTransformService.isWalkingHeld(tomato)
                        && tomato.getAttributeValue(EntityAttributes.GENERIC_MOVEMENT_SPEED) == walkingSpeed,
                        "who walks again");
                // The same bread, the same touch, no form: picked up. / 同一块面包、同一次接触、没有形态：被捡起。
                bread.onPlayerCollision(tomato);
                check(bread.isRemoved() && tomato.getInventory().count(Items.BREAD) == 1,
                        "out of the form the same touch picks the bread up");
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
            check(!TomatoHeadTransformService.isWalkingHeld(tomato), "and walking again");

            heard.clear();
            startHeld(tomato, now + 600);
            RoleAssigned.EVENT.invoker().assignRole(tomato, SparkDlcRoles.tomatoHead());
            check(state.formEndTick() == 0L && heard.isEmpty() && !TomatoHeadTransformService.isWalkingHeld(tomato),
                    "a role assignment ends it silently");

            startHeld(tomato, now + 600);
            stage.game.addRole(tomato, WatheRoles.CIVILIAN);
            TomatoHeadTransformService.tick(stage.world.getServer());
            check(state.formEndTick() == 0L && heard.isEmpty() && !TomatoHeadTransformService.isWalkingHeld(tomato),
                    "so does no longer being a Tomato Head");
            stage.game.addRole(tomato, SparkDlcRoles.tomatoHead());

            startHeld(tomato, now + 600);
            dev.doctor4t.wathe.api.event.ResetPlayer.EVENT.invoker().onReset(tomato);
            check(state.formEndTick() == 0L && heard.isEmpty() && !TomatoHeadTransformService.isWalkingHeld(tomato),
                    "a Wathe reset");

            startHeld(tomato, now + 600);
            GameEvents.ON_FINISH_FINALIZE.invoker().onFinishFinalize(stage.world, stage.game);
            check(state.formEndTick() == 0L && heard.isEmpty() && !TomatoHeadTransformService.isWalkingHeld(tomato),
                    "and the round's end");

            // A relog: the modifier is transient and comes back with the form; without a form a stale one goes.
            // 重新登录：修饰符是临时的，随形态一起恢复；没有形态时残留的修饰符被移除。
            startHeld(tomato, now + 600);
            tomato.getAttributeInstance(EntityAttributes.GENERIC_MOVEMENT_SPEED)
                    .removeModifier(TomatoHeadRules.FORM_HOLD_MODIFIER_ID);
            TomatoHeadTransformService.resume(tomato);
            check(TomatoHeadTransformService.isWalkingHeld(tomato) && TomatoForm.isInForm(tomato),
                    "a join with a saved form puts the walking hold back");
            state.setFormEndTick(0L);
            check(TomatoHeadTransformService.isWalkingHeld(tomato), "a stale hold, for the test");
            TomatoHeadTransformService.resume(tomato);
            check(!TomatoHeadTransformService.isWalkingHeld(tomato), "a join without a form takes a stale hold off");

            startHeld(tomato, now + 600);
            GameFunctions.killPlayer(tomato, true, null, GameConstants.DeathReasons.GENERIC);
            check(!GameFunctions.isPlayerPlayingAndAlive(tomato), "the tomato died");
            check(state.formEndTick() == 0L && !TomatoHeadTransformService.isWalkingHeld(tomato),
                    "a death ends the form");
        } finally {
            stage.restore();
        }
        context.complete();
    }

    /**
     * Health mode kills through the attack protocol: a lethal strike on a tomato ends the form and drops the one
     * Tomato, and so does a bleed-out of a wound it took before.
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void healthModeDeathsEndTheFormAndDropTheTomato(TestContext context) {
        Stage stage = new Stage(context, true);
        try {
            ServerPlayerEntity struck = stage.join("hd_struck", SparkDlcRoles.tomatoHead(), 0.0, 0.0, null);
            ServerPlayerEntity bled = stage.join("hd_bled", SparkDlcRoles.tomatoHead(), 0.0, 2.0, null);
            ServerPlayerEntity killer = stage.join("hd_killer", WatheRoles.KILLER, -3.0, 0.0, null);
            long now = stage.world.getTime();
            check(Attacks.landsOnPool(struck), "health mode: an attack lands on the pool");

            startHeld(struck, now + 600);
            AttackOutcome outcome = strike(stage, killer, struck, 20.0F);
            check(outcome == AttackOutcome.LETHAL && !GameFunctions.isPlayerPlayingAndAlive(struck),
                    "a lethal strike kills the tomato: " + outcome);
            check(TomatoHeadComponent.KEY.get(struck).formEndTick() == 0L
                    && !TomatoHeadTransformService.isWalkingHeld(struck), "the strike's death ends the form");
            List<ItemEntity> dropped = groundTomatoes(stage);
            check(dropped.size() == 1 && dropped.getFirst().getOwner() == struck
                    && dropped.getFirst().getPos().squaredDistanceTo(struck.getPos().add(0.0, 0.2, 0.0)) < 1.0E-6,
                    "and drops its one Tomato: " + dropped.size());
            dropped.getFirst().discard();

            // A wound that only bleeds, then the form, then the bleed-out. / 只造成流血的伤口，然后进入形态，再流血致死。
            check(strike(stage, killer, bled, 7.0F) == AttackOutcome.WOUNDED, "a 7-point chest hit only wounds");
            BodyConditionService.settleWounds();
            BodyConditionComponent condition = BodyConditionComponent.KEY.get(bled);
            check(condition.isBleeding(BodyPart.CHEST), "the chest bleeds");
            check(groundTomatoes(stage).isEmpty(), "a wound drops nothing");
            startHeld(bled, now + 600);
            BodyHealthComponent.KEY.get(bled).setHealth(BodyPart.CHEST, 1);
            int interval = BodyConditionRules.bleedInterval(condition.bleedingTier(BodyPart.CHEST));
            for (int tick = 0; tick < interval && GameFunctions.isPlayerPlayingAndAlive(bled); tick++) {
                BodyConditionService.tick(bled);
            }
            DeathCause cause = DeathCause.last(bled);
            check(!GameFunctions.isPlayerPlayingAndAlive(bled) && cause != null
                    && cause.kind() == DeathCause.Kind.BLED_OUT, "the tomato bled out: " + cause);
            check(TomatoHeadComponent.KEY.get(bled).formEndTick() == 0L
                    && !TomatoHeadTransformService.isWalkingHeld(bled), "the bleed-out ends the form");
            dropped = groundTomatoes(stage);
            check(dropped.size() == 1 && dropped.getFirst().getOwner() == bled, "and drops one Tomato: " + dropped.size());
        } finally {
            stage.restore();
        }
        context.complete();
    }

    /**
     * A form that ends in a tight place: under a ledge the player crawls (the pose vanilla falls back to), against a
     * wall it is moved clear by the width it grew, and where no pose fits it returns to where the form began.
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aFormThatEndsInATightPlaceSettlesThePlayer(TestContext context) {
        Stage stage = new Stage(context, false);
        BlockPos ledge = new BlockPos(6, 4, 2);
        try {
            ServerPlayerEntity tomato = stage.join("tg_tomato", SparkDlcRoles.tomatoHead(), 0.0, 0.0, null);
            TomatoHeadComponent state = TomatoHeadComponent.KEY.get(tomato);
            Vec3d began = tomato.getPos();
            long now = stage.world.getTime();
            context.setBlockState(ledge, Blocks.STONE);
            BlockPos block = context.getAbsolutePos(ledge);
            Vec3d under = new Vec3d(block.getX() + 0.5, block.getY(), block.getZ() + 0.5);

            // In the open: nothing moves, the player stands. / 空旷处：不移动，玩家站立。
            TomatoHeadTransformService.start(tomato, now + 600);
            check(began.equals(state.formStart()), "the form remembers where it began: " + state.formStart());
            TomatoHeadTransformService.end(tomato, false);
            check(tomato.getPos().squaredDistanceTo(began) < 1.0E-10 && tomato.getPose() == EntityPose.STANDING
                    && state.formStart() == null, "in the open the player stands where it is");

            // One block of air under the ledge: too low to stand or sneak, enough to crawl.
            // 檐下一格空气：站立与潜行都太矮，足够匍匐。
            TomatoHeadTransformService.start(tomato, now + 600);
            Vec3d crawlSpot = under.add(0.0, -1.0, 0.0);
            tomato.setPosition(crawlSpot);
            check(stage.world.isSpaceEmpty(tomato, tomato.getBoundingBox()), "the tomato fits under the ledge");
            TomatoHeadTransformService.end(tomato, false);
            check(tomato.getPose() == EntityPose.SWIMMING && tomato.getPos().squaredDistanceTo(crawlSpot) < 1.0E-10,
                    "under a 1-block ledge the player crawls in place: " + tomato.getPose() + " at " + tomato.getPos());
            check(stage.world.isSpaceEmpty(tomato, tomato.getBoundingBox().contract(1.0E-7))
                    && Math.abs(tomato.getBoundingBox().getLengthY() - 0.6) < 1.0E-4, "inside no block");
            tomato.setPose(EntityPose.STANDING);

            // Half a block of air: no pose fits, back to where the form began. / 半格空气：任何姿势都容不下，回到形态开始处。
            tomato.setPosition(began);
            TomatoHeadTransformService.start(tomato, now + 600);
            tomato.setPosition(under.add(0.0, -0.5, 0.0));
            check(stage.world.isSpaceEmpty(tomato, tomato.getBoundingBox()), "the tomato fits in half a block");
            TomatoHeadTransformService.end(tomato, false);
            check(tomato.getPos().squaredDistanceTo(began) < 1.0E-10 && tomato.getPose() == EntityPose.STANDING,
                    "where no pose fits the player returns to the form's start: " + tomato.getPos());

            // Against a wall: the wider box is moved clear, by less than its own width.
            // 贴墙：变宽的碰撞箱被移开，移动距离小于其自身宽度。
            TomatoHeadTransformService.start(tomato, now + 600);
            Vec3d atWall = new Vec3d(block.getX() - 0.125, block.getY(), block.getZ() + 0.5);
            tomato.setPosition(atWall);
            check(stage.world.isSpaceEmpty(tomato, tomato.getBoundingBox().contract(1.0E-7)),
                    "the tomato touches the wall");
            TomatoHeadTransformService.end(tomato, false);
            check(tomato.getPose() == EntityPose.STANDING && Math.abs(tomato.getX() - (block.getX() - 0.3)) < 1.0E-4
                    && Math.abs(tomato.getY() - atWall.y) < 1.0E-4 && Math.abs(tomato.getZ() - atWall.z) < 1.0E-4,
                    "against a wall the player is moved clear of it: " + tomato.getPos());
            check(stage.world.isSpaceEmpty(tomato, tomato.getBoundingBox().contract(1.0E-7)), "inside no block");

            // A death is no settling: the dead player stays where it died. / 死亡不做安置：死者留在死亡处。
            tomato.setPosition(began);
            TomatoHeadTransformService.start(tomato, now + 600);
            Vec3d died = under.add(0.0, -0.5, 0.0);
            tomato.setPosition(died);
            GameFunctions.killPlayer(tomato, true, null, GameConstants.DeathReasons.GENERIC);
            check(state.formEndTick() == 0L && tomato.getPos().squaredDistanceTo(died) < 1.0E-10,
                    "a dead tomato is not sent back: " + tomato.getPos());
        } finally {
            context.setBlockState(ledge, Blocks.AIR);
            stage.restore();
        }
        context.complete();
    }

    /**
     * Health mode: a tomato is hit where the tomato is. The crosshair's pick (vanilla {@code ProjectileUtil.raycast},
     * wrapped for health mode) enters the 0.25 box off its centre and names the chest; where the head of the player
     * used to be it finds nothing. A thrown Tomato's own pick hits it too.
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aRealPickHitsATomatoInHealthMode(TestContext context) {
        Stage stage = new Stage(context, true);
        try {
            ServerPlayerEntity tomato = stage.join("tk_tomato", SparkDlcRoles.tomatoHead(), 2.0, 0.0, null);
            ServerPlayerEntity attacker = stage.join("tk_attacker", WatheRoles.CIVILIAN, 0.0, 0.0, null);
            Vec3d feet = tomato.getPos();
            Vec3d eyes = attacker.getEyePos();
            Vec3d atHead = feet.add(0.0, 1.6, 0.0);
            // 0.1 off the centre: inside the 0.25 box, outside a figure scaled into it. / 偏离中心 0.1：在 0.25 的箱内，却在缩进其中的人形之外。
            Vec3d offCentre = feet.add(0.0, 0.2, 0.1);
            check(PlayerHitVolumes.usesBodyParts(stage.world), "health mode: players are hit through their parts");
            check(pick(stage, attacker, tomato, eyes, atHead) != null, "a standing player is hit at the head");

            TomatoHeadTransformService.start(tomato, stage.world.getTime() + 600);
            List<Box> volumes = PlayerHitVolumes.current(tomato);
            Box box = tomato.getBoundingBox();
            check(volumes.size() == 1 && Math.abs(volumes.getFirst().minX - box.minX) < 1.0E-6
                    && Math.abs(volumes.getFirst().maxX - box.maxX) < 1.0E-6
                    && Math.abs(volumes.getFirst().minY - box.minY) < 1.0E-6
                    && Math.abs(volumes.getFirst().maxY - box.maxY) < 1.0E-6
                    && Math.abs(volumes.getFirst().minZ - box.minZ) < 1.0E-6
                    && Math.abs(volumes.getFirst().maxZ - box.maxZ) < 1.0E-6,
                    "the tomato's one hit volume is its vanilla box: " + volumes);
            EntityHitResult hit = pick(stage, attacker, tomato, eyes, offCentre);
            check(hit != null && hit.getEntity() == tomato && box.expand(1.0E-6).contains(hit.getPos()),
                    "the crosshair's pick enters the tomato off its centre: " + (hit == null ? null : hit.getPos()));
            check(pick(stage, attacker, tomato, eyes, atHead) == null, "and finds nothing where the head was");
            Vec3d along = offCentre.subtract(eyes).normalize();
            BodyPartHit part = BodyHitboxes.resolve(attacker, tomato, eyes, offCentre.add(along));
            check(part.part() == BodyPart.CHEST && part.direct(), "the hit is the chest's: " + part);

            // The click that pick carries is the knockback. / 该选取所承载的点击就是击退。
            tomato.setVelocity(Vec3d.ZERO);
            check(AttackEntityCallback.EVENT.invoker().interact(attacker, stage.world, Hand.MAIN_HAND, hit.getEntity(),
                    hit) == ActionResult.SUCCESS && tomato.getVelocity().x > 0.3, "and knocks the tomato back");

            // A thrown Tomato's pick. / 投出的西红柿的选取。
            tomato.setVelocity(Vec3d.ZERO);
            TomatoProjectileEntity projectile = projectileAt(stage, attacker, offCentre.add(-1.0, 0.0, 0.0),
                    new Vec3d(2.0, 0.0, 0.0));
            projectile.tick();
            check(projectile.isRemoved() && TomatoEffects.sauceTicksLeft(tomato) == 60,
                    "a thrown Tomato hits the tomato");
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
     * Any role's bare left click knocks a Tomato Head back, away from the attacker, on a vanilla hit. It hurts
     * in both modes and takes a punch off the pool, in tomato form too. A weapon's click, a click on another role and a click outside an ACTIVE
     * round are not the knockback's.
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void anyoneKnocksATomatoHeadBack(TestContext context) {
        for (boolean healthMode : new boolean[]{false, true}) {
            Stage stage = new Stage(context, healthMode);
            ServerWorldProperties clock = (ServerWorldProperties) stage.world.getLevelProperties();
            long start = clock.getTime();
            try {
                String tag = healthMode ? "_h" : "";
                ServerPlayerEntity tomato = stage.join("tp_tomato" + tag, SparkDlcRoles.tomatoHead(), 1.0, 0.0, null);
                ServerPlayerEntity civilian = stage.join("tp_civ" + tag, WatheRoles.CIVILIAN, 0.0, 0.0, null);
                ServerPlayerEntity killer = stage.join("tp_kil" + tag, WatheRoles.KILLER, 0.0, 1.0, null);
                ServerPlayerEntity armed = stage.join("tp_armed" + tag, WatheRoles.KILLER, 0.0, -1.0, null);
                BodyHealthComponent body = BodyHealthComponent.KEY.get(tomato);
                int before = body.totalHealth();
                int afterPunch = before - (healthMode ? 10 : 0);

                tomato.setVelocity(Vec3d.ZERO);
                check(AttackEntityCallback.EVENT.invoker().interact(civilian, stage.world, Hand.MAIN_HAND, tomato,
                        null) == ActionResult.SUCCESS, "a Civilian's bare click is taken by the knockback");
                Vec3d pushed = tomato.getVelocity();
                check(Math.abs(pushed.x - TomatoHeadRules.PUNCH_KNOCKBACK) < 1.0E-6 && Math.abs(pushed.z) < 1.0E-6,
                        "one Tomato Head shove, not a vanilla shove on top: " + pushed);
                check(GameFunctions.isPlayerPlayingAndAlive(tomato) && body.totalHealth() == afterPunch,
                        "exactly one bare hit on the pool: " + body.totalHealth());
                check(((ListeningNetworkHandler) tomato.networkHandler).hurtPackets == 1,
                        "the target receives hurt feedback in both modes");

                tomato.setVelocity(Vec3d.ZERO);
                check(!TomatoHeadPunchService.punch(civilian, stage.world, tomato)
                        && tomato.getVelocity().equals(Vec3d.ZERO), "the same attacker waits 8 ticks");
                check(tomato.timeUntilRegen == 20 && !tomato.damage(stage.world.getDamageSources().playerAttack(killer), 1.0F),
                        "the punch starts the vanilla hurt cooldown in both modes");
                clock.setTime(start + 9);
                tomato.timeUntilRegen = 11;
                check(!TomatoHeadPunchService.punch(killer, stage.world, tomato)
                                && tomato.getVelocity().equals(Vec3d.ZERO) && body.totalHealth() == afterPunch,
                        "another attacker cannot bypass the Tomato Head's hit interval");
                clock.setTime(start + 10);
                tomato.timeUntilRegen = 10;
                check(TomatoHeadPunchService.punch(killer, stage.world, tomato) && tomato.getVelocity().x > 0.1
                        && tomato.getVelocity().z < -0.1, "a Killer's click knocks back too: " + tomato.getVelocity());

                tomato.timeUntilRegen = 0;
                // A weapon's left click stays the weapon's. / 武器的左键仍归武器。
                hold(armed, new ItemStack(WatheItems.KNIFE));
                tomato.setVelocity(Vec3d.ZERO);
                check(!TomatoHeadPunchService.punch(armed, stage.world, tomato)
                        && tomato.getVelocity().equals(Vec3d.ZERO), "Wathe's knife is no knockback");
                hold(armed, new ItemStack(SparkDlcItems.barbarianKnife()));
                check(!TomatoHeadPunchService.punch(armed, stage.world, tomato)
                        && tomato.getVelocity().equals(Vec3d.ZERO), "nor is another blade");
                // A blank Rival Longblade carries no attack damage and answers in its own listener, registered after the
                // roles: the knockback's phase lets it answer first, so the click stays the blade's (here an uncharged
                // swing, which strikes nothing) and the knockback's gate is not even touched.
                // 白板对立长刀不带攻击伤害，在自己的监听器中作答，且注册晚于各职业：击退所在的阶段让它先行作答，因此这次点击仍归长刀
                // （这里是未蓄满的一挥，什么也打不中），击退的门槛甚至没有被碰到。
                ItemStack longblade = RivalLongbladeItem.createBlank();
                check(RivalLongbladeItem.isBlank(longblade) && !TomatoHeadPunchService.heldItemAttacks(longblade),
                        "a blank longblade has no attack damage of its own");
                hold(armed, longblade);
                armed.resetLastAttackedTicks();
                tomato.setVelocity(Vec3d.ZERO);
                check(AttackEntityCallback.EVENT.invoker().interact(armed, stage.world, Hand.MAIN_HAND, tomato, null)
                        == ActionResult.FAIL, "a blank longblade's click is the longblade's");
                check(tomato.getVelocity().equals(Vec3d.ZERO) && GameFunctions.isPlayerPlayingAndAlive(tomato),
                        "and no knockback replaces its strike: " + tomato.getVelocity());
                // A plain item in hand is a bare click, and the gate is still open: the longblade's click used none.
                // 手持普通物品等同空手，且门槛仍然开着：长刀的那次点击没有占用它。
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
                tomato.timeUntilRegen = 0;
                int inForm = body.totalHealth();
                check(TomatoHeadPunchService.punch(second, stage.world, tomato) && tomato.getVelocity().x < -0.3,
                        "a tomato is knocked back, west this time: " + tomato.getVelocity());
                check(!healthMode || body.totalHealth() < inForm, "the hit also wounds in tomato form");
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
                clock.setTime(start);
                stage.restore();
            }
        }
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void civilianPunchOffTrainPunishesOnlyThePusher(TestContext context) {
        Stage stage = new Stage(context, false);
        try {
            ServerPlayerEntity tomato = stage.join("fall_t", SparkDlcRoles.tomatoHead(), 1, 0, null);
            ServerPlayerEntity pusher = stage.join("fall_c", WatheRoles.CIVILIAN, 0, 0, null);
            ServerPlayerEntity other = stage.join("fall_other", WatheRoles.CIVILIAN, 0, 1, null);
            check(TomatoHeadPunchService.punch(pusher, stage.world, tomato), "a civilian punches the Tomato Head");
            check(!stage.game.isPlayerDead(pusher.getUuid()), "the shove itself is not a kill");
            tomato.timeUntilRegen = 0;
            check(tomato.damage(stage.world.getDamageSources().generic(), 0.5F), "a weaker vanilla hit lands");
            tomato.setVelocity(Vec3d.ZERO);
            check(TomatoHeadPunchService.punch(other, stage.world, tomato) && tomato.getVelocity().equals(Vec3d.ZERO),
                    "a damage difference is not a second shove");
            FirePokerFallAttributionService.resolveFallKill(tomato, false, null,
                    GameConstants.DeathReasons.FELL_OUT_OF_TRAIN);
            DeathCause fall = DeathCause.last(tomato);
            check(fall != null && fall.attacker() == pusher && !stage.game.isPlayerDead(other.getUuid()),
                    "only the punch that landed owns the train fall: " + fall);
            checkPunished(pusher);
        } finally {
            stage.restore();
        }
        context.complete();
    }

    private static void checkPunished(ServerPlayerEntity attacker) {
        DeathCause death = DeathCause.last(attacker);
        check(death != null && GameConstants.DeathReasons.SHOT_INNOCENT.equals(death.weapon()),
                "a civilian who punched a Tomato Head to death dies of shot_innocent: " + death);
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void onlyALethalPoolPunchFinishesTheTomato(TestContext context) {
        for (boolean health : new boolean[]{false, true}) {
            Stage stage = new Stage(context, health);
            try {
                var tomato = stage.join("last_t", SparkDlcRoles.tomatoHead(), 1, 0, null);
                var attacker = stage.join("last_a", WatheRoles.KILLER, 0, 0, null);
                ServerPlayerEntity civilian = stage.join("last_c", WatheRoles.CIVILIAN, 1, 2, null);
                BodyHealthComponent body = BodyHealthComponent.KEY.get(tomato);
                // A disabled pool may still contain the previous round's lethal values.
                // 关闭血量模式时，即使部位血量残留致命数值也不能据此击杀玩家。
                for (BodyPart part : BodyPart.values()) body.setHealth(part, health ? 1 : 0);
                attacker.setYaw(-90);
                attacker.setPitch(0);
                check(TomatoHeadPunchService.punch(attacker, stage.world, tomato), "a single punch lands");
                check(stage.game.isPlayerDead(tomato.getUuid()) == health, "only an active pool can cause death, health mode=" + health);
                check(groundTomatoes(stage).size() == (health ? 1 : 0), "exactly one drop on a lethal punch");
                check(GameFunctions.isPlayerPlayingAndAlive(attacker), "a killer owes no friendly-fire punishment");
                if (health) {
                    ServerPlayerEntity other = stage.join("last_other", SparkDlcRoles.tomatoHead(), 2, 2, null);
                    for (BodyPart part : BodyPart.values()) {
                        BodyHealthComponent.KEY.get(other).setHealth(part, 1);
                    }
                    civilian.setYaw(-90);
                    check(TomatoHeadPunchService.punch(civilian, stage.world, other)
                            && stage.game.isPlayerDead(other.getUuid()), "a civilian lands a lethal punch");
                    checkPunished(civilian);
                }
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
                // Through the attack protocol: an outright kill in classic mode, a lethal chest hit on the pool.
                // 经由攻击协议：经典模式下直接击杀，血量模式下对胸部的致命一击。
                check(Attacks.landsOnPool(tomato) == healthMode, "the mode decides where an attack lands");
                AttackOutcome first = strike(stage, killer, civilian, 20.0F);
                check(first == AttackOutcome.LETHAL && !GameFunctions.isPlayerPlayingAndAlive(civilian)
                        && groundTomatoes(stage).isEmpty(), "a Civilian's death drops nothing: " + first);
                AttackOutcome second = strike(stage, killer, tomato, 20.0F);
                check(second == AttackOutcome.LETHAL && !GameFunctions.isPlayerPlayingAndAlive(tomato),
                        "the Tomato Head died: " + second);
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

    /**
     * A death Last Stand intercepts is no death yet: the form ends, but no Tomato drops (the player stands up again
     * and would drop a second one at its real death).
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aLastStandInterceptedDeathDropsNoTomato(TestContext context) {
        for (boolean healthMode : new boolean[]{false, true}) {
            Stage stage = new Stage(context, healthMode);
            ServerPlayerEntity tomato = null;
            try {
                String tag = healthMode ? "_h" : "";
                // The only civilian of the round, at full mood, killed by a killer: Last Stand always answers.
                // 本局唯一的平民，满理智，被杀手击杀：背水一战必定触发。
                tomato = stage.join("tl_tomato" + tag, SparkDlcRoles.tomatoHead(), 0.0, 0.0, null);
                ServerPlayerEntity killer = stage.join("tl_killer" + tag, WatheRoles.KILLER, -3.0, 0.0, null);
                SparkTraitsApi.restoreActiveTraitsForRuntime(tomato, List.of(LastStandTrait.ID), List.of());
                check(SparkTraitsApi.hasActiveTrait(tomato, LastStandTrait.ID), "the Tomato Head has Last Stand");
                PlayerMoodComponent.KEY.get(tomato).setMood(1.0F);
                startHeld(tomato, stage.world.getTime() + 600);

                strike(stage, killer, tomato, 20.0F);
                check(SparkTraitsApi.isLastStandDeathIntercepted(tomato) && SparkTraitsApi.isLastStandPending(tomato),
                        "Last Stand intercepted the death");
                check(TomatoHeadComponent.KEY.get(tomato).formEndTick() == 0L
                        && !TomatoHeadTransformService.isWalkingHeld(tomato), "the form ends at the fake death");
                check(groundTomatoes(stage).isEmpty(), "but no Tomato drops: " + groundTomatoes(stage).size());
            } finally {
                if (tomato != null) {
                    LastStandService.clearPlayer(tomato);
                    stage.traits.clearRoundState();
                }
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
     * Wathe refuses a drop through the inventory screen while the train HUD is on. Where it lets one through (HUD
     * off), a Tomato dropped by a throw click on its slot is its dropper's throw: the 20 s cooldown starts and the
     * ground Tomato remembers the dropper, so the thrower's 20-tick grace applies. Any role; outside an ACTIVE round
     * it is an ordinary drop.
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aTomatoDroppedThroughTheScreenCountsAsAThrow(TestContext context) {
        Stage stage = new Stage(context, false);
        TrainWorldComponent train = TrainWorldComponent.KEY.get(stage.world);
        boolean hudBefore = train.hasHud();
        try {
            ServerPlayerEntity dropper = stage.join("ts_dropper", WatheRoles.KILLER, 0.0, 0.0, null);
            ServerPlayerEntity idle = stage.join("ts_idle", WatheRoles.CIVILIAN, 0.0, 6.0, null);
            hold(dropper, new ItemStack(SparkDlcItems.tomato()));
            // The train HUD is on: Wathe refuses the click. / 列车 HUD 开启：Wathe 拒绝这次点击。
            train.setHud(true);
            screenDrop(dropper);
            check(TomatoRules.isTomato(dropper.getMainHandStack()) && groundTomatoes(stage).isEmpty()
                    && !dropper.getItemCooldownManager().isCoolingDown(SparkDlcItems.tomato()),
                    "with the train HUD Wathe refuses the screen drop");
            // The train HUD is off: the click drops, and the drop is a throw. / 列车 HUD 关闭：点击丢出，且算作投掷。
            train.setHud(false);
            screenDrop(dropper);
            List<ItemEntity> ground = groundTomatoes(stage);
            check(dropper.getMainHandStack().isEmpty() && ground.size() == 1 && projectiles(stage).isEmpty(),
                    "without it the screen drops the Tomato: " + ground.size());
            ItemEntity item = ground.getFirst();
            check(item.getOwner() == dropper, "it remembers its dropper");
            check(dropper.getItemCooldownManager().isCoolingDown(SparkDlcItems.tomato()),
                    "the dropper's 20 s cooldown runs");
            age(item, 19);
            check(TomatoThrows.walkOver(dropper, item) && !item.isRemoved() && !TomatoEffects.isTripped(dropper),
                    "the dropper has the thrower's 20-tick grace");
            age(item, 20);
            check(TomatoThrows.walkOver(dropper, item) && item.isRemoved() && TomatoEffects.isTripped(dropper),
                    "and trips over its own Tomato after it");

            // A drop nobody owns (a death drop, an overflow) is nobody's throw. / 无归属的丢弃（死亡掉落、溢出）不是任何人的投掷。
            ItemEntity unowned = idle.dropItem(new ItemStack(SparkDlcItems.tomato()), true, false);
            check(unowned != null && unowned.getOwner() == null
                    && !idle.getItemCooldownManager().isCoolingDown(SparkDlcItems.tomato()), "an unowned drop: nothing");
            unowned.discard();

            // Outside an ACTIVE round: an ordinary drop. / ACTIVE 回合之外：普通丢弃。
            hold(idle, new ItemStack(SparkDlcItems.tomato()));
            stage.game.setGameStatus(GameWorldComponent.GameStatus.STARTING);
            screenDrop(idle);
            stage.game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
            check(idle.getMainHandStack().isEmpty()
                    && !idle.getItemCooldownManager().isCoolingDown(SparkDlcItems.tomato()),
                    "no cooldown outside an ACTIVE round");
        } finally {
            train.setHud(hudBefore);
            stage.restore();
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
                // Two locks answer a tomato-form walker; each is asked alone. The Tomato's own rule (walkOver, the held
                // check of walkOverTrips) takes the touch and leaves the item; the same call on the same player out
                // of the form trips. The form's pickup lock (ItemEntityTomatoFormPickupMixin) is asked with bread in
                // theFormShrinksAndHoldsThePlayer, where the Tomato's rule does not answer.
                // 西红柿形态的行人有两把锁，这里分别单独询问。西红柿自己的规则（walkOver，即 walkOverTrips 的定身判断）接管这次接触并
                // 把物品留在原地；同一名玩家离开形态后，同样的调用会绊倒。形态的拾取锁（ItemEntityTomatoFormPickupMixin）在
                // theFormShrinksAndHoldsThePlayer 中用面包单独询问，那里西红柿的规则不作答。
                TomatoHeadTransformService.start(form, now + 600);
                check(TomatoThrows.walkOver(form, item) && !item.isRemoved() && !TomatoEffects.isTripped(form)
                        && form.getInventory().count(SparkDlcItems.tomato()) == 0
                        && !form.getItemCooldownManager().isCoolingDown(SparkDlcItems.tomato()),
                        "the Tomato's own rule spares a held walker");
                check(!TomatoRules.walkOverTrips(item.getItemAge(), false, ControlExpertStun.isStunned(form), true)
                        && TomatoRules.walkOverTrips(item.getItemAge(), false, false, true),
                        "and it is the hold that spares it");
                item.onPlayerCollision(form);
                check(!item.isRemoved() && !TomatoEffects.isTripped(form), "a tomato does not trip over a Tomato");
                TomatoHeadTransformService.end(form, false);
                ItemEntity second = TomatoThrows.spawnGroundDrop(stage.world, stage.centre.add(0.0, 1.0, 0.0),
                        Vec3d.ZERO, thrower);
                age(second, 8);
                check(TomatoThrows.walkOver(form, second) && second.isRemoved() && TomatoEffects.isTripped(form),
                        "out of the form the same player trips over the same kind of Tomato");
                TomatoEffects.clear(form);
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

    private static boolean lightKey(@Nullable String category, @Nullable String translationKey) {
        return ControlExpertStunRules.isLightHoldExemptKey(category, translationKey);
    }

    /** Starts the form and checks the walking hold came with it. / 开始形态并确认行走定身随之生效。 */
    private static void startHeld(ServerPlayerEntity player, long endTick) {
        TomatoHeadTransformService.start(player, endTick);
        check(TomatoForm.isInForm(player) && TomatoHeadTransformService.isWalkingHeld(player),
                player.getGameProfile().getName() + " is a tomato that cannot walk");
    }

    /**
     * A chest hit of {@code amount} by {@code attacker} through the attack protocol: an outright kill in classic mode,
     * {@code amount} × 10 points on the pool in health mode (7 wounds, 20 kills).
     * {@code attacker} 经由攻击协议对胸部造成 {@code amount} 的一击：经典模式下直接击杀，血量模式下对部位池造成 {@code amount} × 10
     * 点（7 只造成伤势，20 致命）。
     */
    private static AttackOutcome strike(Stage stage, ServerPlayerEntity attacker, ServerPlayerEntity victim,
                                        float amount) {
        BodyHit hit = BodyHit.of(victim, stage.world.getDamageSources().playerAttack(attacker), attacker,
                        GameConstants.DeathReasons.KNIFE)
                .on(EnumSet.of(BodyPart.CHEST), amount)
                .build();
        return Attacks.strike(hit, () -> GameFunctions.killPlayer(victim, true, attacker,
                GameConstants.DeathReasons.KNIFE));
    }

    /** The crosshair's pick of {@code attacker} along {@code from → through}, 6 blocks long. / {@code attacker} 准星沿该射线的选取，长 6 格。 */
    private static @Nullable EntityHitResult pick(Stage stage, ServerPlayerEntity attacker, ServerPlayerEntity target,
                                                  Vec3d from, Vec3d through) {
        Vec3d end = from.add(through.subtract(from).normalize().multiply(6.0));
        return ProjectileUtil.raycast(attacker, from, end, new Box(from, end).expand(1.0),
                entity -> entity == target, from.squaredDistanceTo(end));
    }

    /** A throw click on the selected hotbar slot of the player's own inventory screen. / 在玩家自己的背包界面中对当前快捷栏槽位的丢弃点击。 */
    private static void screenDrop(ServerPlayerEntity player) {
        player.playerScreenHandler.onSlotClick(36 + player.getInventory().selectedSlot, 0, SlotActionType.THROW,
                player);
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
        final TraitWorldComponent traits;
        final Vec3d centre;
        private final Map<UUID, ServerPlayerEntity> online;
        private final List<ServerPlayerEntity> playerList;
        private final List<ServerPlayerEntity> cast = new ArrayList<>();
        private final GameWorldComponent.GameStatus statusBefore;
        private final boolean modeBefore;
        private final boolean pvpBefore;

        Stage(TestContext context, boolean healthMode) {
            world = context.getWorld();
            game = GameWorldComponent.KEY.get(world);
            mode = HealthModeComponent.KEY.get(world.getServer().getScoreboard());
            traits = TraitWorldComponent.KEY.get(world);
            online = onlinePlayers(world);
            playerList = playerList(world);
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
            world.getServer().setPvpEnabled(true);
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
            world.getServer().setPvpEnabled(pvpBefore);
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
        // The test players never tick through vanilla's join protection. / 测试玩家不会自然度过原版入服保护期。
        try {
            Field ticks = ServerPlayerEntity.class.getDeclaredField("joinInvulnerabilityTicks");
            ticks.setAccessible(true);
            ticks.setInt(player, 0);
        } catch (ReflectiveOperationException e) {
            throw new GameTestException("cannot end join protection: " + e);
        }
        check(player.networkHandler != null && !player.isSpectator() && !player.isCreative(),
                "a new server player is connected and in survival");
        return player;
    }

    /** Sends nothing; keeps the translation key of every chat or action-bar line. / 不发送；记下每条文本的翻译键。 */
    private static final class ListeningNetworkHandler extends ServerPlayNetworkHandler {
        private int hurtPackets;
        private final @Nullable List<String> heard;

        ListeningNetworkHandler(ServerPlayerEntity player, @Nullable List<String> heard) {
            super(player.getServer(), new ClientConnection(NetworkSide.CLIENTBOUND), player,
                    ConnectedClientData.createDefault(player.getGameProfile(), false));
            this.heard = heard;
        }

        @Override
        public void send(Packet<?> packet, @Nullable PacketCallbacks callbacks) {
            if (packet instanceof EntityDamageS2CPacket) hurtPackets++;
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
