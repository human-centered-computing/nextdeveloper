package org.hcc.nextdeveloper.service.api;
import java.util.Map;
import org.hcc.nextdeveloper.service.application.DeliveryWorkflowService;
import org.hcc.nextdeveloper.service.security.ActorAuthenticationService;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/tasks/{taskId}/delivery")
public class DeliveryController {
    private final DeliveryWorkflowService delivery;
    private final ActorAuthenticationService auth;
    private final org.hcc.nextdeveloper.service.application.ProjectIntakeService projects;
    public DeliveryController(DeliveryWorkflowService delivery,ActorAuthenticationService auth,org.hcc.nextdeveloper.service.application.ProjectIntakeService projects) {this.delivery=delivery;this.auth=auth;this.projects=projects;}
    @GetMapping
    public Map<String,Object> status(@PathVariable String taskId,
            @RequestHeader(value=ActorAuthenticationService.HEADER_ACTOR_ID,required=false) String actor,
            @RequestHeader(value=ActorAuthenticationService.HEADER_ACTOR_TOKEN,required=false) String token) {
        return delivery.status(auth.authenticate(actor,token),taskId);
    }
    @PostMapping
    public Map<String,Object> initialize(@PathVariable String taskId,
            @RequestHeader(value=ActorAuthenticationService.HEADER_ACTOR_ID,required=false) String actor,
            @RequestHeader(value=ActorAuthenticationService.HEADER_ACTOR_TOKEN,required=false) String token, @RequestHeader(value="Authorization",required=false) String authorization,@RequestBody Initialization request) {
        var principal=auth.authenticate(actor,token);
        projects.requireFresh(authorization,taskId);
        return delivery.initialize(principal,taskId,request.profile(),request.developmentMode()==null?"AI":request.developmentMode());
    }
    @PostMapping("/advance")
    public Map<String,Object> advance(@PathVariable String taskId,
            @RequestHeader(value=ActorAuthenticationService.HEADER_ACTOR_ID,required=false) String actor,
            @RequestHeader(value=ActorAuthenticationService.HEADER_ACTOR_TOKEN,required=false) String token, @RequestHeader(value="Authorization",required=false) String authorization,@RequestBody Advance request) {
        var principal=auth.authenticate(actor,token);
        projects.requireFresh(authorization,taskId);
        return delivery.advance(principal,taskId,request.producerProviderId(),request.reviewerProviderId(),request.maxRounds()==null?2:request.maxRounds());
    }
    @PostMapping("/publish")
    public Map<String,Object> publish(@PathVariable String taskId,
            @RequestHeader(value=ActorAuthenticationService.HEADER_ACTOR_ID,required=false) String actor,
            @RequestHeader(value=ActorAuthenticationService.HEADER_ACTOR_TOKEN,required=false) String token, @RequestHeader(value="Authorization",required=false) String authorization) {
        var principal=auth.authenticate(actor,token);
        projects.requireFresh(authorization,taskId);
        return delivery.publish(principal,taskId);
    }
    @PostMapping("/save-nextcode")
    public Map<String,Object> saveNextCode(@PathVariable String taskId,
            @RequestHeader(value=ActorAuthenticationService.HEADER_ACTOR_ID,required=false) String actor,
            @RequestHeader(value=ActorAuthenticationService.HEADER_ACTOR_TOKEN,required=false) String token, @RequestHeader(value="Authorization",required=false) String authorization) {
        var principal=auth.authenticate(actor,token);
        projects.requireFresh(authorization,taskId);
        return delivery.saveNextCode(principal,taskId);
    }
    @PostMapping("/deploy")
    public Map<String,Object> deploy(@PathVariable String taskId,
            @RequestHeader(value=ActorAuthenticationService.HEADER_ACTOR_ID,required=false) String actor,
            @RequestHeader(value=ActorAuthenticationService.HEADER_ACTOR_TOKEN,required=false) String token, @RequestHeader(value="Authorization",required=false) String authorization) {
        var principal=auth.authenticate(actor,token);
        projects.requireFresh(authorization,taskId);
        return delivery.deploy(principal,taskId);
    }
    @PostMapping("/human-code")
    public Map<String,Object> humanCode(@PathVariable String taskId,
            @RequestHeader(value=ActorAuthenticationService.HEADER_ACTOR_ID,required=false) String actor,
            @RequestHeader(value=ActorAuthenticationService.HEADER_ACTOR_TOKEN,required=false) String token, @RequestHeader(value="Authorization",required=false) String authorization,@RequestBody Map<String,Object> bundle) {
        var principal=auth.authenticate(actor,token);
        projects.requireFresh(authorization,taskId);
        try { return delivery.submitHumanCode(principal,taskId,new tools.jackson.databind.ObjectMapper().writeValueAsString(bundle)); }
        catch(tools.jackson.core.JacksonException e) { throw new IllegalArgumentException(e); }
    }
    @PostMapping("/reconcile")
    public Map<String,Object> reconcile(@PathVariable String taskId,
            @RequestHeader(value=ActorAuthenticationService.HEADER_ACTOR_ID,required=false) String actor,
            @RequestHeader(value=ActorAuthenticationService.HEADER_ACTOR_TOKEN,required=false) String token,
            @RequestBody Map<String,Boolean> request) {
        return delivery.reconcile(auth.authenticate(actor,token),taskId,Boolean.TRUE.equals(request.get("rollback")));
    }
    public record Initialization(String profile,String developmentMode) {}
    public record Advance(String producerProviderId,String reviewerProviderId,Integer maxRounds) {}
}
