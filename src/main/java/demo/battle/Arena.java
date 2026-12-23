package demo.battle;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.concurrent.CopyOnWriteArraySet;
import java.util.function.Consumer;

import ai.beestream.jitnn.Backend;
import ai.beestream.jitnn.JitnnRuntime;
import ai.beestream.jitnn.Tensor;
import io.quarkus.runtime.ShutdownEvent;
import io.quarkus.runtime.StartupEvent;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import org.jboss.logging.Logger;

/** One thread with all six. The classics start over with every new board, one after the other; the network learns in between. One arena for all pages. */
@ApplicationScoped
public class Arena {

    private static final Logger LOG = Logger.getLogger("Battle");
    private static final long BETWEEN = 60_000_000; // ns that the network gets at a time
    private static final int ENOUGH = 4000; // steps of the network for one board

    public record Status(boolean ready, String problem, String device, double stepMillis) {
    }

    private final CopyOnWriteArraySet<Consumer<byte[]>> pages = new CopyOnWriteArraySet<>();
    private volatile Status status = new Status(false, "", "", 0);
    private volatile Board wanted;
    private volatile boolean forget;
    private volatile long gpuMillis;
    private volatile boolean open = true;
    private Thread arena;

    void start(@Observes StartupEvent event) {
        arena = Thread.ofPlatform().name("arena").daemon().start(() -> {
            try {
                fight();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } catch (Throwable e) { // TornadoVM reports a missing GPU as an Error
                LOG.error("the battle is over", e);
                status = new Status(false, String.valueOf(e.getMessage()), "", 0);
            }
        });
    }

    void stop(@Observes ShutdownEvent event) throws InterruptedException {
        open = false;
        if (arena != null) {
            arena.join(2000);
        }
    }

    private void fight() throws Exception {
        long begin = System.nanoTime();
        var network = new Network();
        // compiles the network for the GPU; later steps replay it. The classics compile when they first fight
        var trial = new Board(0, new float[] {0.2f, 0.5f, 0, 0.8f, 0.5f, 1});
        network.learn(trial);
        network.map(trial);
        network.close();
        network = new Network();
        String device = JitnnRuntime.backend() != Backend.TORNADO ? "CPU, slowly: jitNN found no GPU" : JitnnRuntime.onMetal() ? "GPU (Metal)" : JitnnRuntime.onCuda() ? "GPU (CUDA)" : "GPU";
        gpuMillis = Start.millis();
        LOG.infof("the network is on the %s after %d ms", device, (System.nanoTime() - begin) / 1_000_000);
        status = new Status(true, "", device, 0);
        Board board = null;
        int turn = 0;
        int steps = 0;
        double seconds = 0;
        while (open) {
            Board next = wanted;
            if (next != board) {
                board = next;
                turn = 0;
                steps = 0;
                seconds = 0;
            }
            if (forget) {
                forget = false;
                network.close();
                network = new Network();
                steps = 0;
                seconds = 0;
            }
            if (board == null || !board.worthIt() || pages.isEmpty() || turn == Fighters.ALL.size() && steps >= ENOUGH) {
                Thread.sleep(20);
                continue;
            }
            if (steps < ENOUGH) {
                long start = System.nanoTime();
                int before = steps;
                while (System.nanoTime() - start < BETWEEN) {
                    network.learn(board);
                    steps++;
                }
                seconds += (System.nanoTime() - start) / 1e9;
                status = new Status(true, "", device, (System.nanoTime() - start) / 1e6 / (steps - before));
                tell(board, Fighters.ALL.size(), seconds * 1000, steps, network.map(board));
            }
            if (turn < Fighters.ALL.size() && wanted == board) { // if somebody painted on, it is not worth the time
                long start = System.nanoTime();
                boolean raw = turn == 2;
                Tensor scores = Fighters.ALL.get(turn).fighter().fight(board);
                byte[] map = Fighters.map(scores.toFloatArray(), board.seen, raw);
                tell(board, turn++, (System.nanoTime() - start) / 1e6, 0, map);
            }
        }
        network.close();
    }

    /** The number of the board and of the fighter, its time, how many learned dots and how many kept back it has right, its steps, and its map. */
    private void tell(Board board, int fighter, double millis, int steps, byte[] map) {
        byte[] news = ByteBuffer.allocate(24 + map.length).order(ByteOrder.LITTLE_ENDIAN).putInt(board.number).putInt(fighter).putFloat((float) millis)
                .putFloat((float) board.right(map, false)).putFloat((float) board.right(map, true)).putInt(steps).put(map).array();
        pages.forEach(page -> page.accept(news));
    }

    void paint(Board board) {
        wanted = board;
    }

    void forget() {
        forget = true;
    }

    void watch(Consumer<byte[]> page) {
        pages.add(page);
    }

    void leave(Consumer<byte[]> page) {
        pages.remove(page);
    }

    /** From the start of the JVM to the first step of the network; 0 until then. */
    long gpuMillis() {
        return gpuMillis;
    }

    Status status() {
        return status;
    }
}
