package dev.caecorthus.sparkdlc.role;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;

import java.util.ArrayList;
import java.util.List;

/**
 * Deals Dio's Jotaro after the killers, police and neutrals and before the civilians (the Hunter + Orthopedist seam,
 * {@link HunterOrthopedistPairingService}): at that point Dio is final (forced roles, the dual-select picks and
 * Wathe's killer pass have run) and nothing has been announced, equipped, given traits or recorded yet, so Jotaro is
 * simply the role his player was dealt. The seat is one that would otherwise become a civilian, so the killer, police
 * and neutral counts are untouched. The dual-select preview runs this too: it must change nothing but the role map.
 * 在杀手、警察与中立发放之后、平民发放之前发出迪奥的承太郎（即猎人 + 骨科大夫所用的位置，
 * {@link HunterOrthopedistPairingService}）：此时迪奥已是最终结果（强制身份、双选方案与 Wathe 的杀手分配都已执行），
 * 而公布、发放装备、词条与记录都尚未发生，因此承太郎就是该玩家被发到的身份。所占座位本会成为平民，杀手、警察与中立人数都不变。
 * 双选预览同样会执行这里：除身份表之外不得改动任何东西。
 */
public final class DioJotaroPairingService {
    private DioJotaroPairingService() {
    }

    /**
     * Whether {@code role} is the half of the pair that brings its partner at the deal: a role only the round-start
     * deal can hand out whole. Mid-round killer pools (Schrödinger's Cat) and the Conscience compensation picker,
     * which run after the pairing seam, leave it out, so no Dio ever exists without a Jotaro.
     * {@code role} 是否为这对搭档中在发牌时带出搭档的一方：只有开局发牌才能完整发放的职业。对局中途的杀手职业池（薛定谔之猫）
     * 与善良补偿的杀手选取都在配对位置之后运行，因此把它排除在外，保证不会出现没有承太郎的迪奥。
     */
    public static boolean bringsPartnerAtDeal(Role role) {
        return role != null && role == SparkDlcRoles.dio();
    }

    public static void ensurePairBeforeCivilians(
            ServerWorld world,
            GameWorldComponent gameComponent,
            List<ServerPlayerEntity> players
    ) {
        Role dio = SparkDlcRoles.dio();
        Role jotaro = SparkDlcRoles.jotaro();
        int dioCount = 0;
        int jotaroCount = 0;
        List<ServerPlayerEntity> available = new ArrayList<>();
        for (ServerPlayerEntity player : players) {
            Role role = gameComponent.getRole(player);
            if (role == dio) {
                dioCount++;
            } else if (role == jotaro) {
                jotaroCount++;
            } else if (role == null || role == WatheRoles.NO_ROLE) {
                available.add(player);
            }
        }

        switch (DioJotaroPairingRules.pairingAction(dioCount, jotaroCount, available.size(),
                gameComponent.isRoleEnabled(jotaro))) {
            case NONE -> {
            }
            case ASSIGN_JOTARO -> {
                ServerPlayerEntity selected = available.get(world.getRandom().nextInt(available.size()));
                gameComponent.addRole(selected, jotaro);
            }
            case DEMOTE_DIOS -> {
                // Forced-role setups can consume every seat, and a forced Dio ignores the Jotaro toggle: keep the
                // killer count without leaving a Dio who has no Jotaro.
                // 强制身份可能占满所有座位，被强制指定的迪奥也不看承太郎的开关：保留杀手人数，但不留下没有承太郎的迪奥。
                for (ServerPlayerEntity player : players) {
                    if (gameComponent.getRole(player) == dio) {
                        gameComponent.addRole(player, WatheRoles.KILLER);
                    }
                }
                SparkDLC.LOGGER.warn("Dio assignment fell back to Killer because no Jotaro seat was available");
            }
        }
    }
}
