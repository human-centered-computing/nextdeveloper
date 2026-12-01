package org.hcc.nextdeveloper.service.contracts;

import java.time.Clock;
import org.hcc.nextdeveloper.core.contracts.NextHumanOversightPort;
import org.springframework.stereotype.Component;

/**
 * Phase A deferred adapter for NextHuman independent oversight (Phase B).
 * Explicitly reports UNAVAILABLE_DEFERRED and NEVER fabricates a positive human-centeredness pass.
 */
@Component
public class DeferredNextHumanOversightAdapter implements NextHumanOversightPort {

    private final Clock clock;

    public DeferredNextHumanOversightAdapter(Clock clock) {
        this.clock = clock;
    }

    @Override
    public ReviewResponse requestIndependentAssessment(ReviewRequest request) {
        return new ReviewResponse(
                request.requestId(),
                CONTRACT_VERSION,
                AvailabilityStatus.UNAVAILABLE_DEFERRED,
                false,
                "NextHuman Phase B independent oversight service is not active in Phase A; "
                        + "this response is NOT a positive human-centeredness evaluation.",
                "INDEPENDENT_HUMAN_REVIEW_AND_DETERMINISTIC_CHECKS_REQUIRED",
                clock.instant()
        );
    }
}
