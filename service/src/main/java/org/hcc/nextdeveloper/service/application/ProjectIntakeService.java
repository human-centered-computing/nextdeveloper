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
import org.springframework.security.oauth2.jwt.Jwt;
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
    public record AnalysisInput(String title,String problem,String baseline,String expectedBenefit) {}
    public record AnalysisBrief(String state,String projectId,String canonicalModule,String sourceVersion,
        String sourceDigest,AnalysisInput sourceInput,List<String> planningStages,boolean analysisRequested,
        boolean humanReviewed,boolean persisted,boolean repositoryRequired) {}

    public record AnalysisSelection(String canonicalModule,String sourceDigest) {}
    public record AnalysisRequestReceipt(String requestId,String status,String projectId,String canonicalModule,
        String sourceDigest,boolean replayed,boolean humanReviewed,boolean automatedWorkStarted) {}
    record AuthorizedAnalysis(String institutionId,AnalysisBrief brief) {}
    enum AnalysisAccess {
        CREATE, REVIEW, READ;
        boolean allows(Collection<?> roles) {
            return switch(this) {
                case CREATE -> roles.contains("nextdeveloper.create");
                case REVIEW -> roles.contains("nextdeveloper.review");
                case READ -> roles.contains("nextdeveloper.create") || roles.contains("nextdeveloper.review");
            };
        }
    }

    /** Read-only, source-bound preparation. This is not a task submission or specialist analysis. */
    public AnalysisBrief prepareAnalysis(String projectId,Jwt jwt) {
        return authorizedAnalysis(projectId,jwt,AnalysisAccess.CREATE).brief();
    }

    public AnalysisRequestReceipt requestAnalysis(String projectId,String requestKey,AnalysisSelection expected,Jwt jwt) {
        if(requestKey==null || !requestKey.equals(UUID.fromString(requestKey).toString()))
            throw rule(ErrorCode.VALIDATION_ERROR,"A canonical idempotency key is required");
        if(expected==null || expected.canonicalModule()==null || !expected.canonicalModule().matches("Next[A-Za-z0-9]{1,72}")
                || expected.sourceDigest()==null || !expected.sourceDigest().matches("[0-9a-f]{64}"))
            throw rule(ErrorCode.VALIDATION_ERROR,"Supply the canonical module and digest from the analysis brief");
        var authorized=authorizedAnalysis(projectId,jwt,AnalysisAccess.CREATE);
        var brief=authorized.brief();
        if(!brief.sourceDigest().equals(expected.sourceDigest()) || !brief.canonicalModule().equals(expected.canonicalModule()))
            throw rule(ErrorCode.STALE_REVISION,"NextProject selection changed; open a new analysis brief");
        String subject=jwt.getSubject();
        if(subject.length()>200 || !jwt.getExpiresAt().isAfter(Instant.now()))
            throw rule(ErrorCode.UNAUTHORIZED,"Verified NextID login is required");
        String id=UUID.randomUUID().toString();
        int inserted=db.sql("""
            INSERT INTO factory_analysis_requests(request_id,institution_id,project_id,canonical_module,
                source_digest,requested_by_subject,request_key,status,requested_at)
            VALUES (:id,:institution,:project,:module,:digest,:subject,:key,'REQUESTED',:at)
            ON CONFLICT DO NOTHING
            """).param("id",id).param("institution",authorized.institutionId()).param("project",projectId)
            .param("module",brief.canonicalModule()).param("digest",brief.sourceDigest()).param("subject",subject)
            .param("key",requestKey).param("at",Timestamp.from(Instant.now())).update();
        if(inserted==1)return new AnalysisRequestReceipt(id,"REQUESTED",projectId,brief.canonicalModule(),brief.sourceDigest(),false,false,false);
        var matches=db.sql("""
            SELECT request_id,canonical_module,source_digest FROM factory_analysis_requests
            WHERE institution_id=:institution AND project_id=:project AND requested_by_subject=:subject AND request_key=:key
            """).param("institution",authorized.institutionId()).param("project",projectId).param("subject",subject)
            .param("key",requestKey).query().listOfRows();
        if(matches.isEmpty())throw rule(ErrorCode.CHECK_UNAVAILABLE,"Analysis request could not be recorded");
        var existing=matches.getFirst();
        if(!brief.canonicalModule().equals(existing.get("canonical_module")) || !brief.sourceDigest().equals(existing.get("source_digest")))
            throw rule(ErrorCode.CONFLICTING_REPLAY,"This analysis request key already refers to another source snapshot");
        return new AnalysisRequestReceipt((String)existing.get("request_id"),"REQUESTED",projectId,
            brief.canonicalModule(),brief.sourceDigest(),true,false,false);
    }

    AuthorizedAnalysis authorizedAnalysis(String projectId,Jwt jwt,AnalysisAccess privilege) {
        if(jwt==null || jwt.getSubject()==null || jwt.getSubject().isBlank() || jwt.getIssuer()==null
                || jwt.getExpiresAt()==null || !jwt.getExpiresAt().isAfter(Instant.now()))
            throw rule(ErrorCode.UNAUTHORIZED,"Verified NextID login is required");
        Object realm=jwt.getClaim("realm_access");
        if(!"nextdeveloper-web".equals(jwt.getClaimAsString("azp"))
                || jwt.getAudience()==null || !jwt.getAudience().contains("nextdeveloper-api")
                || !(realm instanceof Map<?,?> access) || !(access.get("roles") instanceof Collection<?> roles)
                || !privilege.allows(roles))
            throw rule(ErrorCode.WRONG_PROJECT,"NextDeveloper analysis access is not authorized");
        UUID.fromString(projectId);
        // Forward the authenticated token, never a caller-provided replacement.
        var source=projects.exportProject("Bearer "+jwt.getTokenValue(),projectId);
        validate(source,projectId);
        if(!institutionAllowed(jwt,(String)source.get("institutionId")))
            throw rule(ErrorCode.WRONG_PROJECT,"NextProject export belongs to another institution");
        String digest=(String)source.get("sourceDigest");
        String version="sha256:"+digest;
        if(!Integer.valueOf(1).equals(source.get("schemaVersion")) || !version.equals(source.get("sourceVersion")))
            throw rule(ErrorCode.VALIDATION_ERROR,"A versioned NextProject export is required for analysis");
        String module=selectedDevelopmentModule(source);
        if(module==null)throw rule(ErrorCode.VALIDATION_ERROR,"Select NextDeveloper and a canonical module in NextProject first");
        var fields=(Map<?,?>)source.get("project");
        return new AuthorizedAnalysis((String)source.get("institutionId"),
            new AnalysisBrief("ANALYSIS_BRIEF_PREPARED",projectId,module,version,digest,
                new AnalysisInput((String)fields.get("title"),(String)fields.get("problem"),(String)fields.get("baseline"),
                    (String)fields.get("expected_benefit")),List.of("ORCHESTRATOR","ANALYST"),false,false,false,false));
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
        String selected=selectedDevelopmentModule(export);
        if(selected!=null && !selected.equals(canonicalModule))
            throw rule(ErrorCode.VALIDATION_ERROR,"Canonical module must match the NextProject development selection");
    }

    private String selectedDevelopmentModule(Map<String,Object> export) {
        var project=(Map<?,?>)export.get("project");
        if(!project.containsKey("development"))return null;
        if(!(project.get("development") instanceof Map<?,?> development)
                || !development.keySet().equals(Set.of("path","moduleName"))
                || !"NEXTDEVELOPER".equals(development.get("path"))
                || !(development.get("moduleName") instanceof String selected)
                || !selected.matches("Next[A-Za-z0-9]{1,72}"))
            throw rule(ErrorCode.VALIDATION_ERROR,"Invalid NextProject development selection");
        return selected;
    }
    private void validate(Map<String,Object> export,String project) {
        if(!Objects.equals(export.get("projectId"),project) || !(export.get("project") instanceof Map<?,?> data)
            || !project.equals(String.valueOf(data.get("id"))) || !(export.get("sourceDigest") instanceof String digest)
            || !digest.matches("[0-9a-f]{64}") || !(export.get("institutionId") instanceof String institution))
            throw rule(ErrorCode.VALIDATION_ERROR,"Invalid versioned NextProject export; no local/mock fallback");
        UUID.fromString(institution);
        if(SecurityContextHolder.getContext().getAuthentication() instanceof JwtAuthenticationToken jwt
                && !institutionAllowed(jwt.getToken(),institution))
            throw rule(ErrorCode.WRONG_PROJECT,"NextProject export belongs to another institution");
        for(String field:List.of("title","problem","baseline","expected_benefit"))
            if(!(data.get(field) instanceof String value) || value.isBlank())throw rule(ErrorCode.VALIDATION_ERROR,"Incomplete NextProject source: "+field);
    }
    private boolean institutionAllowed(Jwt jwt,String institution) {
        Object ids=jwt.getClaim("institution_ids");
        return institution.equals(jwt.getClaimAsString("institution_id")) || ids instanceof Collection<?> list && list.contains(institution);
    }
    private String required(String value,String message){if(value==null||value.isBlank())throw rule(ErrorCode.VALIDATION_ERROR,message);return value;}
    private String write(Object value){try{return json.writeValueAsString(value);}catch(Exception e){throw new IllegalStateException(e);}}
    private DomainRuleException rule(ErrorCode code,String message){return new DomainRuleException(code,message);}
}
