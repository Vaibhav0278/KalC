// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Vaibhav0278
#include "engine.h"

#include <atomic>
#include <chrono>
#include <cstdlib>

#include <libqalculate/qalculate.h>

namespace kalc {

static std::atomic<bool> cancelRequested{false};

bool start(const std::string &definitionsDir, std::string &error) {
    if (CALCULATOR) return true;
    setenv("QALCULATE_DEFINITIONS_DIR", definitionsDir.c_str(), 1);
    new Calculator(true);  // sets CALCULATOR; "true" ignores the system locale
    if (!CALCULATOR->loadGlobalDefinitions()) {
        error = "Could not load the definition files from " + definitionsDir;
        return false;
    }
    // Exchange rates are deliberately not fetched or refreshed: the app has no network access.
    CALCULATOR->useDecimalPoint();
    return true;
}

Result evaluate(const std::string &expression, bool degrees, bool exact, int precision,
                int milliseconds) {
    Result r{OK, "", "", ""};
    if (!CALCULATOR) {
        r.status = FAILED;
        r.messages = "The engine is not started";
        return r;
    }
    cancelRequested = false;
    CALCULATOR->clearMessages();
    CALCULATOR->setPrecision(precision);

    EvaluationOptions evaluation = default_user_evaluation_options;
    evaluation.approximation = exact ? APPROXIMATION_EXACT : APPROXIMATION_TRY_EXACT;
    evaluation.parse_options.angle_unit = degrees ? ANGLE_UNIT_DEGREES : ANGLE_UNIT_RADIANS;

    PrintOptions print = default_print_options;
    print.number_fraction_format = FRACTION_DECIMAL;
    print.interval_display = INTERVAL_DISPLAY_SIGNIFICANT_DIGITS;
    print.use_unicode_signs = true;

    const std::string input = CALCULATOR->unlocalizeExpression(expression, evaluation.parse_options);
    const auto began = std::chrono::steady_clock::now();
    r.result = CALCULATOR->calculateAndPrint(input, milliseconds, evaluation, print, &r.parsed);
    const auto took = std::chrono::duration_cast<std::chrono::milliseconds>(
            std::chrono::steady_clock::now() - began).count();

    for (CalculatorMessage *m = CALCULATOR->message(); m; m = CALCULATOR->nextMessage()) {
        if (!r.messages.empty()) r.messages += '\n';
        r.messages += m->message();
        if (m->type() == MESSAGE_ERROR) r.status = FAILED;
    }
    if (cancelRequested || r.result == CALCULATOR->timedOutString()
            || (milliseconds > 0 && took >= milliseconds)) {
        r.status = TIMED_OUT;
    }
    return r;
}

void cancel() {
    cancelRequested = true;
    if (CALCULATOR) CALCULATOR->abort();
}

}  // namespace kalc
