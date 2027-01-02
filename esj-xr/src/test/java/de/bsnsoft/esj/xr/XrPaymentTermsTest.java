package de.bsnsoft.esj.xr;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.bsnsoft.esj.internal.PaymentTerms;
import de.bsnsoft.esj.xml.InvoiceSyntax;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/**
 * The element chains {@link XrPaymentTerms} and {@link PaymentTerms.Layout} know are those
 * the binding tables of {@code model/bindings/} bind BT-9 and BT-20 to, which the streaming
 * reader reads.
 */
class XrPaymentTermsTest {

    private static final Pattern NAMESPACE = Pattern.compile("\"([a-z]*)\": \"(urn:[^\"]+)\"");

    @ParameterizedTest
    @EnumSource(InvoiceSyntax.class)
    void theChainsAreThoseOfTheBindingTable(InvoiceSyntax syntax) throws IOException {
        String table = Files.readString(Path.of("..", "model", "bindings", switch (syntax) {
            case CII -> "cii.json";
            case UBL_INVOICE -> "ubl-invoice.json";
            case UBL_CREDIT_NOTE -> "ubl-creditnote.json";
        }), StandardCharsets.UTF_8);
        Map<String, String> namespaces = new HashMap<>();
        Matcher matcher = NAMESPACE.matcher(table.substring(table.indexOf("\"namespaces\"")));
        while (matcher.find() && !namespaces.containsKey(matcher.group(1))) {
            namespaces.put(matcher.group(1), matcher.group(2));
        }
        if (!namespaces.containsKey("")) {
            namespaces.put("", syntax.namespace());
        }
        XrPaymentTerms.Spec spec = XrPaymentTerms.spec(syntax);

        String date = xpath(table, "BT-9");
        assertEquals(steps(date, namespaces), spec.date());
        assertEquals(date.contains("@format = '102'"), spec.format102());
        assertEquals(steps(xpath(table, "BT-20"), namespaces), spec.text());

        List<PaymentTerms.Step> container = PaymentTerms.Layout.of(syntax).container();
        assertEquals(spec.date().subList(0, container.size()), container,
                "the element that states one due date lies on the way to it");
        assertEquals(syntax == InvoiceSyntax.CII,
                PaymentTerms.Layout.of(syntax).isFormat102());
    }

    private static String xpath(String table, String id) {
        int at = table.indexOf("\"id\": \"" + id + "\"");
        assertTrue(at > 0, id);
        Matcher xpath = Pattern.compile("\"xpath\": \"([^\"]+)\"").matcher(table);
        assertTrue(xpath.find(at), id);
        return xpath.group(1);
    }

    private static List<PaymentTerms.Step> steps(String xpath, Map<String, String> namespaces) {
        List<PaymentTerms.Step> steps = new ArrayList<>();
        for (String step : xpath.substring(1).split("/")) {
            String name = step.replaceAll("\\[.*$", "");
            int colon = name.indexOf(':');
            String prefix = colon < 0 ? "" : name.substring(0, colon);
            steps.add(new PaymentTerms.Step(namespaces.get(prefix), name.substring(colon + 1)));
        }
        return steps;
    }
}
