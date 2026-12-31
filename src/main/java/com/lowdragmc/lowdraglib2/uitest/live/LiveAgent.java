package com.lowdragmc.lowdraglib2.uitest.live;

import java.lang.instrument.Instrumentation;

/**
 * The Java agent a live client loads into itself to be allowed to redefine classes. The JVM runs a copy of this
 * class in the system class loader, so it may use nothing but the JDK, and {@link ClassReloader} reads the field of
 * that copy.
 */
public final class LiveAgent {

    public static volatile Instrumentation instrumentation;

    private LiveAgent() {
    }

    public static void agentmain(String arguments, Instrumentation instrumentation) {
        LiveAgent.instrumentation = instrumentation;
    }
}
