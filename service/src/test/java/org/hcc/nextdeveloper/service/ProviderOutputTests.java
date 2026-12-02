package org.hcc.nextdeveloper.service;

import org.hcc.nextdeveloper.service.provider.ProviderOutput;
import org.hcc.nextdeveloper.core.model.Role;
import org.hcc.nextdeveloper.core.exception.DomainRuleException;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ProviderOutputTests {
    @Test void preservesCompleteLargeStructuredOutput() {
        String output = "{\"files\":[{\"content\":\"" + "x".repeat(8000) + "\"}]}";
        assertEquals(output, ProviderOutput.requireComplete(output));
    }
    @Test void rejectsOversizedAndEmptyOutputInsteadOfTruncating() {
        assertThrows(DomainRuleException.class, () -> ProviderOutput.requireComplete("x".repeat(48001)));
        assertThrows(DomainRuleException.class, () -> ProviderOutput.requireComplete(""));
    }
    @Test void producerInstructionsRequestJsonInsteadOfReviewBullets() {
        assertTrue(ProviderOutput.instruction(Role.DEVELOPER).contains("complete JSON"));
        assertTrue(ProviderOutput.instruction(Role.AUDITOR).contains("review notes"));
    }
}
