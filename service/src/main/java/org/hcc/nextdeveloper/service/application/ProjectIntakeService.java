package org.hcc.nextdeveloper.service.application;

import tools.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.*;
import java.util.*;
import org.hcc.nextdeveloper.core.engine.DigestUtils;
import org.hcc.nextdeveloper.core.exception.DomainRuleException;
import org.hcc.nextdeveloper.core.exception.DomainRuleException.ErrorCode;
import org.hcc.nextdeveloper.core.model.*;
import org.hcc.nextdeveloper.service.contracts.*;
import org.hcc.nextdeveloper.service.security.ActorAuthenticationService;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/** Task context is imported server-to-server; UI edits never overwrite the source project. */
@Service
public class ProjectIntakeService {
    public record Intake(String repositoryRef,String sourceRevision,String canonicalModule,String workspacePath,String developmentMode,String clarification,
        String acceptanceCriteria,String approvedScope,DataClassification dataClassification,BigDecimal budgetLimitUsd,Integer timeLimitMinutes) {}
    private final NextProjectClient projects;
    private final GitHubWorkspaceClient github;
    private final FactoryWorkflowService workflow;
    private final JdbcClient db;
    private final ObjectMapper json;
    private final TransactionTemplate tx;
    private final ActorAuthenticationService auth;
    public ProjectIntakeService(NextProjectClient projects,GitHubWorkspaceClient github,FactoryWorkflowService workflow,
            JdbcClient db,ObjectMapper json,TransactionTemplate tx,ActorAuthenticationService auth) {
        this.projects=projects;this.github=github;this.workflow=workflow;this.db=db;this.json=json;this.tx=tx;this.auth=auth;
    }
    public Map<String,Object> create(ActorPrincipal actor,String authorization,String projectId,String requestKey,Intake request) {
        if(!actor.isHuman())throw rule(ErrorCode.AI_DECISION_FORBIDDEN,"Human project intake authorization required");
        UUID.fromString(projectId);UUID.fromString(requestKey);
        var source=projects.exportProject(authorization,projectId);
        validate(source,projectId);
        if(request.canonicalModule()==null || !request.canonicalModule().matches("Next[A-Za-z0-9]{1,72}"))
            throw rule(ErrorCode.VALIDATION_ERROR,"Select the canonical Next module; titles are not paths");
        validateDevelopment(source,request.canonicalModule());
        String institution=(String)source.get("institutionId");
        String sourceDigest=(String)source.get("sourceDigest");
        String fingerprint=DigestUtils.sha256Hex(projectId,sourceDigest,write(request));
        var previous=db.sql("SELECT task_id,request_digest FROM factory_project_bindings WHERE institution_id=:institution AND imported_by=:actor AND request_key=:key")
            .param("institution",institution).param("actor",actor.actorId()).param("key",requestKey).query().listOfRows();
        if(!previous.isEmpty()) {
            if(!fingerprint.equals(previous.getFirst().get("request_digest")))throw rule(ErrorCode.CONFLICTING_REPLAY,"Project source or intake settings changed; use a new request key");
            return Map.of("taskId",previous.getFirst().get("task_id"),"replayed",true,"sourceDigest",sourceDigest);
        }
        if(request.repositoryRef()==null || !request.repositoryRef().matches("human-centered-computing/[A-Za-z0-9._-]+"))
            throw rule(ErrorCode.VALIDATION_ERROR,"Choose an authorized product repository");
        String workspace=request.workspacePath()==null?"":request.workspacePath().trim();
        if(!workspace.isEmpty() && !workspace.matches("[A-Za-z0-9_-]+(?:/[A-Za-z0-9_-]+)*"))throw rule(ErrorCode.VALIDATION_ERROR,"Choose a normal application directory");
        if("human-centered-computing/nextcode".equals(request.repositoryRef()) && workspace.isEmpty())
            throw rule(ErrorCode.VALIDATION_ERROR,"NextCode contains several products; specify the application directory explicitly");
        String mode=request.developmentMode()==null?"AI":request.developmentMode();
        if(!Set.of("AI","HUMAN","HYBRID").contains(mode))throw rule(ErrorCode.VALIDATION_ERROR,"Unknown development mode");
        String revision=request.sourceRevision();
        if(revision==null || revision.isBlank())revision=github.resolveRepositoryHead(request.repositoryRef())
            .orElseThrow(()->rule(ErrorCode.CHECK_UNAVAILABLE,"Cannot resolve actual repository revision; configure the Git broker before starting")).headSha();
        if(!revision.matches("[0-9a-f]{40}") || revision.equals("1".repeat(40)))throw rule(ErrorCode.VALIDATION_ERROR,"An actual Git source commit is required");
        @SuppressWarnings("unchecked") var project=(Map<String,Object>)source.get("project");
        String need=(String)project.get("problem"),baseline=(String)project.get("baseline"),title=(String)project.get("title");
        String clarification=request.clarification()==null?"":request.clarification().trim();
        if(clarification.length()>4000)throw rule(ErrorCode.VALIDATION_ERROR,"Clarification is too long");
        String id="task-"+UUID.randomUUID();
        var spec=new TaskSpec(id,"project-request-"+requestKey,projectId,request.repositoryRef(),revision,title,
            need+"\nBaseline: "+baseline+(clarification.isEmpty()?"":"\nOperator clarification: "+clarification),
            "Authorized NextProject development",(String)project.get("expected_benefit"),
            required(request.acceptanceCriteria(),"Define measurable acceptance criteria"),"project-v1",
            request.dataClassification()==null?DataClassification.INTERNAL:request.dataClassification(),
            required(request.approvedScope(),"State the authorized scope"),request.budgetLimitUsd()==null?BigDecimal.ONE:request.budgetLimitUsd(),
            request.timeLimitMinutes()==null?30:request.timeLimitMinutes(),actor.actorId(),Role.DEVELOPER,"project-intake-v1",
            Set.of(CheckType.AUTOMATED_TESTS,CheckType.SECURITY_CHECK),true);
        return tx.execute(status->{
            workflow.proposeTask(actor,"project-propose-"+requestKey,spec);
            db.sql("""
                INSERT INTO factory_project_bindings(task_id,project_id,institution_id,source_revision,source_digest,
                source_need,source_baseline,source_title,clarification,canonical_module,workspace_path,imported_by,request_key,request_digest,imported_at)
                VALUES (:task,:project,:institution,:revision,:digest,:need,:baseline,:title,:clarification,:module,:workspace,:actor,:key,:requestDigest,:now)
                """).param("task",id).param("project",projectId).param("institution",institution)
                .param("revision",source.get("sourceVersion")).param("digest",sourceDigest).param("need",need).param("baseline",baseline)
                .param("title",title).param("clarification",clarification).param("module",request.canonicalModule())
                .param("workspace",workspace).param("actor",actor.actorId()).param("key",requestKey).param("requestDigest",fingerprint).param("now",Timestamp.from(Instant.now())).update();
            db.sql("INSERT INTO delivery_tasks(task_id,profile,profile_digest,environment_name,development_mode,source_revision,initialized_by,updated_at) VALUES (:task,'CODE_ONLY','UNCONFIGURED','NOT_CONFIGURED',:mode,:source,:actor,:now)")
                .param("task",id).param("mode",mode).param("source",spec.sourceRevision()).param("actor",actor.actorId()).param("now",Timestamp.from(Instant.now())).update();
            return Map.of("taskId",id,"sourceDigest",sourceDigest,"replayed",false);
        });
    }
    public Optional<Map<String,Object>> binding(String task) {
        var rows=db.sql("SELECT * FROM factory_project_bindings WHERE task_id=:task").param("task",task).query().listOfRows();
        return rows.isEmpty()?Optional.empty():Optional.of(rows.getFirst());
    }
    public void requireFresh(String authorization,String task) {
        var binding=binding(task);if(binding.isEmpty())return;
        var current=projects.exportProject(authorization,(String)binding.get().get("project_id"));
        validate(current,(String)binding.get().get("project_id"));
        if(!Objects.equals(binding.get().get("institution_id"),current.get("institutionId")) || !Objects.equals(binding.get().get("source_revision"),current.get("sourceVersion")) || !Objects.equals(binding.get().get("source_digest"),current.get("sourceDigest")))
            throw rule(ErrorCode.STALE_REVISION,"NextProject source changed; import a new scoped task instead of reusing old approvals");
        validateDevelopment(current,(String)binding.get().get("canonical_module"));
    }

    /** Only absent metadata is legacy. Never let browser input override a selected source module. */
    private void validateDevelopment(Map<String,Object> export,String canonicalModule) {
        var project=(Map<?,?>)export.get("project");
        if(!project.containsKey("development"))return;
        if(!(project.get("development") instanceof Map<?,?> development)
                || !development.keySet().equals(Set.of("path","moduleName"))
                || !"NEXTDEVELOPER".equals(development.get("path"))
                || !(development.get("moduleName") instanceof String selected)
                || !selected.matches("Next[A-Za-z0-9]{1,72}"))
            throw rule(ErrorCode.VALIDATION_ERROR,"Invalid NextProject development selection");
        if(!selected.equals(canonicalModule))
            throw rule(ErrorCode.VALIDATION_ERROR,"Canonical module must match the NextProject development selection");
    }
    private void validate(Map<String,Object> export,String project) {
        if(!Objects.equals(export.get("projectId"),project) || !(export.get("project") instanceof Map<?,?> data)
            || !project.equals(String.valueOf(data.get("id"))) || !(export.get("sourceDigest") instanceof String digest)
            || !digest.matches("[0-9a-f]{64}") || !(export.get("institutionId") instanceof String institution))
            throw rule(ErrorCode.VALIDATION_ERROR,"Invalid versioned NextProject export; no local/mock fallback");
        UUID.fromString(institution);
        if(SecurityContextHolder.getContext().getAuthentication() instanceof JwtAuthenticationToken jwt) {
            Object ids=jwt.getToken().getClaim("institution_ids");
            if(!institution.equals(jwt.getToken().getClaimAsString("institution_id")) && !(ids instanceof Collection<?> list && list.contains(institution)))
                throw rule(ErrorCode.WRONG_PROJECT,"NextProject export belongs to another institution");
        }
        for(String field:List.of("title","problem","baseline","expected_benefit"))
            if(!(data.get(field) instanceof String value) || value.isBlank())throw rule(ErrorCode.VALIDATION_ERROR,"Incomplete NextProject source: "+field);
    }
    private String required(String value,String message){if(value==null||value.isBlank())throw rule(ErrorCode.VALIDATION_ERROR,message);return value;}
    private String write(Object value){try{return json.writeValueAsString(value);}catch(Exception e){throw new IllegalStateException(e);}}
    private DomainRuleException rule(ErrorCode code,String message){return new DomainRuleException(code,message);}
}
