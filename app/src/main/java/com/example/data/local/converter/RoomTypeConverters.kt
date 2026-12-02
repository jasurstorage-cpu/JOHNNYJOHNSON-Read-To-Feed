package com.example.data.local.converter

import androidx.room.TypeConverter
import com.example.data.SharedJsonProvider
import com.squareup.moshi.JsonAdapter
import com.squareup.moshi.Types

/**
 * Room TypeConverters for complex collections:
 * - List<String> for question choices
 * - Map<String, Int> for user quiz responses
 */
class RoomTypeConverters {

    private companion object {
        val stringListAdapter: JsonAdapter<List<String>> by lazy {
            val type = Types.newParameterizedType(List::class.java, String::class.java)
            SharedJsonProvider.moshi.adapter(type)
        }

        val stringIntMapAdapter: JsonAdapter<Map<String, Int>> by lazy {
            val type = Types.newParameterizedType(Map::class.java, String::class.java, Integer::class.java)
            SharedJsonProvider.moshi.adapter(type)
        }
    }

    @TypeConverter
    fun fromStringList(value: List<String>?): String {
        if (value.isNullOrEmpty()) return "[]"
        return stringListAdapter.toJson(value)
    }

    @TypeConverter
    fun toStringList(value: String?): List<String> {
        if (value.isNullOrBlank()) return emptyList()
        return try {
            stringListAdapter.fromJson(value) ?: emptyList()
        } catch (e: Exception) {
            emptyList()
        }
    }

    @TypeConverter
    fun fromStringIntMap(value: Map<String, Int>?): String {
        if (value.isNullOrEmpty()) return "{}"
        return stringIntMapAdapter.toJson(value)
    }

    @TypeConverter
    fun toStringIntMap(value: String?): Map<String, Int> {
        if (value.isNullOrBlank()) return emptyMap()
        return try {
            stringIntMapAdapter.fromJson(value) ?: emptyMap()
        } catch (e: Exception) {
            emptyMap()
        }
    }
}
