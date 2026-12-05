package dev.caecorthus.sparkdlc.client.item.knife;

import dev.caecorthus.sparkdlc.client.item.blade.BladeClientStabs;
import dev.caecorthus.sparkdlc.item.blade.BladeStance;
import dev.caecorthus.sparkdlc.item.knife.WatheKnife;
import dev.doctor4t.wathe.item.KnifeItem;
import dev.doctor4t.wathe.item.RevolverItem;
import dev.doctor4t.wathe.util.KnifeStabPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;

import java.util.Optional;

/**
 * The client half of the Wathe knife as a blade ({@code item.knife.WatheKnife}): how its stab is sent from the raised
 * stance, and when its own release must stay silent.
 *
 * <p>The stab is Wathe's, unchanged: the target is {@code KnifeItem.getKnifeTarget}, the very call Wathe's release
 * makes, so every target rule hooked on it keeps answering (a nearer Bomber drone or Partygoer, a Seeker device, a
 * Magician puppet, a Raven Form crow, the Wraith's pass-through, the Knight's duel knife), and a block hit is a bed
 * whose sleeper is stabbed; what is sent is Wathe's {@code KnifeStabPayload}. There is no packet of this mod for the
 * knife.</p>
 *
 * <p>The release: Wathe's client stabs when the use key is let go after the windup. Where the holder may raise a
 * stance ({@code BladeStance.maySharpen}: health mode on, the holder playing and alive) that release sharpens the
 * knife and must send nothing, or the stance it has just raised on the server would accept it as a stab. Everywhere
 * else the release is Wathe's.</p>
 *
 * 作为刀刃的 Wathe 小刀（{@code item.knife.WatheKnife}）的客户端部分：如何从举刀架势中发出它的刺击，以及它自身的松手何时必须
 * 保持沉默。
 *
 * <p>刺击仍是 Wathe 的，未作改动：目标取自 {@code KnifeItem.getKnifeTarget}——正是 Wathe 松手时所做的那个调用，因此挂在其上的
 * 每条选靶规则照常作答（更近的炸弹客无人机或派对客、搜寻者装置、魔术师皮套、化鸦乌鸦、冤魂穿透、骑士的决斗刀），命中方块时则
 * 刺向床上的睡眠者；发送的是 Wathe 的 {@code KnifeStabPayload}。本模组没有为小刀新增数据包。</p>
 *
 * <p>松手：Wathe 的客户端在前摇之后松开使用键时刺出。在持有者可以举起架势的情况下（{@code BladeStance.maySharpen}：血量模式开启，
 * 持有者在局中存活），这次松手是在磨刀，必须什么都不发送——否则服务端刚刚因它举起的架势会把它当作一次刺击接受。其他情况下，
 * 松手仍是 Wathe 的行为。</p>
 */
public final class WatheKnifeClient {
    private static boolean registered;

    private WatheKnifeClient() {
    }

    /** Registered once from {@code SparkDLCClient#onInitializeClient}. / 由 {@code SparkDLCClient#onInitializeClient} 注册一次。 */
    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        BladeClientStabs.register(WatheKnife.PROFILE, WatheKnifeClient::stab);
    }

    /**
     * Whether the release of {@code knife} by {@code holder} sends no stab: the stack is the Wathe knife of the
     * blade mechanic (not the Vendetta knife, which has its own release) and the holder may raise a stance.
     * {@code holder} 松开 {@code knife} 时是否不发送刺击：该物品堆是刀刃机制中的 Wathe 小刀（不是有自己松手逻辑的复仇刀），并且
     * 持有者可以举起架势。
     */
    public static boolean silencesRelease(PlayerEntity holder, ItemStack knife) {
        return WatheKnife.PROFILE.matches(knife) && BladeStance.maySharpen(holder);
    }

    private static boolean stab(ClientPlayerEntity holder, ItemStack knife) {
        HitResult collision = KnifeItem.getKnifeTarget(holder);
        if (collision instanceof EntityHitResult entityHit) {
            ClientPlayNetworking.send(new KnifeStabPayload(entityHit.getEntity().getId()));
            return true;
        }
        if (collision instanceof BlockHitResult blockHit) {
            Optional<PlayerEntity> sleeper = RevolverItem.findSleepingPlayerOnBed(holder.getWorld(), blockHit);
            if (sleeper.isPresent()) {
                ClientPlayNetworking.send(new KnifeStabPayload(sleeper.get().getId()));
                return true;
            }
        }
        return false;
    }
}
