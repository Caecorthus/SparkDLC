package dev.caecorthus.sparkdlc.client.item.apprenticewand;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.client.hud.corner.CornerHudStack;
import dev.caecorthus.sparkdlc.client.role.civilian.controlexpert.ControlExpertStunClient;
import dev.caecorthus.sparkdlc.item.apprenticewand.ApprenticeWandState;
import dev.caecorthus.sparkdlc.item.apprenticewand.ApprenticeWandSwitchC2SPayload;
import dev.caecorthus.sparkdlc.item.apprenticewand.ApprenticeWands;
import dev.caecorthus.sparkdlc.item.handcuffs.Handcuffs;
import dev.caecorthus.sparkdlc.net.version.SparkDlcServerConnection;
import dev.caecorthus.sparkdlc.role.killer.partyanimal.PartygoerCarry;
import dev.doctor4t.wathe.game.GameFunctions;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.item.ItemStack;
import org.agmas.noellesroles.client.NoellesrolesClient;

/**
 * Client half of the Apprentice Wand: its bottom-right HUD ({@link ApprenticeWandHud}) and the spell switch on Role
 * Skill 1, the shared ability key ({@code key.noellesroles.ability}, G by default; owner 2026-12-08). Neither reads the
 * holder's role. The charge ring is the {@code APPRENTICE_WAND} entry of {@code client.hud.charge.ChargeItems}.
 * 见习法杖的客户端部分：右下角 HUD（{@link ApprenticeWandHud}）与“职业技能 1”（共享技能键 {@code key.noellesroles.ability}，
 * 默认 G；所有者 2026-12-08）上的法术切换。两者都不读取持有者的职业。蓄力环是 {@code client.hud.charge.ChargeItems} 中的
 * {@code APPRENTICE_WAND} 条目。
 */
public final class ApprenticeWandClient {
    private static boolean registered;
    /** Set while the press that switched is still held, so key repeat does not keep cycling. / 防止按住时连续切换。 */
    private static boolean switchLatched;

    private ApprenticeWandClient() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        // The wand's block is an equipment row of the bottom-right HUD portal (above every skill line).
        // 法杖信息块是右下角 HUD 接口装备区中的一行（位于所有技能行之上）。
        CornerHudStack.register(SparkDLC.id("apprentice_wand"), CornerHudStack.Zone.EQUIPMENT, 20,
                ApprenticeWandHud::render);
    }

    /**
     * Whether the wand owns {@code key} right now: it is NoellesRoles' shared ability key, and the local player, on a
     * confirmed SparkDLC server, is a living participant holding a wand in the MAIN hand, neither stunned by the
     * Control Expert nor carried by the Partygoer (both lock that key anyway), not cuffed (cuffed hands switch no
     * spell, and the key stays the role's), and the server takes the switch payload.
     * While it does, {@code ApprenticeWandAbilityKeyMixin} hides the key from every reader (NoellesRoles' own ability
     * tick, the mod's role chain behind {@code AbilityKeyBridge}, the hold-to-use roles), whatever the holder's role.
     * 当前法杖是否占用 {@code key}：它是 NoellesRoles 的共享技能键，且本地玩家在已确认的 SparkDLC 服务端上，是主手持法杖的
     * 存活参与者，未被控场专家眩晕、未被派对客扛着（两者本就锁住该键），未被铐住（被铐的双手不能切换法术，该键仍归职业），
     * 服务端也接收切换数据包。占用期间
     * {@code ApprenticeWandAbilityKeyMixin} 对所有读取方（NoellesRoles 自身的技能 tick、{@code AbilityKeyBridge} 之后的本模组
     * 职业分支、按住型职业）隐藏该键，与持有者的职业无关。
     */
    public static boolean ownsAbilityKey(KeyBinding key) {
        if (key == null || key != NoellesrolesClient.abilityBind || !SparkDlcServerConnection.isConfirmedServer()) {
            return false;
        }
        MinecraftClient client = MinecraftClient.getInstance();
        ClientPlayerEntity player = client.player;
        if (player == null || client.world == null) {
            return false;
        }
        boolean owns = ApprenticeWands.isWand(player.getMainHandStack())
                && GameFunctions.isPlayerPlayingAndAlive(player)
                && !ControlExpertStunClient.blocksKey(key)
                && !PartygoerCarry.isCarried(player)
                && !Handcuffs.isCuffed(player)
                && ClientPlayNetworking.canSend(ApprenticeWandSwitchC2SPayload.ID);
        if (!owns) {
            // A hold that ended while the wand did not own the key must not swallow the next press.
            // 法杖未占用该键时结束的按住，不能吞掉下一次按下。
            switchLatched = false;
        }
        return owns;
    }

    /**
     * One read of the owned ability key: a queued press switches the wand to its next unlocked spell, once per
     * physical press (key repeat while held is dropped). The switch is predicted on the held stack, as the Dying Watch
     * predicts its mode, and sent to the server, which re-checks the main-hand wand and answers with the action-bar
     * line.
     * 对被占用技能键的一次读取：排队中的按下把法杖切换到下一个已解锁法术，每次物理按下只切换一次（按住时的重复按下被丢弃）。
     * 切换先在手中物品上预测（与濒死怀表预测模式相同），再发给服务端；服务端重新检查主手法杖，并以动作栏提示作答。
     *
     * @param queuedPress whether the key had presses queued / 该键是否有排队的按下
     * @param held        whether the key is physically held now / 该键当前是否被实际按住
     */
    public static void onAbilityKey(boolean queuedPress, boolean held) {
        if (queuedPress && !switchLatched) {
            switchSpell();
        }
        switchLatched = held;
    }

    private static void switchSpell() {
        ClientPlayerEntity player = MinecraftClient.getInstance().player;
        if (player == null) {
            return;
        }
        ItemStack wand = player.getMainHandStack();
        ApprenticeWandState state = ApprenticeWands.state(wand);
        ApprenticeWandState next = state.cycle();
        if (next != state) {
            ApprenticeWands.setState(wand, next);
        }
        ClientPlayNetworking.send(new ApprenticeWandSwitchC2SPayload());
    }
}
