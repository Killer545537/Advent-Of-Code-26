package adventOfCode;

import org.jetbrains.annotations.NotNull;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigInteger;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.function.ToLongFunction;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class DaySeven {
    private static final String INPUT_FILE = "input/day_seven.txt";
    private static final String TARGET = "SHOVEL";
    private static final String BURIED_BARREL = "X";

    private static final String NAME = "([A-Z]+)";
    private static final String NUMBER = "([+-]?\\d+)";

    private static final Pattern AT = Pattern.compile("%s is at %s,%s".formatted(NAME, NUMBER, NUMBER));
    private static final Pattern OFFSET = Pattern.compile("%s is %s,%s from %s".formatted(NAME, NUMBER, NUMBER, NAME));
    private static final Pattern BETWEEN = Pattern.compile("%s is between %s and %s".formatted(NAME, NAME, NAME));

    record Point(long x, long y) {
        static Point parse(String x, String y) throws NumberFormatException {
            return new Point(Long.parseLong(x), Long.parseLong(y));
        }

        @Override
        public @NotNull String toString() {
            return "%d,%d".formatted(x, y);
        }
    }

    /**
     * One instruction, read as a linear equation linking locations rather than a recipe.
     * x never affects y, so each axis is its own equation.
     */
    sealed interface Rule {
        LinearEquation along(ToLongFunction<Point> axis);

        static Rule parse(String line) throws IllegalArgumentException {
            Matcher m;
            if ((m = AT.matcher(line)).matches()) {
                return new Fixed(m.group(1), Point.parse(m.group(2), m.group(3)));
            }
            if ((m = OFFSET.matcher(line)).matches()) {
                return new Offset(m.group(1), m.group(4), Point.parse(m.group(2), m.group(3)));
            }
            if ((m = BETWEEN.matcher(line)).matches()) {
                return new Between(m.group(1), m.group(2), m.group(3));
            }

            throw new IllegalArgumentException("Unrecognized instruction: %s".formatted(line));
        }
    }

    /** "X is at 123,456" becomes X = 123 */
    record Fixed(String name, Point position) implements Rule {
        @Override
        public LinearEquation along(ToLongFunction<Point> axis) {
            return LinearEquation.of(axis.applyAsLong(position), Map.entry(name, 1L));
        }
    }

    /** "Y is -2,+8 from X" becomes Y - X = -2 */
    record Offset(String name, String origin, Point delta) implements Rule {
        @Override
        public LinearEquation along(ToLongFunction<Point> axis) {
            return LinearEquation.of(axis.applyAsLong(delta), Map.entry(name, 1L), Map.entry(origin, -1L));
        }
    }

    /** "Z is between X and Y" becomes 2Z - X - Y = 0 */
    record Between(String name, String first, String second) implements Rule {
        @Override
        public LinearEquation along(ToLongFunction<Point> axis) {
            return LinearEquation.of(0, Map.entry(name, 2L), Map.entry(first, -1L), Map.entry(second, -1L));
        }
    }

    /** sum of (coefficient * location) = constant */
    record LinearEquation(Map<String, Fraction> terms, Fraction constant) {
        @SafeVarargs
        static LinearEquation of(long constant, Map.Entry<String, Long>... terms) {
            Map<String, Fraction> merged = new HashMap<>();
            for (var term : terms) {
                merged.merge(term.getKey(), Fraction.of(term.getValue()), Fraction::plus);
            }
            merged.values().removeIf(Fraction::isZero);
            return new LinearEquation(merged, Fraction.of(constant));
        }
    }

    /** An exact fraction, always stored in lowest terms with a positive denominator */
    record Fraction(BigInteger numerator, BigInteger denominator) {
        Fraction {
            if (denominator.signum() == 0) {
                throw new ArithmeticException("Division by zero");
            }
            if (denominator.signum() < 0) {
                numerator = numerator.negate();
                denominator = denominator.negate();
            }
            BigInteger gcd = numerator.gcd(denominator);
            if (!gcd.equals(BigInteger.ONE) && gcd.signum() != 0) {
                numerator = numerator.divide(gcd);
                denominator = denominator.divide(gcd);
            }
        }

        static Fraction of(long value) {
            return new Fraction(BigInteger.valueOf(value), BigInteger.ONE);
        }

        Fraction plus(Fraction other) {
            return new Fraction(
                    numerator.multiply(other.denominator).add(other.numerator.multiply(denominator)),
                    denominator.multiply(other.denominator));
        }

        Fraction minus(Fraction other) {
            return plus(other.negate());
        }

        Fraction times(Fraction other) {
            return new Fraction(numerator.multiply(other.numerator), denominator.multiply(other.denominator));
        }

        Fraction dividedBy(Fraction other) {
            return new Fraction(numerator.multiply(other.denominator), denominator.multiply(other.numerator));
        }

        Fraction negate() {
            return new Fraction(numerator.negate(), denominator);
        }

        boolean isZero() {
            return numerator.signum() == 0;
        }

        long longValueExact() {
            if (!denominator.equals(BigInteger.ONE)) {
                throw new ArithmeticException("%s/%s is not a whole number".formatted(numerator, denominator));
            }
            return numerator.longValueExact();
        }
    }

    /**
     * Gauss-Jordan elimination with exact fractions, one equation at a time.
     *
     * <p>Every row has a "pivot" location with coefficient 1, and each pivot appears in no
     * other row. A location is pinned down exactly when its row has no other locations left
     * in it; anything else still depends on a location the instructions never fix.
     */
    static final class LinearSystem {
        private final Map<String, Row> rowsByPivot = new HashMap<>();

        void add(LinearEquation equation) {
            Row row = new Row(new HashMap<>(equation.terms()), equation.constant());

            // Substitute every location that is already some row's pivot
            for (String name : List.copyOf(row.terms.keySet())) {
                Row pivotRow = rowsByPivot.get(name);
                if (pivotRow != null) {
                    row.subtract(pivotRow, row.terms.get(name));
                }
            }

            if (row.terms.isEmpty()) {
                if (!row.constant.isZero()) {
                    throw new IllegalStateException("The instructions contradict each other");
                }
                return; // nothing new: this equation follows from the others
            }

            String pivot = row.terms.keySet().iterator().next();
            row.divideBy(row.terms.get(pivot));

            // Keep pivots unique: remove the new pivot from every existing row
            for (Row other : rowsByPivot.values()) {
                Fraction coefficient = other.terms.get(pivot);
                if (coefficient != null) {
                    other.subtract(row, coefficient);
                }
            }

            rowsByPivot.put(pivot, row);
        }

        Optional<Fraction> valueOf(String name) {
            Row row = rowsByPivot.get(name);
            if (row == null || row.terms.size() != 1) {
                return Optional.empty();
            }
            return Optional.of(row.constant);
        }

        private static final class Row {
            final Map<String, Fraction> terms;
            Fraction constant;

            Row(Map<String, Fraction> terms, Fraction constant) {
                this.terms = terms;
                this.constant = constant;
            }

            /** this -= factor * other */
            void subtract(Row other, Fraction factor) {
                other.terms.forEach((name, coefficient) -> {
                    Fraction updated = terms.getOrDefault(name, Fraction.of(0)).minus(coefficient.times(factor));
                    if (updated.isZero()) {
                        terms.remove(name);
                    } else {
                        terms.put(name, updated);
                    }
                });
                constant = constant.minus(other.constant.times(factor));
            }

            void divideBy(Fraction divisor) {
                terms.replaceAll((_, coefficient) -> coefficient.dividedBy(divisor));
                constant = constant.dividedBy(divisor);
            }
        }
    }

    record Instructions(List<Rule> rules) {
        static Instructions parse(List<String> lines) {
            return new Instructions(lines.stream().map(Rule::parse).toList());
        }

        Point locate(String name) {
            return new Point(solveAlong(Point::x, name), solveAlong(Point::y, name));
        }

        private long solveAlong(ToLongFunction<Point> axis, String name) {
            LinearSystem system = new LinearSystem();
            for (Rule rule : rules) {
                system.add(rule.along(axis));
            }

            return system.valueOf(name)
                    .orElseThrow(() -> new IllegalArgumentException(
                            "The instructions do not pin down location %s".formatted(name)))
                    .longValueExact();
        }
    }

    static void main() {
        Path input = Path.of(INPUT_FILE);
        Instructions instructions = readInstructions(input);

        IO.println("Part One: %s".formatted(part_one(instructions)));
        IO.println("Part Two: %s".formatted(part_two(instructions)));
    }

    static Point part_one(Instructions instructions) {
        return instructions.locate(TARGET);
    }

    static Point part_two(Instructions instructions) {
        return instructions.locate(BURIED_BARREL);
    }

    static Instructions readInstructions(Path input) {
        try (var lines = Files.lines(input)) {
            return Instructions.parse(lines.map(String::trim).filter(line -> !line.isEmpty()).toList());
        } catch (IOException e) {
            throw new UncheckedIOException("Could not read %s".formatted(input), e);
        }
    }
}