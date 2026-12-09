package dev.caecorthus.sparkdlc.role.killer.sackghost;

import net.minecraft.server.network.ServerPlayerEntity;

/**
 * The Sack Ghost's server logic: the one ticker of the role, the draw, the erosion, the soul devour and the gun
 * warning. THE FOUNDATION SHIPS ONLY ITS ENTRY POINTS; everything marked "core stream" is still to be written.
 * 布袋鬼的服务端逻辑：职业唯一的计时器、抽取、侵蚀、魂噬与枪械警示。地基只提供入口；标有“core stream”的部分尚待编写。
 */
public final class SackGhostService {
    private SackGhostService() {
    }

    /**
     * The ability key: draws one ghost art. Called by the {@link UseSackGhostDrawC2SPacket} receiver on the server
     * thread, after the payload policy let the packet through.
     * 技能键：抽取一件诡物。由 {@link UseSackGhostDrawC2SPacket} 的接收方在服务端线程调用，此前数据包策略已放行。
     */
    public static void tryDraw(ServerPlayerEntity player) {
        // core stream: role + alive + ACTIVE round + clock not paused + drawCooldown == 0, the cap of 4 arts
        // (SackGhostRules.canReceiveArts), the pool (SackGhostRules.drawPool), the item grant, the Shroud flag and
        // the cooldown (SackGhostRules.drawCooldownTicks(population)).
        // 核心部分：职业、存活、ACTIVE 回合、时钟未暂停、抽取冷却为 0、4 件上限、抽取池、发放物品、隐身标记与冷却。
    }

    /**
     * Clears everything the role and the arts keep on {@code player}: the three components. Called on role
     * assignment, Wathe's {@code ResetPlayer} and for every player when a round ends.
     * 清空职业与诡物记在 {@code player} 身上的一切：三个组件。在身份分配、Wathe 的 {@code ResetPlayer} 以及回合结束时对每名玩家调用。
     */
    public static void reset(ServerPlayerEntity player) {
        // Ends an open realm first (body, marks, speed modifiers, the closing realm payload) and drops the
        // shade; arts stream: drop effigies, motions and effects this player owns (add the call here).
        // 核心部分：先结束开启中的里世界（本体、标记、速度修饰符、关闭里世界的数据包）并解除鬼影；诡物部分：清除该玩家的草人、位移与效果。
        SackGhostRealmService.end(player, false);
        SackGhostEscape.end(player);
        // Arts: Shroud, pending Echo, Wail, Parasites, movements and the effigy of this player, before the component
        // is wiped. / 诡物：该玩家的隐身、待返回回响、怨声、寄生、位移与草人，在组件清空之前处理。
        dev.caecorthus.sparkdlc.role.killer.sackghost.art.GhostArtUpkeep.clear(player);
        SackGhostComponent.KEY.get(player).clear();
        SackGhostFormComponent.KEY.get(player).clear();
        SackGhostVictimComponent.KEY.get(player).clear();
    }
}
