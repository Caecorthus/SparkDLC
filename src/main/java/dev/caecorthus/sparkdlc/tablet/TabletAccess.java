package dev.caecorthus.sparkdlc.tablet;

import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.inventory.LimitedInventoryRows;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Centralizes tablet possession, channel membership and meeting eligibility checks.
 * 集中处理平板持有、频道成员与会议资格判断，避免各处规则漂移。
 */
public final class TabletAccess {
    private TabletAccess() {
    }

    /**
     * Whether {@code player} carries a tablet in a shown row: the hotbar (0-8) or the limited inventory's second row
     * (27-35, {@link LimitedInventoryRows}). Both rows are on screen during a round, so moving the tablet up a row must
     * not take its holder off the channels (owner 2026-12-05: a tablet in the second row used to vanish from the police
     * channel). The hidden main rows 9-26 still do not count: role features park items there. Every tablet roster,
     * push, chat, meeting and page action asks this.
     * 玩家是否在显示的行中携带平板：快捷栏（0-8）或受限物品栏的第二行（27-35，{@link LimitedInventoryRows}）。对局中两行都在屏幕上，
     * 因此把平板挪到上一行不应让持有者离开各频道（所有者 2026-12-05：平板放到第二行曾会从警察频道消失）。隐藏的主背包 9-26 仍不计入：
     * 各职业功能会把物品藏在那里。平板的名单、推送、聊天、会议与各页面操作都以此判断。
     */
    public static boolean carriesTablet(PlayerEntity player) {
        if (player == null) {
            return false;
        }
        for (int slot = TabletRules.HOTBAR_START_SLOT; slot <= TabletRules.HOTBAR_END_SLOT; slot++) {
            if (player.getInventory().getStack(slot).isOf(SparkDlcItems.tablet())) {
                return true;
            }
        }
        for (int slot = LimitedInventoryRows.SECOND_ROW_START; slot < LimitedInventoryRows.SECOND_ROW_END; slot++) {
            if (player.getInventory().getStack(slot).isOf(SparkDlcItems.tablet())) {
                return true;
            }
        }
        return false;
    }

    public static List<ServerPlayerEntity> tabletHolders(ServerWorld world) {
        return world.getPlayers().stream()
                .filter(TabletAccess::carriesTablet)
                .toList();
    }

    /**
     * Holders that belong to {@code channel} (live or frozen membership), whatever channel they are viewing. This is
     * identity-based push fan-out; the member list sent for an anonymous channel is filtered per viewer by links.
     * 属于该频道的持有者（实时或冻结成员资格），与其当前查看的频道无关。此处是按身份的推送范围；匿名频道下发的成员列表另按观看者的互认状态过滤。
     */
    public static List<ServerPlayerEntity> channelMembers(
            Collection<ServerPlayerEntity> holders,
            Map<UUID, TabletChannelResolver.Access> roster,
            TabletChannel channel
    ) {
        return holders.stream()
                .filter(holder -> {
                    TabletChannelResolver.Access access = roster.get(holder.getUuid());
                    return access != null && access.isMember(channel);
                })
                .toList();
    }

    /**
     * Police electorate: alive holders who joined the police channel, including an Impostor viewing the killer channel.
     * Killer/witch-only holders never count, so they cannot raise the 2/3 threshold or stall meeting auto-finish.
     * 义警选民：已进入义警频道的存活持有者（包括正在查看杀手频道的内鬼）；仅杀手/魔女持有者不计入，避免抬高 2/3 门槛或拖住会议。
     */
    public static Set<UUID> policeElectorate(Map<UUID, TabletChannelResolver.Access> roster) {
        LinkedHashSet<UUID> electorate = new LinkedHashSet<>();
        roster.forEach((uuid, access) -> {
            if (access.isPoliceElector()) {
                electorate.add(uuid);
            }
        });
        return electorate;
    }
}
