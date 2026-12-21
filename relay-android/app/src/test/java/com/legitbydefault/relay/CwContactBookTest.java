package com.legitbydefault.relay;

import static org.junit.Assert.*;
import org.junit.Test;

public class CwContactBookTest {
    @Test public void retainsRecognizedHamAndGmrsCalls() {
        CwContactBook book = new CwContactBook("");
        assertTrue(book.retain("kl4rcs", 1000));
        assertTrue(book.retain("RGUE582", 2000));
        assertEquals(2, book.size());
        assertEquals("RGUE582", book.getCallsigns().get(0));
        assertEquals(1000, book.getLastHeard("KL4RCS"));
    }

    @Test public void updatesLastHeardWithoutDuplicatingContact() {
        CwContactBook book = new CwContactBook("");
        assertTrue(book.retain("K6GWE", 1000));
        assertTrue(book.retain("K6GWE", 2000));
        assertEquals(1, book.size());
        assertEquals(2000, book.getLastHeard("K6GWE"));
    }

    @Test public void ignoresOrdinaryWordsAndMalformedIdentifiers() {
        CwContactBook book = new CwContactBook("");
        assertFalse(book.retain("CQ", 1000));
        assertFalse(book.retain("TEST", 1000));
        assertFalse(book.retain("K6GWE/XYZ", 1000));
        assertEquals(0, book.size());
    }

    @Test public void persistsAndRestoresContacts() {
        CwContactBook first = new CwContactBook("");
        first.retain("KL4RCS", 123456);
        first.retain("RGUE582", 123999);
        CwContactBook restored = new CwContactBook(first.serialize());
        assertEquals(2, restored.size());
        assertEquals(123456, restored.getLastHeard("KL4RCS"));
        assertEquals(123999, restored.getLastHeard("RGUE582"));
    }

    @Test public void detectsNewTextAfterDecoderBufferTrimsOldPrefix() {
        assertEquals("K6GWE ", CwContactBook.newlyAppendedText("KL4RCS RGUE582 ", "RGUE582 K6GWE "));
    }

    @Test public void detectsOrdinaryAppendWithoutRescanning() {
        assertEquals("K6GWE ", CwContactBook.newlyAppendedText("KL4RCS ", "KL4RCS K6GWE "));
    }

    @Test public void handlesEmptyAndUnrelatedDecoderUpdates() {
        assertEquals("K6GWE ", CwContactBook.newlyAppendedText("", "K6GWE "));
        assertEquals("", CwContactBook.newlyAppendedText("K6GWE ", "K6GWE "));
        assertEquals("W1ABC ", CwContactBook.newlyAppendedText("K6GWE ", "W1ABC "));
    }

    @Test public void discardsMalformedStoredRows() {
        CwContactBook book = new CwContactBook("K6GWE|1000\nBAD|oops\n|2000\nRGUE582|3000");
        assertEquals(2, book.size());
        assertEquals(3000, book.getLastHeard("RGUE582"));
    }
}
