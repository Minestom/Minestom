package net.minestom.server.command;

import net.minestom.server.command.builder.Command;
import net.minestom.server.command.builder.suggestion.SuggestionEntry;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.network.packet.client.play.ClientTabCompletePacket;
import net.minestom.server.network.packet.server.play.TabCompletePacket;
import net.minestom.testing.Env;
import net.minestom.testing.EnvTest;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static net.minestom.server.command.builder.arguments.ArgumentType.Integer;
import static net.minestom.server.command.builder.arguments.ArgumentType.Literal;
import static net.minestom.server.command.builder.arguments.ArgumentType.Word;
import static org.junit.jupiter.api.Assertions.assertEquals;

@EnvTest
public class CommandSuggestionIntegrationTest {

    @Test
    public void suggestion(Env env) {
        var instance = env.createFlatInstance();
        var connection = env.createConnection();
        var player = connection.connect(instance, new Pos(0, 42, 0));

        var command = new Command("test");
        command.addSyntax((_, _) -> {

        }, Literal("arg").setSuggestionCallback((sender, context, suggestion) -> {
            assertEquals(player, sender);
            assertEquals("test", context.getCommandName());
            assertEquals("test arg te", context.getInput());
            suggestion.addEntry(new SuggestionEntry("test1"));
        }));

        env.process().command().register(command);

        var listener = connection.trackIncoming(TabCompletePacket.class);
        player.addPacketToQueue(new ClientTabCompletePacket(3, "test arg te"));
        player.interpretPacketQueue();

        listener.assertSingle(tabCompletePacket -> {
            assertEquals(3, tabCompletePacket.transactionId());
            assertEquals(10, tabCompletePacket.start());
            assertEquals(2, tabCompletePacket.length());
            assertEquals(List.of(new TabCompletePacket.Match("test1", null)), tabCompletePacket.matches());
        });
    }

    @Test
    public void suggestionWithDefaults(Env env) {
        var instance = env.createFlatInstance();
        var connection = env.createConnection();
        var player = connection.connect(instance, new Pos(0, 42, 0));

        var suggestArg = Word("suggestArg").setSuggestionCallback(
                (_, _, suggestion) -> suggestion.addEntry(new SuggestionEntry("suggestion"))
        );
        var defaultArg = Integer("defaultArg").setDefaultValue(123);

        var command = new Command("foo");

        command.addSyntax((_,_)->{}, suggestArg, defaultArg);
        env.process().command().register(command);

        var listener = connection.trackIncoming(TabCompletePacket.class);
        player.addPacketToQueue(new ClientTabCompletePacket(1, "foo 1"));
        player.interpretPacketQueue();

        listener.assertSingle(tabCompletePacket -> assertEquals(List.of(new TabCompletePacket.Match("suggestion", null)), tabCompletePacket.matches()));
    }

    @Test
    public void suggestionWithSubcommand(Env env) {
        var instance = env.createFlatInstance();
        var connection = env.createConnection();
        var player = connection.connect(instance, new Pos(0, 42, 0));

        var command = new Command("foo");

        var subCommand = new Command("bar");

        var wordArg1 = Word("wordArg1").setSuggestionCallback((_, _, suggestion) -> suggestion.addEntry(new SuggestionEntry("suggestionA")));
        var wordArg2 = Word("wordArg2").setSuggestionCallback((_, _, suggestion) -> suggestion.addEntry(new SuggestionEntry("suggestionB")));

        subCommand.addSyntax((_, _) -> {}, wordArg1, wordArg2);

        command.addSyntax((_,_)->{}, Literal("literal"), wordArg2);

        command.addSubcommand(subCommand);

        env.process().command().register(command);

        var listener = connection.trackIncoming(TabCompletePacket.class);
        player.addPacketToQueue(new ClientTabCompletePacket(1, "foo bar "));
        player.interpretPacketQueue();

        listener.assertSingle(tabCompletePacket -> assertEquals(List.of(new TabCompletePacket.Match("suggestionA", null)), tabCompletePacket.matches()));
    }

    @Test
    public void suggestionWithTwoLiterals(Env env) {
        var instance = env.createFlatInstance();
        var connection = env.createConnection();
        var player = connection.connect(instance, new Pos(0, 42, 0));

        var command = new Command("foo");

        var wordArg1 = Word("wordArg1").setSuggestionCallback((_, _, suggestion) -> suggestion.addEntry(new SuggestionEntry("suggestionA")));
        var wordArg2 = Word("wordArg2").setSuggestionCallback((_, _, suggestion) -> suggestion.addEntry(new SuggestionEntry("suggestionB")));

        command.addSyntax((_,_)->{}, Literal("literal1"), wordArg1);

        command.addSyntax((_,_)->{}, Literal("literal2"), wordArg2);

        env.process().command().register(command);

        var listener = connection.trackIncoming(TabCompletePacket.class);
        player.addPacketToQueue(new ClientTabCompletePacket(1, "foo literal2 "));
        player.interpretPacketQueue();

        listener.assertSingle(tabCompletePacket -> assertEquals(List.of(new TabCompletePacket.Match("suggestionB", null)), tabCompletePacket.matches()));
    }

    @Test
    public void suggestionWhenArgumentFailsToParse(Env env) {
        var instance = env.createFlatInstance();
        var connection = env.createConnection();
        var player = connection.connect(instance, new Pos(0, 42, 0));

        var intArg = Integer("intArg").setSuggestionCallback(
                (_, _, suggestion) -> suggestion.addEntry(new SuggestionEntry("42"))
        );

        var command = new Command("foo");
        command.addSyntax((_, _) -> {}, intArg);
        env.process().command().register(command);

        var listener = connection.trackIncoming(TabCompletePacket.class);
        player.addPacketToQueue(new ClientTabCompletePacket(1, "foo "));
        player.interpretPacketQueue();

        listener.assertSingle(tabCompletePacket -> assertEquals(List.of(new TabCompletePacket.Match("42", null)), tabCompletePacket.matches()));
    }

    @Test
    public void suggestionInputEndingWithSpace(Env env) {
        var instance = env.createFlatInstance();
        var connection = env.createConnection();
        var player = connection.connect(instance, new Pos(0, 42, 0));

        var suggestionInput = new AtomicReference<String>();
        var contextInput = new AtomicReference<String>();

        var command = new Command("test");
        command.addSyntax((_, _) -> {}, Word("arg").setSuggestionCallback((_, context, suggestion) -> {
            suggestionInput.set(suggestion.getInput());
            contextInput.set(context.getInput());
            suggestion.addEntry(new SuggestionEntry("value"));
        }));
        env.process().command().register(command);

        var listener = connection.trackIncoming(TabCompletePacket.class);
        player.addPacketToQueue(new ClientTabCompletePacket(1, "/test "));
        player.interpretPacketQueue();

        assertEquals("test ", suggestionInput.get());
        assertEquals("test ", contextInput.get());
        listener.assertSingle(tabCompletePacket -> {
            // the replacement starts after the text the client sent, leading slash included
            assertEquals("/test ".length(), tabCompletePacket.start());
            assertEquals(0, tabCompletePacket.length());
            assertEquals(List.of(new TabCompletePacket.Match("value", null)), tabCompletePacket.matches());
        });
    }

    @Test
    public void suggestionInputForArgumentAfterSpace(Env env) {
        var instance = env.createFlatInstance();
        var connection = env.createConnection();
        var player = connection.connect(instance, new Pos(0, 42, 0));

        var suggestionInput = new AtomicReference<String>();

        var command = new Command("test");
        command.addSyntax((_, _) -> {},
                Word("first").setSuggestionCallback((_, _, suggestion) -> suggestion.addEntry(new SuggestionEntry("wrong"))),
                Word("second").setSuggestionCallback((_, _, suggestion) -> {
                    suggestionInput.set(suggestion.getInput());
                    suggestion.addEntry(new SuggestionEntry("value"));
                }));
        env.process().command().register(command);

        var listener = connection.trackIncoming(TabCompletePacket.class);
        player.addPacketToQueue(new ClientTabCompletePacket(1, "/test typed "));
        player.interpretPacketQueue();

        assertEquals("test typed ", suggestionInput.get());
        listener.assertSingle(tabCompletePacket ->
                assertEquals(List.of(new TabCompletePacket.Match("value", null)), tabCompletePacket.matches()));
    }

    @Test
    public void suggestionInputWithDefaultExecutor(Env env) {
        var instance = env.createFlatInstance();
        var connection = env.createConnection();
        var player = connection.connect(instance, new Pos(0, 42, 0));

        var suggestionInput = new AtomicReference<String>();

        var command = new Command("test");
        command.setDefaultExecutor((_, _) -> {});
        command.addSyntax((_, _) -> {}, Word("arg").setSuggestionCallback((_, _, suggestion) -> {
            suggestionInput.set(suggestion.getInput());
            suggestion.addEntry(new SuggestionEntry("value"));
        }));
        env.process().command().register(command);

        var listener = connection.trackIncoming(TabCompletePacket.class);
        player.addPacketToQueue(new ClientTabCompletePacket(1, "/test "));
        player.interpretPacketQueue();

        assertEquals("test ", suggestionInput.get());
        listener.assertSingle(tabCompletePacket ->
                assertEquals(List.of(new TabCompletePacket.Match("value", null)), tabCompletePacket.matches()));
    }

    @Test
    public void suggestionAfterSpaceWithLiteralSibling(Env env) {
        var instance = env.createFlatInstance();
        var connection = env.createConnection();
        var player = connection.connect(instance, new Pos(0, 42, 0));

        var command = new Command("test");
        command.setDefaultExecutor((_, _) -> {});
        command.addSyntax((_, _) -> {}, Literal("reload"));
        command.addSyntax((_, _) -> {}, Word("name").setSuggestionCallback(
                (_, _, suggestion) -> suggestion.addEntry(new SuggestionEntry("value"))));
        env.process().command().register(command);

        var listener = connection.trackIncoming(TabCompletePacket.class);
        player.addPacketToQueue(new ClientTabCompletePacket(1, "/test "));
        player.interpretPacketQueue();

        listener.assertSingle(tabCompletePacket ->
                assertEquals(List.of(new TabCompletePacket.Match("value", null)), tabCompletePacket.matches()));
    }

    @Test
    public void suggestionNotLeakedFromUnrelatedSyntax(Env env) {
        var instance = env.createFlatInstance();
        var connection = env.createConnection();
        var player = connection.connect(instance, new Pos(0, 42, 0));

        var intArg = Integer("intArg").setSuggestionCallback(
                (_, _, suggestion) -> suggestion.addEntry(new SuggestionEntry("42"))
        );
        var wordArg = Word("wordArg");
        var secondIntArg = Integer("secondIntArg");

        var command = new Command("foo");
        command.addSyntax((_, _) -> {}, intArg);
        command.addSyntax((_, _) -> {}, wordArg, secondIntArg);
        env.process().command().register(command);

        var listener = connection.trackIncoming(TabCompletePacket.class);
        player.addPacketToQueue(new ClientTabCompletePacket(1, "foo text nope"));
        player.interpretPacketQueue();

        // "nope" fails to parse as secondIntArg, which has no suggestion callback of its
        // own. It must not inherit the "42" suggestion attached to the unrelated intArg
        // from the other syntax.
        listener.assertEmpty();
    }
}
