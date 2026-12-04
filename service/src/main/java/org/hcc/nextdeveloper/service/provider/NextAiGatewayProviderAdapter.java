package org.hcc.nextdeveloper.service.provider;

import com.fasterxml.jackson.databind.*;
import java.math.BigDecimal;
import java.net.*;
import java.net.http.*;
import java.nio.file.*;
import java.time.*;
import java.util.*;
import org.hcc.nextdeveloper.core.contracts.*;
import org.hcc.nextdeveloper.core.engine.DigestUtils;
import org.hcc.nextdeveloper.core.exception.DomainRuleException;
import org.hcc.nextdeveloper.core.exception.DomainRuleException.ErrorCode;
import org.hcc.nextdeveloper.core.model.DataClassification;
import org.springframework.beans.factory.annotation.*;
import org.springframework.stereotype.Component;

/** Every live route is resolved and authorized by NextAI. No vendor credentials or direct fallback. */
@Component
public class NextAiGatewayProviderAdapter implements AiProviderAdapter {
 private final String base,modelId,connectionId,tokenFile;
 private final ObjectMapper json;private final Clock clock;private final NextAiAccessToken credentials;
 private final HttpClient http=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).followRedirects(HttpClient.Redirect.NEVER).build();
 public NextAiGatewayProviderAdapter(String base,String model,String connection,String file,ObjectMapper json,Clock clock){this(base,model,connection,file,json,clock,null);}
 @Autowired
 public NextAiGatewayProviderAdapter(@Value("${nextdeveloper.integrations.nextai.url:}") String base,
   @Value("${nextdeveloper.integrations.nextai.model-id:}") String model,@Value("${nextdeveloper.integrations.nextai.connection-id:}") String connection,
   @Value("${nextdeveloper.integrations.nextai.token-file:}") String file,ObjectMapper json,Clock clock,NextAiAccessToken credentials){
  this.base=base==null?"":base.strip().replaceAll("/+$","");modelId=model;connectionId=connection;tokenFile=file;this.json=json;this.clock=clock;this.credentials=credentials;
 }
 public boolean isConfigured(){return !base.isBlank()&&(!tokenFile.isBlank()||credentials!=null&&credentials.configured());}
 private String token()throws Exception{
  if(credentials!=null&&credentials.configured())return credentials.value();
  try(var input=Files.newInputStream(Path.of(tokenFile))){byte[] bytes=input.readNBytes(16385);if(bytes.length>16384)throw new IllegalStateException();String value=new String(bytes,java.nio.charset.StandardCharsets.UTF_8).strip();if(value.isBlank()||value.contains("\n")||value.contains("\r"))throw new IllegalStateException();return value;}
 }
 private JsonNode call(String path,Object body)throws Exception{
  if(!isConfigured())throw failed();
  var builder=HttpRequest.newBuilder(URI.create(base+"/api/nextai/"+path)).timeout(Duration.ofSeconds(360)).header("Authorization","Bearer "+token()).header("Content-Type","application/json");
  if(body!=null)builder.POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body)));else builder.GET();
  var response=http.send(builder.build(),HttpResponse.BodyHandlers.ofInputStream());byte[] bytes;try(var in=response.body()){bytes=in.readNBytes(262145);}if(response.statusCode()!=200)throw new DomainRuleException(ErrorCode.CAPABILITY_UNSUPPORTED,"NextAI request returned HTTP "+response.statusCode()+"; verify route availability and workload permissions");if(bytes.length>262144)throw failed();return json.readTree(bytes);
 }
 public List<AiProviderDescriptor> centralProviders(){
  try{var root=call("gateway/v1/providers",null);if(!root.isArray())throw failed();var result=new ArrayList<AiProviderDescriptor>();
   for(var route:root){boolean local=route.path("local").asBoolean();boolean enabled=route.path("enabled").asBoolean();
    result.add(new AiProviderDescriptor(route.path("id").asText(),"NextAI · "+route.path("name").asText()+(enabled?"":" · unavailable"),route.path("modelId").asText(),false,
      Set.of(AiCapability.values()),local?Set.of(DataClassification.PUBLIC,DataClassification.INTERNAL,DataClassification.CONFIDENTIAL):Set.of(DataClassification.PUBLIC,DataClassification.INTERNAL),BigDecimal.ZERO,1,"nextai://connections/"+route.path("connectionId").asText(),enabled));
   }return result;
  }catch(DomainRuleException e){throw e;}catch(InterruptedException e){Thread.currentThread().interrupt();throw failed();}catch(Exception e){throw failed();}
 }
 public Map<String,Object> centralStatus(){try{var providers=centralProviders();return Map.of("configured",true,"status","UP","mode","NEXTAI_CENTRAL_ONLY","providers",providers);}catch(RuntimeException e){return Map.of("configured",isConfigured(),"status","UNAVAILABLE","mode","NEXTAI_CENTRAL_ONLY","providers",List.of());}}
 @Override public AiProviderDescriptor descriptor(){return new AiProviderDescriptor("nextai-gateway","NextAI central gateway",modelId.isBlank()?"nextai-route":modelId,false,Set.of(AiCapability.values()),Set.of(DataClassification.PUBLIC,DataClassification.INTERNAL),BigDecimal.ZERO,1,"nextai://workload-identity");}
 @Override public AiExecutionResult execute(AiExecutionRequest request){return modelId.isBlank()||connectionId.isBlank()?executeFor("local-llm",request):generate("gateway/v1/generate",request,true,"nextai-gateway");}
 public AiExecutionResult executeFor(String provider,AiExecutionRequest request){if(!provider.matches("[a-z0-9][a-z0-9-]{0,63}"))throw failed();return generate("gateway/v1/providers/"+provider+"/generate",request,false,provider);}
 private AiExecutionResult generate(String path,AiExecutionRequest request,boolean explicit,String provider){
  if(request.dataClassification()==DataClassification.RESTRICTED)throw failed();
  if(explicit&&request.dataClassification()==DataClassification.CONFIDENTIAL)throw failed();
  try{var payload=new LinkedHashMap<String,Object>();payload.put("module","NextDeveloper");payload.put("purpose",request.role().name().toLowerCase(Locale.ROOT)+"_assist");payload.put("dataClassification",request.dataClassification().name());
   payload.put("text",ProviderOutput.instruction(request.role())+"\n"+request.promptSummary());payload.put("maxOutputTokens",request.role()==org.hcc.nextdeveloper.core.model.Role.DEVELOPER?8192:1024);
   if(explicit){payload.put("modelId",modelId);payload.put("connectionId",connectionId);}
   var root=call(path,payload);String text=root.path("text").asText();String model=root.path("modelId").asText();
   if(text.isBlank()||text.length()>48000||model.isBlank()||!root.path("requiresHumanReview").asBoolean()||!root.has("verified")||root.path("verified").asBoolean(true)||!root.path("executedActions").isArray()||!root.path("executedActions").isEmpty())throw failed();
   return new AiExecutionResult(request.requestId(),provider,model,false,1,BigDecimal.ZERO,text,"sha256:"+DigestUtils.sha256Hex("nextai-gateway",model,request.taskId(),text),"NextAI draft; connection="+root.path("connectionId").asText()+"; request="+root.path("requestId").asText()+"; requires independent verification and human review. Cost is unverified.",clock.instant());
  }catch(DomainRuleException e){throw e;}catch(InterruptedException e){Thread.currentThread().interrupt();throw failed();}catch(Exception e){throw failed();}
 }
 private static DomainRuleException failed(){return new DomainRuleException(ErrorCode.CAPABILITY_UNSUPPORTED,"NextAI central gateway unavailable or request denied; no direct-provider fallback");}
}
