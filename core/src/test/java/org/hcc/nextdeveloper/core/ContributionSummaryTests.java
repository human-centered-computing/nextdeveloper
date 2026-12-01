package org.hcc.nextdeveloper.core;

import java.util.List;
import org.hcc.nextdeveloper.core.model.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ContributionSummaryTests {
    @Test void hybridCountsDistinctDeclarationsWithoutInflatingReplayOrUploaderCredit() {
        var human = new ContributionSegment("person", ActorType.HUMAN, Role.DEVELOPER, "Design", null, null, false);
        var ai = new ContributionSegment("worker", ActorType.AI_WORKLOAD, Role.DEVELOPER, "Code", "gemini", "declared", false);
        var summary = ContributionSummary.from("revision-2", List.of(human, ai, ai));
        assertEquals(1, summary.humanSegments());
        assertEquals(1, summary.aiSegments());
        assertEquals(1, summary.distinctHumanActors());
        assertEquals(1, summary.distinctAiActors());
        assertTrue(summary.hybrid());
        assertTrue(summary.verificationStatus().contains("UNVERIFIED"));
    }
    @Test void noEvidenceDoesNotInventHumanParticipation() {
        var summary = ContributionSummary.from(null, List.of());
        assertEquals(0, summary.humanSegments());
        assertEquals(0, summary.aiSegments());
        assertFalse(summary.hybrid());
    }
}
