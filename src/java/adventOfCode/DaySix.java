package adventOfCode;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.stream.Collectors;

public class DaySix {
    public static final String INPUT_FILE = "input/day_six.txt";
    /** Lights inside the grid have a wire on all 4 sides
     * Anything less means it lies pon the edge */
    private static final int INTERIOR_DEGREE = 4;

    /** A corner has two wires */
    private static final int CORNER_DEGREE = 2;

    private static final List<Anchor> ANCHORS = List.of(
            new Anchor(1, new Point(47, 30)),
            new Anchor(2, new Point(29, 59)),
            new Anchor(3, new Point(56, 35))
    );

    private static final int TARGET_LIGHT = 2026;

    record Point(long x, long y) {
        Point plus(Point other) {
            return new Point(x + other.x, y + other.y);
        }

        Point minus(Point other) {
            return new Point(x - other.x, y - other.y);
        }
    }

    record Anchor(int light, Point position) {}

    record Grid(Map<Integer, Set<Integer>> wires) {
        static Grid parse(List<String> lines) {
            Map<Integer, Set<Integer>> wires = new HashMap<>();

            for (String line : lines) {
                String[] parts = line.split("-");
                int light = Integer.parseInt(parts[0].trim());
                wires.computeIfAbsent(light, _ -> new HashSet<>());

                Arrays.stream(parts[1].split(","))
                        .map(String::trim)
                        .map(Integer::valueOf)
                        .forEach(other -> connect(wires, light, other));
            }

            return new Grid(wires);
        }

        private static void connect(Map<Integer, Set<Integer>> wires, int a, int b) {
            wires.computeIfAbsent(a, _ -> new HashSet<>()).add(b);
            wires.computeIfAbsent(b, _ -> new HashSet<>()).add(a);
        }

        Set<Integer> neighbours(int light) {
            return wires.getOrDefault(light, Set.of());
        }

        Set<Integer> lightsWithFewerWiresThan(int degree) {
            return wires.keySet().stream()
                    .filter(light -> neighbours(light).size() < degree)
                    .collect(Collectors.toSet());
        }

        Set<Integer> edge() {
            return lightsWithFewerWiresThan(INTERIOR_DEGREE);
        }

        Set<Integer> corners() {
            return lightsWithFewerWiresThan(CORNER_DEGREE + 1);
        }

        int size() {
            int side = (int) Math.round(Math.sqrt(wires.size()));
            if (side * side != wires.size()) {
                throw new IllegalStateException("%d lights do not form a square".formatted(wires.size()));
            }
            return side;
        }

        Map<Integer, Integer> distancesFrom(Set<Integer> sources) {
            Map<Integer, Integer> distance = new HashMap<>();
            Deque<Integer> queue = new ArrayDeque<>();

            for (int source : sources) {
                distance.put(source, 0);
                queue.add(source);
            }

            while (!queue.isEmpty()) {
                int light = queue.poll();
                for (int neighbour: neighbours(light)) {
                    if (distance.putIfAbsent(neighbour, distance.get(light) + 1) == null) {
                        queue.add(neighbour);
                    }
                }
            }

            return distance;
        }

        int center() {
            Map<Integer, Integer> ring = new HashMap<>();
            Deque<Integer> queue = new ArrayDeque<>();

            for (int light : edge()) {
                ring.put(light, 0);
                queue.add(light);
            }

            while (!queue.isEmpty()) {
                int light = queue.poll();
                for (int neighbour : neighbours(light)) {
                    if (ring.putIfAbsent(neighbour, ring.get(light) + 1) == null) {
                        queue.add(neighbour);
                    }
                }
            }

            int innermost = Collections.max(ring.values());
            List<Integer> middle = ring.entrySet()
                    .stream()
                    .filter(entry -> entry.getValue() == innermost)
                    .map(Map.Entry::getKey)
                    .toList();

            if (middle.size() != 1) {
                throw new IllegalStateException("Expected one middle light, found %s".formatted(middle));
            }

            return middle.getFirst();
        }

        /**
         * Untangles the grid into (row, column) positions, in some arbitrary orientation.
         *
         * <p>Pick a corner {@code a} at (0, 0) and a neighboring corner {@code b} at (0, n-1).
         * For any light at (r, c), its distance from {@code a} is {@code r + c} and from b is
         * {@code r + (n-1-c)}, so two walks give both coordinates directly.
         */
        Map<Integer, Point> layout() {
            int last = size() - 1;

            int a = corners().stream().min(Comparator.naturalOrder()).orElseThrow();
            Map<Integer, Integer> fromA = distancesFrom(Set.of(a));

            int b = corners().stream()
                    .filter(corner -> fromA.get(corner) == last)
                    .min(Comparator.naturalOrder())
                    .orElseThrow();
            Map<Integer, Integer> fromB = distancesFrom(Set.of(b));

            Map<Integer, Point> positions = new HashMap<>();
            for (int light : wires.keySet()) {
                int sum = fromA.get(light);
                int other = fromB.get(light);
                positions.put(light, new Point((sum + other - last) / 2, (sum - other + last) / 2));
            }
            return positions;
        }
    }

    /**
     * Maps untangled grid positions onto real-world positions. Three anchors fix the
     * rotation, reflection, spacing and offset all at once.
     *
     * <p>Any grid point p can be written as p1 + alpha * d1 + beta * d2, where d1 and d2 run
     * from anchor 1 to anchors 2 and 3. The real-world point is then t1 + alpha * e1 + beta * e2,
     * with e1 and e2 the same arrows between the anchors' real positions.
     */
    record Orientation(Point p1, Point d1, Point d2, Point t1, Point e1, Point e2, long determinant) {

        static Orientation fit(Map<Integer, Point> layout) {
            Point p1 = layout.get(DaySix.ANCHORS.get(0).light());
            Point p2 = layout.get(DaySix.ANCHORS.get(1).light());
            Point p3 = layout.get(DaySix.ANCHORS.get(2).light());
            Point t1 = DaySix.ANCHORS.get(0).position();

            Point d1 = p2.minus(p1);
            Point d2 = p3.minus(p1);
            long determinant = d1.x() * d2.y() - d2.x() * d1.y();
            if (determinant == 0) {
                throw new IllegalArgumentException("Anchors lie on one line, so they cannot fix the orientation");
            }

            return new Orientation(p1, d1, d2, t1,
                    DaySix.ANCHORS.get(1).position().minus(t1),
                    DaySix.ANCHORS.get(2).position().minus(t1),
                    determinant);
        }

        Point place(Point gridPoint) {
            Point v = gridPoint.minus(p1);

            // Cramer's rule: alpha and beta, both scaled up by the determinant
            long alpha = v.x() * d2.y() - d2.x() * v.y();
            long beta = d1.x() * v.y() - v.x() * d1.y();

            Point offset = new Point(
                    exactDivide(alpha * e1.x() + beta * e2.x(), determinant),
                    exactDivide(alpha * e1.y() + beta * e2.y(), determinant));
            return t1.plus(offset);
        }

        private static long exactDivide(long numerator, long denominator) {
            if (numerator % denominator != 0) {
                throw new IllegalStateException("Anchors do not line up with whole-number positions");
            }
            return numerator / denominator;
        }
    }

    static void main() {
        Path input = Path.of(INPUT_FILE);
        Grid grid = readGrid(input);

        IO.println("Part One: %d".formatted(part_one(grid)));
        IO.println("Part Two: %s".formatted(part_two(grid)));
    }

    static long part_one(Grid grid) {
        return grid.center();
    }

    static Point part_two(Grid grid) {
        return locate(grid);
    }

    static Point locate(Grid grid) {
        Map<Integer, Point> layout = grid.layout();
        if (!layout.containsKey(DaySix.TARGET_LIGHT)) {
            throw new IllegalArgumentException("There is no light with ID %d".formatted(DaySix.TARGET_LIGHT));
        }
        return Orientation.fit(layout).place(layout.get(DaySix.TARGET_LIGHT));
    }

    static Grid readGrid(Path input) throws UncheckedIOException {
        try (var lines = Files.lines(input)) {
            return Grid.parse(lines.map(String::trim).filter(line -> !line.isEmpty()).toList());
        } catch (IOException e) {
            throw new UncheckedIOException("Could not read %s".formatted(input), e);
        }
    }
}
