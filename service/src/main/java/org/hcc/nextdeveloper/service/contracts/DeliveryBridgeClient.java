package org.hcc.nextdeveloper.service.contracts;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.core.type.TypeReference;
import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.hcc.nextdeveloper.core.exception.DomainRuleException;
import org.hcc.nextdeveloper.core.exception.DomainRuleException.ErrorCode;

@Component
public class DeliveryBridgeClient {
    private final String url;
    private final String token;
    private final ObjectMapper mapper;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5))
        .followRedirects(HttpClient.Redirect.NEVER).build();
    public DeliveryBridgeClient(@Value("${nextdeveloper.providers.cli-bridge.url:}") String url,
            @Value("${nextdeveloper.providers.cli-bridge.token:}") String token, ObjectMapper mapper) {
        this.url=url.replaceAll("/+$", ""); this.token=token; this.mapper=mapper;
    }
    public Map<String,Object> call(String action, Map<String,Object> body) {
        if (url.isBlank() || token.isBlank()) throw new DomainRuleException(ErrorCode.CAPABILITY_UNSUPPORTED,"Delivery host bridge is not configured");
        try {
            var req=HttpRequest.newBuilder(URI.create(url+"/v1/delivery/"+action))
                .timeout(Duration.ofSeconds(action.equals("release") ? 660 : 120))
                .header("Authorization","Bearer "+token).header("Content-Type","application/json")
                .POST(HttpRequest.BodyPublishers.ofString(mapper.writeValueAsString(body))).build();
            var response=http.send(req,HttpResponse.BodyHandlers.ofInputStream());
            String text;
            try (var stream=response.body()) {
                byte[] bytes=stream.readNBytes(12*1024*1024+1);
                if (bytes.length>12*1024*1024) throw new IllegalStateException("Delivery response exceeded limit");
                text=new String(bytes,java.nio.charset.StandardCharsets.UTF_8);
            }
            if(response.statusCode()!=200) throw new IllegalStateException("Delivery action rejected: HTTP "+response.statusCode());
            return mapper.readValue(text,new TypeReference<>(){});
        } catch(Exception e) {
            throw new DomainRuleException(ErrorCode.CAPABILITY_UNSUPPORTED,"Delivery failed closed: "+e.getMessage());
        }
    }
}
