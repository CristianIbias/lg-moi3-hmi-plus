package moi3.radar;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/** Decide que radar hay delante. Sin dependencias del coche; un solo hilo. */
public final class RadarEngine {
    static final double POINT_RANGE = 800, SIDE = 30, TURN = 45, ROUTE_SIDE = 45;
    private static final long OFF_ROUTE_MS = 20000, FORGET_MS = 60000, MAX_GAP_MS = 12000;

    /** Entre que el coche mide la posicion y se ve en el mosaico pasa alrededor de un segundo: se descuenta lo recorrido. */
    static final double DELAY_S = 1.0;
    private static double shown(double meters, double speed) { return Math.max(0, meters - speed / 3.6 * DELAY_S); }

    private static final class Track { int hits, routeHits; boolean notice, near, passed; long seen, closeAt = -1; double meters = Double.NaN, range; }
    private final RadarDb db;
    private final Map<RadarDb.Radar, Track> tracks = new HashMap<>();
    private RadarDb.Radar section;
    private double entry, along;
    private long entryAt, routeSeen, lastFix;
    private boolean measurable;
    private long lightAt = Long.MIN_VALUE / 2, pointAt = Long.MIN_VALUE / 2;

    public RadarEngine(RadarDb db) { this.db = db; }

    /**
     * @param heading grados, 0 = norte
     * @param speed km/h
     * @param now reloj monotono en milisegundos
     */
    public Alert update(double lat, double lon, double heading, double speed, long now) {
        if (!(Math.abs(lat) <= 90 && Math.abs(lon) <= 180) || lat == 0 && lon == 0
            || !(heading >= 0 && heading <= 360) || !(speed >= 0 && speed < 400) || now < lastFix) return lost(now);
        // Tras perder la posicion hay que volver a confirmar los radares.
        if (now - lastFix > MAX_GAP_MS) for (Track t : tracks.values()) t.hits = 0;
        lastFix = now;

        // Un radar tiene siempre preferencia sobre una camara de semaforo.
        RadarDb.Radar best = null; double bestMeters = Double.MAX_VALUE;
        for (RadarDb.Radar r : db.radars) {
            if (!r.near(lat, lon)) continue;
            double range = range(r, speed), meters = r.point ? toward(r, lat, lon, heading, speed, range) : ahead(r, lat, lon, heading);
            Track t = tracks.get(r);
            if (Double.isNaN(meters)) { if (t != null) { t.hits = 0; t.meters = Double.NaN; } }
            else {
                if (t == null) tracks.put(r, t = new Track());
                t.seen = now;
                // La distancia tiene que bajar: descarta el sentido contrario en curvas cerradas.
                t.hits = meters > t.meters + 8 ? 0 : t.hits + 1; t.meters = meters;
                if (meters < 150) t.closeAt = now;
                if (r.point && meters < 35) t.passed = true;
                meters = shown(meters, speed);          // desde aqui, la distancia real en este momento
                if (meters < 12) t.passed = true;
                if (!t.passed && t.hits >= 3 && r != section && meters <= range && (best == null || r.light == best.light ? meters < bestMeters : best.light)) { best = r; bestMeters = meters; }
            }
            if (r.route != null && !r.point && section == null) enter(r, lat, lon, heading, now);
        }
        for (Iterator<Track> i = tracks.values().iterator(); i.hasNext();) if (now - i.next().seen > FORGET_MS) i.remove();

        Alert inside = follow(lat, lon, heading, speed, now);
        if (best != null && (inside == null || !best.section)) return approaching(best, bestMeters, speed, now, range(best, speed));
        return inside == null ? Alert.NOTHING : inside;
    }

    /** Sin posicion fiable no se muestra nada; el tramo se conserva por si es un tunel. */
    public Alert lost(long now) { return Alert.NOTHING; }

    private static double notice(RadarDb.Radar r) { return r.light ? 200 : r.limit > 0 && r.limit <= 60 ? 400 : 800; }
    private static double close(RadarDb.Radar r) { return r.light ? 200 : r.limit > 0 && r.limit <= 60 ? 150 : 300; }

    /** Sin trazado, la distancia de aviso depende de la velocidad: en ciudad hay muchas mas calles que confundir. */
    private static double range(RadarDb.Radar r, double speed) {
        if (!r.point) return notice(r);
        return r.light ? 150 : speed >= 95 ? POINT_RANGE : speed >= 70 ? 600 : 300;
    }

    /** Solo se conoce el punto: metros en linea recta si lo tenemos delante y casi alineado, o NaN. */
    private static double toward(RadarDb.Radar r, double lat, double lon, double heading, double speed, double range) {
        double d = Geo.distance(lat, lon, r.lat, r.lon);
        if (d > range || speed < 15) return Double.NaN;
        double off = Math.toRadians(Geo.turn(heading, Geo.bearing(lat, lon, r.lat, r.lon)));
        if (Math.cos(off) <= 0 || d * Math.sin(off) > 20 + d * .12) return Double.NaN;
        // En OpenStreetMap el rumbo puede ser el del trafico o el contrario: solo sirve para descartar calles que cruzan.
        if (r.bearing >= 0 && Math.min(Geo.turn(heading, r.bearing), Geo.turn(heading, r.bearing + 180)) > 50) return Double.NaN;
        return d;
    }

    /** Metros por carretera hasta el radar, o NaN si no vamos hacia el. */
    private static double ahead(RadarDb.Radar r, double lat, double lon, double heading) {
        double side = Double.POSITIVE_INFINITY, meters = Double.NaN;
        for (RadarDb.Line line : r.approaches) {
            if (line == null) continue;
            Geo.Match m = Geo.match(line, lat, lon, heading, SIDE, TURN);
            if (m.found() && m.side < side) { side = m.side; meters = line.length() - m.along; }
        }
        return meters;
    }

    private Alert approaching(RadarDb.Radar r, double meters, double speed, long now, double range) {
        Track t = tracks.get(r);
        if (t.range == 0) t.range = range;
        double close = r.point ? r.light ? range : range * .4 : close(r);
        boolean over = r.limit > 0 && speed > r.limit;
        Alert.Sound sound = Alert.Sound.NONE;
        if (!t.notice) { t.notice = true; sound = Alert.Sound.NOTICE; if (meters <= close) t.near = true; }
        else if (!t.near && meters <= close) { t.near = true; sound = Alert.Sound.NEAR; }
        // Un cruce puede tener varias camaras: un solo sonido para todas.
        if (r.light && sound != Alert.Sound.NONE) { if (now - lightAt < 10000) sound = Alert.Sound.NONE; else lightAt = now; }
        // Varias camaras seguidas en el mismo sitio (una por sentido o carril): no se repite el sonido.
        if (r.point && sound != Alert.Sound.NONE) {
            if (sound == Alert.Sound.NOTICE && meters < 200 && now - pointAt < 20000) sound = Alert.Sound.NONE; else pointAt = now;
        }
        Alert alert = new Alert(r.light ? Alert.Kind.RED_LIGHT : r.section ? Alert.Kind.SECTION_AHEAD : Alert.Kind.FIXED, sound, (int)Math.round(meters),
            (int)t.range, r.limit, r.estimatedLimit, over, -1, r.road);
        alert.miles = r.miles;
        return alert;
    }

    private void enter(RadarDb.Radar r, double lat, double lon, double heading, long now) {
        Geo.Match m = Geo.match(r.route, lat, lon, heading, SIDE, TURN);
        if (!m.found() || r.route.length() - m.along < 100) return;
        Track t = tracks.get(r);
        // Exige haber llegado por la entrada: en una incorporacion a mitad de tramo no hay media que medir.
        boolean fromStart = t != null && t.closeAt >= 0 && now - t.closeAt < 10000 && m.along < 300;
        if (!fromStart && m.along < 60) return; // aun sobre la camara de entrada; esperar otra posicion
        if (!fromStart) {
            if (t == null) tracks.put(r, t = new Track());
            t.seen = now; if (++t.routeHits < 5) return;
        }
        section = r; measurable = fromStart; entry = along = m.along; entryAt = routeSeen = now;
        t.passed = true; t.seen = now;
    }

    private Alert follow(double lat, double lon, double heading, double speed, long now) {
        if (section == null) return null;
        Geo.Match m = Geo.match(section.route, lat, lon, heading, ROUTE_SIDE, 60);
        if (!m.found()) {
            boolean finished = section.route.length() - along < 150;
            if (finished || now - routeSeen > OFF_ROUTE_MS) section = null;
            return null;
        }
        if (m.along > along) along = m.along;
        // Si se ha salido y ha vuelto por delante, la media ya no representa el recorrido, pero el radar mide igual.
        routeSeen = now;
        double left = shown(section.route.length() - along, speed);   // la media se calcula sin esta correccion
        if (left < 15) { section = null; return null; }
        int average = -1;
        if (measurable && now - entryAt >= 5000) average = (int)Math.round((along - entry) / (now - entryAt) * 3600);
        boolean over = section.limit > 0 && average > section.limit;
        return new Alert(Alert.Kind.IN_SECTION, Alert.Sound.NONE, (int)Math.round(left), (int)Math.round(section.route.length()), section.limit, section.estimatedLimit, over, average, section.road);
    }
}
