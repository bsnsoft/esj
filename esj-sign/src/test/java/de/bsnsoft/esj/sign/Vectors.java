package de.bsnsoft.esj.sign;

import com.fasterxml.jackson.core.JsonFactory;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Reads the published vectors of {@code conformance/signature}. */
final class Vectors {

    private Vectors() {
    }

    /** One file of the directory. */
    static byte[] file(String name) {
        try (InputStream in = Vectors.class.getResourceAsStream("/conformance/signature/" + name)) {
            if (in == null) {
                throw new IllegalArgumentException("no such file: " + name);
            }
            return in.readAllBytes();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** The key every signed file of the directory is signed with, which is no secret. */
    static KeyPair key() {
        return SignatureKeys.read(new String(file("throwaway-key.pem"), StandardCharsets.US_ASCII));
    }

    /** The index of the directory, as maps, lists, strings and nulls. */
    @SuppressWarnings("unchecked")
    static Map<String, Object> index() {
        try (JsonParser parser = new JsonFactory().createParser(file("vectors.json"))) {
            parser.nextToken();
            return (Map<String, Object>) value(parser);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static Object value(JsonParser parser) throws IOException {
        switch (parser.currentToken()) {
            case START_OBJECT -> {
                Map<String, Object> members = new LinkedHashMap<>();
                while (parser.nextToken() != JsonToken.END_OBJECT) {
                    String name = parser.currentName();
                    parser.nextToken();
                    members.put(name, value(parser));
                }
                return members;
            }
            case START_ARRAY -> {
                List<Object> elements = new ArrayList<>();
                while (parser.nextToken() != JsonToken.END_ARRAY) {
                    elements.add(value(parser));
                }
                return elements;
            }
            case VALUE_NULL -> {
                return null;
            }
            case VALUE_STRING -> {
                return parser.getText();
            }
            default -> throw new IOException("not expected here: " + parser.currentToken());
        }
    }
}
