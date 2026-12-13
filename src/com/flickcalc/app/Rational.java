package com.flickcalc.app;

import java.math.BigDecimal;
import java.math.BigInteger;

/** Exact fraction, used for the coefficients in formulas. */
final class Rational {
    static final Rational ZERO = new Rational(BigInteger.ZERO, BigInteger.ONE);
    static final Rational ONE = of(1);
    static final Rational MINUS_ONE = of(-1);

    final BigInteger n, d;

    private Rational(BigInteger n, BigInteger d) {
        this.n = n;
        this.d = d;
    }

    static Rational of(long v) { return new Rational(BigInteger.valueOf(v), BigInteger.ONE); }

    static Rational of(BigInteger n, BigInteger d) {
        if (d.signum() == 0) throw new CalcException("Can't divide by zero");
        BigInteger g = n.gcd(d);
        if (d.signum() < 0) g = g.negate();
        n = n.divide(g);
        d = d.divide(g);
        if (n.bitLength() > 4000 || d.bitLength() > 4000) throw new CalcException("Number too large");
        return new Rational(n, d);
    }

    /** Null when the value is too extreme to hold exactly. */
    static Rational of(BigDecimal v) {
        if (Math.abs(v.scale()) > 400) return null;
        return v.scale() > 0 ? of(v.unscaledValue(), BigInteger.TEN.pow(v.scale()))
                : of(v.unscaledValue().multiply(BigInteger.TEN.pow(-v.scale())), BigInteger.ONE);
    }

    Rational add(Rational o) { return of(n.multiply(o.d).add(o.n.multiply(d)), d.multiply(o.d)); }
    Rational subtract(Rational o) { return add(o.negate()); }
    Rational multiply(Rational o) { return of(n.multiply(o.n), d.multiply(o.d)); }
    Rational divide(Rational o) { return of(n.multiply(o.d), d.multiply(o.n)); }
    Rational negate() { return new Rational(n.negate(), d); }
    Rational abs() { return new Rational(n.abs(), d); }
    int signum() { return n.signum(); }
    boolean isWhole() { return d.equals(BigInteger.ONE); }
    boolean is(long v) { return isWhole() && n.equals(BigInteger.valueOf(v)); }

    Rational pow(int k) {
        return k >= 0 ? of(n.pow(k), d.pow(k)) : of(d.pow(-k), n.pow(-k));
    }

    Node node() {
        Node top = Node.num(new BigDecimal(n.abs()));
        Node v = isWhole() ? top : new Node("/", top, Node.num(new BigDecimal(d)));
        return n.signum() < 0 ? new Node("neg", v) : v;
    }
}
