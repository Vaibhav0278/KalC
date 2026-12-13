package com.flickcalc.app;

/** A result that is still in terms of x. */
public final class Formula {
    final Node node;
    private final String text;

    Formula(Node node, String text) {
        this.node = node;
        this.text = text;
    }

    @Override public String toString() { return text; }
}
