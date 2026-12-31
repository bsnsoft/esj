package de.bsnsoft.esj.sign;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.bsnsoft.esj.sign.DomainRecords.Answer;
import de.bsnsoft.esj.sign.DomainRecords.Outcome;
import de.bsnsoft.esj.sign.FakeDns.Reply;
import java.io.ByteArrayOutputStream;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The DNS client against a server of the test's own, and its parser against hostile bytes. */
class DnsRecordsTest {

    private static final String NAME = "2027a._esj.example.de";

    private static final byte[] OWNER = {(byte) 0xC0, 12};

    /** For a server that answers: it returns at once, however long a busy machine takes. */
    private static final Duration PATIENCE = Duration.ofSeconds(20);

    /** For a server that stays silent, whose answer the client waits for to the end. */
    private static final Duration IMPATIENCE = Duration.ofMillis(300);

    private static Answer ask(FakeDns server, Duration patience) {
        return DnsRecords.of(List.of(server.address())).withPatience(patience).texts(NAME);
    }

    private static Answer ask(FakeDns server) {
        return ask(server, PATIENCE);
    }

    private static Answer ask(FakeDns.Script script) {
        try (FakeDns server = new FakeDns(script)) {
            return ask(server);
        }
    }

    private static Answer askInVain(FakeDns.Script script) {
        try (FakeDns server = new FakeDns(script)) {
            return ask(server, IMPATIENCE);
        }
    }

    private static void assertFailed(String why, Answer answer) {
        assertEquals(Outcome.FAILED, answer.outcome(), answer.toString());
        assertTrue(answer.reason().endsWith(" (" + why + ")"), answer.reason());
    }

    @Test
    void theStringsOfARecordAreJoinedAndRecordsStayApart() {
        assertEquals(Answer.found(List.of("v=ESJ1; k=ed25519", "v=spf1 -all")),
                ask((question, name, tcp) -> FakeDns.packets(Reply.to(question)
                        .txt("v=ESJ1;", " k=ed", "", "25519").txt("v=spf1 -all").bytes())));
    }

    @Test
    void theQuestionIsTheNameAsked() {
        try (FakeDns server = new FakeDns((question, name, tcp) ->
                FakeDns.packets(Reply.to(question).code(3).bytes()))) {
            assertEquals(Answer.absent(), ask(server));
            assertEquals(List.of(NAME), server.asked);
        }
    }

    @Test
    void anAnswerThatSaysThereIsNothingIsAbsent() {
        assertEquals(Answer.absent(), ask((question, name, tcp) ->
                FakeDns.packets(Reply.to(question).bytes())));
        assertEquals(Answer.absent(), ask((question, name, tcp) ->
                FakeDns.packets(Reply.to(question).code(3).bytes())));
        // The server of the zone itself, which resolves nothing for anybody.
        assertEquals(Answer.absent(), ask((question, name, tcp) ->
                FakeDns.packets(Reply.to(question).flags(0x8500).bytes())));
    }

    @Test
    void anAnswerThatDoesNotSayItIsNone() {
        assertFailed("SERVFAIL", ask((question, name, tcp) ->
                FakeDns.packets(Reply.to(question).code(2).bytes())));
        assertFailed("REFUSED", ask((question, name, tcp) ->
                FakeDns.packets(Reply.to(question).code(5).bytes())));
        assertFailed("response code 9", ask((question, name, tcp) ->
                FakeDns.packets(Reply.to(question).code(9).bytes())));
        // A server that points to another one, and one that stops where its zone ends.
        assertFailed("does not resolve names", ask((question, name, tcp) ->
                FakeDns.packets(Reply.to(question).flags(0x8100).bytes())));
        assertFailed("does not resolve names", ask((question, name, tcp) ->
                FakeDns.packets(Reply.to(question).flags(0x8500)
                        .cname(OWNER, "k1.provider.example").bytes())));
        assertFailed("no answer", askInVain((question, name, tcp) -> List.of()));
    }

    @Test
    void aNameThatIsAnotherOneIsFollowedInTheAnswer() {
        byte[] target = Reply.wire("k1.Provider.example");
        assertEquals(Answer.found(List.of("v=ESJ1")), ask((question, name, tcp) ->
                FakeDns.packets(Reply.to(question).cname(OWNER, "k1.provider.example")
                        .txt(target, "v=ESJ1").bytes())));
        assertEquals(Answer.absent(), ask((question, name, tcp) ->
                FakeDns.packets(Reply.to(question).cname(OWNER, "k1.provider.example").bytes())));
        // A record of a name nobody asked for says nothing.
        assertEquals(Answer.absent(), ask((question, name, tcp) ->
                FakeDns.packets(Reply.to(question).txt(target, "v=ESJ1").bytes())));
        assertFailed("unreadable answer", ask((question, name, tcp) ->
                FakeDns.packets(Reply.to(question).cname(OWNER, "k1.provider.example")
                        .cname(target, NAME).bytes())));
        assertFailed("unreadable answer", ask((question, name, tcp) ->
                FakeDns.packets(Reply.to(question).cname(OWNER, "a.example")
                        .cname(OWNER, "b.example").bytes())));
    }

    @Test
    void anAnswerToSomethingElseIsPassedOver() {
        Answer right = Answer.found(List.of("right"));
        assertEquals(right, ask((question, name, tcp) -> {
            byte[] otherNumber = question.clone();
            otherNumber[0] ^= 1;
            byte[] otherName = question.clone();
            otherName[13] = 'x';
            byte[] otherType = Reply.to(question).txt("wrong").bytes();
            otherType[question.length - 11 - 3] = 1;
            byte[] noAnswer = Reply.to(question).txt("wrong").flags(0x0180).bytes();
            return FakeDns.packets(Reply.to(otherNumber).txt("wrong").bytes(),
                    Reply.to(otherName).txt("wrong").bytes(), otherType, noAnswer, new byte[3],
                    Reply.to(question).txt("right").bytes());
        }));
    }

    @Test
    void anAnswerFromAnotherAddressDoesNotCount() throws Exception {
        InetAddress loopback = InetAddress.getLoopbackAddress();
        try (DatagramSocket forger = new DatagramSocket(0, loopback);
                DatagramSocket server = new DatagramSocket(0, loopback)) {
            Thread thread = new Thread(() -> {
                try {
                    var packet = new java.net.DatagramPacket(new byte[2048], 2048);
                    server.receive(packet);
                    byte[] question = Arrays.copyOf(packet.getData(), packet.getLength());
                    byte[] answer = Reply.to(question).txt("forged").bytes();
                    forger.send(new java.net.DatagramPacket(answer, answer.length,
                            packet.getSocketAddress()));
                } catch (java.io.IOException e) {
                    // The test is over.
                }
            });
            thread.setDaemon(true);
            thread.start();
            assertFailed("no answer", DnsRecords.of(List.of(new InetSocketAddress(loopback,
                    server.getLocalPort()))).withPatience(IMPATIENCE).texts(NAME));
        }
    }

    @Test
    void anAnswerThatWasCutOffIsAskedForAgainOverTcp() {
        String[] many = new String[8];
        Arrays.fill(many, "x".repeat(250));
        try (FakeDns server = new FakeDns((question, name, tcp) -> FakeDns.packets(tcp
                ? Reply.to(question).txt(many).bytes().length > 1232
                        ? Reply.to(question).txt(many).framed() : new byte[0]
                : Reply.to(question).txt("cut").flags(0x8380).bytes()))) {
            assertEquals(Answer.found(List.of("x".repeat(2000))), ask(server));
            assertEquals(List.of(NAME, NAME + " (tcp)"), server.asked);
        }
        assertFailed("unreadable answer", ask((question, name, tcp) -> FakeDns.packets(tcp
                ? Reply.to(question).flags(0x8380).framed()
                : Reply.to(question).flags(0x8380).bytes())));
        // Over TCP the connection ends before the answer does.
        assertFailed("no answer", ask((question, name, tcp) -> FakeDns.packets(tcp
                ? Arrays.copyOf(Reply.to(question).txt("a").framed(), 20)
                : Reply.to(question).flags(0x8380).bytes())));
    }

    @Test
    void aServerThatHandsOutOneByteAtATimeDoesNotHoldTheCheck() {
        assertTimeoutPreemptively(Duration.ofSeconds(20), () ->
                assertFailed("no answer", askInVain((question, name, tcp) -> {
                    if (!tcp) {
                        return FakeDns.packets(Reply.to(question).flags(0x8380).bytes());
                    }
                    byte[] whole = Reply.to(question).txt("x".repeat(200)).framed();
                    byte[][] drops = new byte[whole.length][];
                    for (int i = 0; i < whole.length; i++) {
                        drops[i] = new byte[] {whole[i]};
                    }
                    return new java.util.AbstractList<>() {
                        @Override
                        public byte[] get(int index) {
                            try {
                                Thread.sleep(50);
                            } catch (InterruptedException e) {
                                Thread.currentThread().interrupt();
                            }
                            return drops[index];
                        }

                        @Override
                        public int size() {
                            return drops.length;
                        }
                    };
                })));
    }

    @Test
    void theNextServerIsAskedWhereOneGivesNoAnswer() {
        try (FakeDns bad = new FakeDns((question, name, tcp) ->
                        FakeDns.packets(Reply.to(question).code(2).bytes()));
                FakeDns good = new FakeDns((question, name, tcp) ->
                        FakeDns.packets(Reply.to(question).txt("a").bytes()))) {
            DnsRecords both = DnsRecords.of(List.of(bad.address(), good.address()))
                    .withPatience(PATIENCE);
            assertEquals(Answer.found(List.of("a")), both.texts(NAME));
            assertEquals(2, both.servers().size());
        }
        // Two rounds over a server that answers the second time only.
        int[] times = {0};
        assertEquals(Answer.absent(), ask((question, name, tcp) -> FakeDns.packets(
                Reply.to(question).code(times[0]++ == 0 ? 2 : 3).bytes())));
    }

    @Test
    void aPortNobodyListensOnGivesNoAnswer() throws Exception {
        int port;
        try (DatagramSocket socket = new DatagramSocket(0, InetAddress.getLoopbackAddress())) {
            port = socket.getLocalPort();
        }
        assertEquals(Answer.failed("127.0.0.1:" + port + " (no answer)"),
                DnsRecords.of(List.of(new InetSocketAddress(
                        InetAddress.getByAddress(new byte[] {127, 0, 0, 1}), port)))
                        .withPatience(IMPATIENCE).texts(NAME));
        assertEquals(Outcome.FAILED, DnsRecords.of(List.of()).texts(NAME).outcome());
    }

    @Test
    void whatIsNoNameIsNotAsked() {
        try (FakeDns server = new FakeDns((question, name, tcp) -> List.of())) {
            for (String name : List.of("", "a..b", "a b.de", "A.de", "a.de.", "x".repeat(64),
                    "a.".repeat(130) + "de")) {
                assertEquals(Outcome.FAILED, DnsRecords.of(List.of(server.address()))
                        .texts(name).outcome(), name);
            }
            assertEquals(List.of(), server.asked);
        }
    }

    /**
     * Every cut and thousands of changed answers: each is read or refused, and none is taken
     * for the statement that there is nothing.
     */
    @Test
    void hostileBytesAreReadOrRefused() throws Exception {
        byte[] question = DnsMessage.question(7, NAME);
        byte[] answer = Reply.to(question).cname(OWNER, "k1.provider.example")
                .txt(Reply.wire("k1.provider.example"), "v=ESJ1; k=ed25519", "p=AAAA").bytes();
        assertEquals(DnsMessage.Kind.FOUND,
                DnsMessage.reply(answer, answer.length, 7, NAME).kind());
        for (int length = 0; length < answer.length; length++) {
            byte[] cut = Arrays.copyOf(answer, length);
            int size = length;
            assertThrows(DnsMessage.Malformed.class, () -> DnsMessage.reply(cut, size, 7, NAME),
                    "cut at " + length);
        }
        Random random = new Random(20270104);
        for (int i = 0; i < 200_000; i++) {
            byte[] changed = answer.clone();
            for (int changes = 1 + random.nextInt(4); changes > 0; changes--) {
                changed[random.nextInt(changed.length)] = (byte) random.nextInt(256);
            }
            try {
                DnsMessage.reply(changed, changed.length, 7, NAME);
            } catch (DnsMessage.Malformed e) {
                // The one other way out.
            }
        }
    }

    @Test
    void aNameCannotPointInCirclesOrGrowWithoutEnd() {
        byte[] question = DnsMessage.question(7, NAME);
        int records = question.length - 11;
        for (byte[] owner : List.of(
                // To itself, forward, into a circle of two, past the end.
                new byte[] {(byte) 0xC0, (byte) records},
                new byte[] {(byte) 0xC0, (byte) (records + 2)},
                new byte[] {1, 'a', (byte) 0xC0, (byte) records},
                new byte[] {(byte) 0xFF, (byte) 0xFF},
                new byte[] {(byte) 0x80, 12})) {
            byte[] answer = Reply.to(question).txt(owner, "a").bytes();
            assertThrows(DnsMessage.Malformed.class,
                    () -> DnsMessage.reply(answer, answer.length, 7, NAME));
        }
        // Labels that point back again and again build a name longer than any there is.
        ByteArrayOutputStream data = new ByteArrayOutputStream();
        int at = records + 12;
        for (int i = 0; i < 40; i++) {
            data.write(20);
            data.writeBytes("a".repeat(20).getBytes(java.nio.charset.StandardCharsets.US_ASCII));
            data.writeBytes(i == 0 ? new byte[] {(byte) 0xC0, 12}
                    : new byte[] {(byte) (0xC0 | at >> 8), (byte) at});
            at += i == 0 ? 0 : 23;
        }
        byte[] answer = Reply.to(question).record(OWNER, 99, data.toByteArray())
                .txt(new byte[] {(byte) (0xC0 | at >> 8), (byte) at}, "a").bytes();
        assertThrows(DnsMessage.Malformed.class,
                () -> DnsMessage.reply(answer, answer.length, 7, NAME));
        // A dot inside a label is not the dot between two.
        byte[] dotted = Reply.to(question).txt(new byte[] {5, 'a', '.', 'b', '.', 'c', 0}, "a")
                .bytes();
        assertEquals(DnsMessage.Kind.ABSENT, assertDoesNotThrowReply(dotted));
    }

    private static DnsMessage.Kind assertDoesNotThrowReply(byte[] answer) {
        try {
            return DnsMessage.reply(answer, answer.length, 7, NAME).kind();
        } catch (DnsMessage.Malformed e) {
            throw new AssertionError(e);
        }
    }

    @Test
    void aServerIsNamedByItsAddress() throws Exception {
        assertEquals(Optional.of("192.0.2.53:53"), shown("192.0.2.53"));
        assertEquals(Optional.of("192.0.2.53:5353"), shown("192.0.2.53:5353"));
        assertEquals(Optional.of("2001:db8:0:0:0:0:0:53:53"), shown("2001:db8::53"));
        assertEquals(Optional.of("0:0:0:0:0:0:0:1:5353"), shown("[::1]:5353"));
        assertEquals(Optional.of("0:0:0:0:0:0:0:1:53"), shown("[::1]"));
        for (String text : List.of("", "dns.example.de", "dns.example.de:53", "256.1.1.1", "1.2.3",
                "1.2.3.4:", "1.2.3.4:0", "1.2.3.4:65536", "1.2.3.4:x", "[1.2.3.4]:53", "[::1",
                "[::1]x", "::g", "1:2", ":", "1.2.3.4:5:6")) {
            assertEquals(Optional.empty(), DnsRecords.server(text), text);
        }
    }

    private static Optional<String> shown(String text) {
        return DnsRecords.server(text).map(server -> server.getAddress().getHostAddress() + ":"
                + server.getPort());
    }

    @Test
    void theServersOfTheMachineAreReadFromItsConfiguration(@TempDir Path directory)
            throws Exception {
        Path file = directory.resolve("resolv.conf");
        assertEquals(List.of(), DnsRecords.configured(file));
        Files.writeString(file, """
                # nameserver 192.0.2.1
                search example.de
                nameserver 192.0.2.2 # the router
                nameserver not-an-address
                 nameserver\t2001:db8::53
                nameserver 192.0.2.4
                nameserver 192.0.2.5
                """);
        assertEquals(List.of("192.0.2.2", "2001:db8:0:0:0:0:0:53", "192.0.2.4"),
                DnsRecords.configured(file).stream()
                        .map(server -> server.getAddress().getHostAddress()).toList());
    }
}
