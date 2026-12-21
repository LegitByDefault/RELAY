package com.legitbydefault.relay;

import static org.junit.Assert.*;
import org.junit.Test;

public class CallsignRecognizerTest {
    @Test public void recognizesExampleUsAmateurCallsignAndSeparatesParts() {
        CallsignRecognizer.Result r = CallsignRecognizer.recognize("KL4RCS", CallsignRecognizer.Mode.HAM);
        assertEquals(CallsignRecognizer.Service.HAM, r.service);
        assertEquals("KL", r.prefix);
        assertEquals("4", r.callArea);
        assertEquals("RCS", r.suffix);
    }

    @Test public void recognizesCommonOneAndTwoLetterPrefixes() {
        assertEquals(CallsignRecognizer.Service.HAM,
                CallsignRecognizer.recognize("K1ABC", CallsignRecognizer.Mode.HAM).service);
        assertEquals(CallsignRecognizer.Service.HAM,
                CallsignRecognizer.recognize("W7XY", CallsignRecognizer.Mode.HAM).service);
    }

    @Test public void recognizesPortableHamSuffix() {
        CallsignRecognizer.Result r = CallsignRecognizer.recognize("K6GWE/P", CallsignRecognizer.Mode.HAM);
        assertEquals(CallsignRecognizer.Service.HAM, r.service);
        assertEquals("P", r.portableSuffix);
        assertEquals("K6GWE/P", r.normalized);
    }

    @Test public void recognizesGmrsFourLettersThreeDigits() {
        CallsignRecognizer.Result r = CallsignRecognizer.recognize("RGUE582", CallsignRecognizer.Mode.GMRS);
        assertEquals(CallsignRecognizer.Service.GMRS, r.service);
        assertEquals("RGUE", r.prefix);
        assertEquals("582", r.suffix);
        assertNull(r.callArea);
    }

    @Test public void modesFilterOtherServiceFormats() {
        assertFalse(CallsignRecognizer.recognize("RGUE582", CallsignRecognizer.Mode.HAM).isRecognized());
        assertFalse(CallsignRecognizer.recognize("KL4RCS", CallsignRecognizer.Mode.GMRS).isRecognized());
        assertEquals(CallsignRecognizer.Service.GMRS,
                CallsignRecognizer.recognize("RGUE582", CallsignRecognizer.Mode.UNKNOWN).service);
        assertEquals(CallsignRecognizer.Service.HAM,
                CallsignRecognizer.recognize("KL4RCS", CallsignRecognizer.Mode.UNKNOWN).service);
    }

    @Test public void rejectsPrefixesOutsideUsAmateurAllocations() {
        for (String value : new String[] {"ZZ1ABC", "AM1ABC", "B1ABC", "Q7XYZ"}) {
            assertFalse(value, CallsignRecognizer.recognize(value, CallsignRecognizer.Mode.UNKNOWN).isRecognized());
        }
        for (String value : new String[] {"AA1ABC", "AL7RCS", "KL4RCS", "KH6ABC", "W7XYZ"}) {
            assertTrue(value, CallsignRecognizer.recognize(value, CallsignRecognizer.Mode.HAM).isRecognized());
        }
    }

    @Test public void rejectsMalformedOrUnsupportedStrings() {
        for (String value : new String[] {"", "KLRCS", "KL44RCS", "RGUE58", "RGUE582X", "K6GWE/XYZ"}) {
            assertFalse(value, CallsignRecognizer.recognize(value, CallsignRecognizer.Mode.UNKNOWN).isRecognized());
        }
        assertFalse(CallsignRecognizer.recognize(null, CallsignRecognizer.Mode.UNKNOWN).isRecognized());
    }

    @Test public void normalizesCaseAndWhitespace() {
        CallsignRecognizer.Result r = CallsignRecognizer.recognize(" kl4rcs ", CallsignRecognizer.Mode.HAM);
        assertEquals("KL4RCS", r.normalized);
        assertEquals(CallsignRecognizer.Service.HAM, r.service);
    }
}
