package adventOfCode;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class DayTwelve {
    private static final String INPUT_FILE = "input/day_twelve.txt";
    private static final char WORKSHOP = 'T';
    private static final int EXPANSIONS = 8;
    private static final char OPEN = '.';

    private static final Pattern ROOM_HEADER = Pattern.compile("Room \"(.)\":");

    enum Side {
        NORTH(-1, 0), SOUTH(1, 0), WEST(0, -1), EAST(0, 1);

        final int rowStep;
        final int colStep;

        Side(int rowStep, int colStep) {
            this.rowStep = rowStep;
            this.colStep = colStep;
        }

        Side opposite() {
            return switch (this) {
                case NORTH -> SOUTH;
                case SOUTH -> NORTH;
                case WEST -> EAST;
                case EAST -> WEST;
            };
        }

        /** True for the sides whose doors are listed top to bottom (by row), false for left to right */
        boolean isVertical() {
            return this == WEST || this == EAST;
        }
    }

    /** A room type: what fills it in recursive mode, and its walls in mundane mode */
    record Room(char name, List<String> template, List<String> layout) {
        int size() {
            return layout.size();
        }

        char childAt(int row, int col) {
            return template.get(row).charAt(col);
        }
    }

    /**
     * One mundane room's doors: where each sits along its wall, and the walking distance between
     * every pair of doors (or none, if a wall separates them).
     */
    record Doors(int[] offset, long[][] distance) {
        static final long NONE = -1;

        static Doors of(Room room) {
            int size = room.size();
            int[] offset = new int[Side.values().length];
            int[][] cell = new int[Side.values().length][];
            for (Side side : Side.values()) {
                for (int along = 0; along < size; along++) {
                    int row = side.isVertical() ? along : side == Side.NORTH ? 0 : size - 1;
                    int col = side.isVertical() ? (side == Side.WEST ? 0 : size - 1) : along;
                    if (room.layout().get(row).charAt(col) == OPEN) {
                        offset[side.ordinal()] = along;
                        cell[side.ordinal()] = new int[] {row, col};
                    }
                }
            }

            long[][] distance = new long[Side.values().length][];
            for (Side from : Side.values()) {
                int[][] steps = stepsFrom(room, cell[from.ordinal()]);
                distance[from.ordinal()] = new long[Side.values().length];
                for (Side to : Side.values()) {
                    int[] target = cell[to.ordinal()];
                    int value = steps[target[0]][target[1]];
                    distance[from.ordinal()][to.ordinal()] = from == to || value < 0 ? NONE : value;
                }
            }
            return new Doors(offset, distance);
        }

        private static int[][] stepsFrom(Room room, int[] start) {
            int size = room.size();
            int[][] steps = new int[size][size];
            for (int[] row : steps) {
                Arrays.fill(row, -1);
            }
            steps[start[0]][start[1]] = 0;
            Deque<int[]> queue = new ArrayDeque<>(List.<int[]>of(start));
            while (!queue.isEmpty()) {
                int[] at = queue.poll();
                for (Side side : Side.values()) {
                    int row = at[0] + side.rowStep;
                    int col = at[1] + side.colStep;
                    if (row >= 0 && row < size && col >= 0 && col < size
                            && room.layout().get(row).charAt(col) == OPEN && steps[row][col] < 0) {
                        steps[row][col] = steps[at[0]][at[1]] + 1;
                        queue.add(new int[] {row, col});
                    }
                }
            }
            return steps;
        }

        /** A junction is a room where some door leads to two or more others: a real choice of route */
        boolean isJunction() {
            for (long[] from : distance) {
                if (Arrays.stream(from).filter(d -> d != NONE).count() >= 2) {
                    return true;
                }
            }
            return false;
        }
    }

    /** Where a walk leaves a block: through which side, at which room along that side, after how many steps */
    record Exit(Side side, long index, long steps) {}

    /**
     * The whole fractal workshop, never built. A "block" is a room type expanded to some level:
     * level 0 is a single mundane room, and level L is the type's template with every name
     * replaced by a level L-1 block. The workshop is the top room at level EXPANSIONS + 1.
     *
     * <p>The key fact that makes this tractable: most room types are pipes, where each door
     * leads to at most one other door. A block built only from pipes is a pipe too, so a walk
     * entering it has exactly one way out (or none). Those walks are worked out once per block
     * type, level and door, remembered, and reused everywhere the block appears. Only blocks
     * containing junctions are opened up, and a real shortest-path search runs over them.
     */
    static final class Workshop {
        private final Map<Character, Room> rooms;
        private final Map<Character, Doors> doors = new HashMap<>();
        private final int size;
        private final int topLevel;
        private final long[] roomsAcross; // roomsAcross[L] = width of a level-L block, in rooms
        private final Map<String, Boolean> hasJunction = new HashMap<>();
        private final Map<String, long[]> pipeExits = new HashMap<>();
        private final Map<String, Optional<long[][]>> middleDoorSummaries = new HashMap<>();

        private static final long UNKNOWN = -2;
        private static final long DEAD_END = -1;

        Workshop(Map<Character, Room> rooms, int expansions) {
            this.rooms = rooms;
            this.size = rooms.get(WORKSHOP).size();
            this.topLevel = expansions + 1;
            this.roomsAcross = new long[topLevel + 1];
            roomsAcross[0] = 1;
            for (int level = 1; level <= topLevel; level++) {
                roomsAcross[level] = Math.multiplyExact(roomsAcross[level - 1], size);
            }
            rooms.forEach((name, room) -> doors.put(name, Doors.of(room)));
        }

        boolean hasJunction(char type, int level) {
            String key = type + ":" + level;
            Boolean known = hasJunction.get(key);
            if (known != null) {
                return known;
            }
            boolean result;
            if (level == 0) {
                result = doors.get(type).isJunction();
            } else {
                result = false;
                Room room = rooms.get(type);
                for (int row = 0; row < size && !result; row++) {
                    for (int col = 0; col < size && !result; col++) {
                        result = hasJunction(room.childAt(row, col), level - 1);
                    }
                }
            }
            hasJunction.put(key, result);
            return result;
        }

        /** The mundane room type sitting at position {@code index} along {@code side} of a block */
        char roomOnSide(char type, int level, Side side, long index) {
            while (level > 0) {
                long span = roomsAcross[level - 1];
                int child = (int) (index / span);
                int row = side.isVertical() ? child : side == Side.NORTH ? 0 : size - 1;
                int col = side.isVertical() ? (side == Side.WEST ? 0 : size - 1) : child;
                type = rooms.get(type).childAt(row, col);
                index %= span;
                level--;
            }
            return type;
        }

        /** Whether the door leaving one room lines up with the door into the room next to it */
        boolean doorsLineUp(char leaving, Side side, char entering) {
            return doors.get(leaving).offset()[side.ordinal()] == doors.get(entering).offset()[side.opposite().ordinal()];
        }

        /**
         * The one way out of a junction-free block when entering through {@code side} at room
         * {@code index} along it, or empty for a dead end. Remembered per block type, level and door.
         */
        Optional<Exit> walkThroughPipe(char type, int level, Side side, long index) {
            String key = type + ":" + level + ":" + side;
            long[] memo = pipeExits.computeIfAbsent(key, _ -> {
                long[] fresh = new long[2 * (int) roomsAcross[level]];
                Arrays.fill(fresh, UNKNOWN);
                return fresh;
            });

            int slot = 2 * (int) index;
            if (memo[slot] == UNKNOWN) {
                Optional<Exit> exit = level == 0 ? walkThroughRoom(type, side) : walkThroughChildren(type, level, side, index);
                memo[slot] = exit.map(e -> e.side().ordinal() * roomsAcross[level] + e.index()).orElse(DEAD_END);
                memo[slot + 1] = exit.map(Exit::steps).orElse(0L);
            }

            if (memo[slot] == DEAD_END) {
                return Optional.empty();
            }
            Side exitSide = Side.values()[(int) (memo[slot] / roomsAcross[level])];
            return Optional.of(new Exit(exitSide, memo[slot] % roomsAcross[level], memo[slot + 1]));
        }

        private Optional<Exit> walkThroughRoom(char type, Side side) {
            return roomExits(type, side).stream().findFirst();
        }

        /** Every other door a mundane room's door leads to, with the steps it takes */
        List<Exit> roomExits(char type, Side side) {
            List<Exit> exits = new ArrayList<>();
            long[] distances = doors.get(type).distance()[side.ordinal()];
            for (Side to : Side.values()) {
                if (distances[to.ordinal()] != Doors.NONE) {
                    exits.add(new Exit(to, 0, distances[to.ordinal()]));
                }
            }
            return exits;
        }

        /** Follows the only possible route through a pipe block's children until it leaves or dead-ends */
        private Optional<Exit> walkThroughChildren(char type, int level, Side side, long index) {
            Room room = rooms.get(type);
            long span = roomsAcross[level - 1];
            int child = (int) (index / span);
            int row = side.isVertical() ? child : side == Side.NORTH ? 0 : size - 1;
            int col = side.isVertical() ? (side == Side.WEST ? 0 : size - 1) : child;
            Side entering = side;
            long along = index % span;
            long steps = 0;

            while (true) {
                char childType = room.childAt(row, col);
                Optional<Exit> exit = walkThroughPipe(childType, level - 1, entering, along);
                if (exit.isEmpty()) {
                    return Optional.empty();
                }
                steps += exit.get().steps();
                Side leaving = exit.get().side();
                along = exit.get().index();

                int nextRow = row + leaving.rowStep;
                int nextCol = col + leaving.colStep;
                if (nextRow < 0 || nextRow >= size || nextCol < 0 || nextCol >= size) {
                    int childAlong = leaving.isVertical() ? row : col;
                    return Optional.of(new Exit(leaving, childAlong * span + along, steps));
                }

                char nextType = room.childAt(nextRow, nextCol);
                char leavingRoom = roomOnSide(childType, level - 1, leaving, along);
                char enteringRoom = roomOnSide(nextType, level - 1, leaving.opposite(), along);
                if (!doorsLineUp(leavingRoom, leaving, enteringRoom)) {
                    return Optional.empty();
                }
                steps += 1;
                row = nextRow;
                col = nextCol;
                entering = leaving.opposite();
            }
        }

        /** The block that a search should treat as one unit at a given room: a pipe block, or a junction room */
        record Container(char type, int level, long row, long col) {}

        Container containerOf(long row, long col) {
            char type = WORKSHOP;
            int level = topLevel;
            long originRow = 0;
            long originCol = 0;
            while (level > 0 && hasJunction(type, level)) {
                long span = roomsAcross[level - 1];
                int childRow = (int) ((row - originRow) / span);
                int childCol = (int) ((col - originCol) / span);
                type = rooms.get(type).childAt(childRow, childCol);
                originRow += childRow * span;
                originCol += childCol * span;
                level--;
            }
            return new Container(type, level, originRow, originCol);
        }

        char roomAt(long row, long col) {
            Container container = containerOf(row, col);
            char type = container.type();
            int level = container.level();
            long localRow = row - container.row();
            long localCol = col - container.col();
            while (level > 0) {
                long span = roomsAcross[level - 1];
                type = rooms.get(type).childAt((int) (localRow / span), (int) (localCol / span));
                localRow %= span;
                localCol %= span;
                level--;
            }
            return type;
        }

        /**
         * Fewest steps from any door on the left edge to any door on the right edge. Uses the
         * middle-door shortcut when every block allows it (your input), otherwise the pipe search
         * (the example).
         */
        long fewestStepsAcross() {
            return middleDoorSummary(WORKSHOP, topLevel)
                    .map(distances -> distances[Side.WEST.ordinal()][Side.EAST.ordinal()])
                    .map(steps -> {
                        if (steps == Doors.NONE) {
                            throw new IllegalStateException("There is no way across the workshop");
                        }
                        return steps;
                    })
                    .orElseGet(this::searchThroughPipes);
        }

        /**
         * Shortest walks between a block's four middle doors (the door halfway along each side),
         * or empty if the block can be entered anywhere else.
         *
         * <p>In some inputs, every room on a template's edge except the middle one has its outer
         * door sealed off: it leads nowhere inside that room. Then a whole block can only be
         * entered or left through the middle of each side, exactly like a single room. So a block
         * boils down to a 4x4 table of door-to-door distances, built from its children's tables
         * with a small Dijkstra over the 4 doors of each of its children. Every level reuses the
         * level below, so even the enormous top block costs almost nothing.
         */
        Optional<long[][]> middleDoorSummary(char type, int level) {
            String key = type + ":" + level;
            Optional<long[][]> known = middleDoorSummaries.get(key);
            if (known != null) {
                return known;
            }
            Optional<long[][]> result = level == 0 ? summariseRoom(type) : summariseBlock(type, level);
            middleDoorSummaries.put(key, result);
            return result;
        }

        private Optional<long[][]> summariseRoom(char type) {
            Doors roomDoors = doors.get(type);
            for (int offset : roomDoors.offset()) {
                if (offset != size / 2) {
                    return Optional.empty();
                }
            }
            return Optional.of(roomDoors.distance());
        }

        private Optional<long[][]> summariseBlock(char type, int level) {
            Room room = rooms.get(type);
            int middle = size / 2;
            long[][][] childTables = new long[size * size][][];

            for (int row = 0; row < size; row++) {
                for (int col = 0; col < size; col++) {
                    Optional<long[][]> child = middleDoorSummary(room.childAt(row, col), level - 1);
                    if (child.isEmpty()) {
                        return Optional.empty();
                    }
                    childTables[row * size + col] = child.get();
                }
            }

            // Every edge child except the middle one must be sealed on its outer side
            for (Side side : Side.values()) {
                for (int along = 0; along < size; along++) {
                    int row = side.isVertical() ? along : side == Side.NORTH ? 0 : size - 1;
                    int col = side.isVertical() ? (side == Side.WEST ? 0 : size - 1) : along;
                    long[] outward = childTables[row * size + col][side.ordinal()];
                    if (along != middle && Arrays.stream(outward).anyMatch(steps -> steps != Doors.NONE)) {
                        return Optional.empty();
                    }
                }
            }

            long[][] table = new long[Side.values().length][];
            for (Side from : Side.values()) {
                long[] reached = doorDistancesInside(childTables, from);
                table[from.ordinal()] = new long[Side.values().length];
                for (Side to : Side.values()) {
                    table[from.ordinal()][to.ordinal()] = from == to ? Doors.NONE : reached[middleDoorNode(to)];
                }
            }
            return Optional.of(table);
        }

        /** Node number of a child door: (child row, child column, side) */
        private int doorNode(int row, int col, Side side) {
            return (row * size + col) * Side.values().length + side.ordinal();
        }

        private int middleDoorNode(Side side) {
            int middle = size / 2;
            int row = side.isVertical() ? middle : side == Side.NORTH ? 0 : size - 1;
            int col = side.isVertical() ? (side == Side.WEST ? 0 : size - 1) : middle;
            return doorNode(row, col, side);
        }

        /** Dijkstra over the doors of a block's children, from the block's middle door on {@code start} */
        private long[] doorDistancesInside(long[][][] childTables, Side start) {
            long[] distance = new long[size * size * Side.values().length];
            Arrays.fill(distance, Doors.NONE);
            PriorityQueue<long[]> queue = new PriorityQueue<>(Comparator.comparingLong((long[] entry) -> entry[0]));
            int source = middleDoorNode(start);
            distance[source] = 0;
            queue.add(new long[] {0, source});

            while (!queue.isEmpty()) {
                long[] entry = queue.poll();
                long steps = entry[0];
                int node = (int) entry[1];
                if (steps > distance[node]) {
                    continue;
                }
                int child = node / Side.values().length;
                int row = child / size;
                int col = child % size;
                Side side = Side.values()[node % Side.values().length];

                // Across the child, to another of its doors
                long[] across = childTables[child][side.ordinal()];
                for (Side to : Side.values()) {
                    if (to != side && across[to.ordinal()] != Doors.NONE) {
                        relax(distance, queue, doorNode(row, col, to), steps + across[to.ordinal()]);
                    }
                }
                // Through this door, into the neighbouring child
                int nextRow = row + side.rowStep;
                int nextCol = col + side.colStep;
                if (nextRow >= 0 && nextRow < size && nextCol >= 0 && nextCol < size) {
                    relax(distance, queue, doorNode(nextRow, nextCol, side.opposite()), steps + 1);
                }
            }
            return distance;
        }

        private static void relax(long[] distance, PriorityQueue<long[]> queue, int node, long steps) {
            if (distance[node] == Doors.NONE || steps < distance[node]) {
                distance[node] = steps;
                queue.add(new long[] {steps, node});
            }
        }

        /**
         * The fallback when blocks can be entered away from their middle doors: Dijkstra's
         * algorithm over doors, where each step either walks straight through a whole pipe block
         * (one remembered exit) or picks a route through a junction room. Moving from one
         * room's door to the touching door of the next room is one more step.
         */
        private long searchThroughPipes() {
            long width = roomsAcross[topLevel];
            record Visit(long steps, long row, long col, Side side) {}
            PriorityQueue<Visit> queue = new PriorityQueue<>(Comparator.comparingLong(Visit::steps));
            Map<String, Long> best = new HashMap<>();

            for (long row = 0; row < width; row++) {
                queue.add(new Visit(0, row, 0, Side.WEST));
                best.put(key(row, 0, Side.WEST), 0L);
            }

            long answer = Long.MAX_VALUE;
            while (!queue.isEmpty()) {
                Visit visit = queue.poll();
                if (visit.steps() >= answer) {
                    break;
                }
                if (visit.steps() > best.get(key(visit.row(), visit.col(), visit.side()))) {
                    continue;
                }

                Container container = containerOf(visit.row(), visit.col());
                long index = visit.side().isVertical() ? visit.row() - container.row() : visit.col() - container.col();
                List<Exit> exits = hasJunction(container.type(), container.level())
                        ? roomExits(container.type(), visit.side())
                        : walkThroughPipe(container.type(), container.level(), visit.side(), index).stream().toList();

                long span = roomsAcross[container.level()];
                for (Exit exit : exits) {
                    long steps = visit.steps() + exit.steps();
                    Side leaving = exit.side();
                    long exitRow = leaving.isVertical() ? container.row() + exit.index()
                            : leaving == Side.NORTH ? container.row() : container.row() + span - 1;
                    long exitCol = leaving.isVertical()
                            ? (leaving == Side.WEST ? container.col() : container.col() + span - 1)
                            : container.col() + exit.index();

                    long nextRow = exitRow + leaving.rowStep;
                    long nextCol = exitCol + leaving.colStep;
                    if (nextRow < 0 || nextRow >= width || nextCol < 0 || nextCol >= width) {
                        if (leaving == Side.EAST) {
                            answer = Math.min(answer, steps); // reached the right edge
                        }
                        continue;
                    }

                    char leavingRoom = roomOnSide(container.type(), container.level(), leaving, exit.index());
                    if (!doorsLineUp(leavingRoom, leaving, roomAt(nextRow, nextCol))) {
                        continue;
                    }

                    Side entering = leaving.opposite();
                    String key = key(nextRow, nextCol, entering);
                    if (steps + 1 < best.getOrDefault(key, Long.MAX_VALUE)) {
                        best.put(key, steps + 1);
                        queue.add(new Visit(steps + 1, nextRow, nextCol, entering));
                    }
                }
            }

            if (answer == Long.MAX_VALUE) {
                throw new IllegalStateException("There is no way across the workshop");
            }
            return answer;
        }

        private static String key(long row, long col, Side side) {
            return row + "," + col + "," + side;
        }
    }

    static void main() {
        Map<Character, Room> rooms = readRooms(Path.of(INPUT_FILE));

        IO.println("Part One: %d".formatted(part_one(rooms)));
    }

    static long part_one(Map<Character, Room> rooms) {
        return new Workshop(rooms, EXPANSIONS).fewestStepsAcross();
    }

    /** Each room: a 'Room "X":' header, then its template rows, then its layout rows */
    static Map<Character, Room> readRooms(Path input) {
        try {
            Map<Character, Room> rooms = new LinkedHashMap<>();
            List<String> lines = Files.readAllLines(input).stream().map(String::strip).toList();

            for (int i = 0; i < lines.size(); i++) {
                Matcher header = ROOM_HEADER.matcher(lines.get(i));
                if (!header.matches()) {
                    continue;
                }
                List<String> rows = new ArrayList<>();
                for (int j = i + 1; j < lines.size() && !ROOM_HEADER.matcher(lines.get(j)).matches(); j++) {
                    if (!lines.get(j).isEmpty()) {
                        rows.add(lines.get(j));
                    }
                }
                int size = rows.getFirst().length();
                char name = header.group(1).charAt(0);
                rooms.put(name, new Room(name, rows.subList(0, size), rows.subList(size, 2 * size)));
            }
            return rooms;
        } catch (IOException e) {
            throw new UncheckedIOException("Could not read %s".formatted(input), e);
        }
    }
}
