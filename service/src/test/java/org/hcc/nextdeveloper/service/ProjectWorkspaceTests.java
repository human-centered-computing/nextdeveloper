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
 @Autowired AnalysisDraftService analysisDrafts;@Autowired ProjectIntakeService intake;@Autowired FactoryWorkflowService workflow;@Autowired PipelineJobService jobs;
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

 Jwt briefToken(String institution,String client,String audience,String role) {
  return Jwt.withTokenValue("fixture").header("alg","RS256").subject("synthetic-viewer")
   .issuer("https://identity.example.invalid/realms/synthetic").expiresAt(Instant.now().plusSeconds(600))
   .audience(List.of(audience)).claim("azp",client).claim("institution_id",institution)
   .claim("realm_access",Map.of("roles",List.of(role))).build();
 }
 @Test void authorizedPreRepositoryBriefIsOnlySourceInputAndNeverCreatesTask() {
  when(projects.exportProject("Bearer fixture",project)).thenReturn(exportWithDevelopment("a".repeat(64),
   Map.of("path","NEXTDEVELOPER","moduleName","NextCode")));
  var brief=intake.prepareAnalysis(project,briefToken(INSTITUTION,"nextdeveloper-web","nextdeveloper-api","nextdeveloper.create"));
  assertEquals("ANALYSIS_BRIEF_PREPARED",brief.state());
  assertEquals(project,brief.projectId());assertEquals("NextCode",brief.canonicalModule());
  assertEquals("a".repeat(64),brief.sourceDigest());
  assertEquals(List.of("ORCHESTRATOR","ANALYST"),brief.planningStages());
  assertEquals("Actual source problem, not browser text",brief.sourceInput().problem());
  assertFalse(brief.analysisRequested());assertFalse(brief.humanReviewed());
  assertFalse(brief.persisted());assertFalse(brief.repositoryRequired());
  verify(projects).exportProject("Bearer fixture",project);
  verifyNoInteractions(github,providers,oversight,delivery,roadmapBridge);
  assertEquals(0,db.sql("SELECT COUNT(*) FROM factory_tasks WHERE project_id=:project").param("project",project).query(Integer.class).single());
  assertEquals(0,db.sql("SELECT COUNT(*) FROM actors WHERE actor_id='synthetic-viewer'").query(Integer.class).single());
 }
 @Test void preRepositoryBriefRejectsNoRoleClientOrAudienceBeforeReadingSource() {
  for(Jwt rejected:List.of(
   briefToken(INSTITUTION,"nextdeveloper-web","nextdeveloper-api","nextdeveloper.view"),
   briefToken(INSTITUTION,"other-client","nextdeveloper-api","nextdeveloper.create"),
   briefToken(INSTITUTION,"nextdeveloper-web","unrelated-api","nextdeveloper.create"))) {
   assertThrows(DomainRuleException.class,()->intake.prepareAnalysis(project,rejected));
  }
  assertThrows(DomainRuleException.class,()->intake.prepareAnalysis(project,null));
  verifyNoInteractions(projects,github,providers,delivery,roadmapBridge);
 }
 @Test void preRepositoryBriefRejectsWrongInstitutionAndUnselectedOrUnversionedSource() {
  Jwt user=briefToken(INSTITUTION,"nextdeveloper-web","nextdeveloper-api","nextdeveloper.create");
  when(projects.exportProject("Bearer fixture",project)).thenReturn(exportWithDevelopment("a".repeat(64),
   Map.of("path","NEXTDEVELOPER","moduleName","NextCode")));
  assertThrows(DomainRuleException.class,()->intake.prepareAnalysis(project,
   briefToken(UUID.randomUUID().toString(),"nextdeveloper-web","nextdeveloper-api","nextdeveloper.create")));
  when(projects.exportProject("Bearer fixture",project)).thenReturn(export("a".repeat(64)));
  assertThrows(DomainRuleException.class,()->intake.prepareAnalysis(project,user));
  var unversioned=exportWithDevelopment("a".repeat(64),Map.of("path","NEXTDEVELOPER","moduleName","NextCode"));
  unversioned.put("sourceVersion","unbound");
  when(projects.exportProject("Bearer fixture",project)).thenReturn(unversioned);
  assertThrows(DomainRuleException.class,()->intake.prepareAnalysis(project,user));
  verifyNoInteractions(github,providers,delivery,roadmapBridge);
 }
 @Test void standalonePilotHeadersDoNotAuthorizePreRepositoryBrief()throws Exception{
  http.perform(get("/api/v1/projects/"+project+"/analysis-brief")
   .header("X-ND-Actor-Id",operator().actorId()).header("X-ND-Actor-Token","pilot-maint-token-01"))
   .andExpect(status().isForbidden()).andExpect(jsonPath("$.errorCode").value("UNAUTHORIZED"));
  verifyNoInteractions(projects,github,providers,delivery,roadmapBridge);
 }

 @Test void pendingAnalysisRequestsPersistMinimizedDataAndReplayByAuthorizedScope() {
  var export=exportWithDevelopment("a".repeat(64),Map.of("path","NEXTDEVELOPER","moduleName","NextCode"));
  @SuppressWarnings("unchecked")
  var projectFields=(Map<String,Object>)export.get("project");
  projectFields.put("feedbackLinks",List.of("synthetic-private-reference"));
  when(projects.exportProject("Bearer fixture",project)).thenReturn(export);
  Jwt user=briefToken(INSTITUTION,"nextdeveloper-web","nextdeveloper-api","nextdeveloper.create");
  var expected=new ProjectIntakeService.AnalysisSelection("NextCode","a".repeat(64));
  String key=UUID.randomUUID().toString();
  var printed=intake.requestAnalysis(project,key,expected,user);
  assertEquals("REQUESTED",printed.status());assertFalse(printed.replayed());
  assertFalse(printed.humanReviewed());assertFalse(printed.automatedWorkStarted());
  var replay=intake.requestAnalysis(project,key,expected,user);
  assertEquals(printed.requestId(),replay.requestId());assertTrue(replay.replayed());
  var rows=db.sql("SELECT * FROM factory_analysis_requests WHERE project_id=:project")
    .param("project",project).query().listOfRows();
  assertEquals(1,rows.size());
  var stored=rows.getFirst();
  assertEquals(Set.of("request_id","institution_id","project_id","canonical_module","source_digest","requested_by_subject","request_key","status","requested_at"),stored.keySet());
  assertEquals(user.getSubject(),stored.get("requested_by_subject"));
  assertEquals(INSTITUTION,stored.get("institution_id"));
  assertEquals("a".repeat(64),stored.get("source_digest"));
  assertFalse(stored.toString().contains("synthetic-private-reference"));
  assertEquals(0,db.sql("SELECT COUNT(*) FROM factory_tasks WHERE project_id=:project").param("project",project).query(Integer.class).single());
  assertEquals(0,db.sql("SELECT COUNT(*) FROM actors WHERE actor_id='synthetic-viewer'").query(Integer.class).single());
  verifyNoInteractions(github,providers,oversight,delivery,roadmapBridge);
 }
 @Test void pendingAnalysisRejectsForeignInstitutionStaleModuleOrDigestAndConflictingReplay() {
  when(projects.exportProject("Bearer fixture",project)).thenReturn(exportWithDevelopment("a".repeat(64),
   Map.of("path","NEXTDEVELOPER","moduleName","NextCode")));
  Jwt user=briefToken(INSTITUTION,"nextdeveloper-web","nextdeveloper-api","nextdeveloper.create");
  Jwt outsider=briefToken(UUID.randomUUID().toString(),"nextdeveloper-web","nextdeveloper-api","nextdeveloper.create");
  String key=UUID.randomUUID().toString();
  var expected=new ProjectIntakeService.AnalysisSelection("NextCode","a".repeat(64));
  assertEquals(DomainRuleException.ErrorCode.WRONG_PROJECT,
   assertThrows(DomainRuleException.class,()->intake.requestAnalysis(project,key,expected,outsider)).getCode());
  for(var stale:List.of(new ProjectIntakeService.AnalysisSelection("NextOther","a".repeat(64)),
                        new ProjectIntakeService.AnalysisSelection("NextCode","b".repeat(64)))) {
   assertEquals(DomainRuleException.ErrorCode.STALE_REVISION,
     assertThrows(DomainRuleException.class,()->intake.requestAnalysis(project,key,stale,user)).getCode());
  }
  assertEquals(0,db.sql("SELECT COUNT(*) FROM factory_analysis_requests WHERE project_id=:project").param("project",project).query(Integer.class).single());
  var created=intake.requestAnalysis(project,key,expected,user);
  when(projects.exportProject("Bearer fixture",project)).thenReturn(exportWithDevelopment("b".repeat(64),
    Map.of("path","NEXTDEVELOPER","moduleName","NextCode")));
  assertEquals(DomainRuleException.ErrorCode.CONFLICTING_REPLAY,
    assertThrows(DomainRuleException.class,()->intake.requestAnalysis(project,key,
      new ProjectIntakeService.AnalysisSelection("NextCode","b".repeat(64)),user)).getCode());
  assertEquals(created.sourceDigest(),db.sql("SELECT source_digest FROM factory_analysis_requests WHERE request_id=:id")
    .param("id",created.requestId()).query(String.class).single());
  verifyNoInteractions(github,providers,oversight,delivery,roadmapBridge);
 }
 @Test void pendingAnalysisIsNotAuthorizedByStandalonePilotHeaders()throws Exception {
  http.perform(post("/api/v1/projects/"+project+"/analysis-requests")
   .header("X-ND-Actor-Id",operator().actorId()).header("X-ND-Actor-Token","pilot-maint-token-01")
   .header("Idempotency-Key",UUID.randomUUID().toString()).contentType("application/json")
   .content(json.writeValueAsString(new ProjectIntakeService.AnalysisSelection("NextCode","a".repeat(64)))))
   .andExpect(status().isForbidden()).andExpect(jsonPath("$.errorCode").value("UNAUTHORIZED"));
  verifyNoInteractions(projects,github,providers,delivery,roadmapBridge);
 }
 @Test void concurrentIdenticalAnalysisRequestsLeaveOnePendingRecord()throws Exception {
  when(projects.exportProject("Bearer fixture",project)).thenReturn(exportWithDevelopment("a".repeat(64),
   Map.of("path","NEXTDEVELOPER","moduleName","NextCode")));
  Jwt user=briefToken(INSTITUTION,"nextdeveloper-web","nextdeveloper-api","nextdeveloper.create");
  var expected=new ProjectIntakeService.AnalysisSelection("NextCode","a".repeat(64));
  String key=UUID.randomUUID().toString();
  try(var pool=java.util.concurrent.Executors.newFixedThreadPool(2)){
   var first=pool.submit(()->intake.requestAnalysis(project,key,expected,user));
   var second=pool.submit(()->intake.requestAnalysis(project,key,expected,user));
   var a=first.get(5,java.util.concurrent.TimeUnit.SECONDS);var b=second.get(5,java.util.concurrent.TimeUnit.SECONDS);
   assertEquals(a.requestId(),b.requestId());assertNotEquals(a.replayed(),b.replayed());
  }
  assertEquals(1,db.sql("SELECT COUNT(*) FROM factory_analysis_requests WHERE project_id=:project")
   .param("project",project).query(Integer.class).single());
  verifyNoInteractions(github,providers,delivery,roadmapBridge);
 }

 Jwt draftToken(String subject,String institution,String... roles) {
  return Jwt.withTokenValue("fixture").header("alg","RS256").subject(subject)
   .issuer("https://identity.example.invalid/realms/synthetic").expiresAt(Instant.now().plusSeconds(600))
   .audience(List.of("nextdeveloper-api")).claim("azp","nextdeveloper-web").claim("institution_id",institution)
   .claim("realm_access",Map.of("roles",List.of(roles))).build();
 }
 String requestForDraft(Jwt owner) {
  when(projects.exportProject("Bearer fixture",project)).thenReturn(exportWithDevelopment("a".repeat(64),
   Map.of("path","NEXTDEVELOPER","moduleName","NextCode")));
  return intake.requestAnalysis(project,UUID.randomUUID().toString(),
    new ProjectIntakeService.AnalysisSelection("NextCode","a".repeat(64)),owner).requestId();
 }
 @Test void privateHumanDraftsRemainImmutableAndRequireIndependentReviewForEachRevision() {
  Jwt owner=draftToken("synthetic-author",INSTITUTION,"nextdeveloper.create");
  Jwt reviewer=draftToken("synthetic-reviewer",INSTITUTION,"nextdeveloper.review");
  String request=requestForDraft(owner);
  var one=analysisDrafts.save(project,request,new AnalysisDraftService.DraftSubmission(0,"Synthetic human analysis v1"),owner);
  assertEquals(1,one.revision());assertEquals("DRAFT",one.status());assertFalse(one.humanReviewed());
  assertFalse(one.publicationAuthorized());
  assertEquals(one,analysisDrafts.read(project,request,0,reviewer));
  var reviewed=analysisDrafts.review(project,request,1,
   new AnalysisDraftService.ReviewSubmission(one.bodyDigest(),"ANALYSIS_APPROVED"),reviewer);
  assertEquals("ANALYSIS_APPROVED",reviewed.status());assertTrue(reviewed.humanReviewed());
  assertFalse(reviewed.publicationAuthorized());
  var two=analysisDrafts.save(project,request,new AnalysisDraftService.DraftSubmission(1,"Synthetic human analysis v2"),owner);
  assertEquals(2,two.revision());assertNotEquals(one.bodyDigest(),two.bodyDigest());
  assertEquals("DRAFT",two.status());assertFalse(two.humanReviewed());
  var historical=analysisDrafts.read(project,request,1,owner);
  assertFalse(historical.current());assertEquals(one.body(),historical.body());
  assertEquals("ANALYSIS_APPROVED",historical.status());
  assertEquals(two,analysisDrafts.read(project,request,0,owner));
  assertEquals(DomainRuleException.ErrorCode.STALE_REVISION,
   assertThrows(DomainRuleException.class,()->analysisDrafts.review(project,request,1,
    new AnalysisDraftService.ReviewSubmission(one.bodyDigest(),"ANALYSIS_APPROVED"),reviewer)).getCode());
  assertEquals(2,db.sql("SELECT COUNT(*) FROM factory_analysis_revisions WHERE request_id=:request").param("request",request).query(Integer.class).single());
  assertEquals(1,db.sql("SELECT COUNT(*) FROM factory_analysis_reviews WHERE request_id=:request").param("request",request).query(Integer.class).single());
  assertEquals(0,db.sql("SELECT COUNT(*) FROM factory_tasks WHERE project_id=:project").param("project",project).query(Integer.class).single());
  verifyNoInteractions(github,providers,oversight,delivery,roadmapBridge);
 }
 @Test void draftBodiesCannotBeReadOrChangedByOtherAuthorsOrInstitutions() {
  Jwt owner=draftToken("synthetic-author",INSTITUTION,"nextdeveloper.create");
  Jwt other=draftToken("synthetic-other-writer",INSTITUTION,"nextdeveloper.create");
  String request=requestForDraft(owner);
  var saved=analysisDrafts.save(project,request,new AnalysisDraftService.DraftSubmission(0,"Synthetic restricted-draft placeholder"),owner);
  assertEquals(DomainRuleException.ErrorCode.WRONG_PROJECT,
   assertThrows(DomainRuleException.class,()->analysisDrafts.read(project,request,1,other)).getCode());
  assertEquals(DomainRuleException.ErrorCode.WRONG_PROJECT,
   assertThrows(DomainRuleException.class,()->analysisDrafts.save(project,request,new AnalysisDraftService.DraftSubmission(1,"Another actor tries to write"),other)).getCode());
  Jwt foreign=draftToken("synthetic-other-institution",UUID.randomUUID().toString(),"nextdeveloper.review");
  assertEquals(DomainRuleException.ErrorCode.WRONG_PROJECT,
   assertThrows(DomainRuleException.class,()->analysisDrafts.read(project,request,1,foreign)).getCode());
  assertEquals(DomainRuleException.ErrorCode.WRONG_PROJECT,
   assertThrows(DomainRuleException.class,()->analysisDrafts.review(project,request,1,
    new AnalysisDraftService.ReviewSubmission(saved.bodyDigest(),"ANALYSIS_APPROVED"),other)).getCode());
  verifyNoInteractions(github,providers,delivery,roadmapBridge);
 }
 @Test void reviewsBlockSelfApprovalStaleDigestsAndRepeatedDecisions() {
  Jwt owner=draftToken("synthetic-author",INSTITUTION,"nextdeveloper.create","nextdeveloper.review");
  Jwt reviewer=draftToken("synthetic-reviewer",INSTITUTION,"nextdeveloper.review");
  String request=requestForDraft(owner);
  var saved=analysisDrafts.save(project,request,new AnalysisDraftService.DraftSubmission(0,"Synthetic analysis only"),owner);
  var approval=new AnalysisDraftService.ReviewSubmission(saved.bodyDigest(),"ANALYSIS_APPROVED");
  assertEquals(DomainRuleException.ErrorCode.SELF_APPROVAL_FORBIDDEN,
   assertThrows(DomainRuleException.class,()->analysisDrafts.review(project,request,1,approval,owner)).getCode());
  assertEquals(DomainRuleException.ErrorCode.STALE_REVISION,
   assertThrows(DomainRuleException.class,()->analysisDrafts.review(project,request,1,
    new AnalysisDraftService.ReviewSubmission("b".repeat(64),"ANALYSIS_APPROVED"),reviewer)).getCode());
  var changes=analysisDrafts.review(project,request,1,
    new AnalysisDraftService.ReviewSubmission(saved.bodyDigest(),"CHANGES_REQUESTED"),reviewer);
  assertEquals("CHANGES_REQUESTED",changes.status());assertTrue(changes.humanReviewed());assertFalse(changes.publicationAuthorized());
  assertEquals(DomainRuleException.ErrorCode.CONFLICTING_REPLAY,
    assertThrows(DomainRuleException.class,()->analysisDrafts.review(project,request,1,approval,reviewer)).getCode());
 }
 @Test void changesToProjectSourceBlockReadingWritingAndReviewingTheOldDraft() {
  Jwt owner=draftToken("synthetic-author",INSTITUTION,"nextdeveloper.create");
  Jwt reviewer=draftToken("synthetic-reviewer",INSTITUTION,"nextdeveloper.review");
  String request=requestForDraft(owner);
  var saved=analysisDrafts.save(project,request,new AnalysisDraftService.DraftSubmission(0,"Synthetic analysis only"),owner);
  when(projects.exportProject("Bearer fixture",project)).thenReturn(exportWithDevelopment("b".repeat(64),
   Map.of("path","NEXTDEVELOPER","moduleName","NextCode")));
  assertEquals(DomainRuleException.ErrorCode.STALE_REVISION,
   assertThrows(DomainRuleException.class,()->analysisDrafts.read(project,request,1,owner)).getCode());
  assertEquals(DomainRuleException.ErrorCode.STALE_REVISION,
   assertThrows(DomainRuleException.class,()->analysisDrafts.save(project,request,new AnalysisDraftService.DraftSubmission(1,"Synthetic update"),owner)).getCode());
  assertEquals(DomainRuleException.ErrorCode.STALE_REVISION,
   assertThrows(DomainRuleException.class,()->analysisDrafts.review(project,request,1,
    new AnalysisDraftService.ReviewSubmission(saved.bodyDigest(),"ANALYSIS_APPROVED"),reviewer)).getCode());
 }
 @Test void stalePriorRevisionDoesNotOverwritePrivateAnalysis() {
  Jwt owner=draftToken("synthetic-author",INSTITUTION,"nextdeveloper.create");
  String request=requestForDraft(owner);
  var saved=analysisDrafts.save(project,request,new AnalysisDraftService.DraftSubmission(0,"Synthetic saved body"),owner);
  assertEquals(DomainRuleException.ErrorCode.STALE_REVISION,
   assertThrows(DomainRuleException.class,()->analysisDrafts.save(project,request,new AnalysisDraftService.DraftSubmission(0,"Synthetic stale draft"),owner)).getCode());
  assertEquals(saved,analysisDrafts.read(project,request,1,owner));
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
