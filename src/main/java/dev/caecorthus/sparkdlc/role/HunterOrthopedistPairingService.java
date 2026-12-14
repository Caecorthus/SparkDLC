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
 * Enforces Hunter's one-way Orthopedist pairing after killer assignment and before civilian assignment.
 * 在杀手分配后、好人分配前落实“猎人必带一名骨科大夫”的单向配对。
 */
public final class HunterOrthopedistPairingService {
    private HunterOrthopedistPairingService() {
    }

    public static void ensurePairBeforeCivilians(
            ServerWorld world,
            GameWorldComponent gameComponent,
            List<ServerPlayerEntity> players
    ) {
        Role hunter = SparkDlcRoles.hunter();
        Role orthopedist = SparkDlcRoles.orthopedist();
        int hunterCount = countRole(gameComponent, players, hunter);
        int orthopedistCount = countRole(gameComponent, players, orthopedist);

        List<ServerPlayerEntity> available = new ArrayList<>();
        for (ServerPlayerEntity player : players) {
            Role role = gameComponent.getRole(player);
            if (role == null || role == WatheRoles.NO_ROLE) {
                available.add(player);
            }
        }

        switch (HunterOrthopedistPairingRules.pairingAction(
                hunterCount,
                orthopedistCount,
                available.size(),
                gameComponent.isRoleEnabled(orthopedist)
        )) {
            case NONE -> {
            }
            case ASSIGN_ORTHOPEDIST -> {
                ServerPlayerEntity selected = available.get(world.getRandom().nextInt(available.size()));
                gameComponent.addRole(selected, orthopedist);
            }
            case DEMOTE_HUNTERS -> {
                // Forced-role setups can consume every slot; preserve the killer count without leaving an invalid pair.
                // 强制身份可能占满所有位置；保留杀手数量，但不留下缺少骨科大夫的非法配对。
                for (ServerPlayerEntity player : players) {
                    if (gameComponent.getRole(player) == hunter) {
                        gameComponent.addRole(player, WatheRoles.KILLER);
                    }
                }
                SparkDLC.LOGGER.warn("Hunter assignment fell back to Killer because no Orthopedist slot was available");
            }
        }
    }

    /**
     * Whether {@code player} holds the only Orthopedist of a deal that has a Hunter. A step that gives a dealt
     * civilian another role after this pairing (the Conscience compensation) leaves that player alone: the Hunter
     * would be left without the partner it was dealt with, and a deal that runs this pairing again with every seat
     * taken (the real start of a self-select round, after its opening showed the roles) would demote that Hunter to
     * the plain Killer, a role its player never read. The Dio + Jotaro pair needs no such guard there: Jotaro is a
     * police role, which the compensation never drafts.
     * {@code player} 是否持有一次有猎人的发牌中唯一的骨科大夫。在本配对之后给已发牌好人改换身份的步骤（善良补偿）不会动这名
     * 玩家：否则猎人会失去与它一同发放的搭档，而在所有座位都已发完的情况下再次执行本配对的发牌（自选局在开局阶段展示过身份之后
     * 的真正开局）会把这名猎人降为普通杀手，即玩家从未读过的身份。迪奥 + 承太郎在那里不需要这样的保护：承太郎是警职，善良补偿
     * 从不选取警职。
     */
    public static boolean isLastOrthopedistOfAHunter(
            GameWorldComponent gameComponent,
            List<ServerPlayerEntity> players,
            ServerPlayerEntity player
    ) {
        Role orthopedist = SparkDlcRoles.orthopedist();
        return gameComponent.getRole(player) == orthopedist
                && countRole(gameComponent, players, SparkDlcRoles.hunter()) > 0
                && countRole(gameComponent, players, orthopedist) == 1;
    }

    private static int countRole(GameWorldComponent gameComponent, List<ServerPlayerEntity> players, Role role) {
        int count = 0;
        for (ServerPlayerEntity player : players) {
            if (gameComponent.getRole(player) == role) {
                count++;
            }
        }
        return count;
    }
}
