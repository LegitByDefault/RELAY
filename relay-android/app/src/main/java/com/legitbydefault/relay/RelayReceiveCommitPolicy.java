package com.legitbydefault.relay;

/** Keeps duplicate suppression and receipt persistence in one caller-controlled operation. */
final class RelayReceiveCommitPolicy {
    private RelayReceiveCommitPolicy() { }

    /**
     * Remembers a new packet and immediately invokes its persistence action.
     * The caller must run this on the same serialized thread as lifecycle saves.
     *
     * @return true when this was a new packet and persistence was invoked.
     */
    static boolean acceptAndPersist(RelayReceiveDedupCache cache, String sender,
            String messageId, long nowMillis, Runnable persist) {
        if (cache == null) throw new IllegalArgumentException("Deduplication cache is required");
        if (persist == null) throw new IllegalArgumentException("Persistence action is required");
        if (cache.isDuplicateOrRemember(sender, messageId, nowMillis)) return false;
        persist.run();
        return true;
    }
}
