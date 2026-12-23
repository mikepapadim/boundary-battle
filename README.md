# Boundary Battle

Paint some coloured dots. Six ways to learn look at them and colour in the rest: nearest neighbours, a decision tree, a random forest,
gradient boosting, support vectors and a neural network. You see at a glance how each of them thinks, and where it goes wrong.

It is all Java, in one process. All six are from [jitNN](https://github.com/beestream-ai/jitNN) and run on the GPU. [TornadoVM](https://github.com/beehive-lab/TornadoVM) compiles the kernels for the GPU while the
program runs, and a [Quarkus](https://quarkus.io) server puts it on a page.

![Six maps of the same three spirals, then of a chessboard; the network follows while dots are painted](media/boundary-battle.gif)

[The same as a video](media/boundary-battle.mp4)

## Run it

With [JBang](https://www.jbang.dev), without cloning anything:

```bash
jbang battle@mikepapadim/boundary-battle
```

Or from a clone:

```bash
git clone https://github.com/mikepapadim/boundary-battle && cd boundary-battle
jbang battle
```

Then open http://localhost:8093. There is nothing to download but the libraries. TornadoVM comes from Maven Central; there is no SDK to install.

You need Linux x86-64, an NVIDIA GPU and its driver, and the CUDA toolkit 12.6 or newer. JBang fetches JDK 25 if you do not have it.

**Mac:** the Metal driver for Apple silicon is included, but nobody has run this demo on a Mac yet.
[MAC_TESTING.md](MAC_TESTING.md) lists what is left to test.

`PORT` changes the port. The server listens on localhost only.

### Start faster with Leyden

```bash
./run.sh
```

The first run builds the demo and records an [AOT cache](https://openjdk.org/jeps/514). Later runs start from that cache. It needs
JDK 25 on the `PATH` or in `JAVA_HOME`. `./run.sh --plain` starts without the cache.

| Median of 5 starts, RTX 3070, JDK 25.0.2 | Without | With |
|---|---:|---:|
| The page answers | @PLAINPAGE@ | @AOTPAGE@ |
| The network is on the GPU | @PLAINGPU@ | @AOTGPU@ |

The page shows these times for its own start. The kernels are still compiled for the GPU at each start; the cache does not cover them.

## Try

1. **Paint** on any of the six maps, in two colours or more. The neural network follows your hand; the others start over when you stop.
2. **Choose Spirals.** The tree can only cut straight up or across. See what it makes of a spiral.
3. **Choose Chessboard.** Now the tree is at home.
4. **Choose Noisy.** An eighth of the dots have a random colour. Who draws islands around them, and who shrugs?
5. **Show the code.** Each of the five classics is one line.

## How it works

- **Every fifth dot is kept back**, drawn as a ring. The big number says how many of those a map has right. That is what counts: anybody can learn dots by heart.
- **The small number is the time** to learn from the dots and to colour 16,384 places. The first time is longer, because the GPU code has to be
  compiled. Trees grow differently for each board and take seconds; with a thousand dots, a GPU is no advantage for them. It pays with millions.
- **The network never starts over.** It has 64 neurons in each of three layers, and takes about @MS@ ms for a step on an RTX 3070. The others are in
  [`Fighters`](src/main/java/demo/battle/Fighters.java), the network in [`Network`](src/main/java/demo/battle/Network.java).
- **Support vectors draw straight lines only.** They see the dots through 256 random waves, and there a straight line is a curve here
  ([Rahimi and Recht, 2007](https://papers.nips.cc/paper/3182-random-features-for-large-scale-kernel-machines)).
- **Nobody was tuned** for a board. With other settings, others would win.

## Tests

`./mvnw package` runs them. Each of the six has to tell rings apart that no straight line can.

## License

The code is under the [Apache License 2.0](LICENSE).

See also [Watch It Learn](https://github.com/mikepapadim/watch-it-learn): two networks learn your picture by heart.
