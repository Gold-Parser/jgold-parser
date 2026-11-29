package com.goldparser.testing;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * The project's dependency-free test harness (no JUnit): one instance per test file, with a name per test and
 * a pass/fail summary. Every feature test class exposes {@code static int run()} returning its failure count.
 */
public final class MiniTest {
    /** One test body; any exception or {@link AssertionError} fails the test. */
    public interface Body {
        void run() throws Exception;
    }

    private final List<String> failures = new ArrayList<>();
    private int passed;

    /** @param suite the name printed above the tests of this file */
    public MiniTest(String suite) {
        System.out.println(suite);
    }

    /**
     * @param name what the test proves, as a sentence
     * @param body the test
     */
    public void test(String name, Body body) {
        try {
            body.run();
            passed++;
            System.out.println("  PASS " + name);
        } catch (Throwable t) {
            failures.add(name + ": " + t);
            System.out.println("  FAIL " + name + " -> " + t);
        }
    }

    /** @return the number of failed tests, after printing the failures */
    public int finish() {
        failures.forEach(f -> System.out.println("  FAILED: " + f));
        return failures.size();
    }

    /** @return the number of passed tests so far */
    public int passed() {
        return passed;
    }

    /** Fails with {@code message} unless {@code condition} holds. */
    public static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    /** Fails unless {@code expected} equals {@code actual}. */
    public static void eq(Object expected, Object actual) {
        if (!Objects.equals(expected, actual)) {
            throw new AssertionError("expected <" + expected + "> but was <" + actual + ">");
        }
    }

    /** Runs a test file's {@code run()} as a program: exit code 1 if any test failed. */
    public static void exit(int failures) {
        System.exit(failures == 0 ? 0 : 1);
    }
}
