package adventOfCode;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigInteger;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

public class DayFive {
    private static final String INPUT_FILE = "input/day_five.txt";
    private static final int MAX_PRESSES = 3;

    private static final Pattern BUTTON = Pattern.compile("\\[([^]]+)]");

    sealed interface Button {
        BigInteger press(BigInteger display);

        static Button parse(String label) {
            return switch (label) {
                case "oct" -> new Octal();
                case "bksp" -> new Backspace();
                case String l when l.startsWith("*") -> new Multiply(new BigInteger(l.substring(1)));
                case String l when l.startsWith("/") -> new Divide(new BigInteger(l.substring(1)));
                case String l when l.contains("->") -> {
                    String[] parts = l.split("->");
                    yield new Replace(parts[0], parts[1]);
                }
                default -> new Append(label);
            };
        }

        record Append(String digits) implements Button {
            @Override
            public BigInteger press(BigInteger display) {
                String shown = display.signum() == 0 ? "" : display.toString();
                return new BigInteger(shown + digits);
            }
        }

        record Multiply(BigInteger factor) implements Button {
            @Override
            public BigInteger press(BigInteger display) {
                return display.multiply(factor);
            }
        }

        record Divide(BigInteger divisor) implements Button {
            @Override
            public BigInteger press(BigInteger display) {
                return display.divide(divisor);
            }
        }

        record Replace(String target, String replacement) implements Button {
            @Override
            public BigInteger press(BigInteger display) {
                return new BigInteger(display.toString().replace(target, replacement));
            }
        }

        record Octal() implements Button {
            @Override
            public BigInteger press(BigInteger display) {
                return new BigInteger(display.toString(8));
            }
        }

        record Backspace() implements Button {
            @Override
            public BigInteger press(BigInteger display) {
                return display.divide(BigInteger.TEN);
            }
        }
    }

    record Screen(int maxDigits) {
        static final Screen UNLIMITED = new Screen(Integer.MAX_VALUE);
        static final Screen FOUR_DIGITS = new Screen(4);

        BigInteger press(Button button, BigInteger display) {
            BigInteger result = button.press(display);
            return canShow(result) ? result : display;
        }

        boolean canShow(BigInteger display) {
            return display.toString().length() <= maxDigits;
        }
    }

    static void main() {
        Path input = Path.of(INPUT_FILE);

        List<Button> buttons = readButtons(input);

        IO.println("Part One: %s".formatted(part_one(buttons).toString()));
        IO.println("Part One: %s".formatted(part_two(buttons).toString()));
    }

    static BigInteger part_one(List<Button> buttons) {
        return sum(reachable(buttons, Screen.UNLIMITED, MAX_PRESSES));
    }

    static BigInteger part_two(List<Button> buttons) {
        return sum(reachable(buttons, Screen.FOUR_DIGITS, Integer.MAX_VALUE));
    }

    static BigInteger sum(Set<BigInteger> values) {
        return values.stream().reduce(BigInteger.ZERO, BigInteger::add);
    }

    static Set<BigInteger> reachable(List<Button> buttons, Screen screen, int maxPresses) {
        Set<BigInteger> seen = new HashSet<>(Set.of(BigInteger.ZERO));
        Set<BigInteger> frontier = Set.of(BigInteger.ZERO);

        for (int press = 0; press < maxPresses && !frontier.isEmpty(); ++press) {
            Set<BigInteger> next = new HashSet<>();
            for (BigInteger display : frontier) {
                for (Button button : buttons) {
                    BigInteger result = screen.press(button, display);
                    if (seen.add(result)) {
                        next.add(result);
                    }
                }
            }

            frontier = next;
        }

        return seen;
    }

    static List<Button> readButtons(Path input) throws UncheckedIOException {
        try {
            return BUTTON.matcher(Files.readString(input))
                    .results()
                    .map(match -> Button.parse(match.group(1)))
                    .toList();
        } catch (IOException e) {
            throw new UncheckedIOException("Could not read %s".formatted(input), e);
        }
    }
}
