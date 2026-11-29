package be.imgn.gaia.benchmarks;

import be.imgn.gaia.core.base.Scanner;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.BenchmarkMode;
import org.openjdk.jmh.annotations.Fork;
import org.openjdk.jmh.annotations.Measurement;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.annotations.OutputTimeUnit;
import org.openjdk.jmh.annotations.Param;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;
import org.openjdk.jmh.annotations.Warmup;

/**
 * Reads records out of a large text that is already in memory, with a {@link Scanner} and with what it replaces: a
 * regular expression with groups, {@link String#split(String)}, and code written by hand for the one format, which is
 * the least that the work can cost.
 *
 * <p>Two formats are read: lines of four numbers between literal text, and lines of a number followed by a list of
 * numbers.
 */
@State(Scope.Benchmark)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.MILLISECONDS)
@Warmup(iterations = 3, time = 2)
@Measurement(iterations = 4, time = 2)
@Fork(2)
public class ScannerBenchmark {

    private static final long SEED = 42;
    private static final int COORDINATE_BOUND = 4_000_000;
    private static final int OPERAND_BOUND = 1000;
    private static final long RESULT_BOUND = 1_000_000_000_000_000L;
    private static final int MAX_OPERANDS = 12;
    private static final int RADIX = 10;

    /** The third and the fourth: of the groups, of the parts and of the numbers of a line. */
    private static final int THIRD = 3;

    private static final int FOURTH = 4;

    private static final Scanner SENSOR = Scanner.compile("Sensor at x=%d, y=%d: closest beacon is at x=%d, y=%d");
    private static final Pattern SENSOR_REGEX =
            Pattern.compile("Sensor at x=(-?\\d+), y=(-?\\d+): closest beacon is at x=(-?\\d+), y=(-?\\d+)");
    private static final Pattern NOT_A_NUMBER = Pattern.compile("[^-\\d]+");

    private static final Scanner EQUATION = Scanner.compile("%d: %[%d| ]");
    private static final Pattern COLON = Pattern.compile(": ");
    private static final Pattern SPACE = Pattern.compile(" ");

    /** The number of lines of the text. */
    @Param({"1000", "200000"})
    public int lines;

    private String sensors = "";
    private String equations = "";

    /** Writes the two texts. */
    @Setup
    public void setUp() {
        var random = new Random(SEED);
        var sensorText = new StringBuilder();
        var equationText = new StringBuilder();
        for (var i = 0; i < lines; i++) {
            sensorText
                    .append("Sensor at x=")
                    .append(random.nextInt(-COORDINATE_BOUND, COORDINATE_BOUND))
                    .append(", y=")
                    .append(random.nextInt(-COORDINATE_BOUND, COORDINATE_BOUND))
                    .append(": closest beacon is at x=")
                    .append(random.nextInt(-COORDINATE_BOUND, COORDINATE_BOUND))
                    .append(", y=")
                    .append(random.nextInt(-COORDINATE_BOUND, COORDINATE_BOUND))
                    .append('\n');
            equationText.append(random.nextLong(RESULT_BOUND)).append(':');
            for (var operands = random.nextInt(2, MAX_OPERANDS); operands > 0; operands--) {
                equationText.append(' ').append(random.nextInt(1, OPERAND_BOUND));
            }
            equationText.append('\n');
        }
        sensors = sensorText.toString();
        equations = equationText.toString();
    }

    /**
     * Reads the sensors with a scanner.
     *
     * @return the sensors
     */
    @Benchmark
    public List<Sensor> sensorsScanner() {
        return SENSOR.mapAll(sensors, v -> new Sensor(v.nextInt(), v.nextInt(), v.nextInt(), v.nextInt()))
                .toList();
    }

    /**
     * Reads the sensors with a scanner that is given a reader.
     *
     * @return the sensors
     */
    @Benchmark
    public List<Sensor> sensorsScannerOfAReader() {
        return SENSOR.mapAll(
                        new StringReader(sensors), v -> new Sensor(v.nextInt(), v.nextInt(), v.nextInt(), v.nextInt()))
                .toList();
    }

    /**
     * Reads the sensors with a regular expression that has a group for each number.
     *
     * @return the sensors
     */
    @Benchmark
    public List<Sensor> sensorsRegex() {
        var result = new ArrayList<Sensor>();
        var matcher = SENSOR_REGEX.matcher(sensors);
        while (matcher.find()) {
            result.add(new Sensor(
                    Integer.parseInt(sensors, matcher.start(1), matcher.end(1), RADIX),
                    Integer.parseInt(sensors, matcher.start(2), matcher.end(2), RADIX),
                    Integer.parseInt(sensors, matcher.start(THIRD), matcher.end(THIRD), RADIX),
                    Integer.parseInt(sensors, matcher.start(FOURTH), matcher.end(FOURTH), RADIX)));
        }
        return result;
    }

    /**
     * Reads the sensors by splitting each line on what is not a number.
     *
     * @return the sensors
     */
    // Splitting is what is measured.
    @Benchmark
    @SuppressWarnings("StringSplitter")
    public List<Sensor> sensorsSplit() {
        return sensors.lines()
                .map(line -> {
                    var parts = NOT_A_NUMBER.split(line);
                    return new Sensor(
                            Integer.parseInt(parts[1]),
                            Integer.parseInt(parts[2]),
                            Integer.parseInt(parts[THIRD]),
                            Integer.parseInt(parts[FOURTH]));
                })
                .toList();
    }

    /**
     * Reads the sensors with code written for that format alone.
     *
     * @return the sensors
     */
    @Benchmark
    public List<Sensor> sensorsByHand() {
        var result = new ArrayList<Sensor>();
        var text = sensors;
        var position = 0;
        var numbers = new int[FOURTH];
        while (position < text.length()) {
            for (var i = 0; i < numbers.length; i++) {
                position = text.indexOf('=', position) + 1;
                var negative = text.charAt(position) == '-';
                if (negative) {
                    position++;
                }
                var number = 0;
                for (var c = text.charAt(position); c >= '0' && c <= '9'; c = text.charAt(position)) {
                    number = number * RADIX + c - '0';
                    position++;
                }
                numbers[i] = negative ? -number : number;
            }
            position++;
            result.add(new Sensor(numbers[0], numbers[1], numbers[2], numbers[THIRD]));
        }
        return result;
    }

    /**
     * Reads the equations with a scanner.
     *
     * @return the equations
     */
    @Benchmark
    public List<Equation> equationsScanner() {
        return EQUATION.mapAll(equations, v -> new Equation(v.nextLong(), v.nextLongs()))
                .toList();
    }

    /**
     * Reads the equations by splitting each line twice.
     *
     * @return the equations
     */
    // Splitting is what is measured.
    @Benchmark
    @SuppressWarnings("StringSplitter")
    public List<Equation> equationsSplit() {
        return equations
                .lines()
                .map(line -> {
                    var parts = COLON.split(line);
                    var operands = SPACE.split(parts[1]);
                    var numbers = new long[operands.length];
                    for (var i = 0; i < numbers.length; i++) {
                        numbers[i] = Long.parseLong(operands[i]);
                    }
                    return new Equation(Long.parseLong(parts[0]), numbers);
                })
                .toList();
    }

    /**
     * A line of the first format.
     *
     * @param x the first number
     * @param y the second number
     * @param beaconX the third number
     * @param beaconY the fourth number
     */
    public record Sensor(int x, int y, int beaconX, int beaconY) {}

    /**
     * A line of the second format.
     *
     * @param result the number before the colon
     * @param operands the numbers after it
     */
    // Never compared: an array is what nextLongs() gives.
    @SuppressWarnings("ArrayRecordComponent")
    public record Equation(long result, long[] operands) {}
}
