package com.flickcalc.app;

final class Palette {
    final int background, number, function, accent, text, muted, accentText, onAccent, popup, danger;
    final boolean light;

    private Palette(boolean light, int background, int number, int function, int accent, int text,
                    int muted, int accentText, int onAccent, int popup, int danger) {
        this.light = light;
        this.background = background;
        this.number = number;
        this.function = function;
        this.accent = accent;
        this.text = text;
        this.muted = muted;
        this.accentText = accentText;
        this.onAccent = onAccent;
        this.popup = popup;
        this.danger = danger;
    }

    static final Palette LIGHT = new Palette(true, 0xFFFAFBFC, 0xFFECEFF3, 0xFFD6E6EC, 0xFF00798A,
            0xFF101418, 0xFF56636E, 0xFF00717F, 0xFFFFFFFF, 0xFFFFFFFF, 0xFFB3261E);
    static final Palette DARK = new Palette(false, 0xFF0C1118, 0xFF1C2530, 0xFF25404D, 0xFF12A9BC,
            0xFFF1F5F7, 0xFF93A3AE, 0xFF52D6E6, 0xFF041317, 0xFF2A3947, 0xFFFF9C94);
    static final Palette BLACK = new Palette(false, 0xFF000000, 0xFF141414, 0xFF1F2B30, 0xFF12A9BC,
            0xFFFFFFFF, 0xFF8C8C8C, 0xFF52D6E6, 0xFF041317, 0xFF262B2E, 0xFFFF9C94);
}
