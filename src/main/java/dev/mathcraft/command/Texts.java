package dev.mathcraft.command;

import dev.mathcraft.expression.ExprException;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.command.CommandSender;

import java.util.List;

/**
 * Texts sends short Chinese feedback. User expressions are appended as plain
 * components so a formula containing color codes cannot restyle the chat line.
 */
public final class Texts {
    private Texts() {
    }

    /** Normal status line with the gold Math prefix. */
    public static void info(CommandSender to, String message) {
        to.sendMessage(Component.text("[Math] ", NamedTextColor.GOLD)
                .append(Component.text(message, NamedTextColor.WHITE)));
    }

    /** Error line. Use this when the world must stay unchanged. */
    public static void error(CommandSender to, String message) {
        to.sendMessage(Component.text("[Math] ", NamedTextColor.GOLD)
                .append(Component.text(message, NamedTextColor.RED)));
    }

    /** Show a parse failure: the reason, the source, and a caret when it fits. */
    public static void error(CommandSender to, ExprException exception) {
        List<String> lines = exception.lines();
        for (int i = 0; i < lines.size(); i++) {
            NamedTextColor color = i == 0 ? NamedTextColor.RED : NamedTextColor.GRAY;
            to.sendMessage(Component.text(i == 0 ? "[Math] " : "       ", NamedTextColor.GOLD)
                    .append(Component.text(lines.get(i), color)));
        }
    }
}
