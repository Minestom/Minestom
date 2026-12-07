package net.minestom.server.command.builder.arguments.minecraft;

import it.unimi.dsi.fastutil.chars.CharArrayList;
import it.unimi.dsi.fastutil.chars.CharList;
import net.minestom.server.command.ArgumentParserType;
import net.minestom.server.command.CommandSender;
import net.minestom.server.command.builder.arguments.Argument;
import net.minestom.server.command.builder.exception.ArgumentSyntaxException;
import net.minestom.server.network.NetworkBuffer;
import net.minestom.server.utils.time.TimeUnit;
import org.jetbrains.annotations.Nullable;

import java.time.Duration;
import java.time.temporal.TemporalUnit;

/**
 * Represents an argument giving a time (day/second/tick).
 * <p>
 * Example: 50d, 25s, 75t
 */
public class ArgumentTime extends Argument<Duration> {

    public static final int INVALID_TIME_FORMAT = -2;
    public static final int NO_NUMBER = -3;
    public static final int TOO_LOW_ERROR = -4;
    public static final int TOO_HIGH_ERROR = -5;

    private static final CharList SUFFIXES = new CharArrayList(new char[]{'d', 's', 't'});

    private int min = 0;
    private int max = Integer.MAX_VALUE;

    public ArgumentTime(String id) {
        super(id);
    }

    /**
     * Sets the shortest accepted time, in ticks. A day is 24000 ticks and a second is 20.
     *
     * @param min the minimum tick count, 0 by default
     * @return 'this' for chaining
     */
    public ArgumentTime min(int min) {
        this.min = min;
        return this;
    }

    /**
     * Sets the longest accepted time, in ticks. A day is 24000 ticks and a second is 20.
     *
     * @param max the maximum tick count, {@link Integer#MAX_VALUE} by default
     * @return 'this' for chaining
     */
    public ArgumentTime max(int max) {
        this.max = max;
        return this;
    }

    @Override
    public Duration parse(CommandSender sender, String input) throws ArgumentSyntaxException {
        final char lastChar = input.charAt(input.length() - 1);

        TemporalUnit timeUnit;
        int ticksPerUnit;
        if (Character.isDigit(lastChar)) {
            timeUnit = TimeUnit.SERVER_TICK;
            ticksPerUnit = 1;
        } else if (SUFFIXES.contains(lastChar)) {
            input = input.substring(0, input.length() - 1);

            if (lastChar == 'd') {
                timeUnit = TimeUnit.DAY;
                ticksPerUnit = 24000;
            } else if (lastChar == 's') {
                timeUnit = TimeUnit.SECOND;
                ticksPerUnit = 20;
            } else if (lastChar == 't') {
                timeUnit = TimeUnit.SERVER_TICK;
                ticksPerUnit = 1;
            } else {
                throw new ArgumentSyntaxException("Time needs to have the unit d, s, t, or none", input, NO_NUMBER);
            }
        } else
            throw new ArgumentSyntaxException("Time needs to have a unit", input, NO_NUMBER);

        final int time;
        try {
            time = Integer.parseInt(input);
        } catch (NumberFormatException _) {
            throw new ArgumentSyntaxException("Time needs to be a number", input, NO_NUMBER);
        }

        final long ticks = (long) time * ticksPerUnit;
        if (ticks < min)
            throw new ArgumentSyntaxException("Time is lower than the minimum allowed tick count", input, TOO_LOW_ERROR);
        if (ticks > max)
            throw new ArgumentSyntaxException("Time is higher than the maximum allowed tick count", input, TOO_HIGH_ERROR);
        return Duration.of(time, timeUnit);
    }

    @Override
    public byte @Nullable [] nodeProperties() {
        return NetworkBuffer.makeArray(buffer -> {
            buffer.write(NetworkBuffer.BYTE, (byte) 0x03); // Min and max
            buffer.write(NetworkBuffer.INT, min);
            buffer.write(NetworkBuffer.INT, max);
        });
    }

    @Override
    public ArgumentParserType parser() {
        return ArgumentParserType.TIME;
    }

    @Override
    public String toString() {
        return String.format("Time<%s>", getId());
    }
}
