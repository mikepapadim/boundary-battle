package demo.battle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.SplittableRandom;

import ai.beestream.jitnn.Backend;
import ai.beestream.jitnn.JitnnRuntime;
import org.junit.jupiter.api.Test;

/** Runs where the demo runs: on the GPU if there is one. */
class BattleTest {

    /** Rings around each other: a straight line cannot tell them apart. */
    private static Board rings(int colours, int dots) {
        var random = new SplittableRandom(colours);
        var all = new float[3 * dots];
        for (int i = 0; i < dots; i++) {
            int colour = random.nextInt(colours);
            double angle = random.nextDouble(2 * Math.PI);
            double far = 0.05 + 0.14 * colour + random.nextDouble(-0.03, 0.03);
            all[3 * i] = (float) (0.5 + far * Math.cos(angle));
            all[3 * i + 1] = (float) (0.5 + far * Math.sin(angle));
            all[3 * i + 2] = colour;
        }
        return new Board(1, all);
    }

    private static void fight(int number) {
        var entry = Fighters.ALL.get(number);
        for (int colours : new int[] {2, 4}) {
            var board = rings(colours, 400);
            byte[] map = Fighters.map(entry.fighter().fight(board).toFloatArray(), board.seen, number == 2);
            double learned = board.right(map, false);
            double kept = board.right(map, true);
            System.out.printf("%s, %d colours: %.2f of what it learned, %.2f of what it did not see%n", entry.name(), colours, learned, kept);
            assertTrue(learned > 0.85 && kept > 0.8, entry.name() + ": " + learned + " and " + kept);
        }
    }

    @Test
    void neighbours() {
        fight(0);
    }

    @Test
    void tree() {
        fight(1);
    }

    @Test
    void vectors() {
        fight(2);
    }

    @Test
    void boosting() {
        fight(3);
    }

    @Test
    void forest() {
        fight(4);
    }

    @Test
    void network() {
        try (var network = new Network()) {
            var board = rings(3, 400);
            for (int i = 0; i < 600; i++) {
                network.learn(board);
            }
            double kept = board.right(network.map(board), true);
            System.out.printf("network: %.2f of what it did not see%n", kept);
            assertTrue(kept > 0.9, "" + kept);
        }
    }

    @Test
    void theGpuAgreesWithPlainJava() {
        var board = rings(3, 300);
        double here = steps(board);
        double plain = JitnnRuntime.with(Backend.REFERENCE, () -> steps(board));
        assertEquals(plain, here, 1e-3);
    }

    private static double steps(Board board) {
        try (var network = new Network()) {
            float wrong = 0;
            for (int i = 0; i < 5; i++) {
                wrong = network.learn(board);
            }
            return wrong;
        }
    }

    @Test
    void boards() {
        assertFalse(new Board(1, new float[0]).worthIt());
        assertFalse(new Board(1, new float[] {0.1f, 0.1f, 2, 0.2f, 0.2f, 2}).worthIt());
        assertThrows(IllegalArgumentException.class, () -> new Board(1, new float[] {0.1f, 0.1f, 7}));
        assertThrows(IllegalArgumentException.class, () -> new Board(1, new float[] {Float.NaN, 0.1f, 1}));
        assertEquals(80, rings(2, 100).dots);
        assertEquals(Board.PLACES, new Board(1, new float[3 * 5000]).dots);
    }
}
