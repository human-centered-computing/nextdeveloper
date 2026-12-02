package org.hcc.nextdeveloper.service.contracts;

import java.util.Map;
import java.util.Optional;
import org.hcc.nextdeveloper.core.contracts.NextRoadmapPort;
import org.springframework.stereotype.Component;

/**
 * Phase A mock reference adapter for canonical NextRoadmap project directories.
 * Read-only reference lookup; performs no live repository writes.
 */
@Component
public class MockNextRoadmapAdapter implements NextRoadmapPort {

    private static final String DISCLOSURE = "PHASE_A_MOCK_REFERENCE_ONLY_NO_LIVE_REPO_WRITE";

    private static final Map<String, RoadmapAnalysisRef> KNOWN = Map.of(
            "proj-nextcode-synthetic", new RoadmapAnalysisRef(
                    "proj-nextcode-synthetic", "NextCode/ANALYSIS.md", "synthetic-pilot-rev-1",
                    "SYNTHETIC_PILOT_REFERENCE", DISCLOSURE),
            "NextDeveloper", new RoadmapAnalysisRef(
                    "NextDeveloper", "NextDeveloper/FACTORY-FIRST-PLAN.md", "ND-P01-2026-12-01",
                    "CANONICAL_PLANNING_REFERENCE", DISCLOSURE),
            "NextHuman", new RoadmapAnalysisRef(
                    "NextHuman", "NextHuman/IMPLEMENTATION-BACKLOG.md", "NH-P02-2026-12-01",
                    "DEFERRED_PHASE_B_REFERENCE", DISCLOSURE)
    );

    @Override
    public Optional<RoadmapAnalysisRef> findCanonicalAnalysis(String projectId) {
        return Optional.ofNullable(KNOWN.get(projectId));
    }
}
