package org.hcc.nextdeveloper.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.file.*;
import java.time.Clock;
import java.math.BigDecimal;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import org.hcc.nextdeveloper.service.provider.NextAiGatewayProviderAdapter;
import org.hcc.nextdeveloper.core.contracts.AiExecutionRequest;
import org.hcc.nextdeveloper.core.model.*;
import org.hcc.nextdeveloper.core.exception.DomainRuleException;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class NextAiGatewayTests {
 @TempDir Path directory;
 HttpServer server;String base;Path token;final AtomicReference<String> auth=new AtomicReference<>();final AtomicReference<String> body=new AtomicReference<>();final AtomicReference<String> output=new AtomicReference<>("{\"text\":\"Synthetic draft\",\"modelId\":\"actual-model\",\"requiresHumanReview\":true,\"verified\":false,\"executedActions\":[]}");
 @BeforeEach void start()throws Exception{token=directory.resolve("jwt");Files.writeString(token,"synthetic-token-one");server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);server.createContext("/api/nextai/gateway/v1/generate",e->{auth.set(e.getRequestHeaders().getFirst("Authorization"));body.set(new String(e.getRequestBody().readAllBytes()));byte[] bytes=output.get().getBytes();e.sendResponseHeaders(200,bytes.length);e.getResponseBody().write(bytes);e.close();});server.start();base="http://127.0.0.1:"+server.getAddress().getPort();}
 @AfterEach void stop(){server.stop(0);}
 NextAiGatewayProviderAdapter adapter(){return new NextAiGatewayProviderAdapter(base,"logical-model","primary",token.toString(),new ObjectMapper(),Clock.systemUTC());}
 AiExecutionRequest request(DataClassification classification){return new AiExecutionRequest("r","t","p","revision",Role.ANALYST,"Synthetic input",Set.of(),classification,BigDecimal.ONE,1);}
 @Test void authenticatesUsesNeutralContractAndReadsRotatedToken()throws Exception{var adapter=adapter();var result=adapter.execute(request(DataClassification.INTERNAL));assertEquals("actual-model",result.modelVersion());assertEquals("Bearer synthetic-token-one",auth.get());assertTrue(body.get().contains("\"module\":\"NextDeveloper\""));assertTrue(body.get().contains("\"connectionId\":\"primary\""));Files.writeString(token,"synthetic-token-two");adapter.execute(request(DataClassification.PUBLIC));assertEquals("Bearer synthetic-token-two",auth.get());}
 @Test void missingTokenAndDisallowedClassNeverSendData()throws Exception{Files.delete(token);assertThrows(DomainRuleException.class,()->adapter().execute(request(DataClassification.INTERNAL)));assertNull(body.get());assertThrows(DomainRuleException.class,()->adapter().execute(request(DataClassification.CONFIDENTIAL)));assertNull(body.get());}
 @Test void rejectsResponseWithoutHumanReview(){output.set("{\"text\":\"Unsafe\",\"modelId\":\"m\",\"requiresHumanReview\":false,\"verified\":true,\"executedActions\":[]}");assertThrows(DomainRuleException.class,()->adapter().execute(request(DataClassification.PUBLIC)));}
 @Test void centralRouterNeverInvokesDirectAdaptersEvenWhenGatewayFails()throws Exception{
  var calls=new java.util.concurrent.atomic.AtomicInteger();
  server.createContext("/api/nextai/gateway/v1/providers",e->{String value=e.getRequestURI().getPath().endsWith("/generate")?output.get():"[{\"id\":\"codex-cli\",\"name\":\"Codex\",\"modelId\":\"central-model\",\"connectionId\":\"codex-cli\",\"enabled\":true,\"local\":false}]";body.set(new String(e.getRequestBody().readAllBytes()));byte[] bytes=value.getBytes();e.sendResponseHeaders(200,bytes.length);e.getResponseBody().write(bytes);e.close();});
  org.hcc.nextdeveloper.core.contracts.AiProviderAdapter direct=new org.hcc.nextdeveloper.core.contracts.AiProviderAdapter(){public org.hcc.nextdeveloper.core.contracts.AiProviderDescriptor descriptor(){return new org.hcc.nextdeveloper.core.contracts.AiProviderDescriptor("codex-cli","Direct","direct",false,Set.of(),Set.of(DataClassification.PUBLIC),BigDecimal.ZERO,1,"unused");}public org.hcc.nextdeveloper.core.contracts.AiExecutionResult execute(AiExecutionRequest r){calls.incrementAndGet();throw new AssertionError("Direct provider used");}};
  var router=new org.hcc.nextdeveloper.service.provider.AiProviderRouter(java.util.List.of(direct),adapter(),true);
  assertTrue(router.listProviders().iterator().next().displayName().startsWith("NextAI"));
  assertEquals("actual-model",router.executeWithProvider("codex-cli",request(DataClassification.PUBLIC)).modelVersion());assertTrue(body.get().contains("technical")||body.get().contains("analyst_assist"));assertEquals(0,calls.get());
  assertThrows(DomainRuleException.class,()->router.executeWithProvider("mock-codex",request(DataClassification.PUBLIC)));
  output.set("{}");assertThrows(DomainRuleException.class,()->router.executeWithProvider("codex-cli",request(DataClassification.PUBLIC)));assertEquals(0,calls.get());
 }
 @Test void workloadTokensAreCachedAndNeverUseEndUserCredentials()throws Exception{
  var calls=new java.util.concurrent.atomic.AtomicInteger();server.createContext("/token",e->{calls.incrementAndGet();String payload=new String(e.getRequestBody().readAllBytes());assertTrue(payload.contains("grant_type=client_credentials"));byte[] bytes="{\"access_token\":\"synthetic-workload-token\",\"expires_in\":300}".getBytes();e.sendResponseHeaders(200,bytes.length);e.getResponseBody().write(bytes);e.close();});
  var credentials=new org.hcc.nextdeveloper.service.provider.NextAiAccessToken(new ObjectMapper(),base+"/token","synthetic-client","synthetic-secret");assertEquals("synthetic-workload-token",credentials.value());assertEquals("synthetic-workload-token",credentials.value());assertEquals(1,calls.get());
 }

}
