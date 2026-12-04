package adventOfCode;

import org.jetbrains.annotations.NotNull;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

public class DayTwo {
    private static final String INPUT_FILE = "input/day_two.txt";

    enum Color {
        RED('r' ), ORANGE('o' ), YELLOW('y' ), GREEN('g' ), BLUE('b' ), VIOLET('v' );

        private final char symbol;

        Color(char symbol) {
            this.symbol = symbol;
        }

        static @NotNull Color fromSymbol(char symbol) throws IllegalArgumentException {
            for (Color color : values()) {
                if (color.symbol == symbol) {
                    return color;
                }
            }
            throw new IllegalArgumentException("Unknown waypoint color: %c".formatted(symbol));
        }

        int distanceTo(Color target) {
            int cycle = values().length;
            return Math.floorMod(target.ordinal() - ordinal() - 1, cycle) + 1;
        }
    }

    static void main() {
        Path input = Path.of(INPUT_FILE);

        List<Color> program = readProgram(input);

        IO.println("Part One: %d".formatted(part_one(program)));
        IO.println("Part Two: %d".formatted(part_two(program)));
    }

    static long part_one(List<Color> program) {
        return totalDistance(program);
    }

    static long part_two(List<Color> program) {
        return totalDistance(rearrangeForMaxDistance(program));
    }

    static List<Color> readProgram(Path input) throws UncheckedIOException {
        try {
            return parseProgram(Files.readString(input));
        } catch (IOException e) {
            throw new UncheckedIOException("Could not read %s".formatted(input), e);
        }
    }

    static List<Color> parseProgram(String text) {
        return text.chars().filter(c -> !Character.isWhitespace(c)).mapToObj(c -> Color.fromSymbol((char) c)).toList();
    }

    static long totalDistance(List<Color> program) {
        Color position = Color.RED;
        long total = 0;

        for (Color target : program) {
            total += position.distanceTo(target);
            position = target;
        }

        return total;
    }

    static Map<Color, Integer> countColors(List<Color> program) {
        return program.stream().collect(Collectors.groupingBy(
                Function.identity(),
                () -> new EnumMap<>(Color.class),
                Collectors.summingInt(_ -> 1)
        ));
    }

    static List<Color> rearrangeForMaxDistance(List<Color> program) {
        var remaining = countColors(program);
        List<Color> rearranged = new ArrayList<>(program.size());
        Color position = Color.RED;

        while (rearranged.size() < program.size()) {
            Color next = furthestAvailable(position, remaining);
            remaining.merge(next, -1, Integer::sum);
            rearranged.add(next);
            position = next;
        }

        return rearranged;
    }

    static Color furthestAvailable(Color position, Map<Color, Integer> remaining) {
        return Arrays.stream(Color.values())
                .filter(color -> remaining.getOrDefault(color, 0) > 0)
                .max(Comparator.comparingInt(position::distanceTo))
                .orElseThrow();
    }
}
