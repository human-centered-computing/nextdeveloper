package org.hcc.nextdeveloper.service.api;

import java.util.*;
import org.hcc.nextdeveloper.core.model.Role;
import org.hcc.nextdeveloper.service.application.ModuleReportService;
import org.hcc.nextdeveloper.service.security.ActorAuthenticationService;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/tasks/{taskId}")
public class ModuleReportController {
    private final ModuleReportService reports;
    private final ActorAuthenticationService auth;
    private final org.hcc.nextdeveloper.service.application.ProjectIntakeService projects;
    public ModuleReportController(ModuleReportService reports, ActorAuthenticationService auth,org.hcc.nextdeveloper.service.application.ProjectIntakeService projects) {
        this.reports=reports; this.auth=auth;this.projects=projects;
    }
    @PostMapping("/module-reports")
    public Map<String,String> submit(@PathVariable String taskId,
            @RequestHeader(value=ActorAuthenticationService.HEADER_ACTOR_ID, required=false) String actor,
            @RequestHeader(value=ActorAuthenticationService.HEADER_ACTOR_TOKEN, required=false) String token, @RequestHeader(value="Authorization",required=false) String authorization, @RequestBody Submission request) {
        var principal=auth.authenticate(actor,token);
        projects.requireFresh(authorization,taskId);
        return Map.of("reportId", reports.submit(principal, taskId, request.role(), request.content()));
    }
    @GetMapping("/module-reports")
    public List<Map<String,Object>> list(@PathVariable String taskId,
            @RequestHeader(value=ActorAuthenticationService.HEADER_ACTOR_ID, required=false) String actor,
            @RequestHeader(value=ActorAuthenticationService.HEADER_ACTOR_TOKEN, required=false) String token) {
        return reports.reports(auth.authenticate(actor, token), taskId);
    }
    @PostMapping("/module-reports/{reportId}/decision")
    public Map<String,String> decide(@PathVariable String taskId, @PathVariable String reportId,
            @RequestHeader(value=ActorAuthenticationService.HEADER_ACTOR_ID, required=false) String actor,
            @RequestHeader(value=ActorAuthenticationService.HEADER_ACTOR_TOKEN, required=false) String token, @RequestHeader(value="Authorization",required=false) String authorization, @RequestBody Decision request) {
        if (request.approved() == null) throw new org.hcc.nextdeveloper.core.exception.DomainRuleException(
            org.hcc.nextdeveloper.core.exception.DomainRuleException.ErrorCode.VALIDATION_ERROR, "approved is required");
        var principal=auth.authenticate(actor,token);
        if(Boolean.TRUE.equals(request.approved()))projects.requireFresh(authorization,taskId);
        reports.decide(principal, taskId, reportId, request.approved(), request.rationale());
        return Map.of("reportId", reportId, "status", request.approved() ? "APPROVED" : "CHANGES_REQUESTED");
    }
    @GetMapping("/role-stages/history")
    public List<Map<String,Object>> history(@PathVariable String taskId,
            @RequestHeader(value=ActorAuthenticationService.HEADER_ACTOR_ID, required=false) String actor,
            @RequestHeader(value=ActorAuthenticationService.HEADER_ACTOR_TOKEN, required=false) String token) {
        return reports.pipelineHistory(auth.authenticate(actor, token), taskId);
    }
    @PostMapping("/module-reports/assist")
    public org.hcc.nextdeveloper.core.contracts.AiExecutionResult assist(@PathVariable String taskId,
            @RequestHeader(value=ActorAuthenticationService.HEADER_ACTOR_ID, required=false) String actor,
            @RequestHeader(value=ActorAuthenticationService.HEADER_ACTOR_TOKEN, required=false) String token,
            @RequestHeader(value="Authorization",required=false) String authorization,
            @RequestBody Assistance request) {
        var principal=auth.authenticate(actor,token);
        projects.requireFresh(authorization,taskId);
        return reports.assist(principal, taskId, request.role(), request.providerId(), request.prompt());
    }
    public record Assistance(Role role, String providerId, String prompt) {}
    public record Submission(Role role, String content) {}
    public record Decision(Boolean approved, String rationale) {}
}
