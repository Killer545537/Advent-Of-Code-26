package adventOfCode;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;

public class DayThree {
    private static final String INPUT_FILE = "input/day_three.txt";

    enum Cell {
        TREE('#'), GROUND('.');

        private final char symbol;

        Cell(char symbol) {
            this.symbol = symbol;
        }

        public static Cell fromChar(char c) throws IllegalArgumentException {
            return switch (c) {
                case '#' -> TREE;
                case '.' -> GROUND;
                default -> throw new IllegalArgumentException("Invalid symbol: %c".formatted(c));
            };
        }
    }

    static void main() {
        Path input = Path.of(INPUT_FILE);

        var forest = readGrid(input);

        IO.println("Part One: %d".formatted(part_one(forest)));
        IO.println("Part Two: %d".formatted(part_two(forest)));
    }

    static int part_one(Cell[][] forest) {
        final int ROWS = forest.length, COLS = forest[0].length;

        int count = 0;
        for (int row = 0; row < ROWS; ++row) {
            for (int col = 0; col < COLS; ++col) {
                if (forest[row][col] != Cell.TREE) continue;

                int maxSide = Math.min(ROWS - row, COLS - col);
                for (int side = 1; side < maxSide; ++side) {
                    int bottom = row + side, right = col + side;

                    if (forest[bottom][col] == Cell.TREE && forest[row][right] == Cell.TREE && forest[bottom][right] == Cell.TREE) {
                        count++;
                    }
                }
            }
        }

        return count;
    }

    static int part_two(Cell[][] forest) {
        var rows = forest.length;
        var cols = forest[0].length;
        var squareCount = 0;

        for (var firstRow = 0; firstRow < rows; firstRow++) {
            for (var firstCol = 0; firstCol < cols; firstCol++) {
                if (forest[firstRow][firstCol] != Cell.TREE) continue;

                for (var secondRow = 0; secondRow < rows; secondRow++) {
                    for (var secondCol = 0; secondCol < cols; secondCol++) {
                        if (forest[secondRow][secondCol] != Cell.TREE) continue;

                        var rowDiff = secondRow - firstRow;
                        var colDiff = secondCol - firstCol;

                        if (rowDiff == 0 && colDiff == 0) continue;

                        // Calculate the remaining two corners using a 90° rotation.
                        var thirdRow = secondRow - colDiff;
                        var thirdCol = secondCol + rowDiff;
                        var fourthRow = firstRow - colDiff;
                        var fourthCol = firstCol + rowDiff;

                        // Check grid boundaries.
                        if (thirdRow < 0 || thirdRow >= rows || thirdCol < 0 || thirdCol >= cols || fourthRow < 0 || fourthRow >= rows || fourthCol < 0 || fourthCol >= cols) {
                            continue;
                        }

                        // Count each square only once.
                        if (firstRow > secondRow || (firstRow == secondRow && firstCol > secondCol) || firstRow > thirdRow || (firstRow == thirdRow && firstCol > thirdCol) || firstRow > fourthRow || (firstRow == fourthRow && firstCol > fourthCol)) {
                            continue;
                        }

                        if (forest[thirdRow][thirdCol] == Cell.TREE && forest[fourthRow][fourthCol] == Cell.TREE) {
                            squareCount++;
                        }
                    }
                }
            }
        }

        return squareCount;
    }

    static Cell[][] readGrid(Path input) throws UncheckedIOException {
        try {
            return parseGrid(input);
        } catch (IOException e) {
            throw new UncheckedIOException("Could not read %s".formatted(input), e);
        }
    }

    static Cell[][] parseGrid(Path input) throws IOException {
        try (Stream<String> lines = Files.lines(input)) {
            return lines.map(line -> line.chars().mapToObj(c -> Cell.fromChar((char) c)).toArray(Cell[]::new))
                    .toArray(Cell[][]::new);
        }
    }
}
