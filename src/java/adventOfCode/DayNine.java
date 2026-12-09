package adventOfCode;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

public class DayNine {
    private static final String INPUT_FILE = "input/day_nine.txt";
    private static final char OBSTRUCTION = '#';
    private static final char DAMAGED = '.';

    enum Direction {
        UP(-1, 0), DOWN(1, 0), LEFT(0, -1), RIGHT(0, 1);

        final int rowStep;
        final int colStep;

        Direction(int rowStep, int colStep) {
            this.rowStep = rowStep;
            this.colStep = colStep;
        }

        Direction opposite() {
            return switch (this) {
                case UP -> DOWN;
                case DOWN -> UP;
                case LEFT -> RIGHT;
                case RIGHT -> LEFT;
            };
        }
    }

    /** Every trace shape: what it looks like, how long it takes to print, and which two sides it connects */
    enum Trace {
        VERTICAL('|', 2, Direction.UP, Direction.DOWN),
        HORIZONTAL('-', 3, Direction.LEFT, Direction.RIGHT),
        DOWN_RIGHT('F', 5, Direction.DOWN, Direction.RIGHT),
        DOWN_LEFT('7', 7, Direction.DOWN, Direction.LEFT),
        UP_RIGHT('L', 11, Direction.UP, Direction.RIGHT),
        UP_LEFT('J', 13, Direction.UP, Direction.LEFT);

        final char symbol;
        final int basePrintTime;
        private final Set<Direction> connections;

        Trace(char symbol, int basePrintTime, Direction first, Direction second) {
            this.symbol = symbol;
            this.basePrintTime = basePrintTime;
            this.connections = EnumSet.of(first, second);
        }

        boolean connects(Direction direction) {
            return connections.contains(direction);
        }

        static Trace connecting(Set<Direction> directions) {
            for (Trace trace : values()) {
                if (trace.connections.equals(directions)) {
                    return trace;
                }
            }
            throw new IllegalArgumentException("No trace connects %s".formatted(directions));
        }

        static Trace fromSymbol(char symbol) {
            for (Trace trace : values()) {
                if (trace.symbol == symbol) {
                    return trace;
                }
            }
            throw new IllegalArgumentException("Unknown tile: '%c'".formatted(symbol));
        }
    }

    record Position(int row, int col) {
        Position step(Direction direction) {
            return new Position(row + direction.rowStep, col + direction.colStep);
        }

        /** 1, plus 1 per tile above this one, plus 1000 per tile to its left */
        long factor() {
            return 1 + row + 1000L * col;
        }
    }

    /**
     * The mainboard as the set of shapes each trace tile could still be. A known trace starts
     * with one option, a damaged one with all six. Obstructions and anything off the board are
     * simply absent, which means "never connects".
     */
    record Board(int height, int width, Map<Position, EnumSet<Trace>> options) {

        static Board parse(List<String> lines) {
            Map<Position, EnumSet<Trace>> options = new HashMap<>();

            for (int row = 0; row < lines.size(); row++) {
                String line = lines.get(row);
                for (int col = 0; col < line.length(); col++) {
                    char tile = line.charAt(col);
                    Position position = new Position(row, col);

                    if (tile == DAMAGED) {
                        options.put(position, EnumSet.allOf(Trace.class));
                    } else if (tile != OBSTRUCTION) {
                        options.put(position, EnumSet.of(Trace.fromSymbol(tile)));
                    }
                }
            }

            return new Board(lines.size(), lines.getFirst().length(), options);
        }

        /**
         * Rules out every shape that cannot agree with its neighbours, until nothing changes.
         *
         * <p>A shape fits a tile only if, in every direction, the neighbour can still match it:
         * if the shape connects that way, the neighbour must have some option connecting back;
         * if it does not, the neighbour must have some option that does not connect back.
         * Whenever a tile loses an option, its neighbours are checked again.
         */
        void deduce() {
            Deque<Position> toCheck = new ArrayDeque<>(options.keySet());

            while (!toCheck.isEmpty()) {
                Position position = toCheck.poll();
                EnumSet<Trace> remaining = options.get(position);

                if (remaining.removeIf(trace -> !fits(position, trace))) {
                    if (remaining.isEmpty()) {
                        throw new IllegalStateException("No shape fits at %s".formatted(position));
                    }
                    for (Direction direction : Direction.values()) {
                        Position neighbour = position.step(direction);
                        if (options.containsKey(neighbour)) {
                            toCheck.add(neighbour);
                        }
                    }
                }
            }
        }

        private boolean fits(Position position, Trace trace) {
            for (Direction direction : Direction.values()) {
                Position neighbour = position.step(direction);
                Direction backTowardsUs = direction.opposite();

                boolean possible = trace.connects(direction)
                        ? mayConnect(neighbour, backTowardsUs)
                        : mayNotConnect(neighbour, backTowardsUs);
                if (!possible) {
                    return false;
                }
            }
            return true;
        }

        private boolean mayConnect(Position position, Direction direction) {
            EnumSet<Trace> remaining = options.get(position);
            return remaining != null && remaining.stream().anyMatch(trace -> trace.connects(direction));
        }

        private boolean mayNotConnect(Position position, Direction direction) {
            EnumSet<Trace> remaining = options.get(position);
            return remaining == null || remaining.stream().anyMatch(trace -> !trace.connects(direction));
        }

        /** Total print time of every trace whose shape is known */
        long printTime() {
            long total = 0;
            for (var entry : options.entrySet()) {
                if (entry.getValue().size() == 1) {
                    Trace trace = entry.getValue().iterator().next();
                    total += trace.basePrintTime * entry.getKey().factor();
                }
            }
            return total;
        }

        /** The board as the puzzle draws it: known shapes, '.' for undecided, '#' for obstructions */
        @Override
        public String toString() {
            StringBuilder drawing = new StringBuilder();
            for (int row = 0; row < height; row++) {
                for (int col = 0; col < width; col++) {
                    EnumSet<Trace> remaining = options.get(new Position(row, col));
                    if (remaining == null) {
                        drawing.append(OBSTRUCTION);
                    } else if (remaining.size() == 1) {
                        drawing.append(remaining.iterator().next().symbol);
                    } else {
                        drawing.append(DAMAGED);
                    }
                }
                drawing.append('\n');
            }
            return drawing.toString();
        }
    }

    /**
     * The fixed shape of the board for part two: every trace tile numbered 0..n-1, and every
     * wire (a possible connection between two neighbouring tiles) numbered too. Numbers and
     * arrays instead of maps, because the search copies its state a lot.
     */
    record Layout(List<Position> tiles, int[][] neighbour, int[][] wireAt, int[][] wireEnds) {

        static Layout of(Board board) {
            List<Position> tiles = board.options().keySet().stream()
                    .sorted(Comparator.comparingInt(Position::row).thenComparingInt(Position::col))
                    .toList();
            Map<Position, Integer> ids = new HashMap<>();
            for (int i = 0; i < tiles.size(); i++) {
                ids.put(tiles.get(i), i);
            }

            int directions = Direction.values().length;
            int[][] neighbour = new int[tiles.size()][directions];
            int[][] wireAt = new int[tiles.size()][directions];
            List<int[]> wireEnds = new ArrayList<>();

            for (int tile = 0; tile < tiles.size(); tile++) {
                Arrays.fill(wireAt[tile], -1);
                for (Direction direction : Direction.values()) {
                    neighbour[tile][direction.ordinal()] =
                            ids.getOrDefault(tiles.get(tile).step(direction), -1);
                }
            }

            // Number each wire once, from the tile on its left or top side
            for (int tile = 0; tile < tiles.size(); tile++) {
                for (Direction direction : List.of(Direction.RIGHT, Direction.DOWN)) {
                    int other = neighbour[tile][direction.ordinal()];
                    if (other >= 0) {
                        int wire = wireEnds.size();
                        wireEnds.add(new int[] {tile, other});
                        wireAt[tile][direction.ordinal()] = wire;
                        wireAt[other][direction.opposite().ordinal()] = wire;
                    }
                }
            }

            return new Layout(tiles, neighbour, wireAt, wireEnds.toArray(int[][]::new));
        }

        int size() {
            return tiles.size();
        }

        int wireBetween(int tile, int other) {
            for (int direction = 0; direction < Direction.values().length; direction++) {
                if (neighbour[tile][direction] == other) {
                    return wireAt[tile][direction];
                }
            }
            return -1;
        }
    }

    /**
     * A partly repaired board for part two, thought of as wires rather than shapes: each wire
     * between two neighbouring tiles is on, off or not yet decided. A tile's shape is just
     * which two of its wires are on.
     *
     * <p>Two rules drive everything:
     * <ul>
     *   <li>every tile has exactly two wires on;</li>
     *   <li>no wire may close a loop unless that loop already includes every tile.</li>
     * </ul>
     * To apply the second rule cheaply, the circuit tracks the finished stretches of path: each
     * end of a stretch knows where the other end is and how many tiles the stretch covers.
     */
    static final class Circuit {
        private static final byte UNDECIDED = 0, ON = 1, OFF = 2;

        private final Layout layout;
        private final byte[] wires;
        private final int[] wiresOn;
        private final int[] otherEnd;
        private final int[] pathLength;
        private final Deque<Integer> toCheck = new ArrayDeque<>();

        /** Starts from the given board: undamaged traces fix their four wires, the rest are open */
        static Optional<Circuit> from(Board board) {
            Layout layout = Layout.of(board);
            Circuit circuit = new Circuit(layout);

            for (int tile = 0; tile < layout.size(); tile++) {
                EnumSet<Trace> options = board.options().get(layout.tiles().get(tile));
                if (options.size() != 1) {
                    continue;
                }
                Trace trace = options.iterator().next();
                for (Direction direction : Direction.values()) {
                    int wire = layout.wireAt()[tile][direction.ordinal()];
                    if (trace.connects(direction)) {
                        if (wire < 0 || !circuit.set(wire, ON)) {
                            return Optional.empty(); // points off the board or into an obstruction
                        }
                    } else if (wire >= 0 && !circuit.set(wire, OFF)) {
                        return Optional.empty();
                    }
                }
            }

            for (int tile = 0; tile < layout.size(); tile++) {
                circuit.toCheck.add(tile);
            }
            return Optional.of(circuit);
        }

        private Circuit(Layout layout) {
            this.layout = layout;
            this.wires = new byte[layout.wireEnds().length];
            this.wiresOn = new int[layout.size()];
            this.otherEnd = new int[layout.size()];
            this.pathLength = new int[layout.size()];
            for (int tile = 0; tile < layout.size(); tile++) {
                otherEnd[tile] = tile; // a lone tile is a path of length 1 that starts and ends here
                pathLength[tile] = 1;
            }
        }

        private Circuit(Circuit other) {
            this.layout = other.layout;
            this.wires = other.wires.clone();
            this.wiresOn = other.wiresOn.clone();
            this.otherEnd = other.otherEnd.clone();
            this.pathLength = other.pathLength.clone();
            this.toCheck.addAll(other.toCheck);
        }

        /** Decides one wire; false if that breaks a rule */
        private boolean set(int wire, byte value) {
            if (wires[wire] == value) {
                return true;
            }
            if (wires[wire] != UNDECIDED) {
                return false;
            }

            wires[wire] = value;
            int a = layout.wireEnds()[wire][0];
            int b = layout.wireEnds()[wire][1];
            toCheck.add(a);
            toCheck.add(b);
            return value == OFF || join(a, b);
        }

        /** Records that the stretches of path ending at {@code a} and {@code b} are now one */
        private boolean join(int a, int b) {
            if (++wiresOn[a] > 2 || ++wiresOn[b] > 2) {
                return false;
            }

            if (otherEnd[a] == b) {
                return pathLength[a] == layout.size(); // closing a loop: only fine if it has everything
            }

            int endA = otherEnd[a];
            int endB = otherEnd[b];
            int length = pathLength[a] + pathLength[b];
            otherEnd[endA] = endB;
            otherEnd[endB] = endA;
            pathLength[endA] = length;
            pathLength[endB] = length;

            // If the two new ends sit side by side, the wire between them would close a loop too early.
            // (When the path is just a and b, that wire is the one we just turned on: leave it.)
            int closing = layout.wireBetween(endA, endB);
            boolean closingStillOpen = closing >= 0 && wires[closing] == UNDECIDED;
            return length == layout.size() || !closingStillOpen || set(closing, OFF);
        }

        /** Applies "exactly two wires per tile" until nothing changes; false on a contradiction */
        private boolean settle() {
            while (!toCheck.isEmpty()) {
                int tile = toCheck.poll();
                List<Integer> undecided = undecidedWires(tile);
                int on = wiresOn[tile];

                if (on + undecided.size() < 2) {
                    return false;
                }
                byte forced = on == 2 ? OFF : on + undecided.size() == 2 ? ON : UNDECIDED;
                if (forced != UNDECIDED) {
                    for (int wire : undecided) {
                        if (!set(wire, forced)) {
                            return false;
                        }
                    }
                }
            }
            return true;
        }

        private List<Integer> undecidedWires(int tile) {
            List<Integer> undecided = new ArrayList<>(4);
            for (int wire : layout.wireAt()[tile]) {
                if (wire >= 0 && wires[wire] == UNDECIDED) {
                    undecided.add(wire);
                }
            }
            return undecided;
        }

        /**
         * Whether one loop through every tile is still possible, judged on the wires not yet
         * ruled out. Two things would make it impossible:
         * <ul>
         *   <li>some tiles can no longer be reached at all, or</li>
         *   <li>some part of the board hangs off a single wire (a "bridge"). A loop that visits
         *       both sides must cross between them at least twice, so one wire is not enough.</li>
         * </ul>
         * Uses Tarjan's bridge-finding walk, written with an explicit stack so big boards do not
         * overflow the call stack.
         */
        private boolean canStillFormOneLoop() {
            int n = layout.size();
            int[] discovered = new int[n];   // order each tile was first reached, 0 = not yet
            int[] lowest = new int[n];       // earliest tile reachable without reusing the wire in
            int[] wireIn = new int[n];       // wire used to first reach each tile
            int[] nextDirection = new int[n];
            Deque<Integer> path = new ArrayDeque<>();

            int clock = 1;
            discovered[0] = lowest[0] = clock++;
            wireIn[0] = -1;
            path.push(0);
            int reached = 1;

            while (!path.isEmpty()) {
                int tile = path.peek();
                if (nextDirection[tile] < Direction.values().length) {
                    int direction = nextDirection[tile]++;
                    int wire = layout.wireAt()[tile][direction];
                    if (wire < 0 || wires[wire] == OFF || wire == wireIn[tile]) {
                        continue;
                    }
                    int next = layout.neighbour()[tile][direction];
                    if (discovered[next] == 0) {
                        discovered[next] = lowest[next] = clock++;
                        wireIn[next] = wire;
                        reached++;
                        path.push(next);
                    } else {
                        lowest[tile] = Math.min(lowest[tile], discovered[next]);
                    }
                } else {
                    path.pop();
                    if (!path.isEmpty()) {
                        int parent = path.peek();
                        if (lowest[tile] > discovered[parent]) {
                            return false; // the wire into this tile is a bridge
                        }
                        lowest[parent] = Math.min(lowest[parent], lowest[tile]);
                    }
                }
            }
            return reached == n;
        }

        private boolean isComplete() {
            return Arrays.stream(wiresOn).allMatch(on -> on == 2);
        }

        /**
         * The wire to guess next. Take the end of a stretch of path with the fewest ways to go
         * (it has to go somewhere, and few choices means few wrong guesses), and try heading
         * towards whichever neighbour is itself the most boxed in, so awkward corners get filled
         * before the path wanders off and strands them.
         */
        private int wireToGuess() {
            int bestTile = -1;
            int fewestChoices = Integer.MAX_VALUE;

            for (int tile = 0; tile < layout.size(); tile++) {
                int undecided = undecidedWires(tile).size();
                if (undecided == 0) {
                    continue;
                }
                int choices = wiresOn[tile] == 1 ? undecided : undecided + 4; // path ends first
                if (choices < fewestChoices) {
                    fewestChoices = choices;
                    bestTile = tile;
                }
            }

            int bestWire = -1;
            int mostBoxedIn = Integer.MAX_VALUE;
            for (int direction = 0; direction < Direction.values().length; direction++) {
                int wire = layout.wireAt()[bestTile][direction];
                if (wire >= 0 && wires[wire] == UNDECIDED) {
                    int freedom = undecidedWires(layout.neighbour()[bestTile][direction]).size();
                    if (freedom < mostBoxedIn) {
                        mostBoxedIn = freedom;
                        bestWire = wire;
                    }
                }
            }
            return bestWire;
        }

        /**
         * Depth-first search: apply the rules, then guess one wire (on, then off) and recurse,
         * backing out of any guess that runs into a contradiction.
         */
        Optional<Circuit> solve() {
            if (!settle() || !canStillFormOneLoop()) {
                return Optional.empty();
            }
            if (isComplete()) {
                return Optional.of(this);
            }

            int wire = wireToGuess();
            for (byte guess : new byte[] {ON, OFF}) {
                Circuit attempt = new Circuit(this);
                if (attempt.set(wire, guess)) {
                    Optional<Circuit> solved = attempt.solve();
                    if (solved.isPresent()) {
                        return solved;
                    }
                }
            }
            return Optional.empty();
        }

        Trace shapeAt(int tile) {
            Set<Direction> connections = EnumSet.noneOf(Direction.class);
            for (Direction direction : Direction.values()) {
                int wire = layout.wireAt()[tile][direction.ordinal()];
                if (wire >= 0 && wires[wire] == ON) {
                    connections.add(direction);
                }
            }
            return Trace.connecting(connections);
        }

        long printTime() {
            long total = 0;
            for (int tile = 0; tile < layout.size(); tile++) {
                total += shapeAt(tile).basePrintTime * layout.tiles().get(tile).factor();
            }
            return total;
        }
    }

    static void main() {
        Board board = readBoard(Path.of(INPUT_FILE));

        IO.println("Part One: %d".formatted(part_one(board)));
        IO.println("Part Two: %d".formatted(part_two(board)));
    }

    static long part_one(Board board) {
        board.deduce();
        return board.printTime();
    }

    static long part_two(Board board) {
        return Circuit.from(board)
                .flatMap(Circuit::solve)
                .orElseThrow(() -> new IllegalStateException("No single loop fits this board"))
                .printTime();
    }

    static Board readBoard(Path input) {
        try (var lines = Files.lines(input)) {
            return Board.parse(lines.map(String::trim).filter(line -> !line.isEmpty()).toList());
        } catch (IOException e) {
            throw new UncheckedIOException("Could not read %s".formatted(input), e);
        }
    }
}