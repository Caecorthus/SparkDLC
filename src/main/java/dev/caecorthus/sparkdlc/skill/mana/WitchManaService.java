package dev.caecorthus.sparkdlc.skill.mana;

import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.caecorthus.sparkdlc.component.WitchPlayerComponent;
import dev.caecorthus.sparkdlc.gamemode.rainvillage.RainVillageRoundComponent;
import dev.caecorthus.sparkdlc.role.civilian.apprentice.ApprenticePlayerComponent;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerMoodComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

/**
 * Server-side bridge between Wathe events and the mana state.
 * 服务端事件到魔力状态的桥接层。
 */
public final class WitchManaService {
    private WitchManaService() {
    }

    public static void assignForRole(ServerPlayerEntity player, Role role) {
        WitchPlayerComponent component = WitchPlayerComponent.KEY.get(player);
        if (WitchManaRules.isManaRole(role)) {
            component.initializeMana();
            // Opening mana above the shared zero (Hanna's 40); a no-op for every other role.
            // 高于共享起点 0 的开局魔力（汉娜的 40）；对其他职业不产生任何效果。
            component.addMana(WitchManaRules.initialMana(role) - WitchManaRules.INITIAL_MANA);
        } else {
            component.clearMana();
        }
    }

    public static void onTaskComplete(ServerPlayerEntity player, PlayerMoodComponent.Task taskType) {
        GameWorldComponent gameComponent = GameWorldComponent.KEY.get(player.getServerWorld());
        Role role = gameComponent.getRole(player);
        int reward = WitchManaRules.taskReward(role);
        if (reward > 0) {
            awardMana(player, reward);
        }
    }

    public static void afterKill(
            ServerPlayerEntity victim,
            @Nullable ServerPlayerEntity killer,
            Identifier deathReason
    ) {
        if (killer == null) {
            return;
        }

        GameWorldComponent gameComponent = GameWorldComponent.KEY.get(victim.getServerWorld());
        Role killerRole = gameComponent.getRole(killer);
        Role victimRole = gameComponent.getRole(victim);
        int reward = WitchManaRules.killReward(killerRole, victimRole);
        if (reward > 0) {
            awardMana(killer, reward);
        }

        int grandWitchReward = WitchManaRules.grandWitchRewardForAccompliceKill(killerRole, victimRole);
        if (grandWitchReward <= 0) {
            return;
        }
        for (ServerPlayerEntity player : victim.getServerWorld().getPlayers()) {
            if (!GameFunctions.isPlayerPlayingAndAlive(player)) {
                continue;
            }
            if (gameComponent.getRole(player) == SparkDlcRoles.grandWitch()) {
                awardMana(player, grandWitchReward);
            }
        }
    }

    public static void tickRegeneration(ServerPlayerEntity player, WitchPlayerComponent component) {
        if (!component.hasManaSystem()) {
            return;
        }

        Role role = GameWorldComponent.KEY.get(player.getWorld()).getRole(player);
        if (!WitchManaRules.isManaRole(role)) {
            // Every member of a Rain-Prayer Village round holds mana whatever the role; it does not come back.
            // 祈雨村对局的每名成员无论职业都持有魔力；它不会自行恢复。
            if (!RainVillageRoundComponent.KEY.get(player.getWorld()).isMember(player)) {
                component.clearMana();
            }
            return;
        }
        if (!GameFunctions.isPlayerPlayingAndAlive(player) || !WitchManaRules.canRegenerateNaturally(role)) {
            component.resetManaRegenerationTicks();
            return;
        }
        boolean graduated = ApprenticePlayerComponent.KEY.get(player).isGraduated();
        if (component.getMana() >= WitchManaRules.naturalCap(role, graduated)) {
            component.resetManaRegenerationTicks();
            return;
        }

        if (component.incrementManaRegenerationTicks() < WitchManaRules.regenerationIntervalTicks(role, graduated)) {
            return;
        }
        component.resetManaRegenerationTicks();
        int regenerated = WitchManaRules.applyNaturalRegeneration(component.getMana(), role, graduated);
        component.addMana(regenerated - component.getMana());
    }

    private static void awardMana(ServerPlayerEntity player, int amount) {
        WitchPlayerComponent component = WitchPlayerComponent.KEY.get(player);
        if (!component.hasManaSystem()) {
            component.initializeMana();
        }
        component.addMana(amount);
    }
}
