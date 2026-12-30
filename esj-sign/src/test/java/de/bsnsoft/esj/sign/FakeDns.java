package de.bsnsoft.esj.sign;

import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * A DNS server on the loopback interface, over UDP and TCP on one port, that answers what a
 * test tells it to: nothing, one packet or several, right ones or wrong ones.
 */
final class FakeDns implements AutoCloseable {

    /** What the server answers. */
    @FunctionalInterface
    interface Script {

        /** Returns the packets to send for one question, in order; none where it stays silent. */
        List<byte[]> answers(byte[] question, String name, boolean tcp) throws IOException;
    }

    /** The names that were asked for, in order. */
    final List<String> asked = new CopyOnWriteArrayList<>();

    private final DatagramSocket udp;
    private final ServerSocket tcp;
    private final Script script;

    FakeDns(Script script) {
        this.script = script;
        InetAddress loopback = InetAddress.getLoopbackAddress();
        ServerSocket streams = null;
        DatagramSocket packets = null;
        // The port that is free for TCP can be taken for UDP, so another one is tried then.
        for (int left = 20; packets == null; left--) {
            try {
                streams = new ServerSocket(0, 5, loopback);
                packets = new DatagramSocket(streams.getLocalPort(), loopback);
            } catch (IOException e) {
                if (left == 0) {
                    throw new UncheckedIOException(e);
                }
                closeQuietly(streams);
            }
        }
        this.tcp = streams;
        this.udp = packets;
        start("fake-dns-udp", this::serveUdp);
        start("fake-dns-tcp", this::serveTcp);
    }

    InetSocketAddress address() {
        return new InetSocketAddress(udp.getLocalAddress(), udp.getLocalPort());
    }

    @Override
    public void close() {
        udp.close();
        try {
            tcp.close();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static void closeQuietly(ServerSocket socket) {
        try {
            if (socket != null) {
                socket.close();
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static void start(String name, Runnable body) {
        Thread thread = new Thread(body, name);
        thread.setDaemon(true);
        thread.start();
    }

    private void serveUdp() {
        byte[] buffer = new byte[2048];
        while (!udp.isClosed()) {
            try {
                DatagramPacket packet = new DatagramPacket(buffer, buffer.length);
                udp.receive(packet);
                byte[] question = Arrays.copyOf(buffer, packet.getLength());
                String name = name(question);
                asked.add(name);
                for (byte[] answer : script.answers(question, name, false)) {
                    udp.send(new DatagramPacket(answer, answer.length, packet.getSocketAddress()));
                }
            } catch (IOException e) {
                // The socket was closed, which ends the loop.
            }
        }
    }

    private void serveTcp() {
        while (!tcp.isClosed()) {
            try (Socket socket = tcp.accept()) {
                DataInputStream in = new DataInputStream(socket.getInputStream());
                byte[] question = new byte[in.readUnsignedShort()];
                in.readFully(question);
                String name = name(question);
                asked.add(name + " (tcp)");
                for (byte[] answer : script.answers(question, name, true)) {
                    socket.getOutputStream().write(answer);
                    socket.getOutputStream().flush();
                }
            } catch (IOException e) {
                // The socket was closed, or the client gave up.
            }
        }
    }

    /** Reads the name in a question. */
    static String name(byte[] question) {
        StringBuilder name = new StringBuilder();
        for (int at = 12; question[at] != 0; at += question[at] + 1) {
            name.append(name.length() == 0 ? "" : ".")
                    .append(new String(question, at + 1, question[at], StandardCharsets.US_ASCII));
        }
        return name.toString();
    }

    /** Builds one answer from a question. */
    static final class Reply {

        /** The flags of an ordinary resolver: an answer, recursion asked for and there. */
        static final int RESOLVER = 0x8180;

        private final byte[] question;
        private final ByteArrayOutputStream records = new ByteArrayOutputStream();
        private int flags = RESOLVER;
        private int count;

        private Reply(byte[] question) {
            this.question = question;
        }

        static Reply to(byte[] question) {
            return new Reply(question);
        }

        Reply flags(int value) {
            this.flags = value;
            return this;
        }

        Reply code(int value) {
            this.flags = flags & ~0x0F | value;
            return this;
        }

        /** Adds a TXT record at the name of the question, with these character strings. */
        Reply txt(String... strings) {
            return txt(new byte[] {(byte) 0xC0, 12}, strings);
        }

        Reply txt(byte[] owner, String... strings) {
            ByteArrayOutputStream data = new ByteArrayOutputStream();
            for (String string : strings) {
                byte[] bytes = string.getBytes(StandardCharsets.ISO_8859_1);
                data.write(bytes.length);
                data.writeBytes(bytes);
            }
            return record(owner, 16, data.toByteArray());
        }

        Reply cname(byte[] owner, String target) {
            return record(owner, 5, wire(target));
        }

        Reply record(byte[] owner, int type, byte[] data) {
            records.writeBytes(owner);
            two(records, type);
            two(records, 1);
            two(records, 0);
            two(records, 300);
            two(records, data.length);
            records.writeBytes(data);
            count++;
            return this;
        }

        byte[] bytes() {
            int end = 12;
            while (question[end] != 0) {
                end += question[end] + 1;
            }
            end += 5;
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            out.write(question, 0, 2);
            two(out, flags);
            two(out, 1);
            two(out, count);
            two(out, 0);
            two(out, 0);
            out.write(question, 12, end - 12);
            out.writeBytes(records.toByteArray());
            return out.toByteArray();
        }

        /** The answer with its length in front, as TCP carries it. */
        byte[] framed() {
            byte[] bytes = bytes();
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            two(out, bytes.length);
            out.writeBytes(bytes);
            return out.toByteArray();
        }

        static byte[] wire(String name) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            for (String label : name.split("\\.")) {
                out.write(label.length());
                out.writeBytes(label.getBytes(StandardCharsets.US_ASCII));
            }
            out.write(0);
            return out.toByteArray();
        }

        private static void two(ByteArrayOutputStream out, int value) {
            out.write(value >> 8);
            out.write(value);
        }
    }

    /** Returns one packet or none. */
    static List<byte[]> packets(byte[]... packets) {
        return new ArrayList<>(List.of(packets));
    }
}
