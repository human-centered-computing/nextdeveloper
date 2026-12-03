package org.hcc.nextdeveloper.service.config;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Set;
import org.hcc.nextdeveloper.core.model.ActionType;
import org.hcc.nextdeveloper.core.model.ActorType;
import org.hcc.nextdeveloper.core.model.DataClassification;
import org.hcc.nextdeveloper.core.model.PermissionGrant;
import org.hcc.nextdeveloper.core.model.Role;
import org.hcc.nextdeveloper.service.persistence.GrantJdbcRepository;
import org.hcc.nextdeveloper.service.security.ActorAuthenticationService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Idempotently seeds synthetic pilot actors and scoped grants on startup when enabled.
 * Uses synthetic identities only; no real personal data or production credentials.
 */
@Component
public class SyntheticPilotSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(SyntheticPilotSeeder.class);

    public static final String DEFAULT_SYNTHETIC_PROJECT = "proj-nextcode-synthetic";
    public static final String OTHER_SYNTHETIC_PROJECT = "proj-other-synthetic";

    private final PilotProperties properties;
    private final JdbcClient jdbc;
    private final GrantJdbcRepository grantRepository;
    private final Clock clock;

    public SyntheticPilotSeeder(
            PilotProperties properties,
            JdbcClient jdbc,
            GrantJdbcRepository grantRepository,
            Clock clock
    ) {
        this.properties = properties;
        this.jdbc = jdbc;
        this.grantRepository = grantRepository;
        this.clock = clock;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (!properties.isSeedSyntheticActors()) {
            return;
        }
        Instant now = clock.instant();
        Instant expiresAt = now.plus(Duration.ofDays(30));

        seedActor("human-maintainer-1", "Synthetic Maintainer", ActorType.HUMAN,
                token("maintainer", "pilot-maint-token-01"), now);
        seedActor("orch-human-1", "Synthetic Orchestrator", ActorType.HUMAN,
                token("orchestrator", "pilot-orch-token-01"), now);
        seedActor("human-dev-1", "Synthetic Developer", ActorType.HUMAN,
                token("developer", "pilot-dev-token-01"), now);
        seedActor("human-uploader-1", "Synthetic Uploader", ActorType.HUMAN,
                token("uploader", "pilot-uploader-token-01"), now);
        seedActor("ai-worker-codex-sim", "Synthetic AI Codex Worker", ActorType.AI_WORKLOAD,
                token("ai-codex", "pilot-ai-codex-token-01"), now);
        seedActor("ai-worker-gemini-sim", "Synthetic AI Gemini Worker", ActorType.AI_WORKLOAD,
                token("ai-gemini", "pilot-ai-gemini-token-01"), now);
        seedActor("human-sec-reviewer-1", "Independent Security/Test Reviewer", ActorType.HUMAN,
                token("reviewer", "pilot-reviewer-token-01"), now);
        seedActor("human-approver-1", "Independent Human Approver", ActorType.HUMAN,
                token("approver", "pilot-approver-token-01"), now);
        seedActor("human-other-proj", "Other Project Developer", ActorType.HUMAN,
                token("other-project", "pilot-other-token-01"), now);

        Set<DataClassification> stdClasses = Set.of(DataClassification.PUBLIC, DataClassification.INTERNAL);
        Set<DataClassification> confClasses = Set.of(
                DataClassification.PUBLIC, DataClassification.INTERNAL, DataClassification.CONFIDENTIAL);

        seedGrant(new PermissionGrant("seed-grant-maint", "human-maintainer-1", DEFAULT_SYNTHETIC_PROJECT,
                Role.HUMAN_APPROVER,
                Set.of(ActionType.PROPOSE_TASK, ActionType.APPROVE_SCOPE, ActionType.ISSUE_GRANT,
                        ActionType.REVOKE_GRANT, ActionType.STOP_OR_BLOCK, ActionType.CANCEL_TASK,
                        ActionType.REQUEST_CHANGES),
                confClasses, null, now, expiresAt, false, "human-maintainer-1"));

        seedGrant(new PermissionGrant("seed-grant-orch", "orch-human-1", DEFAULT_SYNTHETIC_PROJECT,
                Role.ORCHESTRATOR,
                Set.of(ActionType.PROPOSE_TASK, ActionType.ASSIGN_TASK),
                confClasses, null, now, expiresAt, false, "human-maintainer-1"));

        seedGrant(new PermissionGrant("seed-grant-dev", "human-dev-1", DEFAULT_SYNTHETIC_PROJECT,
                Role.DEVELOPER,
                Set.of(ActionType.START_WORK, ActionType.EXECUTE_AI, ActionType.SUBMIT_REVISION),
                confClasses, null, now, expiresAt, false, "human-maintainer-1"));

        seedGrant(new PermissionGrant("seed-grant-uploader", "human-uploader-1", DEFAULT_SYNTHETIC_PROJECT,
                Role.DEVELOPER,
                Set.of(ActionType.START_WORK, ActionType.SUBMIT_REVISION),
                stdClasses, null, now, expiresAt, false, "human-maintainer-1"));

        seedGrant(new PermissionGrant("seed-grant-ai-codex", "ai-worker-codex-sim", DEFAULT_SYNTHETIC_PROJECT,
                Role.DEVELOPER,
                Set.of(ActionType.START_WORK, ActionType.EXECUTE_AI, ActionType.SUBMIT_REVISION),
                stdClasses, null, now, expiresAt, false, "human-maintainer-1"));

        seedGrant(new PermissionGrant("seed-grant-ai-gemini", "ai-worker-gemini-sim", DEFAULT_SYNTHETIC_PROJECT,
                Role.DEVELOPER,
                Set.of(ActionType.START_WORK, ActionType.EXECUTE_AI, ActionType.SUBMIT_REVISION),
                confClasses, null, now, expiresAt, false, "human-maintainer-1"));

        seedGrant(new PermissionGrant("seed-grant-reviewer", "human-sec-reviewer-1", DEFAULT_SYNTHETIC_PROJECT,
                Role.SECURITY_SPECIALIST,
                Set.of(ActionType.RECORD_INDEPENDENT_CHECK),
                confClasses, null, now, expiresAt, false, "human-maintainer-1"));

        seedGrant(new PermissionGrant("seed-grant-approver", "human-approver-1", DEFAULT_SYNTHETIC_PROJECT,
                Role.HUMAN_APPROVER,
                Set.of(ActionType.APPROVE_HUMAN_DECISION, ActionType.DELIVER_SIMULATED,
                        ActionType.REQUEST_CHANGES, ActionType.STOP_OR_BLOCK, ActionType.CANCEL_TASK),
                confClasses, null, now, expiresAt, false, "human-maintainer-1"));

        seedGrant(new PermissionGrant("seed-grant-other", "human-other-proj", OTHER_SYNTHETIC_PROJECT,
                Role.DEVELOPER,
                Set.of(ActionType.PROPOSE_TASK, ActionType.START_WORK, ActionType.SUBMIT_REVISION),
                stdClasses, null, now, expiresAt, false, "human-maintainer-1"));

        // One independently scoped demonstration identity per module; no shared all-role account.
        for (Role role : Role.values()) {
            String key = role.name().toLowerCase(java.util.Locale.ROOT);
            String actorId = "demo-" + key;
            seedActor(actorId, "Demo " + role.name(), ActorType.HUMAN,
                    token(actorId, "pilot-" + key + "-demo-only"), now);
            Set<ActionType> actions = role.isHumanOnly()
                    ? Set.of(ActionType.APPROVE_HUMAN_DECISION)
                    : Set.of(ActionType.START_WORK, ActionType.EXECUTE_AI, ActionType.SUBMIT_REVISION);
            seedGrant(new PermissionGrant("seed-module-" + key, actorId, DEFAULT_SYNTHETIC_PROJECT,
                    role, actions, stdClasses, null, now, expiresAt, false, "human-maintainer-1"));
        }

        log.info("Synthetic pilot actors and scoped grants verified (project={}).", DEFAULT_SYNTHETIC_PROJECT);
    }

    private String token(String key, String fallback) {
        return properties.getTokens().getOrDefault(key, fallback);
    }

    private void seedActor(String actorId, String displayName, ActorType actorType, String rawToken, Instant now) {
        Integer count = jdbc.sql("SELECT COUNT(*) FROM actors WHERE actor_id = :actorId")
                .param("actorId", actorId)
                .query(Integer.class)
                .single();
        if (count != null && count > 0) {
            return;
        }
        jdbc.sql("""
                INSERT INTO actors (actor_id, display_name, actor_type, token_hash, active, created_at)
                VALUES (:actorId, :displayName, :actorType, :tokenHash, TRUE, :createdAt)
                """)
                .param("actorId", actorId)
                .param("displayName", displayName)
                .param("actorType", actorType.name())
                .param("tokenHash", ActorAuthenticationService.hashToken(rawToken))
                .param("createdAt", Timestamp.from(now))
                .update();
    }

    private void seedGrant(PermissionGrant grant) {
        if (!grantRepository.exists(grant.grantId())) {
            grantRepository.save(grant);
        }
    }
}
