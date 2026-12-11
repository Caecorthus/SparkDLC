package dev.caecorthus.sparkdlc.mixin.trait;

import dev.caecorthus.sparkdlc.health.BodyHit;
import dev.caecorthus.sparkdlc.item.gun.DestructionDerringer;
import dev.caecorthus.sparkdlc.item.gun.GunBodyShot;
import dev.caecorthus.sparkdlc.item.gun.WatheGunPunishments;
import dev.caecorthus.sparkdlc.item.gun.WatheGunShot;
import dev.caecorthus.sparkdlc.role.civilian.knight.KnightKillService;
import dev.caecorthus.sparkdlc.trait.component.TraitPlayerComponent;
import dev.caecorthus.sparkdlc.trait.effective.EffectiveConsequenceService;
import dev.caecorthus.sparkdlc.trait.civilian.CivilianTraitService;
import dev.caecorthus.sparkdlc.trait.civilian.depression.DepressionFakeKillCooldowns;
import dev.caecorthus.sparkdlc.trait.civilian.fakedeath.FakeDeathDerringerService;
import dev.caecorthus.sparkdlc.trait.civilian.police.VigilanteVeteranTraitService;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerMoodComponent;
import dev.doctor4t.wathe.util.GunShootPayload;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import dev.caecorthus.sparkdlc.SparkDLC;

/** Hooks trait gun behavior into Wathe's gun packet handler.
 *  将天赋的枪械行为接入 Wathe 枪械发包处理。 */
@Mixin(value = GunShootPayload.Receiver.class, remap = false)
public abstract class GunShootPayloadMixin {
    @com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod(
            method = "receive(Ldev/doctor4t/wathe/util/GunShootPayload;Lnet/fabricmc/fabric/api/networking/v1/ServerPlayNetworking$Context;)V")
    private void sparkdlc$gunCycleScope(GunShootPayload payload, ServerPlayNetworking.Context context,
            com.llamalad7.mixinextras.injector.wrapoperation.Operation<Void> original) {
        var previous = dev.caecorthus.sparkdlc.trait.civilian.police.GunShotCycles.current();
        dev.caecorthus.sparkdlc.trait.civilian.police.GunShotCycles.setCurrent(null);
        Object pendingFakeKill = DepressionFakeKillCooldowns.pendingFakeKill(context.player());
        try {
            original.call(payload, context);
            // Before finishNative so gun-cycle listeners see the discounted end tick.
            // 在 finishNative 之前执行，使枪械循环监听者读到缩短后的结束时间。
            DepressionFakeKillCooldowns.flushStartedSince(context.player(), pendingFakeKill);
        } finally {
            dev.caecorthus.sparkdlc.trait.civilian.police.GunShotCycles.finishNative(
                    dev.caecorthus.sparkdlc.trait.civilian.police.GunShotCycles.current());
            dev.caecorthus.sparkdlc.trait.civilian.police.GunShotCycles.setCurrent(previous);
        }
    }

    /** Begin only after native packet validation; a missed accepted shot still bursts.
     * 仅在原生发包校验通过后启动；已接受的空枪仍可补射。 */
    @Inject(
            method = "receive(Ldev/doctor4t/wathe/util/GunShootPayload;Lnet/fabricmc/fabric/api/networking/v1/ServerPlayNetworking$Context;)V",
            at = @At(value = "INVOKE", target = "Ldev/doctor4t/wathe/record/GameRecordManager;recordItemUse(Lnet/minecraft/server/network/ServerPlayerEntity;Lnet/minecraft/util/Identifier;Lnet/minecraft/server/network/ServerPlayerEntity;Lnet/minecraft/nbt/NbtCompound;)V")
    )
    private void sparkdlc$scheduleNikoRevolverBurst(GunShootPayload payload,
            ServerPlayNetworking.Context context, CallbackInfo ci) {
        dev.caecorthus.sparkdlc.trait.civilian.police.GunShotCycles.begin(
                context.player(), context.player().getMainHandStack().getItem());
        VigilanteVeteranTraitService.scheduleNikoRevolverBurstRepeats(context.player());
    }

    /** Extends only Niko crouch gun validation; other roles and traits keep Wathe's original cap.
     *  只放宽 Niko 蹲下枪械的服务端距离校验，其他角色和天赋保留 Wathe 原始上限。 */
    @ModifyConstant(
            method = "receive(Ldev/doctor4t/wathe/util/GunShootPayload;Lnet/fabricmc/fabric/api/networking/v1/ServerPlayNetworking$Context;)V",
            constant = @Constant(doubleValue = 65.0, ordinal = 0)
    )
    private double sparkdlc$extendNikoServerGunRange(
            double range,
            GunShootPayload payload,
            ServerPlayNetworking.Context context
    ) {
        ServerPlayerEntity shooter = context.player();
        return VigilanteVeteranTraitService.serverGunTargetRange(
                range,
                shooter,
                shooter.getMainHandStack().getItem()
        );
    }

    @Redirect(
            method = "receive",
            at = @At(
                    value = "INVOKE",
                    target = "Ldev/doctor4t/wathe/cca/GameWorldComponent;isInnocent(Lnet/minecraft/entity/player/PlayerEntity;)Z",
                    ordinal = 0
            )
    )
    private boolean sparkdlc$treatEffectiveCivilianGunVictimAsInnocent(GameWorldComponent game, PlayerEntity victim) {
        return EffectiveConsequenceService.shouldTreatGunVictimAsInnocent(
                game.getRole(victim),
                TraitPlayerComponent.KEY.get(victim).getActiveTraitIds()
        );
    }

    @Redirect(
            method = "receive",
            at = @At(
                    value = "INVOKE",
                    target = "Ldev/doctor4t/wathe/game/GameFunctions;killPlayer(Lnet/minecraft/server/network/ServerPlayerEntity;ZLnet/minecraft/server/network/ServerPlayerEntity;Lnet/minecraft/util/Identifier;)V",
                    ordinal = 1
            )
    )
    private void sparkdlc$applyHeavyArtilleryGunDamage(
            ServerPlayerEntity victim,
            boolean spawnBody,
            ServerPlayerEntity shooter,
            Identifier deathReason,
            GunShootPayload payload,
            ServerPlayNetworking.Context context
    ) {
        // The receiver's target kill is one attack in both modes (2026-12-03, mode parity), struck through Heavy
        // Artillery's seam: where the body-health pool covers the victim the shot is a hit on the part it strikes and
        // Wathe's kill call is that hit's kill, elsewhere (and for a Saint's shot) the kill; a shot that reached its
        // victim through a Raven Form crow stays the kill it always was. The fake-death derringer refill, which stands in
        // for the kill's own refill, runs right before that kill. What the shot owes is declared on it: Wathe's held
        // punishment (WatheGunPunishments) and the Knight's wrong derringer shot (KnightKillService).
        // 接收器的目标击杀在两种模式下都是一次攻击（2026-12-03，模式互通），经重炮手的接缝出手：血量池覆盖受害者时这一枪是落在其
        // 击中部位上的一击，Wathe 的击杀调用就是这一击的击杀；其余情况（以及圣徒的一枪）就是该击杀；经由化鸦乌鸦命中受害者的一枪保持
        // 一贯的击杀。替代击杀自身回填的假死德林加回填紧接在该击杀之前执行。这一枪欠下的东西声明在它身上：被扣下的 Wathe 惩罚
        // （WatheGunPunishments）与骑士的德林加误射（KnightKillService）。
        BodyHit.Builder shot = WatheGunShot.hitOf(shooter, victim, deathReason)
                .outright(GunBodyShot.isStandIn(shooter, payload.target(), victim));
        WatheGunPunishments.declareOn(shot, victim);
        KnightKillService.declareWrongDerringerShot(shot, shooter, victim, shooter.getMainHandStack());
        // The marked derringer (the Devil's Sister's shop) reloads on a hit; a voided shot stays spent.
        // 带标记的德林加（恶魔之妹商店）命中即装填；被判无效的一枪保持已使用。
        DestructionDerringer.declareHitRefill(shot, shooter, shooter.getMainHandStack());
        VigilanteVeteranTraitService.strikeGunShot(victim, spawnBody, shooter, deathReason, shot.build(),
                () -> FakeDeathDerringerService.replenishAfterHit(shooter, victim));
    }

    /** Skips only the ordinary civilian-role revolver-hit mood penalty.
     *  仅跳过普通平民阵营左轮命中后的理智惩罚。 */
    @Redirect(
            method = "receive(Ldev/doctor4t/wathe/util/GunShootPayload;Lnet/fabricmc/fabric/api/networking/v1/ServerPlayNetworking$Context;)V",
            at = @At(
                    value = "INVOKE",
                    target = "Ldev/doctor4t/wathe/cca/PlayerMoodComponent;setMood(F)V",
                    ordinal = 0
            )
    )
    private void sparkdlc$focusPreventsOrdinaryGunMoodPenalty(
            PlayerMoodComponent moodComponent,
            float proposedMood,
            GunShootPayload payload,
            ServerPlayNetworking.Context context
    ) {
        ServerPlayerEntity shooter = context.player();
        GameWorldComponent game = GameWorldComponent.KEY.get(shooter.getWorld());
        if (CivilianTraitService.shouldPreventGunMoodPenalty(
                game.getRole(shooter),
                TraitPlayerComponent.KEY.get(shooter).getActiveTraitIds()
        )) {
            return;
        }
        moodComponent.setMood(proposedMood);
    }
}
