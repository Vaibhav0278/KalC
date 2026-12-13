package com.flickcalc.app;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;

/** A complex number with decimal parts. Arithmetic is decimal; transcendental functions use double. */
public final class Num {
    static final MathContext MC = MathContext.DECIMAL128;
    static final int MAX_EXPONENT = 6000;

    public static final Num ZERO = new Num(BigDecimal.ZERO, BigDecimal.ZERO);
    public static final Num ONE = of(BigDecimal.ONE);
    public static final Num I = new Num(BigDecimal.ZERO, BigDecimal.ONE);
    static final Num PI = of(new BigDecimal("3.141592653589793238462643383279503"));
    static final Num E = of(new BigDecimal("2.718281828459045235360287471352662"));

    public final BigDecimal re, im;

    private Num(BigDecimal re, BigDecimal im) {
        this.re = re;
        this.im = im;
    }

    static Num of(BigDecimal re) { return new Num(check(re), BigDecimal.ZERO); }
    static Num of(long n) { return of(BigDecimal.valueOf(n)); }
    static Num of(BigDecimal re, BigDecimal im) { return new Num(check(re), check(im)); }

    private static BigDecimal check(BigDecimal v) {
        if (v.signum() == 0) return BigDecimal.ZERO;
        long magnitude = (long) v.precision() - v.scale();
        if (magnitude > MAX_EXPONENT) throw new CalcException("Number too large");
        if (magnitude < -MAX_EXPONENT) return BigDecimal.ZERO;
        return v;
    }

    private static BigDecimal decimal(double d) {
        if (Double.isNaN(d)) throw new CalcException("Undefined");
        if (Double.isInfinite(d)) throw new CalcException("Number too large");
        return new BigDecimal(d).round(new MathContext(15, RoundingMode.HALF_EVEN));
    }

    static Num real(double d) { return of(decimal(d)); }

    /** From a double computation: drops a part that is only rounding dust next to the other. */
    static Num complex(double re, double im) {
        if (Math.abs(im) <= 1e-14 * Math.abs(re)) im = 0;
        if (Math.abs(re) <= 1e-14 * Math.abs(im)) re = 0;
        return new Num(check(decimal(re)), check(decimal(im)));
    }

    public boolean isReal() { return im.signum() == 0; }
    public boolean isZero() { return re.signum() == 0 && im.signum() == 0; }
    double dre() { return re.doubleValue(); }
    double dim() { return im.doubleValue(); }

    Num add(Num o) { return of(re.add(o.re, MC), im.add(o.im, MC)); }
    Num subtract(Num o) { return of(re.subtract(o.re, MC), im.subtract(o.im, MC)); }
    Num negate() { return new Num(re.negate(), im.negate()); }
    Num conjugate() { return new Num(re, im.negate()); }

    Num multiply(Num o) {
        if (isReal() && o.isReal()) return of(re.multiply(o.re, MC));
        return of(re.multiply(o.re, MC).subtract(im.multiply(o.im, MC), MC),
                re.multiply(o.im, MC).add(im.multiply(o.re, MC), MC));
    }

    Num divide(Num o) {
        if (o.isZero()) throw new CalcException("Can't divide by zero");
        if (isReal() && o.isReal()) return of(re.divide(o.re, MC));
        BigDecimal d = o.re.multiply(o.re, MC).add(o.im.multiply(o.im, MC), MC);
        BigDecimal x = re.multiply(o.re, MC).add(im.multiply(o.im, MC), MC);
        BigDecimal y = im.multiply(o.re, MC).subtract(re.multiply(o.im, MC), MC);
        return of(x.divide(d, MC), y.divide(d, MC));
    }

    Num abs() {
        if (isReal()) return of(re.abs());
        if (re.signum() == 0) return of(im.abs());
        return real(Math.hypot(dre(), dim()));
    }

    /** Magnitude as a double, for tolerances. */
    double size() { return Math.hypot(dre(), dim()); }

    int smallInt(int max) {
        BigDecimal t = re.stripTrailingZeros();
        if (!isReal() || t.signum() < 0 || t.scale() > 0 || t.compareTo(BigDecimal.valueOf(max)) > 0) {
            throw new CalcException("Needs a whole number from 0 to " + max);
        }
        return t.intValue();
    }

    boolean isWhole() { return isReal() && re.stripTrailingZeros().scale() <= 0; }

    Num pow(Num w) {
        if (w.isWhole() && w.re.abs().compareTo(BigDecimal.valueOf(100000)) <= 0) {
            int n = w.re.intValue();
            if (isZero()) {
                if (n < 0) throw new CalcException("Can't divide by zero");
                return n == 0 ? ONE : ZERO;
            }
            double log = Math.log10(Math.max(Math.abs(dre()), Math.abs(dim()))) * n;
            if (log > MAX_EXPONENT) throw new CalcException("Number too large");
            if (log < -MAX_EXPONENT) return ZERO;
            if (isReal()) {
                BigDecimal r = re.pow(Math.abs(n), MC);
                return of(n < 0 ? BigDecimal.ONE.divide(r, MC) : r);
            }
            Num result = ONE, base = this;
            for (int k = Math.abs(n); k > 0; k >>= 1) {
                if ((k & 1) == 1) result = result.multiply(base);
                if (k > 1) base = base.multiply(base);
            }
            return n < 0 ? ONE.divide(result) : result;
        }
        if (isZero()) {
            if (w.re.signum() > 0) return ZERO;
            throw new CalcException("Undefined");
        }
        if (isReal() && w.isReal() && re.signum() > 0) return real(Math.pow(dre(), w.dre()));
        Cx r = new Cx(dre(), dim()).log().times(new Cx(w.dre(), w.dim())).exp();
        return complex(r.r, r.i);
    }

    Num sqrt() {
        if (isReal()) {
            return re.signum() >= 0 ? real(Math.sqrt(dre())) : of(BigDecimal.ZERO, decimal(Math.sqrt(-dre())));
        }
        Cx r = new Cx(dre(), dim()).sqrt();
        return complex(r.r, r.i);
    }

    /** Named one-argument functions. unit is radians per angle unit. */
    Num apply(String f, double unit) {
        double x = dre();
        if (isReal()) {
            switch (f) {
                case "sin": return real(snap(Math.sin(x * unit)));
                case "cos": return real(snap(Math.cos(x * unit)));
                case "tan":
                    if (snap(Math.cos(x * unit)) == 0) throw new CalcException("Undefined");
                    return real(snap(Math.tan(x * unit)));
                case "asin": if (Math.abs(x) <= 1) return real(Math.asin(x) / unit); break;
                case "acos": if (Math.abs(x) <= 1) return real(Math.acos(x) / unit); break;
                case "atan": return real(Math.atan(x) / unit);
                case "sinh": return real(Math.sinh(x));
                case "cosh": return real(Math.cosh(x));
                case "tanh": return real(Math.tanh(x));
                case "asinh": return real(Math.signum(x) * Math.log(Math.abs(x) + Math.sqrt(x * x + 1)));
                case "acosh": if (x >= 1) return real(Math.log(x + Math.sqrt(x * x - 1))); break;
                case "atanh":
                    if (Math.abs(x) == 1) throw new CalcException("Undefined");
                    if (Math.abs(x) < 1) return real(0.5 * Math.log((1 + x) / (1 - x)));
                    break;
                case "ln": if (x > 0) return real(Math.log(x)); break;
                case "log": if (x > 0) return real(Math.log10(x)); break;
                case "log2": if (x > 0) return real(Math.log(x) / Math.log(2)); break;
                case "∛": return real(Math.cbrt(x));
                default: break;
            }
        }
        if (isZero() && (f.startsWith("l"))) throw new CalcException("Undefined");
        Cx z = new Cx(dre(), dim());
        Cx i = new Cx(0, 1), one = new Cx(1, 0);
        Cx r;
        switch (f) {
            case "sin": r = z.scale(unit).sin(); break;
            case "cos": r = z.scale(unit).cos(); break;
            case "tan": r = z.scale(unit).sin().over(z.scale(unit).cos()); break;
            case "sinh": r = z.sinh(); break;
            case "cosh": r = z.cosh(); break;
            case "tanh": r = z.sinh().over(z.cosh()); break;
            case "asin": r = z.asin().scale(1 / unit); break;
            case "acos": r = new Cx(Math.PI / 2, 0).minus(z.asin()).scale(1 / unit); break;
            case "atan":
                r = i.scale(0.5).times(one.minus(i.times(z)).log().minus(one.plus(i.times(z)).log()))
                        .scale(1 / unit);
                break;
            case "asinh": r = z.plus(z.times(z).plus(one).sqrt()).log(); break;
            case "acosh": r = z.plus(z.minus(one).sqrt().times(z.plus(one).sqrt())).log(); break;
            case "atanh": r = one.plus(z).log().minus(one.minus(z).log()).scale(0.5); break;
            case "ln": r = z.log(); break;
            case "log": r = z.log().scale(1 / Math.log(10)); break;
            case "log2": r = z.log().scale(1 / Math.log(2)); break;
            case "∛": r = z.log().scale(1.0 / 3).exp(); break;
            default: throw new CalcException("Syntax error");
        }
        return complex(r.r, r.i);
    }

    /** Removes floating point dust such as sin(180 degrees) = 1.2E-16. */
    private static double snap(double d) {
        return Math.abs(d) < 1e-15 ? 0 : d;
    }

    /** Readable form of a real value that the parser can read back. */
    public static String format(BigDecimal v) { return format(v, 15); }

    static String format(BigDecimal v, int digits) {
        if (v.signum() == 0) return "0";
        BigDecimal r = v.round(new MathContext(30, RoundingMode.HALF_EVEN)).stripTrailingZeros();
        boolean wholeThatFits = r.scale() <= 0 && r.precision() - r.scale() <= Math.min(21, digits + 6);
        if (!wholeThatFits) r = r.round(new MathContext(digits, RoundingMode.HALF_EVEN)).stripTrailingZeros();
        int exponent = r.precision() - r.scale() - 1;
        if (wholeThatFits || (exponent < 18 && exponent >= -9)) return r.toPlainString();
        String d = r.unscaledValue().abs().toString();
        String mantissa = d.length() == 1 ? d : d.charAt(0) + "." + d.substring(1);
        return (r.signum() < 0 ? "-" : "") + mantissa + "E" + exponent;
    }

    /** a+bi form. */
    String text(int digits) {
        if (isReal()) return format(re, digits);
        String imaginary = format(im.abs(), digits);
        if (imaginary.equals("1")) imaginary = "";
        else if (imaginary.contains("E")) imaginary = "(" + imaginary + ")";
        imaginary += "i";
        if (re.signum() == 0) return (im.signum() < 0 ? "-" : "") + imaginary;
        return format(re, digits) + (im.signum() < 0 ? "-" : "+") + imaginary;
    }

    String polar(boolean degrees, int digits) {
        double angle = Math.atan2(dim(), dre());
        if (degrees) angle = angle * 180 / Math.PI;
        return format(abs().re, digits) + "∠" + format(decimal(angle), digits);
    }

    @Override public String toString() { return text(15); }

    /** Just enough double precision complex arithmetic. */
    static final class Cx {
        final double r, i;
        Cx(double r, double i) { this.r = r; this.i = i; }
        Cx plus(Cx o) { return new Cx(r + o.r, i + o.i); }
        Cx minus(Cx o) { return new Cx(r - o.r, i - o.i); }
        Cx times(Cx o) { return new Cx(r * o.r - i * o.i, r * o.i + i * o.r); }
        Cx over(Cx o) {
            double d = o.r * o.r + o.i * o.i;
            if (d == 0) throw new CalcException("Undefined");
            return new Cx((r * o.r + i * o.i) / d, (i * o.r - r * o.i) / d);
        }
        Cx scale(double k) { return new Cx(r * k, i * k); }
        Cx conj() { return new Cx(r, -i); }
        double abs() { return Math.hypot(r, i); }
        Cx exp() { double m = Math.exp(r); return new Cx(m * Math.cos(i), m * Math.sin(i)); }
        Cx log() { return new Cx(Math.log(abs()), Math.atan2(i, r)); }
        Cx sqrt() {
            double m = abs();
            double a = Math.sqrt(Math.max(0, (m + r) / 2)), b = Math.sqrt(Math.max(0, (m - r) / 2));
            return new Cx(a, i < 0 ? -b : b);
        }
        Cx sin() { return new Cx(Math.sin(r) * Math.cosh(i), Math.cos(r) * Math.sinh(i)); }
        Cx cos() { return new Cx(Math.cos(r) * Math.cosh(i), -Math.sin(r) * Math.sinh(i)); }
        Cx sinh() { return new Cx(Math.sinh(r) * Math.cos(i), Math.cosh(r) * Math.sin(i)); }
        Cx cosh() { return new Cx(Math.cosh(r) * Math.cos(i), Math.sinh(r) * Math.sin(i)); }
        Cx asin() {
            Cx iz = new Cx(-i, r);
            Cx root = new Cx(1, 0).minus(times(this)).sqrt();
            Cx l = iz.plus(root).log();
            return new Cx(l.i, -l.r);
        }
    }
}
