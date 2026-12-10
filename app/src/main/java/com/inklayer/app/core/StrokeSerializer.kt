package com.inklayer.app.core

import com.google.gson.Gson
import com.google.gson.reflect.TypeToken

/** JSON (de)serialization for stroke collections, used by Room type converters and file export. */
object StrokeSerializer {
    private val gson = Gson()
    private val listType = object : TypeToken<List<InkStroke>>() {}.type

    fun toJson(strokes: List<InkStroke>): String = gson.toJson(strokes)

    fun fromJson(json: String): List<InkStroke> {
        if (json.isBlank()) return emptyList()
        return gson.fromJson(json, listType) ?: emptyList()
    }
}
