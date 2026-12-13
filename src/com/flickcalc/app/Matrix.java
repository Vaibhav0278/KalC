package com.flickcalc.app;

import java.math.BigDecimal;

/** Immutable matrix of complex numbers and the linear algebra on it. */
public final class Matrix {
    static final int MAX = 8;
    /**
     * A subtraction in elimination counts as zero when what is left is this small next to the
     * numbers that were subtracted. Values from √, sin and so on are good to about 15 digits.
     */
    private static final BigDecimal CANCELLED = new BigDecimal("1E-13");

    final int rows, cols;
    private final Num[][] m;

    Matrix(Num[][] data) {
        rows = data.length;
        cols = data[0].length;
        if (rows > MAX || cols > MAX) throw new CalcException("Matrices go up to 8×8");
        for (Num[] r : data) {
            if (r.length != cols) throw new CalcException("Rows differ in length");
        }
        m = data;
    }

    Num get(int r, int c) { return m[r][c]; }

    private Num[][] copy() {
        Num[][] d = new Num[rows][];
        for (int r = 0; r < rows; r++) d[r] = m[r].clone();
        return d;
    }

    static Matrix identity(int n) {
        if (n < 1 || n > MAX) throw new CalcException("Matrices go up to 8×8");
        Num[][] d = new Num[n][n];
        for (int r = 0; r < n; r++) {
            for (int c = 0; c < n; c++) d[r][c] = r == c ? Num.ONE : Num.ZERO;
        }
        return new Matrix(d);
    }

    Matrix add(Matrix o, boolean subtract) {
        if (rows != o.rows || cols != o.cols) throw new CalcException("Matrix sizes don't match");
        Num[][] d = new Num[rows][cols];
        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < cols; c++) {
                d[r][c] = subtract ? m[r][c].subtract(o.m[r][c]) : m[r][c].add(o.m[r][c]);
            }
        }
        return new Matrix(d);
    }

    Matrix scale(Num k) {
        Num[][] d = new Num[rows][cols];
        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < cols; c++) d[r][c] = m[r][c].multiply(k);
        }
        return new Matrix(d);
    }

    Matrix multiply(Matrix o) {
        if (cols != o.rows) {
            throw new CalcException("Can't multiply " + size() + " by " + o.size());
        }
        Num[][] d = new Num[rows][o.cols];
        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < o.cols; c++) {
                Num sum = Num.ZERO;
                for (int k = 0; k < cols; k++) sum = sum.add(m[r][k].multiply(o.m[k][c]));
                d[r][c] = sum;
            }
        }
        return new Matrix(d);
    }

    String size() { return rows + "×" + cols; }

    Matrix transpose() {
        Num[][] d = new Num[cols][rows];
        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < cols; c++) d[c][r] = m[r][c];
        }
        return new Matrix(d);
    }

    private void square() {
        if (rows != cols) throw new CalcException("Needs a square matrix");
    }

    Num trace() {
        square();
        Num t = Num.ZERO;
        for (int i = 0; i < rows; i++) t = t.add(m[i][i]);
        return t;
    }

    private double largest() {
        double s = 0;
        for (Num[] r : m) for (Num v : r) s = Math.max(s, v.size());
        return s;
    }

    /** Cheap size of a value that stays exact at any exponent. */
    private static BigDecimal magnitude(Num v) { return v.re.abs().max(v.im.abs()); }

    /**
     * Gaussian elimination state. For each entry it remembers the largest numbers that went into
     * it, so rounding dust can be told from a value that is merely small next to other entries.
     */
    private static final class Work {
        final Num[][] d;
        private final BigDecimal[][] from;
        private final BigDecimal[] rowScale;

        Work(Num[][] data, int pivotColumns) {
            d = data;
            from = new BigDecimal[d.length][];
            rowScale = new BigDecimal[d.length];
            for (int r = 0; r < d.length; r++) {
                from[r] = new BigDecimal[d[r].length];
                rowScale[r] = BigDecimal.ZERO;
                for (int c = 0; c < d[r].length; c++) {
                    from[r][c] = magnitude(d[r][c]);
                    if (c < pivotColumns) rowScale[r] = rowScale[r].max(from[r][c]);
                }
            }
        }

        /** Scaled partial pivoting: the entry largest compared with its own row. -1 if all zero. */
        int pivot(int column, int start) {
            int best = -1;
            for (int r = start; r < d.length; r++) {
                if (d[r][column].isZero()) continue;
                if (best < 0 || magnitude(d[r][column]).multiply(rowScale[best], Num.MC)
                        .compareTo(magnitude(d[best][column]).multiply(rowScale[r], Num.MC)) > 0) {
                    best = r;
                }
            }
            return best;
        }

        void swap(int a, int b) {
            Num[] t = d[a]; d[a] = d[b]; d[b] = t;
            BigDecimal[] u = from[a]; from[a] = from[b]; from[b] = u;
            BigDecimal v = rowScale[a]; rowScale[a] = rowScale[b]; rowScale[b] = v;
        }

        void divideRow(int r, Num by) {
            BigDecimal size = magnitude(by);
            for (int k = 0; k < d[r].length; k++) {
                d[r][k] = d[r][k].divide(by);
                from[r][k] = from[r][k].divide(size, Num.MC);
            }
            rowScale[r] = rowScale[r].divide(size, Num.MC);
        }

        /** Takes f times row "source" from row "target", which clears the given column. */
        void eliminate(int target, int source, Num f, int column) {
            if (f.isZero()) return;
            BigDecimal size = magnitude(f);
            for (int k = 0; k < d[target].length; k++) {
                if (d[source][k].isZero()) continue;
                Num product = f.multiply(d[source][k]);
                Num left = d[target][k].subtract(product);
                BigDecimal before = from[target][k].max(size.multiply(from[source][k], Num.MC));
                from[target][k] = before;
                d[target][k] = magnitude(left).compareTo(before.multiply(CANCELLED, Num.MC)) <= 0
                        ? Num.ZERO : left;
            }
            d[target][column] = Num.ZERO;
        }
    }

    Num determinant() {
        square();
        Work w = new Work(copy(), cols);
        Num det = Num.ONE;
        for (int c = 0; c < cols; c++) {
            int p = w.pivot(c, c);
            if (p < 0) return Num.ZERO;
            if (p != c) {
                w.swap(p, c);
                det = det.negate();
            }
            det = det.multiply(w.d[c][c]);
            for (int r = c + 1; r < rows; r++) {
                w.eliminate(r, c, w.d[r][c].divide(w.d[c][c]), c);
            }
        }
        return tidy(det);
    }

    /** Reduces in place, pivoting only in the first limit columns. Returns the rank. */
    private static int reduce(Work w, int limit) {
        int row = 0;
        for (int c = 0; c < limit && row < w.d.length; c++) {
            int p = w.pivot(c, row);
            if (p < 0) continue;
            w.swap(p, row);
            w.divideRow(row, w.d[row][c]);
            for (int r = 0; r < w.d.length; r++) {
                if (r != row) w.eliminate(r, row, w.d[r][c], c);
            }
            row++;
        }
        return row;
    }

    /** Rounds away dust left in the last digits of the 34 digit working precision. */
    private static Num tidy(Num v) {
        java.math.MathContext mc = new java.math.MathContext(28);
        return Num.of(v.re.round(mc), v.im.round(mc));
    }

    private static Matrix tidy(Num[][] d) {
        for (Num[] r : d) {
            for (int c = 0; c < r.length; c++) r[c] = tidy(r[c]);
        }
        return new Matrix(d);
    }

    Matrix rref() {
        Work w = new Work(copy(), cols);
        reduce(w, cols);
        return tidy(w.d);
    }

    int rank() {
        return reduce(new Work(copy(), cols), cols);
    }

    private Num[][] augmented(Matrix right) {
        Num[][] d = new Num[rows][cols + right.cols];
        for (int r = 0; r < rows; r++) {
            System.arraycopy(m[r], 0, d[r], 0, cols);
            System.arraycopy(right.m[r], 0, d[r], cols, right.cols);
        }
        return d;
    }

    /** The x with this * x = b. */
    Matrix solve(Matrix b) {
        square();
        if (b.rows == 1 && b.cols == rows) b = b.transpose();
        if (b.rows != rows) throw new CalcException("Matrix sizes don't match");
        Work w = new Work(augmented(b), cols);
        if (reduce(w, cols) < rows) {
            throw new CalcException("Matrix is singular (no unique answer)");
        }
        Num[][] x = new Num[rows][b.cols];
        for (int r = 0; r < rows; r++) System.arraycopy(w.d[r], cols, x[r], 0, b.cols);
        return tidy(x);
    }

    Matrix inverse() {
        square();
        return solve(identity(rows));
    }

    Matrix pow(int n) {
        square();
        Matrix base = n < 0 ? inverse() : this;
        Matrix result = identity(rows);
        for (int k = Math.abs(n); k > 0; k >>= 1) {
            if ((k & 1) == 1) result = result.multiply(base);
            if (k > 1) base = base.multiply(base);
        }
        return result;
    }

    private Num[] vector() {
        if (rows != 1 && cols != 1) throw new CalcException("Needs a vector");
        Num[] v = new Num[rows * cols];
        for (int i = 0; i < v.length; i++) v[i] = rows == 1 ? m[0][i] : m[i][0];
        return v;
    }

    Num dot(Matrix o) {
        Num[] a = vector(), b = o.vector();
        if (a.length != b.length) throw new CalcException("Vector lengths don't match");
        Num s = Num.ZERO;
        for (int i = 0; i < a.length; i++) s = s.add(a[i].multiply(b[i]));
        return s;
    }

    Matrix cross(Matrix o) {
        Num[] a = vector(), b = o.vector();
        if (a.length != 3 || b.length != 3) throw new CalcException("Cross product needs 3 values each");
        Num[][] d = new Num[3][1];
        for (int i = 0; i < 3; i++) {
            int j = (i + 1) % 3, k = (i + 2) % 3;
            d[i][0] = a[j].multiply(b[k]).subtract(a[k].multiply(b[j]));
        }
        Matrix result = new Matrix(d);
        return rows == 1 ? result.transpose() : result;
    }

    /** All zero below, or all zero above, the diagonal. */
    private boolean triangular() {
        boolean upper = true, lower = true;
        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < cols; c++) {
                if (r > c && !m[r][c].isZero()) upper = false;
                if (r < c && !m[r][c].isZero()) lower = false;
            }
        }
        return upper || lower;
    }

    /** Eigenvalues as a column, largest real part first. */
    Matrix eigenvalues() {
        square();
        int n = rows;
        Num[] values = new Num[n];
        if (triangular()) {
            for (int i = 0; i < n; i++) values[i] = m[i][i];
        } else if (n == 2) {
            Num t = trace();
            Num det = m[0][0].multiply(m[1][1]).subtract(m[0][1].multiply(m[1][0]));
            Num root = t.multiply(t).subtract(det.multiply(Num.of(4))).sqrt();
            values[0] = t.add(root).divide(Num.of(2));
            values[1] = t.subtract(root).divide(Num.of(2));
            // Subtracting two nearly equal numbers loses the small root; det ÷ big root keeps it.
            int big = magnitude(values[0]).compareTo(magnitude(values[1])) >= 0 ? 0 : 1;
            if (magnitude(values[1 - big]).scaleByPowerOfTen(3).compareTo(magnitude(values[big])) < 0) {
                values[1 - big] = det.divide(values[big]);
            }
        } else {
            Num.Cx[] found = qr();
            double dust = largest() * 1e-11;
            java.math.MathContext mc = new java.math.MathContext(11);
            for (int i = 0; i < n; i++) {
                double re = Math.abs(found[i].r) <= dust ? 0 : found[i].r;
                double im = Math.abs(found[i].i) <= dust ? 0 : found[i].i;
                Num v = Num.complex(re, im);
                values[i] = Num.of(v.re.round(mc), v.im.round(mc));
            }
            // Better to say so than to show 0 for a value lost to rounding.
            for (Num v : values) {
                if (v.isZero() && !determinant().isZero()) {
                    throw new CalcException("Scales differ too much for eig");
                }
            }
        }
        java.util.Arrays.sort(values, new java.util.Comparator<Num>() {
            @Override public int compare(Num a, Num b) {
                int c = b.re.compareTo(a.re);
                return c != 0 ? c : b.im.compareTo(a.im);
            }
        });
        Num[][] d = new Num[n][1];
        for (int i = 0; i < n; i++) d[i][0] = values[i];
        return new Matrix(d);
    }

    /** Shifted QR iteration on the Hessenberg form. */
    private Num.Cx[] qr() {
        int n = rows;
        Num.Cx[][] a = new Num.Cx[n][n];
        for (int r = 0; r < n; r++) {
            for (int c = 0; c < n; c++) {
                if (!m[r][c].fitsDouble()) throw new CalcException("Values too extreme for eig");
                a[r][c] = new Num.Cx(m[r][c].dre(), m[r][c].dim());
            }
        }
        for (int c = 0; c < n - 2; c++) {
            int p = c + 1;
            for (int r = c + 2; r < n; r++) if (a[r][c].abs() > a[p][c].abs()) p = r;
            if (a[p][c].abs() == 0) continue;
            Num.Cx[] t = a[p];
            a[p] = a[c + 1];
            a[c + 1] = t;
            for (Num.Cx[] row : a) {
                Num.Cx s = row[p];
                row[p] = row[c + 1];
                row[c + 1] = s;
            }
            for (int r = c + 2; r < n; r++) {
                Num.Cx f = a[r][c].over(a[c + 1][c]);
                for (int k = 0; k < n; k++) a[r][k] = a[r][k].minus(f.times(a[c + 1][k]));
                for (int k = 0; k < n; k++) a[k][c + 1] = a[k][c + 1].plus(f.times(a[k][r]));
            }
        }
        Num.Cx[] values = new Num.Cx[n];
        int end = n - 1, since = 0;
        for (int iteration = 0; end >= 0; iteration++) {
            if (iteration > 2000) throw new CalcException("Eigenvalues didn't converge");
            int start = end;
            while (start > 0) {
                double near = a[start - 1][start - 1].abs() + a[start][start].abs();
                if (a[start][start - 1].abs() <= 1e-15 * (near == 0 ? largest() : near)) break;
                start--;
            }
            if (start == end) {
                values[end] = a[end][end];
                end--;
                since = 0;
                continue;
            }
            Num.Cx p = a[end - 1][end - 1], q = a[end - 1][end], r = a[end][end - 1], s = a[end][end];
            Num.Cx half = p.minus(s).scale(0.5);
            Num.Cx root = half.times(half).plus(q.times(r)).sqrt();
            Num.Cx one = s.plus(half).plus(root), two = s.plus(half).minus(root);
            Num.Cx shift = one.minus(s).abs() < two.minus(s).abs() ? one : two;
            if (++since % 11 == 0) shift = s.plus(new Num.Cx(r.abs(), r.abs()));
            for (int i = start; i <= end; i++) a[i][i] = a[i][i].minus(shift);
            double[] cs = new double[n];
            Num.Cx[] sn = new Num.Cx[n];
            for (int i = start; i < end; i++) {
                Num.Cx x = a[i][i], y = a[i + 1][i];
                double length = Math.hypot(x.abs(), y.abs());
                if (length == 0) {
                    cs[i] = 1;
                    sn[i] = new Num.Cx(0, 0);
                    continue;
                }
                Num.Cx phase = x.abs() == 0 ? new Num.Cx(1, 0) : x.scale(1 / x.abs());
                cs[i] = x.abs() / length;
                sn[i] = phase.times(y.conj()).scale(1 / length);
                for (int k = i; k <= end; k++) {
                    Num.Cx u = a[i][k], v = a[i + 1][k];
                    a[i][k] = u.scale(cs[i]).plus(sn[i].times(v));
                    a[i + 1][k] = v.scale(cs[i]).minus(sn[i].conj().times(u));
                }
            }
            for (int i = start; i < end; i++) {
                for (int k = start; k <= Math.min(end, i + 1); k++) {
                    Num.Cx u = a[k][i], v = a[k][i + 1];
                    a[k][i] = u.scale(cs[i]).plus(v.times(sn[i].conj()));
                    a[k][i + 1] = v.scale(cs[i]).minus(u.times(sn[i]));
                }
            }
            for (int i = start; i <= end; i++) a[i][i] = a[i][i].plus(shift);
        }
        return values;
    }

    /** [a,b;c,d], readable by the parser. */
    String literal() {
        StringBuilder s = new StringBuilder("[");
        for (int r = 0; r < rows; r++) {
            if (r > 0) s.append(';');
            for (int c = 0; c < cols; c++) {
                if (c > 0) s.append(',');
                s.append(m[r][c].text(15));
            }
        }
        return s.append(']').toString();
    }

    /** Columns padded for a monospace font. */
    String grid(boolean polar, boolean degrees) {
        String[][] t = new String[rows][cols];
        int[] width = new int[cols];
        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < cols; c++) {
                t[r][c] = polar && !m[r][c].isReal() ? m[r][c].polar(degrees, 6) : m[r][c].text(8);
                width[c] = Math.max(width[c], t[r][c].length());
            }
        }
        StringBuilder s = new StringBuilder();
        for (int r = 0; r < rows; r++) {
            if (r > 0) s.append('\n');
            s.append("[ ");
            for (int c = 0; c < cols; c++) {
                if (c > 0) s.append("  ");
                for (int k = t[r][c].length(); k < width[c]; k++) s.append(' ');
                s.append(t[r][c]);
            }
            s.append(" ]");
        }
        return s.toString();
    }

    @Override public String toString() { return literal(); }
}
