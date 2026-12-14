// SPDX-License-Identifier: GPL-3.0-or-later
// The part of KalC's Qalculate prototype that knows about libqalculate. No JNI here, so the
// same code can be tested on a Linux host.
#pragma once

#include <string>

namespace kalc {

enum Status { OK = 0, FAILED = 1, TIMED_OUT = 2 };

struct Result {
    Status status;
    std::string result;    // formatted answer, UTF-8
    std::string parsed;    // how the input was understood
    std::string messages;  // libqalculate warnings and errors, one per line
};

// Loads the definition files found in definitionsDir. Call once, before evaluate().
bool start(const std::string &definitionsDir, std::string &error);

// Evaluates one expression. With exact set, roots and constants stay symbolic (√(2), e^x).
// Calls must not overlap. It recurses deeply, so call it from a
// thread with a large stack (16 MB). The time limit only works where libqalculate checks it.
Result evaluate(const std::string &expression, bool degrees, bool exact, int precision,
                int milliseconds);

// Asks a running evaluate() to give up. Safe to call from another thread.
void cancel();

}  // namespace kalc
