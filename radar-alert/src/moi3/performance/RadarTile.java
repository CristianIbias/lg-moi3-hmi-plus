package moi3.performance;

import de.vw.mib.graphics.Color;
import de.vw.mib.graphics.font.FontAttribs;
import de.vw.mib.graphics.image.Image;
import de.vw.mib.widgets.StaticImage;
import de.vw.mib.widgets.TextArea;
import de.vw.mib.widgets.models.ViewModel;
import de.vw.mib.widgets.models.WidgetModel;
import de.vw.mib.widgets.params.TextAreaParams;
import de.vw.mib.widgets.ui.TextAreaUI;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collection;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import moi3.radar.Alert;
import moi3.radar.Text;

/**
 * Anade una segunda pagina "Radares" al mosaico HMI Monitor, que conserva la suya. La pagina se crea con el tipo
 * Signal Scope de HMI+ y se dibuja encima; el mosaico Signal Scope no se toca. Sigue el mismo metodo que TileTheme/ThemePanel de HMI+
 * (Copyright (c) 2026 jilleb, https://github.com/jilleb/lg-moi3-hmi-plus) y no cambia ningun archivo suyo.
 * Todo ocurre en el hilo de la interfaz.
 */
public final class RadarTile {
    private static final int BOX = 440, LABELS = 6;
    private static final String APP = "SEAT-FactoryHmiMonitorTile_";
    private static final Map<PerformancePage.PerformanceItem, RadarTile> panels = new IdentityHashMap<>();
    private static final int PAGE = PerformancePage.SIGNAL_SCOPE;
    private static final Map<Object, Boolean> rebuilt = new java.util.WeakHashMap<>();
    private static Field handlerField, itemsField;
    private static boolean pageAdded;
    /** Un fallo suelto (la pantalla despertando, un mosaico a medio crear) no apaga nada: se reintenta y solo se deja ese mosaico. */
    private static final int TRIES = 10;
    private static final Map<Object, Boolean> given = new java.util.WeakHashMap<>();
    private static int pause, setupFailures;
    private int failures;
    private static String state = "no colocado";

    private final PerformancePage.PerformanceItem item;
    private final WidgetModel[] classic;
    private final StaticImage canvas;
    private final ThemeCanvas ui = new ThemeCanvas();
    private final TextArea[] texts = new TextArea[LABELS];
    private final ThemeScene scene = new ThemeScene();
    private final float[] fit = new float[4];
    private String shown = "";

    public static String state() { return state; }
    /** Hay una pagina Radares dibujada y a la vista. */
    public static boolean visible() {
        if (pause > 0) return false;
        for (RadarTile panel : panels.values())
            if (panel.failures == 0 && panel.item.painted >= 0 && PerformancePage.hierarchyVisible(panel.item)) return true;
        return false;
    }

    /** Nunca lanza: si algo falla, la pagina deja de dibujarse y el pitido sigue funcionando. */
    public static void show(Alert alert, String idle, String date) { show(alert, idle, date, -1, 0, ""); }
    /** speed < 0: sin velocidad, se dibuja la carretera. limit 0: sin senal. */
    public static void show(Alert alert, String idle, String date, int speed, int limit, String unit) {
        if (pause > 0) { pause--; return; }
        try {
            if (!pageAdded) { addPage(); pageAdded = true; }
            List<PerformancePage.PerformanceItem> live = items();
            panels.keySet().retainAll(live);
            int ready = 0;
            for (PerformancePage.PerformanceItem item : live) {
                if (given.containsKey(item)) continue;
                RadarTile panel = panels.get(item);
                // Igual que los temas: solo se amplia una pagina que ya se ha llegado a pintar.
                if (panel == null) {
                    if (item.painted < 0 || item.isLoading()) continue;
                    try { panel = new RadarTile(item); panels.put(item, panel); panel.attach(); }
                    catch (Exception | LinkageError failure) { panels.remove(item); giveUp(item, panel, failure); continue; }
                }
                try { panel.refresh(alert, idle, date, speed, limit, unit); panel.failures = 0; ready++; }
                catch (Exception | LinkageError failure) {
                    panel.shown = "";
                    if (++panel.failures == 1) System.err.println("[RADAR] Mosaico: se reintenta tras " + failure);
                    if (panel.failures >= TRIES) { panels.remove(item); giveUp(item, panel, failure); }
                }
            }
            setupFailures = 0;
            if (ready > 0) state = "OK"; else if (live.isEmpty()) state = "no colocado"; else if (!state.startsWith("error")) state = "esperando";
        } catch (Exception | LinkageError failure) {
            // Fallo general: se espera cada vez mas, hasta un maximo de cinco minutos, y se vuelve a intentar.
            state = "error " + failure; pause = Math.min(300, 5 << Math.min(6, setupFailures++));
            System.err.println("[RADAR] Mosaico en pausa " + pause + " s: " + failure);
        }
    }
    private static void giveUp(Object item, RadarTile panel, Throwable failure) {
        given.put(item, true); state = "error " + failure;
        System.err.println("[RADAR] Mosaico desactivado: " + failure);
        if (panel != null) panel.restore();
    }

    /** Las paginas de cada mosaico se leen al crearlo: basta con ampliar la lista del Monitor HMI antes. */
    private static void addPage() throws ReflectiveOperationException {
        TilePageVisibility.owns(0);   // los ajustes de HMI+ se quedan con su lista original
        NativeTileSpec spec = NativeTileSpec.forLabel("HmiMonitor");
        if (spec.count() != 1 || spec.kind(0) != PerformancePage.HMI_MONITOR) throw new IllegalStateException("Monitor HMI distinto del esperado");
        field(NativeTileSpec.class, "pages").set(spec, new int[]{PerformancePage.HMI_MONITOR, PAGE});
        if (spec.count() != 2) throw new IllegalStateException("No se pudo anadir la pagina");
    }

    /** Un mosaico creado antes que el modulo solo tiene una pagina: se rehace una vez con la recuperacion de HMI+. */
    private static void rebuildIfOld(NativePerformanceGate gate, Object handler) throws ReflectiveOperationException {
        if (rebuilt.containsKey(gate)) return;
        int[] available = (int[])field(handler.getClass(), "availablePages").get(handler);
        if (available == null || !field(handler.getClass(), "active").getBoolean(handler)) return;
        rebuilt.put(gate, true);
        if (available.length > 1 || !field(NativePerformanceGate.class, "granted").getBoolean(gate)) return;
        field(NativePerformanceGate.class, "recoveryAttempted").setBoolean(gate, false);
        field(NativePerformanceGate.class, "entryFailed").setBoolean(gate, true);
        System.err.println("[RADAR] Monitor HMI: se rehace para anadir la segunda pagina");
    }
    private static Field field(Class<?> type, String name) throws ReflectiveOperationException {
        Field f = type.getDeclaredField(name); f.setAccessible(true); return f;
    }

    private static List<PerformancePage.PerformanceItem> items() throws ReflectiveOperationException {
        List<PerformancePage.PerformanceItem> result = new ArrayList<>();
        for (Map.Entry<String, NativePerformanceGate> entry : NativePerformance.gates.entrySet()) {
            if (!entry.getKey().startsWith(APP)) continue;
            if (handlerField == null) { handlerField = NativePerformanceGate.class.getDeclaredField("handler"); handlerField.setAccessible(true); }
            Object handler = handlerField.get(entry.getValue());
            if (handler == null) continue;
            rebuildIfOld(entry.getValue(), handler);
            if (itemsField == null) { itemsField = handler.getClass().getDeclaredField("items"); itemsField.setAccessible(true); }
            for (Object item : (Collection<?>)itemsField.get(handler)) {
                PerformancePage.PerformanceItem page = (PerformancePage.PerformanceItem)item;
                if (page.kind == PAGE) result.add(page);
            }
        }
        return result;
    }

    private RadarTile(PerformancePage.PerformanceItem item) {
        this.item = item;
        classic = item.content.getChildren();
        canvas = ClusterPixelControl.image("Radar_Canvas", new Image(), Color.WHITE, item.themeX, 0, item.themeWidth, ThemeFit.DESIGN_HEIGHT);
        canvas.setUI(ui);
        for (int i = 0; i < LABELS; i++) {
            TextAreaParams p = FactoryTextStyles.copy(item.themeStyles.unit);
            p.x = item.themeX; p.y = 0; p.width = BOX; p.height = 40; p.text = "";
            p.font = new FontAttribs(ThemeScene.FONT, 20, 0);
            p.alignmentHorizontal = 0; p.alignmentVertical = 1; p.baselineOffset = 0;
            p.shorten = false; p.visible = false;
            texts[i] = new TextArea();
            texts[i].init(p, "Radar_Text_" + i, 0);
            texts[i].setUI(new TextAreaUI());
        }
    }

    private void attach() {
        WidgetModel[] all = java.util.Arrays.copyOf(classic, classic.length + 1 + LABELS);
        all[classic.length] = canvas;
        System.arraycopy(texts, 0, all, classic.length + 1, LABELS);
        item.content.setChildren(all);
        ViewModel view = item.content.getView();
        if (view == null) return;
        boolean activated = view.is_activated();
        for (int i = classic.length; i < all.length; i++) {
            all[i].init(view);
            if (activated) all[i].activate();
        }
    }

    private void refresh(Alert alert, String idle, String date, int speed, int limit, String unit) {
        if (ui.failed()) throw new IllegalStateException("lienzo no disponible");
        for (WidgetModel widget : classic) if (widget.is_visible()) widget.set_visible(false);
        String title = Text.of("title");
        if (item.title != null && !title.equals(item.title.get_text())) item.title.set_text(title);
        int w = item.get_width() > 0 ? item.get_width() : item.themeWidth, h = item.get_height() > 0 ? item.get_height() : ThemeFit.DESIGN_HEIGHT;
        int top = item.title == null ? 0 : DialLayout.topBelowTitle(item.title.get_y(), item.title.get_height(), item.title.get_lineSpacing());
        String key = RadarScene.key(alert, idle, date, speed, limit, unit) + "|" + w + "|" + h + "|" + top + "|" + item.pageDots;
        if (key.equals(shown)) return;
        RadarScene.build(scene, alert, idle, date, speed, limit, unit, w);
        ThemeFit.compute(w, h, top, item.themeDisplay, false, ThemeData.MONITOR, item.pageDots, fit);
        scene.transform(fit[0], fit[1], fit[2], fit[3]);
        if (!scene.finite() || !scene.within(w, h, 40f) || scene.labelCount > LABELS) throw new IllegalStateException("dibujo fuera del mosaico");
        if (canvas.get_width() != w) canvas.set_width(w);
        if (canvas.get_height() != h) canvas.set_height(h);
        ui.publish(scene);
        canvas.repaint();
        int origin = canvas.get_x();
        for (int i = 0; i < LABELS; i++) {
            TextArea text = texts[i];
            if (i >= scene.labelCount) { if (text.is_visible()) text.set_visible(false); continue; }
            ThemeScene.Label label = scene.labels[i];
            int height = ThemeScene.lineHeight(label.size);
            float left = label.align == ThemeScene.CENTER ? label.x - BOX / 2f : label.x;
            text.set_text(label.text);
            text.set_font(new FontAttribs(ThemeScene.FONT, label.size, 0));
            text.set_height(height);
            text.set_colorForeground(new Color(label.argb));
            text.set_alignmentHorizontal(label.align);
            text.set_x(origin + Math.round(left));
            text.set_y(Math.round(ThemeScene.lineCenter(label.base, label.size) - height / 2f));
            if (!text.is_visible()) text.set_visible(true);
        }
        item.repaint();
        shown = key;
    }

    private void restore() {
        try {
            canvas.set_visible(false);
            for (TextArea text : texts) text.set_visible(false);
            for (WidgetModel widget : classic) widget.set_visible(true);
            if (item.title != null) item.title.set_text(TilePageVisibility.pageTitle(PAGE));
        } catch (RuntimeException | LinkageError ignored) { }
    }
}
