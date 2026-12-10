package dev.caecorthus.sparkdlc.role;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.ScoreboardRoleSelectorComponent;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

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
    /**
     * The players an admin forced to be Jotaro in the draw that is running: read before Wathe's forced-role pass
     * consumes its list ({@link #rememberForcedJotaros}), used and cleared at the pairing seam of the same draw.
     * Server thread only; a draw runs in one call.
     * 当前这次抽取中被管理员强制指定为承太郎的玩家：在 Wathe 的强制身份步骤清空其名单之前读取（{@link #rememberForcedJotaros}），
     * 在同一次抽取的配对接缝处使用并清空。仅服务器线程；一次抽取在一次调用内完成。
     */
    private static final Set<UUID> FORCED_JOTAROS = new HashSet<>();

    private DioJotaroPairingService() {
    }

    /**
     * Wathe seam, right before the forced-role pass of a draw ({@code DioJotaroPairingMixin}): remembers who is forced
     * to be Jotaro, because that pass empties the selector's list and the pairing seam must tell an admin's Jotaro
     * (kept) from a planned one whose Dio is gone (returned).
     * Wathe 接缝，位于一次抽取的强制身份步骤之前（{@code DioJotaroPairingMixin}）：记下被强制指定为承太郎的玩家，因为该步骤会清空
     * 选择器的名单，而配对接缝必须区分管理员指定的承太郎（保留）与迪奥已不在的方案中的承太郎（退回）。
     */
    public static void rememberForcedJotaros(ScoreboardRoleSelectorComponent selector) {
        FORCED_JOTAROS.clear();
        List<UUID> forced = selector.forcedRoles.get(SparkDlcRoles.jotaro());
        if (forced != null) {
            FORCED_JOTAROS.addAll(forced);
        }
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
        for (ServerPlayerEntity player : players) {
            if (gameComponent.getRole(player) == dio) {
                dioCount++;
            }
        }
        int jotaroCount = 0;
        List<ServerPlayerEntity> available = new ArrayList<>();
        for (ServerPlayerEntity player : players) {
            Role role = gameComponent.getRole(player);
            if (role == jotaro) {
                // A Jotaro of the dual-select plan whose Dio left or was forced into another role before the real
                // deal: no Dio, no Jotaro. He gets the seat a civilian would. An admin's forced Jotaro stays.
                // 双选方案中的承太郎，其迪奥在真正发牌之前离开或被强制改为其他身份：没有迪奥就没有承太郎，他得到本属于平民的
                // 座位。管理员强制指定的承太郎保留。
                if (DioJotaroPairingRules.loneJotaroReturns(dioCount, FORCED_JOTAROS.contains(player.getUuid()))) {
                    gameComponent.addRole(player, WatheRoles.NO_ROLE);
                    available.add(player);
                } else {
                    jotaroCount++;
                }
            } else if (role == null || role == WatheRoles.NO_ROLE) {
                available.add(player);
            }
        }
        FORCED_JOTAROS.clear();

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
