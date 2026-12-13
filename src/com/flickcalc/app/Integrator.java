package com.flickcalc.app;

import static com.flickcalc.app.Symbolic.add;
import static com.flickcalc.app.Symbolic.div;
import static com.flickcalc.app.Symbolic.fn;
import static com.flickcalc.app.Symbolic.mul;
import static com.flickcalc.app.Symbolic.n;
import static com.flickcalc.app.Symbolic.neg;
import static com.flickcalc.app.Symbolic.pow;
import static com.flickcalc.app.Symbolic.sub;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * Rule based antiderivatives: table, substitution, by parts and simple rational functions.
 * Every answer is differentiated and compared with the integrand before it is shown.
 */
final class Integrator {
    private static final String NONE = "No formula found. Add limits: \u222b(f, from, to)";
    private static final double[] SAMPLES = {0.31, 0.77, 1.37, 2.21, -0.43, -1.71, 0.113, 3.9};

    private final Engine.Env env;

    private Integrator(Engine.Env env) { this.env = env; }

    static Node antiderivative(Node f, Engine.Env env) {
        Node simple = Symbolic.simplify(f);
        Node result = new Integrator(env).integrate(simple, 0);
        if (result == null) throw new CalcException(NONE);
        result = Symbolic.simplify(result);
        if (!checks(result, simple, env)) throw new CalcException(NONE);
        return result;
    }

    private static boolean uses(Node n, String op) {
        if (n.is(op)) return true;
        for (Node k : n.a) if (uses(k, op)) return true;
        return false;
    }

    private static boolean checks(Node result, Node f, Engine.Env env) {
        Node back = Symbolic.derivative(result);
        boolean degrees = env.degrees;
        env.degrees = false;
        int good = 0;
        try {
            for (double x : SAMPLES) {
                Num want, got;
                try {
                    Num at = Num.of(new BigDecimal(String.valueOf(x)));
                    want = Engine.at(f, at, env);
                    got = Engine.at(back, at, env);
                } catch (CalcException outsideDomain) {
                    continue;
                }
                if ((!want.isReal() || !got.isReal()) && !uses(f, "i")) continue;
                if (want.subtract(got).size() > 1e-8 * (1 + want.size())) return false;
                good++;
            }
        } finally {
            env.degrees = degrees;
        }
        return good >= 2;
    }

    private static Node d(Node u) { return Symbolic.derivative(u); }

    /** The slope of u if u is a*x+b, otherwise null. */
    private static Node slope(Node u) {
        Node a = d(u);
        return a.freeX() || Symbolic.isZero(a) ? null : a;
    }

    private Node integrate(Node f, int depth) {
        if (depth > 7) return null;
        env.tick(65);
        if (!f.freeX()) return mul(f, Node.X);
        if (f.is("+") || f.is("-")) {
            Node a = integrate(f.a[0], depth + 1), b = integrate(f.a[1], depth + 1);
            return a == null || b == null ? null : f.is("+") ? add(a, b) : sub(a, b);
        }
        if (f.is("neg")) {
            Node a = integrate(f.a[0], depth + 1);
            return a == null ? null : neg(a);
        }
        Symbolic.Term t = Symbolic.term(f);
        Node constant = t.coef.node();
        List<Symbolic.Factor> vary = new ArrayList<>();
        for (Symbolic.Factor k : t.factors) {
            if (k.base.freeX()) vary.add(k);
            else constant = mul(constant, pow(k.base, k.exp.node()));
        }
        Node result = null;
        try {
            if (vary.isEmpty()) result = Node.X;
            if (result == null && vary.size() == 1) result = table(vary.get(0).base, vary.get(0).exp, depth);
            if (result == null) result = substitute(vary, depth);
            if (result == null) result = rationalFunction(vary, depth);
            if (result == null) result = byParts(vary, depth);
            if (result == null) result = expanded(vary, depth);
        } catch (CalcException e) {
            if (e.getMessage().startsWith("Takes")) throw e;
            return null;
        }
        return result == null ? null : mul(constant, result);
    }

    private static Node product(List<Symbolic.Factor> list, int skip) {
        Node p = n(1);
        for (int i = 0; i < list.size(); i++) {
            if (i != skip) p = mul(p, pow(list.get(i).base, list.get(i).exp.node()));
        }
        return Symbolic.simplify(p);
    }

    /** The integral of base^k where base is a standard shape. */
    private Node table(Node b, Rational k, int depth) {
        Rational half = Rational.of(1).divide(Rational.of(2));
        Node x = Node.X;
        Node a = slope(b);
        if (a != null) {
            if (k.is(-1)) return div(fn("ln", fn("abs", b)), a);
            Node up = k.add(Rational.ONE).node();
            return div(pow(b, up), mul(a, up));
        }
        if (b.is("^") && !b.a[0].freeX()) {
            a = slope(b.a[1]);
            if (a == null || !k.isWhole()) return null;
            Node whole = div(pow(b, k.node()), mul(k.node(), a));
            return b.a[0].is("e") ? whole : div(whole, fn("ln", b.a[0]));
        }
        if (b.is("\u221a")) return table(b.a[0], k.multiply(half), depth);
        if (b.a.length == 1 && (a = slope(b.a[0])) != null) {
            Node u = b.a[0];
            Node two = mul(n(2), u), usq = pow(u, n(2));
            if (k.is(1)) {
                switch (b.op) {
                    case "sin": return div(neg(fn("cos", u)), a);
                    case "cos": return div(fn("sin", u), a);
                    case "tan": return div(neg(fn("ln", fn("abs", fn("cos", u)))), a);
                    case "sinh": return div(fn("cosh", u), a);
                    case "cosh": return div(fn("sinh", u), a);
                    case "tanh": return div(fn("ln", fn("cosh", u)), a);
                    case "ln": return div(sub(mul(u, b), u), a);
                    case "log": case "log2":
                        return div(sub(mul(u, fn("ln", u)), u), mul(a, fn("ln", n(b.is("log") ? 10 : 2))));
                    case "\u221b": return div(mul(mul(n(3), u), b), mul(n(4), a));
                    case "asin": return div(add(mul(u, b), fn("\u221a", sub(n(1), usq))), a);
                    case "acos": return div(sub(mul(u, b), fn("\u221a", sub(n(1), usq))), a);
                    case "atan": return div(sub(mul(u, b), div(fn("ln", add(n(1), usq)), n(2))), a);
                    case "asinh": return div(sub(mul(u, b), fn("\u221a", add(usq, n(1)))), a);
                    case "acosh": return div(sub(mul(u, b), fn("\u221a", sub(usq, n(1)))), a);
                    case "atanh": return div(add(mul(u, b), div(fn("ln", sub(n(1), usq)), n(2))), a);
                    default: return null;
                }
            }
            Node halfX = div(x, n(2)), quarter = div(fn("sin", two), mul(n(4), a));
            Node quarterH = div(fn("sinh", two), mul(n(4), a));
            if (k.is(2)) {
                switch (b.op) {
                    case "sin": return sub(halfX, quarter);
                    case "cos": return add(halfX, quarter);
                    case "tan": return sub(div(b, a), x);
                    case "sinh": return sub(quarterH, halfX);
                    case "cosh": return add(quarterH, halfX);
                    case "tanh": return sub(x, div(b, a));
                    case "ln":
                        return div(add(sub(mul(u, pow(b, n(2))), mul(two, b)), two), a);
                    default: return null;
                }
            }
            if (k.is(3) && b.is("sin")) {
                return add(div(neg(fn("cos", u)), a), div(pow(fn("cos", u), n(3)), mul(n(3), a)));
            }
            if (k.is(3) && b.is("cos")) {
                return sub(div(fn("sin", u), a), div(pow(fn("sin", u), n(3)), mul(n(3), a)));
            }
            if (k.is(-2)) {
                if (b.is("cos")) return div(fn("tan", u), a);
                if (b.is("sin")) return div(neg(fn("cos", u)), mul(a, b));
                if (b.is("cosh")) return div(fn("tanh", u), a);
            }
            if (k.is(-1)) {
                if (b.is("tan")) return div(fn("ln", fn("abs", fn("sin", u))), a);
                if (b.is("sin")) return div(fn("ln", fn("abs", fn("tan", div(u, n(2))))), a);
                if (b.is("cos")) {
                    return div(fn("ln", fn("abs", div(add(n(1), fn("sin", u)), b))), a);
                }
            }
            return null;
        }
        return quadratic(b, k);
    }

    private Double numeric(Node n) {
        try {
            Num v = Engine.scalar(n, env);
            return v.isReal() ? v.dre() : null;
        } catch (CalcException e) {
            return null;
        }
    }

    /** 1/(q) and 1/sqrt(q) for quadratic q. */
    private Node quadratic(Node q, Rational k) {
        Node first = d(q);
        Node second = d(first);
        if (second.freeX() || Symbolic.isZero(second)) return null;
        Node A = Symbolic.simplify(div(second, n(2)));
        Node B = Symbolic.simplify(at0(first));
        Node C = Symbolic.simplify(at0(q));
        Node disc = Symbolic.simplify(sub(pow(B, n(2)), mul(n(4), mul(A, C))));
        Double sign = numeric(disc), lead = numeric(A);
        if (sign == null || lead == null) return null;
        Node linear = first;   // 2Ax + B
        if (k.is(-1)) {
            if (sign < 0) {
                Node root = fn("\u221a", Symbolic.simplify(neg(disc)));
                return mul(div(n(2), root), fn("atan", div(linear, root)));
            }
            if (sign > 0) {
                Node root = fn("\u221a", disc);
                return div(fn("ln", fn("abs", div(sub(linear, root), add(linear, root)))), root);
            }
            return div(n(-2), linear);
        }
        if (k.n.intValue() == -1 && k.d.intValue() == 2) {
            if (lead < 0 && sign > 0) {
                return div(fn("asin", div(neg(linear), fn("\u221a", disc))),
                        fn("\u221a", Symbolic.simplify(neg(A))));
            }
            if (lead > 0) {
                Node rootA = fn("\u221a", A);
                return div(fn("ln", fn("abs", add(mul(mul(n(2), rootA), fn("\u221a", q)), linear))), rootA);
            }
        }
        return null;
    }

    private static Node replaceX(Node f, Node with) {
        if (f.is("x")) return with;
        if (f.a.length == 0) return f;
        Node[] kids = new Node[f.a.length];
        for (int i = 0; i < kids.length; i++) kids[i] = replaceX(f.a[i], with);
        return new Node(f.op, kids);
    }

    private static Node at0(Node f) { return replaceX(f, n(0)); }

    /** f(g(x)) * g'(x). */
    private Node substitute(List<Symbolic.Factor> vary, int depth) {
        for (int i = 0; i < vary.size(); i++) {
            Node b = vary.get(i).base;
            Rational k = vary.get(i).exp;
            Node rest = product(vary, i);

            // The factor itself is g.
            Node ratio = Symbolic.simplify(div(rest, d(b)));
            if (!ratio.freeX()) {
                if (k.is(-1)) return mul(ratio, fn("ln", fn("abs", b)));
                Node up = k.add(Rational.ONE).node();
                return mul(ratio, div(pow(b, up), up));
            }

            // Something inside the factor is g.
            Node inner = null, outer = null;
            if (b.is("^") && !b.a[0].freeX()) {
                inner = b.a[1];
                outer = pow(b.a[0], Node.X);
            } else if (b.a.length == 1) {
                inner = b.a[0];
                outer = fn(b.op, Node.X);
            }
            if (inner == null || slope(inner) != null) continue;
            ratio = Symbolic.simplify(div(rest, d(inner)));
            if (ratio.freeX()) continue;
            Node whole = table(outer, k, depth);
            if (whole != null) return mul(ratio, replaceX(whole, inner));
        }
        return null;
    }

    /** Coefficients of f as a polynomial in x, lowest first, or null. */
    private Rational[] polynomial(Node f) {
        // Repeated differentiation of anything else grows very fast.
        if (!shapedLikePolynomial(f)) return null;
        List<Rational> list = new ArrayList<>();
        Node current = f;
        Rational factorial = Rational.ONE;
        for (int i = 0; i <= 10; i++) {
            env.tick(10);
            if (i > 0) factorial = factorial.multiply(Rational.of(i));
            Rational v = Symbolic.rational(Symbolic.simplify(at0(current)));
            if (v == null) return null;
            list.add(v.divide(factorial));
            current = d(current);
            if (Symbolic.isZero(current)) return list.toArray(new Rational[0]);
        }
        return null;
    }

    private static boolean shapedLikePolynomial(Node f) {
        if (!f.freeX() || f.is("x")) return true;
        switch (f.op) {
            case "+": case "-": case "*":
                return shapedLikePolynomial(f.a[0]) && shapedLikePolynomial(f.a[1]);
            case "neg": case "pct": return shapedLikePolynomial(f.a[0]);
            case "/": return !f.a[1].freeX() && shapedLikePolynomial(f.a[0]);
            case "^": {
                Rational k = Symbolic.rational(f.a[1]);
                return k != null && k.isWhole() && k.signum() >= 0 && shapedLikePolynomial(f.a[0]);
            }
            default: return false;
        }
    }

    private static Node fromCoefficients(Rational[] c) {
        Node p = n(0);
        for (int i = c.length - 1; i >= 0; i--) {
            if (c[i].signum() != 0) p = add(p, mul(c[i].node(), pow(Node.X, n(i))));
        }
        return p;
    }

    /** polynomial over a linear or quadratic polynomial. */
    private Node rationalFunction(List<Symbolic.Factor> vary, int depth) {
        Node bottom = null;
        List<Symbolic.Factor> top = new ArrayList<>();
        for (Symbolic.Factor k : vary) {
            if (k.exp.is(-1) && bottom == null) bottom = k.base;
            else if (k.exp.isWhole() && k.exp.signum() > 0) top.add(k);
            else return null;
        }
        if (bottom == null) return null;
        Rational[] q = polynomial(bottom), p = polynomial(product(top, -1));
        if (p == null || q == null || q.length < 2 || q.length > 3) return null;
        int degree = q.length - 1;
        Rational[] rest = p.clone();
        Rational[] quotient = new Rational[Math.max(1, p.length - degree)];
        for (int i = 0; i < quotient.length; i++) quotient[i] = Rational.ZERO;
        for (int i = p.length - 1; i >= degree; i--) {
            Rational m = rest[i].divide(q[degree]);
            quotient[i - degree] = m;
            for (int j = 0; j <= degree; j++) rest[i - degree + j] = rest[i - degree + j].subtract(m.multiply(q[j]));
        }
        Node result = integrate(Symbolic.simplify(fromCoefficients(quotient)), depth + 1);
        Rational r0 = rest[0], r1 = degree == 2 && rest.length > 1 ? rest[1] : Rational.ZERO;
        Node log = fn("ln", fn("abs", bottom));
        if (degree == 1) return add(result, mul(r0.divide(q[1]).node(), log));
        // r1 x + r0 = m (2Ax + B) + c
        Rational m = r1.divide(q[2].multiply(Rational.of(2)));
        Rational c = r0.subtract(m.multiply(q[1]));
        if (m.signum() != 0) result = add(result, mul(m.node(), log));
        if (c.signum() != 0) {
            Node other = quadratic(bottom, Rational.MINUS_ONE);
            if (other == null) return null;
            result = add(result, mul(c.node(), other));
        }
        return result;
    }

    private static boolean isExponential(Node b) {
        return b.is("^") && !b.a[0].freeX() && slope(b.a[1]) != null;
    }

    private static boolean isWave(Node b) {
        return (b.is("sin") || b.is("cos")) && slope(b.a[0]) != null;
    }

    private Node byParts(List<Symbolic.Factor> vary, int depth) {
        // e^(ax) sin(cx) and friends have their own closed form.
        if (vary.size() == 2) {
            for (int i = 0; i < 2; i++) {
                Symbolic.Factor p = vary.get(i), w = vary.get(1 - i);
                if (p.exp.is(1) && w.exp.is(1) && isExponential(p.base) && p.base.a[0].is("e")
                        && isWave(w.base)) {
                    Node a = slope(p.base.a[1]), c = slope(w.base.a[0]), v = w.base.a[0];
                    Node mix = w.base.is("sin")
                            ? sub(mul(a, fn("sin", v)), mul(c, fn("cos", v)))
                            : add(mul(a, fn("cos", v)), mul(c, fn("sin", v)));
                    return div(mul(p.base, mix), add(pow(a, n(2)), pow(c, n(2))));
                }
            }
        }
        // One special factor; everything else is the polynomial (or power of x).
        for (int i = 0; i < vary.size(); i++) {
            Node b = vary.get(i).base;
            Rational k = vary.get(i).exp;
            boolean repeatable = k.is(1) && (isExponential(b) || isWave(b)
                    || ((b.is("sinh") || b.is("cosh")) && slope(b.a[0]) != null));
            boolean logarithm = b.is("ln") && b.a[0].is("x") && k.isWhole() && k.signum() > 0;
            if (!repeatable && !logarithm) continue;
            Node rest = product(vary, i);
            if (repeatable) {
                if (polynomial(rest) == null) continue;
                Node total = n(0), part = rest, whole = b;
                for (int step = 0; step <= 10; step++) {
                    whole = integrate(Symbolic.simplify(whole), depth + 1);
                    if (whole == null) return null;
                    Node piece = mul(part, whole);
                    total = step % 2 == 0 ? add(total, piece) : sub(total, piece);
                    part = d(part);
                    if (Symbolic.isZero(part)) return total;
                }
                return null;
            }
            Node q = integrate(rest, depth + 1);
            if (q == null) continue;
            Node u = pow(b, k.node());
            Node remainder = integrate(Symbolic.simplify(mul(q, d(u))), depth + 1);
            if (remainder != null) return sub(mul(q, u), remainder);
        }
        return null;
    }

    /** Multiplies out brackets and tries term by term. */
    private Node expanded(List<Symbolic.Factor> vary, int depth) {
        List<Node> terms = new ArrayList<>();
        terms.add(n(1));
        boolean changed = false;
        for (Symbolic.Factor k : vary) {
            boolean bracket = (k.base.is("+") || k.base.is("-")) && k.exp.isWhole()
                    && k.exp.signum() > 0 && k.exp.n.intValue() <= 6;
            List<Node> parts = new ArrayList<>();
            int times = 1;
            if (bracket) {
                split(k.base, false, parts);
                times = k.exp.n.intValue();
                changed = true;
            } else {
                parts.add(pow(k.base, k.exp.node()));
            }
            for (int r = 0; r < times; r++) {
                List<Node> next = new ArrayList<>();
                for (Node a : terms) for (Node b : parts) next.add(mul(a, b));
                if (next.size() > 100) return null;
                terms = next;
            }
        }
        if (!changed) return null;
        Node sum = terms.get(0);
        for (int i = 1; i < terms.size(); i++) sum = add(sum, terms.get(i));
        Node tidy = Symbolic.simplify(sum);
        // A single product that did not get simpler would loop.
        if (!tidy.is("+") && !tidy.is("-") && !tidy.is("neg")) {
            if (Symbolic.term(tidy).factors.size() >= vary.size()) return null;
        }
        return integrate(tidy, depth + 1);
    }

    private static void split(Node n, boolean minus, List<Node> out) {
        if (n.is("+") || n.is("-")) {
            split(n.a[0], minus, out);
            split(n.a[1], n.is("-") != minus, out);
        } else {
            out.add(minus ? neg(n) : n);
        }
    }
}
