package de.vikueb.dlrglernen.di

import javax.inject.Qualifier

/** The dispatcher for CPU work off the main thread (e.g. filtering a deck). */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class DefaultDispatcher
