package dev.caecorthus.sparkdlc.client.item.blade;

import dev.caecorthus.sparkdlc.item.blade.BladeProfile;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * How each blade stabs from the client: a weapon keeps its own target selection and its own stab packet, and the
 * shared input ({@link BladeStanceInput}) only decides when a click is a stab. The weapon's client feature registers
 * its {@link Stab} for its {@link BladeProfile} at client start-up; a profile without one never stabs from a click.
 * Registered and read on the client thread.
 * 每把刀在客户端如何刺出：武器保留自己的选靶方式与自己的刺击数据包，共用的输入（{@link BladeStanceInput}）只决定何时把一次点击
 * 当作刺击。武器的客户端功能在客户端启动时为其 {@link BladeProfile} 登记自己的 {@link Stab}；没有登记的配置永远不会因点击而刺出。
 * 登记与读取都在客户端线程上进行。
 */
public final class BladeClientStabs {
    private static final Map<BladeProfile, Stab> STABS = new IdentityHashMap<>();

    private BladeClientStabs() {
    }

    public static void register(BladeProfile profile, Stab stab) {
        STABS.put(Objects.requireNonNull(profile, "profile"), Objects.requireNonNull(stab, "stab"));
    }

    static @Nullable Stab of(BladeProfile profile) {
        return STABS.get(profile);
    }

    /** The client side of one weapon's stab. / 某把武器刺击的客户端部分。 */
    @FunctionalInterface
    public interface Stab {
        /**
         * Picks the target the way this weapon's stab always did and sends the weapon's own stab packet for it.
         * Returns whether a packet was sent; false, with nothing sent, when no target is in reach.
         * 按这把武器刺击一贯的方式选出目标，并为其发送武器自身的刺击数据包。返回是否已发送数据包；距离内没有目标时返回 false，
         * 且不发送任何内容。
         */
        boolean stab(ClientPlayerEntity holder, ItemStack blade);
    }
}
