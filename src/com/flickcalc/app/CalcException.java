package com.flickcalc.app;

/** A problem worth telling the user about, in their words. */
public final class CalcException extends RuntimeException {
    public CalcException(String message) { super(message); }
}
