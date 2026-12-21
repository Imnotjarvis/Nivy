package com.nivy.base.kotlinxserilzation

import androidx.annotation.Keep
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeParseException

/** A day as its ISO text, "2026-11-28". Any other text doesn't read, with a [SerializationException]. */
@Keep
object KSerializerLocalDate : KSerializer<LocalDate> {
    override val descriptor = PrimitiveSerialDescriptor("LocalDate", PrimitiveKind.STRING)

    override fun deserialize(decoder: Decoder): LocalDate = parsed(decoder.decodeString(), LocalDate::parse)

    override fun serialize(encoder: Encoder, value: LocalDate) {
        encoder.encodeString(value.toString())
    }
}

/** A month as its ISO text, "2026-11". Any other text doesn't read, with a [SerializationException]. */
@Keep
object KSerializerYearMonth : KSerializer<YearMonth> {
    override val descriptor = PrimitiveSerialDescriptor("YearMonth", PrimitiveKind.STRING)

    override fun deserialize(decoder: Decoder): YearMonth = parsed(decoder.decodeString(), YearMonth::parse)

    override fun serialize(encoder: Encoder, value: YearMonth) {
        encoder.encodeString(value.toString())
    }
}

// [text] as [parse] reads it: what it can't read fails as any text that isn't of its type does.
private fun <T> parsed(text: String, parse: (String) -> T): T = try {
    parse(text)
} catch (e: DateTimeParseException) {
    throw SerializationException("Not a date: $text", e)
}
