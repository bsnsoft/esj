package de.bsnsoft.esj.sign;

import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.ResolverStyle;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * One TXT record of this format: members separated by semicolons, {@code v=ESJ1} first.
 *
 * <p>A name can carry TXT records of others, and a wildcard record answers for every name, so
 * a text that does not start with the version is somebody else's and is passed over. A member
 * this version does not know is passed over as well. White space around a member and around
 * its equals sign does not count.
 *
 * @param members the members by name
 */
record PublishedRecord(Map<String, String> members) {

    private static final String VERSION = "ESJ1";

    private static final DateTimeFormatter DAY = DateTimeFormatter
            .ofPattern("uuuu-MM-dd", Locale.ROOT).withResolverStyle(ResolverStyle.STRICT);

    PublishedRecord {
        members = Map.copyOf(members);
    }

    /** A record this version cannot use, with the name of the member that is the reason. */
    static final class Unusable extends Exception {

        private static final long serialVersionUID = 1L;

        private final String member;

        Unusable(String member) {
            super(member);
            this.member = member;
        }

        String member() {
            return member;
        }
    }

    /**
     * Returns the texts at a name that are records of this format, unread.
     *
     * @param texts every TXT record at the name
     */
    static List<String> among(List<String> texts) {
        List<String> found = new ArrayList<>();
        for (String text : texts) {
            String first = text.split(";", 2)[0];
            int equals = first.indexOf('=');
            if (equals >= 0 && "v".equals(first.substring(0, equals).strip())
                    && VERSION.equals(first.substring(equals + 1).strip())) {
                found.add(text);
            }
        }
        return found;
    }

    /**
     * Reads a record.
     *
     * @throws Unusable if a member stands in it twice, or something in it is no member
     */
    static PublishedRecord read(String text) throws Unusable {
        Map<String, String> members = new HashMap<>();
        for (String part : text.split(";")) {
            if (part.isBlank()) {
                continue;
            }
            int equals = part.indexOf('=');
            String name = (equals < 0 ? part : part.substring(0, equals)).strip();
            if (!name.matches("[a-z][a-z0-9_-]{0,31}")) {
                // The name goes into a sentence, and this one is not fit to be quoted.
                throw new Unusable("?");
            }
            if (equals < 0
                    || members.put(name, part.substring(equals + 1).strip()) != null) {
                throw new Unusable(name);
            }
        }
        return new PublishedRecord(members);
    }

    /** Returns a member, or refuses a record without it. */
    String required(String member) throws Unusable {
        String value = members.get(member);
        if (value == null) {
            throw new Unusable(member);
        }
        return value;
    }

    /** Returns a member that is a day, where the record has it. */
    Optional<LocalDate> day(String member) throws Unusable {
        String value = members.get(member);
        if (value == null) {
            return Optional.empty();
        }
        try {
            return Optional.of(LocalDate.parse(value, DAY));
        } catch (DateTimeException e) {
            throw new Unusable(member);
        }
    }
}
