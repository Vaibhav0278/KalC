package com.flickcalc.app;

import java.math.BigDecimal;
import java.math.MathContext;
import java.util.PriorityQueue;

/** Adaptive Gauss-Kronrod (7, 15) integration, with infinite limits mapped onto finite ones. */
final class Quadrature {
    private static final double[] XK = {
        0.991455371120812639, 0.949107912342758525, 0.864864423359769073, 0.741531185599394440,
        0.586087235467691130, 0.405845151377397167, 0.207784955007898468, 0};
    private static final double[] WK = {
        0.022935322010529225, 0.063092092629978553, 0.104790010322250184, 0.140653259715525919,
        0.169004726639267903, 0.190350578064785410, 0.204432940075298892, 0.209482141084727828};
    private static final double[] WG = {
        0.129484966168869693, 0.279705391489276668, 0.381830050505118945, 0.417959183673469388};

    private static final class Piece implements Comparable<Piece> {
        double a, b, re, im, error, size;
        @Override public int compareTo(Piece o) { return Double.compare(o.error, error); }
    }

    private final Node f;
    private final Engine.Env env;
    private final int map;          // 0 none, 1 [a, inf), -1 (-inf, b], 2 whole line
    private final double anchor;
    private BigDecimal start, end, width;
    private static final BigDecimal THREE = BigDecimal.valueOf(3);

    private Quadrature(Node f, Engine.Env env, int map, double anchor) {
        this.f = f;
        this.env = env;
        this.map = map;
        this.anchor = anchor;
    }

    static Num integrate(Node f, double from, double to, Engine.Env env) {
        if (Double.isNaN(from) || Double.isNaN(to)) throw new CalcException("Undefined");
        if (from == to) return Num.ZERO;
        if (from > to) return integrate(f, to, from, env).negate();
        if (from == Double.NEGATIVE_INFINITY && to == Double.POSITIVE_INFINITY) {
            return new Quadrature(f, env, 2, 0).run(-1, 1);
        }
        if (to == Double.POSITIVE_INFINITY) return new Quadrature(f, env, 1, from).run(0, 1);
        if (from == Double.NEGATIVE_INFINITY) return new Quadrature(f, env, -1, to).run(0, 1);
        Quadrature finite = new Quadrature(f, env, 0, 0);
        finite.start = new BigDecimal(from, new MathContext(17));
        finite.end = new BigDecimal(to, new MathContext(17));
        finite.width = finite.end.subtract(finite.start);
        return finite.run(0, 1);
    }

    private double[] sample(double t) {
        BigDecimal at;
        double weight;
        if (map == 0) {
            // x = from + (to - from) s^2 (3 - 2s) crowds points towards the ends and cancels
            // singularities there. Decimal arithmetic keeps x distinct from the end itself.
            BigDecimal s = new BigDecimal(t), rest = BigDecimal.ONE.subtract(s);
            boolean low = t < 0.5;
            BigDecimal near = low ? s : rest;
            BigDecimal step = width.multiply(near.multiply(near, MathContext.DECIMAL128)
                    .multiply(THREE.subtract(near.add(near)), MathContext.DECIMAL128),
                    MathContext.DECIMAL128);
            at = low ? start.add(step, MathContext.DECIMAL128) : end.subtract(step, MathContext.DECIMAL128);
            weight = (end.doubleValue() - start.doubleValue()) * 6 * t * (1 - t);
        } else {
            double x;
            if (map == 2) {
                x = t / (1 - t * t);
                weight = (1 + t * t) / ((1 - t * t) * (1 - t * t));
            } else {
                x = anchor + map * t / (1 - t);
                weight = 1 / ((1 - t) * (1 - t));
            }
            at = new BigDecimal(x, new MathContext(17));
        }
        env.tick(8);
        Num v;
        try {
            v = Engine.at(f, Num.of(at), env);
        } catch (CalcException first) {
            if (first.getMessage().startsWith("Takes")) throw first;
            // A single bad point, such as sin(x)/x at 0, is stepped around.
            BigDecimal beside = at.add(at.abs().max(BigDecimal.ONE).movePointLeft(20));
            try {
                v = Engine.at(f, Num.of(beside), env);
            } catch (CalcException e) {
                throw new CalcException("Can't integrate: " + e.getMessage().toLowerCase(java.util.Locale.ROOT));
            }
        }
        return new double[] {v.dre() * weight, v.dim() * weight};
    }

    private Piece measure(double a, double b) {
        double centre = (a + b) / 2, half = (b - a) / 2;
        double kr = 0, ki = 0, gr = 0, gi = 0, size = 0;
        for (int i = 0; i < 8; i++) {
            double offset = half * XK[i];
            int sides = i == 7 ? 1 : 2;
            for (int s = 0; s < sides; s++) {
                double t = s == 0 ? centre - offset : centre + offset;
                // A node rounded onto the end of the range would hit the singularity there.
                if (t <= a || t >= b) continue;
                double[] v = sample(t);
                kr += WK[i] * v[0];
                ki += WK[i] * v[1];
                size += WK[i] * Math.hypot(v[0], v[1]);
                if (i % 2 == 1) {
                    gr += WG[i / 2] * v[0];
                    gi += WG[i / 2] * v[1];
                }
            }
        }
        Piece p = new Piece();
        p.a = a;
        p.b = b;
        p.re = kr * half;
        p.im = ki * half;
        p.size = size * half;
        p.error = Math.hypot(kr - gr, ki - gi) * half;
        return p;
    }

    private Num run(double a, double b) {
        // Uneven first cuts, so that a singularity in the middle is not cancelled by symmetry.
        double[] cuts = {0, 0.137, 0.2719, 0.3827, 0.5213, 0.6411, 0.7703, 0.8839, 1};
        PriorityQueue<Piece> queue = new PriorityQueue<>();
        for (int i = 1; i < cuts.length; i++) {
            queue.add(measure(a + (b - a) * cuts[i - 1], a + (b - a) * cuts[i]));
        }
        while (true) {
            double re = 0, im = 0, error = 0, size = 0;
            for (Piece p : queue) {
                re += p.re;
                im += p.im;
                error += p.error;
                size += p.size;
            }
            if (Double.isNaN(re) || Double.isInfinite(re) || size > 1e100) {
                throw new CalcException("Integral doesn't converge");
            }
            boolean good = error <= Math.max(1e-13 * Math.hypot(re, im), 1e-15 * Math.max(1, size));
            Piece worst = queue.peek();
            double middle = (worst.a + worst.b) / 2;
            boolean stuck = middle <= worst.a || middle >= worst.b || queue.size() >= 500;
            if (good || stuck) {
                if (error > 1e-7 * Math.max(1, Math.hypot(re, im))) {
                    throw new CalcException("Integral doesn't converge");
                }
                return rounded(re, im, Math.max(error, 1e-15 * size));
            }
            queue.poll();
            queue.add(measure(worst.a, middle));
            queue.add(measure(middle, worst.b));
        }
    }

    /** Keeps the digits the error estimate supports, at most 12. */
    private static Num rounded(double re, double im, double error) {
        double floor = Math.max(error * 10, 1e-14);
        if (Math.abs(re) < floor) re = 0;
        if (Math.abs(im) < floor) im = 0;
        Num v = Num.complex(re, im);
        MathContext mc = new MathContext(12);
        return Num.of(v.re.round(mc), v.im.round(mc));
    }
}
