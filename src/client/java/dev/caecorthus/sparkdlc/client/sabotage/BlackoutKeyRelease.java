package dev.caecorthus.sparkdlc.client.sabotage;

import java.util.function.IntSupplier;

/**
 * The "instinct key reads released" state of {@link BlackoutSightClient}, per thread. Wathe's outline check
 * ({@code MinecraftClient#hasOutline}) is asked from the client thread and from other threads at once (Entity
 * Culling's CullThread asks it for every rendered entity, T-0017), so an evaluation in progress on one thread must
 * not release the key on another, and two threads must not count on one number: a lost update would leave the key
 * released until the client leaves the server. The same per-thread depth as the USEC and Furandoru cloaks.
 * {@link BlackoutSightClient} 的“本能键视为松开”状态，按线程保存。Wathe 的描边判定（{@code MinecraftClient#hasOutline}）会同时在
 * 客户端线程和其他线程上被询问（Entity Culling 的 CullThread 会对每个渲染实体询问，T-0017），因此一个线程上正在进行的计算不能让另一个
 * 线程上的按键也读作松开，两个线程也不能共用一个计数：一旦丢失一次更新，按键会一直读作松开，直到客户端离开服务器。与 USEC、芙兰朵露
 * 隐匿相同的按线程深度。
 */
public final class BlackoutKeyRelease {
    private static final ThreadLocal<int[]> DEPTH = ThreadLocal.withInitial(() -> new int[1]);

    private BlackoutKeyRelease() {
    }

    /**
     * Runs {@code evaluation} with the key reading released on this thread; nests (Magician stand-ins ask again for the
     * player they copy) and always restores.
     * 在本线程上让按键读作松开的状态下执行 {@code evaluation}；可嵌套（魔术师替身会为它复制的玩家再次询问）且总会恢复。
     */
    public static int evaluate(IntSupplier evaluation) {
        int[] depth = DEPTH.get();
        depth[0]++;
        try {
            return evaluation.getAsInt();
        } finally {
            depth[0]--;
        }
    }

    /** Whether this thread is inside {@link #evaluate}. / 当前线程是否处于 {@link #evaluate} 内。 */
    public static boolean open() {
        return DEPTH.get()[0] > 0;
    }
}
