package com.flickcalc.app;

import java.math.BigDecimal;

/** Evaluates an expression to a {@link Num}, a {@link Matrix} or a {@link Formula}. */
public final class Engine {

    /** Settings and limits for one calculation. */
    public static final class Env {
        public boolean degrees = true;
        public Object ans = Num.ZERO;
        /** A to D; null where undefined. */
        public final Matrix[] matrices = new Matrix[4];
        /** Time allowed, counted from when the calculation starts. */
        private final long allowed;
        long deadline;
        private volatile boolean cancelled;
        Num x;
        /** True while an integral is picking its own, sometimes enormous, sample points. */
        private boolean sampling;
        private int ticks;

        public Env(long millis) {
            allowed = millis * 1000000L;
            deadline = System.nanoTime() + allowed;
        }

        /** Safe to call from another thread; the calculation gives up at its next check. */
        public void cancel() { cancelled = true; }

        void start() {
            if (cancelled) throw new CalcException("Cancelled");
            deadline = System.nanoTime() + allowed;
        }

        void tick(int cost) {
            // Checked on every call, so that code which steps around a bad point can't carry on.
            if (cancelled) throw new CalcException("Cancelled");
            ticks += cost;
            if (ticks > 64) {
                ticks = 0;
                if (System.nanoTime() > deadline) throw new CalcException("Takes too long to work out");
            }
        }
    }

    private Engine() {}

    public static Object evaluate(String text, Env env) {
        env.start();
        Node n = Parser.parse(text);
        env.x = null;
        try {
            // Anything still in terms of x, and any antiderivative, gives a formula.
            if (n.freeX() || (n.is("\u222b") && n.a.length == 1)) {
                Node formula = Symbolic.simplify(expand(n, env, 0));
                return new Formula(formula,
                        Symbolic.print(formula) + (indefinite(n) ? " + C" : ""));
            }
            return value(n, env);
        } catch (StackOverflowError e) {
            throw new CalcException("Expression too deep");
        } catch (ArithmeticException e) {
            throw new CalcException("Number too large");
        } catch (CalcException e) {
            throw e;
        } catch (RuntimeException e) {
            // Better a message than a crash for anything not foreseen.
            throw new CalcException("Can't work that out");
        }
    }

    private static boolean indefinite(Node n) {
        if (n.is("\u222b") && n.a.length == 1) return true;
        if (n.is("d/dx")) return false;
        for (Node k : n.a) if (indefinite(k)) return true;
        return false;
    }

    /** Carries out the d/dx and antiderivatives in a formula. */
    private static Node expand(Node n, Env env, int depth) {
        env.tick(10);
        if (n.is("d/dx") && n.a.length == 1) {
            return Symbolic.derivative(expand(n.a[0], env, depth + 1));
        }
        if (n.is("∫") && n.a.length == 1) {
            return Integrator.antiderivative(expand(n.a[0], env, depth + 1), env);
        }
        if (n.op.startsWith("mat") || n.is("T")) throw new CalcException("x can't be used with matrices");
        if (n.is("ans")) {
            if (env.ans instanceof Num && ((Num) env.ans).isReal()) return Node.num(((Num) env.ans).re);
            throw new CalcException("Ans can't be used in a formula");
        }
        // Parts without x are kept as written.
        if (n.a.length == 0 || n.op.equals("Σ") || n.op.equals("Π")) return n;
        Node[] kids = new Node[n.a.length];
        for (int i = 0; i < kids.length; i++) kids[i] = expand(n.a[i], env, depth + 1);
        return new Node(n.op, kids);
    }

    static Object value(Node n, Env env) {
        env.tick(1);
        switch (n.op) {
            case "num": return Num.of(n.value);
            case "pi": return Num.PI;
            case "e": return Num.E;
            case "i": return Num.I;
            case "inf": throw new CalcException("∞ can only be a limit of ∫");
            case "x":
                if (env.x == null) throw new CalcException("x only works inside ∫, d/dx, Σ, Π");
                return env.x;
            case "ans":
                if (env.ans instanceof Formula) throw new CalcException("Ans is a formula");
                return env.ans;
            case "matA": case "matB": case "matC": case "matD": {
                Matrix m = env.matrices[n.op.charAt(3) - 'A'];
                if (m == null) throw new CalcException("Matrix " + n.op.charAt(3) + " is not set");
                return m;
            }
            case "matrix": return matrix(n, env);
            case "neg": {
                Object v = value(n.a[0], env);
                return v instanceof Matrix ? ((Matrix) v).scale(Num.of(-1)) : number(v).negate();
            }
            case "+": case "-": return addition(n, env);
            case "*": return multiply(value(n.a[0], env), value(n.a[1], env));
            case "/": {
                Object a = value(n.a[0], env), b = value(n.a[1], env);
                if (b instanceof Matrix) return multiply(a, ((Matrix) b).inverse());
                if (a instanceof Matrix) return ((Matrix) a).scale(Num.ONE.divide(number(b)));
                return number(a).divide(number(b));
            }
            case "mod": {
                Num a = scalar(n.a[0], env), b = scalar(n.a[1], env);
                if (!a.isReal() || !b.isReal()) throw new CalcException("mod needs real numbers");
                if (b.isZero()) throw new CalcException("Can't divide by zero");
                return Num.of(a.re.remainder(b.re, Num.MC));
            }
            case "∠": {
                Num r = scalar(n.a[0], env), angle = scalar(n.a[1], env);
                double unit = env.degrees ? Math.PI / 180 : 1;
                double turn = angle.dre();
                if (Math.abs(turn) > 1e15) {
                    if (!env.degrees) throw new CalcException("Angle too large");
                    turn = angle.re.remainder(BigDecimal.valueOf(360)).doubleValue();
                }
                Num direction = Num.complex(Math.cos(turn * unit), Math.sin(turn * unit));
                return r.multiply(direction);
            }
            case "^": {
                Object a = value(n.a[0], env);
                Num b = scalar(n.a[1], env);
                if (a instanceof Matrix) {
                    int sign = b.re.signum() < 0 ? -1 : 1;
                    return ((Matrix) a).pow(sign * (sign < 0 ? b.negate() : b).smallInt(1000));
                }
                return number(a).pow(b);
            }
            case "pct": return scalar(n.a[0], env).divide(Num.of(100));
            case "!": {
                int k = scalar(n.a[0], env).smallInt(2000);
                Num r = Num.ONE;
                for (int i = 2; i <= k; i++) r = r.multiply(Num.of(i));
                env.tick(k);
                return r;
            }
            case "T": return matrix(value(n.a[0], env)).transpose();
            default: return call(n, env);
        }
    }

    private static Object addition(Node n, Env env) {
        boolean minus = n.is("-");
        Object a = value(n.a[0], env);
        Object b = value(n.a[1], env);
        if (a instanceof Matrix || b instanceof Matrix) {
            if (!(a instanceof Matrix && b instanceof Matrix)) {
                throw new CalcException("Can't add a number to a matrix");
            }
            return ((Matrix) a).add((Matrix) b, minus);
        }
        Num x = number(a), y = number(b);
        if (n.a[1].is("pct")) y = x.multiply(y);   // 200 + 10% means 10% of 200
        return minus ? x.subtract(y) : x.add(y);
    }

    private static Object multiply(Object a, Object b) {
        if (a instanceof Matrix) {
            return b instanceof Matrix ? ((Matrix) a).multiply((Matrix) b) : ((Matrix) a).scale(number(b));
        }
        if (b instanceof Matrix) return ((Matrix) b).scale(number(a));
        return number(a).multiply(number(b));
    }

    private static Object matrix(Node n, Env env) {
        Num[][] d = new Num[n.a.length][];
        if (d.length > Matrix.MAX) throw new CalcException("Matrices go up to 8×8");
        for (int r = 0; r < d.length; r++) {
            d[r] = new Num[n.a[r].a.length];
            for (int c = 0; c < d[r].length; c++) d[r][c] = scalar(n.a[r].a[c], env);
        }
        return new Matrix(d);
    }

    private static Object choose(Node n, Env env) {
        int total = scalar(n.a[0], env).smallInt(3000), k = scalar(n.a[1], env).smallInt(3000);
        if (k > total) throw new CalcException("r is larger than n");
        Num r = Num.ONE;
        for (int i = 1; i <= k; i++) {
            r = r.multiply(Num.of(total - k + i));
            if (n.is("nCr")) r = r.divide(Num.of(i));
        }
        env.tick(k);
        return r;
    }

    private static Num number(Object v) {
        if (v instanceof Num) return (Num) v;
        if (v instanceof Matrix) {
            Matrix m = (Matrix) v;
            if (m.rows == 1 && m.cols == 1) return m.get(0, 0);
            throw new CalcException("Needs a number, not a matrix");
        }
        throw new CalcException("Needs a number, not a formula");
    }

    private static Matrix matrix(Object v) {
        if (v instanceof Matrix) return (Matrix) v;
        throw new CalcException("Needs a matrix");
    }

    static Num scalar(Node n, Env env) {
        return number(value(n, env));
    }

    private static void arguments(Node n, int count) {
        if (n.a.length != count) {
            throw new CalcException(n.op + " takes " + count + (count == 1 ? " value" : " values"));
        }
    }

    private static Object call(Node n, Env env) {
        switch (n.op) {
            case "∫": return integral(n, env);
            case "d/dx": return derivativeAt(n, env);
            case "nCr": case "nPr": arguments(n, 2); return choose(n, env);
            case "Σ": case "Π": return series(n, env);
            case "solve": case "dot": case "cross": {
                arguments(n, 2);
                Matrix a = matrix(value(n.a[0], env)), b = matrix(value(n.a[1], env));
                if (n.is("solve")) return a.solve(b);
                if (n.is("dot")) return a.dot(b);
                return a.cross(b);
            }
            default: break;
        }
        arguments(n, 1);
        if (n.is("identity")) return Matrix.identity(scalar(n.a[0], env).smallInt(Matrix.MAX));
        Object v = value(n.a[0], env);
        switch (n.op) {
            case "det": return matrix(v).determinant();
            case "inv": return matrix(v).inverse();
            case "trn": return matrix(v).transpose();
            case "tr": return matrix(v).trace();
            case "rank": return Num.of(matrix(v).rank());
            case "rref": return matrix(v).rref();
            case "eig": return matrix(v).eigenvalues();
            default: break;
        }
        Num z = number(v);
        double unit = env.degrees ? Math.PI / 180 : 1;
        switch (n.op) {
            case "abs": return z.abs();
            case "re": return Num.of(z.re);
            case "im": return Num.of(z.im);
            case "conj": return z.conjugate();
            case "arg": return z.argument(unit);
            case "√": return z.sqrt();
            default:
                // In radians, a double can no longer say where in the circle such an angle falls.
                if (!env.degrees && !env.sampling && (n.is("sin") || n.is("cos") || n.is("tan"))
                        && Math.abs(z.dre()) > 1e15) {
                    throw new CalcException("Angle too large");
                }
                return z.apply(n.op, unit);
        }
    }

    /** f at x = at, with whatever x was bound to before restored afterwards. */
    static Num at(Node f, Num at, Env env) {
        Num before = env.x;
        env.x = at;
        try {
            return scalar(f, env);
        } finally {
            env.x = before;
        }
    }

    /** Calculus is always in radians. */
    private static Object integral(Node n, Env env) {
        if (n.a.length == 1) throw new CalcException("Give both limits inside another ∫, Σ or Π");
        arguments(n, 3);
        boolean degrees = env.degrees;
        env.degrees = false;
        try {
            double from = limit(n.a[1], env), to = limit(n.a[2], env);
            boolean before = env.sampling;
            env.sampling = true;
            try {
                return Quadrature.integrate(n.a[0], from, to, env);
            } finally {
                env.sampling = before;
            }
        } finally {
            env.degrees = degrees;
        }
    }

    private static double limit(Node n, Env env) {
        if (n.is("inf")) return Double.POSITIVE_INFINITY;
        if (n.is("neg") && n.a[0].is("inf")) return Double.NEGATIVE_INFINITY;
        Num v = scalar(n, env);
        if (!v.isReal()) throw new CalcException("Limits must be real");
        if (!v.fitsDouble() && v.exponent() > 0) throw new CalcException("Limits too large");
        return v.dre();
    }

    private static Object derivativeAt(Node n, Env env) {
        if (n.a.length > 2) throw new CalcException("d/dx takes f(x) and an optional point");
        boolean degrees = env.degrees;
        env.degrees = false;
        try {
            Num point;
            if (n.a.length == 2) point = scalar(n.a[1], env);
            else if (env.x != null) point = env.x;
            else {
                // No x anywhere inside: the derivative of a constant.
                scalar(n.a[0], env);
                return Num.ZERO;
            }
            Node d;
            try {
                d = Symbolic.derivative(n.a[0]);
            } catch (CalcException noRule) {
                return numericDerivative(n.a[0], point, env);
            }
            at(n.a[0], point, env);   // the function itself has to exist there
            return at(d, point, env);
        } finally {
            env.degrees = degrees;
        }
    }

    /** Central differences with one step of Richardson extrapolation. */
    private static Num numericDerivative(Node f, Num point, Env env) {
        double h = 1e-4 * Math.max(1, Math.abs(point.dre()));
        if (Double.isNaN(h) || Double.isInfinite(h)) throw new CalcException("Number too large");
        Num coarse = difference(f, point, h, env), fine = difference(f, point, h / 2, env);
        Num r = fine.multiply(Num.of(4)).subtract(coarse).divide(Num.of(3));
        if (r.subtract(fine).size() > 1e-4 * Math.max(1, r.size())) {
            throw new CalcException("Not differentiable there");
        }
        java.math.MathContext mc = new java.math.MathContext(9);
        return Num.of(r.re.round(mc), r.im.round(mc));
    }

    private static Num difference(Node f, Num point, double h, Env env) {
        Num step = Num.of(new BigDecimal(h));
        return at(f, point.add(step), env).subtract(at(f, point.subtract(step), env))
                .divide(step.multiply(Num.of(2)));
    }

    private static Object series(Node n, Env env) {
        arguments(n, 3);
        boolean sum = n.is("Σ");
        Num first = scalar(n.a[1], env), last = scalar(n.a[2], env);
        if (!first.isWhole() || !last.isWhole()) throw new CalcException("Limits must be whole numbers");
        BigDecimal count = last.re.subtract(first.re);
        if (count.compareTo(BigDecimal.valueOf(100000)) > 0) throw new CalcException("Too many terms");
        Num total = sum ? Num.ZERO : Num.ONE;
        Num before = env.x;
        try {
            for (int i = 0; i <= count.intValue(); i++) {
                env.x = first.add(Num.of(i));
                env.tick(4);
                Num term = scalar(n.a[0], env);
                total = sum ? total.add(term) : total.multiply(term);
            }
        } finally {
            env.x = before;
        }
        return total;
    }
}
