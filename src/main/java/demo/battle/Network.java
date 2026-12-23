package demo.battle;

import java.util.List;

import ai.beestream.jitnn.F;
import ai.beestream.jitnn.Grad;
import ai.beestream.jitnn.Tensor;
import ai.beestream.jitnn.nn.Linear;
import ai.beestream.jitnn.nn.Module;
import ai.beestream.jitnn.nn.optim.Adam;

/** The sixth: a small neural network. It never starts over but learns on, whatever is painted. */
final class Network extends Module {

    private static final int WIDTH = 64;
    private static final float[] MAP = centred(Fighters.map());

    // tag::network[]
    private final Linear first = child(new Linear(2, WIDTH, 1));
    private final Linear second = child(new Linear(WIDTH, WIDTH, 2));
    private final Linear third = child(new Linear(WIDTH, WIDTH, 3));
    private final Linear colours = child(new Linear(WIDTH, Board.COLOURS, 4));
    private final Adam optimizer = new Adam(parameters(), 0.004f);

    @Override
    public Tensor forward(Tensor places) {
        Tensor x = first.forward(places).silu();
        x = second.forward(x).silu();
        x = third.forward(x).silu();
        return colours.forward(x);
    }

    /** One look at all dots, and a small correction of every weight. @return how wrong it was */
    float learn(Board board) {
        Tensor said = forward(Fighters.dots(centred(board.places)));
        Tensor wrong = F.crossEntropy(said, Tensor.of(board.colours, Board.PLACES));
        wrong.backward();
        optimizer.step();
        float value = wrong.item(); // now it all runs, as one GPU plan
        optimizer.zeroGrad();
        return value;
    }
    // end::network[]

    /** What it thinks of every place of the map, for the colours that there are. */
    byte[] map(Board board) {
        float[] all = Grad.inference(() -> forward(Fighters.dots(MAP))).toFloatArray();
        int[] seen = board.seen;
        var scores = new float[Board.SIDE * Board.SIDE * seen.length];
        for (int i = 0; i < Board.SIDE * Board.SIDE; i++) {
            for (int c = 0; c < seen.length; c++) {
                scores[i * seen.length + c] = all[i * Board.COLOURS + seen[c]];
            }
        }
        return Fighters.map(scores, seen, true);
    }

    /** From -3 to 3: easier to learn from than 0 to 1. */
    private static float[] centred(float[] places) {
        var centred = new float[places.length];
        for (int i = 0; i < places.length; i++) {
            centred[i] = 6 * places[i] - 3;
        }
        return centred;
    }

    static List<String> names() {
        return List.of("Neural network", "learns on while you paint");
    }
}
