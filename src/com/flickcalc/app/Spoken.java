package com.flickcalc.app;

/** What a screen reader should say for a key label that is a symbol or abbreviation. */
public final class Spoken {
    private static final String[] NAMES = {
        "⌫", "Delete", "AC", "Clear", "( )", "Brackets", "÷", "Divide", "×", "Multiply",
        "−", "Minus", "+", "Plus", "=", "Equals", ".", "Point", ",", "Comma", ";", "New row",
        "(", "Open bracket", ")", "Close bracket", "[", "Open square bracket",
        "]", "Close square bracket", "±", "Change sign", "EXP", "Exponent", "mod", "Remainder",
        "%", "Percent", "n!", "Factorial", "nCr", "Combinations", "nPr", "Permutations",
        "Ans", "Previous answer", "∫", "Integral", "∞", "Infinity", "d/dx", "Derivative",
        "Σ", "Sum", "Π", "Product", "sin", "Sine", "cos", "Cosine", "tan", "Tangent",
        "asin", "Inverse sine", "acos", "Inverse cosine", "atan", "Inverse tangent",
        "sinh", "Hyperbolic sine", "cosh", "Hyperbolic cosine", "tanh", "Hyperbolic tangent",
        "asinh", "Inverse hyperbolic sine", "acosh", "Inverse hyperbolic cosine",
        "atanh", "Inverse hyperbolic tangent", "π", "Pi", "e", "Euler's number",
        "i", "Imaginary unit", "∠", "Angle", "arg", "Argument", "conj", "Conjugate",
        "Re", "Real part", "Im", "Imaginary part", "√", "Square root", "∛", "Cube root",
        "|x|", "Absolute value", "xʸ", "Power", "x²", "Square", "x³", "Cube",
        "1/x", "Reciprocal", "x⁻¹", "Inverse", "ln", "Natural logarithm",
        "eˣ", "e to the power", "log", "Logarithm", "10ˣ", "Ten to the power",
        "log₂", "Logarithm base 2", "det", "Determinant", "inv", "Inverse matrix",
        "Aᵀ", "Transpose", "rref", "Row reduce", "rank", "Rank", "trace", "Trace",
        "Iₙ", "Identity matrix", "eig", "Eigenvalues", "solve", "Solve", "dot", "Dot product",
        "cross", "Cross product", "edit", "Edit matrix", "⇅", "Swap units",
    };

    private Spoken() {}

    /** The label itself where it already reads well. */
    public static String name(String label) {
        for (int i = 0; i < NAMES.length; i += 2) {
            if (NAMES[i].equals(label)) return NAMES[i + 1];
        }
        return label;
    }
}
