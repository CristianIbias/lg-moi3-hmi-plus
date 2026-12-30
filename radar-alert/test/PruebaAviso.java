package moi3.radar;
/** El aviso no parpadea si el radar se pierde un instante, y desaparece al pasarlo. */
public class PruebaAviso {
    static int bad; static void ok(String n, boolean v) { System.out.println((v ? "OK    " : "FALLO ") + n); if (!v) bad++; }
    static Alert al(Alert.Kind k, int m) { return new Alert(k, Alert.Sound.NONE, m, 800, 90, false, false, -1, "A-42"); }
    static Alert show(Alert a, double moved, long s) { return Hold.show(a, moved, s * 1000); }
    public static void main(String[] a) throws Exception {
        Alert no = Alert.NOTHING, x; ok("Sin radar, nada", show(no, 10, 1) == no);
        x = al(Alert.Kind.FIXED, 780); ok("Con radar, el del motor", show(x, 10, 2) == x);
        x = show(no, 10, 3); ok("Perdido un instante: sigue, " + x, x.kind == Alert.Kind.FIXED && x.meters == 770 && x.sound == Alert.Sound.NONE && x.limit == 90 && x.road.equals("A-42"));
        for (int i = 4; i < 11; i++) x = show(no, 10, i); ok("Hasta 7 s: " + x.meters + " m", x.meters == 700); ok("A los 8 s se quita", show(no, 10, 11) == no && show(no, 10, 12) == no);
        show(al(Alert.Kind.FIXED, 300), 0, 20); show(no, 10, 21); x = al(Alert.Kind.FIXED, 285); ok("Si vuelve, manda el motor", show(x, 5, 22) == x); ok("... y el plazo empieza de cero", show(no, 10, 29).meters == 275);
        show(al(Alert.Kind.FIXED, 45), 0, 40); ok("Pasado el radar se quita al momento", show(no, 33, 41) == no);
        show(al(Alert.Kind.FIXED, 130), 0, 50); ok("Pasado con posiciones espaciadas, tambien", show(no, 130, 51) == no);
        show(al(Alert.Kind.IN_SECTION, 3000), 0, 60); ok("Dentro de un tramo no se alarga", show(no, 30, 61) == no);
        show(al(Alert.Kind.FIXED, 500), 0, 70); Hold.clear(); ok("Sin GPS se olvida", show(no, 5, 71) == no);
        // Con el motor y datos reales: perdida de 4 posiciones y atasco de 15 s.
        RadarDb db = RadarDb.load(new java.io.File(a[0])); int tried = 0, blinkOld = 0, blinkNew = 0, late = 0, sounds = 0, plain = 0;
        for (RadarDb.Radar r : db.radars) { if (r.point || r.light || r.section || r.approaches.length == 0 || r.approaches[0] == null || r.approaches[0].length() < 900) continue; if (++tried > 400) break; RadarDb.Line l = r.approaches[0];
            for (int mode = 0; mode < 2; mode++) { RadarEngine e = new RadarEngine(db); Hold.clear(); long t = 100000; boolean on = false, off = false, offNew = false; int beeps = 0; double end = l.length();
                for (double d = end - 900; d < end + 200; d += 10) { t += 1000; if (mode == 1 && d >= end - 500 && d < end - 490) t += 15000; double[] p = at(l, Math.min(d, end)); boolean lost = mode == 0 && d >= end - 600 && d < end - 560; boolean past = d > end;
                    Alert g = past ? e.update(p[0] + (d - end) / Geo.M * Math.cos(Math.toRadians(p[2])), p[1] + (d - end) / Geo.M * Math.sin(Math.toRadians(p[2])) / Math.cos(Math.toRadians(p[0])), p[2], 36, t) : e.update(p[0], p[1], lost ? (p[2] + 90) % 360 : p[2], 36, t); Alert s = Hold.show(g, 10, t);
                    if (g.sound != Alert.Sound.NONE) beeps++; if (g.kind == Alert.Kind.FIXED) on = true; if (on && d < end - 80 && g.kind == Alert.Kind.NONE) off = true; if (on && d < end - 80 && s.kind == Alert.Kind.NONE) offNew = true; if (d > end + 60 && s.kind == Alert.Kind.FIXED && g.kind == Alert.Kind.NONE) late++; }
                if (off) blinkOld++; if (offNew) blinkNew++; if (beeps > 2) sounds++; } }
        System.out.println(tried - 1 + " radares, dos casos cada uno: parpadeaba " + blinkOld + ", ahora " + blinkNew + "; mas de 2 pitidos " + sounds + "; aviso de mas tras pasar " + late);
        ok("Ya no parpadea", blinkOld > 300 && blinkNew * 20 < blinkOld);
        System.out.println(bad == 0 ? "TODO OK" : bad + " FALLOS"); System.exit(bad); }
    static double[] at(RadarDb.Line l, double d) { int i = 1; while (i < l.at.length - 1 && l.at[i] < d) i++; double k = Math.max(0, Math.min(1, (d - l.at[i - 1]) / Math.max(.01, l.at[i] - l.at[i - 1]))); return new double[]{l.lat[i - 1] + k * (l.lat[i] - l.lat[i - 1]), l.lon[i - 1] + k * (l.lon[i] - l.lon[i - 1]), Geo.bearing(l.lat[i - 1], l.lon[i - 1], l.lat[i], l.lon[i])}; }
}
