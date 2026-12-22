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
    fun `the answer comes first, in sentences each with its role, then the panels`() {
        // when
        val schema = answerSchema(ModelsKinds)

        // then: a sentence ends in its role, which says it's whole, and what it's for
        schema.getValue("required").jsonArray.map { it.jsonPrimitive.content } shouldBe listOf("answer", "panels")
        schema.properties().getValue("answer") shouldBe Json.parseToJsonElement(
            """
            {
              "type": "array",
              "items": {
                "type": "object",
                "properties": {
                  "text": { "type": "string" },
                  "role": { "type": "string", "enum": ["answer", "reason", "missing"] }
                },
                "required": ["text", "role"],
                "additionalProperties": false
              }
            }
            """
        )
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
    fun `a panel's fields are text, but a rate, a number or null, and an item ends in its value`() {
        // when
        val fields = panelOf(answerSchema(ModelsKinds)).properties()

        // then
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
                  "note": { "type": "string" },
                  "value": { "type": "string" }
                },
                "required": ["label", "note", "value"],
                "additionalProperties": false
              }
            }
            """
        )
    }

    @Test
    fun `every object in the schema requires all its fields and allows no other`() {
        // when
        val objects = objectsIn(answerSchema(PanelKind.entries.toSet()))

        // then: the whole, a sentence, a panel and an item
        objects shouldHaveSize 4
        objects.forEach { schema ->
            val required = schema.getValue("required").jsonArray.map { it.jsonPrimitive.content }
            required shouldBe schema.properties().keys.toList()
            schema.getValue("additionalProperties") shouldBe JsonPrimitive(false)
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
    }
}
