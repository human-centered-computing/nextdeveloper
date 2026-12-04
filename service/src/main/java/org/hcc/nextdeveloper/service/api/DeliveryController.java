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
    public DeliveryController(DeliveryWorkflowService delivery,ActorAuthenticationService auth) {this.delivery=delivery;this.auth=auth;}
    @GetMapping
    public Map<String,Object> status(@PathVariable String taskId,
            @RequestHeader(value=ActorAuthenticationService.HEADER_ACTOR_ID,required=false) String actor,
            @RequestHeader(value=ActorAuthenticationService.HEADER_ACTOR_TOKEN,required=false) String token) {
        return delivery.status(auth.authenticate(actor,token),taskId);
    }
    @PostMapping
    public Map<String,Object> initialize(@PathVariable String taskId,
            @RequestHeader(value=ActorAuthenticationService.HEADER_ACTOR_ID,required=false) String actor,
            @RequestHeader(value=ActorAuthenticationService.HEADER_ACTOR_TOKEN,required=false) String token,@RequestBody Initialization request) {
        return delivery.initialize(auth.authenticate(actor,token),taskId,request.profile(),request.developmentMode()==null?"AI":request.developmentMode());
    }
    @PostMapping("/advance")
    public Map<String,Object> advance(@PathVariable String taskId,
            @RequestHeader(value=ActorAuthenticationService.HEADER_ACTOR_ID,required=false) String actor,
            @RequestHeader(value=ActorAuthenticationService.HEADER_ACTOR_TOKEN,required=false) String token,@RequestBody Advance request) {
        return delivery.advance(auth.authenticate(actor,token),taskId,request.producerProviderId(),request.reviewerProviderId(),request.maxRounds()==null?2:request.maxRounds());
    }
    @PostMapping("/publish")
    public Map<String,Object> publish(@PathVariable String taskId,
            @RequestHeader(value=ActorAuthenticationService.HEADER_ACTOR_ID,required=false) String actor,
            @RequestHeader(value=ActorAuthenticationService.HEADER_ACTOR_TOKEN,required=false) String token) {
        return delivery.publish(auth.authenticate(actor,token),taskId);
    }
    @PostMapping("/deploy")
    public Map<String,Object> deploy(@PathVariable String taskId,
            @RequestHeader(value=ActorAuthenticationService.HEADER_ACTOR_ID,required=false) String actor,
            @RequestHeader(value=ActorAuthenticationService.HEADER_ACTOR_TOKEN,required=false) String token) {
        return delivery.deploy(auth.authenticate(actor,token),taskId);
    }
    @PostMapping("/human-code")
    public Map<String,Object> humanCode(@PathVariable String taskId,
            @RequestHeader(value=ActorAuthenticationService.HEADER_ACTOR_ID,required=false) String actor,
            @RequestHeader(value=ActorAuthenticationService.HEADER_ACTOR_TOKEN,required=false) String token,@RequestBody Map<String,Object> bundle) {
        try { return delivery.submitHumanCode(auth.authenticate(actor,token),taskId,new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsString(bundle)); }
        catch(com.fasterxml.jackson.core.JsonProcessingException e) { throw new IllegalArgumentException(e); }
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
