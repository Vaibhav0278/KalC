package com.flickcalc.app;

import java.math.BigDecimal;

/** Expression tree. */
final class Node {
    final String op;
    final Node[] a;
    final BigDecimal value;   // only for "num"

    Node(String op, Node... a) {
        this.op = op;
        this.a = a;
        this.value = null;
    }

    private Node(BigDecimal value) {
        this.op = "num";
        this.a = new Node[0];
        this.value = value;
    }

    static Node num(BigDecimal v) { return new Node(v); }
    static Node num(long v) { return new Node(BigDecimal.valueOf(v)); }
    static final Node X = new Node("x");

    boolean is(String o) { return op.equals(o); }

    boolean isNum(long v) {
        return value != null && value.compareTo(BigDecimal.valueOf(v)) == 0;
    }

    /** Whether x appears outside anything that binds it. */
    boolean freeX() {
        if (op.equals("x")) return true;
        if (op.equals("Σ") || op.equals("Π") || (op.equals("d/dx") && a.length == 2)
                || (op.equals("∫") && a.length == 3)) {
            for (int i = 1; i < a.length; i++) if (a[i].freeX()) return true;
            return false;
        }
        for (Node n : a) if (n.freeX()) return true;
        return false;
    }
}
