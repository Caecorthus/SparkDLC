package dev.caecorthus.sparkdlc.client.lonewalker;

import dev.caecorthus.sparkdlc.role.neutral.lonewalker.LoneWalkerRules;
import dev.doctor4t.wathe.client.gui.RoleAnnouncementTexts;

/**
 * Gives the Lone Walker the same role banner every other role gets. The trait promotion is not a normal role
 * assignment, so Wathe never registers an announcement for it on its own.
 * 给孤行者补上和其它身份一样的报幕：词条转化不是常规发牌，Wathe 不会自动为它注册报幕。
 */
public final class LoneWalkerAnnouncement {
    private LoneWalkerAnnouncement() {
    }

    public static void register() {
        RoleAnnouncementTexts.registerRoleAnnouncementText(
                new RoleAnnouncementTexts.RoleAnnouncementText(LoneWalkerRules.ROLE_ID, LoneWalkerRules.COLOR));
    }
}
