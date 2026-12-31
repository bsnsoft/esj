package de.bsnsoft.esj.sign;

import de.bsnsoft.esj.Preview;
import java.io.DataInputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.OutputStream;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Asks the DNS for TXT records, through the servers the machine is configured with or the
 * ones a caller names.
 *
 * <p>It is a client of this module's own, because the one of the Java platform answers in a
 * native executable that no name exists, whatever is asked. It asks one kind of question, over
 * UDP and over TCP where the answer did not fit, every question with a random number and from
 * a port of its own. Every server gets three seconds, and the list is gone through twice.
 *
 * <p>The answer is as trustworthy as the way to the server. Nothing here checks DNSSEC: who
 * controls the network between this machine and its DNS server can forge an answer.
 */
@Preview
public final class DnsRecords implements DomainRecords {

    /** The port a DNS server listens on. */
    private static final int PORT = 53;

    /** How often the list of servers is gone through. */
    private static final int ROUNDS = 2;

    /** How many servers count, as in the resolvers of the usual C libraries. */
    private static final int MAX_SERVERS = 3;

    /** The largest configuration file this class reads. */
    private static final int MAX_CONFIGURATION = 1 << 16;

    private static final Duration PATIENCE = Duration.ofSeconds(3);

    private static final Path CONFIGURATION = Path.of("/etc/resolv.conf");

    /** An IPv6 address as text, with the zone a link-local one needs. */
    private static final Pattern IPV6 =
            Pattern.compile("[0-9A-Fa-f:][0-9A-Fa-f.]*:[0-9A-Fa-f:.]*(?:%[A-Za-z0-9_.-]{1,32})?");

    private static final SecureRandom RANDOM = new SecureRandom();

    private final List<InetSocketAddress> servers;
    private final Duration patience;

    private DnsRecords(List<InetSocketAddress> servers, Duration patience) {
        this.servers = List.copyOf(servers);
        this.patience = patience;
    }

    /**
     * Returns a client that asks the servers {@code /etc/resolv.conf} names, the first three of
     * them. Where that file names none, or is not there, as on Windows, every lookup fails and
     * says so.
     *
     * @return the client
     */
    public static DnsRecords system() {
        return new DnsRecords(configured(CONFIGURATION), PATIENCE);
    }

    /**
     * Returns a client that asks these servers.
     *
     * @param servers the servers, asked in this order
     * @return the client
     */
    public static DnsRecords of(List<InetSocketAddress> servers) {
        return new DnsRecords(servers, PATIENCE);
    }

    /**
     * Returns this client with another time for each server.
     *
     * @param value how long it waits for one server, at least a millisecond
     * @return the client
     */
    public DnsRecords withPatience(Duration value) {
        if (value.toMillis() < 1) {
            throw new IllegalArgumentException("a server gets a millisecond at least");
        }
        return new DnsRecords(servers, value);
    }

    /**
     * Returns the servers this client asks.
     *
     * @return the servers, in the order they are asked in
     */
    public List<InetSocketAddress> servers() {
        return servers;
    }

    /**
     * Reads the address of a server: an IP address, with a port behind a colon where it is not
     * 53, an IPv6 address with a port in square brackets, as {@code [::1]:5353}. A host name is
     * none, because finding its address would be a question to the DNS again.
     *
     * @param text the address as text
     * @return the address, or an empty optional where the text is none
     */
    public static Optional<InetSocketAddress> server(String text) {
        Objects.requireNonNull(text, "text");
        String address = text;
        int port = PORT;
        int colon = text.lastIndexOf(':');
        boolean bracketed = text.startsWith("[");
        if (bracketed || colon >= 0 && colon == text.indexOf(':')) {
            int close = bracketed ? text.indexOf(']') : colon;
            if (close < 0) {
                return Optional.empty();
            }
            address = text.substring(bracketed ? 1 : 0, close);
            String rest = text.substring(bracketed ? close + 1 : close);
            if (!rest.isEmpty()) {
                if (!rest.matches(":[0-9]{1,5}")) {
                    return Optional.empty();
                }
                port = Integer.parseInt(rest.substring(1));
            }
        }
        if (port < 1 || port > 65535) {
            return Optional.empty();
        }
        int chosen = port;
        return address(address, bracketed).map(ip -> new InetSocketAddress(ip, chosen));
    }

    /**
     * Reads an IP address. Four numbers are put together here and the platform is given only a
     * text with a colon, because it looks up everything it does not take for an address.
     */
    private static Optional<InetAddress> address(String text, boolean onlyIpv6) {
        try {
            if (IPV6.matcher(text).matches()) {
                return Optional.of(InetAddress.getByName(text));
            }
            if (onlyIpv6 || !text.matches("[0-9]{1,3}(?:\\.[0-9]{1,3}){3}")) {
                return Optional.empty();
            }
            byte[] octets = new byte[4];
            int i = 0;
            for (String number : text.split("\\.")) {
                int octet = Integer.parseInt(number);
                if (octet > 255) {
                    return Optional.empty();
                }
                octets[i++] = (byte) octet;
            }
            return Optional.of(InetAddress.getByAddress(octets));
        } catch (UnknownHostException e) {
            return Optional.empty();
        }
    }

    /** Reads the servers out of a configuration file. */
    static List<InetSocketAddress> configured(Path file) {
        List<InetSocketAddress> servers = new ArrayList<>();
        String text;
        try (var in = Files.newInputStream(file)) {
            text = new String(in.readNBytes(MAX_CONFIGURATION), StandardCharsets.ISO_8859_1);
        } catch (IOException e) {
            return List.of();
        }
        for (String line : text.split("[\\r\\n]+")) {
            String[] words = line.strip().split("\\s+");
            if (words.length >= 2 && "nameserver".equals(words[0])
                    && servers.size() < MAX_SERVERS) {
                address(words[1], false)
                        .ifPresent(ip -> servers.add(new InetSocketAddress(ip, PORT)));
            }
        }
        return List.copyOf(servers);
    }

    /**
     * Asks the servers until one of them answers that there are records or that there are none.
     *
     * @param name the name
     * @return the answer; where no server gave one, the reason names each server with what it
     *         did
     */
    @Override
    public Answer texts(String name) {
        if (!isQueryName(name)) {
            return Answer.failed("not a name of the DNS");
        }
        if (servers.isEmpty()) {
            return Answer.failed("no DNS server is known on this machine");
        }
        Map<String, String> failures = new LinkedHashMap<>();
        for (int round = 0; round < ROUNDS; round++) {
            for (InetSocketAddress server : servers) {
                if (Thread.currentThread().isInterrupted()) {
                    return Answer.failed("interrupted");
                }
                DnsMessage.Reply reply = ask(server, name);
                switch (reply.kind()) {
                    case FOUND -> {
                        return Answer.found(reply.texts());
                    }
                    case ABSENT -> {
                        return Answer.absent();
                    }
                    default -> failures.put(label(server), reply.reason());
                }
            }
        }
        return Answer.failed(failures.entrySet().stream()
                .map(failure -> failure.getKey() + " (" + failure.getValue() + ")")
                .collect(Collectors.joining(", ")));
    }

    /** Tells whether a name can be asked for: labels of host name characters or underscores. */
    private static boolean isQueryName(String name) {
        return name.length() <= DomainNames.MAX_NAME
                && name.matches("[a-z0-9_-]{1,63}(?:\\.[a-z0-9_-]{1,63})*");
    }

    /**
     * Asks one server. Whatever goes wrong on the way is no answer, and one phrase stands for
     * every such case: whether a dead server refuses a packet or swallows it depends on the
     * network between, and a report must not.
     */
    private DnsMessage.Reply ask(InetSocketAddress server, String name) {
        long deadline = System.nanoTime() + patience.toNanos();
        try {
            DnsMessage.Reply reply = overUdp(server, name, deadline);
            return reply.kind() == DnsMessage.Kind.TRUNCATED
                    ? overTcp(server, name, System.nanoTime() + patience.toNanos()) : reply;
        } catch (IOException e) {
            return DnsMessage.Reply.failed("no answer");
        } catch (DnsMessage.Malformed e) {
            return DnsMessage.Reply.failed("unreadable answer");
        }
    }

    private static DnsMessage.Reply overUdp(InetSocketAddress server, String name, long deadline)
            throws IOException, DnsMessage.Malformed {
        int id = RANDOM.nextInt(1 << 16);
        byte[] question = DnsMessage.question(id, name);
        try (DatagramSocket socket = new DatagramSocket()) {
            // A connected socket takes packets from that address and port alone.
            socket.connect(server);
            socket.send(new DatagramPacket(question, question.length));
            byte[] buffer = new byte[DnsMessage.MAX_MESSAGE];
            while (true) {
                DatagramPacket packet = new DatagramPacket(buffer, buffer.length);
                socket.setSoTimeout(remaining(deadline));
                socket.receive(packet);
                // A packet that answers something else is somebody's guess or a late answer.
                // It is passed over, and the real one may still come.
                if (DnsMessage.answers(buffer, packet.getLength(), id, name)) {
                    return DnsMessage.reply(buffer, packet.getLength(), id, name);
                }
            }
        }
    }

    private static DnsMessage.Reply overTcp(InetSocketAddress server, String name, long deadline)
            throws IOException, DnsMessage.Malformed {
        int id = RANDOM.nextInt(1 << 16);
        byte[] question = DnsMessage.question(id, name);
        try (Socket socket = new Socket()) {
            socket.connect(server, remaining(deadline));
            byte[] framed = new byte[question.length + 2];
            framed[0] = (byte) (question.length >> 8);
            framed[1] = (byte) question.length;
            System.arraycopy(question, 0, framed, 2, question.length);
            OutputStream out = socket.getOutputStream();
            out.write(framed);
            out.flush();
            DataInputStream in = new DataInputStream(socket.getInputStream());
            byte[] size = read(socket, in, 2, deadline);
            int length = (size[0] & 0xFF) << 8 | size[1] & 0xFF;
            DnsMessage.Reply reply =
                    DnsMessage.reply(read(socket, in, length, deadline), length, id, name);
            if (reply.kind() == DnsMessage.Kind.TRUNCATED) {
                throw new DnsMessage.Malformed("cut off, over TCP");
            }
            return reply;
        }
    }

    /** Reads exactly so many bytes, and gives up at the deadline however slowly they come. */
    private static byte[] read(Socket socket, DataInputStream in, int length, long deadline)
            throws IOException {
        byte[] bytes = new byte[length];
        int filled = 0;
        while (filled < length) {
            socket.setSoTimeout(remaining(deadline));
            int read = in.read(bytes, filled, length - filled);
            if (read < 0) {
                throw new EOFException("the server closed the connection");
            }
            filled += read;
        }
        return bytes;
    }

    /** Returns the milliseconds until the deadline, never zero, which would mean forever. */
    private static int remaining(long deadline) throws SocketTimeoutException {
        long left = (deadline - System.nanoTime()) / 1_000_000;
        if (left <= 0) {
            throw new SocketTimeoutException("no answer in time");
        }
        return (int) Math.min(left, Integer.MAX_VALUE);
    }

    /** Returns a server as text, with its port where that is not the usual one. */
    private static String label(InetSocketAddress server) {
        InetAddress address = server.getAddress();
        String text = address == null ? server.getHostString() : address.getHostAddress();
        if (server.getPort() == PORT) {
            return text;
        }
        return (address instanceof Inet6Address ? "[" + text + "]" : text) + ":"
                + server.getPort();
    }
}
