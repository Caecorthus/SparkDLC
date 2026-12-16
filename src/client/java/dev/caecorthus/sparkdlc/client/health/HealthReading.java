package dev.caecorthus.sparkdlc.client.health;

import dev.caecorthus.sparkdlc.health.BodyHealthComponent;
import dev.caecorthus.sparkdlc.health.vitality.VitalityComponent;
import net.minecraft.entity.player.PlayerEntity;

/**
 * The life of a player as the health displays show it, read from what the server synced to this client: the whole
 * body-health pool, or, for a player whose life is one number ({@code vitality}, {@link VitalityComponent}), that
 * number and the shield in front of it. The body figure, its inventory tooltip and medical clicks, and the spectator
 * panels all ask here which of the two it is.
 * 各处血量显示所展示的玩家生命，读取自服务端同步到本客户端的内容：整个部位血量池；对于生命是单一数值的玩家（{@code vitality}，
 * {@link VitalityComponent}）则是该数值与挡在它前面的护盾。身体示意图、它在背包中的提示框与医疗点击，以及旁观者面板，都在这里询问
 * 是哪一种。
 */
public record HealthReading(int hp, int maxHp, int shield, int maxShield, boolean vitality) {
    public static HealthReading of(PlayerEntity player) {
        VitalityComponent life = VitalityComponent.KEY.get(player);
        if (life.active()) {
            return new HealthReading(life.hp(), life.maxHp(), life.shield(), life.maxShield(), true);
        }
        BodyHealthComponent body = BodyHealthComponent.KEY.get(player);
        return new HealthReading(body.totalHealth(), body.totalMaxHealth(), 0, 0, false);
    }
}
