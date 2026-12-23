package de.challengeplugin.core;

import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayDeque;
import java.util.function.BooleanSupplier;
import java.util.logging.Level;

/** Verteilt große Blockänderungen auf viele Ticks, damit der Server flüssig bleibt. */
public final class BlockQueue {
    private static final long BUDGET_NANOS = 8_000_000L;
    private static final int MAX_JOBS = 20_000;

    private record Job(Object owner, BooleanSupplier step) {}

    private final ArrayDeque<Job> jobs = new ArrayDeque<>();

    public BlockQueue(JavaPlugin plugin) {
        plugin.getServer().getScheduler().runTaskTimer(plugin, () -> {
            long end = System.nanoTime() + BUDGET_NANOS;
            while (!jobs.isEmpty() && System.nanoTime() < end) {
                Job j = jobs.poll();
                try {
                    if (!j.step.getAsBoolean()) jobs.add(j);
                } catch (RuntimeException e) {
                    plugin.getLogger().log(Level.WARNING, "Blockänderung fehlgeschlagen", e);
                }
            }
        }, 1, 1);
    }

    /** @param step ein kleiner Arbeitsschritt; liefert true, wenn alles erledigt ist */
    public void add(Object owner, BooleanSupplier step) {
        if (jobs.size() < MAX_JOBS) jobs.add(new Job(owner, step));
    }

    public int size() { return jobs.size(); }

    public void clear(Object owner) { jobs.removeIf(j -> owner == null || j.owner == owner); }
}
