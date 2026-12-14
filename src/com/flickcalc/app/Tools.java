package com.flickcalc.app;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** The converter's little tools. No Android dependencies, so the input rules can be tested. */
public final class Tools {
    public static final int BMI = 0, DISCOUNT = 1, UNIT_PRICE = 2;

    public static final String BMI_NOTE = "For adults aged 20 and over only. Not for children, "
            + "teenagers or pregnancy. BMI is a rough screening number, not a diagnosis.";

    private static final double LARGEST = 1e20;

    private Tools() {}

    /** The text to show for the values typed, or what is wrong with them. */
    public static String result(int tool, double[] x) {
        for (double v : x) {
            // Far past anything the keypad can type, and it keeps every answer finite.
            if (!(Math.abs(v) <= LARGEST) || v != 0 && Math.abs(v) < 1 / LARGEST) {
                return "Number too large or too small";
            }
        }
        if (tool == BMI) {
            if (x[0] <= 0 || x[1] <= 0) return "Weight and height must be above zero";
            double bmi = x[0] / Math.pow(x[1] / 100, 2);
            String band = bmi < 18.5 ? "Underweight" : bmi < 25 ? "Healthy range"
                    : bmi < 30 ? "Overweight" : "Obesity";
            return "BMI " + plain(bmi, 1) + "\nAdult range: " + band;
        }
        if (tool == DISCOUNT) {
            if (x[0] < 0) return "Price can't be negative";
            if (x[1] < 0 || x[1] > 100) return "Discount must be from 0 to 100%";
            double saved = x[0] * x[1] / 100;
            return "You pay " + money(x[0] - saved) + "\nYou save " + money(saved);
        }
        if (x[0] < 0 || x[2] < 0) return "Prices can't be negative";
        if (x[1] <= 0 || x[3] <= 0) return "Amounts must be above zero";
        double a = x[0] / x[1], b = x[2] / x[3];
        String best = Math.abs(a - b) <= 1e-9 * Math.max(Math.abs(a), Math.abs(b)) ? "Same price"
                : a < b ? "A is cheaper" : "B is cheaper";
        return "A: " + significant(a) + " per unit\nB: " + significant(b) + " per unit\n" + best;
    }

    private static String plain(double d, int places) {
        return Num.format(new BigDecimal(d).setScale(places, RoundingMode.HALF_UP));
    }

    private static String significant(double d) {
        return Num.format(new BigDecimal(d).round(new java.math.MathContext(4)));
    }

    private static String money(double d) {
        return new BigDecimal(d).setScale(2, RoundingMode.HALF_UP).toPlainString();
    }
}
