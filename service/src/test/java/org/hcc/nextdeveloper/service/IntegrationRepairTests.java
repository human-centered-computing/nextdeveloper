package org.hcc.nextdeveloper.service;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.time.*;
import java.util.*;
import java.util.concurrent.atomic.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.hcc.nextdeveloper.service.contracts.*;
import org.hcc.nextdeveloper.core.model.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class IntegrationRepairTests {
 @Test void auditUsesRealNextLogContract()throws Exception{
  var received=new AtomicReference<com.fasterxml.jackson.databind.JsonNode>();var json=new ObjectMapper();
  var server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
  server.createContext("/api/audit-events",exchange->{
   assertEquals("fixture-key",exchange.getRequestHeaders().getFirst("X-NextLog-Api-Key"));
   received.set(json.readTree(exchange.getRequestBody()));exchange.sendResponseHeaders(201,-1);exchange.close();});server.start();
  try{var forward=new NextLogAuditForwarder("http://127.0.0.1:"+server.getAddress().getPort()+"/api/audit-events","fixture-key",json);
   forward.forwardQuietly(new AuditEvent("event","task","project","TASK_PROPOSED","actor",ActorType.HUMAN,null,WorkflowState.PROPOSED,null,"Private input must not be forwarded","digest",Instant.now()));
   assertEquals("DELIVERED",forward.deliveryStatus());assertEquals("TASK_PROPOSED",received.get().path("eventType").asText());
   assertEquals("actor",received.get().path("actorUserId").asText());assertFalse(received.get().toString().contains("Private input"));
  }finally{server.stop(0);}
 }
 @Test void serviceStatusReadsDoNotInvokeModelAssessmentAndCacheHealth()throws Exception{
  var count=new AtomicInteger();var evaluations=new AtomicInteger();var server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
  server.createContext("/api/v1/status",exchange->{count.incrementAndGet();byte[] out="{\"policyVersion\":\"test\"}".getBytes();exchange.sendResponseHeaders(200,out.length);exchange.getResponseBody().write(out);exchange.close();});
  server.createContext("/api/v1/oversight/evaluate",exchange->{evaluations.incrementAndGet();exchange.sendResponseHeaders(500,-1);exchange.close();});server.start();
  try{var adapter=new DeferredNextHumanOversightAdapter(Clock.systemUTC(),"http://127.0.0.1:"+server.getAddress().getPort(),new ObjectMapper());
   for(int i=0;i<5;i++)assertFalse(adapter.probeServiceStatus().humanCenterednessVerified());
   assertEquals(1,count.get());assertEquals(0,evaluations.get());
  }finally{server.stop(0);}
 }
}
