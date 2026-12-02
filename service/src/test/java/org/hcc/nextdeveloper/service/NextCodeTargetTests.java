package org.hcc.nextdeveloper.service;

import org.hcc.nextdeveloper.service.application.NextCodeTarget;
import org.hcc.nextdeveloper.core.exception.DomainRuleException;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class NextCodeTargetTests {
    @Test void preservesCanonicalApplicationFolders() {
        assertEquals("NextDeveloper", NextCodeTarget.validate("nextdeveloper"));
        assertEquals("NextAI", NextCodeTarget.validate("nextai"));
        assertEquals("MyApplication", NextCodeTarget.validate("MyApplication"));
    }
    @Test void rejectsRootMetadataAndTraversalTargets() {
        for (String value : new String[]{"../Other", "NextApp/src", "docs", "tools", ".git", "", "Application Title"}) {
            assertThrows(DomainRuleException.class, () -> NextCodeTarget.validate(value));
        }
    }
}
