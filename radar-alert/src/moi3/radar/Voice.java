package moi3.radar;

import de.vw.mib.asl.internal.sound.utils.ServiceHelper;
import de.vw.mib.asl.internal.speechengine.rsi.tts.Prompt;
import de.vw.mib.rsi.RsiPromise;
import de.vw.mib.rsi.XResource;
import de.vw.mib.rsi.access.ReadResource;
import de.vw.mib.rsi.access.RsiAccessor;
import java.lang.reflect.*;
import java.util.*;
import java.util.function.Consumer;

/**
 * Dice "Radar fijo", "Radar de tramo" o "Camara de semaforo" con la voz del coche, despues del pitido. Usa el servicio RSI
 * "tts" con un reproductor propio: no toca el del asistente, ni el idioma, ni la voz, ni el volumen.
 * Esta apagada hasta que la prueba (probar-voz.txt, coche parado) consigue hablar; entonces se guarda el canal que funciono.
 * El pitido nunca depende de esto. Todo por reflexion y en el hilo de la interfaz, salvo las respuestas del servicio.
 */
public final class Voice {
    private static final String TTS = "de.vw.mib.asl.internal.speechengine.rsi.tts.RSITTS";
    private static final String AUDIO = "de.vw.mib.asl.internal.speechengine.rsi.audiomanagement.RSIAudioManagement";
    private static final String[] CHANNELS = {"ANN_AMP_TTS_WARNING", "ANN_AMP_TTS_TRAFFIC", "ANN_AMP_TTS_READOUT_CONT", "ANN_AMP_TTS_READOUT", "ANN_AMP_SDS_CONT",
        "ANN_AMP_NAV", "ANN_AMP_PHONE_REMINDER_TTS", "ANN_AMP_NAV_MENU", "ANN_AMP_SDS", "ANN_AMP_TONE_GOODBYE"};
    /** Formas de pedir la frase: estado inicial, con marcas SSML o texto solo, e idioma corto (es) o completo (es-ES). */
    private static final String[][] FORMS = {{"synthesizing", "ssml", ""}, {"synthesizing", "text", ""}, {"synthesizing", "ssml", "full"},
        {"synthesizing", "text", "full"}, {"initialized", "ssml", ""}, {null, "ssml", ""}};
    private static final String[] PHRASES = {"fixed", "section", "light"};
    private static final int MAX_LINES = 1500;

    /** Lectura del estado de las frases: dice si el coche ha preparado la voz o por que no. */
    @RsiAccessor
    public interface Prompts { @ReadResource(service = "tts", resource = "prompts") RsiPromise<XResource<Prompt>> all(); }
    private static Prompts prompts;
    static volatile int form;                        // indice en FORMS de la que funciono

    static volatile String channel = "";            // canal que funciono; vacio = voz apagada
    static volatile String state = "";
    private static final List<String> log = Collections.synchronizedList(new ArrayList<>());
    private static Class<?> ttsType, audioType;
    private static Object tts, audio;
    private static volatile String language;
    private static final Map<String, String[]> players = new java.util.concurrent.ConcurrentHashMap<>();   // canal -> {id, uri}

    /** Una frase en marcha. Las respuestas que llegan tarde se reconocen porque ya no es la actual. */
    private static final class Job {
        final String channel, text; final long since; boolean queued, stopping, onlyText; int form; long createdAt, askedAt, endAt;
        volatile String player, prompt, promptUri, voiceState = "?", playState = "?"; int calm; volatile boolean asked, promptAsked, played, finished, failed;
        Job(String channel, String text, long now) { this.channel = channel; this.text = text; since = now; form = Voice.form; }
    }
    private static Job job;
    private static String wanted; private static long wantedAt;

    // ---- avisos

    /** Se dice tras el pitido. Si pasan mas de cuatro segundos sin poder, ya no se dice. */
    static void say(Alert alert, long now) {
        if (channel.isEmpty() || alert.sound != Alert.Sound.NOTICE) return;
        wanted = alert.kind == Alert.Kind.RED_LIGHT ? "light" : alert.kind == Alert.Kind.SECTION_AHEAD ? "section" : "fixed"; wantedAt = now;
    }
    static void tick(long now) {
        if (testing) return;
        try {
            if (!channel.isEmpty() && language == null && now - servicesAt > 15000) services(now);
            if (wanted != null && now - wantedAt > 4000) wanted = null;
            if (wanted != null && job == null && now - wantedAt >= 900 && !Tone.occupied()) { job = new Job(channel, Text.of(wanted), now); wanted = null; }
            step(now);
        } catch (Exception | LinkageError failure) { note("ERROR " + failure); state = "error"; job = null; }
    }

    // ---- una frase: canal, reproductor, frase preparada, cola, reproducir, limpiar

    private static void step(long now) {
        Job j = job;
        if (j == null) return;
        if (!connect()) { job = null; return; }
        if (j.finished || j.failed || now - j.since > 14000) { end(j, now); return; }
        if (!j.onlyText && j.player == null) {
            String[] known = players.get(j.channel);
            if (known != null) j.player = known[0];
            else { if (!j.asked) { j.asked = true; open(j); } return; }
        }
        if (j.prompt == null) { if (!j.promptAsked) { j.promptAsked = true; j.createdAt = now; prompt(j); } return; }
        // Se espera a que la voz este preparada. Si no se puede saber, se da un margen y se intenta igual.
        if (!j.queued) {
            boolean ready = prepared(j.voiceState);
            if (j.voiceState.startsWith("error")) { j.failed = true; return; }
            if (!ready && now - j.createdAt < (j.onlyText ? 12000 : 3000)) { watch(j); return; }
            if (j.onlyText) { if (ready) j.finished = true; else j.failed = true; return; }
            j.queued = true;
            ask(tts, ttsType, "updateQueue", v -> ask(tts, ttsType, "updateRequestedState", done -> {}, e -> j.failed = true, j.player, "playing"),
                e -> j.failed = true, j.player, Collections.singletonList(j.promptUri));
            return;
        }
        watch(j);
        ask(tts, ttsType, "getPlayer", p -> {
            String s = String.valueOf(get(p, "getPlayerState")); note("reproductor: " + s);
            if (s.equals("playing")) j.played = true;
            else if (s.equals("error") || s.equals("audioConnectionRejected")) j.failed = true;
            else if (s.equals("idle") || s.equals("prepared")) {
                // Solo cuenta como dicha si se ha visto sonar. Parado y sin error no es haber hablado.
                if (j.played) j.finished = true;
                else if (++j.calm >= 8) j.failed = true;
            }
        }, e -> j.failed = true, j.player);
    }
    private static volatile boolean unreadable;
    private static boolean prepared(String s) { return s.equals("ready") || s.equals("streamingReady"); }
    private static void watch(Job j) {
        prompts.all().thenAccept(all -> all.stream().filter(p -> id(p).equals(j.prompt)).findFirst().ifPresent(p -> {
            String s = String.valueOf(get(p, "getSynthesisState"));
            if (!s.equals(j.voiceState)) { j.voiceState = s; note("voz: " + s); }
            String play = String.valueOf(get(p, "getPlayState"));
            if (!play.equals(j.playState)) { j.playState = play; note("frase: " + play); }
            String low = play.toLowerCase(Locale.ROOT);
            if (j.queued && (low.contains("playing") || low.contains("finish") || low.contains("played") || low.contains("complete"))) j.played = true;
        })).onError(e -> { if (!unreadable) { unreadable = true; note("no se puede leer el estado de las frases: " + e); } });
    }
    private static void end(Job j, long now) {
        if (!j.stopping) {
            j.stopping = true; j.endAt = now;
            if (j.failed && !j.played) players.remove(j.channel);        // la proxima vez se crea de nuevo
            if (j.player != null && !j.finished) ask(tts, ttsType, "updateRequestedState", v -> {}, e -> {}, j.player, "idle");
            if (j.prompt != null) ask(tts, ttsType, "deletePrompt", v -> {}, e -> {}, j.prompt);
            if (j.onlyText) { last = j.finished; note("forma " + j.form + (last ? ": PREPARADA" : ": no se prepara")); }
            else {
                state = j.played ? "OK" : "no hablo";
                note(j.channel + (j.played ? ": HABLO" : ": no hablo"));
                last = j.played;
            }
        }
        if (now - j.endAt >= 900) job = null;
    }
    private static boolean last;

    private static void open(Job j) {
        ask(audio, audioType, "getAudioConnection", found -> {
            Object c = ((XResource<?>)found).stream().findFirst().orElse(null);
            if (c == null) { note(j.channel + ": no existe ese canal"); j.failed = true; return; }
            String uri = uri(c, "/audiomanagement/connections/");
            create("createPlayer", uri, j, null, p -> { String[] made = {id(p), uri(p, "/tts/players/")}; players.put(j.channel, made); j.player = made[0]; }, e -> j.failed = true);
        }, e -> j.failed = true, (Object)new String[]{"name=" + j.channel});
    }
    private static void prompt(Job j) {
        create("createPrompt", null, j, markup(j), p -> { j.promptUri = uri(p, "/tts/prompts/"); note("frase " + j.promptUri); j.prompt = id(p); }, e -> j.failed = true);
    }
    private static String speech(Job j) { return FORMS[j.form][2].isEmpty() ? tag() : Text.language(); }
    private static String markup(Job j) {
        if (FORMS[j.form][1].equals("text")) return j.text;
        return "<?xml version=\"1.0\" encoding=\"UTF-8\"?><speak version=\"1.0\" xmlns=\"http://www.w3.org/2001/10/synthesis\" xml:lang=\"" + speech(j).replace('_', '-') + "\">"
            + j.text.replace("&", "&amp;").replace("<", "&lt;") + "</speak>";
    }

    /** El orden de los datos no esta documentado: se rellenan por el nombre que tienen en el firmware. */
    private static void create(String method, String connection, Job j, String markup, Consumer<Object> ok, Consumer<Object> bad) {
        Method m = find(ttsType, method, -1);
        if (m == null) { note(method + " no existe"); bad.accept(null); return; }
        Parameter[] names = m.getParameters(); Object[] values = new Object[names.length];
        String unique = UUID.randomUUID().toString();
        String[] guess = markup == null ? new String[]{"name", "audioConnection", "onPlayingFinished", "requestedState"} : new String[]{"name", "language", "promptText", "source", "synthesisState"};
        for (int i = 0; i < names.length; i++) {
            String n = names[i].isNamePresent() ? names[i].getName() : i < guess.length ? guess[i] : "?", low = n.toLowerCase(Locale.ROOT);
            values[i] = low.contains("connection") ? connection : low.contains("finish") ? "idle" : low.contains("lang") ? speech(j)
                : low.contains("source") ? "TTS" : low.contains("markup") || low.contains("text") || low.contains("ssml") || low.contains("content") ? markup
                : low.equals("id") || low.contains("uuid") ? unique : low.contains("name") ? "radar-alert-" + unique.substring(0, 8)
                : low.contains("synthesis") ? FORMS[j.form][0] : low.contains("state") ? "idle" : null;
            note(method + " dato " + n + " = " + values[i] + (names[i].isNamePresent() ? "" : " (nombre supuesto)"));
        }
        ask(tts, ttsType, method, ok, bad, values);
    }

    // ---- servicio

    private static long servicesAt = Long.MIN_VALUE / 2;
    private static void services(long now) {
        servicesAt = now;
        if (!connect()) return;
        ask(tts, ttsType, "getServices", all -> ((XResource<?>)all).stream().findFirst().ifPresent(s -> {
            note("servicio de voz: idioma " + get(s, "getLanguage") + ", voz " + get(s, "getVoice"));
            Object l = get(s, "getLanguage"); language = l == null ? "" : l.toString();
        }), e -> {});
    }
    private static String tag() { return language == null || language.isEmpty() ? Text.language() : language; }
    private static boolean connect() {
        if (tts != null) return true;
        try {
            ttsType = Class.forName(TTS); audioType = Class.forName(AUDIO);
            audio = ServiceHelper.getServices().getRsiProxyFactory().createRsiAccessProxy(audioType);
            prompts = ServiceHelper.getServices().getRsiProxyFactory().createRsiAccessProxy(Prompts.class);
            tts = ServiceHelper.getServices().getRsiProxyFactory().createRsiAccessProxy(ttsType);
            return true;
        } catch (Exception | LinkageError absent) { note("sin servicio de voz: " + absent); state = "no disponible"; return false; }
    }
    private static Method find(Class<?> type, String name, int count) {
        for (Method m : type.getMethods()) if (m.getName().equals(name) && (count < 0 || m.getParameterTypes().length == count)) return m;
        return null;
    }
    @SuppressWarnings("unchecked")
    private static void ask(Object target, Class<?> type, String name, Consumer<Object> ok, Consumer<Object> bad, Object... args) {
        try {
            Method m = find(type, name, args.length);
            if (m == null) { note(name + " no existe"); bad.accept(null); return; }
            RsiPromise<Object> answer = (RsiPromise<Object>)m.invoke(target, args);
            answer.thenAccept(v -> {
                try { if (!name.equals("getPlayer")) note(name + ": OK"); ok.accept(v); }
                catch (RuntimeException | LinkageError e) { note(name + ": respuesta rara " + e); bad.accept(e); }
            }).onError(e -> { note(name + ": ERROR " + e); bad.accept(e); });
        } catch (InvocationTargetException e) { note(name + ": ERROR " + e.getCause()); bad.accept(e); }
        catch (Exception | LinkageError e) { note(name + ": ERROR " + e); bad.accept(e); }
    }
    private static Object get(Object from, String getter) {
        for (Class<?> t = from.getClass(); t != null; t = t.getSuperclass()) for (Class<?> i : t.getInterfaces())
            try { return i.getMethod(getter).invoke(from); } catch (Exception | LinkageError next) { }
        return null;
    }
    private static String id(Object element) { return String.valueOf(get(element, "getId")); }
    private static String uri(Object element, String path) {
        for (String getter : new String[]{"getUri", "getURI"}) { Object u = get(element, getter); if (u != null && !u.toString().isEmpty()) return u.toString(); }
        return path + id(element);
    }
    private static void note(String line) { if (log.size() < MAX_LINES) log.add(line); System.err.println("[RADAR] voz: " + line); }

    // ---- prueba con probar-voz.txt

    private static boolean testing, over;
    private static boolean preparing; private static int attempt, phrase; private static long testAt, overAt;
    private static boolean asking;
    static volatile String saved; private static volatile boolean unsaved;

    /** Texto para el mosaico, o null si no hay prueba. */
    static String test(long now, boolean parked) {
        if (!Usb.voice) { if (testing) { testing = false; if (job != null) { job.failed = true; end(job, now); } } over = false; testAt = 0; return null; }
        if (over) {
            if (unsaved) { unsaved = false; synchronized (log) { Monitor.rows(new ArrayList<>(log.subList(0, Math.min(300, log.size())))); } }
            return now - overAt < 60000 ? (channel.isEmpty() ? "Voz: no ha podido hablar" : "Voz: funciona") + "\n" + (saved == null ? "" : saved) : null;
        }
        if (!parked) { if (testing) { note("en marcha: prueba parada"); finish(now); } return null; }
        if (testAt == 0) {
            testAt = now; testing = true; asking = false; attempt = phrase = form = 0; preparing = true; last = false; job = null; players.clear(); language = null; servicesAt = Long.MIN_VALUE / 2; channel = "";
            log.clear(); note("modulo " + RadarModule.VERSION + ", idioma " + Text.language());
        }
        // El servicio puede tardar en arrancar tras reiniciar la pantalla.
        if (language == null && job == null && preparing) {
            if (now - servicesAt > 5000) services(now);
            if (now - testAt < 45000) return "Voz: esperando al coche";
            note("el servicio no contesta en 45 s; se intenta igual"); language = "";
        }
        try {
            // Primero, que forma de pedir la frase sabe preparar el coche; despues, por que canal suena.
            if (preparing) {
                if (job == null && last) { preparing = false; last = false; note("FORMA " + form); }
                else if (job == null) {
                    if (asking) form++;
                    asking = true;
                    if (form >= FORMS.length || tts == null) { preparing = asking = false; form = 0; note("no se sabe si se prepara; se prueba igual"); }
                    else { note("--- forma " + form + " " + Arrays.toString(FORMS[form])); job = new Job("", Text.of(PHRASES[0]), now); job.onlyText = true; }
                }
                if (preparing) { step(now); return "Voz: preparando\n" + (form + 1) + "/" + FORMS.length; }
                asking = false;
            }
            if (job == null) {
                if (attempt > 0 && last) {                       // ha hablado: se guarda y se dicen las otras frases
                    if (channel.isEmpty()) channel = CHANNELS[attempt - 1];
                    if (++phrase >= PHRASES.length) { finish(now); return "Voz: funciona"; }
                } else {
                    if (!channel.isEmpty() || attempt >= CHANNELS.length || tts == null && attempt > 0) { finish(now); return "Voz: terminando"; }
                    attempt++;
                }
                last = false;
                job = new Job(channel.isEmpty() ? CHANNELS[attempt - 1] : channel, Text.of(PHRASES[phrase]), now);
                note("--- " + job.channel);
            }
            step(now);
        } catch (Exception | LinkageError failure) { note("ERROR " + failure); job = null; }
        return "Voz: escucha\n" + attempt + "/" + CHANNELS.length;
    }
    private static void finish(long now) {
        if (job != null) { job.failed = true; end(job, now); job = null; }
        testing = false; over = true; overAt = now; saved = null;
        note(channel.isEmpty() ? "RESULTADO: la voz no funciona" : "RESULTADO: funciona por " + channel);
        List<String> lines; synchronized (log) { lines = new ArrayList<>(log); }
        Thread writer = new Thread(() -> {
            Usb.saveSounds(); boolean ok = Usb.writeVoice(lines); unsaved = !ok; saved = ok ? "Resultado en el USB" : "Data monitor: busca voz";
        }, "Radar-voz");
        writer.setDaemon(true); writer.start();
    }
    private Voice() {}
}
