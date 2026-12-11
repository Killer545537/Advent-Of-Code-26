package adventOfCode;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class DayEleven {
    private static final String INPUT_FILE = "input/day_eleven.txt";
    private static final long ITEM_NUMBER = 2026;

    private static final String NUMBER = "(-?\\d+)";
    private static final Pattern ADD = Pattern.compile("acc = acc \\+ %s".formatted(NUMBER));
    private static final Pattern SUBTRACT_FROM = Pattern.compile("acc = %s - acc".formatted(NUMBER));
    private static final Pattern CONDITION = Pattern.compile("(.*) if acc ([<>]) %s".formatted(NUMBER));

    record Range(long low, long high) {
        static final Range EVERYTHING = new Range(Long.MIN_VALUE, Long.MAX_VALUE);

        Optional<Range> intersect(Range other) {
            long newLow = Math.max(low, other.low), newHigh = Math.min(high, other.high);
            return newLow <= newHigh ? Optional.of(new Range(newLow, newHigh)) : Optional.empty();
        }

        long size() {
            return high - low + 1;
        }

        static List<Range> merge(List<Range> ranges) {
            List<Range> sorted = new ArrayList<>(ranges);
            sorted.sort(Comparator.comparingLong(Range::low));

            List<Range> merged = new ArrayList<>();
            for (Range range : sorted) {
                if (!merged.isEmpty() && range.low <= merged.getLast().high + 1) {
                    Range last = merged.removeLast();
                    merged.add(new Range(last.low, Math.max(last.high, range.high)));
                } else {
                    merged.add(range);
                }
            }

            return merged;
        }
    }

    sealed interface Operation {
        long apply(long acc);

        Range preimage(Range result);

        static Operation parse(String text) {
            Matcher m;
            if ((m = ADD.matcher(text)).matches()) {
                return new Add(Long.parseLong(m.group(1)));
            }
            if ((m = SUBTRACT_FROM.matcher(text)).matches()) {
                return new SubtractFrom(Long.parseLong(m.group(1)));
            }

            throw new IllegalArgumentException("Unrecognised operation %s".formatted(text));
        }

        record Add(long amount) implements Operation {
            @Override
            public long apply(long acc) {
                return acc + amount;
            }

            @Override
            public Range preimage(Range result) {
                return new Range(result.low() - amount, result.high() - amount);
            }
        }

        record SubtractFrom(long amount) implements Operation {
            @Override
            public long apply(long acc) {
                return amount - acc;
            }

            @Override
            public Range preimage(Range result) {
                return new Range(amount - result.high(), amount - result.low());
            }
        }

        record Condition(boolean lessThan, long bound) {
            boolean holds(long acc) {
                return lessThan ? acc < bound : acc > bound;
            }

            Range whereTrue() {
                return lessThan ? new Range(Long.MIN_VALUE, bound - 1) : new Range(bound + 1, Long.MAX_VALUE);
            }

            Range whereFalse() {
                return lessThan ? new Range(bound, Long.MAX_VALUE) : new Range(Long.MIN_VALUE, bound);
            }
        }

    }

    record Instruction(Operation operation, Optional<Operation.Condition> condition) {
        static Instruction parse(String line) {
            Matcher m = CONDITION.matcher(line);
            if (m.matches()) {
                Operation.Condition condition = new Operation.Condition(m.group(2).equals("<"), Long.parseLong(m.group(3)));
                return new Instruction(Operation.parse(m.group(1).trim()), Optional.of(condition));
            }
            return new Instruction(Operation.parse(line), Optional.empty());
        }

        long run(long acc) {
            boolean runs = condition.map(c -> c.holds(acc)).orElse(true);
            return runs ? operation.apply(acc) : acc;
        }

        List<Range> preimage(List<Range> results) {
            Range runs = condition.map(Operation.Condition::whereTrue).orElse(Range.EVERYTHING);
            Optional<Range> skips = condition.map(Operation.Condition::whereFalse);

            List<Range> before = new ArrayList<>();
            for (Range result : results) {
                operation.preimage(result).intersect(runs).ifPresent(before::add);
                skips.flatMap(result::intersect).ifPresent(before::add);
            }

            return Range.merge(before);
        }
    }

    static void main() {
        Path input = Path.of(INPUT_FILE);
        List<Instruction> program = readProgram(input);

        IO.println("Part One: %d".formatted(part_one(program)));
        IO.println("Part One: %d".formatted(part_two(program)));
    }

    static long part_one(List<Instruction> program) {
        long acc = ITEM_NUMBER;
        for (var instruction : program) {
            acc = instruction.run(acc);
        }

        return acc;
    }

    static long part_two(List<Instruction> program) {
        List<Range> values = List.of(new Range(ITEM_NUMBER, ITEM_NUMBER));
        for (Instruction instruction : program.reversed()) {
            values = instruction.preimage(values);
        }
        return values.stream().mapToLong(Range::size).sum();
    }

    static List<Instruction> readProgram(Path input) {
        try (var lines = Files.lines(input)) {
            return lines.map(String::trim).filter(line -> !line.isEmpty()).map(Instruction::parse).toList();
        } catch (IOException e) {
            throw new UncheckedIOException("Could not read %s".formatted(input), e);
        }
    }
}