package com.legitbydefault.relay;

import java.util.ArrayList;
import java.util.List;

/** Keeps the newest entries from a newest-first message history. */
final class RelayMessageHistory {
    private RelayMessageHistory() {}

    static <T> ArrayList<T> retainNewest(List<T> newestFirst, int limit) {
        ArrayList<T> retained = new ArrayList<>();
        if (newestFirst == null || limit <= 0)
            return retained;
        int count = Math.min(newestFirst.size(), limit);
        for (int i = 0; i < count; ++i)
            retained.add(newestFirst.get(i));
        return retained;
    }
}
