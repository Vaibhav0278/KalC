package com.flickcalc.app;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/** Text to tree. Missing closing brackets at the end are forgiven. */
final class Parser {
    /** Longer names first wherever one is a prefix of another. */
    static final String[] FUNCTIONS = {
        "asinh", "acosh", "atanh", "asin", "acos", "atan", "sinh", "cosh", "tanh", "sin", "cos", "tan",
        "log2", "log", "ln", "abs", "arg", "conj", "re", "im",
        "identity", "inv", "det", "trn", "tr", "rank", "rref", "eig", "solve", "dot", "cross",
        "nCr", "nPr", "d/dx", "∫", "Σ", "Π", "√", "∛"
    };
    private static final int MAX_DEPTH = 150;
    /**
     * Room for a saved 8×8 matrix of long complex values. Every node needs at least one
     * character (implied × aside), so this bounds the size of the tree too.
     */
    static final int MAX_LENGTH = 10000;
    private static final int MAX_ARGUMENTS = 8;

    private final String s;
    private int pos, depth;

    private Parser(String s) { this.s = s; }

    static Node parse(String text) {
        if (text.length() > MAX_LENGTH) throw new CalcException("Expression too large");
        Parser p = new Parser(text);
        p.skip();
        if (p.pos >= p.s.length()) throw new CalcException("Empty");
        Node n = p.sum();
        p.skip();
        if (p.pos < p.s.length()) throw new CalcException("Syntax error");
        return n;
    }

    private void skip() {
        while (pos < s.length() && Character.isWhitespace(s.charAt(pos))) pos++;
    }

    private boolean eat(String token) {
        skip();
        if (s.startsWith(token, pos)) {
            pos += token.length();
            return true;
        }
        return false;
    }

    private void deeper() {
        if (++depth > MAX_DEPTH) throw new CalcException("Expression too deep");
    }

    private Node sum() {
        Node n = term();
        int length = 0;
        while (true) {
            if (++length > 400) throw new CalcException("Expression too long");
            if (eat("+")) n = new Node("+", n, term());
            else if (eat("−") || eat("-")) n = new Node("-", n, term());
            else return n;
        }
    }

    private Node term() {
        Node n = choose();
        int length = 0;
        while (true) {
            if (++length > 400) throw new CalcException("Expression too long");
            if (eat("×") || eat("*")) n = new Node("*", n, choose());
            else if (eat("÷") || eat("/")) n = new Node("/", n, choose());
            else if (eat("mod")) n = new Node("mod", n, choose());
            else if (startsOperand()) n = new Node("*", n, choose());
            else return n;
        }
    }

    private Node choose() {
        Node n = unary();
        while (true) {
            if (eat("∠")) n = new Node("∠", n, unary());
            else return n;
        }
    }

    private boolean startsOperand() {
        skip();
        if (pos >= s.length()) return false;
        char c = s.charAt(pos);
        if (Character.isDigit(c) || ".([πei∞√x∛ABCD".indexOf(c) >= 0
                || s.startsWith("Ans", pos)) {
            return true;
        }
        for (String f : FUNCTIONS) {
            if (s.startsWith(f, pos) && s.startsWith("(", pos + f.length())) return true;
        }
        return false;
    }

    private Node unary() {
        deeper();
        Node n;
        if (eat("−") || eat("-")) n = new Node("neg", unary());
        else if (eat("+")) n = unary();
        else n = power();
        depth--;
        return n;
    }

    private Node power() {
        Node base = postfix();
        if (eat("^")) return new Node("^", base, unary());
        return base;
    }

    private Node postfix() {
        Node n = primary();
        int length = 0;
        while (true) {
            if (++length > 50) throw new CalcException("Expression too long");
            if (eat("!")) n = new Node("!", n);
            else if (eat("%")) n = new Node("pct", n);
            else if (eat("ᵀ")) n = new Node("T", n);
            else return n;
        }
    }

    private Node primary() {
        skip();
        if (pos >= s.length()) throw new CalcException("Incomplete");
        for (String f : FUNCTIONS) {
            if (s.startsWith(f, pos) && s.startsWith("(", pos + f.length())) {
                pos += f.length() + 1;
                return call(f);
            }
        }
        if (eat("(")) {
            deeper();
            Node n = sum();
            eat(")");
            depth--;
            return n;
        }
        if (eat("[")) return matrix();
        if (eat("π")) return new Node("pi");
        if (eat("Ans")) return new Node("ans");
        if (eat("e")) return new Node("e");
        if (eat("i")) return new Node("i");
        if (eat("x")) return Node.X;
        if (eat("∞")) return new Node("inf");
        for (String m : new String[] {"A", "B", "C", "D"}) {
            if (eat(m)) return new Node("mat" + m);
        }
        return number();
    }

    private Node call(String name) {
        deeper();
        List<Node> args = new ArrayList<>();
        do {
            if (args.size() == MAX_ARGUMENTS) throw new CalcException("Too many values");
            args.add(sum());
        } while (eat(","));
        eat(")");
        depth--;
        return new Node(name, args.toArray(new Node[0]));
    }

    private Node matrix() {
        deeper();
        List<Node> rows = new ArrayList<>();
        List<Node> row = new ArrayList<>();
        while (true) {
            if (row.size() == Matrix.MAX || rows.size() == Matrix.MAX) {
                throw new CalcException("Matrices go up to 8×8");
            }
            row.add(sum());
            if (eat(",")) continue;
            rows.add(new Node("row", row.toArray(new Node[0])));
            row = new ArrayList<>();
            if (eat(";")) continue;
            break;
        }
        eat("]");
        depth--;
        return new Node("matrix", rows.toArray(new Node[0]));
    }

    private Node number() {
        int start = pos;
        while (pos < s.length() && (Character.isDigit(s.charAt(pos)) || s.charAt(pos) == '.')) pos++;
        if (start == pos) throw new CalcException("Syntax error");
        if (pos < s.length() && s.charAt(pos) == 'E') {
            int q = pos + 1;
            if (q < s.length() && "-+−".indexOf(s.charAt(q)) >= 0) q++;
            int digits = q;
            while (q < s.length() && Character.isDigit(s.charAt(q))) q++;
            if (q == digits) throw new CalcException("Incomplete");
            pos = q;
        }
        if (pos - start > 200) throw new CalcException("Number too long");
        try {
            return Node.num(new BigDecimal(s.substring(start, pos).replace('−', '-'), Num.MC));
        } catch (NumberFormatException e) {
            throw new CalcException("Syntax error");
        }
    }
}
