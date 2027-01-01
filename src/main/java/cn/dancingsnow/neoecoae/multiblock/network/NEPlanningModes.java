package cn.dancingsnow.neoecoae.multiblock.network;

import appeng.api.networking.IGrid;
import cn.dancingsnow.neoecoae.api.me.network.ECOCraftingNetworkSettings;
import cn.dancingsnow.neoecoae.grid.NEMachineLookup;
import java.util.Arrays;
import java.util.concurrent.atomic.AtomicLong;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import org.jetbrains.annotations.Nullable;

/** One choice per frequency. Only a manual edit advances the revision, never a grid join or save. */
public final class NEPlanningModes {
    public interface Host {
        int getNetworkFrequency();

        NEPlanningModes getPlanningModes();

        void planningModeChanged();

        default boolean isLocallyIgnoringPatternSubstitutions() {
            return getPlanningModes().lite(getNetworkFrequency());
        }

        default void applyNetworkIgnoringPatternSubstitutions(boolean lite) {
            getPlanningModes().edit(getNetworkFrequency(), lite);
            planningModeChanged();
        }

        default void togglePlanningMode(@Nullable IGrid grid) {
            var settings = ECOCraftingNetworkSettings.of(grid);
            if (settings == null) {
                applyNetworkIgnoringPatternSubstitutions(!isLocallyIgnoringPatternSubstitutions());
                return;
            }
            int frequency = getNetworkFrequency();
            boolean lite = settings.neoecoae$isIgnoringPatternSubstitutions(frequency);
            settings.neoecoae$setIgnoringPatternSubstitutions(frequency, !lite);
        }
    }

    private static final String HISTORY = "ecoPlanningModes";
    private static final String LEGACY_LITE = "liteCraftingMode";
    private static final AtomicLong LAST_EDIT = new AtomicLong();
    private static final Choice DEFAULT = new Choice(true, 0);
    private final Choice[] choices = new Choice[NEFrequencyAllocator.FREQUENCY_COUNT];

    private record Choice(boolean lite, long revision) {
        boolean supersedes(Choice other) {
            // Old worlds have no edit history. An enabled deep mode wins over an untouched default.
            return revision > other.revision || revision == other.revision && !lite && other.lite;
        }
    }

    public NEPlanningModes() {
        Arrays.fill(choices, DEFAULT);
    }

    public boolean lite(int frequency) {
        return choices[NEFrequencyAllocator.normalize(frequency) - 1].lite();
    }

    public void edit(int frequency, boolean lite) {
        long revision = LAST_EDIT.updateAndGet(previous -> Math.max(previous + 1, System.currentTimeMillis()));
        choices[NEFrequencyAllocator.normalize(frequency) - 1] = new Choice(lite, revision);
    }

    private boolean merge(NEPlanningModes other) {
        boolean changed = false;
        for (int index = 0; index < choices.length; index++) {
            var incoming = other.choices[index];
            if (incoming.supersedes(choices[index])) {
                choices[index] = incoming;
                changed = true;
            }
        }
        return changed;
    }

    public void attach(IGrid grid, Host host) {
        if (merge(host.getPlanningModes())) {
            publish(grid);
        }
        // AE2 can notify the service before the new node is visible in getMachines.
        sync(host);
    }

    /** Replicate the four independent slots on ECO hosts so an empty frequency survives a reload. */
    public void publish(IGrid grid) {
        for (var host : NEMachineLookup.getMachines(grid, Host.class)) {
            sync(host);
        }
    }

    private void sync(Host host) {
        if (host.getPlanningModes().merge(this)) {
            host.planningModeChanged();
        }
    }

    public void save(CompoundTag tag, int frequency) {
        tag.putBoolean(LEGACY_LITE, lite(frequency));
        var history = new CompoundTag();
        for (int index = 0; index < choices.length; index++) {
            var choice = choices[index];
            if (choice.equals(DEFAULT)) {
                continue;
            }
            var entry = new CompoundTag();
            entry.putBoolean("lite", choice.lite());
            entry.putLong("revision", choice.revision());
            history.put(Integer.toString(index + 1), entry);
        }
        tag.put(HISTORY, history);
    }

    public void load(CompoundTag tag, int frequency) {
        Arrays.fill(choices, DEFAULT);
        if (!tag.contains(HISTORY, Tag.TAG_COMPOUND)) {
            if (tag.contains(LEGACY_LITE, Tag.TAG_BYTE) && !tag.getBoolean(LEGACY_LITE)) {
                int saved = tag.contains("networkFrequency", Tag.TAG_INT) ? tag.getInt("networkFrequency") : frequency;
                int channel = saved >= 1 && saved <= choices.length ? saved : NEFrequencyAllocator.DEFAULT_FREQUENCY;
                choices[channel - 1] = new Choice(false, 0);
            }
            return;
        }
        var history = tag.getCompound(HISTORY);
        for (int index = 0; index < choices.length; index++) {
            var entry = history.getCompound(Integer.toString(index + 1));
            long revision = entry.getLong("revision");
            if (!entry.contains("lite", Tag.TAG_BYTE) || revision < 0 || revision == Long.MAX_VALUE) {
                continue;
            }
            choices[index] = new Choice(entry.getBoolean("lite"), revision);
            LAST_EDIT.accumulateAndGet(revision, Math::max);
        }
    }
}
