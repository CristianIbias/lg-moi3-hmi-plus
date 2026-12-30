package moi3.radar;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;

/** Anade una fila "Radar" a Data monitor. Si HMI+ cambia por dentro, simplemente no aparece. */
final class Monitor {
    private static final String ID = "HMI+|moi3.radar|estado";
    private static Object book;
    private static Method observe;
    private static boolean unavailable;

    static void show(String text) {
        if (unavailable) return;
        try {
            if (book == null && !attach()) return;
            observe.invoke(book, ID, text, "", true, true, "Modulo de radares " + RadarModule.VERSION, System.nanoTime() / 1000000);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError changed) {
            unavailable = true; System.err.println("[RADAR] Data monitor no disponible: " + changed);
        }
    }

    /** Resultado de la prueba de voz, en filas "Radar voz", por si no se puede escribir en el USB. */
    @SuppressWarnings("unchecked")
    static void rows(List<String> lines) {
        if (book == null) return;
        try {
            Object catalog = field(Class.forName("moi3.datamonitor.DataMonitor"), "catalog", null);
            Constructor<?> entry = Class.forName("moi3.datamonitor.Catalog$Entry").getDeclaredConstructor(String[].class);
            entry.setAccessible(true);
            List<Object> all = (List<Object>)field(catalog.getClass(), "entries", catalog);
            Method define = book.getClass().getMethod("define", String.class, String.class, String.class);
            for (int i = 0; i < lines.size(); i++) {
                String number = String.format("%03d", i + 1), id = "HMI+|moi3.radar|voz" + number;
                if (rows < i + 1) {
                    define.invoke(book, id, "Radar voz " + number, "HMI+.radar.voz");
                    all.add(i + 1, entry.newInstance((Object)new String[]{id, "HMI+", "radar", "moi3.radar", "voz", "Radar voz " + number, "String", "radar-alert", "0", "0"}));
                    rows = i + 1;
                }
                observe.invoke(book, id, lines.get(i), "", true, true, "Prueba de voz", System.nanoTime() / 1000000);
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError changed) { System.err.println("[RADAR] Sin filas de voz: " + changed); }
    }
    private static int rows;

    @SuppressWarnings("unchecked")
    private static boolean attach() throws ReflectiveOperationException {
        Class<?> monitor = Class.forName("moi3.datamonitor.DataMonitor");
        Object catalog = field(monitor, "catalog", null);
        if (catalog == null || field(monitor, "browser", null) == null) return false;   // aun cargando
        Object target = field(monitor, "live", null);
        Constructor<?> entry = Class.forName("moi3.datamonitor.Catalog$Entry").getDeclaredConstructor(String[].class);
        entry.setAccessible(true);
        Object row = entry.newInstance((Object)new String[]{ID, "HMI+", "radar", "moi3.radar", "estado", "Radar", "String", "radar-alert", "0", "0"});
        observe = target.getClass().getMethod("observe", String.class, Object.class, String.class, boolean.class, boolean.class, String.class, long.class);
        target.getClass().getMethod("define", String.class, String.class, String.class).invoke(target, ID, "Radar", "HMI+.radar");
        ((List<Object>)field(catalog.getClass(), "entries", catalog)).add(0, row);
        book = target;
        return true;
    }
    private static Object field(Class<?> type, String name, Object owner) throws ReflectiveOperationException {
        Field f = type.getDeclaredField(name); f.setAccessible(true); return f.get(owner);
    }
    private Monitor() {}
}
