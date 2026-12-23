package demo.battle;

import java.nio.ByteOrder;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

import io.quarkus.websockets.next.OnBinaryMessage;
import io.quarkus.websockets.next.OnClose;
import io.quarkus.websockets.next.OnOpen;
import io.quarkus.websockets.next.OnTextMessage;
import io.quarkus.websockets.next.WebSocket;
import io.quarkus.websockets.next.WebSocketConnection;
import io.vertx.core.buffer.Buffer;
import jakarta.inject.Inject;

/** Dots in, maps out. */
@WebSocket(path = "/arena")
public class ArenaSocket {

    private static final Map<String, Consumer<byte[]>> PAGES = new ConcurrentHashMap<>();

    @Inject
    Arena arena;

    @OnOpen
    void open(WebSocketConnection connection) {
        Consumer<byte[]> page = news -> connection.sendBinary(Buffer.buffer(news)).subscribe().with(done -> { }, failed -> { });
        PAGES.put(connection.id(), page);
        arena.watch(page);
    }

    @OnClose
    void close(WebSocketConnection connection) {
        var page = PAGES.remove(connection.id());
        if (page != null) {
            arena.leave(page);
        }
    }

    /** The number of the board, then x, y and colour of each dot. */
    @OnBinaryMessage
    void paint(Buffer message) {
        var numbers = java.nio.ByteBuffer.wrap(message.getBytes()).order(ByteOrder.LITTLE_ENDIAN);
        if (numbers.remaining() % 12 != 4) {
            return;
        }
        int number = numbers.getInt();
        var dots = new float[numbers.remaining() / 4];
        numbers.asFloatBuffer().get(dots);
        try {
            arena.paint(new Board(number, dots));
        } catch (IllegalArgumentException e) {
            // not dots
        }
    }

    @OnTextMessage
    void act(String message) {
        if (message.equals("forget")) {
            arena.forget();
        }
    }
}
