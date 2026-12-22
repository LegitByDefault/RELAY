package com.legitbydefault.relay;

/** Keeps queued delivery-control traffic ahead of scheduled CW identification. */
final class CwControlPriorityPolicy {
    private CwControlPriorityPolicy() { }

    static boolean shouldStartCwId(boolean acknowledgementPending, boolean retryQueued,
            boolean manualIdPending, boolean automaticIdDue, boolean deliveryRetryDue) {
        return !acknowledgementPending && !retryQueued && !deliveryRetryDue
                && (manualIdPending || automaticIdDue);
    }
}
