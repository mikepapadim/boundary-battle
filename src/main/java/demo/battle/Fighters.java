package demo.battle;

import java.util.List;
import java.util.SplittableRandom;

import ai.beestream.jitnn.Tensor;
import ai.beestream.jitnn.ml.GradientBoosting;
import ai.beestream.jitnn.ml.KNeighbors;
import ai.beestream.jitnn.ml.LinearSvc;
import ai.beestream.jitnn.ml.RandomForest;

/** Five classics of machine learning, all from jitNN and all on the GPU. Each learns from the dots and colours the whole map. */
final class Fighters {

    /** Learns, and answers with a number for each place of the map and each colour: the highest wins. */
    interface Fighter {
        Tensor fight(Board board);
    }

    record Entry(String name, String idea, Fighter fighter) {
    }

    private static final int WAVES = 256;
    private static final float[] MAP = map();
    private static final float[] BENDS = bends();
    private static final float[] BENT_MAP = bend(MAP);

    // tag::fighters[]
    static final List<Entry> ALL = List.of(
            new Entry("Nearest neighbours", "asks the 7 closest dots", board ->
                    new KNeighbors(7).fit(dots(board.once), board.colours).predictProba(dots(MAP))),
            new Entry("Decision tree", "yes or no questions, one after the other", board ->
                    RandomForest.tree(RandomForest.Task.CLASSIFICATION, 8, 1).fit(dots(board.places), board.colours).predictValues(dots(MAP))),
            new Entry("Support vectors", "the widest gap, after bending space", board ->
                    new LinearSvc(20, 100).fit(waves(bend(board.places)), board.colours).decisionFunction(waves(BENT_MAP))),
            new Entry("Gradient boosting", "each small tree corrects those before", board ->
                    new GradientBoosting(true, 24, 0.3f, 4, 4, 1, 128).fit(dots(board.places), board.colours).predictProba(dots(MAP))),
            new Entry("Random forest", "a vote among 16 trees", board ->
                    new RandomForest(RandomForest.Task.CLASSIFICATION, 16, 7, 5).fit(dots(board.places), board.colours).predictValues(dots(MAP))));
    // end::fighters[]

    private Fighters() {
    }

    static Tensor dots(float[] places) {
        return Tensor.of(places, places.length / 2, 2);
    }

    private static Tensor waves(float[] bent) {
        return Tensor.of(bent, bent.length / WAVES, WAVES);
    }

    /** The middle of each place of the map. */
    static float[] map() {
        var map = new float[2 * Board.SIDE * Board.SIDE];
        for (int i = 0; i < map.length / 2; i++) {
            map[2 * i] = (i % Board.SIDE + 0.5f) / Board.SIDE;
            map[2 * i + 1] = (i / Board.SIDE + 0.5f) / Board.SIDE;
        }
        return map;
    }

    private static float[] bends() {
        var random = new SplittableRandom(4);
        var bends = new float[3 * WAVES];
        for (int w = 0; w < WAVES; w++) {
            bends[3 * w] = (float) random.nextGaussian(0, 7);
            bends[3 * w + 1] = (float) random.nextGaussian(0, 7);
            bends[3 * w + 2] = (float) random.nextDouble(2 * Math.PI);
        }
        return bends;
    }

    /** A linear machine draws straight lines only. On 256 random waves in place of x and y, straight lines become curves (Rahimi and Recht, 2007). */
    private static float[] bend(float[] places) {
        var bent = new float[places.length / 2 * WAVES];
        float scale = (float) Math.sqrt(2.0 / WAVES);
        for (int i = 0; i < places.length / 2; i++) { // not in parallel: a class that is being loaded cannot wait for other threads that use it
            for (int w = 0; w < WAVES; w++) {
                bent[i * WAVES + w] = scale * (float) Math.cos(BENDS[3 * w] * places[2 * i] + BENDS[3 * w + 1] * places[2 * i + 1] + BENDS[3 * w + 2]);
            }
        }
        return bent;
    }

    /** Two bytes for each place: the colour, and how sure it is. @param scores as a fighter gives them, or as the network does */
    static byte[] map(float[] scores, int[] seen, boolean raw) {
        int columns = seen.length;
        // for two colours the support vectors give one number: positive for the second
        boolean single = scores.length == Board.SIDE * Board.SIDE;
        var map = new byte[2 * Board.SIDE * Board.SIDE];
        for (int i = 0; i < map.length / 2; i++) {
            int best = 0;
            double top = Double.NEGATIVE_INFINITY;
            double second = Double.NEGATIVE_INFINITY;
            for (int c = 0; c < columns; c++) {
                double score = single ? (c == 0 ? -scores[i] : scores[i]) : scores[i * columns + c];
                if (score > top) {
                    second = top;
                    top = score;
                    best = c;
                } else {
                    second = Math.max(second, score);
                }
            }
            double lead = top - second;
            map[2 * i] = (byte) seen[best];
            map[2 * i + 1] = (byte) (255 * Math.clamp(raw ? Math.tanh(lead) : lead, 0, 1));
        }
        return map;
    }
}
