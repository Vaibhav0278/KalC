package com.flickcalc.app;

/** One key: what a tap does and what each flick direction does. */
final class Key {
    static final int NUMBER = 0, FUNCTION = 1, ACCENT = 2;

    final int style;
    /** Indexed by Flick direction; null means nothing assigned. */
    final String[] labels = new String[5];
    final String[] tokens = new String[5];

    private Key(int style, String label, String token) {
        this.style = style;
        labels[Flick.CENTER] = label;
        tokens[Flick.CENTER] = token;
    }

    static Key num(String label) { return new Key(NUMBER, label, label); }
    static Key fn(String label, String token) { return new Key(FUNCTION, label, token); }
    static Key accent(String label, String token) { return new Key(ACCENT, label, token); }

    Key up(String label, String token) { return flick(Flick.UP, label, token); }
    Key left(String label, String token) { return flick(Flick.LEFT, label, token); }
    Key right(String label, String token) { return flick(Flick.RIGHT, label, token); }

    private Key flick(int direction, String label, String token) {
        labels[direction] = label;
        tokens[direction] = token;
        return this;
    }

    boolean hasFlicks() {
        return tokens[1] != null || tokens[2] != null || tokens[3] != null || tokens[4] != null;
    }
}
