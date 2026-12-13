package com.flickcalc.app;

/** Key layouts. Tokens starting with @ are commands, everything else is typed. */
final class Keypads {
    static final String DELETE = "@del", CLEAR = "@ac", EQUALS = "@eq", SIGN = "@sign",
            NEXT = "@next", PREVIOUS = "@prev", DONE = "@done", EDIT = "@edit";

    private static final String MINUS = "−", TIMES = "×", DIVIDE = "÷",
            ROOT = "√(", CUBE_ROOT = "∛(", PI = "π", INVERSE = "^(−1)";

    private Keypads() {}

    private static Key delete() { return Key.fn("⌫", DELETE).up("AC", CLEAR); }
    private static Key minus() { return Key.fn(MINUS, MINUS).up("±", SIGN); }
    private static Key divide() { return Key.fn(DIVIDE, DIVIDE).up("mod", "mod"); }
    private static Key point() { return Key.num(".").up("EXP", "E"); }
    private static Key brackets() { return Key.fn("( )", "()").left("(", "(").right(")", ")"); }

    static Key[][] scientific() {
        return new Key[][] {
            {
                Key.fn("∫", "∫(").right("∞", "∞"),
                Key.fn("d/dx", "d/dx("),
                Key.fn("Σ", "Σ(").up("Π", "Π("),
                Key.fn("x", "x"),
                Key.fn(",", ",").up(";", ";").left("[", "[").right("]", "]"),
            }, {
                Key.fn("sin", "sin(").up("asin", "asin(").left("sinh", "sinh(").right("asinh", "asinh("),
                Key.fn("cos", "cos(").up("acos", "acos(").left("cosh", "cosh(").right("acosh", "acosh("),
                Key.fn("tan", "tan(").up("atan", "atan(").left("tanh", "tanh(").right("atanh", "atanh("),
                Key.fn(PI, PI).up("e", "e").left("arg", "arg(").right("conj", "conj("),
                Key.fn("i", "i").up("∠", "∠").left("Re", "re(").right("Im", "im("),
            }, {
                Key.fn("√", ROOT).up("∛", CUBE_ROOT).left("|x|", "abs("),
                Key.fn("xʸ", "^").up("x²", "^2").left("x³", "^3").right("1/x", INVERSE),
                Key.fn("ln", "ln(").up("eˣ", "e^("),
                Key.fn("log", "log(").up("10ˣ", "10^(").left("log₂", "log2("),
                brackets(),
            }, {
                Key.num("7"), Key.num("8"), Key.num("9"), delete(), Key.accent("AC", CLEAR),
            }, {
                Key.num("4"), Key.num("5"), Key.num("6"), Key.fn(TIMES, TIMES), divide(),
            }, {
                Key.num("1"), Key.num("2"), Key.num("3"), Key.fn("+", "+"), minus(),
            }, {
                Key.num("0"), point(),
                Key.fn("n!", "!").up("%", "%").left("nCr", "nCr(").right("nPr", "nPr("),
                Key.fn("Ans", "Ans"), Key.accent("=", EQUALS),
            },
        };
    }

    private static Key variable(String name, int index) {
        return Key.accent(name, name).up("edit", EDIT + index);
    }

    static Key[][] matrix() {
        return new Key[][] {
            {
                variable("A", 0), variable("B", 1), variable("C", 2), variable("D", 3),
                Key.fn("Ans", "Ans"),
            }, {
                Key.fn("det", "det("),
                Key.fn("inv", "inv("),
                Key.fn("Aᵀ", "ᵀ"),
                Key.fn("rref", "rref(").up("rank", "rank(").left("trace", "tr(").right("Iₙ", "identity("),
                Key.fn("eig", "eig("),
            }, {
                Key.fn("solve", "solve("),
                Key.fn("dot", "dot(").up("cross", "cross("),
                Key.fn("[", "[").up("]", "]"),
                Key.fn(",", ",").up(";", ";"),
                brackets(),
            }, {
                Key.num("7"), Key.num("8"), Key.num("9"), delete(), Key.accent("AC", CLEAR),
            }, {
                Key.num("4"), Key.num("5"), Key.num("6"), Key.fn(TIMES, TIMES), divide(),
            }, {
                Key.num("1"), Key.num("2"), Key.num("3"), Key.fn("+", "+"), minus(),
            }, {
                Key.num("0"), point(),
                Key.fn("xʸ", "^").up("x²", "^2").right("x⁻¹", INVERSE),
                Key.fn("i", "i"), Key.accent("=", EQUALS),
            },
        };
    }

    /** Plain number pad for the converter. */
    static Key[][] dialpad(boolean tool) {
        return new Key[][] {
            {Key.num("7"), Key.num("8"), Key.num("9"), Key.fn("⌫", DELETE)},
            {Key.num("4"), Key.num("5"), Key.num("6"), Key.fn("AC", CLEAR)},
            {Key.num("1"), Key.num("2"), Key.num("3"), Key.fn("±", SIGN)},
            {Key.num("00"), Key.num("0"), Key.num("."), Key.accent(tool ? "Next" : "⇅", NEXT)},
        };
    }

    /** Number pad of the matrix editor. */
    static Key[][] cells() {
        return new Key[][] {
            {Key.num("7"), Key.num("8"), Key.num("9"), delete()},
            {Key.num("4"), Key.num("5"), Key.num("6"), minus()},
            {Key.num("1"), Key.num("2"), Key.num("3"), Key.fn(DIVIDE, DIVIDE).up("√", ROOT)},
            {Key.num("0"), Key.num("."), Key.fn("i", "i"), Key.fn("+", "+")},
            {
                Key.fn("AC", CLEAR), brackets(),
                Key.fn("Next", NEXT).up("Prev", PREVIOUS), Key.accent("Done", DONE),
            },
        };
    }
}
