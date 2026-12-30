package de.bsnsoft.esj.cli;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * A DNS server on the loopback interface that publishes the TXT records a test gives it. A name
 * without an entry does not exist, and one whose list is empty gets no answer at all.
 */
final class TestDns implements AutoCloseable {

    /** The names that were asked for, in order. */
    final List<String> asked = new CopyOnWriteArrayList<>();

    private final Map<String, List<String>> records;
    private final DatagramSocket socket;

    TestDns(Map<String, List<String>> records) {
        this.records = records;
        try {
            this.socket = new DatagramSocket(0,
                    InetAddress.getByAddress(new byte[] {127, 0, 0, 1}));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        Thread thread = new Thread(this::serve, "test-dns");
        thread.setDaemon(true);
        thread.start();
    }

    /** The value of {@code --dns-server} for this server. */
    String option() {
        return "127.0.0.1:" + socket.getLocalPort();
    }

    @Override
    public void close() {
        socket.close();
    }

    private void serve() {
        byte[] buffer = new byte[2048];
        while (!socket.isClosed()) {
            try {
                DatagramPacket packet = new DatagramPacket(buffer, buffer.length);
                socket.receive(packet);
                int end = 12;
                StringBuilder name = new StringBuilder();
                while (buffer[end] != 0) {
                    name.append(name.length() == 0 ? "" : ".").append(new String(buffer, end + 1,
                            buffer[end], StandardCharsets.US_ASCII));
                    end += buffer[end] + 1;
                }
                asked.add(name.toString());
                List<String> texts = records.get(name.toString());
                if (texts != null && texts.isEmpty()) {
                    continue;
                }
                ByteArrayOutputStream answer = new ByteArrayOutputStream();
                answer.write(buffer, 0, 2);
                two(answer, texts == null ? 0x8183 : 0x8180);
                two(answer, 1);
                two(answer, texts == null ? 0 : texts.size());
                two(answer, 0);
                two(answer, 0);
                answer.write(buffer, 12, end + 5 - 12);
                for (String text : texts == null ? List.<String>of() : texts) {
                    two(answer, 0xC00C);
                    two(answer, 16);
                    two(answer, 1);
                    two(answer, 0);
                    two(answer, 60);
                    two(answer, text.length() + 1);
                    answer.write(text.length());
                    answer.writeBytes(text.getBytes(StandardCharsets.US_ASCII));
                }
                byte[] bytes = answer.toByteArray();
                socket.send(new DatagramPacket(bytes, bytes.length, packet.getSocketAddress()));
            } catch (IOException e) {
                // The test closed the socket, which ends the loop.
            }
        }
    }

    private static void two(ByteArrayOutputStream out, int value) {
        out.write(value >> 8);
        out.write(value);
    }
}
