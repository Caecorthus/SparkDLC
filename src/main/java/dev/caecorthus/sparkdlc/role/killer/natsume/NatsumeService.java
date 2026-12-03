package dev.caecorthus.sparkdlc.role.killer.natsume;

import dev.caecorthus.sparkdlc.skill.api.DirectSkillTargeting;

import dev.caecorthus.sparkdlc.compat.noellesroles.NoellesSilenceBridge;
import dev.caecorthus.sparkdlc.compat.noellesroles.NoellesTaotieSeekerBridge;
import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.caecorthus.sparkdlc.net.OpenNatsumeMenuS2CPacket;
import dev.caecorthus.sparkdlc.role.civilian.controlexpert.ControlExpertStun;
import dev.caecorthus.sparkdlc.role.civilian.savior.SaviorRules;
import dev.caecorthus.sparkdlc.role.killer.bellringer.BellEchoPlayerComponent;
import dev.caecorthus.sparkdlc.role.killer.bellringer.BellRingerEchoRuntime;
import dev.caecorthus.sparkdlc.role.killer.ninja.NinjaGrappleService;
import dev.caecorthus.sparkdlc.role.witch.abysslistener.AbyssSuppression;
import dev.caecorthus.sparkdlc.role.witch.grandwitch.GrandWitchFearService;
import dev.caecorthus.sparkdlc.role.witch.riftwalker.session.RiftSessionService;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.trait.api.TraitIds;
import dev.doctor4t.wathe.api.event.BuildShopEntries;
import dev.doctor4t.wathe.api.event.GameEvents;
import dev.doctor4t.wathe.api.event.KillPlayer;
import dev.doctor4t.wathe.api.event.ResetPlayer;
import dev.doctor4t.wathe.api.event.RoleAssigned;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerMoodComponent;
import dev.doctor4t.wathe.cca.PlayerPsychoComponent;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.record.GameRecordManager;
import dev.doctor4t.wathe.util.ShopEntry;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public final class NatsumeService {
    private static boolean registered;

    private NatsumeService() {}

    public static synchronized void register() {
        if (registered) return;
        registered = true;
        // Her kit is built on Close Quarters, and mania lifts the knife cooldown; both go through trait.api hooks so
        // the trait feature names no role. / 她的套路建立在狭路相逢之上，疯魔取消刀的冷却；两者都经 trait.api 钩子登记，
        // 使天赋功能不点名任何职业。
        SparkTraitsApi.registerRoleRequiredTrait(NatsumeRules::isNatsume, TraitIds.CLOSE_QUARTERS);
        SparkTraitsApi.registerItemCooldownWaiver((player, item) ->
                item == dev.doctor4t.wathe.index.WatheItems.KNIFE && NatsumeTasks.manic(player));
        RoleAssigned.EVENT.register((player, role) -> {
            if (player instanceof ServerPlayerEntity server) clearPlayer(server);
        });
        ResetPlayer.EVENT.register(NatsumeService::clearPlayer);
        KillPlayer.AFTER.register((victim, killer, reason) -> {
            if (!SparkTraitsApi.isLastStandDeathIntercepted(victim)) clearPlayer(victim);
        });
        GameEvents.ON_FINISH_FINALIZE.register((world, game) -> {
            for (PlayerEntity player : world.getPlayers()) {
                if (player instanceof ServerPlayerEntity server) clearPlayer(server);
            }
        });
        ServerLifecycleEvents.SERVER_STARTING.register(server ->
                SparkTraitsApi.registerTerminalDeathReason(NatsumeTasks.MANIA_DEATH));
        ServerTickEvents.END_WORLD_TICK.register(world -> {
            for (ServerPlayerEntity player : List.copyOf(world.getPlayers())) tick(player);
        });
        AttackEntityCallback.EVENT.register((player, world, hand, target, hit) -> {
            if (player instanceof ServerPlayerEntity actor && target instanceof ServerPlayerEntity victim
                    && actor.getStackInHand(hand).getItem() == dev.doctor4t.wathe.index.WatheItems.KNIFE
                    && GameFunctions.isPlayerPlayingAndAlive(victim)) {
                NatsumeTasks.knifeHit(actor);
            }
            return ActionResult.PASS;
        });
        BuildShopEntries.EVENT.register((player, context) -> {
            if (isNatsume(player)) applyShop(context.getEntries());
        });
    }

    public static boolean isNatsume(PlayerEntity player) {
        return NatsumeRules.isNatsume(GameWorldComponent.KEY.get(player.getWorld()).getRole(player));
    }

    static boolean active(ServerPlayerEntity player) {
        return GameWorldComponent.KEY.get(player.getWorld()).getGameStatus() == GameWorldComponent.GameStatus.ACTIVE
                && GameFunctions.isPlayerPlayingAndAlive(player) && !player.isSpectator();
    }

    private static void clearPlayer(ServerPlayerEntity player) {
        NatsumeComponent state = NatsumeComponent.KEY.get(player);
        clearPurple(player, state);
        if (state.maniaUntil > 0) {
            PlayerPsychoComponent psycho = PlayerPsychoComponent.KEY.get(player);
            if (psycho.getPsychoTicks() > 0) psycho.reset();
            dev.caecorthus.sparkdlc.role.witch.grandwitch.factor.WitchFactorService.concealRoleColor(player);
        }
        state.clear();
    }

    public static void requestMenu(ServerPlayerEntity caster) {
        if (!mayUse(caster)) return;
        NatsumeComponent state = NatsumeComponent.KEY.get(caster);
        long now = caster.getWorld().getTime();
        if (!NatsumeRules.menuRequestDue(now, state.lastMenuRequestTick())) return;
        state.markMenuRequest(now);
        List<UUID> ids = new ArrayList<>();
        List<String> names = new ArrayList<>();
        for (ServerPlayerEntity target : caster.getServerWorld().getPlayers()) {
            if (active(target) && DirectSkillTargeting.allows(caster, target)) {
                ids.add(target.getUuid());
                names.add(target.getGameProfile().getName());
            }
        }
        ServerPlayNetworking.send(caster, new OpenNatsumeMenuS2CPacket(ids, names));
    }

    public static void cast(ServerPlayerEntity caster, UUID id, int taskIndex) {
        var types = PlayerMoodComponent.Task.values();
        if (taskIndex < 0 || taskIndex >= types.length || !mayUse(caster)) return;
        ServerPlayerEntity target = caster.getServer().getPlayerManager().getPlayer(id);
        if (target == null || target.getWorld() != caster.getWorld() || !active(target)
                || !DirectSkillTargeting.allows(caster, target)) return;
        GameWorldComponent game = GameWorldComponent.KEY.get(caster.getWorld());
        NatsumeComponent casterState = NatsumeComponent.KEY.get(caster);
        long now = caster.getWorld().getTime();
        if (!AbyssSuppression.hasRealSanity(target) || SaviorRules.isSavior(game.getRole(target))) {
            casterState.setCooldownReadyTick(now + 100);
            caster.sendMessage(Text.translatable("message.sparkdlc.natsume.invalid_target"), true);
            return;
        }
        if (target != caster && (NoellesTaotieSeekerBridge.isSwallowed(target) || RiftSessionService.isInside(target)
                || !SparkFactionApi.canAffectPlayer(caster, target, NatsumeRules.HYPNOSIS_SKILL_ID, game))) return;
        NatsumeComponent targetState = NatsumeComponent.KEY.get(target);
        if (targetState.purpleType != null || targetState.isLocked()) return;

        PlayerMoodComponent mood = PlayerMoodComponent.KEY.get(target);
        int count = mood.tasks.size();
        if (isNatsume(target)) count += targetState.resetSpecialTasks();
        BellRingerEchoRuntime.dropEchoSilently(target, BellEchoPlayerComponent.KEY.get(target));
        mood.tasks.clear();
        if (count != 0) mood.setMood(mood.getMood() + 0.5F * count);
        PlayerMoodComponent.Task type = types[taskIndex];
        mood.tasks.put(type, switch (type) {
            case SLEEP -> new PlayerMoodComponent.SleepTask(GameConstants.SLEEP_TASK_DURATION);
            case OUTSIDE -> new PlayerMoodComponent.OutsideTask(GameConstants.OUTSIDE_TASK_DURATION);
            case EAT -> new PlayerMoodComponent.EatTask();
            case DRINK -> new PlayerMoodComponent.DrinkTask();
        });
        targetState.purpleType = type;
        targetState.purpleUntil = now + 400;
        targetState.refreshHypnosisSeconds(now);
        targetState.sync();
        mood.sync();
        casterState.spendCharge();
        casterState.setCooldownReadyTick(now + NatsumeRules.COOLDOWN_TICKS);
        NbtCompound replay = new NbtCompound();
        replay.putString("action", "hypnosis");
        replay.putUuid("target", id);
        GameRecordManager.recordSkillUse(caster, NatsumeRules.ROLE_ID, target, replay);
    }

    private static boolean mayUse(ServerPlayerEntity caster) {
        NatsumeComponent state = NatsumeComponent.KEY.get(caster);
        if (!active(caster) || !isNatsume(caster) || state.charges() == 0
                || state.cooldownRemainingTicks(caster.getWorld().getTime()) > 0
                || NinjaGrappleService.isHeld(caster) || ControlExpertStun.isStunned(caster)
                || NoellesTaotieSeekerBridge.isSwallowed(caster) || NoellesSilenceBridge.isSilenced(caster)
                || SparkTraitsApi.isRoleSkillBlocked(caster)
                || GrandWitchFearService.denyRoleSkillIfFeared(caster)) return false;
        return true;
    }

    private static void tick(ServerPlayerEntity player) {
        NatsumeComponent state = NatsumeComponent.KEY.get(player);
        long now = player.getWorld().getTime();
        state.refreshCooldownSeconds(now);
        if (!active(player)) {
            clearPurple(player, state);
            if (state.lockUntil != 0) state.setLock(0);
            return;
        }
        if (state.purpleType != null) {
            if (now >= state.purpleUntil) {
                clearPurple(player, state);
                player.clearActiveItem();
                state.setLock(now + 300);
                player.sendMessage(Text.translatable("message.sparkdlc.natsume.task_failed"), true);
            } else state.refreshHypnosisSeconds(now);
        }
        if (state.lockUntil != 0) {
            if (now >= state.lockUntil) {
                state.setLock(0);
            } else {
                int remaining = (int) (state.lockUntil - now);
                for (int slot = 0; slot < player.getInventory().size(); slot++) {
                    var item = player.getInventory().getStack(slot);
                    if (!item.isEmpty()) {
                        dev.caecorthus.sparkdlc.util.ExactItemCooldowns.keepRaisedInPlace(player, item.getItem(), remaining);
                    }
                }
            }
        }
        if (isNatsume(player)) NatsumeTasks.tick(player, state, now);
    }

    public static boolean consumePurpleCompletion(PlayerEntity player, PlayerMoodComponent.TrainTask task) {
        NatsumeComponent state = NatsumeComponent.KEY.get(player);
        if (player.getWorld().isClient || state.purpleType != task.getType()) return false;
        state.purpleType = null;
        state.purpleUntil = 0;
        state.refreshHypnosisSeconds(player.getWorld().getTime());
        state.sync();
        return true;
    }

    private static void clearPurple(ServerPlayerEntity player, NatsumeComponent state) {
        if (state.purpleType == null) return;
        PlayerMoodComponent mood = PlayerMoodComponent.KEY.get(player);
        mood.tasks.remove(state.purpleType);
        state.purpleType = null;
        state.purpleUntil = 0;
        state.refreshHypnosisSeconds(player.getWorld().getTime());
        state.sync();
        mood.sync();
    }

    /**
     * Applies {@link NatsumeShopRules}: removes the listed rows and reprices the poison vial, rebuilding it with every
     * field the Builder supports (display and actual stack, stock, cooldowns, and the original {@code onBuy}).
     * 应用 {@link NatsumeShopRules}：移除所列条目并为毒药瓶改价，用 Builder 支持的全部字段重建它（展示与实际物品、库存、冷却，
     * 以及原有的 {@code onBuy}）。
     */
    private static void applyShop(List<ShopEntry> entries) {
        for (int index = entries.size() - 1; index >= 0; index--) {
            ShopEntry entry = entries.get(index);
            if (NatsumeShopRules.removes(entry.id())) {
                entries.remove(index);
                continue;
            }
            int price = NatsumeShopRules.priceFor(entry.id(), entry.price());
            if (price != entry.price()) {
                entries.set(index, new ShopEntry.Builder(entry.id(), entry.displayStack(), price, entry.type())
                        .actualStack(entry.getActualStack())
                        .cooldown(entry.cooldownTicks())
                        .initialCooldown(entry.initialCooldownTicks())
                        .stock(entry.maxStock())
                        .onBuy(entry::onBuy)
                        .build());
            }
        }
    }
}
