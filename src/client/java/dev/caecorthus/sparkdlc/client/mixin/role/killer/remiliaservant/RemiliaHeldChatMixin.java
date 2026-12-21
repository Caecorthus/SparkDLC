package dev.caecorthus.sparkdlc.client.mixin.role.killer.remiliaservant;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.caecorthus.sparkdlc.client.role.killer.remiliaservant.RemiliaServantInstinct;
import dev.caecorthus.sparkdlc.role.killer.remiliaservant.RemiliaServantComponent;
import dev.doctor4t.wathe.client.WatheClient;
import org.spongepowered.asm.mixin.Mixin;

/**
 * No chat for a player Remilia's kill marked, until the hold lets go of them (owner 2026-12-16: "被蕾米莉亚击杀转化为仆从的
 * 玩家将无法看到聊天框…只有拒绝复活后才能看到聊天框"): the dead talk about who is who, and this player may come back as a
 * servant. Wathe asks {@code shouldDisableChat} both before drawing the chat ({@code ChatHudMixin}) and before the chat
 * and command keys open it ({@code KeyBindingMixin}), so one answer hides the box and keeps it shut, as it does for the
 * living. Read from the owner-synced {@code held} flag of {@link RemiliaServantComponent}, the one
 * {@code RemiliaHeldInstinctMixin} reads. A wrap of the whole method: it sits outside Wathe's {@code AllowPlayerChat}
 * event and {@code WraithChatHudMixin}'s head inject, so neither gives the chat back, and for everyone else their
 * answer passes through untouched. The server half withholds the lines themselves
 * ({@code ServerPlayerEntityRemiliaHoldMixin}); the servant question is a screen of its own, not chat.
 * {@code remap = false}: Wathe is not a Minecraft class.
 * 被蕾米莉亚的击杀标记的玩家在固定解除之前没有聊天（所有者 2026-12-16：“被蕾米莉亚击杀转化为仆从的玩家将无法看到聊天框…只有拒绝
 * 复活后才能看到聊天框”）：死者会谈论谁是什么身份，而这名玩家可能作为仆从回来。Wathe 在绘制聊天之前（{@code ChatHudMixin}）以及聊天键、
 * 命令键打开聊天之前（{@code KeyBindingMixin}）都会询问 {@code shouldDisableChat}，因此一个结果就能隐藏聊天框并使其无法打开，与存活
 * 玩家相同。读取 {@link RemiliaServantComponent} 只同步给本人的 {@code held} 标记，即 {@code RemiliaHeldInstinctMixin} 读取的那一个。
 * 包装整个方法：它位于 Wathe 的 {@code AllowPlayerChat} 事件与 {@code WraithChatHudMixin} 的头部注入之外，两者都无法把聊天放回来；
 * 对其他所有人，它们的结果原样通过。服务端部分扣下发言本身（{@code ServerPlayerEntityRemiliaHoldMixin}）；是否成为仆从的询问是独立
 * 的界面，不是聊天。{@code remap = false}：Wathe 不是原版类。
 */
@Mixin(value = WatheClient.class, remap = false)
public abstract class RemiliaHeldChatMixin {
    @WrapMethod(method = "shouldDisableChat()Z")
    private static boolean sparkdlc$hideRemiliaHeldChat(Operation<Boolean> original) {
        return RemiliaServantInstinct.isLocalHeld() || original.call();
    }
}
