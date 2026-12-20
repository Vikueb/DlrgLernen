package de.vikueb.dlrglernen.di

import javax.inject.Qualifier

/** The dispatcher for blocking I/O (disk reads/writes such as SharedPreferences). */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class IoDispatcher
