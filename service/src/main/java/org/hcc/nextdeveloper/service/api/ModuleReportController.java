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
    public ModuleReportController(ModuleReportService reports, ActorAuthenticationService auth) {
        this.reports=reports; this.auth=auth;
    }
    @PostMapping("/module-reports")
    public Map<String,String> submit(@PathVariable String taskId,
            @RequestHeader(value=ActorAuthenticationService.HEADER_ACTOR_ID, required=false) String actor,
            @RequestHeader(value=ActorAuthenticationService.HEADER_ACTOR_TOKEN, required=false) String token, @RequestBody Submission request) {
        return Map.of("reportId", reports.submit(auth.authenticate(actor, token), taskId, request.role(), request.content()));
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
            @RequestHeader(value=ActorAuthenticationService.HEADER_ACTOR_TOKEN, required=false) String token, @RequestBody Decision request) {
        if (request.approved() == null) throw new org.hcc.nextdeveloper.core.exception.DomainRuleException(
            org.hcc.nextdeveloper.core.exception.DomainRuleException.ErrorCode.VALIDATION_ERROR, "approved is required");
        reports.decide(auth.authenticate(actor, token), taskId, reportId, request.approved(), request.rationale());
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
            @RequestBody Assistance request) {
        return reports.assist(auth.authenticate(actor, token), taskId, request.role(), request.providerId(), request.prompt());
    }
    public record Assistance(Role role, String providerId, String prompt) {}
    public record Submission(Role role, String content) {}
    public record Decision(Boolean approved, String rationale) {}
}
