package dev.caecorthus.sparkdlc.client.role.neutral.koko;

import dev.caecorthus.sparkdlc.client.SparkDLCClient;
import dev.caecorthus.sparkdlc.client.hud.CachedHudText;
import dev.caecorthus.sparkdlc.client.hud.corner.CornerHudStack;
import dev.caecorthus.sparkdlc.client.role.neutral.koko.live.KokoLiveClientState;
import dev.caecorthus.sparkdlc.client.skill.SecondaryAbilityController;
import dev.caecorthus.sparkdlc.compat.noellesroles.NoellesTaotieSeekerBridge;
import dev.caecorthus.sparkdlc.component.WitchPlayerComponent;
import dev.caecorthus.sparkdlc.role.neutral.koko.KokoComponent;
import dev.caecorthus.sparkdlc.role.neutral.koko.KokoRules;
import dev.caecorthus.sparkdlc.role.neutral.koko.live.KokoLiveGameKind;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.client.WatheClient;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.text.Text;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Draws Koko's owner-only corner rows ({@link KokoStreamHudRules}): traffic, stream, cheered mark, "see everyone",
 * corpse stream, split-screen viewers and Speed III. Display only: it reads the local player's real synced role, her
 * owner-synced {@link KokoComponent} (counted down against the client world clock), her shared mana and the game of her
 * own open stream ({@link KokoLiveClientState}), and never predicts anything; the server alone decides. Called by
 * {@link KokoClient} only on a confirmed SparkDLC server. Role-owned presentation: never the action bar and never the
 * {@code gui.sparkdlc.skills} panel.
 * 绘制可可仅本人可见的角落各行（{@link KokoStreamHudRules}）：流量、直播、应援标记、全员透视、尸体直播、分屏观众与速度 III。
 * 仅用于展示：读取本地玩家同步的真实职业、只同步给本人的 {@link KokoComponent}（依据客户端世界时钟倒数）、共享魔力以及她自己
 * 打开的直播的游戏（{@link KokoLiveClientState}），从不预测任何事；一切只由服务端决定。仅在已确认的 SparkDLC 服务器上由
 * {@link KokoClient} 调用。属于职业自有展示：绝不使用动作栏，也绝不进入 {@code gui.sparkdlc.skills} 面板。
 */
public final class KokoStreamHud {
    // Render-thread caches, one per row slot (see CachedHudText). / 渲染线程缓存，每个行位一个（见 CachedHudText）。
    private static final Map<KokoStreamHudRules.Slot, CachedHudText<KokoStreamHudRules.Line>> CACHES =
            new EnumMap<>(KokoStreamHudRules.Slot.class);

    static {
        for (KokoStreamHudRules.Slot slot : KokoStreamHudRules.Slot.values()) {
            CACHES.put(slot, new CachedHudText<>(KokoStreamHud::text, KokoStreamHudRules.Line::value,
                    KokoStreamHudRules::measuredValue));
        }
    }

    private KokoStreamHud() {
    }

    static void render(DrawContext context) {
        MinecraftClient client = MinecraftClient.getInstance();
        ClientPlayerEntity player = client.player;
        if (player == null || client.world == null) {
            return;
        }
        // Cheapest exit first: every other client leaves at the real-role check (getRole stays raw).
        // 先做开销最小的判断：其他所有客户端都在真实职业检查处返回（getRole 始终是真实身份）。
        GameWorldComponent game = GameWorldComponent.KEY.get(client.world);
        boolean koko = KokoRules.isKoko(game.getRole(player));
        if (!koko) {
            return;
        }
        // HudRenderCallback fires even with F1, unlike Wathe's own HUD layer; follow Wathe's train HUD.
        // HudRenderCallback 在 F1 下仍会触发，与 Wathe 自身 HUD 层不同；跟随 Wathe 列车 HUD 的显示状态。
        boolean trainHudActive = WatheClient.trainComponent != null && WatheClient.trainComponent.hasHud();
        boolean gameActive = game.getGameStatus() == GameWorldComponent.GameStatus.ACTIVE;
        if (!KokoStreamHudRules.showsHud(client.options.hudHidden, gameActive, game.getFade(), trainHudActive, koko,
                GameFunctions.isPlayerPlayingAndAlive(player), NoellesTaotieSeekerBridge.isSwallowed(player))) {
            return;
        }
        KokoComponent state = KokoComponent.KEY.get(player);
        long now = client.world.getTime();
        WitchPlayerComponent witch = WitchPlayerComponent.KEY.get(player);
        // The round roster is synced, so these are the server's thresholds. / 本局名单已同步，因此与服务端的阈值一致。
        int players = game.getAllPlayers().size();
        KokoLiveGameKind liveKind = state.isLive() ? KokoLiveClientState.ownKind() : null;
        List<KokoStreamHudRules.Line> lines = KokoStreamHudRules.lines(new KokoStreamHudRules.State(
                state.traffic(), KokoRules.winTraffic(players), state.winReached(), KokoRules.speedTraffic(players),
                state.isLive(),
                liveKind == null ? null : liveKind.translationKey(), state.cooldownRemaining(now),
                witch.hasManaSystem(), witch.getMana(), state.cheered(), state.instinctAllRemaining(now),
                state.corpseCooldownRemaining(now), state.splitScreenHolders().size(), state.speedUnlocked(),
                state.speedOn()));
        // The corner row may be taken by the shared witch skill line (defensive: Koko has no witch skill id) or by the
        // Saint's Karma line, which any killer of the Saint can carry.
        // 右下角这一行可能被共享魔女技能行占用（防御性处理：可可没有魔女技能 id），或被圣徒业报行占用（任何击杀
        // 圣徒的人都可能带有）。
        boolean sharedLineOccupied = witch.getActiveSkillId() != null || witch.getSaintState().karmaCooldownTicks() > 0;
        TextRenderer renderer = client.textRenderer;
        int measured = 0;
        for (KokoStreamHudRules.Line line : lines) {
            CachedHudText<KokoStreamHudRules.Line> cache = CACHES.get(line.slot());
            cache.update(line, keyText(line.keyHint()), renderer);
            measured = Math.max(measured, cache.measuredWidth());
        }
        int width = context.getScaledWindowWidth();
        int bottomY = KokoStreamHudRules.bottomRowY(width, context.getScaledWindowHeight(), measured,
                renderer.fontHeight, sharedLineOccupied);
        for (int index = 0; index < lines.size(); index++) {
            KokoStreamHudRules.Line line = lines.get(index);
            CachedHudText<KokoStreamHudRules.Line> cache = CACHES.get(line.slot());
            context.drawTextWithShadow(renderer, cache.text(), KokoStreamHudRules.rowX(width, cache.width()),
                    KokoStreamHudRules.rowY(bottomY, lines.size() - 1 - index, renderer.fontHeight), line.color());
        }
        if (!lines.isEmpty()) {
            // Skill zone of the bottom-right HUD stack: the first line is the highest row.
            // 右下角 HUD 堆叠的技能区：第一行位于最上方。
            CornerHudStack.reportSkill(context, KokoStreamHudRules.rowY(bottomY, lines.size() - 1,
                    renderer.fontHeight));
        }
    }

    private static Text keyText(KokoStreamHudRules.KeyHint hint) {
        return switch (hint) {
            case ABILITY -> SparkDLCClient.abilityKeyText();
            case ROLE_SKILL_2 -> SecondaryAbilityController.secondaryKeyText();
            case NONE -> null;
        };
    }

    private static Text text(KokoStreamHudRules.Line line, int value, Text keyText) {
        return switch (line.argument()) {
            case NONE -> Text.translatable(line.key());
            case KEY -> Text.translatable(line.key(), keyText);
            case TRAFFIC -> Text.translatable(line.key(), value, line.goal());
            case GAME -> Text.translatable(line.key(), Text.translatable(line.gameKey()));
            default -> Text.translatable(line.key(), value);
        };
    }
}
