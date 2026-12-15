// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Vaibhav0278
package com.flickcalc.app;

import java.math.BigDecimal;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * KalC's parser in front, libqalculate behind. KalC's syntax tree is written out in
 * libqalculate's syntax, and the answer is read back into KalC's own types.
 *
 * libqalculate answers many things it did not understand, so this class is strict: input that
 * KalC's parser rejects never reaches it, any warning counts as a failure, and an answer of the
 * wrong kind (a formula where a number was due) is rejected.
 *
 * It lives in KalC's package to reach the parser. It is written in Java so that it can be tested
 * without the Android tools.
 */
public final class QalcBackend {

    /** The connection to libqalculate. */
    public interface Solver {
        /** Returns { status ("0" is success), result, messages }. */
        String[] solve(String expression, boolean exact);
    }

    /** A formula in x, as libqalculate wrote it. */
    public static final class Symbols {
        public final String text;
        Symbols(String text) { this.text = text; }
        @Override public String toString() { return text; }
    }

    private static final class Piece {
        final String q;
        final boolean matrix;
        Piece(String q, boolean matrix) {
            this.q = q;
            this.matrix = matrix;
        }
    }

    private static final class Scope {
        final boolean degrees;
        /** The variable that x currently stands for, or null. */
        final String var;
        final int depth;
        /** True while x is a symbol, not a value: in formulas. */
        final boolean symbolic;
        Scope(boolean degrees, String var, int depth, boolean symbolic) {
            this.degrees = degrees;
            this.var = var;
            this.depth = depth;
            this.symbolic = symbolic;
        }
    }

    /**
     * Each nested Σ, Π, ∫ and d/dx needs a name of its own: given the same one, libqalculate
     * lets the outer variable replace the inner one and returns a wrong number.
     */
    private static final String[] VARIABLES = {"x", "y", "z"};

    private static final BigDecimal TURNS = BigDecimal.valueOf(36000);

    private final Solver solver;
    private final Engine.Env env;

    private QalcBackend(Engine.Env env, Solver solver) {
        this.env = env;
        this.solver = solver;
    }

    /** Returns a Num, a Matrix or {@link Symbols}, or throws CalcException. */
    public static Object evaluate(String text, Engine.Env env, Solver solver) {
        env.start();
        Node n = Parser.parse(text);
        QalcBackend b = new QalcBackend(env, solver);
        boolean formula = n.freeX() || (n.is("∫") && n.a.length == 1);
        Scope top = new Scope(env.degrees, formula ? VARIABLES[0] : null, formula ? 1 : 0, formula);
        Piece written = b.write(n, top);
        String answer = b.solve(written.q, formula);
        if (!formula) {
            Object value = read(answer);
            // libqalculate turns a 1×1 matrix into a plain number.
            if (written.matrix && value instanceof Num) {
                return new Matrix(new Num[][] {{(Num) value}});
            }
            return value;
        }
        if (answer.contains("∫(") || answer.contains("diff(") || answer.contains("Σ(")) {
            throw new CalcException("No formula found");
        }
        return new Symbols(answer);
    }

    private String solve(String expression, boolean exact) {
        String[] r = solver.solve(expression, exact);
        if (!r[0].equals("0") || !r[2].isEmpty()) {
            throw new CalcException(r[0].equals("2") ? "Takes too long to work out"
                    : r[2].isEmpty() ? "Can't work that out" : r[2]);
        }
        return r[1];
    }

    private static Piece number(String q) { return new Piece(q, false); }

    private static void arguments(Node n, int count) {
        if (n.a.length != count) {
            throw new CalcException(n.op + " takes " + count + (count == 1 ? " value" : " values"));
        }
    }

    private Piece scalar(Node n, Scope s) {
        Piece p = write(n, s);
        if (p.matrix) throw new CalcException("Needs a number, not a matrix");
        return p;
    }

    private Piece matrixValue(Node n, Scope s) {
        Piece p = write(n, s);
        if (!p.matrix) throw new CalcException("Needs a matrix");
        return p;
    }

    /**
     * A whole-number argument, worked out by KalC so that its rules and messages apply. Returns
     * null when the argument depends on x, which only libqalculate can then judge.
     */
    private Integer whole(Node n, int limit, Scope s) {
        if (n.freeX() || hasCalculus(n)) return null;
        boolean degrees = env.degrees;
        env.degrees = s.degrees;
        try {
            return Engine.scalar(n, env).smallInt(limit);
        } finally {
            env.degrees = degrees;
        }
    }

    private static boolean hasCalculus(Node n) {
        if (n.is("∫") || n.is("d/dx") || n.is("Σ") || n.is("Π")) return true;
        for (Node k : n.a) if (hasCalculus(k)) return true;
        return false;
    }

    private Piece write(Node n, Scope s) {
        env.tick(1);
        switch (n.op) {
            case "num": return number(literal(n.value));
            case "pi": return number("pi");
            case "e": return number("e");
            case "i": return number("i");
            case "inf": throw new CalcException("∞ can only be a limit of ∫");
            case "x":
                if (s.var == null) throw new CalcException("x only works inside ∫, d/dx, Σ, Π");
                return number(s.var);
            case "ans":
                if (env.ans instanceof Matrix) return new Piece(literal((Matrix) env.ans), true);
                if (env.ans instanceof Num) return number(literal((Num) env.ans));
                throw new CalcException("Ans is a formula");
            case "matA": case "matB": case "matC": case "matD": {
                Matrix m = env.matrices[n.op.charAt(3) - 'A'];
                if (m == null) throw new CalcException("Matrix " + n.op.charAt(3) + " is not set");
                return new Piece(literal(m), true);
            }
            case "matrix": return matrix(n, s);
            case "neg": {
                Piece a = write(n.a[0], s);
                return new Piece("(-(" + a.q + "))", a.matrix);
            }
            case "+": case "-": {
                Piece a = write(n.a[0], s), b = write(n.a[1], s);
                if (a.matrix != b.matrix) throw new CalcException("Can't add a number to a matrix");
                // 200 + 10% means 10% of 200
                String right = n.a[1].is("pct") ? "(" + a.q + ")*(" + b.q + ")" : b.q;
                return new Piece("((" + a.q + ")" + n.op + "(" + right + "))", a.matrix);
            }
            case "*": {
                Piece a = write(n.a[0], s), b = write(n.a[1], s);
                return new Piece("((" + a.q + ")*(" + b.q + "))", a.matrix || b.matrix);
            }
            case "/": {
                Piece a = write(n.a[0], s), b = write(n.a[1], s);
                String q = b.matrix ? "((" + a.q + ")*inverse(" + b.q + "))"
                        : "((" + a.q + ")/(" + b.q + "))";
                return new Piece(q, a.matrix || b.matrix);
            }
            case "mod": return number("rem(" + scalar(n.a[0], s).q + ", " + scalar(n.a[1], s).q + ")");
            case "∠": {
                String r = scalar(n.a[0], s).q, t = radians(n.a[1], s);
                return number("((" + r + ")*(cos(" + t + ")+i*sin(" + t + ")))");
            }
            case "^": {
                Piece a = write(n.a[0], s), b = scalar(n.a[1], s);
                if (a.matrix) {
                    Integer power = whole(n.a[1].is("neg") ? n.a[1].a[0] : n.a[1], 1000, s);
                    if (power != null && power == 0) {
                        // libqalculate answers A^0 with A itself. The product with A is there
                        // only so that a matrix that is not square is still refused.
                        return new Piece("(identity(rows(" + a.q + "))+0*((" + a.q + ")*("
                                + a.q + ")))", true);
                    }
                }
                return new Piece("((" + a.q + ")^(" + b.q + "))", a.matrix);
            }
            case "pct": return number("((" + scalar(n.a[0], s).q + ")/100)");
            case "!": {
                whole(n.a[0], 2000, s);
                return number("factorial(" + scalar(n.a[0], s).q + ")");
            }
            case "T": return new Piece("transpose(" + matrixValue(n.a[0], s).q + ")", true);
            default: return call(n, s);
        }
    }

    private Piece call(Node n, Scope s) {
        switch (n.op) {
            case "∫": return integral(n, s);
            case "d/dx": return derivative(n, s);
            case "Σ": case "Π": return series(n, s);
            case "nCr": case "nPr": {
                arguments(n, 2);
                Integer total = whole(n.a[0], 3000, s), k = whole(n.a[1], 3000, s);
                if (total != null && k != null && k > total) {
                    throw new CalcException("r is larger than n");
                }
                String name = n.is("nCr") ? "comb" : "perm";
                return number(name + "(" + scalar(n.a[0], s).q + ", " + scalar(n.a[1], s).q + ")");
            }
            case "solve": case "dot": case "cross": {
                arguments(n, 2);
                String a = matrixValue(n.a[0], s).q, b = matrixValue(n.a[1], s).q;
                if (n.is("solve")) return new Piece("(inverse(" + a + ")*(" + b + "))", true);
                if (n.is("dot")) return number("total((" + a + ").*(" + b + "))");
                return new Piece("cross(" + a + ", " + b + ")", true);
            }
            default: break;
        }
        arguments(n, 1);
        Node arg = n.a[0];
        switch (n.op) {
            case "identity": {
                whole(arg, Matrix.MAX, s);
                return new Piece("identity(" + scalar(arg, s).q + ")", true);
            }
            case "det": return number("det(" + matrixValue(arg, s).q + ")");
            case "inv": return new Piece("inverse(" + matrixValue(arg, s).q + ")", true);
            case "trn": return new Piece("transpose(" + matrixValue(arg, s).q + ")", true);
            case "tr": {
                String a = matrixValue(arg, s).q;
                return number("total(matrix2vector((" + a + ").*identity(rows(" + a + "))))");
            }
            // libqalculate's "rank" ranks values statistically; "rk" is the matrix rank.
            case "rank": return number("rk(" + matrixValue(arg, s).q + ")");
            case "rref": return new Piece("rref(" + matrixValue(arg, s).q + ")", true);
            case "eig": throw new CalcException("Qalculate has no eigenvalue function");
            default: break;
        }
        String z = scalar(arg, s).q;
        switch (n.op) {
            case "abs": case "re": case "im": case "conj": case "ln": case "log2":
            case "sinh": case "cosh": case "tanh": case "asinh": case "acosh": case "atanh":
                return number(n.op + "(" + z + ")");
            case "log": return number("log10(" + z + ")");
            case "√": return number("sqrt(" + z + ")");
            case "∛": return number("cbrt(" + z + ")");
            // libqalculate is always run in radians, so degrees are converted here.
            case "sin": case "cos": case "tan":
                return number(n.op + "(" + radians(arg, s) + ")");
            case "asin": case "acos": case "atan": case "arg": {
                String angle = n.op + "(" + z + ")";
                return number(s.degrees ? "((" + angle + ")*180/pi)" : angle);
            }
            default: throw new CalcException("Can't work that out");
        }
    }

    private String radians(Node n, Scope s) {
        String angle = scalar(n, s).q;
        if (!s.degrees) return angle;
        // libqalculate leaves the sine of a huge multiple of π unevaluated, so whole turns are
        // taken off first. rem() only works on real numbers, so KalC has to know it is one.
        if (!n.freeX() && !hasCalculus(n)) {
            Object v = Engine.value(n, env);
            if (v instanceof Num && ((Num) v).isReal() && ((Num) v).re.abs().compareTo(TURNS) > 0) {
                angle = "rem(" + angle + ", 360)";
            }
        }
        return "(" + angle + ")*pi/180";
    }

    private static String next(Scope s) {
        if (s.depth >= VARIABLES.length) throw new CalcException("Expression too deep");
        return VARIABLES[s.depth];
    }

    private String limit(Node n, Scope s) {
        if (n.is("inf")) return "plus_infinity";
        if (n.is("neg") && n.a[0].is("inf")) return "minus_infinity";
        return scalar(n, s).q;
    }

    /** Calculus is always in radians. */
    private Piece integral(Node n, Scope s) {
        Scope outer = new Scope(false, s.var, s.depth, s.symbolic);
        if (n.a.length == 1) {
            if (!s.symbolic) {
                throw new CalcException("Give both limits inside another ∫, Σ or Π");
            }
            // Naming the variable takes the four-part form: integrate(f, x) reads x as a limit.
            return number("integrate(" + scalar(n.a[0], outer).q + ", undefined, undefined, "
                    + s.var + ")");
        }
        arguments(n, 3);
        String v = next(s);
        String f = scalar(n.a[0], new Scope(false, v, s.depth + 1, s.symbolic)).q;
        return number("integrate(" + f + ", " + limit(n.a[1], outer) + ", "
                + limit(n.a[2], outer) + ", " + v + ")");
    }

    private Piece derivative(Node n, Scope s) {
        if (n.a.length > 2) throw new CalcException("d/dx takes f(x) and an optional point");
        Scope outer = new Scope(false, s.var, s.depth, s.symbolic);
        if (n.a.length == 1 && s.symbolic) {
            return number("diff(" + scalar(n.a[0], outer).q + ", " + s.var + ")");
        }
        String v = next(s);
        String f = scalar(n.a[0], new Scope(false, v, s.depth + 1, true)).q;
        String point;
        if (n.a.length == 2) point = scalar(n.a[1], outer).q;
        else if (s.var != null) point = s.var;
        else return number("0*(" + f.replaceAll(word(v), "1") + ")");
        // libqalculate substitutes a point before differentiating, so this takes two steps:
        // get the derivative as a formula, then put the point into it.
        String d = solve("diff(" + f + ", " + v + ")", true);
        if (d.contains("diff(")) throw new CalcException("Can't differentiate that");
        return number("(" + d.replaceAll(word(v), Matcher.quoteReplacement("(" + point + ")")) + ")");
    }

    private static String word(String variable) {
        return "(?<![A-Za-z_])" + variable + "(?![A-Za-z_])";
    }

    private Piece series(Node n, Scope s) {
        arguments(n, 3);
        boolean sum = n.is("Σ");
        Node first = n.a[1], last = n.a[2];
        if (!first.freeX() && !last.freeX() && !hasCalculus(first) && !hasCalculus(last)) {
            Num a = Engine.scalar(first, env), b = Engine.scalar(last, env);
            if (!a.isWhole() || !b.isWhole()) throw new CalcException("Limits must be whole numbers");
            BigDecimal count = b.re.subtract(a.re);
            if (count.compareTo(BigDecimal.valueOf(100000)) > 0) {
                throw new CalcException("Too many terms");
            }
            // libqalculate leaves an empty sum unevaluated.
            if (count.signum() < 0) return number(sum ? "0" : "1");
        }
        String v = next(s);
        String f = scalar(n.a[0], new Scope(s.degrees, v, s.depth + 1, s.symbolic)).q;
        return number((sum ? "sum(" : "product(") + f + ", " + scalar(first, s).q + ", "
                + scalar(last, s).q + ", " + v + ")");
    }

    private Piece matrix(Node n, Scope s) {
        if (n.a.length > Matrix.MAX) throw new CalcException("Matrices go up to 8×8");
        StringBuilder q = new StringBuilder("[");
        for (int r = 0; r < n.a.length; r++) {
            if (n.a[r].a.length != n.a[0].a.length) throw new CalcException("Rows differ in length");
            q.append(r == 0 ? "[" : ", [");
            for (int c = 0; c < n.a[r].a.length; c++) {
                if (c > 0) q.append(", ");
                q.append(scalar(n.a[r].a[c], s).q);
            }
            q.append(']');
        }
        return new Piece(q.append(']').toString(), true);
    }

    // Writing KalC's values

    private static String literal(BigDecimal v) {
        BigDecimal t = v.signum() == 0 ? BigDecimal.ZERO : v.stripTrailingZeros();
        if (t.scale() <= 30 && t.precision() - t.scale() <= 30) {
            String plain = t.toPlainString();
            return t.signum() < 0 ? "(" + plain + ")" : plain;
        }
        return "(" + t.unscaledValue() + "*10^(" + (-(long) t.scale()) + "))";
    }

    private static String literal(Num z) {
        if (z.isReal()) return literal(z.re);
        return "((" + literal(z.re) + ")+(" + literal(z.im) + ")*i)";
    }

    private static String literal(Matrix m) {
        StringBuilder q = new StringBuilder("[");
        for (int r = 0; r < m.rows; r++) {
            q.append(r == 0 ? "[" : ", [");
            for (int c = 0; c < m.cols; c++) {
                if (c > 0) q.append(", ");
                q.append(literal(m.get(r, c)));
            }
            q.append(']');
        }
        return q.append(']').toString();
    }

    // Reading libqalculate's answers

    private static final String REAL = "\\d+(?:\\.\\d+)?(?:E-?\\d+)?";
    private static final Pattern NUMBER = Pattern.compile(
            "(-?" + REAL + ")?(?:(^-?| [+-] )(" + REAL + ")?i)?");

    private static Num readNumber(String text) {
        Matcher m = NUMBER.matcher(text);
        if (text.isEmpty() || !m.matches()) {
            // "bi" alone: the pattern above would read b as the real part.
            Matcher imaginary = Pattern.compile("(-?)(" + REAL + ")?i").matcher(text);
            if (!imaginary.matches()) throw new CalcException("Can't work that out");
            BigDecimal size = imaginary.group(2) == null ? BigDecimal.ONE
                    : new BigDecimal(imaginary.group(2));
            return Num.of(BigDecimal.ZERO, imaginary.group(1).isEmpty() ? size : size.negate());
        }
        BigDecimal re = m.group(1) == null ? BigDecimal.ZERO : new BigDecimal(m.group(1));
        BigDecimal im = BigDecimal.ZERO;
        if (m.group(2) != null) {
            im = m.group(3) == null ? BigDecimal.ONE : new BigDecimal(m.group(3));
            if (m.group(2).contains("-")) im = im.negate();
        }
        return Num.of(re, im);
    }

    private static Object read(String answer) {
        String text = answer.replace('−', '-').trim();
        if (!text.startsWith("[") || !text.endsWith("]")) return readNumber(text);
        String[] rows = text.substring(1, text.length() - 1).split("; ");
        if (rows.length > Matrix.MAX) throw new CalcException("Matrices go up to 8×8");
        Num[][] d = new Num[rows.length][];
        for (int r = 0; r < rows.length; r++) {
            String[] cells = rows[r].trim().split(" {2,}");
            if (cells.length > Matrix.MAX || (r > 0 && cells.length != d[0].length)) {
                throw new CalcException("Can't work that out");
            }
            d[r] = new Num[cells.length];
            for (int c = 0; c < cells.length; c++) d[r][c] = readNumber(cells[c]);
        }
        return new Matrix(d);
    }
}
