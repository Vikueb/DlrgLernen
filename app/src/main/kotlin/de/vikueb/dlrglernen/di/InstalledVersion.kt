package de.vikueb.dlrglernen.di

import javax.inject.Qualifier

/** The installed app's release version (from `versionName`, without a suffix such as `-check`). */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class InstalledVersion
