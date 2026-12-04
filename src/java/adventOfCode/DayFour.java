package adventOfCode;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.IntStream;

public class DayFour {
    private static final String INPUT_FILE = "input/day_four.txt";
    private static final char UNREADABLE = '?';

    enum Color {
        RED('r'), ORANGE('o'), YELLOW('y'), GREEN('g'), BLUE('b'), VIOLET('v');

        private final char symbol;

        Color(char symbol) {
            this.symbol = symbol;
        }

        static Color fromSymbol(char symbol) throws IllegalArgumentException {
            return switch (symbol) {
                case 'r' -> RED;
                case 'o' -> ORANGE;
                case 'y' -> YELLOW;
                case 'g' -> GREEN;
                case 'b' -> BLUE;
                case 'v' -> VIOLET;
                default -> throw new IllegalArgumentException("Unknown barcode color: %c".formatted(symbol));
            };
        }
    }

    record Barcode(List<Optional<Color>> positions) {
        static Barcode parse(String line) {
            return new Barcode(line.chars()
                    .mapToObj(c -> c == UNREADABLE ? Optional.<Color>empty() : Optional.of(Color.fromSymbol((char) c)))
                    .toList());
        }

        int length() {
            return positions.size();
        }

        int shortestPeriod() {
            return IntStream.rangeClosed(1, length()).filter(this::fitsPeriod).findFirst().orElseThrow();
        }

        boolean fitsPeriod(int period) {
            Map<Integer, Color> pattern = new HashMap<>();

            for (int i = 0; i < length(); ++i) {
                Optional<Color> color = positions.get(i);
                if (color.isEmpty()) continue;

                Color previous = pattern.putIfAbsent(i % period, color.get());
                if (previous != null && previous != color.get()) return false;
            }

            return true;
        }

        static Barcode concat(List<Barcode> barcodes) {
            return new Barcode(barcodes.stream().flatMap(barcode -> barcode.positions().stream()).toList());
        }
    }

    static void main() {
        Path input = Path.of(INPUT_FILE);

        List<Barcode> barcodes = readBarcodes(input);

        IO.println("Part One: %d".formatted(part_one(barcodes)));
        IO.println("Part Two: %d".formatted(part_two(barcodes)));
    }

    static long part_one(List<Barcode> barcodes) {
        return barcodes.stream().mapToLong(Barcode::shortestPeriod).sum();
    }

    static long part_two(List<Barcode> barcodes) {
        return Barcode.concat(barcodes).shortestPeriod();
    }

    static List<Barcode> readBarcodes(Path input) throws UncheckedIOException {
        try (var lines = Files.lines(input)) {
            return lines.map(String::trim).filter(line -> !line.isEmpty()).map(Barcode::parse).toList();
        } catch (IOException e) {
            throw new UncheckedIOException("Could not read %s".formatted(input), e);
        }
    }
}
