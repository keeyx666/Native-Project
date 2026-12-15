package com.keey.x;

import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class CrashLogTest {
    @Test public void reportContainsThreadAndCause() {
        String s = CrashLog.format("main", new RuntimeException("luar", new IllegalStateException("dalam")));
        assertTrue(s.startsWith("Thread: main\n"));
        assertTrue(s.contains("RuntimeException: luar"));
        assertTrue(s.contains("IllegalStateException: dalam"));
    }

    @Test public void reportIsCapped() {
        String s = CrashLog.format("main", new RuntimeException(new String(new char[50000])));
        assertTrue(s.length() == 20000);
    }
}
