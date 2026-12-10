/*
 * Derived from StarRailExpress TomatoHeadRoleData (tripPlayer, applyTomatoSauce) at commit
 * 0b90bbfdc5e942873045db1d8da532369792826f (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.item.tomato;

import dev.caecorthus.sparkdlc.SparkDlcSounds;
import net.minecraft.entity.EntityPose;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

/**
 * What a tomato does to a player: the trip (摔倒: forced crawl pose and Slowness IV) and the tomato sauce over the
 * screen. The state is {@link TomatoVictimComponent}; the reads are side-neutral, the writes server only. Neither is
 * an attack: nothing is hurt in either damage mode. The tomato form of the Tomato Head trips through {@link #trip}
 * too.
 * 西红柿对玩家造成的效果：摔倒（强制匍匐姿势并缓慢 IV）与糊在屏幕上的番茄酱。状态在 {@link TomatoVictimComponent} 中；读取两端通用，
 * 写入仅服务端。二者都不是攻击：两种伤害模式下都不造成任何伤害。特码头的西红柿形态同样通过 {@link #trip} 绊倒别人。
 */
public final class TomatoEffects {
    public static final String TRIPPED_KEY = "message.sparkdlc.tomato.tripped";

    private TomatoEffects() {
    }

    /**
     * Server only: {@code target} falls for {@code ticks}: the crawl pose (kept by {@code PlayerEntityTomatoTripMixin}
     * on the server, whose pose every observer is sent, and on the target's own client), Slowness IV, the action-bar
     * line and the splat everyone near hears. A trip that already runs is only extended.
     * 仅服务端：{@code target} 摔倒 {@code ticks} 刻：匍匐姿势（由 {@code PlayerEntityTomatoTripMixin} 在服务端维持并同步给所有
     * 观察者，同时在目标自己的客户端维持）、缓慢 IV、动作栏提示，以及附近所有人都能听到的碎裂声。已在进行的摔倒只会被延长。
     */
    public static void trip(ServerPlayerEntity target, int ticks) {
        long now = target.getServerWorld().getTime();
        TomatoVictimComponent.KEY.get(target).tripUntil(now + ticks);
        target.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, ticks,
                TomatoRules.TRIP_SLOWNESS_AMPLIFIER, false, false, true));
        target.clearActiveItem();
        if (forcesCrawl(target)) {
            target.setSprinting(false);
            target.setPose(EntityPose.SWIMMING);
        }
        target.sendMessage(Text.translatable(TRIPPED_KEY).formatted(Formatting.RED), true);
        target.getServerWorld().playSound(null, target.getX(), target.getY(), target.getZ(),
                SparkDlcSounds.TOMATO_SPLAT, SoundCategory.PLAYERS, 0.9F, 1.05F);
    }

    /**
     * Server only: tomato sauce covers {@code target}'s screen for {@link TomatoRules#SAUCE_TICKS}, with the splat.
     * 仅服务端：番茄酱糊住 {@code target} 的屏幕 {@link TomatoRules#SAUCE_TICKS} 刻，并播放碎裂声。
     */
    public static void sauce(ServerPlayerEntity target) {
        long now = target.getServerWorld().getTime();
        TomatoVictimComponent.KEY.get(target).sauceUntil(now + TomatoRules.SAUCE_TICKS);
        target.getServerWorld().playSound(null, target.getX(), target.getY(), target.getZ(),
                SparkDlcSounds.TOMATO_SPLAT, SoundCategory.PLAYERS, 1.0F, 1.0F);
    }

    /** Server only: ends both at once (a reset, a death). / 仅服务端：立即结束二者（重置、死亡）。 */
    public static void clear(ServerPlayerEntity player) {
        TomatoVictimComponent.KEY.get(player).clear();
    }

    /** Both sides (the owner's client and the server): tripped right now. / 两端（本人客户端与服务端）：此刻是否摔倒。 */
    public static boolean isTripped(@Nullable PlayerEntity player) {
        if (player == null) {
            return false;
        }
        TomatoVictimComponent state = TomatoVictimComponent.KEY.getNullable(player);
        World world = player.getWorld();
        return state != null && state.tripEndTick() != 0L && world != null && state.isTripped(world.getTime());
    }

    /**
     * Whether {@code player} is forced into the crawl pose this tick. A rider, a sleeper and a spectator keep
     * vanilla's pose, as vanilla never puts any of them in the swimming pose either (the Sphinx Hao crawl's rule).
     * 该玩家本刻是否被强制为匍匐姿势。骑乘者、睡眠者与旁观者保留原版姿势，因为原版同样从不让他们进入游泳姿势（与狮身豪陆泳的规则相同）。
     */
    public static boolean forcesCrawl(@Nullable PlayerEntity player) {
        return isTripped(player) && !player.isSpectator() && !player.hasVehicle() && !player.isSleeping();
    }

    /**
     * Both sides (the owner's client and the server): ticks of tomato sauce left on {@code player}'s screen, 0 for
     * none. The client overlay reads this.
     * 两端（本人客户端与服务端）：{@code player} 屏幕上番茄酱的剩余刻数，没有则为 0。客户端覆盖层读取它。
     */
    public static int sauceTicksLeft(@Nullable PlayerEntity player) {
        if (player == null || player.getWorld() == null) {
            return 0;
        }
        TomatoVictimComponent state = TomatoVictimComponent.KEY.getNullable(player);
        return state == null ? 0 : state.sauceTicksLeft(player.getWorld().getTime());
    }
}
