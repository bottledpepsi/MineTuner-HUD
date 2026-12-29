package bottled.minetuner.sample.sources;

import bottled.minetuner.MineTunerDataHolder;
import bottled.minetuner.config.MineTunerConfig.Stat;
import bottled.minetuner.core.PlayerMath;
import bottled.minetuner.sample.DemandTracker;
import bottled.minetuner.sample.Cadence;
import bottled.minetuner.sample.SamplingContext;
import bottled.minetuner.sample.StatSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.util.Collections;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** The player's own inventory. */
public final class ItemSource implements StatSource {

    private static final Set<Stat> FEEDS = Collections.unmodifiableSet(EnumSet.of(
            Stat.DURABILITY, Stat.ARMOR_DUR, Stat.OFFHAND, Stat.STACK_SIZE, Stat.EMPTY_SLOTS,
            Stat.COOLDOWNS));

    private static final EquipmentSlot[] ARMOR =
            {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

    @Override
    public String id() {
        return "items";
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
        ItemStack held = player.getMainHandItem();
        ItemStack off = player.getOffhandItem();
        if (DemandTracker.needs(Stat.DURABILITY)) put(Stat.DURABILITY, durability(held));

        if (DemandTracker.needs(Stat.ARMOR_DUR)) put(Stat.ARMOR_DUR, worstArmor(player));
        if (DemandTracker.needs(Stat.OFFHAND)) {
            put(Stat.OFFHAND, off.isEmpty() ? null
                    : off.getHoverName().getString() + (off.getCount() > 1 ? " x" + off.getCount() : ""));
        }
        boolean stack = DemandTracker.needs(Stat.STACK_SIZE);
        boolean slots = DemandTracker.needs(Stat.EMPTY_SLOTS);
        boolean cooldowns = DemandTracker.needs(Stat.COOLDOWNS);
        if (!stack && !slots && !cooldowns) return;
        List<ItemStack> main = player.getInventory().getNonEquipmentItems();
        if (stack || slots) {
            int empty = 0, total = matching(off, held);
            for (ItemStack item : main) {
                if (item.isEmpty()) empty++;
                total += matching(item, held);
            }
            put(Stat.STACK_SIZE, held.isEmpty() ? null : total);
            put(Stat.EMPTY_SLOTS, empty);
        }
        if (cooldowns) {
            Set<String> lines = null; // one entry however many stacks of the item there are
            for (int i = 0; i <= 9; i++) { // the hotbar, then the offhand
                ItemStack item = i < 9 ? main.get(i) : off;
                if (item.isEmpty()) continue;
                float left = player.getCooldowns().getCooldownPercent(item, 0f);
                if (left <= 0f) continue;
                if (lines == null) lines = new LinkedHashSet<>();
                lines.add(item.getHoverName().getString() + " " + Math.round(left * 100) + "%");
            }
            put(Stat.COOLDOWNS, lines == null ? null : String.join(", ", lines));
        }
    }

    private static Double worstArmor(Player player) {
        Double worst = null;
        for (EquipmentSlot slot : ARMOR) {
            Double d = durability(player.getItemBySlot(slot));
            if (d != null && (worst == null || d < worst)) worst = d;
        }
        return worst;
    }

    private static int matching(ItemStack stack, ItemStack held) {
        return !held.isEmpty() && ItemStack.isSameItemSameComponents(stack, held) ? stack.getCount() : 0;
    }

    private static Double durability(ItemStack stack) {
        return stack.isDamageableItem()
                ? PlayerMath.durabilityPercent(stack.getDamageValue(), stack.getMaxDamage()) : null;
    }

    private static void put(Stat stat, Object value) {
        MineTunerDataHolder.put(stat, value);
    }
}
