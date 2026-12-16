package org.hcc.nextdeveloper.service;

import java.math.BigDecimal;
import java.nio.file.*;
import java.time.*;
import java.util.*;
import tools.jackson.databind.ObjectMapper;
import org.hcc.nextdeveloper.core.contracts.*;
import org.hcc.nextdeveloper.core.model.*;
import org.hcc.nextdeveloper.core.exception.DomainRuleException;
import org.hcc.nextdeveloper.service.application.*;
import org.hcc.nextdeveloper.service.contracts.DeliveryBridgeClient;
import org.hcc.nextdeveloper.service.persistence.*;
import org.hcc.nextdeveloper.service.provider.AiProviderRouter;
import org.hcc.nextdeveloper.service.worker.RemoteTestRunnerClient;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.ActiveProfiles;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

@SpringBootTest(properties="nextdeveloper.delivery.enabled=true")
@ActiveProfiles("test")
class DeliveryWorkflowTests {
    @Autowired DeliveryWorkflowService delivery;
    @Autowired DeliveryGate gate;
    @Autowired FactoryWorkflowService workflow;
    @Autowired FactoryPipelineOrchestrator pipeline;
    @Autowired ModuleReportService reports;
    @Autowired ObjectMapper mapper;
    @Autowired org.springframework.jdbc.core.simple.JdbcClient jdbc;
    @MockitoBean DeliveryBridgeClient bridge;
    @MockitoBean AiProviderRouter router;
    @MockitoBean RemoteTestRunnerClient runner;
    ActorPrincipal human(String id){return new ActorPrincipal(id,id,ActorType.HUMAN);}
    String git(Path root,String...args)throws Exception {
        var command=new ArrayList<>(List.of("git","-C",root.toString()));command.addAll(List.of(args));
        var process=new ProcessBuilder(command).redirectErrorStream(true).start();
        String output=new String(process.getInputStream().readAllBytes());
        assertEquals(0,process.waitFor(),output);return output.trim();
    }
    String setup()throws Exception { return setup("human-centered-computing/example-product"); }
    String setup(String repository)throws Exception {
        Path source=Files.createTempDirectory("nd-real-fixture-");
        git(source,"init","-q","-b","main");git(source,"config","user.name","Test");git(source,"config","user.email","test@example.invalid");
        Files.writeString(source.resolve("README.md"),"Original product documentation\n");
        git(source,"add",".");git(source,"commit","-qm","source");
        String sha=git(source,"rev-parse","HEAD");git(source,"branch","nd-source");
        Path bundle=Files.createTempFile("nd-fixture-",".bundle");Files.delete(bundle);
        git(source,"bundle","create",bundle.toString(),"refs/heads/nd-source");
        String encoded=Base64.getEncoder().encodeToString(Files.readAllBytes(bundle));
        try(var paths=Files.walk(source)){for(Path p:paths.sorted(Comparator.reverseOrder()).toList())Files.delete(p);}
        Files.delete(bundle);
        when(bridge.call(eq("profile"),anyMap())).thenReturn(Map.of("profileDigest","d".repeat(64),"environment","test-staging"));
        when(bridge.call(eq("source"),anyMap())).thenReturn(Map.of("bundleBase64",encoded));
        when(bridge.call(eq("release"),anyMap())).thenAnswer(inv->{
            Map<String,Object> b=inv.getArgument(1);
            return Map.of("passed",true,"commitSha",b.get("finalCommitSha"),"requestId",b.get("requestId"),
                "action",b.get("action"),"status","deploy".equals(b.get("action"))?"DEPLOYED":"VERIFIED");
        });
        when(bridge.call(eq("publish"),anyMap())).thenAnswer(inv->githubReceipt(inv.getArgument(1)));
        when(runner.isConfigured()).thenReturn(true);
        when(runner.runTests(anyString(),anyMap())).thenAnswer(inv->{
            Map<String,String> files=inv.getArgument(1);
            assertEquals("Original product documentation\n",files.get("README.md"));
            assertTrue(files.containsKey("tests/run_tests.sh"));
            return new RemoteTestRunnerClient.RunnerExecutionOutcome(0,"Independent runner stub passed","");
        });
        when(router.executeWithProvider(anyString(),any())).thenAnswer(inv->{
            AiExecutionRequest request=inv.getArgument(1);
            String output=request.role()==Role.DEVELOPER
                ? mapper.writeValueAsString(Map.of("testCommand","sh tests/run_tests.sh","files",List.of(
                    Map.of("path","src/feature.py","content","value = 42\n"),Map.of("path","tests/run_tests.sh","content","test -f README.md\n"))))
                : "Specialist evidence proposal for "+request.role()+". Human review required.";
            return new AiExecutionResult(request.requestId(),inv.getArgument(0),"test-model",false,1,BigDecimal.ZERO,output,"test-digest","Stub only",Instant.now());
        });
        String id="delivery-"+UUID.randomUUID();
        var spec=new TaskSpec(id,"req-"+id,"proj-nextcode-synthetic",repository,sha,
            "Actual product change","Add a feature while preserving README","Governed delivery","Unverified","Preserve README; tests pass","v1",
            DataClassification.INTERNAL,"Feature and tests only",BigDecimal.TEN,20,"human-maintainer-1",Role.DEVELOPER,"policy",
            Set.of(CheckType.AUTOMATED_TESTS,CheckType.SECURITY_CHECK),true);
        workflow.proposeTask(human("orch-human-1"),"prop-"+id,spec);
        workflow.approveScope(human("human-maintainer-1"),id,"scope-"+id,"Exact source and feature scope");
        delivery.initialize(human("human-maintainer-1"),id,"test-profile");return id;
    }
    Map<String,Object> githubReceipt(Map<String,Object> request) {
        String repository=(String)request.get("repositoryRef");
        if(repository.endsWith(".git"))repository=repository.substring(0,repository.length()-4);
        return Map.of("repositoryRef",repository,"storageBackend","GITHUB",
            "githubSyncPending",false,"baseCommitSha",request.get("baseCommitSha"),
            "pushedCommitSha",request.get("finalCommitSha"),"branchName",request.get("branchName"));
    }
    void approveStage(String id)throws Exception {
        var stage=delivery.advance(human("human-maintainer-1"),id,"producer","reviewer",1);
        assertEquals("WAITING_HUMAN",stage.get("status"));
        String report=(String)stage.get("reportId");
        var duplicate=delivery.advance(human("human-maintainer-1"),id,"producer","reviewer",1);
        assertEquals(report,duplicate.get("reportId"));
        reports.decide(human("human-approver-1"),id,report,true,"Reviewed exact report and dependencies");
    }
    @Test void institutionNextCodeSaveRejectsUnboundProductBeforeBridgeCall()throws Exception {
        String id=setup();
        assertThrows(DomainRuleException.class,()->delivery.saveNextCode(human("human-maintainer-1"),id));
        assertThrows(DomainRuleException.class,()->delivery.saveNextCode(human("human-other-proj"),id));
        verify(bridge,never()).call(eq("save-nextcode"),anyMap());
        verify(bridge,never()).call(eq("publish"),anyMap());
    }
    @Test void allStagesResumePublishAndDeployOnlyExactApprovedCandidate()throws Exception {
        String id=setup();
        assertThrows(DomainRuleException.class,()->pipeline.runAutonomousPipeline(human("human-maintainer-1"),id,"producer","reviewer",1,false));
        for(int i=0;i<11;i++)approveStage(id);
        var run=gate.candidate(id);assertEquals("REAL_REPOSITORY",run.workspaceMode());
        assertTrue(run.unifiedDiff().contains("src/feature.py"));
        assertFalse(run.unifiedDiff().contains("-Original product documentation"));
        assertThrows(DomainRuleException.class,()->delivery.publish(human("human-maintainer-1"),id));
        assertThrows(DomainRuleException.class,()->workflow.recordHumanDecision(human("human-approver-1"),id,"stale-"+id,"old-revision",DecisionType.APPROVE,"Stale", ""));
        workflow.recordHumanDecision(human("human-approver-1"),id,"approve-"+id,run.finalRevisionId(),DecisionType.APPROVE,"Reviewed all stages", "Stub infrastructure validation");
        assertEquals(run.finalCommitSha(),delivery.publish(human("human-maintainer-1"),id).get("pushedCommitSha"));
        assertEquals("DEPLOYED",delivery.deploy(human("human-maintainer-1"),id).get("status"));
        delivery.deploy(human("human-maintainer-1"),id);
        verify(bridge,times(1)).call(eq("release"),argThat(b->"deploy".equals(b.get("action"))));
        assertEquals(11,reports.reports(human("demo-analyst"),id).size());
    }
    @Test void deploymentNeverUsesLocalPendingMissingOrMismatchedPublicationProof()throws Exception {
        String id=setup("human-centered-computing/example-product.git");for(int i=0;i<11;i++)approveStage(id);
        var run=gate.candidate(id);
        var operator=human("human-maintainer-1");
        workflow.recordHumanDecision(human("human-approver-1"),id,"review-"+id,run.finalRevisionId(),DecisionType.APPROVE,"Reviewed exact revision","");
        when(bridge.call(eq("publish"),anyMap())).thenReturn(null);
        assertThrows(DomainRuleException.class,()->delivery.publish(operator,id));
        when(bridge.call(eq("publish"),anyMap())).thenReturn(Map.of("pushedCommitSha",run.finalCommitSha()));
        assertThrows(DomainRuleException.class,()->delivery.publish(operator,id));
        when(bridge.call(eq("publish"),anyMap())).thenAnswer(inv->githubReceipt(inv.getArgument(1)));
        assertEquals("NOT_RECORDED",delivery.status(operator,id).get("publicationState"));
        assertThrows(DomainRuleException.class,()->delivery.deploy(operator,id));
        var valid=githubReceipt(Map.of("repositoryRef","human-centered-computing/example-product","baseCommitSha",run.baseCommitSha(),
                    "finalCommitSha",run.finalCommitSha(),"branchName",run.branchName()));
        var malformed=new ArrayList<Object>();
        malformed.add(Map.of("pushedCommitSha",run.finalCommitSha()));
        malformed.add("non-json");
        malformed.add("null");
        malformed.add("{}");
        var mislabeled=new HashMap<String,Object>(valid);mislabeled.put("nextCodeHandoff",Map.of("status","AWAITING_GITHUB_APPROVAL"));malformed.add(mislabeled);
        for(var change:List.of(Map.entry("storageBackend","LOCAL_NEXTCODE"),Map.entry("githubSyncPending",true),
                Map.entry("repositoryRef","human-centered-computing/other"),Map.entry("baseCommitSha","0".repeat(40)),
                Map.entry("pushedCommitSha","0".repeat(40)),Map.entry("branchName","wrong-branch"))) {
            var altered=new HashMap<String,Object>(valid);altered.put(change.getKey(),change.getValue());malformed.add(altered);
        }
        for(Object invalid:malformed) {
            var json=invalid instanceof String s ? s : mapper.writeValueAsString(invalid);
            jdbc.sql("UPDATE delivery_tasks SET publication_json=:p WHERE task_id=:t").param("p",json).param("t",id).update();
            assertEquals("UNVERIFIED",delivery.status(operator,id).get("publicationState"));
            assertThrows(DomainRuleException.class,()->delivery.deploy(operator,id));
        }
        assertEquals("NOT_STARTED",delivery.status(operator,id).get("release_status"));
        verify(bridge,never()).call(eq("release"),argThat(b->"deploy".equals(b.get("action"))));
        delivery.publish(operator,id);
        assertEquals("GITHUB_PROPOSAL_PUBLISHED",delivery.status(operator,id).get("publicationState"));
        assertEquals("DEPLOYED",delivery.deploy(operator,id).get("status"));
    }
    @Test void humanCodeUsesRealSourceAndPreservesHumanAttribution()throws Exception {
        String id=setup();
        jdbc.sql("UPDATE delivery_tasks SET development_mode='HUMAN' WHERE task_id=:task").param("task",id).update();
        for(int i=0;i<6;i++)approveStage(id);
        var waiting=delivery.advance(human("human-maintainer-1"),id,"producer","reviewer",1);
        assertEquals("WAITING_DEVELOPER",waiting.get("status"));
        String bundle=mapper.writeValueAsString(Map.of("testCommand","sh tests/run_tests.sh","files",List.of(
            Map.of("path","src/human.py","content","value = 7\n"),Map.of("path","tests/run_tests.sh","content","test -f README.md\n"))));
        assertThrows(DomainRuleException.class,()->delivery.submitHumanCode(human("demo-analyst"),id,bundle));
        delivery.submitHumanCode(human("human-dev-1"),id,bundle);
        approveStage(id);
        var task=workflow.inspectTask(id).task();
        assertEquals(ActorType.HUMAN,task.getCurrentRevision().orElseThrow().contributors().getFirst().actorType());
        assertEquals("human-dev-1",task.getCurrentRevision().orElseThrow().contributors().getFirst().actorId());
        assertEquals("human",gate.candidate(id).producerProviderId());
        verify(router,never()).executeWithProvider(anyString(),argThat(r->r.role()==Role.DEVELOPER));
    }
    @Test void humanOnlyPathNeedsNoAiService()throws Exception {
        String id=setup();
        jdbc.sql("UPDATE delivery_tasks SET development_mode='HUMAN' WHERE task_id=:task").param("task",id).update();
        for(Role role:DeliveryGate.ROLES.subList(0,6)) {
            String actor="demo-"+role.name().toLowerCase(Locale.ROOT);
            String report=reports.submit(human(actor),id,role,"Human specialist analysis with actual evidence");
            reports.decide(human("human-approver-1"),id,report,true,"Independent human review");
        }
        String bundle=mapper.writeValueAsString(Map.of("testCommand","sh tests/run_tests.sh","files",List.of(
            Map.of("path","src/human.py","content","value = 7\n"),Map.of("path","tests/run_tests.sh","content","test -f README.md\n"))));
        delivery.submitHumanCode(human("human-dev-1"),id,bundle);
        var produced=delivery.advance(human("human-maintainer-1"),id,"","human-review",1);
        reports.decide(human("human-approver-1"),id,(String)produced.get("reportId"),true,"Reviewed human code");
        for(Role role:DeliveryGate.ROLES.subList(7,11)) {
            String report=reports.submit(human("demo-"+role.name().toLowerCase(Locale.ROOT)),id,role,"Independent human revision-specific evidence");
            reports.decide(human("human-approver-1"),id,report,true,"Reviewed specialist evidence");
        }
        // Build verification still runs through the trusted profile; a manual DevOps report alone is insufficient.
        assertThrows(DomainRuleException.class,()->gate.release(id,gate.candidate(id).finalRevisionId()));
        assertEquals("WAITING_FINAL_HUMAN_APPROVAL",delivery.advance(human("human-maintainer-1"),id,"","human-review",1).get("status"));
        gate.release(id,gate.candidate(id).finalRevisionId());
        workflow.recordHumanDecision(human("human-approver-1"),id,"approve-"+id,gate.candidate(id).finalRevisionId(),DecisionType.APPROVE,"Human-only delivery reviewed", "");
        delivery.publish(human("human-maintainer-1"),id);
        delivery.deploy(human("human-maintainer-1"),id);
        verifyNoInteractions(router);
    }
    @Test void failedDeploymentRollsBackAndCannotBeBlindlyRetried()throws Exception {
        String id=setup();for(int i=0;i<11;i++)approveStage(id);
        workflow.recordHumanDecision(human("human-approver-1"),id,"approve-"+id,gate.candidate(id).finalRevisionId(),DecisionType.APPROVE,"Reviewed", "");
        delivery.publish(human("human-maintainer-1"),id);
        when(bridge.call(eq("release"),anyMap())).thenAnswer(inv->{
            Map<String,Object> b=inv.getArgument(1);
            if("deploy".equals(b.get("action")))throw new IllegalStateException("Health failed");
            return Map.of("passed",true,"commitSha",b.get("finalCommitSha"),"requestId",b.get("requestId"),"action",b.get("action"),"status","ROLLED_BACK");
        });
        assertThrows(IllegalStateException.class,()->delivery.deploy(human("human-maintainer-1"),id));
        assertEquals("ROLLED_BACK",delivery.status(human("human-maintainer-1"),id).get("release_status"));
        assertThrows(DomainRuleException.class,()->delivery.deploy(human("human-maintainer-1"),id));
    }
    @Test void interruptedCheckpointRecoveryDoesNotStealActiveWork()throws Exception {
        String id=setup();
        jdbc.sql("UPDATE delivery_tasks SET busy=TRUE,busy_owner='old-process',candidate_busy=TRUE,candidate_owner='old-process' WHERE task_id=:task").param("task",id).update();
        assertEquals("CHECKPOINT_RECOVERED",delivery.reconcile(human("human-maintainer-1"),id,false).get("status"));
        assertEquals(WorkflowState.CHANGES_REQUESTED,workflow.inspectTask(id).task().getState());
        jdbc.sql("UPDATE delivery_tasks SET busy=TRUE,busy_owner=:owner WHERE task_id=:task").param("owner",DeliveryLease.OWNER).param("task",id).update();
        assertThrows(DomainRuleException.class,()->delivery.reconcile(human("human-maintainer-1"),id,false));
    }
    @Test void changedPlanningInvalidatesCandidateAndLaterApprovals()throws Exception {
        String id=setup();
        for(int i=0;i<7;i++)approveStage(id);
        var old=gate.candidate(id);assertNotNull(old);
        String revised=reports.submit(human("demo-analyst"),id,Role.ANALYST,"Changed acceptance assumptions");
        reports.decide(human("human-approver-1"),id,revised,true,"Revised analysis accepted");
        assertNull(gate.candidate(id));
        assertThrows(DomainRuleException.class,()->gate.release(id,old.finalRevisionId()));
        assertEquals("HUMAN_CENTERED_TRANSFORMATION_ARCHITECT",delivery.status(human("demo-analyst"),id).get("nextRole"));
    }
}
