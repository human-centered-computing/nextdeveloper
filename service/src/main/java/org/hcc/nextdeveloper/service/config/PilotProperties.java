package org.hcc.nextdeveloper.service.config;

import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "nextdeveloper.pilot")
public class PilotProperties {

    private boolean seedSyntheticActors = true;
    private String policyRevision = "policy-rev-2026-12-01";
    private Map<String, String> tokens = new LinkedHashMap<>();

    public boolean isSeedSyntheticActors() {
        return seedSyntheticActors;
    }

    public void setSeedSyntheticActors(boolean seedSyntheticActors) {
        this.seedSyntheticActors = seedSyntheticActors;
    }

    public String getPolicyRevision() {
        return policyRevision;
    }

    public void setPolicyRevision(String policyRevision) {
        this.policyRevision = policyRevision;
    }

    public Map<String, String> getTokens() {
        return tokens;
    }

    public void setTokens(Map<String, String> tokens) {
        this.tokens = tokens;
    }
}
