package adventOfCode;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigInteger;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

public class DayTen {
    private static final String INPUT_FILE = "input/day_ten.txt";
    private static final char CRYSTAL = '#';
    private static final char ROBOT = '@';
    private static final char SHELTER = 'S';

    /** Stands in for "cannot get there"; large, but small enough that adding a few never overflows */
    private static final long UNREACHABLE = Long.MAX_VALUE / 4;

    enum Direction {
        UP(-1, 0), DOWN(1, 0), LEFT(0, -1), RIGHT(0, 1);

        final int rowStep;
        final int colStep;

        Direction(int rowStep, int colStep) {
            this.rowStep = rowStep;
            this.colStep = colStep;
        }
    }

    record Position(int row, int col) {
        Position step(Direction direction) {
            return new Position(row + direction.rowStep, col + direction.colStep);
        }

        List<Position> neighbours() {
            return List.of(
                    new Position(row - 1, col), new Position(row + 1, col),
                    new Position(row, col - 1), new Position(row, col + 1));
        }
    }

    /** One isolated group of robots and the map they live on */
    record Region(List<String> grid) {

        static Region parse(String block) {
            return new Region(block.lines().map(String::strip).filter(line -> !line.isEmpty()).toList());
        }

        List<Position> find(char tile) {
            List<Position> found = new ArrayList<>();
            for (int row = 0; row < grid.size(); row++) {
                for (int col = 0; col < grid.get(row).length(); col++) {
                    if (grid.get(row).charAt(col) == tile) {
                        found.add(new Position(row, col));
                    }
                }
            }
            return found;
        }

        boolean isOpen(Position position) {
            return position.row() >= 0 && position.row() < grid.size()
                    && position.col() >= 0 && position.col() < grid.get(position.row()).length()
                    && grid.get(position.row()).charAt(position.col()) != CRYSTAL;
        }

        /** Fewest moves from {@code start} to every reachable tile, ignoring other robots */
        Map<Position, Integer> distancesFrom(Position start) {
            Map<Position, Integer> distance = new HashMap<>(Map.of(start, 0));
            Deque<Position> queue = new ArrayDeque<>(List.of(start));

            while (!queue.isEmpty()) {
                Position current = queue.poll();
                for (Position next : current.neighbours()) {
                    if (isOpen(next) && !distance.containsKey(next)) {
                        distance.put(next, distance.get(current) + 1);
                        queue.add(next);
                    }
                }
            }
            return distance;
        }

        /**
         * Fewest instructions to get every robot into its own shelter.
         *
         * <p>Robots never need to be routed around each other. If robot A's shortest route runs
         * into robot B, the two can simply trade destinations: B carries on along A's route and A
         * heads for wherever B was going, at no extra cost. So the answer is the cheapest way to
         * pair robots with shelters, where each pairing costs that robot's shortest distance.
         */
        long fewestInstructions() {
            List<Position> robots = find(ROBOT);
            List<Position> shelters = find(SHELTER);
            if (robots.size() > shelters.size()) {
                throw new IllegalStateException("%d robots but only %d shelters".formatted(robots.size(), shelters.size()));
            }

            long[][] cost = new long[robots.size()][shelters.size()];
            for (int r = 0; r < robots.size(); r++) {
                Map<Position, Integer> distance = distancesFrom(robots.get(r));
                for (int s = 0; s < shelters.size(); s++) {
                    Integer steps = distance.get(shelters.get(s));
                    cost[r][s] = steps == null ? UNREACHABLE : steps;
                }
            }

            long total = cheapestAssignment(cost);
            if (total >= UNREACHABLE) {
                throw new IllegalStateException("Some robot cannot reach a free shelter");
            }
            return total;
        }

        /**
         * Fewest broadcast instructions until every robot is on a shelter at the same moment.
         *
         * <p>Every robot is walled into its own compartment, so robots never bump into each other
         * and each one simply follows the broadcast inside its own little maze. The search is A*
         * over where all the robots are at once: it always expands the state whose
         * "instructions so far + a guaranteed minimum still to go" is smallest, so it heads
         * straight for the answer instead of trying every state, and the first fully sheltered
         * state it pulls off the queue is the true minimum.
         */
        int fewestBroadcasts() {
            List<Compartment> compartments = find(ROBOT).stream()
                    .map(robot -> Compartment.around(this, robot))
                    .toList();
            requireSeparate(compartments);
            LowerBound bound = LowerBound.of(compartments);

            record Candidate(List<Integer> tiles, int instructions, int estimate) {}
            PriorityQueue<Candidate> queue = new PriorityQueue<>(Comparator.comparingInt(Candidate::estimate));
            Map<List<Integer>, Integer> fewest = new HashMap<>();

            List<Integer> start = Collections.nCopies(compartments.size(), 0); // tile 0 = robot's start
            fewest.put(start, 0);
            queue.add(new Candidate(start, 0, bound.at(start)));

            while (!queue.isEmpty()) {
                Candidate current = queue.poll();
                if (current.instructions() > fewest.get(current.tiles())) {
                    continue; // a quicker way here was found after this one was queued
                }
                if (allSheltered(compartments, current.tiles())) {
                    return current.instructions();
                }

                for (Direction direction : Direction.values()) {
                    List<Integer> next = new ArrayList<>(compartments.size());
                    for (int i = 0; i < compartments.size(); i++) {
                        next.add(compartments.get(i).next()[direction.ordinal()][current.tiles().get(i)]);
                    }

                    int stillToGo = bound.at(next);
                    int instructions = current.instructions() + 1;
                    if (stillToGo != LowerBound.HOPELESS && instructions < fewest.getOrDefault(next, Integer.MAX_VALUE)) {
                        fewest.put(next, instructions);
                        queue.add(new Candidate(next, instructions, instructions + stillToGo));
                    }
                }
            }
            throw new IllegalStateException("The robots can never all be sheltered at once");
        }

        private static boolean allSheltered(List<Compartment> compartments, List<Integer> tiles) {
            for (int i = 0; i < compartments.size(); i++) {
                if (!compartments.get(i).shelter()[tiles.get(i)]) {
                    return false;
                }
            }
            return true;
        }

        private static void requireSeparate(List<Compartment> compartments) {
            Set<Position> seen = new HashSet<>();
            for (Compartment compartment : compartments) {
                for (Position tile : compartment.tiles()) {
                    if (!seen.add(tile)) {
                        // ponytail: robots sharing space would need a collision-aware search
                        throw new IllegalStateException("Two robots share a compartment at %s".formatted(tile));
                    }
                }
            }
        }
    }

    /**
     * One robot's walled-off compartment as a tiny state machine: tiles numbered from 0 (where
     * the robot starts), and for each instruction, which tile the robot ends up on. Moving into
     * a wall leaves it where it is.
     */
    record Compartment(List<Position> tiles, int[][] next, boolean[] shelter) {

        static Compartment around(Region region, Position robot) {
            List<Position> tiles = new ArrayList<>(List.of(robot));
            Map<Position, Integer> ids = new HashMap<>(Map.of(robot, 0));
            for (int i = 0; i < tiles.size(); i++) {
                for (Position neighbour : tiles.get(i).neighbours()) {
                    if (region.isOpen(neighbour) && !ids.containsKey(neighbour)) {
                        ids.put(neighbour, tiles.size());
                        tiles.add(neighbour);
                    }
                }
            }

            int[][] next = new int[Direction.values().length][tiles.size()];
            boolean[] shelter = new boolean[tiles.size()];
            for (int tile = 0; tile < tiles.size(); tile++) {
                for (Direction direction : Direction.values()) {
                    next[direction.ordinal()][tile] = ids.getOrDefault(tiles.get(tile).step(direction), tile);
                }
                Position position = tiles.get(tile);
                shelter[tile] = region.grid().get(position.row()).charAt(position.col()) == SHELTER;
            }
            return new Compartment(tiles, next, shelter);
        }

        int size() {
            return tiles.size();
        }

        /** For one instruction, every tile a robot could have been on to end up on each tile */
        List<List<Integer>> cameFrom(Direction direction) {
            List<List<Integer>> previous = new ArrayList<>();
            for (int tile = 0; tile < size(); tile++) {
                previous.add(new ArrayList<>());
            }
            for (int tile = 0; tile < size(); tile++) {
                previous.get(next[direction.ordinal()][tile]).add(tile);
            }
            return previous;
        }
    }

    /**
     * A guaranteed minimum number of instructions still needed, which is what keeps A* honest.
     *
     * <p>The whole group can never finish faster than any two of its robots could if they were
     * the only ones there. For every pair, the exact answer for just those two is worked out up
     * front, for every combination of their positions, by searching backwards from "both
     * sheltered". The bound is the worst pair (or the lone robot, if there is only one).
     */
    record LowerBound(List<Compartment> compartments, List<int[]> pairs, List<int[][]> pairDistances,
                      List<int[]> aloneDistances) {
        static final int HOPELESS = -1;

        static LowerBound of(List<Compartment> compartments) {
            List<int[]> pairs = new ArrayList<>();
            List<int[][]> pairDistances = new ArrayList<>();
            for (int i = 0; i < compartments.size(); i++) {
                for (int j = i + 1; j < compartments.size(); j++) {
                    pairs.add(new int[] {i, j});
                    pairDistances.add(pairDistancesToShelter(compartments.get(i), compartments.get(j)));
                }
            }
            List<int[]> alone = compartments.stream().map(LowerBound::distancesToShelter).toList();
            return new LowerBound(compartments, pairs, pairDistances, alone);
        }

        /** The minimum still to go from these robot tiles, or HOPELESS if they can never all shelter */
        int at(List<Integer> tiles) {
            int bound = 0;
            for (int i = 0; i < tiles.size(); i++) {
                int distance = aloneDistances.get(i)[tiles.get(i)];
                if (distance == HOPELESS) {
                    return HOPELESS;
                }
                bound = Math.max(bound, distance);
            }
            for (int p = 0; p < pairs.size(); p++) {
                int[] pair = pairs.get(p);
                int distance = pairDistances.get(p)[tiles.get(pair[0])][tiles.get(pair[1])];
                if (distance == HOPELESS) {
                    return HOPELESS;
                }
                bound = Math.max(bound, distance);
            }
            return bound;
        }

        /** Instructions for one robot to reach a shelter from each tile, searching back from the shelters */
        private static int[] distancesToShelter(Compartment compartment) {
            int[] distance = new int[compartment.size()];
            Arrays.fill(distance, HOPELESS);
            Deque<Integer> queue = new ArrayDeque<>();
            for (int tile = 0; tile < compartment.size(); tile++) {
                if (compartment.shelter()[tile]) {
                    distance[tile] = 0;
                    queue.add(tile);
                }
            }

            List<List<List<Integer>>> cameFrom = Arrays.stream(Direction.values()).map(compartment::cameFrom).toList();
            while (!queue.isEmpty()) {
                int tile = queue.poll();
                for (List<List<Integer>> previous : cameFrom) {
                    for (int before : previous.get(tile)) {
                        if (distance[before] == HOPELESS) {
                            distance[before] = distance[tile] + 1;
                            queue.add(before);
                        }
                    }
                }
            }
            return distance;
        }

        /** Same idea for two robots receiving the same instructions: [tile of a][tile of b] */
        private static int[][] pairDistancesToShelter(Compartment a, Compartment b) {
            int[][] distance = new int[a.size()][b.size()];
            for (int[] row : distance) {
                Arrays.fill(row, HOPELESS);
            }
            Deque<int[]> queue = new ArrayDeque<>();
            for (int tileA = 0; tileA < a.size(); tileA++) {
                for (int tileB = 0; tileB < b.size(); tileB++) {
                    if (a.shelter()[tileA] && b.shelter()[tileB]) {
                        distance[tileA][tileB] = 0;
                        queue.add(new int[] {tileA, tileB});
                    }
                }
            }

            List<List<List<Integer>>> cameFromA = Arrays.stream(Direction.values()).map(a::cameFrom).toList();
            List<List<List<Integer>>> cameFromB = Arrays.stream(Direction.values()).map(b::cameFrom).toList();
            while (!queue.isEmpty()) {
                int[] state = queue.poll();
                for (int direction = 0; direction < Direction.values().length; direction++) {
                    for (int beforeA : cameFromA.get(direction).get(state[0])) {
                        for (int beforeB : cameFromB.get(direction).get(state[1])) {
                            if (distance[beforeA][beforeB] == HOPELESS) {
                                distance[beforeA][beforeB] = distance[state[0]][state[1]] + 1;
                                queue.add(new int[] {beforeA, beforeB});
                            }
                        }
                    }
                }
            }
            return distance;
        }
    }

    /**
     * The Hungarian algorithm: the cheapest way to give each row (robot) its own column
     * (shelter), where there are at least as many columns as rows. O(rows^2 * columns).
     *
     * <p>It keeps a "price" for every row and column so that no pairing ever looks cheaper than
     * zero after prices, then adds rows one at a time, growing a tree of zero-cost pairings from
     * the new row until it reaches a free column, re-pricing whenever it gets stuck. The arrays
     * are 1-based, with index 0 as a placeholder for "the new row being added".
     */
    static long cheapestAssignment(long[][] cost) {
        int rows = cost.length;
        int cols = cost[0].length;
        long[] rowPrice = new long[rows + 1];
        long[] colPrice = new long[cols + 1];
        int[] rowOfCol = new int[cols + 1];   // which row each column is paired with (0 = none)
        int[] previousCol = new int[cols + 1]; // how the search tree reached each column

        for (int row = 1; row <= rows; row++) {
            rowOfCol[0] = row;
            int col = 0;
            long[] slack = new long[cols + 1];
            Arrays.fill(slack, Long.MAX_VALUE);
            boolean[] inTree = new boolean[cols + 1];

            // Grow the tree from the new row until it reaches an unpaired column
            do {
                inTree[col] = true;
                int treeRow = rowOfCol[col];
                long delta = Long.MAX_VALUE;
                int nextCol = 0;

                for (int c = 1; c <= cols; c++) {
                    if (!inTree[c]) {
                        long reduced = cost[treeRow - 1][c - 1] - rowPrice[treeRow] - colPrice[c];
                        if (reduced < slack[c]) {
                            slack[c] = reduced;
                            previousCol[c] = col;
                        }
                        if (slack[c] < delta) {
                            delta = slack[c];
                            nextCol = c;
                        }
                    }
                }

                for (int c = 0; c <= cols; c++) {
                    if (inTree[c]) {
                        rowPrice[rowOfCol[c]] += delta;
                        colPrice[c] -= delta;
                    } else {
                        slack[c] -= delta;
                    }
                }
                col = nextCol;
            } while (rowOfCol[col] != 0);

            // Flip the pairings along the path back to the new row
            do {
                int previous = previousCol[col];
                rowOfCol[col] = rowOfCol[previous];
                col = previous;
            } while (col != 0);
        }

        long total = 0;
        for (int c = 1; c <= cols; c++) {
            if (rowOfCol[c] != 0) {
                total += cost[rowOfCol[c] - 1][c - 1];
            }
        }
        return total;
    }

    static void main() {
        List<Region> regions = readRegions(Path.of(INPUT_FILE));

        IO.println("Part One: %s".formatted(part_one(regions)));
        IO.println("Part Two: %s".formatted(part_two(regions)));
    }

    /** The product can easily outgrow a long, so it is a BigInteger */
    static BigInteger part_one(List<Region> regions) {
        return regions.stream()
                .map(region -> BigInteger.valueOf(region.fewestInstructions()))
                .reduce(BigInteger.ONE, BigInteger::multiply);
    }

    static BigInteger part_two(List<Region> regions) {
        return regions.stream()
                .map(region -> BigInteger.valueOf(region.fewestBroadcasts()))
                .reduce(BigInteger.ONE, BigInteger::multiply);
    }

    /** Regions are separated by blank lines */
    static List<Region> readRegions(Path input) {
        try {
            return Arrays.stream(Files.readString(input).split("\\R\\s*\\R"))
                    .filter(block -> !block.isBlank())
                    .map(Region::parse)
                    .toList();
        } catch (IOException e) {
            throw new UncheckedIOException("Could not read %s".formatted(input), e);
        }
    }
}