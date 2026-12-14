package dev.caecorthus.sparkdlc.faction.gun;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.faction.api.FactionGunPunishmentPolicy;
import dev.doctor4t.wathe.api.event.ShouldPunishGunShooter;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerMoodComponent;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.index.WatheItems;
import dev.doctor4t.wathe.index.tag.WatheItemTags;
import dev.doctor4t.wathe.util.GunDropPayload;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.tag.TagKey;
import net.minecraft.server.network.ServerPlayerEntity;

/**
 * Adapts Wathe innocent-shot punishment to explicit custom-faction gun rules.
 * 将 wathe 射击无辜惩罚适配到显式自定义阵营枪罚规则。
 */
public final class FactionGunPunishmentAdapter {
    /**
     * Guns punished exactly as Wathe's revolver (data: {@code sparkdlc:punished_as_revolver}): Wathe's revolver and the
     * features' revolver copies that fire through Wathe's receiver, so the core names no feature.
     * 与 Wathe 左轮完全同样处罚的枪（数据：{@code sparkdlc:punished_as_revolver}）：Wathe 左轮，以及经 Wathe 接收器开火的各功能左轮副本，
     * 因此核心不引用任何功能。
     */
    public static final TagKey<Item> PUNISHED_AS_REVOLVER =
            TagKey.of(RegistryKeys.ITEM, SparkDLC.id("punished_as_revolver"));

    private FactionGunPunishmentAdapter() {
    }

    public static ShouldPunishGunShooter.PunishResult shouldPunishGunShooter(
            PlayerEntity shooter,
            PlayerEntity victim
    ) {
        if (!(shooter instanceof ServerPlayerEntity serverShooter)) {
            return null;
        }
        GameWorldComponent gameComponent = GameWorldComponent.KEY.get(shooter.getWorld());
        boolean nativeVictim = gameComponent.isInnocent(victim);
        Boolean victimOverride = FactionGunPunishmentRules.gunPunishmentOverride(
                victim,
                FactionGunPunishmentPolicy.Subject.VICTIM,
                gameComponent
        );
        Boolean shooterOverride = FactionGunPunishmentRules.gunPunishmentOverride(
                shooter,
                FactionGunPunishmentPolicy.Subject.SHOOTER,
                gameComponent
        );
        boolean customVictim = FactionGunPunishmentRules.isCustomPunishableInnocentGunVictim(victim, gameComponent)
                || (!nativeVictim && Boolean.TRUE.equals(victimOverride));
        boolean customShooter = FactionGunPunishmentRules.usesCustomShooterDecision(
                shooter,
                shooterOverride,
                gameComponent
        );

        if (Boolean.FALSE.equals(victimOverride)) {
            return ShouldPunishGunShooter.PunishResult.cancel();
        }
        if (!nativeVictim && !customVictim) {
            return null;
        }
        if (!customVictim && !customShooter) {
            return null;
        }
        if (shooter.isCreative() || !serverShooter.getMainHandStack().isIn(PUNISHED_AS_REVOLVER)) {
            return null;
        }

        // Returning null preserves native Wathe, trait, and NoellesRoles decisions for unrelated cases.
        // 返回 null 可保留无关场景下 wathe、词条与 NoellesRoles 的原有判定。
        if (Boolean.FALSE.equals(shooterOverride)
                || (customShooter
                && shooterOverride == null
                && !FactionGunPunishmentRules.isPunishableInnocentGunShooter(shooter, gameComponent))) {
            return ShouldPunishGunShooter.PunishResult.cancel();
        }

        // The fired gun is captured now: Wathe runs the punishment ticks later, when the hand may hold something else.
        // 开火的枪此刻记下：Wathe 数 tick 后才执行处罚，那时手里可能已换成别的东西。
        Item firedGun = serverShooter.getMainHandStack().getItem();
        return ShouldPunishGunShooter.PunishResult.custom(() ->
                applyCustomGunPunishment(serverShooter, gameComponent, firedGun)
        );
    }

    private static void applyCustomGunPunishment(ServerPlayerEntity shooter, GameWorldComponent gameComponent,
                                                 Item firedGun) {
        // Mirrors Wathe's ordinary gun-drop punishment without redirecting its role predicates.
        // 复用 wathe 普通掉枪惩罚语义，但不重定向其角色判断。
        if (!shooter.getInventory().contains(stack -> stack.isIn(WatheItemTags.GUNS))) {
            return;
        }

        // A gun of the tag (Wathe's revolver, the Vulture's Standard Revolver) is punished as the revolver: the gun
        // that fired is the one taken. / 标签内的枪（Wathe 左轮、秃鹫的制式左轮）按左轮处罚：收走的是开火的那把枪。
        Item revolver = firedGun.getDefaultStack().isIn(PUNISHED_AS_REVOLVER) ? firedGun : WatheItems.REVOLVER;
        shooter.getInventory().remove(stack -> stack.isOf(revolver), 1, shooter.getInventory());
        if (FactionGunPunishmentRules.consumesPunishableGunLikeKiller(shooter, gameComponent)) {
            return;
        }

        ItemEntity droppedGun = shooter.dropItem(revolver.getDefaultStack(), false, false);
        if (droppedGun != null) {
            droppedGun.setPickupDelay(10);
            droppedGun.setThrower(shooter);
        }
        ServerPlayNetworking.send(shooter, new GunDropPayload());
        PlayerMoodComponent.KEY.get(shooter).setMood(0);
        gameComponent.addToPreventGunPickup(shooter);

        if (gameComponent.getShootInnocentPunishment() == GameWorldComponent.ShootInnocentPunishment.KILL_SHOOTER) {
            GameFunctions.killPlayer(shooter, true, null, GameConstants.DeathReasons.SHOT_INNOCENT);
        }
    }
}
