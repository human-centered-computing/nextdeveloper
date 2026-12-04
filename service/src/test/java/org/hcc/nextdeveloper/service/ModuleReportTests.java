package org.hcc.nextdeveloper.service;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;
import org.hcc.nextdeveloper.core.model.*;
import org.hcc.nextdeveloper.core.exception.DomainRuleException;
import org.hcc.nextdeveloper.service.application.*;
import org.hcc.nextdeveloper.service.persistence.*;
import org.hcc.nextdeveloper.service.persistence.RoleStageJdbcRepository.RoleStageRecord;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc
class ModuleReportTests {
    @Autowired ModuleReportService reports;
    @Autowired org.springframework.test.web.servlet.MockMvc http;
    @Autowired TaskJdbcRepository tasks;
    @Autowired FactoryWorkflowService workflow;
    @Autowired GrantJdbcRepository grants;
    @Autowired RoleStageJdbcRepository stages;
    ActorPrincipal human(String id) { return new ActorPrincipal(id, id, ActorType.HUMAN); }
    String task() {
        String id="module-"+UUID.randomUUID();
        var spec=new TaskSpec(id,"req-"+id,"proj-nextcode-synthetic","example/product","a".repeat(40),
            "Module report","Analysis","Human collaboration","Unverified","Review","v1",
            DataClassification.INTERNAL,"Reports only",BigDecimal.TEN,10,"human-maintainer-1",
            Role.ANALYST,"policy",Set.of(CheckType.AUTOMATED_TESTS),true);
        workflow.proposeTask(human("orch-human-1"),"prop-"+id,spec);
        workflow.approveScope(human("human-maintainer-1"),id,"scope-"+id,"Reports authorized");
        return id;
    }
    @Test void twelveDistinctModuleGrantsAndImmutableDecisions() {
        String id=task();
        for (Role role: Role.values()) {
            String actor="demo-"+role.name().toLowerCase(Locale.ROOT);
            assertEquals(1,grants.findByActorId(actor).size());
            if (!role.isHumanOnly()) {
                String report=reports.submit(human(actor),id,role,"Actual specialist work");
                reports.decide(human("demo-human_approver"),id,report,true,"Independent review");
                assertThrows(DomainRuleException.class,()->reports.decide(human("demo-human_approver"),id,report,false,"Overwrite"));
            }
        }
        assertEquals(11,reports.reports(human("demo-analyst"),id).size());
        assertThrows(DomainRuleException.class,()->reports.submit(human("demo-analyst"),id,Role.ARCHITECT,"Wrong role"));
        assertThrows(DomainRuleException.class,()->reports.reports(human("human-other-proj"),id));
        String replacement=reports.submit(human("demo-analyst"),id,Role.ANALYST,"Revised analysis");
        assertNotNull(replacement);
        assertEquals(12,reports.reports(human("demo-analyst"),id).size());
    }
    @Test void independentHumanReviewExpiryRevocationAndAiAuthor() {
        String id=task();
        String report=reports.submit(human("demo-analyst"),id,Role.ANALYST,"Analysis");
        var now=Instant.now();
        grants.save(new PermissionGrant("self-"+id,"demo-analyst","proj-nextcode-synthetic",Role.HUMAN_APPROVER,
            Set.of(ActionType.APPROVE_HUMAN_DECISION),Set.of(DataClassification.INTERNAL),null,now,now.plusSeconds(3600),false,"human-maintainer-1"));
        assertThrows(DomainRuleException.class,()->reports.decide(human("demo-analyst"),id,report,true,"Self review"));
        var ai=new ActorPrincipal("ai-worker-codex-sim","AI",ActorType.AI_WORKLOAD);
        String aiReport=reports.submit(ai,id,Role.DEVELOPER,"AI-authored proposal");
        assertThrows(DomainRuleException.class,()->reports.decide(ai,id,aiReport,true,"AI review"));
        reports.decide(human("human-approver-1"),id,aiReport,false,"Needs corrections");
        grants.save(new PermissionGrant("expired-"+id,"human-uploader-1","proj-nextcode-synthetic",Role.ANALYST,
            Set.of(ActionType.SUBMIT_REVISION),Set.of(DataClassification.INTERNAL),null,now.minusSeconds(50),now.minusSeconds(1),false,"human-maintainer-1"));
        assertThrows(DomainRuleException.class,()->reports.submit(human("human-uploader-1"),id,Role.ANALYST,"Expired"));
        grants.save(new PermissionGrant("revoked-"+id,"human-sec-reviewer-1","proj-nextcode-synthetic",Role.ANALYST,
            Set.of(ActionType.SUBMIT_REVISION),Set.of(DataClassification.INTERNAL),null,now,now.plusSeconds(3600),true,"human-maintainer-1"));
        assertThrows(DomainRuleException.class,()->reports.submit(human("human-sec-reviewer-1"),id,Role.ANALYST,"Revoked"));
    }
    @Test void aiAssistanceIsAuthorizedPersistedAndCannotApprove() {
        String id=task();
        assertThrows(DomainRuleException.class,()->reports.assist(human("demo-analyst"),id,Role.ARCHITECT,"mock-gemini","Draft"));
        assertTrue(tasks.findAiExecutions(id).isEmpty());
        var draft=reports.assist(human("demo-analyst"),id,Role.ANALYST,"mock-gemini","Suggest analysis criteria");
        assertTrue(draft.mockExecution());
        assertEquals(1,tasks.findAiExecutions(id).size());
        assertTrue(reports.reports(human("demo-analyst"),id).isEmpty());
        assertThrows(DomainRuleException.class,()->reports.assist(human("demo-human_approver"),id,Role.HUMAN_APPROVER,"mock-gemini","Approve"));
    }
    @Test void humanStopPreventsDraftingAndSubmissionButKeepsHistory() {
        String id=task();
        reports.submit(human("demo-analyst"),id,Role.ANALYST,"Retained analysis");
        workflow.recordHumanDecision(human("human-maintainer-1"),id,"stop-"+id,null,DecisionType.STOP_BLOCK,"Stop work","Pending review");
        assertThrows(DomainRuleException.class,()->reports.assist(human("demo-analyst"),id,Role.ANALYST,"mock-gemini","Draft"));
        assertThrows(DomainRuleException.class,()->reports.submit(human("demo-analyst"),id,Role.ANALYST,"More work"));
        assertEquals(1,reports.reports(human("demo-analyst"),id).size());
        assertTrue(tasks.findAiExecutions(id).isEmpty());
    }
    @Test void authenticatedApiExposesSubmissionAndReview() throws Exception {
        String id=task();
        String base="/api/v1/tasks/"+id+"/module-reports";
        http.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(base))
            .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isUnauthorized());
        http.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(base)
            .header("X-ND-Actor-Id","demo-analyst").header("X-ND-Actor-Token","pilot-analyst-demo-only")
            .contentType("application/json").content("{\"role\":\"ANALYST\",\"content\":\"API analysis\"}"))
            .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk());
        http.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(base)
            .header("X-ND-Actor-Id","demo-analyst").header("X-ND-Actor-Token","pilot-analyst-demo-only"))
            .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk())
            .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$[0].content").value("API analysis"));
    }
    @Test void pipelineRerunsRetainEarlierReports() {
        String id=task();
        for (int i=0;i<2;i++) stages.upsert(new RoleStageRecord("stage-"+id,id,"proj-nextcode-synthetic",2,
            "ANALYST","NextRoadmap","example/docs","ANALYSIS.md","COMPLETED","mock",
            "Analysis","Report "+i,null,null,null,Instant.now()));
        assertEquals("Report 1",stages.findByTaskId(id).getFirst().artifactContent());
        var history=reports.pipelineHistory(human("demo-analyst"),id);
        assertEquals(2,history.size());
        assertTrue(history.stream().anyMatch(row->"Report 0".equals(row.get("artifact_content"))));
    }
}
