package com.cirserver.createciraddition.auth;

import com.mojang.authlib.exceptions.AuthenticationUnavailableException;
import com.mojang.authlib.exceptions.MinecraftClientHttpException;
import com.mojang.authlib.yggdrasil.ProfileResult;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.BooleanSupplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** One deadline per login, including retries. Only authlib may supply a profile. */
public final class SessionVerification {
    private static final Logger LOG = LoggerFactory.getLogger("CIR/SessionVerification");
    private static final Semaphore SLOTS = new Semaphore(32);
    private static final long POLL_NS = TimeUnit.MILLISECONDS.toNanos(250);

    private SessionVerification() {}

    @FunctionalInterface
    public interface Request {
        ProfileResult call() throws AuthenticationUnavailableException;
    }

    public record Policy(int timeoutMs, int retries, int backoffMs) {
        public Policy {
            if (timeoutMs <= 0 || timeoutMs > 20000 || retries < 0 || retries > 2
                    || backoffMs < 0 || backoffMs > 2000) {
                throw new IllegalArgumentException("Invalid session verification settings");
            }
        }
    }

    // The vanilla login thread waits here. The game thread and Netty are never blocked.
    public static ProfileResult verify(Policy policy, BooleanSupplier connected, Request request)
            throws AuthenticationUnavailableException {
        if (!connected.getAsBoolean() || Thread.currentThread().isInterrupted()) {
            throw new AuthenticationUnavailableException();
        }
        long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(policy.timeoutMs());
        FutureTask<ProfileResult> task = new FutureTask<>(() -> attempts(policy, connected, request, deadline));
        if (!SLOTS.tryAcquire()) {
            LOG.warn("Verification worker limit reached");
            throw new AuthenticationUnavailableException();
        }
        try {
            Thread.ofVirtual().name("CIR session verification").start(() -> {
                try {
                    task.run();
                } finally {
                    // An interrupted socket may still be closing. Count it until it really exits.
                    SLOTS.release();
                }
            });
        } catch (RuntimeException | Error failure) {
            SLOTS.release();
            throw failure;
        }
        try {
            while (connected.getAsBoolean()) {
                long remaining = deadline - System.nanoTime();
                if (remaining <= 0) break;
                try {
                    ProfileResult result = task.get(Math.min(POLL_NS, remaining), TimeUnit.NANOSECONDS);
                    if (System.nanoTime() - deadline >= 0 || !connected.getAsBoolean()) break;
                    return result;
                } catch (TimeoutException poll) {
                    // Check whether the client has left before waiting again.
                }
            }
            if (connected.getAsBoolean()) LOG.warn("Verification deadline expired after {} ms", policy.timeoutMs());
            throw new AuthenticationUnavailableException();
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new AuthenticationUnavailableException(interrupted);
        } catch (ExecutionException failed) {
            Throwable cause = failed.getCause();
            if (cause instanceof AuthenticationUnavailableException unavailable) throw unavailable;
            if (cause instanceof RuntimeException unexpected) throw unexpected;
            if (cause instanceof Error fatal) throw fatal;
            throw new AuthenticationUnavailableException(cause);
        } finally {
            task.cancel(true);
        }
    }

    private static ProfileResult attempts(Policy policy, BooleanSupplier connected, Request request, long deadline)
            throws AuthenticationUnavailableException, InterruptedException {
        for (int i = 0; ; i++) {
            long start = System.nanoTime();
            if (start - deadline >= 0 || Thread.currentThread().isInterrupted() || !connected.getAsBoolean()) {
                throw new AuthenticationUnavailableException();
            }
            try {
                // A null result means no matching session. Do not retry or synthesize a player.
                ProfileResult result = request.call();
                if (i > 0 && result != null && System.nanoTime() - deadline < 0 && connected.getAsBoolean()) {
                    LOG.info("Session verified on attempt {}", i + 1);
                }
                return result;
            } catch (AuthenticationUnavailableException failure) {
                long delayMs = (long) policy.backoffMs() << i;
                int http = failure.getCause() instanceof MinecraftClientHttpException error ? error.getStatus() : 0;
                boolean retry = (http == 0 || http == 500 || http == 502 || http == 503 || http == 504)
                        && i < policy.retries() && !Thread.currentThread().isInterrupted()
                        && deadline - System.nanoTime() > TimeUnit.MILLISECONDS.toNanos(delayMs)
                        && connected.getAsBoolean();
                // Messages and exception chains can contain the URL, username, digest or IP.
                LOG.warn("Verification attempt {} unavailable after {} ms (HTTP {}, retry={})",
                        i + 1, TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start),
                        http == 0 ? "unknown" : Integer.toString(http), retry);
                if (!retry) throw failure;
                Thread.sleep(delayMs);
            }
        }
    }
}
