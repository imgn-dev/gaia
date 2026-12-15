package be.imgn.gaia.i18n;

import java.math.BigDecimal;
import java.text.MessageFormat;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Parses a message pattern, whose syntax {@link MessagePattern} describes. */
final class PatternParser {

    private static final String OTHER = "other";

    private final String pattern;
    private int position;

    private PatternParser(String pattern) {
        this.pattern = pattern;
    }

    static List<Node> parse(String pattern) {
        var parser = new PatternParser(pattern);
        var nodes = parser.message(false, false);
        if (parser.position < pattern.length()) {
            throw parser.error("Unmatched }: write '}' for a brace in the text");
        }
        return nodes;
    }

    /**
     * Parses text and arguments up to the end of the pattern or, when nested, up to the brace that closes the branch,
     * which is left to read.
     *
     * @param nested whether the message is a branch of a plural or select argument
     * @param inPlural whether a {@code #} stands for the number of a plural argument around the message
     */
    private List<Node> message(boolean nested, boolean inPlural) {
        var nodes = new ArrayList<Node>();
        var text = new StringBuilder();
        while (position < pattern.length()) {
            var c = pattern.charAt(position);
            if (c == '\'') {
                quoted(text, inPlural);
            } else if (c == '{') {
                flush(text, nodes);
                nodes.add(argument(inPlural));
            } else if (c == '}') {
                if (nested) {
                    break;
                }
                return List.copyOf(endOf(text, nodes));
            } else if (c == '#' && inPlural) {
                flush(text, nodes);
                nodes.add(new Node.Pound());
                position++;
            } else {
                text.append(c);
                position++;
            }
        }
        return List.copyOf(endOf(text, nodes));
    }

    private static List<Node> endOf(StringBuilder text, List<Node> nodes) {
        flush(text, nodes);
        return nodes;
    }

    private static void flush(StringBuilder text, List<Node> nodes) {
        if (!text.isEmpty()) {
            nodes.add(new Node.Text(text.toString()));
            text.setLength(0);
        }
    }

    /**
     * Reads an apostrophe and what it quotes: two apostrophes are one; an apostrophe before a brace, or before the
     * {@code #} of a plural branch, quotes the text up to the next apostrophe; any other is itself.
     */
    private void quoted(StringBuilder text, boolean inPlural) {
        var start = position;
        position++;
        if (position == pattern.length()) {
            text.append('\'');
            return;
        }
        var next = pattern.charAt(position);
        if (next == '\'') {
            text.append('\'');
            position++;
        } else if (next == '{' || next == '}' || (next == '#' && inPlural)) {
            while (true) {
                if (position == pattern.length()) {
                    position = start;
                    throw error("This apostrophe starts quoted text that no apostrophe ends");
                }
                var c = pattern.charAt(position++);
                if (c != '\'') {
                    text.append(c);
                } else if (position < pattern.length() && pattern.charAt(position) == '\'') {
                    text.append('\'');
                    position++;
                } else {
                    return;
                }
            }
        } else {
            text.append('\'');
        }
    }

    private Node argument(boolean inPlural) {
        var start = position;
        position++;
        skipSpaces();
        var nameStart = position;
        var name = word();
        if (name.isEmpty() || !Character.isJavaIdentifierStart(name.charAt(0))) {
            position = nameStart;
            throw error(
                    name.isEmpty()
                            ? "An argument name is expected after {: write '{' for a brace in the text"
                            : "Arguments have names, not numbers: " + name);
        }
        skipSpaces();
        if (peek() == '}') {
            position++;
            return new Node.Argument(name, null, null);
        }
        expect(',', "} or , is expected after the name of the argument " + name);
        skipSpaces();
        var typeStart = position;
        var type = word();
        skipSpaces();
        if (type.isEmpty()) {
            throw error("A format type is expected after the comma");
        }
        if (type.equals("choice")) {
            position = typeStart;
            throw error("The choice format is not supported: use plural or select");
        }
        return switch (type) {
            case "plural", "selectordinal" -> plural(name, type.equals("selectordinal"), start);
            case "select" -> select(name, inPlural, start);
            default -> formatted(name, type, typeStart);
        };
    }

    /** Reads the style of an argument the JDK formats, if it has one, and checks that the JDK knows both. */
    private Node formatted(String name, String type, int typeStart) {
        String style = null;
        if (peek() == ',') {
            position++;
            style = style();
        }
        expect('}', "} is expected at the end of the argument " + name);
        try {
            // The locale does not matter: what the JDK refuses, it refuses in every locale.
            new MessageFormat(CompiledMessage.jdkPattern(type, style), Locale.ROOT);
        } catch (IllegalArgumentException e) {
            position = typeStart;
            throw error("The JDK cannot format {" + name + "} as " + type + (style == null ? "" : "," + style) + ": "
                    + e.getMessage());
        }
        return new Node.Argument(name, type, style);
    }

    /**
     * Reads a format style up to the brace that closes its argument, which is left to read, and returns it without the
     * spaces around it. The style is for {@link MessageFormat} to read: its braces nest and its apostrophes quote as
     * they do there.
     */
    private String style() {
        var start = position;
        var depth = 0;
        var inQuote = false;
        for (; position < pattern.length(); position++) {
            var c = pattern.charAt(position);
            if (c == '\'') {
                inQuote = !inQuote;
            } else if (!inQuote && c == '{') {
                depth++;
            } else if (!inQuote && c == '}') {
                if (depth == 0) {
                    return pattern.substring(start, position).strip();
                }
                depth--;
            }
        }
        position = start;
        throw error("No } ends the argument that has this format style");
    }

    private Node plural(String name, boolean ordinal, int start) {
        expect(',', ", is expected before the messages of the argument " + name);
        var exact = new LinkedHashMap<BigDecimal, List<Node>>();
        var categories = new EnumMap<PluralCategory, List<Node>>(PluralCategory.class);
        while (true) {
            skipSpaces();
            if (peek() == '}') {
                break;
            }
            requireMore(name, start);
            var selectorStart = position;
            var selector = selector();
            List<Node> previous;
            if (selector.startsWith("=")) {
                BigDecimal number;
                try {
                    number = new BigDecimal(selector.substring(1)).stripTrailingZeros();
                } catch (NumberFormatException e) {
                    position = selectorStart;
                    throw error("A number is expected after =, as in =0");
                }
                previous = exact.put(number, branch(selector, true));
            } else if (selector.startsWith("offset:")) {
                position = selectorStart;
                throw error("Plural offsets are not supported");
            } else {
                var category = PluralCategory.ofKeyword(selector);
                if (category == null) {
                    position = selectorStart;
                    throw error("Not a plural form: " + selector
                            + ". The forms are zero, one, two, few, many and other, and exact numbers such as =0");
                }
                previous = categories.put(category, branch(selector, true));
            }
            if (previous != null) {
                position = selectorStart;
                throw error("The plural form " + selector + " has two messages");
            }
        }
        if (!categories.containsKey(PluralCategory.OTHER)) {
            throw error("The argument " + name + " has no message for the plural form other, which is required");
        }
        position++;
        return new Node.Plural(name, ordinal, start, Map.copyOf(exact), categories);
    }

    private Node select(String name, boolean inPlural, int start) {
        expect(',', ", is expected before the messages of the argument " + name);
        var branches = new LinkedHashMap<String, List<Node>>();
        while (true) {
            skipSpaces();
            if (peek() == '}') {
                break;
            }
            requireMore(name, start);
            var selectorStart = position;
            var selector = selector();
            if (branches.put(selector, branch(selector, inPlural)) != null) {
                position = selectorStart;
                throw error("The keyword " + selector + " has two messages");
            }
        }
        if (!branches.containsKey(OTHER)) {
            throw error("The argument " + name + " has no message for the keyword other, which is required");
        }
        position++;
        return new Node.Select(name, Map.copyOf(branches));
    }

    private void requireMore(String name, int start) {
        if (position == pattern.length()) {
            position = start;
            throw error("No } ends the argument " + name);
        }
    }

    /** Reads what selects a branch: the text up to a space or a brace. */
    private String selector() {
        var start = position;
        while (position < pattern.length()) {
            var c = pattern.charAt(position);
            if (Character.isWhitespace(c) || c == '{' || c == '}' || c == ',') {
                break;
            }
            position++;
        }
        if (position == start) {
            throw error("A keyword is expected before the message of a branch");
        }
        return pattern.substring(start, position);
    }

    /** Reads the message of a branch, in braces. */
    private List<Node> branch(String selector, boolean inPlural) {
        skipSpaces();
        expect('{', "{ is expected after " + selector + ", around its message");
        var start = position - 1;
        var nodes = message(true, inPlural);
        if (position == pattern.length()) {
            position = start;
            throw error("No } ends the message of " + selector);
        }
        position++;
        return nodes;
    }

    private String word() {
        var start = position;
        while (position < pattern.length() && Character.isJavaIdentifierPart(pattern.charAt(position))) {
            position++;
        }
        return pattern.substring(start, position);
    }

    private void skipSpaces() {
        while (position < pattern.length() && Character.isWhitespace(pattern.charAt(position))) {
            position++;
        }
    }

    /** Returns the next character, or 0 at the end of the pattern. */
    private char peek() {
        return position < pattern.length() ? pattern.charAt(position) : 0;
    }

    private void expect(char expected, String message) {
        if (peek() != expected) {
            throw error(message);
        }
        position++;
    }

    private MessagePatternException error(String message) {
        return new MessagePatternException(message, position);
    }
}
