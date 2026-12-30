package moi3.radar;

import java.util.ArrayList;
import java.util.List;

/**
 * Prueba de sonidos con el coche parado: suena uno cada siete segundos y el que este sonando al quitar el USB
 * queda elegido. Con varios archivos probar-X.txt, cada vez que se pone el USB toca el aviso siguiente.
 * Todo en el hilo de la interfaz.
 */
final class Audition {
    static final long STEP = 7000, GRACE = 2500;
    private static List<String> keys;
    private static int kind, finished, index = -1, heard = -1, before = -1;
    private static long at, heardAt, startedAt = -1;
    private static boolean done, waiting;

    /** Texto para el mosaico, o null si no hay prueba en marcha. */
    static String tick(long now, boolean stopped) {
        int present = Usb.testing;
        if (present == 0) {
            String result = null;
            if (startedAt >= 0 && !done && heard >= 0) {
                int pick = now - heardAt < GRACE && before >= 0 ? before : heard;
                Tone.chosen.set(kind, keys.get(pick)); finished |= 1 << kind;
                Thread saver = new Thread(Usb::saveSounds, "Radar-ajustes"); saver.setDaemon(true); saver.start();
                result = Text.of("chosen", Text.of("kind." + kind)) + "\n" + name(pick);
            }
            reset(); done = false;
            return result;
        }
        if (done) return null;
        if (!stopped) { if (startedAt >= 0) { reset(); done = true; } return null; }   // en marcha no se prueba nada
        if (startedAt < 0) {
            if ((present & ~finished) == 0) finished &= ~present;     // todos hechos: se empieza otra vez
            kind = Integer.numberOfTrailingZeros(present & ~finished);
            startedAt = now; Tone.catalogue(); return Text.of("searching");
        }
        if (keys == null) {
            if (!Tone.listed && now - startedAt < 15000) return Text.of("searching");
            keys = new ArrayList<>(); keys.add(""); keys.addAll(Tone.files.keySet());
            if (keys.size() == 1) { done = true; return Text.of("nosounds"); }
            next(now);
        } else if (waiting && Tone.last.equals("OK")) { waiting = false; before = heard; heard = index; heardAt = now; }
        else if (waiting && Tone.last.equals("reproductor ocupado") && now - at < 30000) Tone.play(keys.get(index), false);
        else if (waiting && !Tone.last.equals("sonando") && now - at >= 3000) next(now);     // no se puede reproducir
        else if (now - at >= STEP) { if (!waiting && Tone.occupied()) return label(); next(now); }
        return done ? Text.of("end") : label();
    }
    private static String label() { return Text.of("kind." + kind) + " " + (index + 1) + "/" + keys.size() + "\n" + name(index); }
    private static String name(int i) {
        String key = keys.get(i); if (key.isEmpty()) return Text.of(kind == 0 ? "farewell" : "same");
        String s = key.substring(key.lastIndexOf('/') + 1).replaceAll("(?i)\\.wav$", "");
        return s.length() > 30 ? s.substring(0, 30) : s;
    }
    private static void next(long now) {
        if (++index >= keys.size()) { done = true; finished |= 1 << kind; return; }
        at = now; waiting = true;
        String key = keys.get(index);
        Tone.play(key.isEmpty() && kind > 0 ? Tone.chosen.get(0) : key, false);
    }
    private static void reset() { keys = null; index = heard = before = -1; startedAt = -1; waiting = false; }
    private Audition() {}
}
