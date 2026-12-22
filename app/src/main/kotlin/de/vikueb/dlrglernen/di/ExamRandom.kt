package de.vikueb.dlrglernen.di

import javax.inject.Qualifier

/** The random source that draws exam questions; tests pass a seeded one. */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class ExamRandom
