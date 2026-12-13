package dev.redeemedgem;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * The charges behind the Left slot (shown as 2/3 24s). Everybody starts full. Spending a charge starts the
 * recharge, and then one charge comes back every {@code intervalMs} until the player is full again.
 * Charges are worked out when asked, so nothing has to tick.
 */
public final class ChargeState {

    private static final class Entry {
        int charges;
        long nextAt;      // when the next charge arrives, 0 while full
    }

    private final Map<UUID, Entry> entries = new HashMap<>();

    private Entry entry(UUID id, int max) {
        return entries.computeIfAbsent(id, k -> {
            Entry e = new Entry();
            e.charges = max;
            return e;
        });
    }

    /** Hands out the charges that have recharged since the last look. */
    private void update(Entry e, int max, long intervalMs, long now) {
        if (e.charges > max) {
            e.charges = max;
        }
        while (e.charges < max && e.nextAt > 0 && now >= e.nextAt) {
            e.charges++;
            e.nextAt = e.charges < max ? e.nextAt + intervalMs : 0;
        }
        if (e.charges >= max) {
            e.nextAt = 0;
        } else if (e.nextAt == 0) {
            e.nextAt = now + intervalMs; // safety: never leave an empty slot without a recharge running
        }
    }

    public int charges(UUID id, int max, long intervalMs) {
        return charges(id, max, intervalMs, System.currentTimeMillis());
    }

    int charges(UUID id, int max, long intervalMs, long now) {
        Entry e = entry(id, max);
        update(e, max, intervalMs, now);
        return e.charges;
    }

    /** Milliseconds until the next charge arrives, 0 if the player is full. */
    public long msToNext(UUID id, int max, long intervalMs) {
        return msToNext(id, max, intervalMs, System.currentTimeMillis());
    }

    long msToNext(UUID id, int max, long intervalMs, long now) {
        Entry e = entry(id, max);
        update(e, max, intervalMs, now);
        return e.charges >= max ? 0 : Math.max(0, e.nextAt - now);
    }

    /** Spends {@code amount} charges. Returns false (and spends nothing) if the player doesn't have that many. */
    public boolean spend(UUID id, int amount, int max, long intervalMs) {
        return spend(id, amount, max, intervalMs, System.currentTimeMillis());
    }

    boolean spend(UUID id, int amount, int max, long intervalMs, long now) {
        Entry e = entry(id, max);
        update(e, max, intervalMs, now);
        if (amount <= 0 || e.charges < amount) {
            return false;
        }
        boolean wasFull = e.charges >= max;
        e.charges -= amount;
        if (wasFull) {
            e.nextAt = now + intervalMs; // the recharge starts with the first charge spent
        }
        return true;
    }

    public void reset(UUID id) {
        entries.remove(id);
    }
}
