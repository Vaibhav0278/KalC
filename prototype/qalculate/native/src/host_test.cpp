// SPDX-License-Identifier: GPL-3.0-or-later
// Runs the shared test cases against the engine on a Linux host.
//   host_test <definitions directory> <selftest.tsv>
// Each line: name, mode (rad, deg or exact), precision, expression, expected result (tab separated).
// An expected value of "timeout" means the time limit must stop the calculation.
#include <pthread.h>

#include <chrono>
#include <fstream>
#include <iostream>
#include <sstream>
#include <thread>
#include <vector>

#include "engine.h"

namespace {

struct Job {
    std::string definitions, cases;
    int failed = 0;
};

long millisSince(std::chrono::steady_clock::time_point t) {
    return std::chrono::duration_cast<std::chrono::milliseconds>(
            std::chrono::steady_clock::now() - t).count();
}

void *run(void *argument) {
    Job &job = *static_cast<Job *>(argument);
    std::string error;
    auto began = std::chrono::steady_clock::now();
    if (!kalc::start(job.definitions, error)) {
        std::cerr << error << '\n';
        job.failed = 1;
        return nullptr;
    }
    std::cout << "start: " << millisSince(began) << " ms\n";

    std::ifstream file(job.cases);
    std::string line;
    int passed = 0;
    while (std::getline(file, line)) {
        if (line.empty() || line[0] == '#') continue;
        // KalC's notation needs the Java translator; compare/run.sh covers it on the host.
        if (line.find("\tkalc-") != std::string::npos) continue;
        std::vector<std::string> f;
        std::stringstream fields(line);
        for (std::string part; std::getline(fields, part, '\t');) f.push_back(part);
        if (f.size() != 5) {
            std::cerr << "Bad test line: " << line << '\n';
            job.failed++;
            continue;
        }
        began = std::chrono::steady_clock::now();
        const kalc::Result r = kalc::evaluate(f[3], f[1] == "deg", f[1] == "exact",
                                              std::stoi(f[2]), 2000);
        const long took = millisSince(began);
        const bool ok = f[4] == "timeout" ? r.status == kalc::TIMED_OUT
                : r.status == kalc::OK && r.result == f[4];
        (ok ? passed : job.failed)++;
        std::cout << (ok ? "ok   " : "FAIL ") << f[0] << " [" << took << " ms] " << f[3]
                  << "  =>  " << r.result.substr(0, 200) << "   (parsed: " << r.parsed << ")";
        if (!r.messages.empty()) std::cout << "  {" << r.messages << "}";
        std::cout << '\n';
    }
    // A stop request from another thread must end a long calculation, and the engine must
    // still work afterwards.
    std::thread stopper([] {
        std::this_thread::sleep_for(std::chrono::milliseconds(500));
        kalc::cancel();
    });
    began = std::chrono::steady_clock::now();
    const kalc::Result stopped = kalc::evaluate("sum(1/x;1;10^9)", false, false, 15, 20000);
    const long took = millisSince(began);
    stopper.join();
    const kalc::Result after = kalc::evaluate("2+2", false, false, 15, 2000);
    const bool ok = stopped.status == kalc::TIMED_OUT && took < 3000 && after.result == "4";
    (ok ? passed : job.failed)++;
    std::cout << (ok ? "ok   " : "FAIL ") << "stop button [" << took << " ms]\n";

    std::cout << passed << " passed, " << job.failed << " failed\n";
    return nullptr;
}

}  // namespace

int main(int argc, char **argv) {
    if (argc != 3) {
        std::cerr << "usage: host_test <definitions> <cases>\n";
        return 2;
    }
    Job job{argv[1], argv[2]};
    // The same stack size the app gives its calculation thread.
    pthread_attr_t attributes;
    pthread_attr_init(&attributes);
    pthread_attr_setstacksize(&attributes, 16 * 1024 * 1024);
    pthread_t thread;
    if (pthread_create(&thread, &attributes, run, &job) != 0) return 2;
    pthread_join(thread, nullptr);
    return job.failed ? 1 : 0;
}
