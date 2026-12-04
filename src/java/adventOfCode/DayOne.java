package adventOfCode;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

public class DayOne {
    private static final String INPUT_FILE = "input/day_one.txt";

    static void main() {
        Path input = Path.of(INPUT_FILE);

        var numbers = readNumbers(input);
        var frequencies = countFrequencies(numbers);

        List<Integer> mostFrequent = mostFrequent(frequencies), leastFrequent = leastFrequent(frequencies);

        IO.println("Part One: %d".formatted(part_one(mostFrequent)));
        IO.println("Part Two: %d".formatted(part_two(leastFrequent)));
    }

    static long part_one(List<Integer> mostFrequent) {
        return product(mostFrequent);
    }

    static long part_two(List<Integer> leastFrequent) {
        return product(leastFrequent);
    }

    static final int TOP_K = 3;

    /** Reads one integer per line, ignoring blank lines */
    static List<Integer> readNumbers(Path input) {
        try (var lines = Files.lines(input)) {
            return lines.map(String::trim).filter(line -> !line.isEmpty()).map(Integer::valueOf).toList();
        } catch (IOException e) {
            throw new UncheckedIOException("Could not read %s".formatted(input), e);
        }
    }

    /** Maps each distinct number to how many times it appears */
    static Map<Integer, Long> countFrequencies(List<Integer> numbers) {
        return numbers.stream().collect(Collectors.groupingBy(Function.identity(), Collectors.counting()));
    }

    static List<Integer> mostFrequent(Map<Integer, Long> frequencies) {
        if (frequencies.size() < TOP_K) {
            throw new IllegalArgumentException("Need at least %d distinct numbers, found %d".formatted(TOP_K,
                    frequencies.size()));
        }

        var byFrequencyThenValue = Map.Entry.<Integer, Long>comparingByValue()
                .thenComparing(Map.Entry.comparingByKey());

        return frequencies.entrySet()
                .stream()
                .sorted(byFrequencyThenValue.reversed())
                .limit(TOP_K)
                .map(Map.Entry::getKey)
                .toList();
    }

    static List<Integer> leastFrequent(Map<Integer, Long> frequencies) {
        if (frequencies.size() < TOP_K) {
            throw new IllegalArgumentException("Need at least %d distinct numbers, found %d".formatted(TOP_K,
                    frequencies.size()));
        }

        var byFrequencyThenValue = Map.Entry.<Integer, Long>comparingByValue()
                .thenComparing(Map.Entry.comparingByKey());

        return frequencies.entrySet()
                .stream()
                .sorted(byFrequencyThenValue)
                .limit(TOP_K)
                .map(Map.Entry::getKey)
                .toList();
    }

    static long product(List<Integer> numbers) {
        return numbers.stream().map(Integer::longValue).reduce(1L, Math::multiplyExact);
    }
}
