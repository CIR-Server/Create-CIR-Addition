import com.cirserver.createciraddition.auth.SessionVerification;
import com.cirserver.createciraddition.auth.SessionVerification.Policy;
import com.cirserver.createciraddition.auth.SessionVerification.Request;
import com.mojang.authlib.GameProfile;
import com.mojang.authlib.exceptions.AuthenticationUnavailableException;
import com.mojang.authlib.exceptions.MinecraftClientHttpException;
import com.mojang.authlib.yggdrasil.ProfileResult;
import java.util.UUID;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import java.util.function.BooleanSupplier;

/** Offline fault injection. No account, network, game or credentials needed. */
public final class SessionRegression {
    private static final ProfileResult MATCH = new ProfileResult(new GameProfile(UUID.randomUUID(), "CIRTest"));
    private static final Policy NORMAL = new Policy(15000, 1, 500);
    private static final Policy QUICK = new Policy(2000, 2, 15);
    private static final BooleanSupplier OPEN = () -> true;
    private static int checks;

    static void check(boolean b, String name) {
        checks++;
        if (!b) throw new AssertionError(name);
    }

    static AuthenticationUnavailableException reject(Policy p, BooleanSupplier open, Request call) {
        try {
            SessionVerification.verify(p, open, call);
            throw new AssertionError("Verification should fail");
        } catch (AuthenticationUnavailableException e) {
            checks++;
            return e;
        }
    }

    static void waitOn(CountDownLatch latch) {
        try { latch.await(5, TimeUnit.SECONDS); }
        catch (InterruptedException e) { Thread.currentThread().interrupt(); }
    }

    public static void main(String[] args) throws Exception {
        AtomicInteger n = new AtomicInteger();
        check(SessionVerification.verify(NORMAL, OPEN, () -> MATCH) == MATCH, "original profile object");
        check(SessionVerification.verify(NORMAL, OPEN, () -> { n.incrementAndGet(); return null; }) == null,
                "no matching session");
        check(n.getAndSet(0) == 1, "no retry on invalid session");
        long start = System.nanoTime();
        check(SessionVerification.verify(NORMAL, OPEN, () -> {
            if (n.incrementAndGet() == 1) throw new AuthenticationUnavailableException();
            return MATCH;
        }) == MATCH, "second attempt returns verified profile");
        check(n.getAndSet(0) == 2 && System.nanoTime() - start >= 490000000L, "default delay and attempts");
        check(SessionVerification.verify(QUICK, OPEN, () -> {
            if (n.incrementAndGet() == 1) throw new AuthenticationUnavailableException();
            return null;
        }) == null && n.getAndSet(0) == 2, "invalid session after outage stops retries");

        for (int code : new int[]{400, 401, 403, 404, 429, 500, 501, 502, 503, 504, 505}) {
            var error = new AuthenticationUnavailableException(new MinecraftClientHttpException(code));
            check(reject(QUICK, OPEN, () -> { n.incrementAndGet(); throw error; }) == error, "preserve failure");
            int expected = switch (code) { case 500,502,503,504 -> 3; default -> 1; };
            check(n.getAndSet(0) == expected, "HTTP "+code);
        }
        Request failure = () -> { n.incrementAndGet(); throw new AuthenticationUnavailableException(); };
        reject(new Policy(15000, 0, 500), OPEN, failure);
        check(n.getAndSet(0) == 1, "zero retries");
        reject(new Policy(200, 2, 500), OPEN, failure);
        check(n.getAndSet(0) == 1, "do not sleep beyond deadline");
        reject(NORMAL, () -> false, failure);
        check(n.get() == 0, "disconnected before check");
        AtomicBoolean connected = new AtomicBoolean(true);
        reject(QUICK, connected::get, () -> { connected.set(false); return failure.call(); });
        check(n.getAndSet(0) == 1, "no retry on disconnect");
        connected.set(true);
        reject(QUICK, connected::get, () -> { connected.set(false); return MATCH; });
        try {
            SessionVerification.verify(QUICK, OPEN, () -> { n.incrementAndGet(); throw new IllegalStateException(); });
            throw new AssertionError("unexpected runtime error swallowed");
        } catch (IllegalStateException expected) {
            check(n.getAndSet(0) == 1, "other failures are not retried");
        }
        AtomicBoolean cancelled = new AtomicBoolean();
        CountDownLatch started = new CountDownLatch(1);
        Thread caller = Thread.ofPlatform().start(() -> {
            reject(NORMAL, OPEN, () -> { started.countDown(); waitOn(new CountDownLatch(1)); return MATCH; });
            cancelled.set(Thread.currentThread().isInterrupted());
        });
        check(started.await(2,TimeUnit.SECONDS),"worker started");
        caller.interrupt();
        caller.join(2000);
        check(cancelled.get() && !caller.isAlive(), "caller interrupt preserved");

        CountDownLatch late = new CountDownLatch(1);
        start = System.nanoTime();
        reject(new Policy(100, 1, 10), OPEN, () -> {
            n.incrementAndGet();
            try { Thread.sleep(2000); } catch (InterruptedException expected) { late.countDown(); }
            return MATCH;
        });
        check(System.nanoTime()-start < 1500000000L && late.await(1,TimeUnit.SECONDS), "hard deadline rejects late result");
        check(n.getAndSet(0) == 1, "no simultaneous retries");
        CountDownLatch all = new CountDownLatch(32), release = new CountDownLatch(1);
        try (var clients = Executors.newVirtualThreadPerTaskExecutor()) {
            var calls = new java.util.ArrayList<Future<ProfileResult>>();
            try {
                for (int i=0;i<32;i++) calls.add(clients.submit(() -> SessionVerification.verify(NORMAL,OPEN,
                        () -> { all.countDown(); waitOn(release); return MATCH; })));
                check(all.await(3,TimeUnit.SECONDS), "all worker slots occupied");
                reject(NORMAL, OPEN, failure);
                check(n.get() == 0,"overflow closed without queue or extra request");
            } finally { release.countDown(); }
            for (var call : calls) check(call.get(3,TimeUnit.SECONDS) == MATCH,"independent verification");
        }
        check(SessionVerification.verify(NORMAL, OPEN, () -> MATCH) == MATCH,"slots released");
        System.out.println("PASS: "+checks+" session verification checks");
    }
}
