package net.minestom.server.command.builder.arguments;

import net.minestom.server.command.ArgumentParserType;
import net.minestom.server.command.CommandSender;
import net.minestom.server.command.builder.ArgumentCallback;
import net.minestom.server.command.builder.Command;
import net.minestom.server.command.builder.CommandExecutor;
import net.minestom.server.command.builder.arguments.minecraft.SuggestionType;
import net.minestom.server.command.builder.exception.ArgumentSyntaxException;
import net.minestom.server.command.builder.suggestion.SuggestionCallback;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * An argument is meant to be parsed when added into a {@link Command}'s syntax with {@link Command#addSyntax(CommandExecutor, Argument[])}.
 * <p>
 * You can create your own with your own special conditions.
 * <p>
 * Arguments are parsed using {@link #parse(CommandSender, String)}.
 *
 * @param <T> the type of this parsed argument
 */
public abstract class Argument<T> {
    private final String id;
    protected final boolean allowSpace;
    protected final boolean useRemaining;

    private @Nullable ArgumentCallback callback;

    private @Nullable Function<CommandSender, T> defaultValue;

    private @Nullable SuggestionCallback suggestionCallback;
    protected @Nullable SuggestionType suggestionType;

    /**
     * Creates a new argument.
     *
     * @param id           the id of the argument, used to retrieve the parsed value
     * @param allowSpace   true if the argument can/should have spaces in it
     * @param useRemaining true if the argument will always take the rest of the command arguments
     */
    public Argument(String id, boolean allowSpace, boolean useRemaining) {
        this.id = id;
        this.allowSpace = allowSpace;
        this.useRemaining = useRemaining;
    }

    /**
     * Creates a new argument with {@code useRemaining} sets to false.
     *
     * @param id         the id of the argument, used to retrieve the parsed value
     * @param allowSpace true if the argument can/should have spaces in it
     */
    public Argument(String id, boolean allowSpace) {
        this(id, allowSpace, false);
    }

    /**
     * Creates a new argument with {@code useRemaining} and {@code allowSpace} sets to false.
     *
     * @param id the id of the argument, used to retrieve the parsed value
     */
    public Argument(String id) {
        this(id, false, false);
    }

    /**
     * Parses an argument, using {@link Argument#getId()} as the input
     *
     * @param argument the argument, with the input as id
     * @param <T>      the result type
     * @return the parsed result
     * @throws ArgumentSyntaxException if the argument cannot be parsed due to a fault input (argument id)
     */
    public static <T> T parse(CommandSender sender, Argument<T> argument) throws ArgumentSyntaxException {
        return argument.parse(sender, argument.getId());
    }

    /**
     * Parses the given input, and throw an {@link ArgumentSyntaxException}
     * if the input cannot be converted to {@code T}
     *
     * @param input the argument to parse
     * @return the parsed argument
     * @throws ArgumentSyntaxException if {@code value} is not valid
     */
    public abstract T parse(CommandSender sender, String input) throws ArgumentSyntaxException;

    public abstract ArgumentParserType parser();

    public byte @Nullable [] nodeProperties() {
        return null;
    }

    public @Nullable SuggestionType suggestionType() {
        return suggestionType;
    }

    /**
     * Gets the ID of the argument, showed in-game above the chat bar
     * and used to retrieve the data when the command is parsed in {@link net.minestom.server.command.builder.CommandContext}.
     *
     * @return the argument id
     */
    public String getId() {
        return id;
    }

    /**
     * Gets if the argument can contain space.
     *
     * @return true if the argument allows space, false otherwise
     */
    public boolean allowSpace() {
        return allowSpace;
    }

    /**
     * Gets if the argument always use all the remaining characters.
     * <p>
     * ex: /help I am a test - will always give you "I am a test"
     * if the first and single argument does use the remaining.
     *
     * @return true if the argument use all the remaining characters, false otherwise
     */
    public boolean useRemaining() {
        return useRemaining;
    }

    /**
     * Returns how many characters at the start of {@code input} belong to this argument.
     * <p>
     * The command parser calls this for arguments that {@link #allowSpace() allow spaces} and do not
     * {@link #useRemaining() use the remaining input}, then parses exactly that many characters.
     * The length must end at a space or at the end of {@code input}, otherwise the argument does not match.
     * When this returns -1, the parser instead parses one more word at a time until
     * {@link #parse(CommandSender, String)} succeeds.
     *
     * @param input the remaining command input, starting at this argument
     * @return the length of this argument's input, at most {@code input.length()}, or -1 to try each word boundary
     */
    public int inputLength(String input) {
        return -1;
    }

    /**
     * Gets the {@link ArgumentCallback} to check if the argument-specific conditions are validated or not.
     *
     * @return the argument callback, null if not any
     */
    @Nullable
    public ArgumentCallback getCallback() {
        return callback;
    }

    /**
     * Sets the {@link ArgumentCallback}.
     *
     * @param callback the argument callback, null to do not have one
     */
    public void setCallback(@Nullable ArgumentCallback callback) {
        this.callback = callback;
    }

    /**
     * Gets if the argument has any error callback.
     *
     * @return true if the argument has an error callback, false otherwise
     */
    public boolean hasErrorCallback() {
        return callback != null;
    }

    /**
     * Gets if this argument is 'optional'.
     * <p>
     * Optional means that this argument can be put at the end of a syntax
     * and obtains a default value ({@link #getDefaultValue()}).
     *
     * @return true if this argument is considered optional
     */
    public boolean isOptional() {
        return defaultValue != null;
    }

    @Nullable
    public Function<CommandSender, T> getDefaultValue() {
        return defaultValue;
    }

    /**
     * Sets the default value supplier of the argument.
     * <p>
     * A non-null value means that the argument can be put at the end of a syntax
     * to act as an optional one.
     *
     * @param defaultValue the default argument value, null to make the argument non-optional
     * @return 'this' for chaining
     */
    public Argument<T> setDefaultValue(@Nullable Supplier<T> defaultValue) {
        this.defaultValue = defaultValue == null ? null : _ -> defaultValue.get();
        return this;
    }

    public Argument<T> setDefaultValue(@Nullable Function<CommandSender, T> defaultValue) {
        this.defaultValue = defaultValue;
        return this;
    }

    /**
     * Sets the default value supplier of the argument.
     *
     * @param defaultValue the default argument value
     * @return 'this' for chaining
     */
    public Argument<T> setDefaultValue(T defaultValue) {
        this.defaultValue = _ -> defaultValue;
        return this;
    }

    /**
     * Gets the suggestion callback of the argument
     *
     * @return the suggestion callback of the argument, null if it doesn't exist
     * @see #setSuggestionCallback
     */
    @Nullable
    public SuggestionCallback getSuggestionCallback() {
        return suggestionCallback;
    }

    /**
     * Sets the suggestion callback (for dynamic tab completion) of this argument.
     * <p>
     * Note: This will not automatically filter arguments by user input.
     *
     * @param suggestionCallback The suggestion callback to set.
     * @return 'this' for chaining
     */
    public Argument<T> setSuggestionCallback(SuggestionCallback suggestionCallback) {
        this.suggestionCallback = suggestionCallback;
        this.suggestionType = SuggestionType.ASK_SERVER;
        return this;
    }

    /**
     * Check if the argument has a suggestion.
     *
     * @return If this argument has a suggestion.
     */
    public boolean hasSuggestion() {
        return suggestionType != null;
    }

    /**
     * Maps this argument's output to another result.
     *
     * @param mapper The mapper to use (this argument's input = desired output)
     * @param <O>    The type of output expected.
     * @return a new mapped argument
     */
    public <O> Argument<O> map(Function<T, O> mapper) {
        return new ArgumentMap<>(this, (_, i) -> mapper.apply(i));
    }

    public <O> Argument<O> map(BiFunction<CommandSender, T, O> mapper) {
        return new ArgumentMap<>(this, mapper);
    }

    /**
     * Filters this argument's parsed result. The predicate is not applied to completions.
     *
     * @param predicate the argument predicate
     * @return a new filtered argument
     */
    @ApiStatus.Experimental
    public Argument<T> filter(Predicate<T> predicate) {
        return new ArgumentFilter<>(this, predicate);
    }

    /**
     * Strips any {@link #map(Function)} and {@link #filter(Predicate)} wrappers from an argument.
     *
     * @param argument the possibly wrapped argument
     * @return the innermost wrapped argument, or {@code argument} if it isn't wrapped
     */
    @ApiStatus.Internal
    public static Argument<?> unwrap(Argument<?> argument) {
        while (true) {
            if (argument instanceof ArgumentMap<?, ?> map) {
                argument = map.argument;
            } else if (argument instanceof ArgumentFilter<?> filter) {
                argument = filter.argument;
            } else {
                return argument;
            }
        }
    }

    // getClass is required: arguments of different types sharing an id must stay distinct,
    // the command graph merges nodes keyed by this equality
    @SuppressWarnings("EqualsGetClass")
    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;

        Argument<?> argument = (Argument<?>) o;

        return id.equals(argument.id);
    }

    @Override
    public int hashCode() {
        return id.hashCode();
    }

    private static final class ArgumentMap<I, O> extends Argument<O> {
        static final int INVALID_MAP = 555;
        final Argument<I> argument;
        final BiFunction<CommandSender, I, O> mapper;

        private ArgumentMap(Argument<I> argument, BiFunction<CommandSender, I, O> mapper) {
            super(argument.getId(), argument.allowSpace(), argument.useRemaining());
            this.suggestionType = argument.suggestionType();
            var suggestionCallback = argument.getSuggestionCallback();
            if (suggestionCallback != null)
                this.setSuggestionCallback(suggestionCallback);
            var defaultValue = argument.getDefaultValue();
            if (defaultValue != null)
                this.setDefaultValue(sender -> mapper.apply(sender, defaultValue.apply(sender)));
            this.argument = argument;
            this.mapper = mapper;
        }

        @Override
        public O parse(CommandSender sender, String input) throws ArgumentSyntaxException {
            final I value = argument.parse(sender, input);
            final O mappedValue = mapper.apply(sender, value);
            if (mappedValue == null)
                throw new ArgumentSyntaxException("Couldn't be converted to map type", input, INVALID_MAP);
            return mappedValue;
        }

        @Override
        public int inputLength(String input) {
            return argument.inputLength(input);
        }

        @Override
        public ArgumentParserType parser() {
            return argument.parser();
        }

        @Override
        public byte @Nullable [] nodeProperties() {
            return argument.nodeProperties();
        }
    }

    private static final class ArgumentFilter<T> extends Argument<T> {
        static final int INVALID_FILTER = 556;
        final Argument<T> argument;
        final Predicate<T> predicate;

        private ArgumentFilter(Argument<T> argument, Predicate<T> predicate) {
            super(argument.getId(), argument.allowSpace(), argument.useRemaining());
            this.suggestionType = argument.suggestionType();
            var suggestionCallback = argument.getSuggestionCallback();
            if (suggestionCallback != null)
                this.setSuggestionCallback(suggestionCallback);
            var defaultValue = argument.getDefaultValue();
            if (defaultValue != null)
                this.setDefaultValue(defaultValue);
            this.argument = argument;
            this.predicate = predicate;
        }

        @Override
        public T parse(CommandSender sender, String input) throws ArgumentSyntaxException {
            final T result = argument.parse(sender, input);
            if (!predicate.test(result))
                throw new ArgumentSyntaxException("Predicate failed", input, INVALID_FILTER);
            return result;
        }

        @Override
        public int inputLength(String input) {
            return argument.inputLength(input);
        }

        @Override
        public ArgumentParserType parser() {
            return argument.parser();
        }

        @Override
        public byte @Nullable [] nodeProperties() {
            return argument.nodeProperties();
        }
    }
}
