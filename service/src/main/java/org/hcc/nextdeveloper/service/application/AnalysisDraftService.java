package org.hcc.nextdeveloper.service.application;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Collection;
import java.util.Map;
import java.util.UUID;
import org.hcc.nextdeveloper.core.engine.DigestUtils;
import org.hcc.nextdeveloper.core.exception.DomainRuleException;
import org.hcc.nextdeveloper.core.exception.DomainRuleException.ErrorCode;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/** Private versioned human work. Approval here never confers publication authority. */
@Service
public class AnalysisDraftService {
    private final ProjectIntakeService projects;
    private final JdbcClient db;
    private final TransactionTemplate writes;

    public AnalysisDraftService(ProjectIntakeService projects, JdbcClient db, TransactionTemplate writes) {
        this.projects=projects;
        this.db=db;
        this.writes=writes;
    }

    public record DraftSubmission(Integer priorRevision,String body) {}
    public record ReviewSubmission(String bodyDigest,String decision) {}
    public record Draft(String requestId,String projectId,String canonicalModule,String sourceDigest,
        int revision,boolean current,String body,String bodyDigest,String status,
        boolean humanReviewed,boolean publicationAuthorized) {}

    public Draft save(String project,String request,DraftSubmission input,Jwt jwt) {
        if(input==null || input.priorRevision()==null || input.priorRevision()<0
            || input.body()==null || input.body().isBlank() || input.body().length()>16000 || input.body().indexOf(0)>=0)
            throw rule(ErrorCode.VALIDATION_ERROR,"Provide 1–16000 characters of analysis and the prior revision number");
        var context=authorize(project,request,jwt,ProjectIntakeService.AnalysisAccess.CREATE);
        return writes.execute(tx->{
            requestRow(context,true,jwt,true);
            int latest=latest(request);
            if(latest!=input.priorRevision())
                throw rule(ErrorCode.STALE_REVISION,"Analysis draft changed; reopen the current revision");
            int revision=latest+1;
            String digest=DigestUtils.sha256Hex(input.body());
            db.sql("""
                INSERT INTO factory_analysis_revisions(request_id,revision_no,author_subject,body_text,body_digest,created_at)
                VALUES (:request,:revision,:subject,:body,:digest,:at)
                """).param("request",request).param("revision",revision).param("subject",jwt.getSubject())
                .param("body",input.body()).param("digest",digest).param("at",now()).update();
            return new Draft(request,project,context.module(),context.digest(),revision,true,input.body(),digest,"DRAFT",false,false);
        });
    }

    public Draft read(String project,String request,int revision,Jwt jwt) {
        var context=authorize(project,request,jwt,ProjectIntakeService.AnalysisAccess.READ);
        requestRow(context,false,jwt,false);
        int latest=latest(request);
        return draft(context,revision==0?latest:revision,latest);
    }

    public Draft review(String project,String request,int revision,ReviewSubmission input,Jwt jwt) {
        if(input==null || input.bodyDigest()==null || !input.bodyDigest().matches("[a-f0-9]{64}")
            || !("ANALYSIS_APPROVED".equals(input.decision()) || "CHANGES_REQUESTED".equals(input.decision())))
            throw rule(ErrorCode.VALIDATION_ERROR,"An exact draft digest and supported human decision are required");
        var context=authorize(project,request,jwt,ProjectIntakeService.AnalysisAccess.REVIEW);
        return writes.execute(tx->{
            var record=requestRow(context,true,jwt,false);
            int latest=latest(request);
            if(record.get("requested_by_subject").equals(jwt.getSubject()))throw selfReview();
            if(latest!=revision)
                throw rule(ErrorCode.STALE_REVISION,"Review only the current analysis revision");
            var row=revisionRow(request,revision);
            if(row.get("author_subject").equals(jwt.getSubject()))throw selfReview();
            if(!input.bodyDigest().equals(row.get("body_digest")))
                throw rule(ErrorCode.STALE_REVISION,"The reviewed analysis digest changed");
            if(row.get("decision")!=null)
                throw rule(ErrorCode.CONFLICTING_REPLAY,"This analysis revision already has its human decision");
            db.sql("""
                INSERT INTO factory_analysis_reviews(request_id,revision_no,reviewer_subject,decision,reviewed_at)
                VALUES (:request,:revision,:subject,:decision,:at)
                """).param("request",request).param("revision",revision).param("subject",jwt.getSubject())
                .param("decision",input.decision()).param("at",now()).update();
            return view(context,revision,latest,row,input.decision());
        });
    }

    private record Context(String institution,String project,String request,String module,String digest) {}

    private Context authorize(String project,String request,Jwt jwt,ProjectIntakeService.AnalysisAccess privilege) {
        if(!UUID.fromString(request).toString().equals(request))
            throw rule(ErrorCode.VALIDATION_ERROR,"Use the canonical analysis request identifier");
        var authorized=projects.authorizedAnalysis(project,jwt,privilege);
        if(jwt.getSubject().length()>200 || !jwt.getExpiresAt().isAfter(Instant.now()))
            throw rule(ErrorCode.UNAUTHORIZED,"Verified NextID login is required");
        return new Context(authorized.institutionId(),project,request,authorized.brief().canonicalModule(),authorized.brief().sourceDigest());
    }

    private Map<String,Object> requestRow(Context context,boolean lock,Jwt jwt,boolean ownerOnly) {
        var rows=db.sql("""
            SELECT requested_by_subject,canonical_module,source_digest FROM factory_analysis_requests
            WHERE request_id=:request AND institution_id=:institution AND project_id=:project
            """+(lock?" FOR UPDATE":"")).param("request",context.request()).param("institution",context.institution())
            .param("project",context.project()).query().listOfRows();
        if(rows.isEmpty())throw forbidden();
        var row=rows.getFirst();
        if(!row.get("requested_by_subject").equals(jwt.getSubject()) && (ownerOnly || !reviewer(jwt)))throw forbidden();
        if(!context.module().equals(row.get("canonical_module")) || !context.digest().equals(row.get("source_digest")))
            throw rule(ErrorCode.STALE_REVISION,"NextProject changed; begin a review with a new analysis request");
        return row;
    }

    private int latest(String request) {
        return db.sql("SELECT COALESCE(MAX(revision_no),0) FROM factory_analysis_revisions WHERE request_id=:request")
            .param("request",request).query(Integer.class).single();
    }

    private Map<String,Object> revisionRow(String request,int revision) {
        var rows=db.sql("""
            SELECT d.author_subject,d.body_text,d.body_digest,r.decision FROM factory_analysis_revisions d
            LEFT JOIN factory_analysis_reviews r ON d.request_id=r.request_id AND d.revision_no=r.revision_no
            WHERE d.request_id=:request AND d.revision_no=:revision
            """).param("request",request).param("revision",revision).query().listOfRows();
        if(rows.isEmpty())throw rule(ErrorCode.VALIDATION_ERROR,"Requested analysis revision was not found");
        return rows.getFirst();
    }

    private Draft draft(Context context,int revision,int latest) {
        var row=revisionRow(context.request(),revision);
        return view(context,revision,latest,row,(String)row.get("decision"));
    }

    private Draft view(Context c,int revision,int latest,Map<String,Object> row,String decision) {
        return new Draft(c.request(),c.project(),c.module(),c.digest(),revision,revision==latest,
            (String)row.get("body_text"),(String)row.get("body_digest"),
            decision==null?"DRAFT":decision,decision!=null,false);
    }

    private static boolean reviewer(Jwt jwt) {
        return jwt.getClaim("realm_access") instanceof Map<?,?> realm
            && realm.get("roles") instanceof Collection<?> roles && roles.contains("nextdeveloper.review");
    }

    private static Timestamp now() { return Timestamp.from(Instant.now()); }
    private static DomainRuleException forbidden() { return rule(ErrorCode.WRONG_PROJECT,"Analysis access is not authorized"); }
    private static DomainRuleException selfReview() { return rule(ErrorCode.SELF_APPROVAL_FORBIDDEN,"An independent human reviewer is required"); }
    private static DomainRuleException rule(ErrorCode code,String detail) { return new DomainRuleException(code,detail); }
}
