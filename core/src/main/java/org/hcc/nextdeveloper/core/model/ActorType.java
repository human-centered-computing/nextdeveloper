package org.hcc.nextdeveloper.core.model;

/**
 * Distinct principal categories. Hybrid work is modeled as a collaboration
 * between named HUMAN and AI_WORKLOAD principals, never a shared identity.
 */
public enum ActorType {
    HUMAN,
    AI_WORKLOAD
}
