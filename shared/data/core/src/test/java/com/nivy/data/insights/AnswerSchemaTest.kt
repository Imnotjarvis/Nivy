package com.nivy.data.insights

import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Test

class AnswerSchemaTest {
    @Test
    fun `with no kinds offered, the schema is the facts alone, as it was before panels`() {
        // when
        val schema = answerSchema(emptySet())

        // then: the same fields in the same order, so the request is the same to the byte
        schema shouldBe FactsOnly
        schema.toString() shouldBe FactsOnly.toString()
        AnswerSchema.toString() shouldBe FactsOnly.toString()
    }

    @Test
    fun `whatever kinds are offered, a panel has the same 11 fields, and only its kinds differ`() {
        // when
        val models = panelOf(answerSchema(ModelsKinds))
        val all = panelOf(answerSchema(PanelKind.entries.toSet()))

        // then
        val fields = listOf(
            "kind", "title", "finding", "notes", "series", "items", "highlight", "against", "month", "rate", "change",
        )
        models.properties().keys.toList() shouldBe fields
        all.properties().keys.toList() shouldBe fields
        models.properties() - "kind" shouldBe all.properties() - "kind"
        kindsOf(models) shouldBe listOf(
            "finding", "tiles", "bars", "shares", "rows", "split", "budgets", "progress",
            "pairedBars", "savedBars", "rateLine", "stackedBars", "budgetTrack", "addedUp",
        )
        kindsOf(all) shouldBe kindsOf(models) + listOf(
            "line", "stackedArea", "shift", "punchCard", "calendar", "outlook", "monthBalance", "dailyBars", "pace",
            "spendingLeft", "salaryBars", "bucketsHeld", "nextDays", "accountValue", "whatIfSavings", "pressure",
            "room",
        )
    }

    @Test
    fun `the kinds offered are listed in the catalog's order, whatever order they come in`() {
        // when
        val panel = panelOf(answerSchema(linkedSetOf(PanelKind.Room, PanelKind.Finding, PanelKind.Budgets)))

        // then
        kindsOf(panel) shouldBe listOf("finding", "budgets", "room")
    }

    @Test
    fun `an answer with panels has its facts as before, and a rate is the one field that's a number or null`() {
        // when
        val schema = answerSchema(ModelsKinds)

        // then
        schema.properties().getValue("facts") shouldBe FactsOnly.properties().getValue("facts")
        schema.getValue("required").jsonArray.map { it.jsonPrimitive.content } shouldBe listOf("facts", "panels")
        val fields = panelOf(schema).properties()
        fields.getValue("rate") shouldBe Json.parseToJsonElement("""{"type": ["number", "null"]}""")
        val text = Json.parseToJsonElement("""{"type": "string"}""")
        val texts = Json.parseToJsonElement("""{"type": "array", "items": {"type": "string"}}""")
        listOf("title", "finding", "highlight", "against", "month", "change").forEach { field ->
            fields.getValue(field) shouldBe text
        }
        listOf("notes", "series").forEach { fields.getValue(it) shouldBe texts }
        fields.getValue("items") shouldBe Json.parseToJsonElement(
            """
            {
              "type": "array",
              "items": {
                "type": "object",
                "properties": {
                  "label": { "type": "string" },
                  "value": { "type": "string" },
                  "note": { "type": "string" }
                },
                "required": ["label", "value", "note"],
                "additionalProperties": false
              }
            }
            """
        )
    }

    @Test
    fun `every object in the schema requires all its fields and allows no other`() {
        listOf(emptySet(), ModelsKinds, PanelKind.entries.toSet()).forEach { kinds ->
            // when
            val objects = objectsIn(answerSchema(kinds))

            // then: the answer and a fact, and with panels a panel and an item
            objects shouldHaveSize (if (kinds.isEmpty()) 2 else 4)
            objects.forEach { schema ->
                val required = schema.getValue("required").jsonArray.map { it.jsonPrimitive.content }
                required shouldBe schema.properties().keys.toList()
                schema.getValue("additionalProperties") shouldBe JsonPrimitive(false)
            }
        }
    }

    // The objects the schema describes, itself and those in it, wherever they are.
    private fun objectsIn(schema: JsonElement): List<JsonObject> = when (schema) {
        is JsonObject -> listOfNotNull(schema.takeIf { it["type"] == JsonPrimitive("object") }) +
            schema.values.flatMap(::objectsIn)
        is JsonArray -> schema.flatMap(::objectsIn)
        else -> emptyList()
    }

    private fun panelOf(schema: JsonObject): JsonObject =
        schema.properties().getValue("panels").jsonObject.getValue("items").jsonObject

    private fun kindsOf(panel: JsonObject): List<String> =
        panel.properties().getValue("kind").jsonObject.getValue("enum").jsonArray.map { it.jsonPrimitive.content }

    private fun JsonObject.properties(): JsonObject = getValue("properties").jsonObject

    private companion object {
        val ModelsKinds = PanelKind.entries.filterTo(LinkedHashSet()) { it.filledBy == PanelFiller.Model }

        // The schema as it was before panels, facts alone.
        val FactsOnly = Json.parseToJsonElement(
            """
            {
              "type": "object",
              "properties": {
                "facts": {
                  "type": "array",
                  "items": {
                    "type": "object",
                    "properties": {
                      "text": { "type": "string" },
                      "notes": { "type": "array", "items": { "type": "string" } }
                    },
                    "required": ["text", "notes"],
                    "additionalProperties": false
                  }
                }
              },
              "required": ["facts"],
              "additionalProperties": false
            }
            """
        ).jsonObject
    }
}
