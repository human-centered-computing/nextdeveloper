package org.hcc.nextdeveloper.service.api;

import java.util.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import org.hcc.nextdeveloper.core.model.*;
import org.hcc.nextdeveloper.core.exception.DomainRuleException;
import org.hcc.nextdeveloper.core.exception.DomainRuleException.ErrorCode;
import org.hcc.nextdeveloper.service.application.*;
import org.hcc.nextdeveloper.service.contracts.DeliveryBridgeClient;
import org.hcc.nextdeveloper.service.security.ActorAuthenticationService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;

/** Explicit human-authorized canonical analysis proposal, never a merge or release approval. */
@RestController
@RequestMapping("/api/v1/tasks/{taskId}/roadmap")
public class RoadmapProposalController {
    private final FactoryWorkflowService workflow;
    private final ProjectIntakeService projects;
    private final ActorAuthenticationService auth;
    private final DeliveryBridgeClient bridge;
    private final DeliveryGate gate;
    private final boolean enabled;
    public RoadmapProposalController(FactoryWorkflowService workflow,ProjectIntakeService projects,ActorAuthenticationService auth,
            DeliveryBridgeClient bridge,DeliveryGate gate,@Value("${nextdeveloper.roadmap.enabled:false}") boolean enabled) {
        this.workflow=workflow; this.projects=projects; this.auth=auth; this.bridge=bridge; this.gate=gate; this.enabled=enabled;
    }
    private Map<String,Object> scope(ActorPrincipal actor,String task,String authorization) {
        if(!enabled) throw rule(ErrorCode.CAPABILITY_UNSUPPORTED,"Canonical NextRoadmap broker is not enabled");
        if(!actor.isHuman())throw rule(ErrorCode.AI_DECISION_FORBIDDEN,"Human operator required");
        workflow.authorizeTaskRead(actor,task);
        projects.requireFresh(authorization,task);
        return projects.binding(task).orElseThrow(()->rule(ErrorCode.WRONG_PROJECT,"A real NextProject binding is required"));
    }
    @GetMapping
    public Map<String,Object> read(@PathVariable String taskId,
            @RequestHeader(value=ActorAuthenticationService.HEADER_ACTOR_ID,required=false)String actor,
            @RequestHeader(value=ActorAuthenticationService.HEADER_ACTOR_TOKEN,required=false)String token,
            @RequestHeader(value="Authorization",required=false)String authorization) {
        var binding=scope(auth.authenticate(actor,token),taskId,authorization);
        return bridge.call("roadmap-read",Map.of("module",binding.get("canonical_module"),"projectId",binding.get("project_id")));
    }
    @GetMapping("/proposal-preview")
    public ResponseEntity<Preview> preview(@PathVariable String taskId,
            @RequestHeader(value=ActorAuthenticationService.HEADER_ACTOR_ID,required=false)String actor,
            @RequestHeader(value=ActorAuthenticationService.HEADER_ACTOR_TOKEN,required=false)String token,
            @RequestHeader(value="Authorization",required=false)String authorization) {
        var principal=auth.authenticate(actor,token);
        var binding=scope(principal,taskId,authorization);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(render(principal,taskId,binding));
    }

    @PostMapping("/propose")
    public Map<String,Object> propose(@PathVariable String taskId,
            @RequestHeader(value=ActorAuthenticationService.HEADER_ACTOR_ID,required=false)String actor,
            @RequestHeader(value=ActorAuthenticationService.HEADER_ACTOR_TOKEN,required=false)String token,
            @RequestHeader(value="Authorization",required=false)String authorization,@RequestBody Proposal request) {
        var principal=auth.authenticate(actor,token);var binding=scope(principal,taskId,authorization);
        if(!Boolean.TRUE.equals(request.confirmPublication()))
            throw rule(ErrorCode.VALIDATION_ERROR,"Explicit confirmation of the reviewed Markdown and its permitted disclosure is required");
        if(request.expectedBase()==null || !request.expectedBase().matches("[0-9a-f]{40}") || request.expectedBlob()==null ||
            (!request.expectedBlob().isEmpty() && !request.expectedBlob().matches("[0-9a-f]{40}")))
            throw rule(ErrorCode.VALIDATION_ERROR,"Read current roadmap base and blob before proposing");
        var reviewed=render(principal,taskId,binding);
        if(!Objects.equals(request.reportId(),reviewed.reportId()) ||
                !Objects.equals(request.reviewedDigest(),reviewed.contentSha256()))
            throw rule(ErrorCode.STALE_REVISION,"Preview and confirm the exact current Markdown before exporting");
        return bridge.call("roadmap-propose",Map.of("module",binding.get("canonical_module"),"projectId",binding.get("project_id"),
            "expectedBase",request.expectedBase(),"expectedBlob",request.expectedBlob(),
            "reportId",reviewed.reportId(),"content",reviewed.markdown()));
    }

    private Preview render(ActorPrincipal principal,String taskId,Map<String,Object> binding) {
        var task=workflow.inspectTask(taskId).task();
        workflow.authorizePipelineOperator(principal,task.getSpec());
        if(!Set.of(DataClassification.PUBLIC,DataClassification.INTERNAL).contains(task.getSpec().dataClassification()))
            throw rule(ErrorCode.DATA_POLICY_VIOLATION,"Confidential and restricted content cannot be exported");
        var report=gate.approved(taskId,Role.ANALYST);
        String reportId=String.valueOf(report.get("report_id"));
        var content="# Project analysis — "+task.getSpec().projectId()+"\n\n"
            +"Project source revision: "+binding.get("source_revision")+"\n\nProject source digest: "+binding.get("source_digest")
            +"\n\nProduct source: "+task.getSpec().repositoryRef()+" @ "+task.getSpec().sourceRevision()
            +"\n\nAnalyst report: "+reportId+"\n\nClassification: "+task.getSpec().dataClassification()
            +"\n\nAI-assisted proposal; independent review required.\n\n"+report.get("content")+"\n";
        byte[] bytes=content.getBytes(StandardCharsets.UTF_8);
        if(bytes.length>48*1024)throw rule(ErrorCode.VALIDATION_ERROR,"Export analysis exceeds the permitted Markdown size");
        return new Preview(reportId,HexFormat.of().formatHex(sha256(bytes)),content,
            "human-centered-computing/nextroadmap",binding.get("canonical_module")+"/"+binding.get("project_id")+".md",
            "PROPOSAL_ONLY");
    }

    private byte[] sha256(byte[] bytes) {
        try { return MessageDigest.getInstance("SHA-256").digest(bytes); }
        catch(NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
    }

    public record Preview(String reportId,String contentSha256,String markdown,String repository,String path,String mode) {}
    public record Proposal(String expectedBase,String expectedBlob,String reportId,Boolean confirmPublication,String reviewedDigest) {}
    private DomainRuleException rule(ErrorCode code,String message){return new DomainRuleException(code,message);}
}
