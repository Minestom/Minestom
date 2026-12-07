package net.minestom.server.command.builder.arguments;

import net.kyori.adventure.text.Component;
import net.minestom.server.command.ArgumentParserType;
import net.minestom.server.command.CommandSender;
import net.minestom.server.command.builder.exception.ArgumentSyntaxException;
import net.minestom.server.network.NetworkBuffer;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;
import java.util.regex.Pattern;

/**
 * Argument which takes text matching a regular expression. The client checks the text against the pattern
 * while the command is typed, and shows the error message when it does not match.
 * <p>
 * The text must match the whole pattern. When the pattern accepts spaces, the shortest run of words that
 * matches is used.
 * <p>
 * Example: with the pattern {@code [a-z_]+}, my_world
 */
public class ArgumentPattern extends Argument<String> {

    public static final int PATTERN_ERROR = 1;

    private final Pattern pattern;
    private @Nullable Component errorMessage;

    public ArgumentPattern(String id, Pattern pattern) {
        super(id, true);
        this.pattern = Objects.requireNonNull(pattern, "pattern");
    }

    /**
     * Sets the message the client shows when the text does not match the pattern.
     *
     * @param errorMessage the message, or null to show the default one
     * @return 'this' for chaining
     */
    public ArgumentPattern errorMessage(@Nullable Component errorMessage) {
        this.errorMessage = errorMessage;
        return this;
    }

    @Override
    public String parse(CommandSender sender, String input) throws ArgumentSyntaxException {
        if (!pattern.matcher(input).matches())
            throw new ArgumentSyntaxException("Input does not match the pattern", input, PATTERN_ERROR);
        return input;
    }

    @Override
    public ArgumentParserType parser() {
        return ArgumentParserType.PATTERN;
    }

    @Override
    public byte @Nullable [] nodeProperties() {
        return NetworkBuffer.makeArray(buffer -> {
            buffer.write(NetworkBuffer.STRING, pattern.pattern());
            buffer.write(NetworkBuffer.OPT_CHAT, errorMessage);
        });
    }

    /**
     * Gets the pattern the text must match.
     *
     * @return the pattern
     */
    public Pattern getPattern() {
        return pattern;
    }

    /**
     * Gets the message the client shows when the text does not match the pattern.
     *
     * @return the message, or null when the client shows the default one
     */
    public @Nullable Component getErrorMessage() {
        return errorMessage;
    }

    @Override
    public String toString() {
        return String.format("Pattern<%s>", getId());
    }
}
