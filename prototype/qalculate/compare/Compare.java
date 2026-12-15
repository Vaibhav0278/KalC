// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Vaibhav0278
// Runs the calculations in KalC's own tests through libqalculate, behind KalC's parser, and
// reports where the answers differ. KalC's tests hold the reference answers.
//   java Compare <path to test/Tests.java> <known-differences.tsv> <repl> <definitions>
import com.flickcalc.app.*;

import java.io.*;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.regex.*;

public class Compare {

    static QalcBackend.Solver solver;
    static final Map<String, Integer> counts = new TreeMap<>();
    static final List<String[]> differences = new ArrayList<>();

    public static void main(String[] args) throws IOException {
        Process repl = new ProcessBuilder(args[2], args[3])
                .redirectError(ProcessBuilder.Redirect.INHERIT).start();
        Writer in = new OutputStreamWriter(repl.getOutputStream(), StandardCharsets.UTF_8);
        BufferedReader out = new BufferedReader(
                new InputStreamReader(repl.getInputStream(), StandardCharsets.UTF_8));
        solver = (expression, exact) -> {
            try {
                in.write((exact ? "exact" : "approx") + "\t" + expression + "\n");
                in.flush();
                String line = out.readLine();
                if (line == null) throw new IllegalStateException("repl stopped on " + expression);
                return line.split("\t", -1);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        };

        String source = new String(Files.readAllBytes(Paths.get(args[0])), StandardCharsets.UTF_8);
        Matcher m = Pattern.compile("(?m)^\\s*(c|rad)\\(\"([^\"]*)\", \"([^\"]*)\"\\);").matcher(source);
        while (m.find()) compare(m.group(2), m.group(1).equals("c"), m.group(3));
        extras();
        antiderivatives(source);
        in.close();

        StringBuilder summary = new StringBuilder();
        counts.forEach((k, v) -> summary.append(k).append(": ").append(v).append("   "));
        System.out.println(summary);
        for (String[] d : differences) System.out.println(String.join("  |  ", d));

        // The build fails when the list of differences changes, in either direction.
        Set<String> known = new TreeSet<>(), found = new TreeSet<>();
        for (String line : Files.readAllLines(Paths.get(args[1]), StandardCharsets.UTF_8)) {
            if (!line.isEmpty() && !line.startsWith("#")) known.add(line);
        }
        for (String[] d : differences) found.add(d[0] + "\t" + d[1]);
        boolean same = known.equals(found);
        for (String s : found) if (!known.contains(s)) System.out.println("NEW difference: " + s);
        for (String s : known) if (!found.contains(s)) System.out.println("GONE: " + s);
        System.exit(same ? 0 : 1);
    }

    static Engine.Env env(boolean degrees) {
        Engine.Env env = new Engine.Env(60000);
        env.degrees = degrees;
        env.ans = Engine.evaluate("-5", new Engine.Env(5000));
        env.matrices[0] = (Matrix) Engine.evaluate("[1,2;3,4]", new Engine.Env(5000));
        env.matrices[1] = (Matrix) Engine.evaluate("[5;6]", new Engine.Env(5000));
        env.matrices[2] = (Matrix) Engine.evaluate("[2,0,0;0,3,4;0,4,9]", new Engine.Env(5000));
        return env;
    }

    static void record(String kind, String expression, String kalc, String qalculate) {
        counts.merge(kind, 1, Integer::sum);
        if (!kind.startsWith("same")) {
            differences.add(new String[] {kind, expression, "KalC " + kalc, "Qalculate " + qalculate});
        }
    }

    static void compare(String expression, boolean degrees, String expected) {
        if (expected.equals("\" + nine + \"")) return;
        boolean kalcRejects = expected.startsWith("!");
        Object value;
        try {
            value = QalcBackend.evaluate(expression, env(degrees), solver);
        } catch (CalcException e) {
            String why = e.getMessage().replace('\n', ' ');
            record(kalcRejects ? "same (both refuse)" : "refused", expression, expected, why);
            return;
        }
        String got = value.toString();
        if (kalcRejects) {
            record("ANSWERS WHAT KALC REFUSES", expression, expected, got);
        } else if (got.equals(expected) || close(expected, got)
                || (value instanceof QalcBackend.Symbols && sameFormula(expected, got, degrees))) {
            record("same", expression, expected, got);
        } else {
            record("DIFFERENT", expression, expected, got);
        }
    }

    /**
     * Cases KalC's tests do not have, aimed at what a translation can get wrong: nesting, degrees
     * and signs. KalC's engine supplies the reference answer.
     */
    static void extras() {
        String[] both = {
            "Σ(Σ(x,1,3),1,2)", "Σ(Π(x,1,3)×x,1,3)", "Π(Σ(x,1,x),1,3)", "Σ(x×∫(x,0,1),1,3)",
            "Σ(x×Σ(x,1,2)+x,1,3)", "Σ(d/dx(x^2),1,3)", "Σ(d/dx(x^2,3)+x,1,2)",
            "∫(Σ(x,1,3)×x,0,1)", "∫(x×∫(x,0,2),0,1)", "d/dx(x×Σ(x,1,3),2)",
            "d/dx(∫(x,0,1)×x^2,3)", "sin(90)+∫(sin(x),0,π)", "d/dx(sin(x),0)+sin(30)",
            "Σ(sin(30×x),1,3)", "asin(0.5)×2", "atan(1)+acos(0)", "tan(45)", "tan(90)", "sin(−270)",
            "sin(10^7)", "cos(360×10^9+60)", "sin(i)", "2∠180", "2∠(−90)", "arg(−1)",
            "−7mod3", "7mod−3", "7.5mod2", "2^−2^2", "(−8)^(1÷3)", "√(2)×√(2)−2", "0^0",
            "5÷(2−2)", "(−3)!", "2.5!", "nCr(5.5,2)", "nPr(3,4)", "50%×50%", "100−10%×2",
            "Ans×Ans+Ans", "A×Ans", "trn(B)×B", "A−A×2", "det(A×A)", "tr(A)", "rank(A)",
            "solve(A,[1,0;0,1])", "dot(B,B)", "cross([1,2,3],[4,5,6])", "identity(3)×2",
            "A^0", "A^(−2)", "rref([0,1;1,0])", "[i,1;1,i]×[1;i]", "conj([1,2])", "abs(A)",
            "A÷0", "B×B", "Σ(x,1,2.5)", "Π(x,3,1)",
        };
        for (boolean degrees : new boolean[] {true, false}) {
            for (String e : both) {
                String reference;
                try {
                    reference = Engine.evaluate(e, env(degrees)).toString();
                } catch (CalcException x) {
                    reference = "!" + x.getMessage();
                }
                compare(e, degrees, reference);
            }
        }
    }

    /** Numbers, or matrices in KalC's notation, within one part in 10^9. */
    static boolean close(String a, String b) {
        try {
            Object x = Engine.evaluate(a, new Engine.Env(5000));
            Object y = Engine.evaluate(b, new Engine.Env(5000));
            if (x instanceof Formula || y instanceof Formula) return false;
            if (x instanceof Matrix && y instanceof Matrix) {
                String[] p = x.toString().split("[\\[\\],;]+"), q = y.toString().split("[\\[\\],;]+");
                if (p.length != q.length) return false;
                for (int i = 0; i < p.length; i++) {
                    if (!p[i].equals(q[i]) && !close(p[i], q[i])) return false;
                }
                return x.toString().replaceAll("[^,;]", "").equals(y.toString().replaceAll("[^,;]", ""));
            }
            if (!(x instanceof Num && y instanceof Num)) return false;
            Engine.Env env = new Engine.Env(5000);
            env.ans = x;
            double size = Double.parseDouble(Engine.evaluate("abs(Ans)", env).toString());
            Object difference = Engine.evaluate(
                    "abs((" + a + ")−(" + b + "))", new Engine.Env(5000));
            double d = Double.parseDouble(difference.toString());
            return d <= 1e-9 * (size > 1 || size == 0 ? Math.max(size, 1) : size);
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** libqalculate's formula with a value for x, worked out by libqalculate itself. */
    static String at(String formula, String x) {
        // The constant of integration can sit anywhere in libqalculate's formula.
        String f = formula.replaceAll("(?<![A-Za-z_])C(?![A-Za-z_])", "(0)")
                .replaceAll("(?<![A-Za-z_])x(?![A-Za-z_])", "(" + x + ")");
        String[] r = solver.solve(f, false);
        return r[0].equals("0") ? r[1].replace('−', '-') : "?";
    }

    static String kalcAt(String formula, String x, boolean degrees) {
        try {
            return Engine.evaluate(formula.replace(" + C", "").replace("x", "(" + x + ")"),
                    env(degrees)).toString();
        } catch (CalcException e) {
            return "!" + e.getMessage();
        }
    }

    static boolean sameFormula(String kalc, String qalculate, boolean degrees) {
        boolean constant = qalculate.matches("(?s).*(?<![A-Za-z_])C(?![A-Za-z_]).*");
        if (kalc.endsWith(" + C") != constant) return false;
        if (kalc.endsWith(" + C")) {
            // Constants may differ, so compare the change between two points.
            String a = "(" + kalcAt(kalc, "0.9", false) + ")−(" + kalcAt(kalc, "0.2", false) + ")";
            String b = "(" + at(qalculate, "0.9") + ")−(" + at(qalculate, "0.2") + ")";
            return close(a, b);
        }
        return close(kalcAt(kalc, "0.3", false), at(qalculate, "0.3"))
                && close(kalcAt(kalc, "0.7", false), at(qalculate, "0.7"));
    }

    /** KalC's list of integrands, each checked against KalC's numerical integral. */
    static void antiderivatives(String source) {
        int from = source.indexOf("String[] integrands = {"), to = source.indexOf("};", from);
        Matcher m = Pattern.compile("\"([^\"]*)\"").matcher(source.substring(from, to));
        while (m.find()) {
            String f = m.group(1), expression = "∫(" + f + ")";
            String area = Engine.evaluate("∫(" + f + ",0.2,0.9)", env(false)).toString();
            Object value;
            try {
                value = QalcBackend.evaluate(expression, env(false), solver);
            } catch (CalcException e) {
                record("refused", expression, "formula", e.getMessage().replace('\n', ' '));
                continue;
            }
            String formula = value.toString();
            String change = "(" + at(formula, "0.9") + ")−(" + at(formula, "0.2") + ")";
            if (close(area, change)) record("same", expression, area, formula);
            else record("unconfirmed formula", expression, area, formula);
        }
    }
}
