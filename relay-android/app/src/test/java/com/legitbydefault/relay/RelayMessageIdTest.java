package com.legitbydefault.relay;

import static org.junit.Assert.*;
import java.util.HashSet;
import java.util.Set;
import org.junit.Test;

public class RelayMessageIdTest {
    @Test public void generatesTwentyCharacterBase32Identifiers() {
        for (int i = 0; i < 100; i++)
            assertTrue(RelayMessageId.generate().matches("[A-Z2-7]{20}"));
    }

    @Test public void generatedIdentifiersAreDistinctInSample() {
        Set<String> ids = new HashSet<>();
        for (int i = 0; i < 1000; i++)
            assertTrue("Duplicate generated message ID", ids.add(RelayMessageId.generate()));
    }
}
