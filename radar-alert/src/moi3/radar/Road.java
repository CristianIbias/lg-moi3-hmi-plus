package moi3.radar;

import com.lge.mib3oi.dsi.base.ServiceManager;
import de.vw.mib.rsi.RsiSubscription;
import de.vw.mib.rsi.framework.lowlevel.RsiAccess;
import de.vw.mib.rsi.framework.lowlevel.RsiParams;
import de.vw.mib.rsi.framework.lowlevel.RsiParamsCreator;
import de.vw.mib.rsi.framework.lowlevel.RsiResource;
import java.lang.reflect.Method;
import java.util.Map;
import java.util.regex.Pattern;
import org.osgi.framework.ServiceReference;

/**
 * Velocidad del cuadro y limite de la via, solo para la pagina Radares. No interviene en los avisos.
 * La velocidad sale de Data monitor de HMI+; el limite, de las senales que reconocen las ayudas a la conduccion del coche.
 * Solo se lee: no se cambia nada del coche.
 */
final class Road {
    private static final String SPEED = "dsi.clusterSpeed", SERVICE = "driverassistance", RESOURCE = "trafficSigns";
    private static final long RETRY = 20000;
    private static final Pattern END = Pattern.compile("(?i)^end|[_ -]end|End|cancel");   // fin de limite

    static volatile int limit;                   // 0 = no se sabe
    static volatile String state = "sin conectar";
    static int speed = -1;                       // -1 = no se sabe
    static String unit = "km/h";

    private static Method request, snapshot;
    private static volatile Link link;
    private static final java.util.concurrent.atomic.AtomicInteger CALLS = new java.util.concurrent.atomic.AtomicInteger(910000000);
    private static long triedAt = Long.MIN_VALUE;

    /** Una vez por segundo. Nunca lanza: si algo falta, simplemente no se muestra. */
    static void tick(long now, double gps, boolean stopped, boolean woke, boolean visible) {
        try {
            if (snapshot == null) bind();
            request.invoke(null, "radar", new String[]{SPEED});       // caduca a los 3 segundos si no se renueva
            if (!read()) fallback(gps, stopped);
        } catch (Exception | LinkageError absent) { fallback(gps, stopped); }
        if (woke) { close(); triedAt = Long.MIN_VALUE; }
        if (link == null && (triedAt == Long.MIN_VALUE || now - triedAt >= RETRY)) {
            triedAt = now;
            try { open(); }
            catch (Exception | LinkageError failure) { close(); state = "error " + failure; }
        }
        Link current = link;
        if (current != null) current.refresh(now, visible ? 2000 : 10000);
    }
    /** Entre dos ticks: vuelve a mirar la velocidad. Cierto si ha cambiado. */
    static boolean refresh() {
        int before = speed;
        try { return snapshot != null && read() && speed != before; }
        catch (Exception | LinkageError absent) { return false; }
    }

    private static void bind() throws ReflectiveOperationException {
        Class<?> feed = Class.forName("moi3.datamonitor.TileFeed");
        request = feed.getMethod("request", String.class, String[].class);
        snapshot = feed.getMethod("observedSnapshot");
    }
    private static boolean read() throws ReflectiveOperationException {
        Map<?, ?> values = (Map<?, ?>)snapshot.invoke(null);
        Object raw = values.get(SPEED + ".raw");
        if (!"VALID".equals(values.get(SPEED + ".state")) || raw == null) return false;
        float value = Float.parseFloat(raw.toString());
        if (!(value >= 0 && value < 400)) return false;
        speed = Math.round(value);
        unit = "mph".equals(values.get(SPEED + ".unit")) ? "mph" : "km/h";
        return true;
    }
    /** Sin dato del cuadro, la velocidad calculada con el GPS. */
    private static void fallback(double gps, boolean stopped) {
        speed = stopped ? 0 : (int)Math.round("mph".equals(unit) ? gps / 1.609344 : gps);
    }

    static <T> T service(Class<T> type) {
        if (ServiceManager.bundleContext == null) return null;
        ServiceReference reference = ServiceManager.bundleContext.getServiceReference(type.getName());
        return reference == null ? null : type.cast(ServiceManager.bundleContext.getService(reference));
    }

    private static void open() {
        RsiAccess access = service(RsiAccess.class);
        if (access == null) { state = "servicio no disponible"; return; }
        Link next = new Link(access);
        link = next; state = "esperando";
        next.subscription = access.subscribeToResource(SERVICE, RESOURCE, params());
        next.subscription.thenAccept(rows -> next.changed());
        next.subscription.onError(error -> { });      // sin avisos, queda la lectura periodica
    }
    /** Cada peticion con su numero: el coche descarta las que coinciden a la vez con el mismo. Igual que ScreenSignals de HMI+. */
    private static RsiParams params() { return new RsiParamsCreator().setLimit(16).setCallId(CALLS.incrementAndGet()).create(); }
    private static void close() {
        Link old = link;
        link = null; limit = 0;
        if (old != null && old.subscription != null) try { old.subscription.unsubscribe(); } catch (RuntimeException | LinkageError ignored) { }
    }

    /** Los datos llegan en un hilo del coche: solo se guarda el numero. */
    private static final class Link {
        private final RsiAccess access;
        RsiSubscription<RsiResource> subscription;
        private int asked, answered, failures;
        private long readAt = Long.MIN_VALUE;

        Link(RsiAccess access) { this.access = access; }

        /** La suscripcion puede callarse: se vuelve a leer cada poco. */
        void refresh(long now, long period) {
            int number;
            synchronized (this) {
                if (readAt != Long.MIN_VALUE && now - readAt < period) return;
                readAt = now; number = ++asked;
            }
            try { access.readResource(SERVICE, RESOURCE, params()).thenAccept(rows -> accept(rows, number)).onError(this::failed); }
            catch (RuntimeException | LinkageError failure) { failed(failure); }
        }
        /** El aviso puede traer solo la senal que cambia: se leen todas en el siguiente tick. */
        synchronized void changed() { readAt = Long.MIN_VALUE; }
        /** Una respuesta atrasada no pisa otra mas nueva. */
        synchronized void accept(RsiResource rows, int read) {
            if (link != this || rows == null || read <= answered) return;
            answered = read; failures = 0;
            try {
                // Llegan desordenadas: sign1, sign2... La primera es la principal.
                java.util.TreeMap<String, Map<String, Object>> signs = new java.util.TreeMap<>();
                for (Map<String, Object> row : rows) signs.put(row.get("name") + " " + signs.size(), row);
                // En el coche probado, el cuadro ensena senales que aqui llegan como caducadas: valen si no hay otra.
                int found = 0, old = 0;
                for (Map<String, Object> row : signs.values()) {
                    int value = speed(row);
                    if (!Boolean.TRUE.equals(row.get("isSignObsolete"))) { if (found == 0) found = value; }
                    else if (old == 0) old = value;
                }
                limit = found > 0 ? found : old;
                state = "limite " + (limit > 0 ? String.valueOf(limit) : "no") + ", senales " + signs.size() + ", lecturas " + answered;
            } catch (RuntimeException | LinkageError changed) { limit = 0; state = "error " + changed; }
        }
        synchronized void failed(Throwable error) {
            if (link != this || ++failures < 3) return;
            close();                              // se reintenta a los 20 segundos
            state = "error " + error;
        }
    }
    private static int speed(Map<String, Object> row) {
        Object number = row.get("signSpeedValue");
        if (!(number instanceof Number) || END.matcher(String.valueOf(row.get("signContent"))).find()) return 0;
        int n = ((Number)number).intValue();
        return n >= 5 && n <= 160 ? n : 0;
    }
    private Road() {}
}
