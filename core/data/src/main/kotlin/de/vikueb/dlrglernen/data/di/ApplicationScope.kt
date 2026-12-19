package de.vikueb.dlrglernen.data.di

import javax.inject.Qualifier

/** A process-wide scope (SupervisorJob + IO) for work that outlives any screen, such as the bundled deck sync. */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class ApplicationScope
