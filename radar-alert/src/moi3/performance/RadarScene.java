package moi3.performance;

import moi3.radar.Alert;
import moi3.radar.Text;

/** Dibujo del mosaico de radares con las herramientas de los temas de HMI+. Sin tipos del coche. */
final class RadarScene {
    private static final int RED = 0xFFE0262B, WHITE = 0xFFFFFFFF, BLACK = 0xFF15171C;
    private RadarScene() {}

    static String distance(Alert a) {
        if (!a.miles) return meters(a.meters);
        int yards = Math.round(a.meters / .9144f / 10) * 10;
        return Math.max(10, yards) + " yd";       // nunca pasa de media milla
    }
    static String meters(int m) {
        if (m < 1000) return Math.max(10, Math.round(m / 10f) * 10) >= 1000 ? "1" + comma() + "0 km" : Math.max(10, Math.round(m / 10f) * 10) + " m";
        int tenths = Math.round(m / 100f);
        return tenths / 10 + comma() + tenths % 10 + " km";
    }

    private static String comma() { return Text.of("fixed").equals("Fixed camera") ? "." : ","; }

    /** Clave de lo que se ve: si no cambia, no se vuelve a dibujar. */
    static String key(Alert a, String idle, String date, int speed, int limit, String unit) {
        if (a.kind == Alert.Kind.NONE) return idle + "|" + (date.isEmpty() ? "" : Text.of("data", date)) + "|" + speed + "|" + limit + "|" + unit;
        return a.kind + "|" + Text.of("fixed") + "|" + distance(a) + "|" + a.limit + "|" + a.average + "|" + a.over + "|" + a.road + "|" + a.estimatedLimit + "|" + Math.round(progress(a) * 100)
            + (a.kind == Alert.Kind.IN_SECTION ? "" : "|" + speed + "|" + unit);
    }

    private static float progress(Alert a) {
        return a.total <= 0 ? 0f : Math.max(0f, Math.min(1f, 1f - a.meters / (float)a.total));
    }

    static void build(ThemeScene s, Alert a, String idle, String date, int width) { build(s, a, idle, date, -1, 0, "", width); }
    static void build(ThemeScene s, Alert a, String idle, String date, int speed, int limit, String unit, int width) {
        s.reset(); s.roles(null);
        float cx = width / 2f;
        if (a.kind == Alert.Kind.NONE) { if (speed < 0) idle(s, idle, date, cx); else driving(s, idle, date, speed, limit, unit, cx); return; }
        if (a.kind == Alert.Kind.IN_SECTION) { section(s, a, cx); return; }
        if (a.kind == Alert.Kind.RED_LIGHT) { light(s, a, speed, unit, cx); return; }
        String caption = Text.of(a.kind == Alert.Kind.SECTION_AHEAD ? "ahead" : "fixed") + (a.road.isEmpty() ? "" : " · " + a.road);
        text(s, caption, cx + 14, 160, 30, ThemePalette.CAPTION, 330);
        boolean own = speed >= 0;            // sin velocidad, el dibujo de siempre
        if (own) { sign(s, cx - 82, 245, 64, a.limit); speed(s, speed, unit, cx); }
        else sign(s, cx + 6, 251, 74, a.limit);
        if (a.estimatedLimit && a.limit > 0) text(s, Text.of("estimated"), own ? cx - 8 : cx - 4, own ? 342 : 349, 20, ThemePalette.CAPTION, 260);
        s.text(distance(a), cx - 14, 418, 72, ThemeScene.CENTER, ThemePalette.TEXT);
        bar(s, cx - 24, 446, 280, progress(a), ThemePalette.WARN);
    }

    private static void section(ThemeScene s, Alert a, float cx) {
        text(s, Text.of("section") + (a.road.isEmpty() ? "" : " · " + a.road), cx + 14, 160, 30, ThemePalette.CAPTION, 330);
        if (a.average >= 0) {
            int color = a.over ? ThemePalette.HOT : ThemePalette.TEXT;
            sign(s, cx - 88, 251, 56, a.limit);
            s.text(Integer.toString(a.average), cx + 72, 270, 92, ThemeScene.CENTER, color);
            text(s, Text.of("average"), cx + 66, 312, 24, ThemePalette.CAPTION, 170);
        } else {
            sign(s, cx + 6, 251, 74, a.limit);
        }
        text(s, Text.of("left", distance(a)), cx - 14, 410, 44, ThemePalette.TEXT, 330);
        bar(s, cx - 24, 446, 280, progress(a), a.over ? ThemePalette.HOT : ThemePalette.OK);
    }

    /** Velocidad actual junto a la senal del aviso. */
    private static void speed(ThemeScene s, int speed, String unit, float cx) {
        s.text(Integer.toString(speed), cx + 80, 262, 80, ThemeScene.CENTER, ThemePalette.TEXT);
        text(s, unit, cx + 74, 304, 24, ThemePalette.CAPTION, 150);
    }

    private static void light(ThemeScene s, Alert a, int speed, String unit, float cx) {
        text(s, Text.of("light"), cx + 14, 160, 30, ThemePalette.CAPTION, 330);
        float x = speed >= 0 ? cx - 80 : cx + 6;
        if (speed >= 0) speed(s, speed, unit, cx);
        s.layerBreak();
        s.rect(x - 32, 176, 64, 150, ThemePalette.TRACK);
        s.layerBreak();
        s.arc(x, 202, 0, 19, 0, 360, RED);
        s.arc(x, 251, 0, 19, 0, 360, ThemePalette.DIM);
        s.arc(x, 300, 0, 19, 0, 360, ThemePalette.DIM);
        s.text(distance(a), cx - 14, 418, 72, ThemeScene.CENTER, ThemePalette.TEXT);
        bar(s, cx - 24, 446, 280, progress(a), ThemePalette.WARN);
    }

    private static void idle(ThemeScene s, String idle, String date, float cx) {
        // Carretera en perspectiva.
        float top = 178, bottom = 312;
        s.line(cx - 18, top, cx - 74, bottom, 7, ThemePalette.DIM);
        s.line(cx + 18, top, cx + 74, bottom, 7, ThemePalette.DIM);
        s.line(cx, top + 6, cx, top + 26, 5, ThemePalette.DIM);
        s.line(cx, top + 46, cx, top + 76, 6, ThemePalette.DIM);
        s.line(cx, top + 98, cx, bottom, 7, ThemePalette.DIM);
        int cut = idle.indexOf('\n');       // prueba de sonidos: la segunda linea sustituye a la fecha
        text(s, cut < 0 ? idle : idle.substring(0, cut), cx - 10, 384, 38, ThemePalette.TEXT, 340);
        if (cut >= 0) text(s, idle.substring(cut + 1), cx - 18, 432, 28, ThemePalette.CAPTION, 310);
        else if (!date.isEmpty()) text(s, Text.of("data", date), cx - 18, 432, 26, ThemePalette.CAPTION, 300);
    }

    /** Sin radares cerca: limite de la via, si el coche lo da, y velocidad. */
    private static void driving(ThemeScene s, String idle, String date, int speed, int limit, String unit, float cx) {
        float x = limit > 0 ? cx + 76 : cx + 4;
        if (limit > 0) sign(s, cx - 86, 245, 62, limit);
        s.text(Integer.toString(speed), x, 272, limit > 0 ? 100 : 124, ThemeScene.CENTER, ThemePalette.TEXT);
        text(s, unit, x - 6, 316, 26, ThemePalette.CAPTION, 160);
        text(s, idle, cx - 10, 392, 32, ThemePalette.CAPTION, 340);
        if (!date.isEmpty()) text(s, Text.of("data", date), cx - 18, 432, 24, ThemePalette.CAPTION, 300);
    }

    private static void sign(ThemeScene s, float cx, float cy, float r, int limit) {
        s.layerBreak();
        s.arc(cx, cy, 0, r - 2, 0, 360, WHITE);
        s.layerBreak();
        s.arc(cx, cy, r * .80f, r, 0, 360, RED);
        String value = limit > 0 ? Integer.toString(limit) : "!";
        float size = r * (value.length() > 2 ? .74f : .92f);
        s.text(value, cx, cy + size * .355f, size, ThemeScene.CENTER, BLACK);
    }

    private static void bar(ThemeScene s, float cx, float y, float width, float fraction, int color) {
        s.layerBreak();
        s.rect(cx - width / 2, y, width, 10, ThemePalette.TRACK);
        s.layerBreak();
        s.rect(cx - width / 2, y, width * fraction, 10, color);
    }

    private static void text(ThemeScene s, String text, float cx, float base, float size, int color, float max) {
        s.text(text, cx, base, ThemeKit.fitSize(text, size, max), ThemeScene.CENTER, color);
    }
}
