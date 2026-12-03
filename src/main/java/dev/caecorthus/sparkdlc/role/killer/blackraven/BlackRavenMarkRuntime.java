package dev.caecorthus.sparkdlc.role.killer.blackraven;

import dev.caecorthus.sparkdlc.attack.api.Attacks;
import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.caecorthus.sparkdlc.health.BodyHit;
import dev.caecorthus.sparkdlc.health.BodyPart;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import java.util.UUID;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;

/**
 * Settles each delayed Feather Blade mark exactly once: its kill is an attack ({@code Attacks.strike}), outright in
 * both damage modes until the owner gives it pool damage.
 * 每个延迟的羽刃标记恰好结算一次：其击杀是一次攻击（{@code Attacks.strike}），在所有者给出血量池伤害之前在两种伤害模式下都是直接击杀。
 */
public final class BlackRavenMarkRuntime {
    private BlackRavenMarkRuntime() {
    }

    public static void tick(ServerPlayerEntity victim, BlackRavenMarkPlayerComponent component) {
        if (!component.hasMark()) {
            return;
        }
        UUID currentMatch = BlackRavenMatch.currentId();
        if (currentMatch == null || !currentMatch.equals(component.matchUuid())
                || !GameFunctions.isPlayerPlayingAndAlive(victim)) {
            component.clear();
            return;
        }
        if (victim.getServerWorld().getTime() < component.expiryTick()) {
            return;
        }

        UUID markerUuid = component.markerUuid();
        component.clear();
        ServerPlayerEntity online = markerUuid == null || victim.getServer() == null
                ? null
                : victim.getServer().getPlayerManager().getPlayer(markerUuid);
        // Only a living, playing marker is passed as the killer. A dead marker (often already an active Wraith,
        // whom the faction core's affect veto forbids touching the living) would otherwise cancel the kill; the
        // responsible UUID below still keeps the credit.
        // 只有存活且在局内的标记者才作为凶手传入。死亡的标记者（常常已成为活跃冤魂，阵营核心的影响否决
        // 禁止其接触活人）否则会让击杀被取消；下方的责任 UUID 仍保留归属。
        ServerPlayerEntity killer = online != null && GameFunctions.isPlayerPlayingAndAlive(online) ? online : null;
        // Friendly-fire snapshot before the kill: a death may change factions (plan v2 §2.1). The mark still kills
        // after its Raven died or went offline; only the punishment needs a living, online marker.
        // 击杀前的误杀判定快照：死亡可能改变阵营（计划 v2 §2.1）。黑羽鸦死亡或离线后标记仍会击杀；只有惩罚需要在线且存活的标记者。
        GameWorldComponent game = GameWorldComponent.KEY.get(victim.getServerWorld());
        BlackRavenMarkPunishment.Snapshot snapshot = new BlackRavenMarkPunishment.Snapshot(
                killer == null ? null : SparkFactionApi.resolveEffectiveFaction(killer, game),
                SparkFactionApi.resolveEffectiveFaction(victim, game),
                game.isPlayerDead(victim.getUuid()));
        // The mark's kill is an attack, struck through the one entry point (2026-12-03, mode parity) so every
        // protection answers it the same way in both damage modes. It stays an OUTRIGHT kill in both modes: the owner
        // has given the mark no damage on the body-health pool yet, so its pool damage awaits his value (then drop
        // outright() and land that value here). / 标记的击杀是一次攻击，经唯一入口发出（2026-12-03，模式互通），使每项保护在两种
        // 伤害模式下对它的答复相同。它在两种模式下仍是<b>直接击杀</b>：所有者尚未给出标记在部位血量池上的伤害，其血量池伤害有待
        // 他给出数值（届时去掉 outright() 并在此落下该数值）。
        ServerWorld world = victim.getServerWorld();
        BodyHit mark = BodyHit.of(victim, killer == null ? world.getDamageSources().generic()
                                : world.getDamageSources().playerAttack(killer), killer,
                        GameConstants.DeathReasons.KNIFE)
                .onEachPart(new float[BodyPart.values().length])
                .outright()
                .build();
        // Retain the marker UUID even when the online entity lookup fails. / 离线也保留清标前的责任 UUID。
        dev.caecorthus.sparkdlc.role.civilian.judge.JudgeKillAttribution.runWith(world, markerUuid,
                () -> Attacks.strike(mark,
                        () -> GameFunctions.killPlayer(victim, true, killer, GameConstants.DeathReasons.KNIFE)));
        BlackRavenMarkPunishment.afterSettlement(killer, victim, game, snapshot);
    }
}
