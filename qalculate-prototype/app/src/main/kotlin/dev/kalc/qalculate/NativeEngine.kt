package dev.kalc.qalculate

/**
 * Prototype-only JNI boundary. This class is not referenced by the production app.
 *
 * The native implementation must catch all C++ exceptions and return a stable,
 * versioned result envelope. No C++ exception may cross the JNI boundary.
 */
internal class NativeEngine {
    companion object {
        init {
            System.loadLibrary("kalc_qalculate")
        }
    }

    /**
     * Evaluates one expression and returns a serialized result envelope.
     *
     * Implementation is intentionally deferred until the exact upstream
     * libqalculate API and dependency build are pinned and verified.
     */
    external fun evaluate(expression: String, optionsJson: String): String
}
