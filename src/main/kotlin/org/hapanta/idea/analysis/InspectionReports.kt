package org.hapanta.idea.analysis

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.google.gson.stream.JsonReader

/** Only decode requested rows. Large tables such as tokens can be skipped without building a JSON tree. */
internal object InspectionReports {
    fun read(
        json: String,
        tables: Set<String>,
        batch: Boolean = true,
        dependency: ((String) -> Unit)? = null,
        row: (index: Int, table: String, data: JsonObject) -> Unit,
    ): Int = JsonReader(json.reader()).use { reader ->
        var count = 0
        if (batch) reader.beginArray()
        while (!batch || reader.hasNext()) {
            reader.beginObject()
            var schema = 0
            while (reader.hasNext()) {
                when (val name = reader.nextName()) {
                    "schema" -> schema = reader.nextInt()
                    "dependencies" -> {
                        if (dependency == null) {
                            reader.skipValue()
                            continue
                        }
                        reader.beginArray()
                        while (reader.hasNext()) dependency(reader.nextString())
                        reader.endArray()
                    }

                    in tables -> {
                        reader.beginArray()
                        while (reader.hasNext()) row(count, name, JsonParser.parseReader(reader).asJsonObject)
                        reader.endArray()
                    }

                    else -> reader.skipValue()
                }
            }
            reader.endObject()
            require(schema == 1) { "Unsupported Hapanta inspection schema." }
            count++
            if (!batch) break
        }
        if (batch) reader.endArray()
        count
    }
}
