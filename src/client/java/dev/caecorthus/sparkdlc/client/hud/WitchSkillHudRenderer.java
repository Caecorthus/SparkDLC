package dev.caecorthus.sparkdlc.client.hud;

import dev.caecorthus.sparkdlc.role.killer.dream.DreamRole;

import dev.caecorthus.sparkdlc.skill.api.WitchSkillDefinition;
import dev.caecorthus.sparkdlc.skill.api.WitchSkillRegistry;
import dev.caecorthus.sparkdlc.client.SparkDLCClient;
import dev.caecorthus.sparkdlc.client.role.civilian.apprentice.ApprenticeClientPresentation;
import dev.caecorthus.sparkdlc.client.role.civilian.emma.EmmaClientModule;
import dev.caecorthus.sparkdlc.client.gui.OwnerInventoryPresenter;
import dev.caecorthus.sparkdlc.client.hud.corner.CornerHudStack;
import dev.caecorthus.sparkdlc.client.role.civilian.judge.JudgeClientModule;
import dev.caecorthus.sparkdlc.client.role.civilian.judge.JudgeHudRenderer;
import dev.caecorthus.sparkdlc.client.text.WitchSkillClientTexts;
import dev.caecorthus.sparkdlc.client.role.killer.witchmaiden.MiniWitherClient;
import dev.caecorthus.sparkdlc.component.WitchPlayerComponent;
import dev.caecorthus.sparkdlc.client.role.witch.grandwitch.GrandWitchClientPresentation;
import dev.caecorthus.sparkdlc.role.witch.grandwitch.GrandWitchRules;
import dev.caecorthus.sparkdlc.role.neutral.murderouswitch.deathray.MurderousWitchDeathRayRules;
import dev.caecorthus.sparkdlc.role.civilian.piggod.PigGodRules;
import dev.caecorthus.sparkdlc.role.civilian.prophet.ProphetPlayerComponent;
import dev.caecorthus.sparkdlc.role.civilian.prophet.ProphetRules;
import dev.caecorthus.sparkdlc.role.killer.witchmaiden.FocusedFootstepsRules;
import dev.caecorthus.sparkdlc.skill.WitchSkillHudRules;
import dev.caecorthus.sparkdlc.util.TickTime;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

/**
 * Renders the active witch skill status in the same bottom-right area as wathe role abilities.
 * 在右下角显示魔女主动技能状态，位置和 wathe / NoellesRoles 的技能提示保持一致。
 */
public final class WitchSkillHudRenderer {
    private static final int RIGHT_PADDING = 5;
    private static final int BOTTOM_PADDING = 5;
    private static final int LINE_GAP = 2;

    private WitchSkillHudRenderer() {
    }

    public static void render(DrawContext context, ClientPlayerEntity player) {
        if (!GameFunctions.isPlayerPlayingAndAlive(player)) {
            return;
        }

        if (EmmaClientModule.isEmma(player)) {
            EmmaClientModule.renderHud(context, player);
            return;
        }
        // The Judge has no WitchSkillDefinition (its key opens a selector), so it draws its own line in this slot.
        // 法官没有 WitchSkillDefinition（按键打开选择界面），因此在此位置绘制其自有技能行。
        if (JudgeClientModule.ownsHud(player)) {
            JudgeHudRenderer.render(context, player);
            return;
        }
        // While the owner inventory card lays out the whole skill section it shows these same states (last frame's
        // state; the HUD draws before the screen), so the bottom-right lines would only duplicate it and, for the
        // Grand Witch's four lines, draw under the card and poke out around it. Emma's HUD above is never hidden.
        // 背包卡片完整显示技能分节时已包含相同状态（取上一帧状态，HUD 先于界面绘制），右下角文字只会重复，且大魔女的四行会压在卡片下方
        // 并从四周露出，因此跳过；上方艾玛的 HUD 从不隐藏。
        if (OwnerInventoryPresenter.showsSkillSection(MinecraftClient.getInstance().currentScreen)) {
            return;
        }
        if (GrandWitchClientPresentation.isGrandWitch(player)) {
            GrandWitchClientPresentation.renderHud(context, MinecraftClient.getInstance().textRenderer, player);
            return;
        }
        WitchPlayerComponent component = WitchPlayerComponent.KEY.get(player);
        Identifier skillId = component.getActiveSkillId();
        TextRenderer renderer = MinecraftClient.getInstance().textRenderer;
        int y = context.getScaledWindowHeight() - BOTTOM_PADDING - renderer.fontHeight;
        boolean hasSkillLine = skillId != null && !FocusedFootstepsRules.SKILL_ID.equals(skillId);
        renderProphetSenseLine(context, renderer, player, hasSkillLine ? y - renderer.fontHeight - LINE_GAP : y);
        if (skillId == null) {
            return;
        }
        if (FocusedFootstepsRules.SKILL_ID.equals(skillId)) {
            // Focused Footsteps keeps its avatar countdown; this slot shows the Mini Wither (key 2) instead.
            // 聚焦步伐仍使用头像倒计时；此位置改为显示小凋灵（技能键 2）。
            MiniWitherClient.renderHud(context, renderer, player, context.getScaledWindowWidth() - RIGHT_PADDING, y);
            return;
        }
        // The Apprentice's Purify line sits where the Prophet's sense line would; the two roles never overlap.
        // 预备魔女的净化行位于先知感知行的位置；两种职业不会同时出现。
        if (ApprenticeClientPresentation.isApprenticeSkill(skillId)) {
            Text purify = ApprenticeClientPresentation.purifyLine(player);
            context.drawTextWithShadow(renderer, purify,
                    context.getScaledWindowWidth() - RIGHT_PADDING - renderer.getWidth(purify),
                    y - renderer.fontHeight - LINE_GAP, ApprenticeClientPresentation.PURIFY_COLOR);
            CornerHudStack.reportSkill(context, y - renderer.fontHeight - LINE_GAP);
        }

        int balance = PlayerShopComponent.KEY.get(player).getBalance();
        Text line = stateText(player, component, skillId, balance);
        int x = context.getScaledWindowWidth() - RIGHT_PADDING - renderer.getWidth(line);
        context.drawTextWithShadow(renderer, line, x, y, WitchSkillClientTexts.color(skillId));
        // Skill zone of the bottom-right HUD stack. / 右下角 HUD 堆叠的技能区。
        CornerHudStack.reportSkill(context, y);
    }

    /**
     * Draws the passive Death Sense countdown just above the skill line. The owner-only component is cleared by the
     * server whenever its holder is not a Prophet, so its running flag is the only gate needed.
     * 在技能行上方绘制被动死亡感知倒计时。服务端会在持有者不是先知时清空这个仅所有者组件，因此只需检查其运行标记。
     */
    private static void renderProphetSenseLine(DrawContext context, TextRenderer renderer, ClientPlayerEntity player, int y) {
        ProphetPlayerComponent prophet = ProphetPlayerComponent.KEY.get(player);
        if (!prophet.isSenseRunning()) {
            return;
        }
        // Below 20 TPS the client countdown can reach zero before the server pulse; show "imminent", never "0s".
        // 服务端低于 20 TPS 时客户端倒计时可能先归零；此时显示“即将发动”，而不是“0 秒”。
        int senseSeconds = TickTime.ceilSecondsUnclamped(prophet.senseRemainingTicks());
        Text line = senseSeconds > 0
                ? Text.translatable("hud.sparkdlc.prophet.sense.countdown", senseSeconds)
                : Text.translatable("hud.sparkdlc.prophet.sense.imminent");
        int x = context.getScaledWindowWidth() - RIGHT_PADDING - renderer.getWidth(line);
        context.drawTextWithShadow(renderer, line, x, y, ProphetRules.CORPSE_HIGHLIGHT_COLOR);
        CornerHudStack.reportSkill(context, y);
    }

    private static Text stateText(ClientPlayerEntity player, WitchPlayerComponent component, Identifier skillId, int balance) {
        int activeTicks = component.getActiveSkillWindowTicks();
        Text forfeited = ApprenticeClientPresentation.forfeitedLine(player, skillId);
        if (forfeited != null && activeTicks <= 0) {
            return forfeited;
        }
        if (activeTicks > 0) {
            if (MurderousWitchDeathRayRules.isDeathRaySkill(skillId) && component.hasActiveDeathRay()) {
                return Text.translatable(
                        "hud.sparkdlc.skill.death_ray.active",
                        WitchSkillClientTexts.name(skillId),
                        TickTime.ceilSecondsUnclamped(component.getDeathRayTicks()),
                        component.getDeathRayCharges()
                );
            }
            return Text.translatable(
                    "hud.sparkdlc.skill.active",
                    WitchSkillClientTexts.name(skillId),
                    TickTime.ceilSecondsUnclamped(activeTicks)
            );
        }
        if (WitchSkillHudRules.shouldShowCeremonialSwordTaskUnlock(
                skillId,
                component.getGrandWitchCeremonialSwordTasks(),
                activeTicks,
                component.getCooldownTicks()
        )) {
            return Text.translatable(
                    "hud.sparkdlc.skill.ceremonial_sword.locked",
                    component.getGrandWitchCeremonialSwordTasks(),
                    GrandWitchRules.CEREMONIAL_SWORD_UNLOCK_TASKS
            );
        }
        if (component.getCooldownTicks() > 0) {
            return Text.translatable(
                    "hud.sparkdlc.skill.cooldown",
                    WitchSkillClientTexts.name(skillId),
                    TickTime.ceilSecondsUnclamped(component.getCooldownTicks())
            );
        }
        WitchSkillDefinition skill = WitchSkillRegistry.get(skillId);
        int manaCost = skill == null ? 0 : skill.manaCost();
        if (WitchSkillHudRules.shouldShowManaRequirement(
                skillId,
                component.getMana(),
                manaCost,
                activeTicks,
                component.getCooldownTicks(),
                component.getGrandWitchCeremonialSwordTasks()
        )) {
            return Text.translatable(
                    "hud.sparkdlc.skill.not_enough_mana",
                    manaCost
            );
        }
        if (WitchSkillHudRules.shouldShowPigChaseCoinRequirement(
                skillId,
                balance,
                activeTicks,
                component.getCooldownTicks()
        )) {
            return Text.translatable(
                    "hud.sparkdlc.skill.pig_chase.not_enough_money",
                    PigGodRules.COIN_COST
            );
        }
        if (WitchSkillHudRules.shouldShowProphetCoinCost(
                skillId,
                activeTicks,
                component.getCooldownTicks()
        )) {
            return Text.translatable(
                    "hud.sparkdlc.skill.prophecy.coin_cost",
                    ProphetRules.PROPHECY_COIN_COST
            );
        }
        if (DreamRole.BREW.equals(skillId) && balance < DreamRole.BREW_COST) {
            return Text.translatable("hud.sparkdlc.dream.brew_shortfall", DreamRole.BREW_COST);
        }
        Text apprenticeReady = ApprenticeClientPresentation.readyLine(player, skillId);
        if (apprenticeReady != null) {
            return apprenticeReady;
        }
        return Text.translatable(
                "hud.sparkdlc.skill.ready",
                WitchSkillClientTexts.name(skillId),
                SparkDLCClient.abilityKeyText()
        );
    }
}
