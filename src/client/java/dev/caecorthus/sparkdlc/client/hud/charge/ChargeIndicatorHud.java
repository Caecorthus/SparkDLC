package dev.caecorthus.sparkdlc.client.hud.charge;

import dev.caecorthus.sparkdlc.client.hud.charge.ChargeItems.Kind;
import dev.caecorthus.sparkdlc.client.config.SparkDlcClientSettings;
import dev.caecorthus.sparkdlc.client.item.blade.BladeClientRules;
import dev.caecorthus.sparkdlc.client.item.blade.BladeStanceClient;
import dev.caecorthus.sparkdlc.config.ChargeIndicatorStyle;
import dev.caecorthus.sparkdlc.item.blade.BladeStance;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.client.WatheClient;
import dev.doctor4t.wathe.game.GameFunctions;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Identifier;

/**
 * One charge indicator for every weapon that has to be wound up: it fills while the weapon is raised and turns bright
 * on the first tick a release will count. Nothing in Wathe shows this today — its knife glyph under the crosshair is a
 * cooldown gauge and simply reads full during the raise.
 * 所有需要蓄力的武器共用的一个蓄力指示：举起武器时逐渐填充，在松手开始有效的第一刻变亮。Wathe 目前没有任何东西显示这一点——
 * 它准星下的刀图标是冷却仪表，举刀期间只是一直读满。
 *
 * <p>It is drawn only while a listed weapon is actually being raised, so it never sits on the screen between uses,
 * and only where Wathe's own round HUD is showing.
 * 只在清单上的武器确实被举起时绘制，因此两次使用之间不会停留在屏幕上；并且只在 Wathe 自身的对局 HUD 显示时绘制。</p>
 *
 * <p>Body-health mode adds one reading on the same gauge, in the same style and place: while the main-hand blade is
 * raised in its stance ({@code client.item.blade.BladeStanceClient}) the gauge is bright, as it is when a charge is
 * ready, and drains with the time the stance has left, whether or not the use key is still held. Sharpening fills it,
 * the stance empties it. A listed weapon that is wound up in the other hand meanwhile has the gauge for as long as it
 * is held ({@code BladeClientRules.gaugeShowsStance}). With health mode off no blade is ever raised and this branch is
 * never taken.
 * 部位血量模式在同一个仪表上以相同的样式与位置增加一种读数：主手的刀处于举刀架势时
 * （{@code client.item.blade.BladeStanceClient}），仪表为亮色——与蓄力就绪时相同——并随架势剩余时间逐渐排空，无论是否仍按着
 * 使用键。磨刀把它填满，架势把它排空。其间另一只手若在为清单上的武器蓄力，按住期间仪表归那件武器
 * （{@code BladeClientRules.gaugeShowsStance}）。血量模式关闭时不会有任何刀被举起，这一分支永远不会进入。</p>
 */
public final class ChargeIndicatorHud {
    /** NoellesRoles' Scavenger stabs on the click itself and never winds the knife up. NoellesRoles 的清道夫点击即出刀，从不蓄力。 */
    private static final Identifier SCAVENGER = Identifier.of("noellesroles", "scavenger");

    private ChargeIndicatorHud() {
    }

    public static void register() {
        HudRenderCallback.EVENT.register(ChargeIndicatorHud::render);
    }

    private static void render(DrawContext context, RenderTickCounter tickCounter) {
        ChargeIndicatorStyle style = SparkDlcClientSettings.chargeIndicatorStyle();
        if (style == ChargeIndicatorStyle.OFF) {
            return;
        }
        MinecraftClient client = MinecraftClient.getInstance();
        ClientPlayerEntity player = client.player;
        if (player == null) {
            return;
        }
        // A raised blade shows its stance instead of a charge, also when the use key holds it up (the stance does not
        // need the key, and a Close Quarters holder may raise the knife again inside it). In either hand: the off
        // hand's blade when only it holds one (owner 2026-12-01).
        // 举起的刀显示的是架势而非蓄力，使用键把它举着时也是如此（架势不需要按键，狭路相逢的持有者还可以在架势中再次举刀）。
        // 任一只手皆可：只有副手持刀时即副手的刀（所有者 2026-12-01）。
        ItemStack raisedBlade = BladeStanceClient.raisedBlade(player);
        // Cheapest exit first: on almost every frame nothing is being used. 先做开销最小的判断：绝大多数帧里并没有在使用物品。
        if (raisedBlade.isEmpty() && !player.isUsingItem()) {
            return;
        }
        // The other hand may be winding up a weapon of its own under a raised blade (a shuriken, an M67 or a throwing
        // axe: their use takes either hand, and the raised blade refuses its own use key, so vanilla goes on to the
        // other hand). The gauge then reads that charge, not the stance.
        // 刀举起时，另一只手可能正在为自己的武器蓄力（手里剑、M67 或飞斧：它们的使用不限手，而举起的刀会拒绝自己的使用键，
        // 于是原版转而尝试另一只手）。此时仪表读取的是那次蓄力，而不是架势。
        ItemStack active = player.isUsingItem() ? player.getActiveItem() : ItemStack.EMPTY;
        Kind activeKind = active.isEmpty() ? null : ChargeItems.kindOf(active.getItem());
        boolean raised = BladeClientRules.gaugeShowsStance(!raisedBlade.isEmpty(),
                player.isUsingItem() && player.getActiveHand() != BladeStance.bladeHand(player), activeKind != null);
        ItemStack stack = raised ? raisedBlade : active;
        Kind kind = raised ? null : activeKind;
        if (!raised && kind == null) {
            return;
        }
        // HudRenderCallback fires even with F1, unlike Wathe's own HUD layer; follow Wathe's train HUD, and keep out
        // of third person, where Wathe draws no crosshair to hang the indicator on.
        // HudRenderCallback 在 F1 下仍会触发，与 Wathe 自身 HUD 层不同；跟随 Wathe 列车 HUD 的显示状态，并且不在第三人称下
        // 绘制——那时 Wathe 不画准星，指示无处可依。
        if (client.options.hudHidden || !client.options.getPerspective().isFirstPerson()
                || WatheClient.trainComponent == null || !WatheClient.trainComponent.hasHud()
                || !GameFunctions.isPlayerPlayingAndAlive(player)) {
            return;
        }
        if (!raised && (kind == Kind.KNIFE || kind == Kind.THROWING_KNIFE) && isScavenger(player)) {
            return;
        }
        // A forced-melee lock throws the release away, and the trait HUD already puts its own mark under the crosshair.
        // 强制近战锁定会作废这次松手，而词条 HUD 已经在准星下画了自己的标记。
        if (TraitCharge.meleeLocked(player, stack)) {
            return;
        }
        if (raised) {
            ChargeIndicatorRenderer.draw(context, style, new ChargeMeter.Reading(
                    BladeStanceClient.stanceFill(player, tickCounter.getTickDelta(false)), true));
            return;
        }
        ChargeIndicatorRenderer.draw(context, style, ChargeMeter.read(player.getItemUseTime(),
                tickCounter.getTickDelta(false), ChargeItems.window(kind, player, stack)));
    }

    private static boolean isScavenger(ClientPlayerEntity player) {
        Role role = GameWorldComponent.KEY.maybeGet(player.getWorld()).map(game -> game.getRole(player)).orElse(null);
        return role != null && SCAVENGER.equals(role.identifier());
    }
}
