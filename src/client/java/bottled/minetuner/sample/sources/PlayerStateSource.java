package bottled.minetuner.sample.sources;

import bottled.minetuner.MineTunerDataHolder;
import bottled.minetuner.config.MineTunerConfig.Stat;
import bottled.minetuner.core.PlayerMath;
import bottled.minetuner.sample.DemandTracker;
import bottled.minetuner.sample.Cadence;
import bottled.minetuner.sample.SamplingContext;
import bottled.minetuner.sample.StatSource;
import bottled.minetuner.stat.Translated;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;

import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;

/** Movement state, mount, attack and mining progress, XP and effects. */
public final class PlayerStateSource implements StatSource {

    private static final Translated ON = new Translated("gui.minetuner.menu.on");
    private static final Translated OFF = new Translated("gui.minetuner.menu.off");

    private static final Set<Stat> FEEDS = Collections.unmodifiableSet(EnumSet.of(
            Stat.SPRINTING, Stat.SNEAKING, Stat.MOVE_STATE, Stat.VEHICLE, Stat.MOUNT_HP, Stat.ATTACK_CD,
            Stat.BREAK_PROGRESS, Stat.ABSORPTION, Stat.XP_NEXT, Stat.XP_TOTAL, Stat.EFFECTS,
            Stat.DEATHS_SESSION));

    @Override
    public String id() {
        return "player_state";
    }

    @Override
    public Set<Stat> feeds() {
        return FEEDS;
    }

    @Override
    public Cadence cadence() {
        return Cadence.PER_TICK;
    }

    @Override
    public boolean isAvailable(SamplingContext ctx) {
        return ctx.hasPlayer();
    }

    @Override
    public void sample(SamplingContext ctx) {
        var player = ctx.player();
        put(Stat.SPRINTING, onOff(player.isSprinting()));
        put(Stat.SNEAKING, onOff(player.isShiftKeyDown()));
        String move = player.getAbilities().flying ? "flying"
                : player.isFallFlying() ? "gliding"
                : player.isSwimming() ? "swimming"
                : player.isVisuallyCrawling() ? "crawling" : null;
        put(Stat.MOVE_STATE, move == null ? null : new Translated("minetuner.move." + move));

        var vehicle = player.getVehicle();
        if (DemandTracker.needs(Stat.VEHICLE)) {
            put(Stat.VEHICLE, vehicle == null ? null : vehicle.getName().getString());
        }
        if (DemandTracker.needs(Stat.MOUNT_HP)) {
            put(Stat.MOUNT_HP, vehicle instanceof LivingEntity mount
                    ? (int) Math.ceil(mount.getHealth()) + "/" + (int) Math.ceil(mount.getMaxHealth()) : null);
        }

        put(Stat.ATTACK_CD, 100.0 * player.getAttackStrengthScale(0f));
        var mode = ctx.mc().gameMode;
        int stage = mode != null && mode.isDestroying() ? mode.getDestroyStage() : -1;
        put(Stat.BREAK_PROGRESS, stage < 0 ? null : stage * 10);

        put(Stat.ABSORPTION, (double) player.getAbsorptionAmount());
        int needed = player.getXpNeededForNextLevel();
        put(Stat.XP_NEXT, Math.max(0, needed - Math.round(player.experienceProgress * needed)));
        if (DemandTracker.needs(Stat.XP_TOTAL)) {
            put(Stat.XP_TOTAL, PlayerMath.totalXp(player.experienceLevel, player.experienceProgress, needed));
        }
        if (DemandTracker.needs(Stat.EFFECTS)) {
            put(Stat.EFFECTS, effects(player.getActiveEffects()));
        }
        put(Stat.DEATHS_SESSION, MineTunerDataHolder.deathsSession);
    }

    private static String effects(Iterable<MobEffectInstance> active) {
        var out = new StringBuilder();
        for (MobEffectInstance effect : active) {
            if (!out.isEmpty()) out.append(", ");
            out.append(effect.getEffect().value().getDisplayName().getString());
            if (effect.getAmplifier() > 0) out.append(' ').append(I18n.get("potion.potency." + effect.getAmplifier()));
            if (!effect.isInfiniteDuration()) out.append(' ').append(PlayerMath.minutesSeconds(effect.getDuration()));
        }
        return out.isEmpty() ? null : out.toString();
    }

    private static Translated onOff(boolean on) {
        return on ? ON : OFF;
    }

    private static void put(Stat stat, Object value) {
        MineTunerDataHolder.put(stat, value);
    }
}
