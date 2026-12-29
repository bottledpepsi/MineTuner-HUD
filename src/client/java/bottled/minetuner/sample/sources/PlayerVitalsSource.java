package bottled.minetuner.sample.sources;

import bottled.minetuner.MineTunerDataHolder;
import bottled.minetuner.config.MineTunerConfig;
import bottled.minetuner.sample.Cadence;
import bottled.minetuner.sample.SamplingContext;
import bottled.minetuner.sample.StatSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;

import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;

/**
 * Player vital stats.
 */
public final class PlayerVitalsSource implements StatSource {

    private static final Set<MineTunerConfig.Stat> FEEDS = Collections.unmodifiableSet(EnumSet.of(
            MineTunerConfig.Stat.HEALTH, MineTunerConfig.Stat.HUNGER, MineTunerConfig.Stat.SATURATION,
            MineTunerConfig.Stat.ARMOR, MineTunerConfig.Stat.AIR, MineTunerConfig.Stat.XP_LEVEL,
            MineTunerConfig.Stat.XP_PROGRESS, MineTunerConfig.Stat.GAME_MODE,
            MineTunerConfig.Stat.SELECTED_SLOT, MineTunerConfig.Stat.HELD_ITEM,
            MineTunerConfig.Stat.VERTICAL_SPEED));
    /**
     * Converting the hover-name Component to a String allocates, so it is cached by
     * (slot, item) and refreshed every {@link #NAME_REFRESH_TICKS} ticks to pick up a rename.
     */
    private static final int NAME_REFRESH_TICKS = 20;
    private int cachedSlot = -1;
    private Object cachedItem;
    private String cachedName = "";
    private int ticksSinceNameRefresh = 0;

    /** Lower-cased once, not every tick. */
    private static final String[] GAME_TYPE_NAMES = Arrays.stream(GameType.values())
            .map(value -> value.name().toLowerCase(java.util.Locale.ROOT)).toArray(String[]::new);

    private static String gameTypeName(GameType type) {
        return GAME_TYPE_NAMES[type.ordinal()];
    }

    private String heldItemName(ItemStack held, int slot) {
        if (held.isEmpty()) {
            cachedItem = null;
            cachedName = "";
            return "";
        }
        ticksSinceNameRefresh++;
        if (slot != cachedSlot || held.getItem() != cachedItem || ticksSinceNameRefresh >= NAME_REFRESH_TICKS) {
            cachedSlot = slot;
            cachedItem = held.getItem();
            cachedName = held.getHoverName().getString();
            ticksSinceNameRefresh = 0;
        }
        return cachedName;
    }

    @Override
    public String id() {
        return "player_vitals";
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
        var player = ctx.player();

        MineTunerDataHolder.health = player.getHealth();
        MineTunerDataHolder.maxHealth = player.getMaxHealth();
        var food = player.getFoodData();
        MineTunerDataHolder.hunger = food.getFoodLevel();
        MineTunerDataHolder.saturation = food.getSaturationLevel();
        MineTunerDataHolder.armor = player.getArmorValue();
        MineTunerDataHolder.air = player.getAirSupply();
        MineTunerDataHolder.maxAir = player.getMaxAirSupply();

        MineTunerDataHolder.xpLevel = player.experienceLevel;
        MineTunerDataHolder.xpProgress = player.experienceProgress;

        var interaction = ctx.mc().gameMode;
        var mode = interaction != null ? interaction.getPlayerMode() : null;
        MineTunerDataHolder.gameMode = mode != null ? gameTypeName(mode) : "";

        int slot = player.getInventory().getSelectedSlot();
        MineTunerDataHolder.selectedSlot = slot;
        ItemStack held = player.getMainHandItem();
        MineTunerDataHolder.heldItemName = heldItemName(held, slot);

        // Vertical speed lives here (not in PlayerPositionSource, which computes
        // horizontal-only speed from dx/dz) since it's grouped with the other
        // per-frame player-vitals reads rather than the position/facing block.
        // Vehicle-aware for the same reason as SPEED — see SourceMath.
        MineTunerDataHolder.verticalSpeedBps =
                (float) (SourceMath.effectiveDeltaMovement(player).y * 20.0);
    }
}
