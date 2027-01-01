package de.bsnsoft.esj.cli;

import com.fasterxml.jackson.core.JsonGenerator;
import de.bsnsoft.esj.check.Answer;
import de.bsnsoft.esj.check.AnswerPoint;
import de.bsnsoft.esj.check.AnswerText;
import de.bsnsoft.esj.check.AnswerValue;
import java.io.IOException;
import java.util.Optional;

/**
 * Writes the answer for the person who received an invoice as the JSON member
 * {@code answer}, the same object in {@code esj validate --output json}, in {@code esj serve}
 * and in {@code esj mcp}.
 */
final class AnswerJson {

    private AnswerJson() {
    }

    /**
     * Writes the member {@code answer}.
     *
     * @param generator where the member is written, inside an object
     * @param answer    the answer
     * @throws IOException if the generator cannot write
     */
    static void member(JsonGenerator generator, Answer answer) throws IOException {
        generator.writeObjectFieldStart("answer");
        generator.writeStringField("kind", answer.kind().token());
        text(generator, "headline", answer.headline());
        if (answer.noInvoice().isPresent()) {
            generator.writeObjectFieldStart("noInvoice");
            generator.writeStringField("reason", answer.noInvoice().get().token());
            generator.writeBooleanField("dataThere", answer.noInvoice().get().dataThere());
            generator.writeEndObject();
        }
        generator.writeArrayFieldStart("points");
        for (AnswerPoint point : answer.points()) {
            point(generator, point);
        }
        generator.writeEndArray();
        generator.writeArrayFieldStart("remarks");
        for (AnswerPoint remark : answer.remarks()) {
            point(generator, remark);
        }
        generator.writeEndArray();
        generator.writeArrayFieldStart("details");
        for (AnswerText detail : answer.details()) {
            text(generator, null, detail);
        }
        generator.writeEndArray();
        text(generator, "checked", answer.checked());
        text(generator, "neverChecked", answer.neverChecked());
        generator.writeEndObject();
    }

    private static void point(JsonGenerator generator, AnswerPoint point) throws IOException {
        generator.writeStartObject();
        generator.writeStringField("topic", point.topic().token());
        writeOrNull(generator, "rule", point.rule());
        generator.writeArrayFieldStart("rules");
        for (String rule : point.rules()) {
            generator.writeString(rule);
        }
        generator.writeEndArray();
        generator.writeArrayFieldStart("paths");
        for (String path : point.paths()) {
            generator.writeString(path);
        }
        generator.writeEndArray();
        text(generator, "title", point.title());
        text(generator, "text", point.text());
        if (point.request().isPresent()) {
            text(generator, "request", point.request().get());
        }
        generator.writeArrayFieldStart("values");
        for (AnswerValue value : point.values()) {
            generator.writeStartObject();
            generator.writeStringField("role", value.role().token());
            text(generator, "label", value.role().label());
            text(generator, "value", value.value());
            generator.writeEndObject();
        }
        generator.writeEndArray();
        writeOrNull(generator, "ruleText", point.ruleText());
        generator.writeEndObject();
    }

    private static void text(JsonGenerator generator, String name, AnswerText text)
            throws IOException {
        if (name == null) {
            generator.writeStartObject();
        } else {
            generator.writeObjectFieldStart(name);
        }
        generator.writeStringField("de", text.de());
        generator.writeStringField("en", text.en());
        generator.writeEndObject();
    }

    private static void writeOrNull(JsonGenerator generator, String name, Optional<String> value)
            throws IOException {
        if (value.isPresent()) {
            generator.writeStringField(name, value.get());
        } else {
            generator.writeNullField(name);
        }
    }
}
