package moi3.radar;

/** Entrada del modulo: HMI+ llama a tick() una vez por segundo en el hilo de la interfaz. */
public final class RadarModule {
    static final String VERSION = "1.8";
    private static volatile RadarEngine engine;
    private static volatile String dataState = "cargando";
    private static boolean loading;
    private static long lastFixAt = -1, lastTry = -1;
    private static double lastLat = Double.NaN, lastLon, speed;
    private static int fixes, failures, alerts;
    private static long longestGap, failedAt, lostAt = -1;
    private static Alert current = Alert.NOTHING;
    private static volatile String dataDate = "";
    private static String message = "";
    private static long messageUntil = Long.MIN_VALUE;
    private static String lastAlert = "ninguno", lastError = "", tileError;

    private RadarModule() {}

    public static void tick() {
        long now = System.nanoTime() / 1000000;
        // Muchos fallos seguidos: se descansa un minuto y se vuelve a intentar. Nunca se apaga hasta reiniciar.
        if (failures >= 20) { if (now - failedAt < 60000) { publish(now, "en pausa por errores"); return; } failures = 10; }
        try { step(now); failures = 0; }
        catch (Exception | LinkageError failure) {
            failures++; failedAt = now; lastError = failure.getClass().getSimpleName() + " " + failure.getMessage();
            System.err.println("[RADAR] " + lastError);
        }
    }

    private static void step(long now) {
        if (!loading) {
            loading = true;
            Thread loader = new Thread(() -> {
                try (java.io.InputStream in = RadarModule.class.getResourceAsStream("/moi3/radar/radares.bin")) {
                    Tone.use(Usb.sounds());
                    RadarDb db = Usb.stored(); boolean own = db != null;
                    use(own ? db : RadarDb.load(in), own ? " (USB)" : "");
                } catch (Exception | OutOfMemoryError failure) { dataState = "ERROR datos: " + failure; }
                Usb.start();
            }, "Radar-datos");
            loader.setDaemon(true); loader.setPriority(Thread.MIN_PRIORITY); loader.start();
        }
        if (!Position.ready() && (lastTry < 0 || now - lastTry >= 5000)) { lastTry = now; Position.connect(); }
        RadarDb fresh = Usb.fresh;
        if (fresh != null) { Usb.fresh = null; use(fresh, " (USB)"); }
        if (!Usb.news.isEmpty()) { say(Usb.news, now); Usb.news = ""; }
        if (Tone.custom() && Position.ready()) Tone.catalogue();
        RadarEngine active = engine;
        if (!Position.ready() || active == null) { tile(Text.of("loading")); publish(now, "esperando"); return; }

        Position.Fix fix = Position.read();
        if (fix == null) {
            // Tras un rato dormida la pantalla, el navegador puede haber cambiado de servicio: se pide otra vez.
            if (lostAt < 0) lostAt = now; else if (now - lostAt >= 30000) { lostAt = now; Position.connect(); }
            active.lost(now); current = Alert.NOTHING; tile(Text.of("nogps")); publish(now, "sin posicion"); return; }
        lostAt = -1;
        if (fix.lat != lastLat || fix.lon != lastLon) {
            if (!Double.isNaN(lastLat)) {
                long gap = Math.max(1, now - lastFixAt);
                double kmh = Geo.distance(lastLat, lastLon, fix.lat, fix.lon) / gap * 3600;
                if (gap > 10000 || kmh > 260) speed = 0;                       // parada larga o salto del GPS
                else { speed = speed == 0 ? kmh : speed * .5 + kmh * .5; longestGap = Math.max(longestGap, gap); }
            }
            lastLat = fix.lat; lastLon = fix.lon; lastFixAt = now; fixes++;
            Alert alert = active.update(fix.lat, fix.lon, fix.heading, speed, now);
            current = alert;
            if (alert.kind != Alert.Kind.NONE) lastAlert = alert.toString();
            if (alert.sound != Alert.Sound.NONE) { alerts++; Tone.play(alert); Voice.say(alert, now); }
        }
        // Parado: posicion conocida que no cambia, o que apenas se mueve.
        boolean stopped = now - lastFixAt > 4000 || speed < 4;
        String test = Voice.test(now, stopped);
        if (test == null) test = Audition.tick(now, stopped);
        if (test != null) say(test, now);
        Voice.tick(now);
        tile(Text.of("none"));
        publish(now, "funcionando");
    }

    private static void use(RadarDb db, String origin) {
        dataDate = date(db.version()); dataState = db.size() + " puntos " + db.version() + origin; engine = new RadarEngine(db);
    }
    private static void say(String text, long now) { message = text; messageUntil = now + 8000; }

    /** El mosaico es opcional: si HMI+ cambia por dentro, el pitido no se ve afectado. */
    private static void tile(String idle) {
        if (tileError != null) return;
        if (System.nanoTime() / 1000000 < messageUntil) idle = message;
        try { moi3.performance.RadarTile.show(current, idle, dataDate); }
        catch (LinkageError absent) { tileError = absent.toString(); }
    }
    private static String tileState() {
        try { return moi3.performance.RadarTile.state(); } catch (LinkageError absent) { return "no disponible"; }
    }
    private static String date(String iso) {
        return iso.length() == 10 ? iso.substring(8) + "/" + iso.substring(5, 7) + "/" + iso.substring(0, 4) : iso;
    }

    private static void publish(long now, String state) {
        Monitor.show(state + " | " + dataState + " | posiciones " + fixes + ", pausa max " + longestGap + " ms | "
            + Math.round(speed) + " km/h | avisos " + alerts + ", ultimo: " + lastAlert + " | sonido: " + Tone.last + (Tone.custom() ? " " + java.util.Arrays.toString(Tone.all()) : "")
            + " | voz: " + (Voice.channel.isEmpty() ? "no" : Voice.channel + " " + Voice.state) + " | USB: " + Usb.state
            + " | mosaico: " + (tileError == null ? tileState() : tileError)
            + (lastError.isEmpty() ? "" : " | error: " + lastError));
    }
}
