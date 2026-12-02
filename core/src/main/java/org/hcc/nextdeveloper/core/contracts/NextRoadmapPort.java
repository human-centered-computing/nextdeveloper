package org.hcc.nextdeveloper.core.contracts;

import java.util.Optional;

/**
 * Versioned Phase A contract seam for linking canonical NextRoadmap project analysis revisions
 * by stable project ID without duplicating analysis stores inside NextDeveloper.
 */
public interface NextRoadmapPort {

    String CONTRACT_VERSION = "v1-phase-a-seam";

    Optional<RoadmapAnalysisRef> findCanonicalAnalysis(String projectId);

    record RoadmapAnalysisRef(
            String projectId,
            String canonicalDirectory,
            String analysisRevision,
            String status,
            String sourceDisclosure
    ) {
    }
}
