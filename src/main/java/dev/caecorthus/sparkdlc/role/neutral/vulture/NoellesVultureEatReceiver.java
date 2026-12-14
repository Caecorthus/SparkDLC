package dev.caecorthus.sparkdlc.role.neutral.vulture;

import dev.caecorthus.sparkdlc.SparkDLC;
import net.fabricmc.fabric.api.networking.v1.PacketSender;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.packet.VultureEatC2SPacket;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.reflect.Method;
import java.util.UUID;

/**
 * External seam (pinned NoellesRoles {@code 1.7.6-h1.5.6-spark}): runs NoellesRoles' own Vulture eat receiver
 * {@code Noellesroles.lambda$registerPackets$2} for one body when the eat channel completes, so the meal stays
 * NoellesRoles' (body lookup within 5 blocks, 5 s ability cooldown, the eaten count and win, particles, the 10 s
 * highlight, the body discarded, the skill record) and every hook the mod has on that receiver applies unchanged: the
 * traits' HEAD silence guard, {@code NoellesVultureMealBodiesMixin} (Partygoer poison, Hiro / Lone Dancer fake bodies,
 * Magician decoys), the Fiend's and the Charon's post-eat hooks. Speed III is neutralised inside it
 * ({@code NoellesVultureEatChannelMixin}).
 * <p>The receiver is a private synthetic lambda; it is reached by reflection under the name and descriptor every mixin
 * on it already pins with {@code require = 1}, so a rebuilt jar fails at load before it can fail here. The call runs
 * inside {@link #isCompleting()}, which tells the channel's HEAD hook to let it through; every packet that arrives
 * from a client outside that window only starts a channel. The context is the minimal one the Dominator's forced
 * shot hands Wathe's gun receiver ({@code DominatorForcedShotService}).</p>
 * 外部接缝（固定 NoellesRoles {@code 1.7.6-h1.5.6-spark}）：进食引导完成时，为一具尸体运行 NoellesRoles 自己的秃鹫进食接收器
 * {@code Noellesroles.lambda$registerPackets$2}，因此进食仍由 NoellesRoles 完成（5 格内查找尸体、5 秒技能冷却、进食计数与胜利、
 * 粒子、10 秒透视、移除尸体、技能记录），本模组挂在该接收器上的每个钩子都照常生效：词条的 HEAD 沉默守卫、
 * {@code NoellesVultureMealBodiesMixin}（派对客中毒、希罗 / 怜人假尸体、魔术师诱饵）、魔人与卡戎的进食后钩子。速度 III 在其中被
 * 屏蔽（{@code NoellesVultureEatChannelMixin}）。
 * <p>该接收器是私有的合成 lambda；按名称与描述符反射调用——该接收器上的每个 mixin 都已用 {@code require = 1} 固定了它们，因此
 * jar 重编后会先在加载时失败，而不会在这里失败。调用在 {@link #isCompleting()} 之内进行，它告诉引导的 HEAD 钩子放行这次调用；
 * 在此窗口之外从客户端到达的每个数据包都只会开始一次引导。上下文与支配者强制开枪交给 Wathe 枪械接收器的最小实现
 * 相同（{@code DominatorForcedShotService}）。</p>
 */
public final class NoellesVultureEatReceiver {
    private static final ThreadLocal<Boolean> COMPLETING = ThreadLocal.withInitial(() -> Boolean.FALSE);

    private NoellesVultureEatReceiver() {
    }

    /** Whether the running receiver call is the channel's own completion. / 正在执行的接收器调用是否为引导自身的完成调用。 */
    public static boolean isCompleting() {
        return COMPLETING.get();
    }

    /** Runs NoellesRoles' eat receiver for {@code body} as {@code vulture}. / 以 {@code vulture} 的身份为 {@code body} 运行 NoellesRoles 的进食接收器。 */
    static void eat(ServerPlayerEntity vulture, UUID body) {
        boolean outer = COMPLETING.get();
        COMPLETING.set(Boolean.TRUE);
        try {
            Holder.RECEIVER.invoke(new VultureEatC2SPacket(body),
                    new EatContext(vulture.getServer(), vulture, ServerPlayNetworking.getSender(vulture)));
        } catch (Throwable failure) {
            SparkDLC.LOGGER.error("NoellesRoles' Vulture eat receiver failed for {}", vulture.getName().getString(),
                    failure);
        } finally {
            COMPLETING.set(outer);
        }
    }

    /** Lazy: resolved at the first completed meal. / 惰性：第一次完成进食时才解析。 */
    private static final class Holder {
        private static final MethodHandle RECEIVER = resolve();

        private static MethodHandle resolve() {
            try {
                Method method = Noellesroles.class.getDeclaredMethod("lambda$registerPackets$2",
                        VultureEatC2SPacket.class, ServerPlayNetworking.Context.class);
                method.setAccessible(true);
                return MethodHandles.lookup().unreflect(method);
            } catch (ReflectiveOperationException failure) {
                throw new IllegalStateException("NoellesRoles' Vulture eat receiver is missing", failure);
            }
        }
    }

    private record EatContext(
            MinecraftServer server,
            ServerPlayerEntity player,
            PacketSender responseSender
    ) implements ServerPlayNetworking.Context {
    }
}
