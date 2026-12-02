package org.hcc.nextdeveloper.service.provider;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.*;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.time.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Institution-scoped workload credentials; never provider credentials or end-user impersonation. */
@Component
public class NextAiAccessToken {
 private final String uri,client,secret;private final ObjectMapper json;
 private String token;private Instant expires=Instant.EPOCH;
 private final HttpClient http=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).followRedirects(HttpClient.Redirect.NEVER).build();
 public NextAiAccessToken(ObjectMapper json,@Value("${nextdeveloper.integrations.nextai.token-uri:}") String uri,@Value("${nextdeveloper.integrations.nextai.client-id:}") String client,@Value("${nextdeveloper.integrations.nextai.client-secret:}") String secret){this.json=json;this.uri=uri;this.client=client;this.secret=secret;}
 public boolean configured(){return !uri.isBlank()&&!client.isBlank()&&!secret.isBlank();}
 public synchronized String value()throws Exception{
  if(!configured())throw new IllegalStateException("nextai_workload_credentials_required");
  if(token!=null&&Instant.now().isBefore(expires.minusSeconds(30)))return token;
  String body="grant_type=client_credentials&client_id="+URLEncoder.encode(client,StandardCharsets.UTF_8)+"&client_secret="+URLEncoder.encode(secret,StandardCharsets.UTF_8);
  var response=http.send(HttpRequest.newBuilder(URI.create(uri)).timeout(Duration.ofSeconds(10)).header("Content-Type","application/x-www-form-urlencoded").POST(HttpRequest.BodyPublishers.ofString(body)).build(),HttpResponse.BodyHandlers.ofInputStream());
  byte[] bytes;try(var input=response.body()){bytes=input.readNBytes(32769);}if(response.statusCode()!=200||bytes.length>32768)throw new IllegalStateException("nextai_workload_auth_failed");
  var root=json.readTree(bytes);String next=root.path("access_token").asText();int ttl=root.path("expires_in").asInt();if(next.isBlank()||ttl<1)throw new IllegalStateException("invalid_nextai_token");token=next;expires=Instant.now().plusSeconds(ttl);return token;
 }
}
