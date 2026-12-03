package dev.caecorthus.sparkdlc.mixin.role;

import com.llamalad7.mixinextras.sugar.Share;
import dev.caecorthus.sparkdlc.attack.api.DeathCause;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import com.llamalad7.mixinextras.sugar.ref.LocalBooleanRef;
import dev.caecorthus.sparkdlc.role.killer.commander.CommanderRole;
import dev.caecorthus.sparkdlc.role.civilian.judge.JudgeKillAttribution;
import dev.caecorthus.sparkdlc.role.killer.specter.SpecterRules;
import dev.caecorthus.sparkdlc.role.killer.bellringer.BellRingerBuffs;
import dev.caecorthus.sparkdlc.role.killer.bellringer.BellRingerRules;
import dev.caecorthus.sparkdlc.role.civilian.detective.DetectiveCombat;
import dev.caecorthus.sparkdlc.role.killer.dream.DreamRole;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerMoodComponent;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Capture sanity before Wathe clears it and pay after death listeners settle any feign or revival.
 * 在 Wathe 重置理智前记下奖励资格，等待死亡监听器处理完假死或复活后入账。 */
@Mixin(value = GameFunctions.class, remap = false)
public abstract class GameFunctionsConfirmedRoleKillMixin {
    @Inject(method = "killPlayer(Lnet/minecraft/server/network/ServerPlayerEntity;ZLnet/minecraft/server/network/ServerPlayerEntity;Lnet/minecraft/util/Identifier;Z)V",
            at = @At(value = "INVOKE", target = "Ldev/doctor4t/wathe/cca/PlayerMoodComponent;reset()V"),
            require = 1, allow = 1)
    private static void sparkdlc$captureBountyRecipient(ServerPlayerEntity victim, boolean spawnBody,
            @Nullable ServerPlayerEntity killer, Identifier reason, boolean force, CallbackInfo ci,
            @Share("specterBountyRecipient") LocalRef<ServerPlayerEntity> recipient,
            @Share("bellRingerBountyRecipient") LocalRef<ServerPlayerEntity> bellRinger,
            @Share("confirmedResponsibleActor") LocalRef<ServerPlayerEntity> actorSnapshot,
            @Share("commanderDeathCaptured") LocalBooleanRef commanderDeathCaptured,
            @Share("commanderTraitor") LocalBooleanRef traitor,
            @Share("commanderNeedle") LocalBooleanRef needle) {
        GameWorldComponent game = GameWorldComponent.KEY.get(victim.getWorld());
        if (game.getGameStatus() != GameWorldComponent.GameStatus.ACTIVE) return;
        // The Commander's settlement needs the victim's Conscience and poison source, both gone once Wathe resets the
        // victim. / 指挥官的结算需要受害者的善良词条与毒源，二者在 Wathe 重置受害者后都会消失。
        commanderDeathCaptured.set(true);
        traitor.set(CommanderRole.isTraitor(victim, game));
        needle.set(SparkTraitsApi.isNeedlePoisonKill(victim.getUuid(), reason));
        var responsible = JudgeKillAttribution.committedResponsible(victim);
        ServerPlayerEntity actor = responsible == null || (killer != null && responsible.equals(killer.getUuid()))
                ? killer : victim.getServerWorld().getServer().getPlayerManager().getPlayer(responsible);
        if (actor == null || actor.getUuid().equals(victim.getUuid())) return;
        actorSnapshot.set(actor);
        if (BellRingerRules.isBellRinger(game.getRole(actor)) && BellRingerBuffs.lowSanity(victim)) {
            bellRinger.set(actor);
        }
        if (!SpecterRules.isSpecter(game.getRole(actor)) || !SpecterRules.hasRealSanity(victim)) return;
        float sanity = PlayerMoodComponent.KEY.get(victim).getMood() * 100.0F;
        if (sanity < SpecterRules.KILL_BOUNTY_SANITY_THRESHOLD) recipient.set(actor);
    }

    @Inject(method = "killPlayer(Lnet/minecraft/server/network/ServerPlayerEntity;ZLnet/minecraft/server/network/ServerPlayerEntity;Lnet/minecraft/util/Identifier;Z)V",
            at = @At("TAIL"), require = 1, allow = 1)
    private static void sparkdlc$payConfirmedBounty(ServerPlayerEntity victim, boolean spawnBody,
            @Nullable ServerPlayerEntity killer, Identifier reason, boolean force, CallbackInfo ci,
            @Share("specterBountyRecipient") LocalRef<ServerPlayerEntity> recipient,
            @Share("bellRingerBountyRecipient") LocalRef<ServerPlayerEntity> bellRinger,
            @Share("confirmedResponsibleActor") LocalRef<ServerPlayerEntity> actorSnapshot,
            @Share("commanderDeathCaptured") LocalBooleanRef commanderDeathCaptured,
            @Share("commanderTraitor") LocalBooleanRef traitor,
            @Share("commanderNeedle") LocalBooleanRef needle) {
        if (!GameWorldComponent.KEY.get(victim.getWorld()).isPlayerDead(victim.getUuid())
                || SparkTraitsApi.isLastStandDeathIntercepted(victim)) {
            return;
        }
        ServerPlayerEntity actor = actorSnapshot.get();
        if (actor != null) {
            DetectiveCombat.recordKill(actor, victim);
            // By the weapon of the death cause (still inside the kill): an axe wound that bleeds out is an axe kill.
            // 按死因的武器（仍在击杀之内）：斧伤流血致死算作斧头击杀。
            DreamRole.confirmedKill(actor, DeathCause.of(victim, reason).weapon());
        }
        if (commanderDeathCaptured.get()) {
            CommanderRole.confirmedDeath(victim, actor, reason, traitor.get(), needle.get());
        }
        if (bellRinger.get() != null) BellRingerBuffs.reward(bellRinger.get());
        if (recipient.get() != null) {
            PlayerShopComponent.KEY.get(recipient.get()).addToBalance(SpecterRules.LOW_SANITY_KILL_BOUNTY);
        }
    }
}
