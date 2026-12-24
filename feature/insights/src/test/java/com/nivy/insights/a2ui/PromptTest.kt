package com.nivy.insights.a2ui

import androidx.a2ui.compose.ui.toJsonSchemaMap
import androidx.a2ui.compose.ui.toJsonSchemaString
import com.nivy.data.insights.PanelKind
import com.nivy.insights.InsightsSample
import com.nivy.insights.answer.offeredKinds
import org.junit.Test
import java.io.File

/**
 * Writes what the full chat would send beside what goes today, under build/a2ui: the system prompt, which is
 * today's rules on the totals, numbers and sentences, then the design guidelines and the catalog's parts, with
 * today's panels as one of them; the parts' JSON schema, as the A2UI library makes it from them; and the totals,
 * the same in both.
 */
class PromptTest {
    @Test
    fun `writes what's sent`() {
        val out = File("build/a2ui").apply { mkdirs() }
        val kinds = offeredKinds(InsightsSample.Payload)
        val today = ofTheData("systemPrompt", kinds) as String
        val (rules, panels) = today.split("\n\nPanels\n")
        val said = " Return JSON that matches the schema: the answer, a sentence at a time, then the panels that show " +
            "what it rests on."
        check(said in rules)
        // Today's schema asks for every field; here a panel has only those it uses.
        val everyField = panels.lines().first { it.startsWith("- Every panel has every field") }
        val onlyTheirs = "- A panel has its kind, title and finding, notes if any, and the fields its kind uses below, no others."
        val prompt = rules.replace(said, " Each answer is a few sentences and what shows them, made of the parts below.") +
            "\n\n" + guidelines() + parts() + "\n\nNivyPanel's panels\n" + panels.substringAfter('\n').replace(everyField, onlyTheirs)
        File(out, "today-prompt.txt").writeText(today)
        File(out, "today-schema.json").writeText("${ofTheData("answerSchema", kinds)}")
        File(out, "payload.json").writeText(InsightsSample.Payload.toJson())
        File(out, "prompt.txt").writeText(prompt)
        File(out, "catalog.json").writeText(NivyCatalog.toJsonSchemaString())
    }

    // What the data module says to the model, which only that module can ask for by name.
    private fun ofTheData(function: String, kinds: Set<PanelKind>): Any? =
        Class.forName("com.nivy.data.insights.InsightsPromptKt").getDeclaredMethod(function, Set::class.java)
            .invoke(null, kinds)

    private fun guidelines(): String = sceneText("guidelines.md")

    // A line for each part: its properties, those it can go without with a question mark, and what it's for.
    private fun parts(): String {
        @Suppress("UNCHECKED_CAST")
        val components = NivyCatalog.toJsonSchemaMap()["components"] as Map<String, Map<String, Any?>>
        return components.entries.joinToString("\n") { (name, schema) ->
            "- $name ${shape(schema)}: ${schema["description"]}"
        }
    }

    @Suppress("UNCHECKED_CAST")
    private fun shape(schema: Map<String, Any?>): String {
        val reference = schema["\$ref"] as? String
        val choices = schema["enum"] as? List<Any?>
        val properties = schema["properties"] as? Map<String, Map<String, Any?>>
        return when {
            reference != null -> when (reference.substringAfterLast('/')) {
                "ChildList" -> "[ids]"
                "ComponentId" -> "id"
                "DynamicNumber" -> "{\"path\": ...}"
                "Action" -> "{\"event\": {name, context}}"
                else -> reference.substringAfterLast('/')
            }
            choices != null -> choices.joinToString("|")
            schema["type"] == "array" -> "[${shape(schema["items"] as Map<String, Any?>)}]" +
                (schema["maxItems"]?.let { " (${schema["minItems"] ?: 0} to $it)" } ?: "")
            properties != null -> {
                val required = (schema["required"] as? Collection<*>).orEmpty()
                properties.filterKeys { it != "component" }.entries.joinToString(", ", "{", "}") { (key, value) ->
                    val said = (value["description"] as? String)?.let { " ($it)" }.orEmpty()
                    "$key${if (key in required) "" else "?"}: ${shape(value)}$said"
                }
            }
            else -> "${schema["type"] ?: "object"}"
        }
    }
}
