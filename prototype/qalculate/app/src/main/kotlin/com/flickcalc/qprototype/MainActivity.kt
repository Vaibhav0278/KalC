// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Vaibhav0278
package com.flickcalc.qprototype

import android.app.Activity
import android.os.Bundle
import android.os.SystemClock
import android.text.InputType
import android.util.Log
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.flickcalc.app.CalcException
import com.flickcalc.app.Engine
import com.flickcalc.app.QalcBackend

/** A plain screen for trying the engine. It is not meant to look like KalC. */
class MainActivity : Activity() {
    private lateinit var output: TextView
    private var startMillis = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val input = EditText(this).apply {
            hint = "nCr(5,2)"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        }
        val symbols = LinearLayout(this)
        for (symbol in listOf("∫(", "d/dx(", "Σ(", "Π(", "√(", "π", "^", "×", "[", ";", "]")) {
            symbols.addView(button(symbol) {
                input.text.replace(input.selectionStart, input.selectionEnd, symbol)
            })
        }
        val kalc = CheckBox(this).apply {
            text = "KalC notation (off: Qalculate's own)"
            isChecked = true
        }
        val degrees = CheckBox(this).apply { text = "Degrees" }
        val exact = CheckBox(this).apply { text = "Exact" }
        output = TextView(this).apply {
            textSize = 16f
            setTextIsSelectable(true)
        }
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(32, 32, 32, 32)
            fitsSystemWindows = true
        }
        column.addView(input)
        column.addView(HorizontalScrollView(this).apply { addView(symbols) })
        column.addView(kalc)
        column.addView(degrees)
        column.addView(exact)
        column.addView(button("Calculate") {
            val expression = input.text.toString()
            if (kalc.isChecked) calculateKalc(expression, degrees.isChecked)
            else calculate(expression, degrees.isChecked, exact.isChecked)
        })
        column.addView(button("Stop") { Qalc.cancel() })
        column.addView(button("Run self-test") { selfTest() })
        column.addView(output)
        setContentView(ScrollView(this).apply { addView(column) })

        output.text = "Starting…"
        Qalc.post {
            val began = SystemClock.elapsedRealtime()
            val error = Qalc.start(applicationContext)
            startMillis = SystemClock.elapsedRealtime() - began
            show(error ?: "Ready. The engine started in $startMillis ms.")
        }
        if (intent.getBooleanExtra("selftest", false)) selfTest()
    }

    private fun button(label: String, action: () -> Unit) = Button(this).apply {
        text = label
        setOnClickListener { action() }
    }

    private fun show(text: String) = runOnUiThread { output.text = text }

    private fun calculate(expression: String, degrees: Boolean, exact: Boolean) {
        output.text = "Working…"
        Qalc.post {
            Qalc.start(applicationContext)?.let { return@post show(it) }
            val began = SystemClock.elapsedRealtime()
            val answer = Qalc.evaluate(expression, degrees, exact)
            val took = SystemClock.elapsedRealtime() - began
            show(buildString {
                append("Understood as: ${answer.parsed}\n\n${answer.result}\n\n")
                append("${answer.status}, $took ms")
                if (answer.messages.isNotEmpty()) append("\n\n${answer.messages}")
            })
        }
    }

    /** KalC's parser checks the input and libqalculate works it out. */
    private fun calculateKalc(expression: String, degrees: Boolean) {
        output.text = "Working…"
        Qalc.post {
            Qalc.start(applicationContext)?.let { return@post show(it) }
            val env = Engine.Env(5000)
            env.degrees = degrees
            val began = SystemClock.elapsedRealtime()
            val answer = try {
                QalcBackend.evaluate(expression, env, Qalc.solver).toString()
            } catch (e: CalcException) {
                e.message.orEmpty()
            }
            val took = SystemClock.elapsedRealtime() - began
            show("$answer\n\n$took ms")
        }
    }

    private fun selfTest() {
        output.text = "Testing…"
        Qalc.post {
            Qalc.start(applicationContext)?.let {
                Log.e("QalcSelfTest", "SELFTEST could not start: $it")
                return@post show(it)
            }
            val lines = StringBuilder()
            SelfTest.run(applicationContext, startMillis) { line ->
                Log.i("QalcSelfTest", line)
                lines.appendLine(line)
                show(lines.toString())
            }
        }
    }
}
