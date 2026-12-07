package dev.caecorthus.sparkdlc.client.health;

import dev.caecorthus.sparkdlc.health.BodyPart;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Extension point for the per-part status lines (debuffs such as bleeding or a fracture) under the HP line of the
 * part tooltip shown over the body figure beside the in-round inventory's equipment slots
 * ({@link BodyHealthHud#partTooltip}).
 * The body conditions register the first provider
 * ({@code BodyConditionMarks}: bleeding, fractures, and the states on the head); another status registers its own
 * {@link Provider} from the client initializer. Providers
 * are asked in registration order, every frame the tooltip shows, so they must be cheap and read synced state only.
 * Display only.
 * 局内背包装备槽位旁身体示意图部位提示框（{@link BodyHealthHud#partTooltip}）中 HP 行下方各部位状态行（如流血、骨折等减益）的扩展点。伤病状态注册了第一个提供者
 * （{@code BodyConditionMarks}：出血、骨折，以及头部的各状态）；其他状态在客户端初始化时注册自己的 {@link Provider}。提示框显示期间每帧按注册顺序询问各提供者，因此它们必须
 * 开销很小且只读同步状态。仅用于展示。
 */
public final class BodyPartStatusLines {
    /**
     * Lines for one part of one player; an empty list when the part has no status.
     * 某玩家某部位的状态行；该部位没有状态时返回空列表。
     */
    @FunctionalInterface
    public interface Provider {
        List<Text> lines(PlayerEntity player, BodyPart part);
    }

    private static final List<Provider> PROVIDERS = new CopyOnWriteArrayList<>();

    private BodyPartStatusLines() {
    }

    /** Adds a provider (client initializer). / 添加一个提供者（客户端初始化时）。 */
    public static void register(Provider provider) {
        PROVIDERS.add(provider);
    }

    /** Every provider's lines for {@code part}, in registration order. / 各提供者对 {@code part} 给出的状态行，按注册顺序。 */
    public static List<Text> lines(PlayerEntity player, BodyPart part) {
        if (PROVIDERS.isEmpty()) {
            return List.of();
        }
        List<Text> lines = new ArrayList<>();
        for (Provider provider : PROVIDERS) {
            lines.addAll(provider.lines(player, part));
        }
        return lines;
    }
}
