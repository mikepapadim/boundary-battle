package demo.battle;

import java.util.Arrays;

/**
 * The dots that somebody painted. Every fifth is kept back, to ask later about dots that nobody has learned from.
 * jitNN keeps a compiled plan for each size, so the dots always fill the same number of places: they are repeated until it is full.
 */
final class Board {

    static final int PLACES = 1024;
    static final int SIDE = 128; // of a map
    static final int COLOURS = 4;

    final int number;
    final int dots; // to learn from
    final float[] all; // x, y and colour of each dot, as painted
    final float[] places = new float[2 * PLACES]; // x and y, from 0 to 1
    final int[] colours = new int[PLACES];
    final float[] once = new float[2 * PLACES]; // the same without repeating; the rest is far away
    final int[] seen; // colours that there are to learn, in order

    /** @param all x and y from 0 to 1 and the colour, for each dot */
    Board(int number, float[] all) {
        this.number = number;
        this.all = all;
        int count = 0;
        for (int i = 0; i < all.length / 3; i++) {
            if (!Float.isFinite(all[3 * i]) || !Float.isFinite(all[3 * i + 1]) || all[3 * i + 2] < 0 || all[3 * i + 2] >= COLOURS) {
                throw new IllegalArgumentException("not a dot");
            }
            if (!keptBack(i) && count < PLACES) {
                places[2 * count] = all[3 * i];
                places[2 * count + 1] = all[3 * i + 1];
                colours[count++] = (int) all[3 * i + 2];
            }
        }
        dots = count;
        seen = Arrays.stream(colours, 0, dots).distinct().sorted().toArray();
        Arrays.fill(once, 1000);
        System.arraycopy(places, 0, once, 0, 2 * dots);
        for (int i = dots; dots > 0 && i < PLACES; i++) {
            places[2 * i] = places[2 * (i % dots)];
            places[2 * i + 1] = places[2 * (i % dots) + 1];
            colours[i] = colours[i % dots];
        }
    }

    static boolean keptBack(int dot) {
        return dot % 5 == 4;
    }

    /** With one colour there is nothing to tell apart. */
    boolean worthIt() {
        return seen.length > 1;
    }

    /** @return the part of the dots, learned or kept back, that lie on their own colour in the map; -1 if there are none */
    double right(byte[] map, boolean keptBack) {
        int right = 0;
        int count = 0;
        for (int i = 0; i < all.length / 3; i++) {
            if (keptBack(i) == keptBack) {
                int x = Math.clamp((int) (all[3 * i] * SIDE), 0, SIDE - 1);
                int y = Math.clamp((int) (all[3 * i + 1] * SIDE), 0, SIDE - 1);
                right += map[2 * (y * SIDE + x)] == (int) all[3 * i + 2] ? 1 : 0;
                count++;
            }
        }
        return count == 0 ? -1 : (double) right / count;
    }
}
