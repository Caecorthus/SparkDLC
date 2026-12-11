package dev.caecorthus.sparkdlc.client.hud;

import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.caecorthus.sparkdlc.skill.api.SparkRoleApi;
import dev.caecorthus.sparkdlc.client.hud.corner.CornerHudStack;
import dev.caecorthus.sparkdlc.client.health.BodyHealthHud;
import dev.caecorthus.sparkdlc.client.health.spectator.SpectatorHealthHud;
import dev.caecorthus.sparkdlc.client.role.killer.blackraven.BlackRavenHudRenderer;
import dev.caecorthus.sparkdlc.client.role.killer.commander.CommanderClient;
import dev.caecorthus.sparkdlc.client.role.witch.curser.CurserHudRenderer;
import dev.caecorthus.sparkdlc.client.role.witch.curser.CurserHudRules;
import dev.caecorthus.sparkdlc.client.role.civilian.guardianangel.GuardianAngelHudRenderer;
import dev.caecorthus.sparkdlc.client.role.killer.kidnapper.KidnapperControlledHudRenderer;
import dev.caecorthus.sparkdlc.client.role.killer.magician.MagicianStatusHudRenderer;
import dev.caecorthus.sparkdlc.client.role.civilian.planner.PlannerHud;
import dev.caecorthus.sparkdlc.client.render.WraithClientState;
import dev.caecorthus.sparkdlc.client.role.killer.saboteur.SaboteurHudRenderer;
import dev.caecorthus.sparkdlc.client.role.killer.sackghost.SackGhostHud;
import dev.caecorthus.sparkdlc.client.role.killer.saboteur.SaboteurHudRules;
import dev.caecorthus.sparkdlc.client.role.civilian.vendetta.VendettaClientPresentation;
import dev.caecorthus.sparkdlc.client.role.civilian.vendetta.VendettaHudRenderer;
import dev.caecorthus.sparkdlc.component.WitchPlayerComponent;
import dev.caecorthus.sparkdlc.net.version.SparkDlcServerConnection;
import dev.caecorthus.sparkdlc.role.civilian.guardianangel.GuardianAngelRules;
import dev.caecorthus.sparkdlc.role.civilian.saint.SaintHudLayoutRules;
import dev.caecorthus.sparkdlc.role.civilian.saint.SaintRules;
import dev.caecorthus.sparkdlc.role.civilian.savior.SaviorRules;
import dev.caecorthus.sparkdlc.role.killer.saboteur.SaboteurRole;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.client.WatheClient;
import dev.doctor4t.wathe.game.GameFunctions;
import java.util.List;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.hud.InGameHud;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

/**
 * The role HUD panels behind the two {@code InGameHud} TAIL seams, as two hard-coded ordered layer lists. The order is
 * the former per-role mixins' order in {@code sparkdlc.client.mixins.json}: they shared one config and priority 1000,
 * so Mixin applied, and therefore ran, their TAIL injects in declaration order. Each layer keeps its former mixin's gate
 * verbatim and reads the player itself; there is no shared preamble, so layers that never checked the confirmed server
 * (Vendetta, Kidnapper, Magician) still do not. No layer is wrapped: a throwing layer aborts the rest of the frame, as
 * a throwing inject did. {@code InGameHud.render} TAIL still runs under F1, so every {@link #renderTail} text layer
 * returns on vanilla {@code options.hudHidden} itself, like the {@code HudRenderCallback} corner lines; only the
 * Kidnapper control screen keeps drawing, because its black fill is the drug's blindness, not HUD text.
 * 两个 {@code InGameHud} TAIL 接口背后的职业 HUD 面板，以两份写死的有序层列表组织。顺序即原各职业 mixin 在
 * {@code sparkdlc.client.mixins.json} 中的声明顺序：它们同属一个配置且优先级均为 1000，Mixin 按声明顺序应用并执行
 * 这些 TAIL 注入。每层逐字保留原 mixin 的门槛并自行读取玩家；没有共享前置判定，因此原本不检查已确认服务器的层
 * （仇杀客、绑匪、魔术师）仍不检查。各层不做异常包裹：某层抛出异常时与原注入一样中止本帧其余绘制。
 * {@code InGameHud.render} TAIL 在 F1 下仍会执行，因此 {@link #renderTail} 的每个文字层都自行在原版
 * {@code options.hudHidden} 时返回，与 {@code HudRenderCallback} 的角落行一致；只有迷药控制画面继续绘制，因为它的
 * 黑屏是迷药造成的失明效果，不是 HUD 文字。
 */
public final class RoleHudDispatcher {
    private RoleHudDispatcher() {
    }

    /**
     * Layers at {@code InGameHud.render} TAIL, in the former JSON order. The seam runs under F1; each text layer hides
     * itself through {@link #hiddenByF1()}, the Kidnapper control screen does not.
     * {@code InGameHud.render} TAIL 处的各层，按原 JSON 顺序。该接缝在 F1 下仍会执行；各文字层通过
     * {@link #hiddenByF1()} 自行隐藏，迷药控制画面不隐藏。
     */
    public static void renderTail(InGameHud hud, DrawContext context) {
        renderCurser(context);
        renderGuardianAngel(context);
        renderOrthopedist(context);
        renderSavior(context);
        renderPlanner(context);
        renderSaint(hud, context);
        renderVendetta(context);
        renderKidnapperControlled(context);
        renderNatsume(context);
        renderSaboteur(context);
        CommanderClient.renderHud(context);
        // 布袋鬼 the Sack Ghost (2026-12-09), appended last: its own corner rows, status panel and gun warning (hidden on
        // F1 by its rules) and the Veil art's black hands over a victim's screen (kept under F1, like the Kidnapper
        // control screen: it is the art's blindness, not HUD text).
        // 布袋鬼（2026-12-09），追加在最后：它自己的角落两行、状态面板与枪械警示（由其规则在 F1 时隐藏），以及鬼遮眼诡物盖在
        // 受害者画面上的黑手（F1 下保留，与迷药控制画面一样：它是诡物造成的失明，不是 HUD 文字）。
        SackGhostHud.render(context);
    }

    /**
     * Layers at {@code InGameHud.renderMainHud} TAIL (hidden with F1), in the former JSON order; the body health
     * figure and then the spectator health HUD are newer layers appended after them.
     * {@code InGameHud.renderMainHud} TAIL 处的各层（F1 时隐藏），按原 JSON 顺序；身体健康示意图与其后的旁观者血量 HUD 是之后
     * 追加在末尾的新层。
     */
    public static void renderMainHudTail(DrawContext context) {
        renderWitchMana(context);
        renderWitchSkill(context);
        renderMagician(context);
        renderBlackRaven(context);
        renderBodyHealth(context);
        renderSpectatorHealth(context);
    }

    /**
     * F1 (vanilla {@code options.hudHidden}): the text layers of {@link #renderTail} return on it, since that seam
     * still runs under F1 while vanilla and Wathe hide their HUD.
     * F1（原版 {@code options.hudHidden}）：{@link #renderTail} 的文字层在此时返回，因为该接缝在 F1 下仍会执行，而原版与
     * Wathe 的 HUD 均已隐藏。
     */
    private static boolean hiddenByF1() {
        return MinecraftClient.getInstance().options.hudHidden;
    }

    /** Was CurserHudMixin: the active promoted Curser only. / 原 CurserHudMixin：仅活动中的晋升诅咒师。 */
    private static void renderCurser(DrawContext context) {
        if (hiddenByF1()) {
            return;
        }
        ClientPlayerEntity player = MinecraftClient.getInstance().player;
        if (player != null) {
            boolean exactCurserRole = GameWorldComponent.KEY.get(player.getWorld()).getRole(player)
                    == SparkDlcRoles.curser();
            if (CurserHudRules.shouldRender(
                    SparkDlcServerConnection.isConfirmedServer(),
                    exactCurserRole,
                    WraithClientState.isActive(player),
                    WraithClientState.isPromoted(player)
            )) {
                CurserHudRenderer.render(context, player);
            }
        }
    }

    /**
     * Was GuardianAngelHudMixin: the promoted Guardian Angel's private primary-skill line.
     * 原 GuardianAngelHudMixin：晋升守护天使仅本人可见的主技能提示。
     */
    private static void renderGuardianAngel(DrawContext context) {
        if (hiddenByF1()) {
            return;
        }
        if (!SparkDlcServerConnection.isConfirmedServer()) {
            return;
        }
        ClientPlayerEntity player = MinecraftClient.getInstance().player;
        if (player == null || !SparkRoleApi.isWraithActive(player)) {
            return;
        }
        Role role = GameWorldComponent.KEY.get(player.getWorld()).getRole(player);
        if (GuardianAngelRules.isGuardianAngel(role)) {
            GuardianAngelHudRenderer.render(context, player);
        }
    }

    /** Was OrthopedistHudMixin: the Orthopedist line. / 原 OrthopedistHudMixin：骨科大夫提示。 */
    private static void renderOrthopedist(DrawContext context) {
        if (hiddenByF1()) {
            return;
        }
        if (!SparkDlcServerConnection.isConfirmedServer()) {
            return;
        }
        ClientPlayerEntity player = MinecraftClient.getInstance().player;
        if (player == null || !GameFunctions.isPlayerPlayingAndAlive(player)) {
            return;
        }
        // Widened by the Black Raven acting overlay; getRole stays raw. / 黑羽鸦扮演覆盖层会放宽此判定；getRole 仍为真实身份。
        if (GameWorldComponent.KEY.get(player.getWorld()).isRole(player, SparkDlcRoles.orthopedist())) {
            OrthopedistHudRenderer.render(context, player);
        }
    }

    /**
     * The Savior's G-skill line at the bottom-right in the role color, in the shared corner slot that
     * {@code SaintHudLayoutRules} reserves. This seam still draws under F1, so the layer follows the Dominator and
     * Ragpicker corner lines: hidden with F1 and whenever Wathe's train HUD is.
     * 右下角职业色的救世主 G 技能提示，位于 {@code SaintHudLayoutRules} 预留的共享角落位置。本接缝在 F1 下仍会绘制，因此
     * 该层与支配者、拾荒者角落行一致：F1 或 Wathe 列车 HUD 隐藏时都不绘制。
     */
    private static void renderSavior(DrawContext context) {
        if (!SparkDlcServerConnection.isConfirmedServer()) {
            return;
        }
        MinecraftClient client = MinecraftClient.getInstance();
        ClientPlayerEntity player = client.player;
        if (player == null || client.options.hudHidden
                || WatheClient.trainComponent == null || !WatheClient.trainComponent.hasHud()
                || !GameFunctions.isPlayerPlayingAndAlive(player)) {
            return;
        }
        Role role = GameWorldComponent.KEY.get(player.getWorld()).getRole(player);
        if (SaviorRules.isSavior(role)) {
            SaviorHudRenderer.render(context, player);
        }
    }

    /**
     * 规划大师 Master Planner (PR #219, new layer right after the Savior's corner line): her two owner-only corner rows,
     * the next-task countdown and the recommendation. F1 and the confirmed server here; the raw role, round, fade,
     * train HUD, liveness and swallow gates in {@link PlannerHud}.
     * 规划大师（PR #219，新增层，紧接救世主的角落行之后）：她仅本人可见的两行角落读数，下个任务倒计时与推荐。F1 与已确认
     * 服务器门槛在此；真实职业、回合、淡入、列车 HUD、存活与被吞下门槛在 {@link PlannerHud} 中。
     */
    private static void renderPlanner(DrawContext context) {
        if (hiddenByF1()) {
            return;
        }
        if (!SparkDlcServerConnection.isConfirmedServer()) {
            return;
        }
        ClientPlayerEntity player = MinecraftClient.getInstance().player;
        if (player != null) {
            PlannerHud.render(context, player);
        }
    }

    /**
     * Was SaintHudMixin: Saint and Karma lines stacked above, not in place of, the current role ability HUD. Text is
     * measured and drawn with {@code hud.getTextRenderer()}, the instance the mixin's {@code @Shadow} returned.
     * 原 SaintHudMixin：将圣徒与业障状态叠放在当前职业技能 HUD 上方而非覆盖。文字使用 {@code hud.getTextRenderer()}
     * 测量与绘制，即原 mixin 通过 {@code @Shadow} 取得的同一实例。
     */
    private static void renderSaint(InGameHud hud, DrawContext context) {
        if (hiddenByF1()) {
            return;
        }
        if (!SparkDlcServerConnection.isConfirmedServer()) {
            return;
        }
        ClientPlayerEntity player = MinecraftClient.getInstance().player;
        if (player == null || !GameFunctions.isPlayerPlayingAndAlive(player)) {
            return;
        }

        List<Text> lines = SaintHudRenderer.getHudLines(player);
        if (lines.isEmpty()) {
            return;
        }

        Role role = GameWorldComponent.KEY.get(player.getWorld()).getRole(player);
        Identifier roleId = role == null ? null : role.identifier();
        boolean hasRoleSkill = WitchPlayerComponent.KEY.get(player).getActiveSkillId() != null;
        TextRenderer textRenderer = hud.getTextRenderer();
        int reservedHeight = SaintHudLayoutRules.reservedBottomHeight(
                roleId,
                textRenderer.fontHeight,
                hasRoleSkill
        );
        for (Text line : lines) {
            int lineHeight = textRenderer.getWrappedLinesHeight(line, Integer.MAX_VALUE);
            int drawX = context.getScaledWindowWidth()
                    - textRenderer.getWidth(line)
                    - SaintHudLayoutRules.rightPadding(roleId, hasRoleSkill);
            int drawY = SaintHudLayoutRules.drawY(
                    context.getScaledWindowHeight(),
                    lineHeight,
                    reservedHeight
            );
            context.drawTextWithShadow(textRenderer, line, drawX, drawY, SaintRules.COLOR);
            // Skill zone of the bottom-right HUD stack; each line sits above the last. / 右下角 HUD 堆叠的技能区；逐行上叠。
            CornerHudStack.reportSkill(context, drawY);
            reservedHeight = context.getScaledWindowHeight() - drawY;
        }
    }

    /**
     * Was VendettaHudMixin: the promoted Vendetta's private reveal timer; {@code hasActiveOwnerState} is the whole gate.
     * 原 VendettaHudMixin：晋升仇杀客仅本人可见的透视计时；{@code hasActiveOwnerState} 即全部门槛。
     */
    private static void renderVendetta(DrawContext context) {
        if (hiddenByF1()) {
            return;
        }
        ClientPlayerEntity player = MinecraftClient.getInstance().player;
        if (VendettaClientPresentation.hasActiveOwnerState(player)) {
            VendettaHudRenderer.render(context, player);
        }
    }

    /**
     * Was KidnapperControlledHudMixin: the drugged controller's screen over the finished HUD; the renderer gates. It is
     * the one layer that ignores F1: the black fill is the drug's blindness, so F1 must not lift it.
     * 原 KidnapperControlledHudMixin：在完整 HUD 绘制结束后覆盖迷药控制者的画面；门槛在渲染器内。这是唯一不理会 F1 的层：
     * 黑屏是迷药造成的失明，F1 不能将其解除。
     */
    private static void renderKidnapperControlled(DrawContext context) {
        ClientPlayerEntity player = MinecraftClient.getInstance().player;
        if (player != null) {
            KidnapperControlledHudRenderer.render(context, player);
        }
    }

    /**
     * 夏目安安's hypnosis readout (PR #194, new layer in the fork's slot, right before the Saboteur): a living, playing
     * local player on a confirmed server; the renderer checks the role.
     * 夏目安安的催眠提示（PR #194，新增层，位于 fork 中的位置，紧挨破坏者之前）：已确认服务器上存活且在局的本地玩家；
     * 职业由渲染器判断。
     */
    private static void renderNatsume(DrawContext context) {
        if (!SparkDlcServerConnection.isConfirmedServer()) {
            return;
        }
        ClientPlayerEntity player = MinecraftClient.getInstance().player;
        if (player != null && GameFunctions.isPlayerPlayingAndAlive(player)) {
            NatsumeHudRenderer.render(context, player);
        }
    }

    /** Was SaboteurHudMixin: the active promoted Saboteur only. / 原 SaboteurHudMixin：仅活动中的升变破坏者。 */
    private static void renderSaboteur(DrawContext context) {
        if (hiddenByF1()) {
            return;
        }
        ClientPlayerEntity player = MinecraftClient.getInstance().player;
        if (player == null) {
            return;
        }
        Role role = GameWorldComponent.KEY.get(player.getWorld()).getRole(player);
        boolean exactSaboteurRole = role != null && SaboteurRole.ID.equals(role.identifier());
        if (SaboteurHudRules.shouldRender(
                SparkDlcServerConnection.isConfirmedServer(),
                exactSaboteurRole,
                WraithClientState.isPromoted(player)
        )) {
            SaboteurHudRenderer.render(context, player);
        }
    }

    /**
     * Was WitchManaHudMixin: the mana row without changing Wathe's money renderer, then the persistent divination
     * snapshot and the reading slip in the same pass.
     * 原 WitchManaHudMixin：追加魔力值且不改动 wathe 的金币渲染器，随后在同一流程绘制持久占卜快照与结果条。
     */
    private static void renderWitchMana(DrawContext context) {
        if (!SparkDlcServerConnection.isConfirmedServer()) {
            return;
        }
        ClientPlayerEntity player = MinecraftClient.getInstance().player;
        if (player != null) {
            WitchManaHudRenderer.render(context, player);
            TarotDivinationHudRenderer.render(context);
            TarotReadingSlipRenderer.render(context);
        }
    }

    /** Was WitchSkillHudMixin: the active skill line. / 原 WitchSkillHudMixin：主动技能提示。 */
    private static void renderWitchSkill(DrawContext context) {
        if (!SparkDlcServerConnection.isConfirmedServer()) {
            return;
        }
        ClientPlayerEntity player = MinecraftClient.getInstance().player;
        if (player != null) {
            WitchSkillHudRenderer.render(context, player);
        }
    }

    /**
     * Was MagicianHudMixin: the Magician status line; only a player check here, the renderer gates the rest.
     * 原 MagicianHudMixin：魔术师状态行；此处只检查玩家，其余门槛在渲染器内。
     */
    private static void renderMagician(DrawContext context) {
        ClientPlayerEntity player = MinecraftClient.getInstance().player;
        if (player != null) {
            MagicianStatusHudRenderer.render(context, player);
        }
    }

    /** Was BlackRavenHudMixin: Black Raven's role-owned mode row. / 原 BlackRavenHudMixin：黑羽鸦角色自有模式行。 */
    private static void renderBlackRaven(DrawContext context) {
        if (!SparkDlcServerConnection.isConfirmedServer()) {
            return;
        }
        ClientPlayerEntity player = MinecraftClient.getInstance().player;
        if (player != null) {
            BlackRavenHudRenderer.render(context, player);
        }
    }

    /**
     * Body health figure (health mode; new layer, appended last): the local player's per-part paper-doll in the
     * top-left corner. Not a role panel; it is a layer here because this is the mod's one main-HUD TAIL seam, so it is
     * hidden with F1 like the rest of the main HUD. Every gate (confirmed server, health mode, round, liveness, train
     * HUD) is {@code BodyHealthHudRules.visible}, which the renderer checks.
     * 身体健康示意图（健康模式；新增层，追加在最后）：左上角显示本地玩家各部位的纸娃娃。它不是职业面板；之所以作为此处的
     * 一层，是因为这是本模组唯一的主 HUD TAIL 接缝，因此与主 HUD 其余部分一样在 F1 时隐藏。全部门槛（已确认服务器、健康
     * 模式、回合、存活、列车 HUD）都在 {@code BodyHealthHudRules.visible} 中，由渲染器检查。
     */
    private static void renderBodyHealth(DrawContext context) {
        BodyHealthHud.render(context);
    }

    /**
     * Spectator health HUD (health mode; new layer, appended after the body health figure): the focus card and the
     * roster of the living for a spectator of a running round. Not a role panel; a layer here for the same reason as
     * the figure (the one main-HUD TAIL seam, hidden with F1). The figure is drawn for living players only and this
     * HUD for spectators only, so the two never show together. Every gate is {@code SpectatorHealthHud.active}.
     * 旁观者血量 HUD（健康模式；新增层，追加在身体健康示意图之后）：为进行中对局的旁观者绘制焦点卡与存活名单。它不是职业面板；
     * 作为此处的一层，原因与示意图相同（唯一的主 HUD TAIL 接缝，F1 时隐藏）。示意图只为存活玩家绘制，本 HUD 只为旁观者绘制，因此
     * 两者从不同时出现。全部门槛在 {@code SpectatorHealthHud.active} 中。
     */
    private static void renderSpectatorHealth(DrawContext context) {
        SpectatorHealthHud.render(context);
    }
}
