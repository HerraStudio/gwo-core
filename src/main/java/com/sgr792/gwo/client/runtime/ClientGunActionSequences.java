package com.sgr792.gwo.client.runtime;

import com.sgr792.gwo.network.ModPayloads;

/** Monotonic client request ids used to reject delayed or stale gun-action responses. */
public final class ClientGunActionSequences {
    private ClientGunActionSequences() {
    }

    public static long next(String identityId) {
        long requestId = ActionSequenceClock.next();
        ModPayloads.markClientRequest(identityId, requestId);
        return requestId;
    }
}
