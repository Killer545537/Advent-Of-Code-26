package adventOfCode;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

public class DayEight {
    private static final String INPUT_FILE = "input/day_eight.txt";
    private static final long OFFSET = 100_000_000_000_000L;

    record Parameters(String seed, long passwordStart, long passwordLength) {
        static Parameters parse(List<String> lines) {
            Map<String, String> fields = lines.stream().map(line -> line.split(":", 2))
                    .collect(Collectors.toMap(parts -> parts[0].trim(), parts -> parts[1].trim()));

            return new Parameters(
                    fields.get("Seed"),
                    Long.parseLong(fields.get("Password start")),
                    Long.parseLong(fields.get("Password length"))
            );
        }

        long firstIndex() {
            return passwordStart - 1;
        }

        Parameters shiftedBy() {
            return new Parameters(this.seed, this.passwordStart + DayEight.OFFSET, this.passwordLength);
        }
    }

    static void main() {
        Path input = Path.of(INPUT_FILE);
        Parameters parameters = readParameters(input);

        IO.println("Part One: %s".formatted(part_one(parameters)));
        IO.println("Part Two: %s".formatted(part_two(parameters)));
    }

    static String part_one(Parameters parameters) {
        return password(parameters);
    }

    static String part_two(Parameters parameters) {
        return password(parameters.shiftedBy());
    }

    static String password(Parameters parameters) {
        StringBuilder password = new StringBuilder();
        for (int i = 0; i < parameters.passwordLength(); ++i) {
            password.append(letterAt(parameters.seed(), parameters.firstIndex() + i));
        }

        return password.toString();
    }

    static char letterAt(String seed, long index) {
        long position = index;

        while (position >= seed.length()) {
            long step = stepThatWrote(seed.length(), position);
            long offsetInBlock = position - lengthAfter(seed.length(), step - 1);
            position = 2 * step - 2 - offsetInBlock;
        }

        return seed.charAt((int) position);
    }

    static long lengthAfter(int seedLength, long steps) {
        return seedLength + steps * (steps + 1) / 2;
    }

    static long stepThatWrote(int seedLength, long position) {
        long step = Math.max(1, (long) Math.sqrt(2.0 * (position - seedLength)));

        while (lengthAfter(seedLength, step) <= position) {
            step++;
        }
        while (step > 1 && lengthAfter(seedLength, step - 1) > position) {
            step--;
        }

        return step;
    }

    static Parameters readParameters(Path input) {
        try (var lines = Files.lines(input)) {
            return Parameters.parse(lines.map(String::trim).filter(line -> !line.isEmpty()).toList());
        } catch (IOException e) {
            throw new UncheckedIOException("Could not read %s".formatted(input), e);
        }
    }
}
