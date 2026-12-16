package dev.caecorthus.sparkdlc.mixin.trait;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.caecorthus.sparkdlc.trait.component.TraitPlayerComponent;
import dev.caecorthus.sparkdlc.trait.civilian.depression.DepressionRules;
import dev.caecorthus.sparkdlc.trait.civilian.depression.DepressionTraitService;
import dev.caecorthus.sparkdlc.trait.effective.EffectiveTraitService;
import dev.caecorthus.sparkdlc.trait.civilian.CivilianTraitService;
import dev.caecorthus.sparkdlc.trait.civilian.DopamineService;
import dev.caecorthus.sparkdlc.trait.civilian.SelfEsteemTrait;
import dev.caecorthus.sparkdlc.trait.civilian.TaskPacing;
import dev.caecorthus.sparkdlc.trait.global.GlobalTraitService;
import dev.caecorthus.sparkdlc.trait.killer.KillerTraitService;
import dev.caecorthus.sparkdlc.trait.civilian.police.VigilanteVeteranTraitService;
import dev.caecorthus.sparkdlc.net.version.SparkDlcServerConnection;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerMoodComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = PlayerMoodComponent.class, remap = false)
public abstract class PlayerMoodComponentMixin {
    @Shadow
    @Final
    private PlayerEntity player;

    @Shadow
    private float mood;

    @Shadow
    public abstract void setMood(float mood);

    @Redirect(
            method = {"serverTick", "getMood", "setMood"},
            at = @At(value = "INVOKE", target = "Ldev/doctor4t/wathe/api/Role;getMoodType()Ldev/doctor4t/wathe/api/Role$MoodType;")
    )
    private Role.MoodType sparkdlc$effectiveMoodType(Role role) {
        if (SparkDlcServerConnection.isUnconfirmedClientEntity(this.player)) {
            return role == null ? Role.MoodType.NONE : role.getMoodType();
        }
        return EffectiveTraitService.effectiveMoodType(this.player, role);
    }

    @Redirect(
            method = "setMood",
            at = @At(value = "INVOKE", target = "Ljava/lang/Math;clamp(FFF)F")
    )
    private float sparkdlc$clampMoodWithSteady(float mood, float min, float max) {
        if (SparkDlcServerConnection.isUnconfirmedClientEntity(this.player)) {
            return Math.clamp(mood, min, max);
        }
        GameWorldComponent game = GameWorldComponent.KEY.get(this.player.getWorld());
        Role role = game.getRole(this.player);
        return GlobalTraitService.clampMood(
                mood,
                EffectiveTraitService.effectiveMoodType(this.player, role),
                TraitPlayerComponent.KEY.get(this.player).getActiveTraitIds()
        );
    }

    @ModifyArg(
            method = {"serverTick", "clientTick"},
            at = @At(value = "INVOKE", target = "Ldev/doctor4t/wathe/cca/PlayerMoodComponent;setMood(F)V"),
            index = 0
    )
    private float sparkdlc$applyMoodDrainTraits(float proposedMood) {
        if (SparkDlcServerConnection.isUnconfirmedClientEntity(this.player)) {
            return proposedMood;
        }
        float adjustedMood = KillerTraitService.oppressiveAdjustedMood(this.mood, proposedMood, this.player);
        adjustedMood = VigilanteVeteranTraitService.wellTrainedAdjustedMood(this.mood, adjustedMood, this.player);
        adjustedMood = CivilianTraitService.socialMoodAdjustedMood(this.mood, adjustedMood, this.player);
        adjustedMood = DopamineService.adjustedMood(this.mood, adjustedMood, this.player);
        return DepressionRules.depressionAdjustedMood(
                this.mood,
                adjustedMood,
                TraitPlayerComponent.KEY.get(this.player).getActiveTraitIds(),
                DepressionTraitService.isPsychoActive(this.player)
                        || DepressionTraitService.isWathePsychoActive(this.player)
        );
    }

    // The first read of nextTaskTimer in serverTick is the per-tick countdown; lowering the value it reads makes the
    // countdown run faster without touching the interval Wathe rolls for the next task.
    // serverTick 中对 nextTaskTimer 的第一次读取就是每 tick 的倒计时；调低读到的值即可加快倒计时，
    // 不会改动 Wathe 为下一个任务抽取的间隔。
    @ModifyExpressionValue(
            method = "serverTick",
            at = @At(
                    value = "FIELD",
                    target = "Ldev/doctor4t/wathe/cca/PlayerMoodComponent;nextTaskTimer:I",
                    opcode = Opcodes.GETFIELD,
                    ordinal = 0
            )
    )
    private int sparkdlc$speedUpTaskCountdown(int nextTaskTimer) {
        return nextTaskTimer - TaskPacing.extraTimerTicks(this.player);
    }

    @Redirect(
            method = "serverTick",
            at = @At(value = "INVOKE", target = "Ldev/doctor4t/wathe/game/GameFunctions;killPlayer(Lnet/minecraft/server/network/ServerPlayerEntity;ZLnet/minecraft/server/network/ServerPlayerEntity;Lnet/minecraft/util/Identifier;Z)V")
    )
    private void sparkdlc$suppressMentalBreakdown(
            ServerPlayerEntity player,
            boolean spawnBody,
            ServerPlayerEntity killer,
            Identifier deathReason,
            boolean handleBefore
    ) {
        // 自尊心 never dies of a breakdown: the mood is pinned just above Wathe's -1 collapse line instead.
        // 自尊心不会因精神崩溃死亡：理智被卡在 Wathe 的 -1 崩溃线之上。
        if (SelfEsteemTrait.protects(player, deathReason)) {
            setMood(SelfEsteemTrait.MOOD_FLOOR);
            return;
        }
        // Wathe psycho does not block mental breakdown, so Depression handles only its own psycho window here.
        // wathe 疯魔不会自动阻止精神崩溃；这里仅保护抑郁自己的疯魔窗口。
        if (DepressionTraitService.shouldSuppressMentalBreakdown(player, deathReason)) {
            setMood(DepressionRules.depressionPsychoMoodFloor(this.mood));
            return;
        }
        GameFunctions.killPlayer(player, spawnBody, killer, deathReason, handleBefore);
    }

    @Inject(method = "serverTick", at = @At("TAIL"))
    private void sparkdlc$holdSelfEsteemMood(CallbackInfo ci) {
        // The drain runs before the kill check every tick, so without this the mood would re-cross -1 at once and
        // retry the breakdown each tick. 每 tick 先扣理智再判崩溃；没有这段，理智会立刻再次越过 -1，每 tick 重试崩溃。
        if (this.player instanceof ServerPlayerEntity serverPlayer
                && this.mood <= SelfEsteemTrait.MOOD_FLOOR
                && TraitPlayerComponent.KEY.get(serverPlayer).hasActiveTrait(SelfEsteemTrait.ID)) {
            setMood(SelfEsteemTrait.MOOD_FLOOR);
        }
    }

    @Inject(method = "serverTick", at = @At("TAIL"))
    private void sparkdlc$holdDepressionPsychoMood(CallbackInfo ci) {
        if (DepressionTraitService.shouldSuppressMentalBreakdown(
                this.player,
                dev.doctor4t.wathe.game.GameConstants.DeathReasons.MENTAL_BREAKDOWN
        )) {
            setMood(DepressionRules.depressionPsychoMoodFloor(this.mood));
        }
    }

    @Inject(method = {"isLowerThanMid", "isLowerThanDepressed"}, at = @At("HEAD"), cancellable = true)
    private void sparkdlc$wellTrainedIgnoresLowMood(CallbackInfoReturnable<Boolean> cir) {
        if (SparkDlcServerConnection.isUnconfirmedClientEntity(this.player)) {
            return;
        }
        if (VigilanteVeteranTraitService.ignoresLowMood(this.player)) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "isLowerThanDepressed", at = @At("HEAD"), cancellable = true)
    private void sparkdlc$depressionPsychoIgnoresSprintBlock(CallbackInfoReturnable<Boolean> cir) {
        if (SparkDlcServerConnection.isUnconfirmedClientEntity(this.player)) {
            return;
        }
        if (DepressionTraitService.shouldAllowLowMoodSprint(this.player)) {
            cir.setReturnValue(false);
        }
    }
}
