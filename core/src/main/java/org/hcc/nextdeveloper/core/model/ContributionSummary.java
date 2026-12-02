package org.hcc.nextdeveloper.core.model;

import java.util.List;

/** Counts declared segments on one revision, never percentages of authorship or impact. */
public record ContributionSummary(String revisionId, long humanSegments, long aiSegments,
                                  long distinctHumanActors, long distinctAiActors, boolean hybrid,
                                  String verificationStatus) {
    public static ContributionSummary from(String revisionId, List<ContributionSegment> segments) {
        var distinct = segments.stream().distinct().toList();
        long human = distinct.stream().filter(s -> s.actorType() == ActorType.HUMAN).count();
        long ai = distinct.stream().filter(s -> s.actorType() == ActorType.AI_WORKLOAD).count();
        return new ContributionSummary(revisionId, human, ai,
                distinct.stream().filter(s -> s.actorType() == ActorType.HUMAN).map(ContributionSegment::actorId).distinct().count(),
                distinct.stream().filter(s -> s.actorType() == ActorType.AI_WORKLOAD).map(ContributionSegment::actorId).distinct().count(),
                human > 0 && ai > 0, "DECLARED_UNVERIFIED_NOT_AUTHORSHIP_OR_IMPACT");
    }
}
