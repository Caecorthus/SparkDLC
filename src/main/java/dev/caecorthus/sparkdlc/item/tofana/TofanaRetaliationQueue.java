package dev.caecorthus.sparkdlc.item.tofana;

import java.util.ArrayDeque;
import java.util.function.Consumer;

/** Nested elixirs append to the same drain, never to the call stack. / 连环仙液追加到同一次处理，不递归击杀。 */
public final class TofanaRetaliationQueue<T> {
    private final ArrayDeque<Attempt<T>> pending = new ArrayDeque<>();
    private boolean draining;

    public void enqueue(T holder, T attacker) {
        pending.addLast(new Attempt<>(holder, attacker));
    }

    public void drain(Consumer<Attempt<T>> kill) {
        if (draining) {
            return;
        }
        draining = true;
        try {
            Attempt<T> attempt;
            while ((attempt = pending.pollFirst()) != null) {
                kill.accept(attempt);
            }
        } finally {
            pending.clear();
            draining = false;
        }
    }

    public record Attempt<T>(T holder, T attacker) {
    }
}
