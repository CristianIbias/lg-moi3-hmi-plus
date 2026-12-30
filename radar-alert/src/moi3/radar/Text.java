package moi3.radar;

import moi3.i18n.HmiLanguage;

/** Textos en el idioma del coche, con el mismo sistema que HMI+. Si no hay traduccion, en ingles. */
public final class Text {
    public static String of(String key) {
        try { return HmiLanguage.text("radar-alert", key); } catch (LinkageError absent) { return key; }
    }
    public static String of(String key, String value) { return of(key).replace("{0}", value); }
    private Text() {}
}
