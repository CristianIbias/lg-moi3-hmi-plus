package moi3.radar;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.Properties;

/**
 * Lee la carpeta HMI+/Radar del USB y guarda en el coche los radares y el sonido elegido. El USB solo se lee.
 * Lo guardado esta en la carpeta de ajustes de HMI+, que su desinstalacion borra.
 */
final class Usb {
    private static final long MAX = 8L * 1024 * 1024;
    private static final String ROOT = System.getProperty("moi3.local.root", "");
    private static final Path HOME = Paths.get(Boolean.getBoolean("moi3.oncar") ? "/vw/moi3-hmi-trial/radar" : ROOT + "/tmp/radar");
    /** Avisos con sonido propio: archivo probar-X.txt en HMI+/Radar. El primero es el general. */
    static final String[] KINDS = {"sonidos", "tramo", "cerca", "semaforo"};
    static volatile int testing;                 // bits: que archivos probar-X.txt hay puestos
    static volatile boolean voice;               // hay un probar-voz.txt puesto
    private static volatile Path voiceFolder;
    static volatile String state = "no", news = "";
    static volatile RadarDb fresh;               // radares nuevos, a recoger por el modulo
    private static String seen = "";

    static void start() {
        Thread t = new Thread(() -> {
            while (true) {
                try { scan(); } catch (Exception | LinkageError | OutOfMemoryError e) { testing = 0; voice = false; state = "error " + e; }
                try { Thread.sleep(1000); } catch (InterruptedException stop) { return; }
            }
        }, "Radar-USB");
        t.setDaemon(true); t.setPriority(Thread.MIN_PRIORITY); t.start();
    }

    /** Radares importados antes, o null si se usan los que trae el modulo. */
    static RadarDb stored() {
        Path file = HOME.resolve("radares.bin");
        if (!Files.isRegularFile(file)) return null;
        try { return parse(read(file)); }
        catch (Exception | OutOfMemoryError bad) { System.err.println("[RADAR] Radares guardados no validos: " + bad); return null; }
    }
    /** Un sonido por aviso, en el orden de KINDS. Vacio = sin elegir. */
    static String[] sounds() {
        Properties p = new Properties();
        Path file = HOME.resolve("ajustes.properties");
        if (Files.isRegularFile(file)) try (InputStream in = Files.newInputStream(file)) { p.load(in); }
        catch (IOException | IllegalArgumentException bad) { p.clear(); }
        Voice.channel = p.getProperty("voz.canal", "");
        try { Voice.form = Math.max(0, Math.min(5, Integer.parseInt(p.getProperty("voz.forma", "0")))); } catch (NumberFormatException bad) { Voice.form = 0; }
        String[] keys = new String[KINDS.length];
        for (int k = 0; k < keys.length; k++) keys[k] = p.getProperty(name(k), "");
        return keys;
    }
    private static String name(int kind) { return kind == 0 ? "sonido" : "sonido." + KINDS[kind]; }
    static synchronized boolean saveSounds() {
        String[] keys = Tone.all();       // se lee aqui dentro: dos guardados seguidos no se pisan
        Properties p = new Properties();
        for (int k = 0; k < keys.length; k++) if (!keys[k].isEmpty()) p.setProperty(name(k), keys[k]);
        if (!Voice.channel.isEmpty()) { p.setProperty("voz.canal", Voice.channel); p.setProperty("voz.forma", String.valueOf(Voice.form)); }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try { p.store(out, "Radares para HMI+"); store("ajustes.properties", out.toByteArray()); return true; }
        catch (IOException failure) { System.err.println("[RADAR] No se pudo guardar el sonido: " + failure); return false; }
    }

    /** Unico archivo que el modulo escribe en el USB, y solo si se ha pedido la prueba de voz. */
    static boolean writeVoice(java.util.List<String> lines) {
        Path folder = voiceFolder;
        if (folder == null) return false;
        try (FileOutputStream out = new FileOutputStream(folder.resolve("voz-resultado.txt").toFile())) {
            out.write(String.join("\r\n", lines).getBytes(StandardCharsets.UTF_8)); out.getFD().sync(); return true;
        } catch (IOException | RuntimeException refused) { System.err.println("[RADAR] No se pudo escribir en el USB: " + refused); return false; }
    }

    private static void scan() throws IOException {
        Path base = Paths.get(ROOT + "/tmp/USB");
        int test = 0; Path spoken = null; String info = "no"; Path data = null;
        if (Files.isDirectory(base)) try (DirectoryStream<Path> ports = Files.newDirectoryStream(base, "PORT*")) {
            for (Path port : ports) {
                if (!Files.isDirectory(port)) continue;
                try (DirectoryStream<Path> parts = Files.newDirectoryStream(port, "PART*")) {
                    for (Path part : parts) {
                        Path plus = part.resolve("HMI+");
                        if (!Files.isDirectory(plus)) continue;
                        info = mount(part) + (Files.isRegularFile(plus.resolve("Sounds/goodbye.wav")) ? ", goodbye.wav visto" : ", sin goodbye.wav");
                        Path radar = plus.resolve("Radar");
                        for (int k = 0; k < KINDS.length; k++) if (Files.isRegularFile(radar.resolve("probar-" + KINDS[k] + ".txt"))) test |= 1 << k;
                        if (!Voice.channel.isEmpty() && Files.isRegularFile(radar.resolve("quitar-voz.txt"))) { Voice.channel = ""; saveSounds(); }
                        if (Files.isRegularFile(radar.resolve("probar-voz.txt"))) spoken = radar;
                        if (data == null && Files.isRegularFile(radar.resolve("radares.bin"))) data = radar.resolve("radares.bin");
                    }
                }
            }
        } catch (DirectoryIteratorException gone) { throw gone.getCause(); }
        testing = test; voiceFolder = spoken; voice = spoken != null; state = info;
        if (data == null) { seen = ""; return; }
        String mark = data + "|" + Files.size(data) + "|" + Files.getLastModifiedTime(data);
        if (mark.equals(seen)) return;
        seen = mark;
        load(data);
    }

    private static void load(Path file) {
        try {
            byte[] bytes = read(file);
            RadarDb db = parse(bytes);
            Path old = HOME.resolve("radares.bin");
            if (Files.isRegularFile(old) && java.util.Arrays.equals(read(old), bytes)) { news = Text.of("uptodate"); return; }
            store("radares.bin", bytes);
            fresh = db; news = Text.of("updated");
        } catch (Exception | OutOfMemoryError bad) {
            news = Text.of("badfile"); System.err.println("[RADAR] radares.bin del USB rechazado: " + bad);
        }
    }
    private static RadarDb parse(byte[] bytes) throws IOException {
        RadarDb db = RadarDb.load(new ByteArrayInputStream(bytes));
        if (db.size() == 0) throw new IOException("sin radares");
        for (RadarDb.Radar r : db.radars) if (Math.abs(r.lat) > 90 || Math.abs(r.lon) > 180) throw new IOException("coordenadas no validas");
        return db;
    }
    private static byte[] read(Path file) throws IOException {
        if (Files.size(file) > MAX) throw new IOException("archivo demasiado grande");
        return Files.readAllBytes(file);
    }
    /** Se escribe aparte y se cambia de golpe: un corte de corriente deja el archivo anterior. */
    private static synchronized void store(String name, byte[] bytes) throws IOException {
        Files.createDirectories(HOME);
        Path target = HOME.resolve(name), temporary = HOME.resolve(name + ".new");
        try (FileOutputStream out = new FileOutputStream(temporary.toFile())) { out.write(bytes); out.getFD().sync(); }
        Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
    }
    /** Para saber por que HMI+ no ve un sonido: exige un dispositivo con particion (sda1, no sda). */
    private static String mount(Path part) {
        try {
            for (String line : new String(Files.readAllBytes(Paths.get(ROOT + "/proc/mounts")), StandardCharsets.ISO_8859_1).split("\n")) {
                String[] f = line.split(" ");
                if (f.length > 3 && (ROOT + f[1]).equals(part.toString())) {
                    String device = f[0].substring(f[0].lastIndexOf('/') + 1);
                    return device + " " + f[2] + (device.matches("sd[a-z]{1,2}[0-9]{1,2}") ? "" : " SIN PARTICION");
                }
            }
        } catch (IOException | RuntimeException unknown) { }
        return "montaje desconocido";
    }
    private Usb() {}
}
