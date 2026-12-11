package dev.caecorthus.sparkdlc.gametest;

import dev.caecorthus.sparkdlc.client.sabotage.BlackoutKeyRelease;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.test.GameTest;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * The blackout's "instinct key reads released" state ({@link BlackoutKeyRelease}) as a pure rule (no client class is
 * loaded: this runs on the test server). Wathe's outline check is asked from the client thread and from other threads
 * at once, so the state belongs to the thread that is evaluating: it never releases the key on another thread, and
 * no number of overlapping evaluations leaves it released.
 * 熄灯的“本能键视为松开”状态（{@link BlackoutKeyRelease}），以纯规则测试（不加载任何客户端类：运行在测试服务端上）。Wathe 的描边判定
 * 会同时在客户端线程和其他线程上被询问，因此该状态属于正在计算的那个线程：它不会让另一个线程上的按键读作松开，再多重叠的计算也不会让
 * 按键一直读作松开。
 */
public final class BlackoutKeyReleaseGameTest implements FabricGameTest {
    private static final long WAIT_SECONDS = 10L;
    private static final int THREADS = 4;
    private static final int ROUNDS = 200_000;

    /**
     * The key is released inside the evaluation only, a nested one gives the outer back, and a failing one unwinds.
     * 只有计算期间按键读作松开；嵌套计算结束后恢复外层；计算抛出异常时同样恢复。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theKeyIsReleasedOnlyInsideAnEvaluation(TestContext context) {
        check(!BlackoutKeyRelease.open(), "the key is held before any evaluation");
        int answer = BlackoutKeyRelease.evaluate(() -> {
            check(BlackoutKeyRelease.open(), "the key reads released inside the evaluation");
            int nested = BlackoutKeyRelease.evaluate(() -> BlackoutKeyRelease.open() ? 7 : -1);
            check(nested == 7, "and inside a nested one");
            check(BlackoutKeyRelease.open(), "the nested one gives the outer evaluation back");
            return 42;
        });
        check(answer == 42, "the evaluation's own answer comes back");
        check(!BlackoutKeyRelease.open(), "the key is held again afterwards");
        try {
            BlackoutKeyRelease.evaluate(() -> {
                throw new IllegalStateException("a listener failed");
            });
            check(false, "the failure reaches the caller");
        } catch (IllegalStateException expected) {
            check(!BlackoutKeyRelease.open(), "a failing evaluation unwinds too");
        }
        context.complete();
    }

    /**
     * An evaluation on one thread does not release the key on another.
     * 一个线程上的计算不会让另一个线程上的按键读作松开。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void anotherThreadKeepsTheKeyHeld(TestContext context) {
        ExecutorService other = Executors.newSingleThreadExecutor();
        try {
            int otherSawReleased = BlackoutKeyRelease.evaluate(
                    () -> get(other.submit(BlackoutKeyRelease::open)) ? 1 : 0);
            check(otherSawReleased == 0, "a thread outside the evaluation still reads the key held");
        } finally {
            other.shutdownNow();
        }
        context.complete();
    }

    /**
     * Several threads evaluating at once, many times over: each reads its own state throughout and none is left
     * released (one shared counter lost updates here and stayed above zero).
     * 多个线程同时、反复计算：每个线程始终读到自己的状态，结束后没有任何线程停留在“松开”（共用一个计数时会丢失更新并停在零以上）。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void overlappingEvaluationsLeaveTheKeyHeld(TestContext context) {
        ExecutorService pool = Executors.newFixedThreadPool(THREADS);
        try {
            CountDownLatch start = new CountDownLatch(1);
            List<Future<Boolean>> workers = new ArrayList<>();
            for (int thread = 0; thread < THREADS; thread++) {
                workers.add(pool.submit(() -> {
                    start.await(WAIT_SECONDS, TimeUnit.SECONDS);
                    boolean consistent = true;
                    for (int round = 0; round < ROUNDS; round++) {
                        consistent &= !BlackoutKeyRelease.open();
                        consistent &= BlackoutKeyRelease.evaluate(() -> BlackoutKeyRelease.open() ? 1 : 0) == 1;
                    }
                    return consistent && !BlackoutKeyRelease.open();
                }));
            }
            start.countDown();
            for (Future<Boolean> worker : workers) {
                check(get(worker), "every thread reads its own state and ends with the key held");
            }
        } finally {
            pool.shutdownNow();
        }
        check(!BlackoutKeyRelease.open(), "and so does a thread that never evaluated");
        context.complete();
    }

    private static <T> T get(Future<T> future) {
        try {
            return future.get(WAIT_SECONDS * 3L, TimeUnit.SECONDS);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new GameTestException("interrupted while waiting for an evaluation");
        } catch (ExecutionException exception) {
            throw new GameTestException("an evaluation failed: " + exception.getCause());
        } catch (TimeoutException exception) {
            throw new GameTestException("an evaluation never finished");
        }
    }

    private static void check(boolean condition, String what) {
        if (!condition) {
            throw new GameTestException(what);
        }
    }
}
