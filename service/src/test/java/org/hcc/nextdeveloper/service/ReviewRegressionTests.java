package org.hcc.nextdeveloper.service;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.concurrent.*;
import org.hcc.nextdeveloper.core.contracts.*;
import org.hcc.nextdeveloper.core.exception.DomainRuleException;
import org.hcc.nextdeveloper.core.model.*;
import org.hcc.nextdeveloper.service.application.FactoryWorkflowService;
import org.hcc.nextdeveloper.service.persistence.TaskJdbcRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
class ReviewRegressionTests {
    @Autowired FactoryWorkflowService service;
    @Autowired TaskJdbcRepository repository;
    @Autowired PlatformTransactionManager transactions;
    private ActorPrincipal human(String id) { return new ActorPrincipal(id, id, ActorType.HUMAN); }
    private TaskSpec spec(String id) {
        return new TaskSpec(id, "request-" + id, "proj-nextcode-synthetic", "example/product", "a".repeat(40),
                "Review regression", "Status command", "Verify review fixes", "Unverified", "Checks pass", "v1",
                DataClassification.INTERNAL, "Synthetic test", BigDecimal.TEN, 10, "human-maintainer-1",
                Role.DEVELOPER, "policy", Set.of(CheckType.AUTOMATED_TESTS), true);
    }
    private void propose(String id) {
        service.proposeTask(human("orch-human-1"), "prop-" + id, spec(id));
    }
    @Test void competingMutationsWaitAndReevaluateCommittedState() throws Exception {
        String id = "review-concurrent-scope";
        propose(id);
        var firstMutated = new CountDownLatch(1);
        var releaseFirst = new CountDownLatch(1);
        var secondStarted = new CountDownLatch(1);
        var pool = Executors.newFixedThreadPool(2);
        try {
            Future<?> first = pool.submit(() -> new TransactionTemplate(transactions).execute(status -> {
                service.approveScope(human("human-maintainer-1"), id, "scope-first", "First decision");
                firstMutated.countDown();
                try { assertTrue(releaseFirst.await(5, TimeUnit.SECONDS)); }
                catch (InterruptedException ex) { throw new IllegalStateException(ex); }
                return null;
            }));
            assertTrue(firstMutated.await(5, TimeUnit.SECONDS));
            Future<?> second = pool.submit(() -> {
                secondStarted.countDown();
                return service.approveScope(human("human-maintainer-1"), id, "scope-second", "Competing decision");
            });
            assertTrue(secondStarted.await(5, TimeUnit.SECONDS));
            assertThrows(TimeoutException.class, () -> second.get(200, TimeUnit.MILLISECONDS));
            releaseFirst.countDown();
            first.get(5, TimeUnit.SECONDS);
            ExecutionException failure = assertThrows(ExecutionException.class, () -> second.get(5, TimeUnit.SECONDS));
            assertInstanceOf(DomainRuleException.class, failure.getCause());
            assertEquals(DomainRuleException.ErrorCode.INVALID_STATE_TRANSITION,
                    ((DomainRuleException) failure.getCause()).getCode());
            var task = repository.findById(id).orElseThrow();
            assertEquals(WorkflowState.SCOPED, task.getState());
            assertEquals(1, task.getAuditTrail().stream().filter(e -> e.eventType().equals("SCOPE_APPROVED")).count());
        } finally { releaseFirst.countDown(); pool.shutdownNow(); }
    }
    @Test void humanStopAndCancelPreventFurtherAiExecution() {
        for (var decision : List.of(DecisionType.STOP_BLOCK, DecisionType.REJECT_CANCEL)) {
            String id = "review-stop-" + decision;
            propose(id);
            service.approveScope(human("human-maintainer-1"), id, "scope-" + id, "Scoped");
            service.assignTask(human("orch-human-1"), id, "assign-" + id,
                    new TaskAssignment("assignment-" + id, id, spec(id).projectId(), AssignmentMode.HUMAN_ONLY,
                            List.of(new ParticipantSegment("human-dev-1", ActorType.HUMAN, Role.DEVELOPER,
                                    "Synthetic code", "author", null, null)), "human-maintainer-1", "orch-human-1",
                            Instant.now(), Instant.now().plusSeconds(3600)));
            service.startWork(human("human-dev-1"), id, "start-" + id);
            service.submitRevision(human("human-dev-1"), id, "submit-" + id, "artifact-" + id, "r1", "sha256:synthetic",
                    List.of(new ContributionSegment("human-dev-1", ActorType.HUMAN, Role.DEVELOPER,
                            "Code", null, null, false)), "Synthetic revision");
            service.recordHumanDecision(human("human-maintainer-1"), id, "stop-" + id, "r1", decision,
                    "Human stopped task", "Synthetic regression");
            var request = new AiExecutionRequest("ai-" + id, id, spec(id).projectId(), spec(id).sourceRevision(),
                    Role.DEVELOPER, "Must not execute", Set.of(AiCapability.CODE_GENERATION),
                    DataClassification.INTERNAL, BigDecimal.TEN, 1);
            var failure = assertThrows(DomainRuleException.class,
                    () -> service.executeAiProvider(human("human-dev-1"), id, "mock-codex", request));
            assertEquals(DomainRuleException.ErrorCode.INVALID_STATE_TRANSITION, failure.getCode());
            assertTrue(repository.findAiExecutions(id).isEmpty());
        }
    }
}
