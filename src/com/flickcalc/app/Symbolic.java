package com.flickcalc.app;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/** Differentiation, tidying up and printing of formulas. */
final class Symbolic {
    private Symbolic() {}

    /** base^exp inside a product. */
    static final class Factor {
        final Node base;
        Rational exp;
        final String key;

        Factor(Node base, Rational exp) {
            this.base = base;
            this.exp = exp;
            this.key = print(base);
        }
    }

    /** coefficient times a list of factors. */
    static final class Term {
        Rational coef = Rational.ONE;
        final List<Factor> factors = new ArrayList<>();
        private int visits;

        void times(Node base, Rational exp) {
            Factor f = new Factor(base, exp);
            for (int i = 0; i < factors.size(); i++) {
                if (factors.get(i).key.equals(f.key)) {
                    factors.get(i).exp = factors.get(i).exp.add(exp);
                    if (factors.get(i).exp.signum() == 0) factors.remove(i);
                    return;
                }
            }
            if (exp.signum() != 0) factors.add(f);
            if (factors.size() > 60) throw new CalcException("Formula too large");
        }

        String key() {
            List<String> parts = new ArrayList<>();
            for (Factor f : factors) parts.add(f.key + "#" + f.exp.n + "/" + f.exp.d);
            Collections.sort(parts);
            return parts.toString();
        }
    }

    // ------------------------------------------------------------- building

    static Node add(Node a, Node b) { return new Node("+", a, b); }
    static Node sub(Node a, Node b) { return new Node("-", a, b); }
    static Node mul(Node a, Node b) { return new Node("*", a, b); }
    static Node div(Node a, Node b) { return new Node("/", a, b); }
    static Node pow(Node a, Node b) { return new Node("^", a, b); }
    static Node neg(Node a) { return new Node("neg", a); }
    static Node fn(String name, Node a) { return new Node(name, a); }
    static Node n(long v) { return Node.num(v); }

    // ---------------------------------------------------------- simplifying

    /** The value of a purely numeric node, or null. */
    static Rational rational(Node n) {
        if (n.is("num")) return Rational.of(n.value);
        if (n.is("neg")) {
            Rational r = rational(n.a[0]);
            return r == null ? null : r.negate();
        }
        if (n.is("/")) {
            Rational a = rational(n.a[0]), b = rational(n.a[1]);
            return a == null || b == null || b.signum() == 0 ? null : a.divide(b);
        }
        return null;
    }

    static boolean isZero(Node n) {
        Rational r = rational(n);
        return r != null && r.signum() == 0;
    }

    static Node simplify(Node n) {
        switch (n.op) {
            case "num": return n.value.signum() < 0 ? neg(Node.num(n.value.negate())) : n;
            case "+": case "-": return sum(n);
            case "neg": case "*": case "/": case "^": return build(term(n));
            case "pct": return build(term(div(n.a[0], n(100))));
            default: break;
        }
        if (n.a.length == 0) return n;
        Node[] kids = new Node[n.a.length];
        for (int i = 0; i < kids.length; i++) kids[i] = simplify(n.a[i]);
        if (kids.length == 1) {
            Node u = kids[0];
            Rational r = rational(u);
            if (r != null && r.signum() == 0) {
                if (n.is("sin") || n.is("tan") || n.is("sinh") || n.is("atan") || n.is("asin")
                        || n.is("\u221a")) {
                    return n(0);
                }
                if (n.is("cos") || n.is("cosh")) return n(1);
            }
            if (r != null && r.is(1) && (n.is("ln") || n.is("log") || n.is("log2"))) return n(0);
            if (n.is("ln") && u.is("e")) return n(1);
            if (n.is("ln") && u.is("^") && u.a[0].is("e")) return u.a[1];
            if (n.is("\u221a") && r != null && r.isWhole() && r.signum() > 0) {
                long root = Math.round(Math.sqrt(r.n.doubleValue()));
                if (BigInteger.valueOf(root).pow(2).equals(r.n)) return n(root);
            }
        }
        return new Node(n.op, kids);
    }

    static Term term(Node n) {
        Term t = new Term();
        collect(t, n, Rational.ONE);
        return t;
    }

    private static void collect(Term t, Node n, Rational power) {
        if (++t.visits > 2000) throw new CalcException("Formula too large");
        boolean whole = power.isWhole() && power.n.bitLength() < 8;
        switch (n.op) {
            case "*":
                if (whole) {
                    collect(t, n.a[0], power);
                    collect(t, n.a[1], power);
                    return;
                }
                break;
            case "/":
                if (whole) {
                    collect(t, n.a[0], power);
                    collect(t, n.a[1], power.negate());
                    return;
                }
                break;
            case "neg":
                if (whole) {
                    if (power.n.testBit(0)) t.coef = t.coef.negate();
                    collect(t, n.a[0], power);
                    return;
                }
                break;
            case "num": {
                Rational r = Rational.of(n.value);
                if (r != null && whole) {
                    t.coef = t.coef.multiply(r.pow(power.n.intValue()));
                    return;
                }
                break;
            }
            case "^": {
                Node base = simplify(n.a[0]), exp = simplify(n.a[1]);
                Rational k = rational(exp);
                if (k != null && whole) {
                    Rational total = k.multiply(power);
                    boolean expands = base.is("*") || base.is("/") || base.is("neg") || base.is("num")
                            || base.is("^");
                    if (expands && k.isWhole() && total.n.bitLength() < 8) collect(t, base, total);
                    else t.times(base, total);
                    return;
                }
                t.times(pow(base, exp), power);
                return;
            }
            default: break;
        }
        // Not a product: tidy it, and look inside again if tidying made it one.
        Node s = n.is("*") || n.is("/") || n.is("neg") ? build(term(n)) : simplify(n);
        if (whole && (s.is("*") || s.is("/") || s.is("neg") || s.is("num") || s.is("^"))
                && !n.is("*") && !n.is("/") && !n.is("neg") && !n.is("num")) {
            collect(t, s, power);
        } else {
            t.times(s, power);
        }
    }

    private static int order(Factor f) {
        if (f.base.is("pi") || f.base.is("e") || f.base.is("num")) return 0;
        if (f.base.is("i")) return 1;
        if (f.base.is("x")) return 2;
        return 3;
    }

    static Node build(Term t) {
        if (t.coef.signum() == 0) return n(0);
        List<Factor> sorted = new ArrayList<>(t.factors);
        Collections.sort(sorted, new Comparator<Factor>() {
            @Override public int compare(Factor a, Factor b) { return order(a) - order(b); }
        });
        Node top = null, bottom = null;
        BigInteger cn = t.coef.n.abs();
        if (!cn.equals(BigInteger.ONE)) top = Node.num(new BigDecimal(cn));
        if (!t.coef.isWhole()) bottom = Node.num(new BigDecimal(t.coef.d));
        for (Factor f : sorted) {
            boolean below = f.exp.signum() < 0;
            Rational k = f.exp.abs();
            Node v = k.is(1) ? f.base : pow(f.base, k.node());
            if (below) bottom = bottom == null ? v : mul(bottom, v);
            else top = top == null ? v : mul(top, v);
        }
        if (top == null) top = n(1);
        Node result = bottom == null ? top : div(top, bottom);
        return t.coef.signum() < 0 ? neg(result) : result;
    }

    private static void addends(Node n, Rational sign, List<Term> out) {
        if (out.size() > 200) throw new CalcException("Formula too large");
        if (n.is("+") || n.is("-")) {
            addends(n.a[0], sign, out);
            addends(n.a[1], n.is("-") ? sign.negate() : sign, out);
            return;
        }
        if (n.is("neg")) {
            addends(n.a[0], sign.negate(), out);
            return;
        }
        Term t = term(n);
        t.coef = t.coef.multiply(sign);
        // A number times a bracket is multiplied out so like terms can meet.
        if (t.factors.size() == 1 && t.factors.get(0).exp.is(1)) {
            Node b = t.factors.get(0).base;
            if (b.is("+") || b.is("-")) {
                addends(b, t.coef, out);
                return;
            }
        }
        out.add(t);
    }

    private static Node sum(Node n) {
        List<Term> raw = new ArrayList<>(), merged = new ArrayList<>(), constants = new ArrayList<>();
        addends(n, Rational.ONE, raw);
        List<String> keys = new ArrayList<>();
        for (Term t : raw) {
            String key = t.key();
            int i = keys.indexOf(key);
            if (i < 0) {
                keys.add(key);
                merged.add(t);
            } else {
                merged.get(i).coef = merged.get(i).coef.add(t.coef);
            }
        }
        for (int i = merged.size() - 1; i >= 0; i--) {
            if (merged.get(i).coef.signum() == 0) merged.remove(i);
            else if (merged.get(i).factors.isEmpty()) constants.add(merged.remove(i));
        }
        merged.addAll(constants);
        Node result = null;
        for (Term t : merged) {
            if (result == null) {
                result = build(t);
            } else if (t.coef.signum() < 0) {
                t.coef = t.coef.negate();
                result = sub(result, build(t));
            } else {
                result = add(result, build(t));
            }
        }
        return result == null ? n(0) : result;
    }

    // ------------------------------------------------------- differentiation

    static Node derivative(Node n) {
        return simplify(diff(n, 0));
    }

    private static Node diff(Node f, int depth) {
        if (depth > 60) throw new CalcException("Formula too large");
        if (!f.freeX()) return n(0);
        if (f.is("x")) return n(1);
        Node u = f.a[0];
        Node du = f.is("\u222b") ? null : diff(u, depth + 1);
        switch (f.op) {
            case "+": return add(du, diff(f.a[1], depth + 1));
            case "-": return sub(du, diff(f.a[1], depth + 1));
            case "neg": return neg(du);
            case "*": return add(mul(du, f.a[1]), mul(u, diff(f.a[1], depth + 1)));
            case "/": {
                Node v = f.a[1];
                if (!v.freeX()) return div(du, v);
                Node dv = diff(v, depth + 1);
                if (!u.freeX()) return neg(div(mul(u, dv), pow(v, n(2))));
                return div(sub(mul(du, v), mul(u, dv)), pow(v, n(2)));
            }
            case "^": {
                Node v = f.a[1];
                if (!v.freeX()) return mul(mul(v, pow(u, sub(v, n(1)))), du);
                Node dv = diff(v, depth + 1);
                if (!u.freeX()) return mul(mul(f, fn("ln", u)), dv);
                return mul(f, add(mul(dv, fn("ln", u)), div(mul(v, du), u)));
            }
            case "pct": return div(du, n(100));
            case "sin": return mul(fn("cos", u), du);
            case "cos": return neg(mul(fn("sin", u), du));
            case "tan": return div(du, pow(fn("cos", u), n(2)));
            case "asin": return div(du, fn("\u221a", sub(n(1), pow(u, n(2)))));
            case "acos": return neg(div(du, fn("\u221a", sub(n(1), pow(u, n(2))))));
            case "atan": return div(du, add(n(1), pow(u, n(2))));
            case "sinh": return mul(fn("cosh", u), du);
            case "cosh": return mul(fn("sinh", u), du);
            case "tanh": return div(du, pow(fn("cosh", u), n(2)));
            case "asinh": return div(du, fn("\u221a", add(pow(u, n(2)), n(1))));
            case "acosh": return div(du, fn("\u221a", sub(pow(u, n(2)), n(1))));
            case "atanh": return div(du, sub(n(1), pow(u, n(2))));
            case "ln": return div(du, u);
            case "log": return div(du, mul(u, fn("ln", n(10))));
            case "log2": return div(du, mul(u, fn("ln", n(2))));
            case "\u221a": return div(du, mul(n(2), fn("\u221a", u)));
            case "\u221b": return div(du, mul(n(3), pow(fn("\u221b", u), n(2))));
            case "abs": return div(mul(u, du), fn("abs", u));
            case "d/dx":
                if (f.a.length == 1) return diff(du, depth + 1);
                break;
            case "\u222b":
                if (f.a.length == 1) return u;
                break;
            default: break;
        }
        throw new CalcException("Can't differentiate " + f.op);
    }

    // -------------------------------------------------------------- printing

    static String print(Node n) {
        String s = print(n, 0, 0);
        return s;
    }

    private static String wrap(String s, boolean needed) {
        return needed ? "(" + s + ")" : s;
    }

    /** level: 1 sum, 2 product or minus sign, 3 right hand side, 5 power base. */
    private static String print(Node n, int level, int depth) {
        if (depth > 120) throw new CalcException("Formula too large");
        int d = depth + 1;
        switch (n.op) {
            case "num": {
                String s = Num.format(n.value, 15).replace("-", "\u2212");
                return wrap(s, s.contains("E") ? level > 1 : s.startsWith("\u2212") && level > 2);
            }
            case "x": return "x";
            case "pi": return "\u03c0";
            case "e": return "e";
            case "i": return "i";
            case "inf": return "\u221e";
            case "ans": return "Ans";
            case "+": return wrap(print(n.a[0], 1, d) + "+" + print(n.a[1], 1, d), level > 1);
            case "-": return wrap(print(n.a[0], 1, d) + "\u2212" + print(n.a[1], 2, d), level > 1);
            case "neg": return wrap("\u2212" + print(n.a[0], 2, d), level > 2);
            case "*": {
                String a = print(n.a[0], 2, d), b = print(n.a[1], 3, d);
                boolean number = a.matches("[0-9.]+") || a.equals("\u03c0");
                boolean together = number && !Character.isDigit(b.charAt(0)) && b.charAt(0) != '.'
                        && b.charAt(0) != 'E';
                return wrap(a + (together ? "" : "\u00d7") + b, level > 2);
            }
            case "/": return wrap(print(n.a[0], 2, d) + "\u00f7" + print(n.a[1], 3, d), level > 2);
            case "^": {
                Node k = n.a[1];
                String exp = print(k, 0, d);
                boolean simple = k.is("x") || k.is("pi") || (k.is("num") && k.value.signum() >= 0);
                return wrap(print(n.a[0], 5, d) + "^" + wrap(exp, !simple), level > 4);
            }
            case "pct": return print(n.a[0], 5, d) + "%";
            case "!": return print(n.a[0], 5, d) + "!";
            case "mod": case "\u2220":
                return "(" + print(n.a[0], 3, d) + n.op + print(n.a[1], 3, d) + ")";
            default: break;
        }
        StringBuilder s = new StringBuilder(n.op).append('(');
        for (int i = 0; i < n.a.length; i++) {
            if (i > 0) s.append(',');
            s.append(print(n.a[i], 0, d));
        }
        return s.append(')').toString();
    }
}
