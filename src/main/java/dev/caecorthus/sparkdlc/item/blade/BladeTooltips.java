package dev.caecorthus.sparkdlc.item.blade;

import java.util.Objects;
import java.util.function.BooleanSupplier;

/**
 * Which "how to stab" line the tooltip of a sharpened blade shows. With the body-health system on, a release of the
 * use key only sharpens such a blade and the stab is the attack key from the raised stance ({@link BladeRules}), so
 * the line that says "release to stab" is replaced by the weapon's {@code <key>.health} line. An item's
 * {@code appendTooltip} is common code and is handed no world, so the client installs how the switch is read
 * ({@code client.item.blade.BladeStanceClient#register}: the synced {@code sparkdlc:health_mode} of the client's
 * world). Where nothing is installed (a dedicated server, which shows no tooltip) the line is the old one. Names no
 * weapon and no role.
 * 需要磨刃的刀在提示中显示哪一行“如何刺出”。部位血量系统开启时，松开使用键只是磨刃，刺击是举刀架势中的攻击键
 * （{@link BladeRules}），因此写着“松手刺出”的那一行换成该武器的 {@code <key>.health} 行。物品的 {@code appendTooltip} 属于
 * 公共代码，拿不到世界，所以由客户端安装读取开关的方式（{@code client.item.blade.BladeStanceClient#register}：客户端所在世界
 * 已同步的 {@code sparkdlc:health_mode}）。未安装时（不显示任何提示的专用服务器）仍是原来那一行。不涉及任何武器或职业。
 */
public final class BladeTooltips {
    private static final String HEALTH_SUFFIX = ".health";
    private static volatile BooleanSupplier healthMode = () -> false;

    private BladeTooltips() {
    }

    /** Client init only. / 仅客户端初始化调用。 */
    public static void installClientHealthMode(BooleanSupplier probe) {
        healthMode = Objects.requireNonNull(probe, "probe");
    }

    /**
     * The lang key of a blade's "how to stab" line: {@code key} itself, or {@code key + ".health"} while the
     * body-health system is on for the viewing client.
     * 刀的“如何刺出”一行所用的语言键：{@code key} 本身；对正在查看的客户端而言部位血量系统开启时为 {@code key + ".health"}。
     */
    public static String stabLineKey(String key) {
        return healthMode.getAsBoolean() ? key + HEALTH_SUFFIX : key;
    }
}
