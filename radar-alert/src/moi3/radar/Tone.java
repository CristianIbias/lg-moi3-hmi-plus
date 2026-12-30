package moi3.radar;

import de.vw.mib.asl.internal.sound.rsi.WaveplayerRsi;
import de.vw.mib.asl.internal.sound.rsi.resource.Connection;
import de.vw.mib.asl.internal.sound.rsi.resource.Wavefile;
import de.vw.mib.asl.internal.sound.utils.ServiceHelper;
import de.vw.mib.rsi.RsiPromise;
import de.vw.mib.rsi.RsiProxyFactory;
import de.vw.mib.rsi.access.RsiAccessor;
import de.vw.mib.rsi.access.SearchForElement;

/** Misma via que el sonido de despedida de HMI+. Nunca interrumpe otro sonido. */
public final class Tone {
    static volatile String last = "sin usar";
    private static volatile boolean busy;
    private static volatile long busyAt;
    private static volatile WaveplayerRsi wave;
    private static Connections connections;

    @RsiAccessor
    public interface Connections {
        @SearchForElement(service = "audiomanagement", resource = "connections", propertySearch = {"name=ANN_AMP_TONE_GOODBYE"})
        RsiPromise<Connection> alert();
    }

    /** Aviso general de serie: un sonido del propio coche. Si no lo tiene, suena el de despedida. */
    static final String DEFAULT = "Dynamic Function Blocking co-driver switch back";
    /** Sonidos que el coche ya tiene, por nombre. Se piden solo si hacen falta. */
    static final java.util.Map<String, Wavefile> files = new java.util.concurrent.ConcurrentSkipListMap<>();
    static volatile boolean listed;
    /** Sonido de cada aviso, en el orden de Usb.KINDS. El general vacio es el hueco de despedida; los demas, el general. */
    static final java.util.concurrent.atomic.AtomicReferenceArray<String> chosen =
        new java.util.concurrent.atomic.AtomicReferenceArray<>(new String[]{"", "", "", ""});
    private static final int MAX_FILES = 60;
    private static volatile boolean asked;

    static void play(Alert alert) {
        int kind = alert.kind == Alert.Kind.RED_LIGHT ? 3 : alert.sound == Alert.Sound.NEAR ? 2 : alert.kind == Alert.Kind.SECTION_AHEAD ? 1 : 0;
        String key = chosen.get(kind);
        play(files.containsKey(key) ? key : chosen.get(0), true);
    }
    static boolean custom() { for (int k = 0; k < chosen.length(); k++) if (!chosen.get(k).isEmpty()) return true; return false; }
    static void use(String[] keys) { for (int k = 0; k < keys.length; k++) chosen.set(k, keys[k]); }
    static String[] all() { String[] keys = new String[chosen.length()]; for (int k = 0; k < keys.length; k++) keys[k] = chosen.get(k); return keys; }

    static void catalogue() {
        if (asked) return;
        try {
            if (!connect()) return;
            asked = true;
            wave.getWavefilesByProperties(new String[0]).thenAccept(all -> {
                all.stream().forEach(f -> { String key = key(f); if (key != null && files.size() < MAX_FILES) files.put(key, f); });
                System.err.println("[RADAR] Sonidos del coche: " + files.keySet());
                listed = true;
            }).onError(e -> { System.err.println("[RADAR] Lista de sonidos no disponible: " + e); listed = true; });
        } catch (Exception | LinkageError failure) { System.err.println("[RADAR] Lista de sonidos no disponible: " + failure); listed = true; }
    }
    /** El nombre exacto del campo no esta documentado: se prueba con los habituales. */
    private static String key(Wavefile file) {
        for (String getter : new String[]{"getName", "getUri", "getId"}) {
            try {
                Object value = Wavefile.class.getMethod(getter).invoke(file);
                if (value != null && !value.toString().trim().isEmpty()) return value.toString().trim();
            } catch (ReflectiveOperationException | RuntimeException absent) { }
        }
        return null;
    }
    static boolean occupied() { return busy && System.nanoTime() - busyAt < 3000000000L; }
    private static boolean connect() {
        if (wave == null) {
            RsiProxyFactory factory = ServiceHelper.getServices().getRsiProxyFactory();
            WaveplayerRsi created = factory.createRsiAccessProxy(WaveplayerRsi.class);
            connections = factory.createRsiAccessProxy(Connections.class);
            wave = created;
        }
        return wave != null;
    }

    /** Si el sonido elegido falla y se pide respaldo, suena el de despedida: un aviso nunca se queda mudo por esto. */
    static void play(String key, boolean fallback) {
        long now = System.nanoTime();
        if (busy && now - busyAt < 3000000000L) { last = "omitido, otro en curso"; return; }
        busy = true; busyAt = now; last = "sonando";
        try {
            connect();
            Wavefile own = key.isEmpty() ? null : find(key);
            if (own == null && !key.isEmpty() && !fallback) { finish("falta el archivo de sonido"); return; }
            wave.getWaveplayerHmi().thenAccept(player -> {
                if (expired(now)) { finish("caducado"); return; }
                if (player == null || player.hasFile() && player.getFile() != null) { finish("reproductor ocupado"); return; }
                if (own != null) {
                    connections.alert().thenAccept(connection -> {
                        if (connection == null || expired(now)) { finish("sin conexion de audio"); return; }
                        wave.playToneSingle(player.getId(), own, connection).thenAccept(done -> finish("OK"))
                            .onError(e -> { finish("no se puede reproducir: " + e); if (fallback) play("", false); });
                    }).onError(e -> finish("sin conexion de audio: " + e));
                    return;
                }
                wave.getWavefilesByProperties(new String[]{"type=goodbye"}).thenAccept(files -> {
                    if (expired(now)) { finish("caducado"); return; }
                    Wavefile tone = files.stream().filter(f -> f.getIsDefault()).findFirst().orElse(null);
                    if (tone == null) { finish("falta el archivo de sonido"); return; }
                    connections.alert().thenAccept(connection -> {
                        if (connection == null || expired(now)) { finish("sin conexion de audio"); return; }
                        wave.playToneSingle(player.getId(), tone, connection).thenAccept(done -> finish("OK"))
                            .onError(e -> finish("fallo al reproducir: " + e));
                    }).onError(e -> finish("sin conexion de audio: " + e));
                }).onError(e -> finish("sin archivo: " + e));
            }).onError(e -> finish("sin reproductor: " + e));
        } catch (Exception | LinkageError failure) { finish("no disponible: " + failure); }
    }
    /** Por nombre exacto o, si no, sin carpeta ni extension: asi se busca el sonido de serie. */
    private static Wavefile find(String key) {
        Wavefile exact = files.get(key);
        if (exact != null || !key.equals(DEFAULT)) return exact;
        for (java.util.Map.Entry<String, Wavefile> e : files.entrySet())
            if (e.getKey().substring(e.getKey().lastIndexOf('/') + 1).replaceAll("(?i)\\.wav$", "").replaceAll("\\s+", " ").equalsIgnoreCase(DEFAULT)) return e.getValue();
        return null;
    }
    private static boolean expired(long since) { return System.nanoTime() - since > 2500000000L; }
    private static void finish(String result) {
        busy = false; last = result;
        // Si falla, la proxima vez se piden de nuevo el reproductor y la lista de sonidos.
        if (!result.equals("OK") && !result.equals("reproductor ocupado") && !result.equals("falta el archivo de sonido")) { wave = null; asked = false; }
    }
    private Tone() {}
}
