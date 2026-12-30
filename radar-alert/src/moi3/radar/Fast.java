package moi3.radar;

import de.vw.mib.event.dispatcher.FrameworkEventDispatcher;
import java.util.Timer;
import java.util.TimerTask;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Refresco rapido del numero de velocidad mientras la pagina Radares esta a la vista. Mismo metodo que FastRefresh de HMI+
 * (Copyright (c) 2026 jilleb, https://github.com/jilleb/lg-moi3-hmi-plus). Los avisos no pasan por aqui.
 * Si falla una vez, se apaga y todo sigue al ritmo normal de un segundo.
 */
final class Fast {
    private static final long PERIOD = 200;
    private static final AtomicBoolean queued = new AtomicBoolean();
    private static Timer timer;
    private static volatile boolean disabled;

    static synchronized void want(boolean wanted, Runnable work) {
        if (wanted && !disabled) {
            if (timer != null) return;
            timer = new Timer("Radar-velocidad", true);
            timer.schedule(new TimerTask() { @Override public void run() { post(work); } }, PERIOD, PERIOD);
        } else if (timer != null) { timer.cancel(); timer = null; }
    }
    static boolean running() { return timer != null; }

    private static void post(Runnable work) {
        if (disabled || !queued.compareAndSet(false, true)) return;
        try {
            FrameworkEventDispatcher dispatcher = Road.service(FrameworkEventDispatcher.class);
            if (dispatcher == null) { queued.set(false); return; }
            dispatcher.invoke(() -> {
                try { work.run(); } catch (Exception | LinkageError failure) { fail(failure); }
                finally { queued.set(false); }
            });
        } catch (Exception | LinkageError failure) { queued.set(false); fail(failure); }
    }
    private static void fail(Throwable failure) {
        disabled = true; System.err.println("[RADAR] Refresco rapido apagado: " + failure);
        want(false, null);
    }
    private Fast() {}
}
