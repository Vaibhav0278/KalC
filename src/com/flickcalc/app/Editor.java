package com.flickcalc.app;

/** Turns key presses into edits of the expression. No Android dependencies. */
public final class Editor {

    public static final class State {
        public final String text;
        public final int cursor;
        public State(String text, int cursor) {
            this.text = text;
            this.cursor = cursor;
        }
    }

    private static final String BINARY = "+−×/÷^";

    /** Tokens that backspace removes in one go. Longest first. */
    private static final String[] WORDS = words();

    private static String[] words() {
        String[] extra = {"mod", "Ans"};
        String[] all = new String[Parser.FUNCTIONS.length + extra.length];
        for (int i = 0; i < Parser.FUNCTIONS.length; i++) all[i] = Parser.FUNCTIONS[i] + "(";
        System.arraycopy(extra, 0, all, Parser.FUNCTIONS.length, extra.length);
        java.util.Arrays.sort(all, new java.util.Comparator<String>() {
            @Override public int compare(String a, String b) { return b.length() - a.length(); }
        });
        return all;
    }

    private Editor() {}

    public static State insert(State s, String token) {
        String left = s.text.substring(0, s.cursor);
        String right = s.text.substring(s.cursor);

        if (token.equals("()")) token = smartParen(left);

        if (token.equals(".")) {
            int i = left.length();
            while (i > 0 && (Character.isDigit(left.charAt(i - 1)) || left.charAt(i - 1) == '.')) i--;
            int j = 0;
            while (j < right.length() && (Character.isDigit(right.charAt(j)) || right.charAt(j) == '.')) j++;
            if ((left.substring(i) + right.substring(0, j)).indexOf('.') >= 0) return s;
            if (i == left.length()) token = "0.";
        }

        if (isBinary(token)) {
            boolean minus = token.equals("−");
            if (opens(left)) {
                if (!minus) return s;
            } else if (isBinary(last(left))) {
                // "x × −" is a negative operand; any other pair replaces the operator.
                String previous = last(left);
                boolean negative = minus && (previous.equals("×") || previous.equals("/")
                        || previous.equals("÷")
                        || previous.equals("^"));
                if (!negative) {
                    while (!left.isEmpty() && isBinary(last(left))) {
                        left = left.substring(0, left.length() - 1);
                    }
                    if (opens(left) && !minus) {
                        return new State(left + right, left.length());
                    }
                }
            }
        }

        String newLeft = left + token;
        return new State(newLeft + right, newLeft.length());
    }

    public static State backspace(State s) {
        if (s.cursor == 0) return s;
        String left = s.text.substring(0, s.cursor);
        String right = s.text.substring(s.cursor);
        int n = 1;
        for (String w : WORDS) {
            if (left.endsWith(w)) {
                n = w.length();
                break;
            }
        }
        left = left.substring(0, left.length() - n);
        return new State(left + right, left.length());
    }

    /** Flips the sign of the number just before the cursor. */
    public static State toggleSign(State s) {
        String left = s.text.substring(0, s.cursor);
        String right = s.text.substring(s.cursor);
        int i = left.length();
        while (i > 0 && (Character.isDigit(left.charAt(i - 1)) || left.charAt(i - 1) == '.')) i--;
        String head = left.substring(0, i), number = left.substring(i);
        if (head.endsWith("(−")) head = head.substring(0, head.length() - 2);
        else if (head.equals("−") || head.equals("-")) head = "";
        else if (head.isEmpty()) head = "−";
        else head = head + "(−";
        String newLeft = head + number;
        return new State(newLeft + right, newLeft.length());
    }

    /** True when the token continues from a result instead of starting a new sum. */
    public static boolean continuesResult(String token) {
        return isBinary(token) || token.equals("!") || token.equals("%") || token.equals("mod")
                || token.equals("\u2220")
                || token.equals("\u1d40") || token.equals("^2")
                || token.equals("^3") || token.equals("^(−1)");
    }

    private static String smartParen(String left) {
        int open = 0;
        for (int i = 0; i < left.length(); i++) {
            if (left.charAt(i) == '(') open++;
            else if (left.charAt(i) == ')') open--;
        }
        boolean needsOperand = opens(left) || left.endsWith("mod") || isBinary(last(left));
        return (open > 0 && !needsOperand) ? ")" : "(";
    }

    /** Whether the next thing typed starts a fresh value. */
    private static boolean opens(String left) {
        return left.isEmpty() || "([,;".contains(last(left));
    }

    private static final String[][] HINTS = {
        {"\u222b", "\u222b( f(x), from, to )   no limits gives a formula   (radians)"},
        {"d/dx", "d/dx( f(x), at )   no 'at' gives a formula   (radians)"},
        {"\u03a3", "\u03a3( f(x), first, last )"},
        {"\u03a0", "\u03a0( f(x), first, last )"},
        {"nCr", "nCr( n, r )   ways to choose r from n"},
        {"nPr", "nPr( n, r )   ordered ways to pick r from n"},
        {"solve", "solve( A, b )   finds x in Ax = b"},
        {"dot", "dot( u, v )"},
        {"cross", "cross( u, v )   3 values each"},
        {"identity", "identity( size )"},
    };

    /** How to fill in the innermost unfinished function before the cursor, or "". */
    public static String hint(String text, int cursor) {
        java.util.List<String> open = new java.util.ArrayList<>();
        for (int i = 0; i < Math.min(cursor, text.length()); i++) {
            char ch = text.charAt(i);
            if (ch == ')') {
                if (!open.isEmpty()) open.remove(open.size() - 1);
            } else if (ch == '(') {
                String name = "";
                for (String[] h : HINTS) {
                    if (text.substring(0, i).endsWith(h[0])) name = h[1];
                }
                open.add(name);
            }
        }
        for (int i = open.size() - 1; i >= 0; i--) {
            if (!open.get(i).isEmpty()) return open.get(i);
        }
        return "";
    }

    /** The text with any brackets still open closed. */
    public static String close(String text) {
        StringBuilder open = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);
            if (ch == '(') open.insert(0, ')');
            else if (ch == '[') open.insert(0, ']');
            else if ((ch == ')' || ch == ']') && open.length() > 0) open.deleteCharAt(0);
        }
        return text + open;
    }

    private static String last(String s) {
        return s.isEmpty() ? "" : s.substring(s.length() - 1);
    }

    private static boolean isBinary(String t) {
        return t.length() == 1 && BINARY.indexOf(t.charAt(0)) >= 0;
    }
}
