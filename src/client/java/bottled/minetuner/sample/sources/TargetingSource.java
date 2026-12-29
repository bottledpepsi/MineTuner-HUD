package bottled.minetuner.sample.sources;

import bottled.minetuner.MineTunerDataHolder;
import bottled.minetuner.config.MineTunerConfig;
import bottled.minetuner.sample.Cadence;
import bottled.minetuner.sample.SamplingContext;
import bottled.minetuner.sample.StatSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;

import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;

/**
 * What's under the crosshair (block or entity), plus whether the player is.
 */
public final class TargetingSource implements StatSource {

    private static final Set<MineTunerConfig.Stat> FEEDS = Collections.unmodifiableSet(EnumSet.of(
            MineTunerConfig.Stat.LOOKING_AT, MineTunerConfig.Stat.MOVING));
    /**
     * Below this speed (in bps), floating-point jitter from slope/edge physics can
     * make a genuinely stationary player flicker "moving" — hence the epsilon.
     */
    private static final double MOVING_EPSILON = 0.01;

    /** Names are read again this often, to follow renames and language changes. */
    private static final int NAME_REFRESH_TICKS = 20;

    private int ticksSinceRefresh;
    private Object cachedBlockState;
    private String cachedBlockName = "";
    // The object, not its ID: another world can reuse an ID.
    private Entity cachedEntity;
    private String cachedEntityName = "";

    @Override
    public String id() {
        return "targeting";
    }

    @Override
    public Set<MineTunerConfig.Stat> feeds() {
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
        HitResult hit = ctx.mc().hitResult;
        if (++ticksSinceRefresh >= NAME_REFRESH_TICKS) {
            ticksSinceRefresh = 0;
            cachedBlockState = null;
            cachedEntity = null;
        }
        if (hit instanceof BlockHitResult blockHit && hit.getType() == HitResult.Type.BLOCK) {
            var state = ctx.hasLevel() ? ctx.level().getBlockState(blockHit.getBlockPos()) : null;
            MineTunerDataHolder.lookingAtKind = "block";
            if (state == null) {
                MineTunerDataHolder.lookingAtName = "";
            } else {
                // BlockStates are interned, so identity is a sound cache key for the block name.
                if (state != cachedBlockState) {
                    cachedBlockState = state;
                    cachedBlockName = state.getBlock().getName().getString();
                }
                MineTunerDataHolder.lookingAtName = cachedBlockName;
            }
        } else if (hit instanceof EntityHitResult entityHit && hit.getType() == HitResult.Type.ENTITY) {
            Entity target = entityHit.getEntity();
            MineTunerDataHolder.lookingAtKind = "entity";
            if (target != cachedEntity) {
                cachedEntity = target;
                cachedEntityName = target.getName().getString();
            }
            MineTunerDataHolder.lookingAtName = cachedEntityName;
        } else {
            MineTunerDataHolder.lookingAtKind = "";
            MineTunerDataHolder.lookingAtName = "";
            cachedEntity = null;
        }

        var player = ctx.player();
        var motion = SourceMath.effectiveDeltaMovement(player);
        double dx = motion.x;
        double dz = motion.z;
        MineTunerDataHolder.isMoving = (dx * dx + dz * dz) * (20.0 * 20.0)
                > MOVING_EPSILON * MOVING_EPSILON;
    }
}
