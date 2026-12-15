// SPDX-License-Identifier: GPL-3.0-or-later
// Reads "exact|approx <tab> expression" lines and answers each with
// "status <tab> result <tab> messages", for the comparison in Compare.java.
//   repl <definitions directory>
#include <iostream>
#include <string>

#include "engine.h"

static std::string oneLine(std::string s) {
    for (char &c : s) if (c == '\n' || c == '\t') c = ' ';
    return s;
}

int main(int argc, char **argv) {
    std::string error;
    if (argc != 2 || !kalc::start(argv[1], error)) {
        std::cerr << (error.empty() ? "usage: repl <definitions>" : error) << '\n';
        return 2;
    }
    for (std::string line; std::getline(std::cin, line);) {
        const size_t tab = line.find('\t');
        const kalc::Result r = kalc::evaluate(line.substr(tab + 1), false,
                line.compare(0, tab, "exact") == 0, 20, 5000);
        std::cout << r.status << '\t' << oneLine(r.result) << '\t' << oneLine(r.messages)
                  << std::endl;
    }
}
