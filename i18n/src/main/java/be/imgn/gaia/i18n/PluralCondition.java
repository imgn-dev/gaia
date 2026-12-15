package be.imgn.gaia.i18n;

import be.imgn.gaia.core.base.Splitter;
import java.util.ArrayList;
import java.util.List;

/**
 * The condition of a plural rule of CLDR, such as {@code v = 0 and i % 10 = 2..4 and i % 100 != 12..14}: alternatives
 * joined by {@code or}, each a list of relations joined by {@code and}.
 */
final class PluralCondition {

    private static final Splitter ALTERNATIVES = Splitter.on(" or ").trimResults();
    private static final Splitter RELATIONS = Splitter.on(" and ").trimResults();
    private static final Splitter MODULO = Splitter.on('%').trimResults();
    private static final Splitter RANGES = Splitter.on(',').trimResults();
    private static final Splitter BOUNDS = Splitter.on("..");
    private static final String OPERANDS = "nivwftce";

    private final List<List<Relation>> alternatives;

    private PluralCondition(List<List<Relation>> alternatives) {
        this.alternatives = alternatives;
    }

    /**
     * Parses a condition, in the syntax of Unicode Technical Standard #35.
     *
     * @throws IllegalArgumentException if it is not a condition
     */
    static PluralCondition parse(String condition) {
        var alternatives = new ArrayList<List<Relation>>();
        for (var alternative : ALTERNATIVES.split(condition)) {
            var relations = new ArrayList<Relation>();
            for (var relation : RELATIONS.split(alternative)) {
                relations.add(Relation.parse(relation, condition));
            }
            alternatives.add(List.copyOf(relations));
        }
        return new PluralCondition(List.copyOf(alternatives));
    }

    boolean matches(PluralOperands operands) {
        for (var relations : alternatives) {
            if (relations.stream().allMatch(relation -> relation.matches(operands))) {
                return true;
            }
        }
        return false;
    }

    /** A relation such as {@code i % 100 != 12..14}: an operand, perhaps modulo a number, in ranges or in none. */
    private static final class Relation {

        private final char operand;
        // What the operand is taken modulo, or 0 for the operand itself.
        private final long modulus;
        // Whether the relation holds when the value is in none of the ranges.
        private final boolean negated;
        // Pairs of bounds, both included.
        private final long[] ranges;

        private Relation(char operand, long modulus, boolean negated, long[] ranges) {
            this.operand = operand;
            this.modulus = modulus;
            this.negated = negated;
            this.ranges = ranges;
        }

        static Relation parse(String relation, String condition) {
            var negated = relation.contains("!=");
            var sides = Splitter.on(negated ? "!=" : "=").trimResults().split(relation);
            if (sides.size() != 2) {
                throw invalid(condition);
            }
            var expression = MODULO.split(sides.getFirst());
            var operand = expression.getFirst();
            if (operand.length() != 1 || OPERANDS.indexOf(operand.charAt(0)) < 0 || expression.size() > 2) {
                throw invalid(condition);
            }
            try {
                var modulus = expression.size() == 2 ? Long.parseLong(expression.getLast()) : 0;
                var list = RANGES.split(sides.getLast());
                var ranges = new long[list.size() * 2];
                for (var index = 0; index < list.size(); index++) {
                    var bounds = BOUNDS.split(list.get(index));
                    ranges[index * 2] = Long.parseLong(bounds.getFirst());
                    ranges[index * 2 + 1] = Long.parseLong(bounds.getLast());
                }
                return new Relation(operand.charAt(0), modulus, negated, ranges);
            } catch (NumberFormatException e) {
                throw invalid(condition);
            }
        }

        private static IllegalArgumentException invalid(String condition) {
            return new IllegalArgumentException("Not a plural rule: " + condition);
        }

        boolean matches(PluralOperands operands) {
            return inRanges(operands) != negated;
        }

        private boolean inRanges(PluralOperands operands) {
            // n is the number itself: with fraction digits other than zeros, it is in no range of integers.
            if (operand == 'n' && operands.t() != 0) {
                return false;
            }
            var value = switch (operand) {
                case 'n', 'i' -> operands.i();
                case 'v' -> operands.v();
                case 'w' -> operands.w();
                case 'f' -> operands.f();
                case 't' -> operands.t();
                // The exponent of the compact notation, which numbers are not formatted in here.
                default -> 0;
            };
            if (modulus != 0) {
                value %= modulus;
            }
            for (var index = 0; index < ranges.length; index += 2) {
                if (value >= ranges[index] && value <= ranges[index + 1]) {
                    return true;
                }
            }
            return false;
        }
    }
}
