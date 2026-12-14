package org.hcc.nextdeveloper.service.api;
import java.util.*;
import org.hcc.nextdeveloper.service.application.*;
import org.hcc.nextdeveloper.service.security.ActorAuthenticationService;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

@RestController
@RequestMapping("/api/v1")
public class ProjectWorkspaceController {
    private final ProjectIntakeService projects;private final PipelineJobService jobs;
    private final FactoryWorkflowService workflow;private final ActorAuthenticationService auth;
    public ProjectWorkspaceController(ProjectIntakeService projects,PipelineJobService jobs,FactoryWorkflowService workflow,ActorAuthenticationService auth){this.projects=projects;this.jobs=jobs;this.workflow=workflow;this.auth=auth;}
    @PostMapping("/projects/{projectId}/tasks") @ResponseStatus(HttpStatus.CREATED)
    public Map<String,Object> create(@PathVariable String projectId,
        @RequestHeader(value=ActorAuthenticationService.HEADER_ACTOR_ID,required=false)String actor,
        @RequestHeader(value=ActorAuthenticationService.HEADER_ACTOR_TOKEN,required=false)String token,
        @RequestHeader(value="Authorization",required=false)String authorization,
        @RequestHeader("Idempotency-Key")String key,@RequestBody ProjectIntakeService.Intake request) {
        return projects.create(auth.authenticate(actor,token),authorization,projectId,key,request);
    }
    @GetMapping("/projects/{projectId}/analysis-brief")
    public ResponseEntity<ProjectIntakeService.AnalysisBrief> prepareAnalysis(@PathVariable String projectId,
        @AuthenticationPrincipal Jwt jwt) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(projects.prepareAnalysis(projectId,jwt));
    }

    @PostMapping("/projects/{projectId}/analysis-requests")
    public ResponseEntity<ProjectIntakeService.AnalysisRequestReceipt> requestAnalysis(@PathVariable String projectId,
        @AuthenticationPrincipal Jwt jwt,@RequestHeader("Idempotency-Key") String key,
        @RequestBody ProjectIntakeService.AnalysisSelection expected) {
        var receipt=projects.requestAnalysis(projectId,key,expected,jwt);
        return ResponseEntity.status(receipt.replayed()?HttpStatus.OK:HttpStatus.CREATED)
            .cacheControl(CacheControl.noStore()).body(receipt);
    }

    @GetMapping("/tasks/{taskId}/project-binding")
    public Map<String,Object> binding(@PathVariable String taskId,
        @RequestHeader(value=ActorAuthenticationService.HEADER_ACTOR_ID,required=false)String actor,
        @RequestHeader(value=ActorAuthenticationService.HEADER_ACTOR_TOKEN,required=false)String token) {
        var principal=auth.authenticate(actor,token);workflow.authorizeTaskRead(principal,taskId);
        return projects.binding(taskId).orElse(Map.of());
    }
    @PostMapping("/tasks/{taskId}/jobs") @ResponseStatus(HttpStatus.ACCEPTED)
    public Map<String,Object> enqueue(@PathVariable String taskId,
        @RequestHeader(value=ActorAuthenticationService.HEADER_ACTOR_ID,required=false)String actor,
        @RequestHeader(value=ActorAuthenticationService.HEADER_ACTOR_TOKEN,required=false)String token,
        @RequestHeader(value="Authorization",required=false)String authorization,
        @RequestHeader("Idempotency-Key")String key,@RequestBody JobRequest request) {
        var principal=auth.authenticate(actor,token);workflow.authorizeTaskRead(principal,taskId);projects.requireFresh(authorization,taskId);
        var authentication=SecurityContextHolder.getContext().getAuthentication();
        var expiry=authentication instanceof JwtAuthenticationToken jwt?jwt.getToken().getExpiresAt():null;
        return jobs.enqueue(principal,taskId,key,request.operation(),request.producerProviderId(),request.reviewerProviderId(),request.maxRounds()==null?2:request.maxRounds(),expiry,authorization);
    }
    @GetMapping("/tasks/{taskId}/jobs")
    public List<Map<String,Object>> list(@PathVariable String taskId,
        @RequestHeader(value=ActorAuthenticationService.HEADER_ACTOR_ID,required=false)String actor,
        @RequestHeader(value=ActorAuthenticationService.HEADER_ACTOR_TOKEN,required=false)String token){return jobs.list(auth.authenticate(actor,token),taskId);}
    @GetMapping("/tasks/{taskId}/jobs/{jobId}")
    public Map<String,Object> status(@PathVariable String taskId,@PathVariable String jobId,
        @RequestHeader(value=ActorAuthenticationService.HEADER_ACTOR_ID,required=false)String actor,
        @RequestHeader(value=ActorAuthenticationService.HEADER_ACTOR_TOKEN,required=false)String token){return jobs.inspect(auth.authenticate(actor,token),taskId,jobId);}
    public record JobRequest(String operation,String producerProviderId,String reviewerProviderId,Integer maxRounds){}
}
