package dev.caecorthus.sparkdlc.client.role.neutral.rivalblades;

import dev.caecorthus.sparkdlc.client.skill.SecondaryAbilityHandler;
import dev.caecorthus.sparkdlc.client.skill.SecondaryAbilityRegistry;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.RivalBladesRules;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.RivalDuelWorldComponent;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.RivalDuelWorldComponent.Duellist;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.RivalDuelWorldComponent.Phase;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.net.UseRivalBladesDodgeC2SPayload;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.net.UseRivalBladesFactionC2SPayload;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.net.UseRivalBladesHeavyC2SPayload;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.net.UseRivalBladesJiaoZhengC2SPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.player.PlayerEntity;
import org.jetbrains.annotations.Nullable;

/**
 * Client: the Rival Blades' two skill keys, by the synced duel row (never the role, so a winner who became a Killer
 * keeps 「角争」). In a duel, G dodges and Role Skill 2 swings the heavy blow; after the win, G is 「角争」 and Role Skill 2
 * reopens the faction screen while the pick is pending. Every press is only a request: the server re-checks it.
 * 客户端：对立双刃的两个技能键，按同步的决斗行判断（从不按职业，因此成为杀手的胜者保留「角争」）。决斗中 G 闪避、职业技能 2
 * 重击；胜出后 G 为「角争」，待选择时职业技能 2 重新打开阵营界面。每次按键都只是请求：服务端会重新校验。
 */
public final class RivalBladesSkillKeys {
    private static boolean registered;

    private RivalBladesSkillKeys() {
    }

    /** Role Skill 2 of the role (heavy blow in a duel, the faction screen while pending). / 该职业的职业技能 2。 */
    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        SecondaryAbilityRegistry.register(RivalBladesRules.ROLE_ID, new SecondaryAbilityHandler() {
            @Override
            public void onPressed(MinecraftClient client) {
                Duellist row = liveRow(client.player);
                if (row == null) {
                    return;
                }
                if (row.dueling()) {
                    send(UseRivalBladesHeavyC2SPayload.ID, new UseRivalBladesHeavyC2SPayload());
                } else if (row.phase() == Phase.WON_PENDING) {
                    send(UseRivalBladesFactionC2SPayload.ID, new UseRivalBladesFactionC2SPayload());
                }
            }
        });
    }

    /** Whether the G key belongs to the duel: a living player with a duel row. / G 键是否归决斗所有：有决斗行的存活玩家。 */
    public static boolean ownsAbilityKey(@Nullable PlayerEntity player) {
        return liveRow(player) != null;
    }

    /** G: dodge in a duel, 「角争」 after it. / G：决斗中闪避，决斗后「角争」。 */
    public static void onAbilityKey(@Nullable PlayerEntity player) {
        Duellist row = liveRow(player);
        if (row == null) {
            return;
        }
        if (row.dueling()) {
            send(UseRivalBladesDodgeC2SPayload.ID, new UseRivalBladesDodgeC2SPayload());
        } else {
            send(UseRivalBladesJiaoZhengC2SPayload.ID, new UseRivalBladesJiaoZhengC2SPayload());
        }
    }

    private static @Nullable Duellist liveRow(@Nullable PlayerEntity player) {
        if (player == null || !player.isAlive() || player.isSpectator()) {
            return null;
        }
        return RivalDuelWorldComponent.entry(player);
    }

    private static <T extends net.minecraft.network.packet.CustomPayload> void send(
            net.minecraft.network.packet.CustomPayload.Id<T> id, T payload) {
        if (ClientPlayNetworking.canSend(id)) {
            ClientPlayNetworking.send(payload);
        }
    }
}
