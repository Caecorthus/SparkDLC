package dev.caecorthus.sparkdlc.role.neutral.newyearpig;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.health.condition.BodyConditionService;
import dev.caecorthus.sparkdlc.mixin.role.neutral.newyearpig.NewYearPigPlayerAccessor;
import dev.caecorthus.sparkdlc.mixin.role.neutral.newyearpig.NewYearPigPlayerManagerAccessor;
import dev.caecorthus.sparkdlc.role.special.wraith.WraithStaminaService;
import dev.caecorthus.sparkdlc.timestop.api.TimeStops;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.minecraft.entity.Entity;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.player.PlayerModelPart;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.ChunkSectionPos;
import org.agmas.noellesroles.ModEffects;
import org.jetbrains.annotations.Nullable;

/** A round participant without a login, inventory save or player slot. / 不登录、不存背包、不占在线名额的对局成员。 */
public final class NewYearPigPlayer extends FakePlayer {
    private final NewYearPigBrain brain;
    private int lives = NewYearPigRules.LIVES;

    NewYearPigPlayer(ServerWorld world, GameProfile profile) {
        super(world, profile);
        ((NewYearPigPlayerAccessor) (Object) this).sparkdlc$setJoinInvulnerabilityTicks(0);
        getDataTracker().set(PLAYER_MODEL_PARTS, (byte) PlayerModelPart.HAT.getBitFlag());
        getAttributeInstance(EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE).setBaseValue(1.0D);
        getAttributeInstance(EntityAttributes.GENERIC_EXPLOSION_KNOCKBACK_RESISTANCE).setBaseValue(1.0D);
        brain = new NewYearPigBrain(this);
    }

    void prepare() {
        WraithStaminaService.ensureInfiniteStamina(this);
        addStatusEffect(new StatusEffectInstance(ModEffects.NO_COLLISION, StatusEffectInstance.INFINITE,
                0, false, false, false));
        brain.prepare(this);
    }

    @Override
    public void remove(RemovalReason reason) {
        super.remove(reason);
        NewYearPigPlayerManagerAccessor manager = (NewYearPigPlayerManagerAccessor) getServer().getPlayerManager();
        getAdvancementTracker().clearCriteria();
        manager.sparkdlc$getAdvancementTrackers().remove(getUuid(), getAdvancementTracker());
        manager.sparkdlc$getStatisticsMap().remove(getUuid(), getStatHandler());
    }

    @Override
    public void tick() {
        GameWorldComponent game = GameWorldComponent.KEY.get(getWorld());
        if (lives <= 0 || game.getGameStatus() != GameWorldComponent.GameStatus.ACTIVE || TimeStops.isHeld(this)) {
            return;
        }
        // Neither the packet handler nor PlayerManager ticks this player. / 此玩家不由网络处理器或在线玩家列表驱动。
        BodyConditionService.tick(this);
        if (lives > 0) {
            brain.tick(this);
            playerTick();
            // Updating a viewer visits every tracked entity. / 更新观察者会遍历所有追踪中的实体。
            if (!ChunkSectionPos.from(this).equals(getWatchedSection())) {
                getServerWorld().getChunkManager().updatePosition(this);
            }
        }
    }

    @Override
    public boolean isInvulnerableTo(DamageSource source) {
        // Fabric fake players normally reject even the vanilla hits routed to the body pool.
        // Fabric 假玩家默认连转入部位血量池的原版攻击也会拒绝。
        return lives <= 0 || isInvulnerable() || isRemoved();
    }

    @Override
    public boolean damage(DamageSource source, float amount) {
        if (amount > 0.0F && source.getAttacker() != null && !isInvulnerableTo(source)) {
            fleeFrom(source.getAttacker());
        }
        return super.damage(source, amount);
    }

    void fleeFrom(@Nullable Entity attacker) {
        brain.flee(this, attacker);
    }

    boolean spendLife() {
        return --lives > 0;
    }
}
