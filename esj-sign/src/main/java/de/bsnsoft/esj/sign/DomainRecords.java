package de.bsnsoft.esj.sign;

import de.bsnsoft.esj.Preview;
import java.util.List;
import java.util.Objects;

/**
 * Where the check of a signature looks up what a domain publishes: the TXT records at a name
 * of the DNS. An extension point; {@link DnsRecords} asks the DNS itself.
 *
 * <p>An implementation keeps two things apart, because the check answers differently for
 * them: a name at which nothing is published, and a question that was not answered. A
 * timeout, a refusal and an answer that cannot be read are the second and never the first; an
 * attacker who can suppress an answer must not be able to turn a published key or a published
 * promise into silence.
 */
@Preview
@FunctionalInterface
public interface DomainRecords {

    /**
     * Looks up the TXT records at one name.
     *
     * @param name the name, in lower case ASCII without a trailing dot, for example
     *             {@code _esj.example.de}
     * @return the records, their absence, or why there is no answer
     */
    Answer texts(String name);

    /** What a lookup came to. */
    enum Outcome {

        /** The name has TXT records. */
        FOUND,

        /** The DNS answered that the name does not exist or has no TXT record. */
        ABSENT,

        /** There was no answer that says either. */
        FAILED
    }

    /**
     * The answer to one lookup.
     *
     * @param outcome what the lookup came to
     * @param texts   the TXT records, one text each, with the character strings of a record
     *                joined without a separator; empty unless the outcome is
     *                {@link Outcome#FOUND}
     * @param reason  why there is no answer, as a short phrase such as
     *                {@code 192.0.2.53 (SERVFAIL)}; empty unless the outcome is
     *                {@link Outcome#FAILED}
     */
    @Preview
    record Answer(Outcome outcome, List<String> texts, String reason) {

        /**
         * Copies the texts and refuses a missing member.
         *
         * @param outcome what the lookup came to
         * @param texts   the TXT records
         * @param reason  why there is no answer
         */
        public Answer {
            Objects.requireNonNull(outcome, "outcome");
            texts = List.copyOf(texts);
            Objects.requireNonNull(reason, "reason");
        }

        /**
         * Returns an answer that carries records.
         *
         * @param texts the TXT records, one text each
         * @return the answer
         */
        public static Answer found(List<String> texts) {
            return new Answer(Outcome.FOUND, texts, "");
        }

        /**
         * Returns the answer that nothing is published at the name.
         *
         * @return the answer
         */
        public static Answer absent() {
            return new Answer(Outcome.ABSENT, List.of(), "");
        }

        /**
         * Returns the answer that there is none.
         *
         * @param reason why, as a short phrase
         * @return the answer
         */
        public static Answer failed(String reason) {
            return new Answer(Outcome.FAILED, List.of(), reason);
        }
    }
}
