package dev.caecorthus.sparkdlc.client.role.killer.natsume;

import dev.caecorthus.sparkdlc.client.skill.SecondaryAbilityHandler;
import dev.caecorthus.sparkdlc.client.skill.SecondaryAbilityRegistry;
import dev.caecorthus.sparkdlc.component.WitchPlayerComponent;
import dev.caecorthus.sparkdlc.net.ConfirmNatsumeTargetC2SPacket;
import dev.caecorthus.sparkdlc.net.UseNatsumeBookFangsC2SPacket;
import dev.caecorthus.sparkdlc.role.killer.natsume.NatsumeComponent;
import dev.caecorthus.sparkdlc.role.killer.natsume.NatsumeRules;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.text.Text;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * 夏目安安 client half. Skill 1, Hypnosis: the ability key casts at once on the player under her crosshair
 * ({@link NatsumeTargeting}), and her inventory's target list ({@link NatsumeInventoryUi}) casts on a clicked player;
 * both send {@link ConfirmNatsumeTargetC2SPacket} with the target UUID only. Skill 2, Book Fangs: the Role Skill 2 key
 * sends the empty {@link UseNatsumeBookFangsC2SPacket}. The client only trims presses its own synced state already
 * refuses (no charge, cooldown, hypnotised, short of mana); the server re-checks every gate and decides. Instinct loss
 * and the HUD garble while hypnotised are mixins ({@code mixin/role/killer/natsume/}) driven by
 * {@link NatsumeClientState}.
 * 夏目安安客户端。技能一（催眠）：技能键立即对准星下的玩家施放（{@link NatsumeTargeting}），背包目标名单
 * （{@link NatsumeInventoryUi}）对点击的玩家施放；两者都只携带目标 UUID 发送 {@link ConfirmNatsumeTargetC2SPacket}。技能二
 * （书页尖牙）：职业技能 2 键发送空的 {@link UseNatsumeBookFangsC2SPacket}。客户端只过滤其自身同步状态已会被拒绝的按键（无次数、
 * 冷却中、被催眠、魔力不足）；所有门槛都由服务端重新校验并决定。被催眠时失去本能与 HUD 乱码由
 * {@code mixin/role/killer/natsume/} 中的 mixin 实现，状态来自 {@link NatsumeClientState}。
 */
public final class NatsumeClientModule {
    /**
     * Ticks a sent hypnosis request blocks the next one, so a double press or double click sends once; the synced
     * cooldown takes over once the server accepted it.
     * 已发送的催眠请求阻挡下一次请求的刻数，使连按或连点只发送一次；服务端接受后由同步的冷却接管。
     */
    private static final int REQUEST_GUARD_TICKS = 10;
    private static long lastRequestTick = Long.MIN_VALUE;
    private static boolean registered;

    private NatsumeClientModule() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        // The special-task rows' fades are static: settled every HUD frame, dropped on every disconnect and join.
        // 特殊任务行的淡入淡出是静态状态：每个 HUD 帧结算一次，每次断开或加入连接时丢弃。
        HudRenderCallback.EVENT.register((context, tickCounter) ->
                NatsumeTaskRows.settleFrame(MinecraftClient.getInstance().player));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> NatsumeTaskRows.reset());
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> NatsumeTaskRows.reset());
        // Pink outline of the players her skill 1 marked. / 她的技能一标记的玩家的粉色描边。
        NatsumeTaskMarkInstinctHooks.register();
        SecondaryAbilityRegistry.register(NatsumeRules.ROLE_ID, new SecondaryAbilityHandler() {
            @Override
            public void onPressed(MinecraftClient client) {
                // Same as the Specter: a press the synced state already refuses sends nothing; the HUD row says why.
                // Short mana alone (cooldown ready, not hypnotised) also shows the server's own refusal line on the
                // action bar, built locally (no packet), since the press never reaches the server to send it.
                // 与幽魂相同：同步状态已会拒绝的按键不发送任何内容；原因由 HUD 行显示。仅魔力不足（冷却就绪、未被催眠）时，
                // 还会在本地（不发包）于动作栏显示服务端同一条拒绝信息，因为这次按键不会到达服务端去发送它。
                ClientPlayerEntity player = client.player;
                if (player == null) {
                    return;
                }
                if (!fangsReady(player)) {
                    if (onlyManaShort(player)) {
                        player.sendMessage(Text.translatable("message.sparkdlc.natsume.book_fangs.no_mana",
                                NatsumeRules.FANGS_MANA_COST), true);
                    }
                    return;
                }
                if (!ClientPlayNetworking.canSend(UseNatsumeBookFangsC2SPacket.ID)) {
                    return;
                }
                ClientPlayNetworking.send(new UseNatsumeBookFangsC2SPacket());
            }
        });
    }

    /** Skill 1 key (the caller already matched her raw role). / 技能一按键（调用方已匹配其真实职业）。 */
    public static void onAbilityKey(MinecraftClient client) {
        ClientPlayerEntity player = client.player;
        if (player == null
                || !NatsumeClientState.isNatsume(GameWorldComponent.KEY.get(player.getWorld()).getRole(player))) {
            return;
        }
        Text refusal = hypnosisRefusal(player);
        if (refusal != null) {
            player.sendMessage(refusal, true);
            return;
        }
        PlayerEntity aimed = NatsumeTargeting.aimedPlayer(player);
        if (aimed == null) {
            player.sendMessage(Text.translatable("hud.sparkdlc.natsume.no_target"), true);
            return;
        }
        requestHypnosis(player, aimed.getUuid());
    }

    /**
     * Why skill 1 cannot be cast now, from her own synced copy: hypnotised, cooling down, or no charge; {@code null}
     * when it may be. Shown on the action bar by the key and as the target list's tooltip.
     * 依据她自身的同步副本说明技能一此刻为何不能施放：被催眠、冷却中或无次数；可以施放时为 {@code null}。由按键显示在动作栏，
     * 并作为目标名单的提示框。
     */
    public static @Nullable Text hypnosisRefusal(PlayerEntity player) {
        NatsumeComponent component = NatsumeComponent.KEY.get(player);
        if (component.isHypnotised()) {
            return Text.translatable("hud.sparkdlc.natsume.hypnotised", component.getHypnosisSeconds());
        }
        if (component.getCooldownSeconds() > 0) {
            return Text.translatable("hud.sparkdlc.natsume.cooldown", component.getCooldownSeconds());
        }
        if (component.charges() <= 0) {
            return Text.translatable("hud.sparkdlc.natsume.no_charges");
        }
        return null;
    }

    /** Whether a hypnosis request sent this tick would be swallowed by the double-send guard. / 是否处于防重复发送窗口内。 */
    public static boolean requestPending(PlayerEntity player) {
        long now = player.getWorld().getTime();
        return lastRequestTick != Long.MIN_VALUE && now >= lastRequestTick && now - lastRequestTick < REQUEST_GUARD_TICKS;
    }

    /**
     * Sends one hypnosis request for {@code target} unless the double-send guard holds it.
     * 为 {@code target} 发送一次催眠请求，防重复发送窗口内除外。
     */
    public static void requestHypnosis(PlayerEntity player, UUID target) {
        if (requestPending(player) || !ClientPlayNetworking.canSend(ConfirmNatsumeTargetC2SPacket.ID)) {
            return;
        }
        lastRequestTick = player.getWorld().getTime();
        ClientPlayNetworking.send(new ConfirmNatsumeTargetC2SPacket(target));
    }

    /**
     * Skill 2 is worth sending: fangs cooldown ready, not hypnotised and the synced mana covers the cost.
     * 技能二值得发送：尖牙冷却就绪、未被催眠且同步魔力足够。
     */
    static boolean fangsReady(PlayerEntity player) {
        NatsumeComponent component = NatsumeComponent.KEY.get(player);
        return component.getFangsCooldownSeconds() <= 0 && !component.isHypnotised()
                && WitchPlayerComponent.KEY.get(player).getMana() >= NatsumeRules.FANGS_MANA_COST;
    }

    /**
     * Skill 2 is refused only for mana: cooldown ready and not hypnotised, the synced mana below the cost.
     * 技能二仅因魔力被拒：冷却就绪且未被催眠，同步魔力低于消耗。
     */
    static boolean onlyManaShort(PlayerEntity player) {
        NatsumeComponent component = NatsumeComponent.KEY.get(player);
        return component.getFangsCooldownSeconds() <= 0 && !component.isHypnotised()
                && WitchPlayerComponent.KEY.get(player).getMana() < NatsumeRules.FANGS_MANA_COST;
    }
}
