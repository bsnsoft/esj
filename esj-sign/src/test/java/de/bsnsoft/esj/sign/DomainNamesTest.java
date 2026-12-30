package de.bsnsoft.esj.sign;

import static org.junit.jupiter.api.Assertions.assertEquals;

import de.bsnsoft.esj.SemanticDocument;
import de.bsnsoft.esj.SemanticPath;
import de.bsnsoft.esj.SemanticValue;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class DomainNamesTest {

    @Test
    void theDomainOfAnAddressIsFound() {
        for (Map.Entry<String, String> address : Map.ofEntries(
                Map.entry("info@example.de", "example.de"),
                Map.entry(" Info@Mail.EXAMPLE.de. ", "mail.example.de"),
                Map.entry("\"a@b\"@example.de", "example.de"),
                Map.entry("info@m\u00fcller.example", "xn--mller-kva.example"),
                Map.entry("info@M\u00dcLLER.example", "xn--mller-kva.example"),
                // The same word with the dots of the letter as a character of their own.
                Map.entry("info@mu\u0308ller.example", "xn--mller-kva.example"),
                // The first edition of the standard would ask strasse.example.
                Map.entry("info@stra\u00dfe.example", "xn--strae-oqa.example"),
                Map.entry("info@b\u00fccher.b\u00fccher.example",
                        "xn--bcher-kva.xn--bcher-kva.example"),
                Map.entry("info@\u4f8b\u3048.\u30c6\u30b9\u30c8", "xn--r8jz45g.xn--zckzah"),
                Map.entry("info@\u043f\u0440\u0438\u043c\u0435\u0440.example",
                        "xn--e1afmkfd.example")).entrySet()) {
            assertEquals(Optional.of(address.getValue()), DomainNames.ofAddress(address.getKey()),
                    address.getKey());
        }
        for (String address : List.of("", "example.de", "@example.de", "info@", "info@localhost",
                "info@[192.0.2.1]", "info@192.0.2.1", "info@exam ple.de", "info@a..de",
                "info@example.de, x@y", "info@a\u202eb.de", "info@\u2603.de",
                "info@" + "\u00fc".repeat(80) + ".de", "info@" + "a.".repeat(200) + "de")) {
            assertEquals(Optional.empty(), DomainNames.ofAddress(address), address);
        }
    }

    @Test
    void theSellerGivesItsDomainsInTwoPlaces() {
        SemanticPath address = SemanticPath.of("/BG-4/BT-34");
        SemanticPath contact = SemanticPath.of("/BG-4/BG-6/BT-43");
        assertEquals(List.of("post.example", "example.de"), SellerDomains.of(
                SemanticDocument.builder()
                        .put(address, SemanticValue.identifier("x@post.example", "EM"))
                        .put(contact, SemanticValue.of("x@Example.DE")).build()));
        assertEquals(List.of("example.de"), SellerDomains.of(SemanticDocument.builder()
                .put(address, SemanticValue.identifier("a@example.de", "EM"))
                .put(contact, SemanticValue.of("b@example.de")).build()));
        // An address of another scheme can hold an at sign as well.
        assertEquals(List.of(), SellerDomains.of(SemanticDocument.builder()
                .put(address, SemanticValue.identifier("x@example.de", "0088")).build()));
    }

    @Test
    void parentsEndAtTwoLabels() {
        assertEquals(Optional.of("example.de"), DomainNames.parent("mail.example.de"));
        assertEquals(Optional.empty(), DomainNames.parent("example.de"));
        assertEquals(true, DomainNames.isWithin("mail.example.de", "example.de"));
        assertEquals(false, DomainNames.isWithin("badexample.de", "example.de"));
        assertEquals(false, DomainNames.isWithin("example.de", "mail.example.de"));
    }
}
