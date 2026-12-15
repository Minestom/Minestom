package net.minestom.server.command;

import net.minestom.server.command.builder.Command;
import net.minestom.server.command.builder.arguments.ArgumentType;
import net.minestom.server.command.builder.suggestion.Suggestion;
import net.minestom.server.command.builder.suggestion.SuggestionEntry;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import static net.minestom.server.command.builder.arguments.ArgumentType.Enum;
import static net.minestom.server.command.builder.arguments.ArgumentType.Literal;
import static net.minestom.server.command.builder.arguments.ArgumentType.Word;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class CommandParseTest {

    @Test
    public void emptyCommand() {
        var graph = Graph.merge(Graph.builder(Literal("foo"), createExecutor(new AtomicBoolean())).build());
        assertUnknown(graph, "");
    }

    @Test
    public void singleParameterlessCommand() {
        final AtomicBoolean b = new AtomicBoolean();
        var foo = Graph.merge(Graph.builder(Literal("foo"), createExecutor(b)).build());

        // even though we add extra, it's still /foo so we'll call the default executor
        assertValid(foo, "foo bar baz", b);
        assertUnknown(foo, "bar");
    }

    @Test
    public void twoParameterlessCommand() {
        final AtomicBoolean b = new AtomicBoolean();
        final AtomicBoolean b1 = new AtomicBoolean();
        var graph = Graph.merge(
                Graph.builder(Literal("foo"), createExecutor(b)).build(),
                Graph.builder(Literal("bar"), createExecutor(b1)).build()
        );
        assertValid(graph, "foo", b);
        assertValid(graph, "bar", b1);
        assertUnknown(graph, "baz");
    }

    @Test
    public void singleCommandWithMultipleSyntax() {
        final AtomicBoolean add = new AtomicBoolean();
        final AtomicBoolean action = new AtomicBoolean();
        var foo = Graph.merge(Graph.builder(Literal("foo"))
                .append(Literal("add"),
                        x -> x.append(Word("name"), createExecutor(add)))
                .append(Word("type").from("inc", "dec"),
                        x -> x.append(ArgumentType.Integer("num"), createExecutor(action)))
                .build());

        // Regular/Expected usage of the command
        assertValid(foo, "foo add test", add);
        assertValid(foo, "foo add inc", add);
        assertValid(foo, "foo add 157", add);
        assertValid(foo, "foo inc 157", action);
        assertValid(foo, "foo dec 157", action);

        // Since foo doesn't have a default executor, we want these to throw a syntax error
        assertSyntaxError(foo, "foo 15");
        assertSyntaxError(foo, "foo asd");

        // Foo and the inc argument both don't have a default executor (only a regular executor for inc), so these will fail
        assertSyntaxError(foo, "foo inc");
        assertSyntaxError(foo, "foo inc asd");

        // A valid command is provided, even if we have extra data we'll still accept it
        assertValid(foo, "foo inc 15 dec", action);
        assertValid(foo, "foo inc 15 20", action);

        // None of these are registered commands, make sure the correct command valuation is provided back
        assertUnknown(foo, "bar");
        assertUnknown(foo, "add");
    }

    @Test
    public void mappedLiteralTakesPriorityOverWord() {
        final AtomicBoolean wordExecutor = new AtomicBoolean();
        final AtomicBoolean literalExecutor = new AtomicBoolean();
        var graph = Graph.merge(Graph.builder(Literal("foo"))
                .append(Word("value"), createExecutor(wordExecutor))
                .append(Literal("bar").map(String::length), createExecutor(literalExecutor))
                .build());

        assertValid(graph, "foo baz", wordExecutor);
        assertValid(graph, "foo bar", literalExecutor);
    }

    @Test
    public void filteredLiteralTakesPriorityOverWord() {
        final AtomicBoolean wordExecutor = new AtomicBoolean();
        final AtomicBoolean literalExecutor = new AtomicBoolean();
        var graph = Graph.merge(Graph.builder(Literal("foo"))
                .append(Word("value"), createExecutor(wordExecutor))
                .append(Literal("bar").filter(_ -> true), createExecutor(literalExecutor))
                .build());

        assertValid(graph, "foo baz", wordExecutor);
        assertValid(graph, "foo bar", literalExecutor);
    }

    @Test
    public void rejectedFilteredLiteralFallsBackToWord() {
        final AtomicBoolean wordExecutor = new AtomicBoolean();
        final AtomicBoolean literalExecutor = new AtomicBoolean();
        var graph = Graph.merge(Graph.builder(Literal("foo"))
                .append(Word("value"), createExecutor(wordExecutor))
                .append(Literal("bar").filter(_ -> false), createExecutor(literalExecutor))
                .build());

        assertValid(graph, "foo bar", wordExecutor);
    }

    @Test
    public void filteredEnumRejectsFilteredValue() {
        enum Letter {A, B, C}
        final AtomicBoolean b = new AtomicBoolean();
        var graph = Graph.merge(Graph.builder(Literal("foo"))
                .append(Enum("letter", Letter.class).filter(letter -> letter != Letter.B), createExecutor(b))
                .build());

        assertValid(graph, "foo A", b);
        assertSyntaxError(graph, "foo B");
    }

    @Test
    public void filteredRestrictedWordRejectsFilteredValue() {
        final AtomicBoolean b = new AtomicBoolean();
        var graph = Graph.merge(Graph.builder(Literal("foo"))
                .append(Word("value").from("a", "b", "c").filter(word -> !word.equals("b")), createExecutor(b))
                .build());

        assertValid(graph, "foo a", b);
        assertSyntaxError(graph, "foo b");
    }

    @Test
    public void singleCommandOptionalArgs() {
        final AtomicBoolean b = new AtomicBoolean();
        final AtomicReference<String> expectedFirstArg = new AtomicReference<>("T");
        var foo = Graph.merge(Graph.builder(Literal("foo"))
                .append(Word("a").setDefaultValue("A"),
                        x -> x.append(Word("b").setDefaultValue("B"),
                                x1 -> x1.append(Word("c").setDefaultValue("C"),
                                        x2 -> x2.append(Word("d").setDefaultValue("D"),
                                                new GraphImpl.ExecutionImpl(null, null, null,
                                                        (_, context) -> {
                                                            b.set(true);
                                                            assertEquals(expectedFirstArg.get(), context.get("a"));
                                                            assertEquals("B", context.get("b"));
                                                            assertEquals("C", context.get("c"));
                                                            assertEquals("D", context.get("d"));
                                                        }, null)))))
                .build());
        assertValid(foo, "foo T", b);
        expectedFirstArg.set("A");
        assertValid(foo, "foo", b);
    }

    @Test
    public void singleCommandSingleEnumArg() {
        enum A {a, b}
        final AtomicBoolean rootExecutor = new AtomicBoolean();
        final AtomicBoolean argExecutor = new AtomicBoolean();
        var foo = Graph.merge(Graph.builder(Literal("foo"), createExecutor(rootExecutor))
                .append(ArgumentType.Enum("test", A.class), createExecutor(argExecutor))
                .build());
        assertValid(foo, "foo a", argExecutor);
        assertValid(foo, "foo b", argExecutor);
        assertValid(foo, "foo c", rootExecutor);
        assertValid(foo, "foo", rootExecutor);
    }

    @Test
    public void aliasWithoutArgs() {
        final AtomicBoolean b = new AtomicBoolean();
        var foo = Graph.merge(Graph.builder(Word("").from("foo", "bar"), createExecutor(b))
                .build());
        assertValid(foo, "foo", b);
        assertValid(foo, "bar", b);
        assertUnknown(foo, "test");
    }

    @Test
    public void aliasWithArgs() {
        final AtomicBoolean b = new AtomicBoolean();
        var foo = Graph.merge(Graph.builder(Word("").from("foo", "bar"))
                .append(ArgumentType.Integer("test"), createExecutor(b))
                .build());
        assertValid(foo, "foo 1", b);
        assertValid(foo, "bar 1", b);
        assertSyntaxError(foo, "foo");
        assertSyntaxError(foo, "bar");
    }

    @Test
    public void trailingSpaceUsesFirstMatchingSyntax() {
        final AtomicReference<String> suggestionType = new AtomicReference<>();
        final var sharedArg = Word("shared");

        var command = new Command("prefix");
        command.addSyntax((_, _) -> {}, sharedArg, Word("first").setSuggestionCallback((_, _, suggestion) -> {
            suggestionType.set("first");
            suggestion.addEntry(new SuggestionEntry("first"));
        }));
        command.addSyntax((_, _) -> {}, sharedArg, Word("second").setSuggestionCallback((_, _, suggestion) -> {
            suggestionType.set("second");
            suggestion.addEntry(new SuggestionEntry("second"));
        }));

        final CommandParser.Result result = parseCommand(Graph.merge(Graph.fromCommand(command)), "prefix value ");
        assertInstanceOf(CommandParser.Result.KnownCommand.Invalid.class, result);
        assertNotNull(result.suggestion(new ServerSender()));
        assertEquals("first", suggestionType.get());
    }

    @Test
    public void consecutiveTrailingSpacesSuggestNextArgument() {
        final AtomicReference<String> suggestionInput = new AtomicReference<>();
        var foo = Graph.merge(Graph.builder(Literal("foo"))
                .append(Word("a"), builder -> builder.append(
                        Word("b").setSuggestionCallback((_, _, suggestion) -> suggestionInput.set(suggestion.getInput())),
                        createExecutor(new AtomicBoolean())))
                .build());

        final Suggestion suggestion = parseCommand(foo, "foo  ").suggestion(new ServerSender());
        assertNotNull(suggestion);
        assertEquals("foo  ", suggestion.getInput());
        assertEquals("foo  ", suggestionInput.get());
        assertEquals(0, suggestion.getLength());
    }

    @Test
    public void trailingSpaceTreatsOptionalArgumentAsTyped() {
        final AtomicReference<String> suggestionInput = new AtomicReference<>();

        var command = new Command("opt");
        command.addSyntax((_, _) -> {}, Word("arg").setDefaultValue("default").setSuggestionCallback((_, _, suggestion) ->
                suggestionInput.set(suggestion.getInput())));

        final CommandParser.Result result = parseCommand(Graph.merge(Graph.fromCommand(command)), "opt ");
        // the optional argument has no value yet, so it is left out of the parsed arguments
        assertInstanceOf(CommandParser.Result.KnownCommand.Valid.class, result);
        assertTrue(result.args().stream().noneMatch(arg -> arg.getId().equals("arg")));

        final Suggestion suggestion = result.suggestion(new ServerSender());
        assertNotNull(suggestion);
        assertEquals("opt ", suggestion.getInput());
        assertEquals("opt ", suggestionInput.get());
        assertEquals(0, suggestion.getLength());
    }

    @Test
    public void trailingSpaceSuggestsGreedyArgument() {
        final AtomicReference<String> suggestionInput = new AtomicReference<>();
        var say = Graph.merge(Graph.builder(Literal("say"))
                .append(ArgumentType.StringArray("message").setSuggestionCallback((_, _, suggestion) ->
                        suggestionInput.set(suggestion.getInput())))
                .build());

        final CommandParser.Result result = parseCommand(say, "say ");
        assertInstanceOf(CommandParser.Result.KnownCommand.Invalid.class, result);

        final Suggestion suggestion = result.suggestion(new ServerSender());
        assertNotNull(suggestion);
        assertEquals("say ", suggestion.getInput());
        assertEquals("say ", suggestionInput.get());
    }

    @Test
    public void trailingSpaceKeepsCompletedCommandValid() {
        final AtomicBoolean b = new AtomicBoolean();
        var foo = Graph.merge(Graph.builder(Literal("foo"))
                .append(Word("arg"), createExecutor(b))
                .build());
        assertValid(foo, "foo bar ", b);
    }

    @Test
    public void trailingSpaceSuggestsNextArgument() {
        final AtomicReference<String> suggestionInput = new AtomicReference<>();
        var foo = Graph.merge(Graph.builder(Literal("foo"))
                .append(Word("arg").setSuggestionCallback((_, _, suggestion) ->
                        suggestionInput.set(suggestion.getInput())), createExecutor(new AtomicBoolean()))
                .build());

        final Suggestion suggestion = parseCommand(foo, "foo ").suggestion(new ServerSender());
        assertNotNull(suggestion);
        assertEquals("foo ", suggestion.getInput());
        assertEquals("foo ", suggestionInput.get());
        assertEquals(0, suggestion.getLength());
    }

    @Test
    public void missingArgumentAfterRelativeVec() {
        var foo = Graph.merge(Graph.builder(Literal("foo"))
                .append(ArgumentType.RelativeVec3("pos"),
                        x -> x.append(Word("name"), createExecutor(new AtomicBoolean())))
                .build());
        assertSyntaxError(foo, "foo 1 2 3");
    }

    private static void assertSyntaxError(Graph graph, String input) {
        assertInstanceOf(CommandParser.Result.KnownCommand.Invalid.class, parseCommand(graph, input));
    }

    private static void assertUnknown(Graph graph, String input) {
        assertInstanceOf(CommandParser.Result.UnknownCommand.class, parseCommand(graph, input));
    }

    private static void assertValid(Graph graph, String input, AtomicBoolean executorTest) {
        final CommandParser.Result result = parseCommand(graph, input);
        assertInstanceOf(CommandParser.Result.KnownCommand.Valid.class, result);
        result.executable().execute(null);
        assertTrue(executorTest.get(), "Parser returned valid syntax, but with the wrong executor.");
        executorTest.set(false);
    }

    private static CommandParser.Result parseCommand(Graph graph, String input) {
        return CommandParser.parser().parse(new ServerSender(), graph, input);
    }

    private static Graph.Execution createExecutor(AtomicBoolean atomicBoolean) {
        return new GraphImpl.ExecutionImpl(_ -> true, null, null, (_, _) -> atomicBoolean.set(true), null);
    }
}
