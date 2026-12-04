package org.hcc.nextdeveloper.service.application;

/** Per-worker security checkpoint. Never installs an identity or grants authority. */
final class JobExecutionGuard {
    private static final ThreadLocal<Runnable> CHECK = new ThreadLocal<>();
    private JobExecutionGuard() {}
    static void install(Runnable check) { CHECK.set(check); }
    static void check() { var check=CHECK.get(); if(check!=null)check.run(); }
    static void clear() { CHECK.remove(); }
}
