// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Vaibhav0278
package com.flickcalc.qprototype

import android.content.Context
import android.os.SystemClock
import com.flickcalc.app.CalcException
import com.flickcalc.app.Engine
import com.flickcalc.app.QalcBackend
import java.util.Timer
import kotlin.concurrent.schedule

/** Runs assets/selftest.tsv on the device, the same cases native/src/host_test.cpp runs. */
object SelfTest {
    /** Call inside [Qalc.post], after [Qalc.start]. Reports one line per case, then a total. */
    fun run(context: Context, startMillis: Long, report: (String) -> Unit) {
        var passed = 0
        var failed = 0
        fun check(ok: Boolean, line: String) {
            if (ok) passed++ else failed++
            report((if (ok) "ok   " else "FAIL ") + line)
        }

        val cases = context.assets.open("selftest.tsv").bufferedReader().readLines()
        for (line in cases) {
            if (line.isEmpty() || line.startsWith("#")) continue
            val (name, mode, precision, expression, expected) = line.split('\t')
            val began = SystemClock.elapsedRealtime()
            if (mode.startsWith("kalc")) {
                val got = kalc(expression, mode == "kalc-deg")
                val took = SystemClock.elapsedRealtime() - began
                check(got == expected, "$name [$took ms] $expression => $got")
                continue
            }
            val answer = Qalc.evaluate(expression, mode == "deg", mode == "exact", precision.toInt())
            val took = SystemClock.elapsedRealtime() - began
            val ok = if (expected == "timeout") answer.status == Status.TIMED_OUT
                else answer.status == Status.OK && answer.result == expected
            check(ok, "$name [$took ms] $expression => ${answer.result.take(120)}")
        }

        // A stop request from another thread must end a long calculation.
        Timer().schedule(500) { Qalc.cancel() }
        val began = SystemClock.elapsedRealtime()
        val stopped = Qalc.evaluate("sum(1/x;1;10^9)", milliseconds = 20000)
        val took = SystemClock.elapsedRealtime() - began
        val after = Qalc.evaluate("2+2")
        check(
            stopped.status == Status.TIMED_OUT && took < 5000 && after.result == "4",
            "stop button [$took ms]",
        )
        report("SELFTEST passed=$passed failed=$failed startMs=$startMillis")
    }

    /** KalC's notation, through [QalcBackend]. "refused" stands for any error. */
    private fun kalc(expression: String, degrees: Boolean): String {
        val env = Engine.Env(5000)
        env.degrees = degrees
        return try {
            QalcBackend.evaluate(expression, env, Qalc.solver).toString()
        } catch (e: CalcException) {
            "refused"
        }
    }
}
