package InvestTrack.utils;

import android.os.Handler;
import android.os.Looper;

import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.Consumer;

/** Serializa el trabajo de cuenta y entrega el resultado a la interfaz. */
public final class AccountWork {
    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private AccountWork() {}

    public static <T> Future<?> submit(Callable<T> action, Consumer<T> success, Runnable failure) {
        return WORKER.submit(() -> {
            try {
                T result = action.call();
                MAIN.post(() -> success.accept(result));
            } catch (Exception exception) {
                MAIN.post(failure);
            }
        });
    }
}
