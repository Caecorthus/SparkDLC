package dev.caecorthus.sparkdlc.role.civilian.saint;

import dev.caecorthus.sparkdlc.role.civilian.junker.JunkerRules;
import dev.caecorthus.sparkdlc.role.civilian.medium.MediumRules;
import dev.caecorthus.sparkdlc.role.civilian.savior.SaviorRules;
import dev.caecorthus.sparkdlc.role.civilian.sherry.SherryRules;
import dev.caecorthus.sparkdlc.role.killer.dio.DioRules;
import dev.caecorthus.sparkdlc.role.killer.dominator.DominatorRules;
import dev.caecorthus.sparkdlc.role.killer.hiro.HiroRules;
import dev.caecorthus.sparkdlc.role.killer.natsume.NatsumeRules;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostRules;
import dev.caecorthus.sparkdlc.role.killer.specter.SpecterRules;
import dev.caecorthus.sparkdlc.role.neutral.criminalreasoner.CriminalReasonerRules;
import dev.caecorthus.sparkdlc.role.neutral.ferryman.FerrymanRules;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

/**
 * Keeps the Saint line above the bottom-right HUDs shipped by the bundled NoellesRoles version.
 * 让圣徒提示避开当前内置 NoellesRoles 版本的右下角职业 HUD。
 */
public final class SaintHudLayoutRules {
    private static final int LINE_GAP = 2;
    private static final int OWN_HUD_BOTTOM_PADDING = 5;

    private SaintHudLayoutRules() {
    }

    public static int reservedBottomHeight(
            @Nullable Identifier roleId,
            int fontHeight,
            boolean hasRoleSkill
    ) {
        if (roleId == null) {
            return 0;
        }
        if (ownsTwoCornerRows(roleId)) {
            return fontHeight * 2 + LINE_GAP + OWN_HUD_BOTTOM_PADDING;
        }
        // The Criminal Reasoner draws three corner rows ({@code client/hud/CriminalReasonerHudRenderer}): reasoning
        // key/cooldown, progress, invisibility; lifted above the hotbar column they also clear this Karma slot.
        // 犯罪推理学家在右下角绘制三行（{@code client/hud/CriminalReasonerHudRenderer}）：推理按键/冷却、进度、隐身；
        // 抬升到快捷栏列之上时同样避开此处的业障行。
        if (CriminalReasonerRules.ROLE_ID.equals(roleId)) {
            return fontHeight * 3 + LINE_GAP * 2 + OWN_HUD_BOTTOM_PADDING;
        }
        // The Medium draws two corner rows too: 通灵 above, 幽灵的加护 below (招魂 lives in the inventory drawer and
        // has no row); both lift above the hotbar column at narrow widths like the Charon's.
        // 通灵师同样在右下角绘制两行：上行为通灵，下行为幽灵的加护（招魂位于背包抽屉中，没有角落行）；GUI 较窄时两行与卡戎
        // 一样抬升到快捷栏列之上。
        if (MediumRules.ROLE_ID.equals(roleId)) {
            return fontHeight * 2 + LINE_GAP + OWN_HUD_BOTTOM_PADDING;
        }
        if ("sparkdlc".equals(roleId.getNamespace()) && (hasRoleSkill || ownsCornerSkillLine(roleId))) {
            return fontHeight + OWN_HUD_BOTTOM_PADDING;
        }
        return noellesRolesReservedHeight(roleId, fontHeight);
    }

    /**
     * Height from the bottom edge of the corner rows the bundled NoellesRoles draws itself for {@code roleId}; 0 for
     * any other role. These rows cannot report to the client's bottom-right HUD stack, so it reserves them from here.
     * 内置 NoellesRoles 为 {@code roleId} 自行绘制的右下角行距底边的高度；其他职业为 0。这些行无法向客户端右下角 HUD 堆叠
     * 上报，因此由此处预留。
     */
    public static int noellesRolesReservedHeight(Identifier roleId, int fontHeight) {
        if (!"noellesroles".equals(roleId.getNamespace())) {
            return 0;
        }

        return switch (roleId.getPath()) {
            case "assassin" -> fontHeight * 3 + LINE_GAP * 2 + 5;
            case "taotie" -> fontHeight * 3 + LINE_GAP * 2;
            case "morphling", "reporter" -> fontHeight * 2;
            case "corrupt_cop", "detective", "noisemaker", "party_animal", "pathogen",
                    "phantom", "recaller", "shadow_jester", "silencer", "spiritualist", "vulture" -> fontHeight;
            default -> 0;
        };
    }

    public static int drawY(int screenHeight, int lineHeight, int reservedBottomHeight) {
        int gap = reservedBottomHeight > 0 ? LINE_GAP : 0;
        return screenHeight - reservedBottomHeight - lineHeight - gap;
    }

    public static int rightPadding(@Nullable Identifier roleId, boolean hasRoleSkill) {
        if (roleId == null) {
            return 0;
        }
        if ("sparkdlc".equals(roleId.getNamespace()) && (hasRoleSkill || ownsCornerSkillLine(roleId))) {
            return OWN_HUD_BOTTOM_PADDING;
        }
        return "noellesroles".equals(roleId.getNamespace()) && "assassin".equals(roleId.getPath()) ? 5 : 0;
    }

    /**
     * The mod's own roles without a witch skill that still draw their own skill line in the shared corner slot (5 px
     * padding, one font row): the Ragpicker, the Dominator (always on, PR #192) and the Savior (G-skill line, PR #200);
     * the Specter (PR #207), the Charon (PR #202), 橘雪莉 (PR #206) and 二阶堂希罗 share the padding but reserve two rows
     * above ({@link #ownsTwoCornerRows}). Reserved by role so the Karma line any player can carry sits above it.
     * 没有魔女技能、却在共享右下角位置绘制自有技能行（5 像素边距、一行字高）的本模组自有职业：拾荒者、支配者（常驻显示，
     * PR #192）与救世主（G 技能行，PR #200）；幽魂（PR #207）、卡戎（PR #202）、橘雪莉（PR #206）与二阶堂希罗共用该边距，但向上
     * 预留两行（{@link #ownsTwoCornerRows}）。按职业预留，使任何玩家都可能带有的业障行位于其上方。
     */
    private static boolean ownsCornerSkillLine(Identifier roleId) {
        return JunkerRules.ROLE_ID.equals(roleId)
                || DominatorRules.ROLE_ID.equals(roleId)
                || SaviorRules.ROLE_ID.equals(roleId)
                || MediumRules.ROLE_ID.equals(roleId)
                || CriminalReasonerRules.ROLE_ID.equals(roleId)
                || ownsTwoCornerRows(roleId);
    }

    /**
     * Roles that draw two corner rows: the Specter (PR #207: skill one below, the Otherworld state above), the
     * Charon (PR #202, {@code client/ferryman/FerrymanHud}: the pardon above, the ferry below; both rows lift together
     * above the hotbar column at narrow GUI widths, which still leaves the reserved corner free), 橘雪莉 (PR #206,
     * {@code client/sherry/SherryHud}: 推演 above, her own 巨力魔法 below, with the Charon's layout and lift) and
     * 二阶堂希罗 ({@code client/hud/HiroHudRenderer}: 魔女化 above, 死亡回归 below) and 夏目安安
     * ({@code client/hud/NatsumeHudRenderer}: Book Fangs above, hypnosis below; both lift above the hotbar together),
     * and 布袋鬼 the Sack Ghost ({@code client/role/killer/sackghost/SackGhostHud}: the draw above, from stage 3 the
     * realm below; before stage 3 the draw row alone sits in the corner slot, the reserve stays two rows), and Dio
     * ({@code client/role/killer/dio/DioHud}: the Final Carnival above, the time stop below).
     * 绘制两行右下角提示的职业：幽魂（PR #207：下行技能一，上行里世界状态）、卡戎（PR #202，
     * {@code client/ferryman/FerrymanHud}：上行宽恕，下行摆渡；GUI 较窄时两行一同抬升到快捷栏列之上，预留的角落依然空着）、
     * 橘雪莉（PR #206，{@code client/sherry/SherryHud}：上行推演，下行她自己的巨力魔法，布局与抬升同卡戎）
     * 、二阶堂希罗（{@code client/hud/HiroHudRenderer}：上行魔女化，下行死亡回归）与夏目安安
     * （{@code client/hud/NatsumeHudRenderer}：上行书页尖牙，下行催眠；两行一同抬升到快捷栏之上）以及布袋鬼
     * （{@code client/role/killer/sackghost/SackGhostHud}：上行抽取，3 阶段起下行为里世界；3 阶段前只有抽取行占角落位，
     * 仍预留两行），以及迪奥（{@code client/role/killer/dio/DioHud}：上行最后的狂欢，下行时停）。
     */
    private static boolean ownsTwoCornerRows(Identifier roleId) {
        return SpecterRules.ROLE_ID.equals(roleId) || FerrymanRules.ROLE_ID.equals(roleId)
                || SherryRules.ROLE_ID.equals(roleId) || HiroRules.ROLE_ID.equals(roleId)
                || NatsumeRules.ROLE_ID.equals(roleId) || SackGhostRules.ROLE_ID.equals(roleId)
                || DioRules.ROLE_ID.equals(roleId);
    }
}
