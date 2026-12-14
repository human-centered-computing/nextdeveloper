package org.hcc.nextdeveloper.service;
import java.time.*;
import java.util.*;
import java.math.BigDecimal;
import tools.jackson.databind.ObjectMapper;
import org.hcc.nextdeveloper.core.model.*;
import org.hcc.nextdeveloper.core.exception.DomainRuleException;
import org.hcc.nextdeveloper.core.contracts.NextHumanOversightPort;
import org.hcc.nextdeveloper.service.application.*;
import org.hcc.nextdeveloper.service.persistence.*;
import org.hcc.nextdeveloper.service.contracts.*;
import org.hcc.nextdeveloper.service.provider.AiProviderRouter;
import org.hcc.nextdeveloper.service.security.ActorAuthenticationService;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties="nextdeveloper.roadmap.enabled=true") @AutoConfigureMockMvc @ActiveProfiles("test")
class ProjectWorkspaceTests {
 @Autowired ProjectIntakeService intake;@Autowired FactoryWorkflowService workflow;@Autowired PipelineJobService jobs;
 @Autowired org.springframework.jdbc.core.simple.JdbcClient db;@Autowired ModuleReportService reports;@Autowired GrantJdbcRepository grants;@Autowired ActorAuthenticationService auth;@Autowired MockMvc http;@Autowired ObjectMapper json;
 @MockitoBean NextProjectClient projects;@MockitoBean GitHubWorkspaceClient github;@MockitoBean AiProviderRouter providers;
 @MockitoBean DeliveryWorkflowService delivery;@MockitoBean NextHumanOversightPort oversight;@MockitoBean DeliveryBridgeClient roadmapBridge;
 @Autowired DeliveryGate roadmapGate;
 static final String INSTITUTION="a5bbb209-9809-5982-b8a2-293ab3fd986b";
 ActorPrincipal operator(){return new ActorPrincipal("human-maintainer-1","Test operator",ActorType.HUMAN);}
 String project;
 Map<String,Object> export(String digest){return Map.of("schemaVersion",1,"projectId",project,"institutionId",INSTITUTION,
  "sourceVersion","sha256:"+digest,"sourceDigest",digest,"project",Map.of("id",project,"title","A user supplied title with spaces",
   "problem","Actual source problem, not browser text","baseline","Measured baseline","expected_benefit","Expected only"));}
 ProjectIntakeService.Intake request(){return new ProjectIntakeService.Intake("human-centered-computing/nextcode",null,"NextCode","DemoApp","AI","An operator clarification",
  "2 + 3 equals 5","DemoApp directory only",DataClassification.INTERNAL,BigDecimal.ONE,10);}
 @BeforeEach void setup(){
  project=UUID.randomUUID().toString();var now=Instant.now();
  grants.save(new PermissionGrant("fixture-"+project,operator().actorId(),project,Role.HUMAN_APPROVER,
   Set.of(ActionType.PROPOSE_TASK,ActionType.APPROVE_SCOPE,ActionType.STOP_OR_BLOCK),Set.of(DataClassification.INTERNAL),null,now,now.plusSeconds(600),false,operator().actorId()));
  when(projects.exportProject("Bearer fixture",project)).thenReturn(export("a".repeat(64)));
  when(github.resolveRepositoryHead(anyString())).thenReturn(Optional.of(new GitHubWorkspaceClient.HeadResolution("human-centered-computing/nextcode","main","b".repeat(40),"https://example.invalid")));
 }
 @AfterEach void clean(){SecurityContextHolder.clearContext();}
 @Test void serverImportsExactSourceIdempotentlyAndRejectsStaleSource() {
  String key=UUID.randomUUID().toString();var task=intake.create(operator(),"Bearer fixture",project,key,request());String id=(String)task.get("taskId");
  var actual=workflow.inspectTask(id).task().getSpec();assertTrue(actual.naturalLanguageNeed().startsWith("Actual source problem"));
  assertTrue(actual.naturalLanguageNeed().contains("An operator clarification"));assertEquals("b".repeat(40),actual.sourceRevision());
  assertEquals(id,intake.create(operator(),"Bearer fixture",project,key,request()).get("taskId"));
  assertEquals("DemoApp",intake.binding(id).orElseThrow().get("workspace_path"));
  for(int i=0;i<4;i++)workflow.inspectTask(id);
  verifyNoInteractions(oversight);
  when(projects.exportProject("Bearer fixture",project)).thenReturn(export("c".repeat(64)));
  assertThrows(DomainRuleException.class,()->intake.requireFresh("Bearer fixture",id));
  assertThrows(DomainRuleException.class,()->intake.create(operator(),"Bearer fixture",project,key,request()));
 }
 Map<String,Object> exportWithDevelopment(String digest,Object development){
  var result=new HashMap<>(export(digest));
  @SuppressWarnings("unchecked")
  var projectFields=new HashMap<>((Map<String,Object>)result.get("project"));
  projectFields.put("development",development);
  result.put("project",projectFields);
  return result;
 }
 @Test void intakeBindsCanonicalModuleSelectedInNextProject() {
  when(projects.exportProject("Bearer fixture",project)).thenReturn(exportWithDevelopment("a".repeat(64),
   Map.of("path","NEXTDEVELOPER","moduleName","NextCode")));
  String key=UUID.randomUUID().toString();
  String id=(String)intake.create(operator(),"Bearer fixture",project,key,request()).get("taskId");
  assertEquals("NextCode",intake.binding(id).orElseThrow().get("canonical_module"));
  assertDoesNotThrow(()->intake.requireFresh("Bearer fixture",id));
  assertEquals(id,intake.create(operator(),"Bearer fixture",project,key,request()).get("taskId"));
  verify(github,times(1)).resolveRepositoryHead("human-centered-computing/nextcode");
 }
 @Test void intakeRejectsMismatchedModuleBeforeGitOrWrites() {
  when(projects.exportProject("Bearer fixture",project)).thenReturn(exportWithDevelopment("a".repeat(64),
   Map.of("path","NEXTDEVELOPER","moduleName","NextOther")));
  var rejected=assertThrows(DomainRuleException.class,()->intake.create(operator(),"Bearer fixture",project,UUID.randomUUID().toString(),request()));
  assertEquals(DomainRuleException.ErrorCode.VALIDATION_ERROR,rejected.getCode());
  assertTrue(rejected.getMessage().contains("must match"));
  verifyNoInteractions(github,delivery,roadmapBridge);
  assertEquals(0,db.sql("SELECT COUNT(*) FROM factory_project_bindings WHERE project_id=:project").param("project",project).query(Integer.class).single());
  assertEquals(0,db.sql("SELECT COUNT(*) FROM factory_tasks WHERE project_id=:project").param("project",project).query(Integer.class).single());
 }
 @Test void malformedExplicitDevelopmentSelectionNeverFallsBackToLegacy() {
  for(Object value:Arrays.asList(null,"NEXTDEVELOPER",Map.of(),Map.of("moduleName","NextCode"),
    Map.of("path","NEXTCODE","moduleName","NextCode"),Map.of("path","nextdeveloper","moduleName","NextCode"),
    Map.of("path","NEXTDEVELOPER","moduleName",123),Map.of("path","NEXTDEVELOPER","moduleName","Next Code"),
    Map.of("path","NEXTDEVELOPER","moduleName","NextCode","unexpected",true))) {
   when(projects.exportProject("Bearer fixture",project)).thenReturn(exportWithDevelopment("a".repeat(64),value));
   var rejected=assertThrows(DomainRuleException.class,()->intake.create(operator(),"Bearer fixture",project,UUID.randomUUID().toString(),request()));
   assertEquals(DomainRuleException.ErrorCode.VALIDATION_ERROR,rejected.getCode());
  }
  verifyNoInteractions(github,delivery,roadmapBridge);
  assertEquals(0,db.sql("SELECT COUNT(*) FROM factory_project_bindings WHERE project_id=:project").param("project",project).query(Integer.class).single());
 }
 @Test void freshCheckRejectsSelectionMismatchEvenIfExportDigestIsUnchanged() {
  when(projects.exportProject("Bearer fixture",project)).thenReturn(exportWithDevelopment("a".repeat(64),
   Map.of("path","NEXTDEVELOPER","moduleName","NextCode")));
  String task=(String)intake.create(operator(),"Bearer fixture",project,UUID.randomUUID().toString(),request()).get("taskId");
  when(projects.exportProject("Bearer fixture",project)).thenReturn(exportWithDevelopment("a".repeat(64),
   Map.of("path","NEXTDEVELOPER","moduleName","NextOther")));
  assertThrows(DomainRuleException.class,()->intake.requireFresh("Bearer fixture",task));
  verify(github,times(1)).resolveRepositoryHead("human-centered-computing/nextcode");
  verifyNoInteractions(delivery,roadmapBridge);
 }

 @Test void jobReturnsBeforeModelWorkRetainsStatusAndRevokesDelegation()throws Exception {
  String task=(String)intake.create(operator(),"Bearer fixture",project,UUID.randomUUID().toString(),request()).get("taskId");
  workflow.approveScope(operator(),task,"scope-"+task,"Fixture scope");
  when(delivery.advance(any(),eq(task),anyString(),anyString(),anyInt())).thenReturn(Map.of("status","WAITING_HUMAN","role","ORCHESTRATOR"));
  String body=json.writeValueAsString(Map.of("operation","DELIVERY_ADVANCE","producerProviderId","enabled-producer","reviewerProviderId","human-review","maxRounds",2));
  String key=UUID.randomUUID().toString();
  var created=http.perform(post("/api/v1/tasks/"+task+"/jobs").header("X-ND-Actor-Id",operator().actorId()).header("X-ND-Actor-Token","pilot-maint-token-01")
   .header("Authorization","Bearer fixture").header("Idempotency-Key",key).contentType("application/json").content(body))
   .andExpect(status().isAccepted()).andExpect(jsonPath("$.state").value("QUEUED")).andReturn().getResponse().getContentAsString();
  String id=json.readTree(created).get("job_id").asText();verifyNoInteractions(delivery);
  assertEquals(id,jobs.enqueue(operator(),task,key,"DELIVERY_ADVANCE","enabled-producer","human-review",2,Instant.now().plusSeconds(600)).get("job_id"));
  jobs.execute(id);assertEquals("SUCCEEDED",jobs.inspect(operator(),task,id).get("state"));
  assertTrue(grants.findById("delegation-"+id).orElseThrow().revoked());
  assertTrue(grants.findByActorId(operator().actorId()).stream().noneMatch(g->g.grantId().equals("delegation-"+id)));
  assertThrows(DomainRuleException.class,()->jobs.inspect(new ActorPrincipal("human-other-proj","Other",ActorType.HUMAN),task,id));
 }
 @Test void viewRoleDoesNotConferCodeExecutionOrReviewAuthority() {
  var token=Jwt.withTokenValue("fixture").header("alg","RS256").subject("subject").claim("preferred_username",operator().actorId())
   .claim("realm_access",Map.of("roles",List.of("nextdeveloper.view"))).expiresAt(Instant.now().plusSeconds(600)).build();
  SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(token,List.of()));
  var session=auth.resolveOidcSessionGrants(operator(),project,Instant.now());
  assertTrue(session.stream().anyMatch(g->g.allowedActions().contains(ActionType.READ_TASK)));
  assertFalse(session.stream().anyMatch(g->g.allowedActions().contains(ActionType.EXECUTE_AI)||g.allowedActions().contains(ActionType.SUBMIT_REVISION)||g.allowedActions().contains(ActionType.RECORD_INDEPENDENT_CHECK)));
 }
 @Test void disabledRouteDoesNotStartWork() {
  String task=(String)intake.create(operator(),"Bearer fixture",project,UUID.randomUUID().toString(),request()).get("taskId");workflow.approveScope(operator(),task,"scope-"+task,"Fixture scope");
  when(providers.requireAvailable(eq("disabled"),any())).thenThrow(new DomainRuleException(DomainRuleException.ErrorCode.CHECK_UNAVAILABLE,"Disabled fixture"));
  assertThrows(DomainRuleException.class,()->jobs.enqueue(operator(),task,UUID.randomUUID().toString(),"DELIVERY_ADVANCE","disabled","human-review",1,null));
  assertEquals(WorkflowState.SCOPED,workflow.inspectTask(task).task().getState());assertTrue(jobs.list(operator(),task).isEmpty());
 }
 @Test void userSessionCannotGrantItsAuthorityToWorkerOrOtherUser() {
  var token=Jwt.withTokenValue("fixture").header("alg","RS256").subject("subject").claim("preferred_username",operator().actorId())
   .claim("realm_access",Map.of("roles",List.of("NEXTDEVELOPER_ADMIN"))).expiresAt(Instant.now().plusSeconds(600)).build();
  SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(token,List.of()));
  assertFalse(auth.resolveOidcSessionGrants(operator(),project,Instant.now()).isEmpty());
  assertTrue(auth.resolveOidcSessionGrants(new ActorPrincipal("worker","Worker",ActorType.AI_WORKLOAD),project,Instant.now()).isEmpty());
  assertTrue(auth.resolveOidcSessionGrants(new ActorPrincipal("other-user","Other",ActorType.HUMAN),project,Instant.now()).isEmpty());
 }

 @Test void queuedJobRechecksSourceAndRejectsLegacyDirectAdvance()throws Exception {
  String task=(String)intake.create(operator(),"Bearer fixture",project,UUID.randomUUID().toString(),request()).get("taskId");
  workflow.approveScope(operator(),task,"scope-"+task,"Fixture scope");
  String id=(String)jobs.enqueue(operator(),task,UUID.randomUUID().toString(),"DELIVERY_ADVANCE","enabled-producer","human-review",1,null,"Bearer fixture").get("job_id");
  when(projects.exportProject("Bearer fixture",project)).thenReturn(export("c".repeat(64)));
  jobs.execute(id);
  assertEquals("FAILED",jobs.inspect(operator(),task,id).get("state"));
  assertEquals("STALE_REVISION",jobs.inspect(operator(),task,id).get("error_code"));
  http.perform(post("/api/v1/tasks/"+task+"/delivery/advance").header("X-ND-Actor-Id",operator().actorId()).header("X-ND-Actor-Token","pilot-maint-token-01")
   .header("Authorization","Bearer fixture").contentType("application/json").content("{\"producerProviderId\":\"enabled-producer\",\"reviewerProviderId\":\"human-review\"}"))
   .andExpect(status().isConflict()).andExpect(jsonPath("$.errorCode").value("STALE_REVISION"));
  http.perform(post("/api/v1/tasks/"+task+"/module-reports/unused/decision").header("X-ND-Actor-Id",operator().actorId()).header("X-ND-Actor-Token","pilot-maint-token-01")
   .header("Authorization","Bearer fixture").contentType("application/json").content("{\"approved\":true,\"rationale\":\"review\"}"))
   .andExpect(status().isConflict());
  verifyNoInteractions(delivery);
 }
 @Test void jobMarkerCannotRestoreRevokedProjectPermission() {
  String task=(String)intake.create(operator(),"Bearer fixture",project,UUID.randomUUID().toString(),request()).get("taskId");
  workflow.approveScope(operator(),task,"scope-"+task,"Fixture scope");
  String id=(String)jobs.enqueue(operator(),task,UUID.randomUUID().toString(),"DELIVERY_ADVANCE","enabled-producer","human-review",1,null,"Bearer fixture").get("job_id");
  assertTrue(grants.findByActorId(operator().actorId()).stream().noneMatch(g->g.grantId().startsWith("delegation-")));
  grants.revoke("fixture-"+project);
  assertThrows(DomainRuleException.class,()->workflow.authorizePipelineOperator(operator(),workflow.inspectTask(task).task().getSpec()));
  jobs.execute(id);
  assertEquals("FAILED",db.sql("SELECT state FROM factory_jobs WHERE job_id=:id").param("id",id).query(String.class).single());
  verifyNoInteractions(delivery);
 }
 @Test void recoveryOnlyFencesExpiredLeases() {
  String task=(String)intake.create(operator(),"Bearer fixture",project,UUID.randomUUID().toString(),request()).get("taskId");
  workflow.approveScope(operator(),task,"scope-"+task,"Fixture scope");
  String id=(String)jobs.enqueue(operator(),task,UUID.randomUUID().toString(),"DELIVERY_ADVANCE","enabled-producer","human-review",1,null,"Bearer fixture").get("job_id");
  db.sql("UPDATE factory_jobs SET owner_id='another-live-process',state='RUNNING',lease_expires_at=:lease WHERE job_id=:id")
    .param("id",id).param("lease",java.sql.Timestamp.from(Instant.now().plusSeconds(60))).update();
  jobs.recoverInterrupted();
  assertEquals("RUNNING",jobs.inspect(operator(),task,id).get("state"));
  db.sql("UPDATE factory_jobs SET lease_expires_at=:lease WHERE job_id=:id").param("id",id).param("lease",java.sql.Timestamp.from(Instant.now().minusSeconds(1))).update();
  jobs.recoverInterrupted();
  assertEquals("INTERRUPTED",jobs.inspect(operator(),task,id).get("state"));
  jobs.execute(id);assertEquals("INTERRUPTED",jobs.inspect(operator(),task,id).get("state"));
  verifyNoInteractions(delivery);
 }
 @Test void retainedGrantCannotBypassInstitutionInModuleReports() {
  String task=(String)intake.create(operator(),"Bearer fixture",project,UUID.randomUUID().toString(),request()).get("taskId");
  workflow.approveScope(operator(),task,"scope-"+task,"Fixture scope");
  var now=Instant.now();
  grants.save(new PermissionGrant("report-"+project,operator().actorId(),project,Role.ANALYST,Set.of(ActionType.SUBMIT_REVISION),Set.of(DataClassification.INTERNAL),null,now,now.plusSeconds(600),false,operator().actorId()));
  var jwt=Jwt.withTokenValue("fixture").header("alg","RS256").subject(operator().actorId()).claim("preferred_username",operator().actorId()).claim("institution_id",UUID.randomUUID().toString()).expiresAt(now.plusSeconds(600)).build();
  SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt,List.of()));
  assertThrows(DomainRuleException.class,()->reports.submit(operator(),task,Role.ANALYST,"Wrong institution report"));
 }

 @Test void canonicalRoadmapProposalRequiresFreshApprovedReportAndExplicitDisclosure()throws Exception {
  String task=(String)intake.create(operator(),"Bearer fixture",project,UUID.randomUUID().toString(),request()).get("taskId");
  workflow.approveScope(operator(),task,"scope-"+task,"Fixture scope");
  String url="/api/v1/tasks/"+task+"/roadmap";
  when(roadmapBridge.call(eq("roadmap-read"),anyMap())).thenReturn(Map.of("baseCommitSha","a".repeat(40),"blobSha","","status","ABSENT"));
  http.perform(get(url).header("X-ND-Actor-Id",operator().actorId()).header("X-ND-Actor-Token","pilot-maint-token-01").header("Authorization","Bearer fixture"))
   .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("ABSENT"));
  String report=UUID.randomUUID().toString();
  Map<String,Object> payload=new HashMap<>(Map.of("expectedBase","a".repeat(40),"expectedBlob","","reportId",report,"confirmPublication",false));
  http.perform(post(url+"/propose").header("X-ND-Actor-Id",operator().actorId()).header("X-ND-Actor-Token","pilot-maint-token-01").header("Authorization","Bearer fixture").contentType("application/json").content(json.writeValueAsString(payload))).andExpect(status().isBadRequest());
  payload.put("confirmPublication",true);
  http.perform(post(url+"/propose").header("X-ND-Actor-Id",operator().actorId()).header("X-ND-Actor-Token","pilot-maint-token-01").header("Authorization","Bearer fixture").contentType("application/json").content(json.writeValueAsString(payload))).andExpect(status().isUnprocessableEntity());
  verify(roadmapBridge,never()).call(eq("roadmap-propose"),anyMap());
  for(Role role:List.of(Role.ORCHESTRATOR,Role.ANALYST)) {
   String id=role==Role.ANALYST?report:UUID.randomUUID().toString();
   var at=java.sql.Timestamp.from(Instant.now());
   db.sql("INSERT INTO module_reports(report_id,task_id,role,source_revision,author_id,author_type,content,created_at,context_digest) VALUES (:id,:task,:role,:source,'synthetic-author','HUMAN','Synthetic review evidence',:at,:context)")
    .param("id",id).param("task",task).param("role",role.name()).param("source","b".repeat(40)).param("at",at).param("context",roadmapGate.context(task,role)).update();
   db.sql("INSERT INTO module_report_decisions(report_id,reviewer_id,approved,rationale,created_at) VALUES (:id,'synthetic-independent-reviewer',TRUE,'Synthetic approved fixture',:at)").param("id",id).param("at",at).update();
  }
  when(roadmapBridge.call(eq("roadmap-propose"),anyMap())).thenReturn(Map.of("status","PROPOSAL_BRANCH_ONLY"));
  http.perform(post(url+"/propose").header("X-ND-Actor-Id",operator().actorId()).header("X-ND-Actor-Token","pilot-maint-token-01").header("Authorization","Bearer fixture").contentType("application/json").content(json.writeValueAsString(payload))).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("PROPOSAL_BRANCH_ONLY"));
  verify(roadmapBridge).call(eq("roadmap-propose"),argThat(m->project.equals(m.get("projectId"))&&report.equals(m.get("reportId"))&&String.valueOf(m.get("content")).contains("Synthetic review evidence")));
 }
}
