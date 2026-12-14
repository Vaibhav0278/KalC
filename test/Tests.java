import com.flickcalc.app.*;
import java.math.BigDecimal;

public class Tests {
    static int passed, failed;

    static void eq(String name, String expected, String actual) {
        if (expected.equals(actual)) passed++;
        else { failed++; System.out.println("FAIL " + name + "  expected " + expected + "  got " + actual); }
    }

    static Engine.Env env() {
        Engine.Env env = new Engine.Env(5000);
        env.ans = Engine.evaluate("-5", new Engine.Env(5000));
        env.matrices[0] = m("[1,2;3,4]");
        env.matrices[1] = m("[5;6]");
        env.matrices[2] = m("[2,0,0;0,3,4;0,4,9]");
        return env;
    }

    static Matrix m(String s) { return (Matrix) Engine.evaluate(s, new Engine.Env(5000)); }

    static String calc(String e, Engine.Env env) {
        try { return Engine.evaluate(e, env).toString(); }
        catch (CalcException x) { return "!" + x.getMessage(); }
    }

    static void c(String e, String expected) { eq(e, expected, calc(e, env())); }

    static void rad(String e, String expected) {
        Engine.Env env = env();
        env.degrees = false;
        eq(e, expected, calc(e, env));
    }

    static String type(String... keys) {
        Editor.State s = new Editor.State("", 0);
        for (String k : keys) {
            if (k.equals("BS")) s = Editor.backspace(s);
            else if (k.equals("SIGN")) s = Editor.toggleSign(s);
            else s = Editor.insert(s, k);
        }
        return s.text;
    }

    public static void main(String[] args) {
        // arithmetic carried over from version 1
        c("2+3×4", "14");
        c("0.1+0.2", "0.3");
        c("1÷3×3", "1");
        c("123456789×987654321", "121932631112635269");
        c("−2^2", "-4");
        c("2^−1", "0.5");
        c("2^3^2", "512");
        c("200+10%", "220");
        c("200−10%", "180");
        c("200×10%", "20");
        c("100+10%+10%", "121");
        c("5!", "120");
        c("sin(30)", "0.5");
        c("sin(180)", "0");
        c("tan(90)", "!Undefined");
        c("asin(1)", "90");
        c("√(16)", "4");
        c("∛(−8)", "-2");
        c("ln(e)", "1");
        c("log(1000)", "3");
        c("2π", "6.28318530717959");
        c("2(3+1)", "8");
        c("(1+2", "3");
        c("1+2)", "!Syntax error");
        c("nCr(5,2)", "10");
        c("nPr(5,2)", "20");
        c("2nCr(5,2)", "20");
        c("nCr(5,2)+nPr(4,2)", "22");
        c("nCr(nCr(4,2),2)", "15");
        c("nCr(52,5)", "2598960");
        c("Σ(nCr(4,x),0,4)", "16");
        c("nCr(2,5)", "!r is larger than n");
        c("nCr(5)", "!nCr takes 2 values");
        c("5nCr2", "!Syntax error");
        eq("delete nCr", "2", type("2", "nCr(", "BS"));
        eq("typed nCr", "nCr(5,2)", type("nCr(", "5", ",", "2", "()"));
        eq("hint nPr", "true", "" + Editor.hint("nPr(5,", 6).startsWith("nPr("));
        c("10mod3", "1");
        c("1÷0", "!Can't divide by zero");
        c("Ans^2", "25");
        c("10^30", "1E30");
        c("9^9^9", "!Number too large");
        c("5+", "!Incomplete");
        eq("deep", "!Expression too deep", calc(new String(new char[5000]).replace('\0', '(') + "1", env()));

        // complex numbers
        c("√(−4)", "2i");
        c("i^2", "-1");
        c("(1+2i)(3−4i)", "11+2i");
        c("(1+i)÷(1−i)", "i");
        c("(3+4i)×(3−4i)", "25");
        c("abs(3+4i)", "5");
        c("arg(1+i)", "45");
        c("conj(2+3i)", "2-3i");
        c("re(2+3i)", "2");
        c("im(2+3i)", "3");
        rad("e^(iπ)", "-1");
        c("2∠90", "2i");
        c("(1+i)^10", "32i");
        c("ln(−1)", "3.14159265358979i");
        rad("asin(2)", "1.5707963267949-1.31695789692482i");
        c("ln(0)", "!Undefined");

        // matrices
        c("A+A", "[2,4;6,8]");
        c("A×A", "[7,10;15,22]");
        c("A×B", "[17;39]");
        c("2A", "[2,4;6,8]");
        c("Aᵀ", "[1,3;2,4]");
        c("A^2", "[7,10;15,22]");
        c("A^−1", "[-2,1;1.5,-0.5]");
        c("inv(A)", "[-2,1;1.5,-0.5]");
        c("A÷A", "[1,0;0,1]");
        c("det(A)", "-2");
        c("det(C)", "22");
        c("tr(C)", "14");
        c("rank([1,2;2,4])", "1");
        c("rref([1,2,3;4,5,6;7,8,9])", "[1,0,-1;0,1,2;0,0,0]");
        c("solve(A,B)", "[-4;4.5]");
        c("eig(C)", "[11;2;1]");
        c("eig([2,1;1,2])", "[3;1]");
        c("eig([0,−1;1,0])", "[i;-i]");
        c("eig([2,0,0;0,0,−1;0,1,0])", "[2;i;-i]");
        c("eig([4,1,2;1,3,0;2,0,5])", eig3());
        c("identity(2)", "[1,0;0,1]");
        c("dot([1,2,3],[4,5,6])", "32");
        c("cross([1,0,0],[0,1,0])", "[0,0,1]");
        c("rank([1,i;i,−1])", "1");
        c("det([1E20,i;i,1E-10])", "10000000001");
        // values far outside what double can hold
        c("√(10^1000)", "1E500");
        c("√(10^(−1000))", "1E-500");
        c("√(−(10^1000))", "(1E500)i");
        c("∛(10^900)", "1E300");
        c("ln(10^1000)", "2302.58509299405");
        c("log(10^(−1000))", "-1000");
        c("log2(2^2000)", "2000");
        c("abs(10^400+10^400i)", "1.4142135623731E400");
        c("arg(10^500+10^400i)", "5.72957795130823E-99");
        c("(10^1000)^(−1)", "1E-1000");
        c("(10^(−1000))^2", "1E-2000");
        c("(10^1000)^0.5", "1E500");
        c("10^1000.5", "3.16227766016838E1000");
        c("e^(2000.5)", "6.39898434173639E868");
        c("sinh(1000)", "9.85035557008476E433");
        c("sinh(−1000)", "-9.85035557008476E433");
        c("atan(10^1000)", "90");
        c("tanh(10^1000)", "1");
        c("sin(10^100)", "-0.984807753012208");
        c("asin(10^1000)", "!Too large for asin");
        rad("sin(10^100)", "!Angle too large");
        rad("sin(10^(−20))", "1E-20");
        c("sin(10^(−20))", "1.74532925199433E-22");
        c("sin(180)", "0");
        c("(10^4000)^2", "!Number too large");
        c("eig([10^400,1;1,1])", "[1E400;1]");
        c("eig([10^400,1,1;1,1,1;1,1,2])", "!Values too extreme for eig");
        // converter tools
        eq("bmi", "BMI 22.9\nAdult range: Healthy range", Tools.result(Tools.BMI, new double[] {70, 175}));
        eq("bmi zero", "Weight and height must be above zero", Tools.result(Tools.BMI, new double[] {70, 0}));
        eq("discount", "You pay 75.00\nYou save 25.00", Tools.result(Tools.DISCOUNT, new double[] {100, 25}));
        eq("discount 0", "You pay 80.00\nYou save 0.00", Tools.result(Tools.DISCOUNT, new double[] {80, 0}));
        eq("discount 100", "You pay 0.00\nYou save 80.00", Tools.result(Tools.DISCOUNT, new double[] {80, 100}));
        eq("discount over", "Discount must be from 0 to 100%", Tools.result(Tools.DISCOUNT, new double[] {80, 101}));
        eq("discount under", "Discount must be from 0 to 100%", Tools.result(Tools.DISCOUNT, new double[] {80, -1}));
        eq("negative price", "Price can't be negative", Tools.result(Tools.DISCOUNT, new double[] {-80, 10}));
        eq("negative unit price", "Prices can't be negative", Tools.result(Tools.UNIT_PRICE, new double[] {-1, 2, 3, 4}));
        eq("zero amount", "Amounts must be above zero", Tools.result(Tools.UNIT_PRICE, new double[] {1, 0, 3, 4}));
        eq("unit price", "A: 5 per unit\nB: 3 per unit\nB is cheaper", Tools.result(Tools.UNIT_PRICE, new double[] {10, 2, 9, 3}));
        // every symbol on a key has a name a screen reader can say
        eq("spoken", "Inverse sine", Spoken.name("asin"));
        eq("spoken digit", "7", Spoken.name("7"));
        // the divide key types "/"
        eq("typed divide", "8/2", type("8", "/", "2"));
        eq("divide replaces plus", "8/", type("8", "+", "/"));
        eq("negative divisor", "8/−2", type("8", "/", "−", "2"));
        eq("derivative then divide", "d/dx(x)/2", type("d/dx(", "x", "()", "/", "2"));
        eq("derivative deletes whole", "", type("d/dx(", "BS"));
        c("8/2", "4");
        // a background result is delivered by exactly one side, whatever the order
        Handoff quick = new Handoff(true);   // work ends while the screen still waits
        eq("quick: worker posts", "false", "" + quick.workerMustPost());
        Handoff slow = new Handoff(true);    // screen gives up first
        eq("slow: screen leaves it", "true", "" + slow.giveUp());
        eq("slow: worker posts", "true", "" + slow.workerMustPost());
        Handoff close = new Handoff(true);   // work ends just as the wait times out
        eq("close: worker posts", "false", "" + close.workerMustPost());
        eq("close: screen leaves it", "false", "" + close.giveUp());
        eq("never waited", "true", "" + new Handoff(false).workerMustPost());

        // tools never fail on values too big for double
        for (double bad : new double[] {Double.POSITIVE_INFINITY, Double.NaN, 1e300, -1e300, 1e-300}) {
            for (int tool = 0; tool < 3; tool++) {
                eq("tool " + tool + " with " + bad, "Number too large or too small",
                        Tools.result(tool, new double[] {bad, 10, 10, 10}));
            }
        }
        // a calculation can be abandoned, and time is counted from its start
        Engine.Env stopped = env();
        stopped.cancel();
        eq("cancelled", "!Cancelled", calc("1+1", stopped));
        final Engine.Env busy = new Engine.Env(60000);
        new Thread() {
            @Override public void run() {
                try { Thread.sleep(50); } catch (InterruptedException ignored) {}
                busy.cancel();
            }
        }.start();
        long began = System.currentTimeMillis();
        eq("cancel while running", "!Cancelled",
                calc("Σ(Σ(x^0.5,1,100000),1,100000)", busy));
        eq("cancel is prompt", "true", "" + (System.currentTimeMillis() - began < 5000));
        Engine.Env queued = new Engine.Env(200);
        try { Thread.sleep(300); } catch (InterruptedException ignored) {}
        eq("waiting in a queue costs no time", "2", calc("1+1", queued));
        // size limits
        StringBuilder big = new StringBuilder("1");
        while (big.length() < 200000) big.append("+1");
        eq("huge input", "!Expression too large", calc(big.toString(), env()));
        String nine = "1,1,1,1,1,1,1,1,1";
        c("[" + nine + "]", "!Matrices go up to 8×8");
        c("[" + nine.replace(',', ';') + "]", "!Matrices go up to 8×8");
        c("sin(" + nine + ")", "!Too many values");
        String row = "1,2,3,4,5,6,7,8";
        eq("8x8 still parses", "8×8 ok", calc("rank([" + (row + ";").repeat(7) + row + "])",
                env()).equals("1") ? "8×8 ok" : "no");
        // entries of very different sizes
        c("det([1E20,0;0,1E-10])", "10000000000");
        c("inv([1E20,0;0,1E-10])", "[1E-20,0;0,10000000000]");
        c("rank([1E20,0;0,1E-10])", "2");
        c("inv([1E30,0;0,1])", "[1E-30,0;0,1]");
        c("solve([1E20,0;0,1E-10],[1E20;1E-10])", "[1;1]");
        c("rref([1E20,0;0,1E-10])", "[1,0;0,1]");
        c("det([1E20,1E20;1,2])", "100000000000000000000");
        c("det([1E-20,1;1,1])", "-1");
        c("eig([1E20,0;0,1E-10])", "[100000000000000000000;1E-10]");
        c("eig([1E20,0,0;0,1,0;0,0,1E-10])", "[100000000000000000000;1;1E-10]");
        c("eig([1E20,1;1,1E-10])", "[100000000000000000000;9.999999999E-11]");
        // rounding dust still counts as zero
        c("det([1,2,3;4,5,6;7,8,9])", "0");
        c("rank([1÷3,2÷3;1,2])", "1");
        c("det([√(2),2;1,√(2)])", "0");
        c("rank([1E20,2E20;1,2])", "1");
        c("inv([1,2;2,4])", "!Matrix is singular (no unique answer)");
        c("A+1", "!Can't add a number to a matrix");
        c("A×C", "!Can't multiply 2×2 by 3×3");
        c("D", "!Matrix D is not set");
        c("[1,2;3]", "!Rows differ in length");

        // sums and products
        c("Σ(x,1,100)", "5050");
        c("Σ(x^2,1,10)", "385");
        c("Π(x,1,5)", "120");
        c("Σ(1÷x!,0,20)", "2.71828182845905");
        c("Σ(x,5,1)", "0");
        c("Σ(x,1,1000000)", "!Too many terms");
        c("x+1", "x+1");
        c("2x+3x", "5x");

        // definite integrals (always radians, even with DEG selected)
        c("∫(x^2,0,3)", "9");
        c("∫(sin(x),0,π)", "2");
        c("∫(1÷x,1,e)", "1");
        c("∫(1÷√(x),0,1)", "2");
        c("∫(ln(x),0,1)", "-1");
        c("∫(e^(−x),0,∞)", "1");
        c("∫(e^(−x^2),−∞,∞)", "1.77245385091");
        c("∫(1÷(1+x^2),−∞,∞)", "3.14159265359");
        c("∫(x,3,0)", "-4.5");
        c("∫(1÷x,0,1)", "!Integral doesn't converge");
        c("∫(1÷x,−1,1)", "!Integral doesn't converge");
        c("∫(1÷x^2,−1,2)", "!Integral doesn't converge");
        c("∫(x,0,∞)", "!Integral doesn't converge");
        c("Σ(∫(x,0,1),1,3)", "1.5");
        c("∫(sin(x)÷x,−1,1)", "1.89216614073");
        c("∫(1÷√(1−x^2),0,1)", "1.57079632679");

        // derivatives
        c("d/dx(x^2,3)", "6");
        c("d/dx(sin(x),0)", "1");
        c("d/dx(ln(x),2)", "0.5");
        c("d/dx(x^3)", "3x^2");
        c("d/dx(sin(x))", "cos(x)");
        c("d/dx(cos(2x))", "−2sin(2x)");
        c("d/dx(e^(x^2))", "2x×e^(x^2)");
        c("d/dx(ln(x))", "1/x");
        c("d/dx(d/dx(x^4))", "12x^2");
        c("d/dx(x^3)×2", "6x^2");
        c("d/dx(ln(x),0)", "!Undefined");

        // antiderivatives; each is also checked inside the app by differentiating it
        String[] integrands = {
            "x", "x^2", "3x^2+2x+1", "1÷x", "1÷x^2", "√(x)", "x^(−0.5)", "(2x+1)^3", "1÷(3x+2)",
            "sin(x)", "cos(3x)", "tan(x)", "e^x", "e^(2x+1)", "2^x", "ln(x)", "log(x)", "sinh(x)",
            "cosh(2x)", "tanh(x)", "asin(x)", "acos(x)", "atan(x)", "sin(x)^2", "cos(x)^2", "tan(x)^2",
            "sin(x)^3", "1÷cos(x)^2", "1÷sin(x)^2", "1÷cos(x)", "1÷sin(x)", "1÷(1+x^2)", "1÷(x^2−4)",
            "1÷(x^2+2x+5)", "1÷√(1−x^2)", "1÷√(x^2+1)", "1÷√(4−x^2)", "x÷(x^2+1)", "x^2÷(x^2+1)",
            "(x+1)÷(x^2+1)", "x÷(x+1)", "x×e^(x^2)", "sin(x)×cos(x)", "ln(x)÷x", "x×√(1+x^2)",
            "x÷√(1−x^2)", "cos(x)×e^(sin(x))", "x×e^x", "x^2×e^x", "x×sin(x)", "x^2×cos(2x)",
            "x×ln(x)", "x^2×ln(x)", "ln(x)^2", "e^x×sin(x)", "e^(2x)×cos(3x)", "(x+1)^2", "x(x−1)",
            "x×cos(x^2)", "sin(x)^2×cos(x)", "π×x", "5",
        };
        for (String f : integrands) {
            String r = calc("∫(" + f + ")", env());
            if (r.startsWith("!") || !r.endsWith(" + C")) {
                failed++;
                System.out.println("FAIL no antiderivative for " + f + ": " + r);
                continue;
            }
            passed++;
            // Independent check: the area between two points must equal F(b) - F(a).
            String body = r.substring(0, r.length() - 4);
            String area = calc("∫(" + f + ",0.2,0.9)", env());
            Engine.Env env = env();
            env.degrees = false;
            String difference = calc("Σ(" + body + ",1,1)", env);   // parses, x bound
            if (difference.startsWith("!")) { failed++; System.out.println("FAIL unreadable " + body + " " + difference); }
            String hi = body.replace("x", "(0.9)"), lo = body.replace("x", "(0.2)");
            String byFormula = calc("(" + hi + ")−(" + lo + ")", env);
            eq("area of " + f + " via " + body, "true", "" + close(area, byFormula));
        }
        c("∫(x^2)", "x^3/3 + C");
        c("∫(sin(x))", "−cos(x) + C");
        c("∫(e^(x^2))", "!No formula found. Add limits: ∫(f, from, to)");
        c("∫(sin(x)÷x)", "!No formula found. Add limits: ∫(f, from, to)");

        // editing
        eq("replace op", "5+", type("5", "×", "+"));
        eq("negative operand", "5×−", type("5", "×", "−"));
        eq("leading op ignored", "", type("×"));
        eq("after comma", "∫(x,−", type("∫(", "x", ",", "×", "−"));
        eq("smart paren", "2×(3+1)", type("2", "×", "()", "3", "+", "1", "()"));
        eq("paren after comma", "Σ(x,(", type("Σ(", "x", ",", "()"));
        eq("one dot", "1.5", type("1", ".", "5", "."));
        eq("delete function", "2", type("2", "d/dx(", "BS"));
        eq("delete det", "", type("det(", "BS"));
        eq("sign", "3+(−4", type("3", "+", "4", "SIGN"));
        eq("hint integral", "true", "" + Editor.hint("2+∫(x^2,", 8).startsWith("∫("));
        eq("hint closed", "", Editor.hint("∫(x,0,1)", 8));
        eq("hint inner", "true", "" + Editor.hint("∫(sin(x),", 9).startsWith("∫("));

        eq("tap", "0", "" + Flick.direction(3, -4, 20));
        eq("up", "2", "" + Flick.direction(5, -40, 20));
        eq("left", "1", "" + Flick.direction(-40, 5, 20));

        for (Units.Category k : Units.ALL) {
            for (int i = 0; i < k.units.length; i++) {
                double back = Units.convert(k, Units.convert(k, 123.456, 0, i), i, 0);
                eq("roundtrip " + k.name + " " + k.units[i], "true", "" + (Math.abs(back - 123.456) < 1e-6));
            }
        }
        eq("freezing point", "0.0", "" + Units.convert(Units.ALL[4], 32, 1, 0));

        System.out.println(passed + " passed, " + failed + " failed");
        if (failed > 0) System.exit(1);
    }

    static String eig3() { return "[6.6690790883;3.4760236029;1.8548973088]"; }

    static boolean close(String a, String b) {
        try {
            double x = Double.parseDouble(a), y = Double.parseDouble(b);
            return Math.abs(x - y) < 1e-8 * (1 + Math.abs(x));
        } catch (NumberFormatException e) {
            System.out.println("  values: " + a + " | " + b);
            return false;
        }
    }
}
