package be.imgn.gaia.i18n;

/**
 * Thrown when a text is not a {@linkplain MessagePattern message pattern}, or does not suit what it is used for.
 *
 * @since 0.3.0
 */
public final class MessagePatternException extends IllegalArgumentException {

    private static final long serialVersionUID = 1L;

    /** The index in the pattern, or -1. */
    private final int index;

    MessagePatternException(String message, int index) {
        super(index < 0 ? message : message + " (at index " + index + ")");
        this.index = index;
    }

    /**
     * Returns where the pattern is wrong.
     *
     * @return the index of the character in the pattern, or -1 if the whole pattern is concerned
     */
    public int index() {
        return index;
    }
}
