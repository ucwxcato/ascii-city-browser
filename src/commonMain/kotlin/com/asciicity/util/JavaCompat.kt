package com.asciicity.util

import kotlin.math.PI

/** Common-code replacements for java.lang.Math helpers that Kotlin/JS does not provide. */
fun multiplyExact(a: Int, b: Int): Int {
    val product = a.toLong() * b.toLong()
    if (product > Int.MAX_VALUE || product < Int.MIN_VALUE) {
        throw ArithmeticException("integer overflow")
    }
    return product.toInt()
}

fun toRadians(degrees: Double): Double = degrees * PI / 180.0
