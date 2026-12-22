package de.vikueb.dlrglernen.data.db

import androidx.room.TypeConverter
import de.vikueb.dlrglernen.domain.document.PassageRef
import de.vikueb.dlrglernen.domain.model.CardContent
import de.vikueb.dlrglernen.domain.model.ContentFlag
import kotlinx.serialization.json.Json
import java.time.Instant

/** Instants are stored as epoch milliseconds; structured card fields as JSON (see [StoredContent]). */
internal class Converters {
    @TypeConverter
    fun fromInstant(instant: Instant): Long = instant.toEpochMilli()

    @TypeConverter
    fun toInstant(epochMillis: Long): Instant = Instant.ofEpochMilli(epochMillis)

    @TypeConverter
    fun fromContent(content: CardContent): String = Json.encodeToString(StoredContent.serializer(), content.toStored())

    @TypeConverter
    fun toContent(json: String): CardContent = Json.decodeFromString(StoredContent.serializer(), json).toDomain()

    @TypeConverter
    fun fromTags(tags: List<String>): String = Json.encodeToString(tags)

    @TypeConverter
    fun toTags(json: String): List<String> = Json.decodeFromString(json)

    @TypeConverter
    fun fromFlags(flags: List<ContentFlag>): String = Json.encodeToString(flags.map { it.toStored() })

    @TypeConverter
    fun fromPassageRefs(refs: List<PassageRef>?): String? = refs?.let { list -> Json.encodeToString(list.map { it.toStored() }) }

    @TypeConverter
    fun toPassageRefs(
        json: String?,
    ): List<PassageRef>? = json?.let { Json.decodeFromString<List<StoredPassageRef>>(it).map { ref -> ref.toDomain() } }

    @TypeConverter
    fun toFlags(json: String): List<ContentFlag> = Json.decodeFromString<List<StoredFlag>>(json).map { it.toDomain() }
}
