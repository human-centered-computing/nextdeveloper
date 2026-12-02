package org.hcc.nextdeveloper.service;
import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;
import org.hcc.nextdeveloper.service.contracts.MockNextContributionAdapter;
import org.hcc.nextdeveloper.core.model.*;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.jdbc.datasource.embedded.*;
import org.springframework.jdbc.core.simple.JdbcClient;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.file.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.atomic.*;
class ContributionFactoryCredentialTests {
 @Test void sendsCredentialOutsideEnvelopeAndPreservesDeduplication() throws Exception {
  var db=new EmbeddedDatabaseBuilder().setType(EmbeddedDatabaseType.H2).generateUniqueName(true).build();
  var jdbc=JdbcClient.create(db);
  jdbc.sql("CREATE TABLE contribution_receipts(receipt_id VARCHAR, evidence_id VARCHAR,event_id VARCHAR,status VARCHAR,mode_disclosure VARCHAR,recorded_at TIMESTAMP)").update();
  var server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);var calls=new AtomicInteger();var header=new AtomicReference<String>();var body=new AtomicReference<String>();
  server.createContext("/api/v1/contributions/envelopes",exchange->{calls.incrementAndGet();header.set(exchange.getRequestHeaders().getFirst("X-NCT-Factory-Token"));body.set(new String(exchange.getRequestBody().readAllBytes(),java.nio.charset.StandardCharsets.UTF_8));byte[] reply="{\"receiptId\":\"nct-synthetic\",\"status\":\"DECLARED_UNVERIFIED\"}".getBytes();exchange.getResponseHeaders().set("Content-Type","application/json");exchange.sendResponseHeaders(200,reply.length);exchange.getResponseBody().write(reply);exchange.close();});server.start();
  Path token=Files.createTempFile("nct-synthetic-credential-",".txt");String secret="synthetic-credential-for-unit-test-only-32chars";
  try {
   Files.writeString(token,secret);var adapter=new MockNextContributionAdapter(jdbc,Clock.systemUTC(),"http://127.0.0.1:"+server.getAddress().getPort(),new ObjectMapper());ReflectionTestUtils.setField(adapter,"factoryTokenFile",token.toString());
   var record=new ContributionEvidenceRecord("ev-synthetic","event-synthetic","task-synthetic","project-synthetic","artifact-synthetic","revision-synthetic","author-synthetic",ActorType.HUMAN,List.of(new ContributionSegment("author-synthetic",ActorType.HUMAN,Role.DEVELOPER,"Synthetic test",null,null,true)),false,DataClassification.INTERNAL,"synthetic",Instant.now(),"synthetic");
   assertEquals("nct-synthetic",adapter.submitEvidence(record).receiptId());assertEquals(secret,header.get());assertFalse(body.get().contains(secret));assertTrue(adapter.submitEvidence(record).duplicateSuppressed());assertEquals(1,calls.get());
  } finally{Files.deleteIfExists(token);server.stop(0);db.shutdown();}
 }
}
