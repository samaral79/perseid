package io.github.samaral79.perseid.shared

/** The option [step] places after [current], wrapping around. */
fun <T> List<T>.cycle(current: T, step: Int): T = this[(indexOf(current) + step).mod(size)]
