package com.example.data.local.converter

import androidx.room.TypeConverter
import com.example.data.SharedJsonProvider
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer

/**
 * Room TypeConverters for complex collections:
 * - List<String> for question choices
 * - Map<String, Int> for user quiz responses
 */
class RoomTypeConverters {

    private companion object {
        val stringListSerializer = ListSerializer(String.serializer())
        val stringIntMapSerializer = MapSerializer(String.serializer(), Int.serializer())
    }

    @TypeConverter
    fun fromStringList(value: List<String>?): String {
        if (value.isNullOrEmpty()) return "[]"
        return SharedJsonProvider.json.encodeToString(stringListSerializer, value)
    }

    @TypeConverter
    fun toStringList(value: String?): List<String> {
        if (value.isNullOrBlank()) return emptyList()
        return try {
            SharedJsonProvider.json.decodeFromString(stringListSerializer, value)
        } catch (e: Exception) {
            emptyList()
        }
    }

    @TypeConverter
    fun fromStringIntMap(value: Map<String, Int>?): String {
        if (value.isNullOrEmpty()) return "{}"
        return SharedJsonProvider.json.encodeToString(stringIntMapSerializer, value)
    }

    @TypeConverter
    fun toStringIntMap(value: String?): Map<String, Int> {
        if (value.isNullOrBlank()) return emptyMap()
        return try {
            SharedJsonProvider.json.decodeFromString(stringIntMapSerializer, value)
        } catch (e: Exception) {
            emptyMap()
        }
    }
}
