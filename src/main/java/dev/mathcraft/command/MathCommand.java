package dev.mathcraft.command;

import dev.mathcraft.MathCraftPlugin;
import dev.mathcraft.canvas.CanvasManager;
import dev.mathcraft.canvas.Figure;
import dev.mathcraft.canvas.Recipe;
import dev.mathcraft.expression.Evaluator;
import dev.mathcraft.expression.ExprException;
import dev.mathcraft.expression.Expressions;
import dev.mathcraft.storage.PlayerPrefs;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * MathCommand is the /math tree from both product notes: drawing, quadratic
 * facts, experiments, and block parameter animation. Parsing happens before
 * any world edit. A sender without the matching permission gets one line and
 * the command returns, so a student cannot reload the server config.
 */
public final class MathCommand implements CommandExecutor, TabCompleter {
    private static final List<String> SUBS = List.of(
            "help", "draw", "plot", "surf", "para", "polar", "compare", "clear", "delete", "remove",
            "list", "select", "info", "vertex", "axis", "roots", "delta", "parameter", "param",
            "animate", "experiment", "range", "scale", "mode", "settings", "undo", "redo", "calc",
            "reload", "version");

    private final MathCraftPlugin plugin;

    /** Dispatch against the plugin services created in onEnable. */
    public MathCommand(MathCraftPlugin plugin) {
        this.plugin = plugin;
    }

    /** Route one subcommand. Unknown words print help instead of failing silently. */
    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0 || args[0].equalsIgnoreCase("help")) {
            help(sender);
            return true;
        }
        String sub = args[0].toLowerCase(Locale.ROOT);
        String[] rest = Arrays.copyOfRange(args, 1, args.length);
        try {
            switch (sub) {
                case "draw", "plot" -> draw(sender, rest);
                case "surf" -> surface(sender, rest);
                case "para" -> parametric(sender, rest);
                case "polar" -> polar(sender, rest);
                case "compare" -> compare(sender, rest);
                case "clear" -> clear(sender);
                case "delete", "remove" -> delete(sender, rest);
                case "list" -> list(sender);
                case "select" -> select(sender, rest);
                case "info" -> info(sender);
                case "vertex" -> vertex(sender);
                case "axis" -> axis(sender);
                case "roots" -> roots(sender);
                case "delta" -> delta(sender);
                case "parameter", "param" -> parameter(sender, rest);
                case "animate" -> animate(sender, rest);
                case "experiment" -> experiment(sender, rest);
                case "range" -> range(sender, rest);
                case "scale" -> scale(sender, rest);
                case "mode" -> mode(sender, rest);
                case "settings" -> settings(sender, rest);
                case "undo" -> undo(sender);
                case "redo" -> redo(sender);
                case "calc" -> calc(sender, rest);
                case "reload" -> reload(sender);
                case "version" -> version(sender);
                default -> help(sender);
            }
        } catch (RuntimeException ex) {
            Texts.error(sender, "命令没有完成：" + ex.getMessage());
            plugin.getLogger().warning("Command failed: " + ex.getMessage());
        }
        return true;
    }

    /** Suggest subcommands, then colors, modes, or figure numbers where they fit. */
    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) {
            return prefix(SUBS, args[0]);
        }
        String sub = args[0].toLowerCase(Locale.ROOT);
        String last = args[args.length - 1];
        if (sub.equals("mode") || last.equals("--mode") || isDraw(sub)) {
            List<String> modes = prefix(List.of("block", "particle", "glow", "方块", "粒子", "发光"), last);
            if (!modes.isEmpty()) {
                return modes;
            }
        }
        if (sub.equals("experiment")) {
            return prefix(List.of("parabola", "delta", "translate", "compare"), last);
        }
        if (sub.equals("animate")) {
            return prefix(List.of("stop", "pause", "resume", "speed"), last);
        }
        if (last.equals("--color")) {
            return prefix(List.of("red", "blue", "green", "yellow", "white", "gold", "aqua"), last);
        }
        if (sub.equals("delete") || sub.equals("remove") || sub.equals("select")) {
            List<String> ids = new ArrayList<>();
            ids.add("all");
            if (sender instanceof Player player) {
                for (Figure figure : plugin.canvas().owned(player.getUniqueId())) {
                    ids.add(Integer.toString(figure.number()));
                }
            }
            return prefix(ids, last);
        }
        return List.of();
    }

    private void help(CommandSender sender) {
        Texts.info(sender, "画在你正前方。指令里写 方块 或 粒子 来选择画法");
        Texts.info(sender, "/math draw y=a*x^2 方块");
        Texts.info(sender, "/math draw y=sin(x) 粒子");
        Texts.info(sender, "/math param a -2 2 0.25    播放方块动画");
        Texts.info(sender, "/math parameter a -1       立刻改参数");
        Texts.info(sender, "/math info | vertex | axis | delta | roots");
        Texts.info(sender, "/math compare y=2*x^2      叠到当前坐标系");
        Texts.info(sender, "/math experiment parabola | delta | translate | compare");
        Texts.info(sender, "/math clear | delete <编号> | list | undo");
    }

    private void draw(CommandSender sender, String[] rest) {
        Player player = player(sender, "mathcraft.draw");
        if (player != null) {
            plugin.plots().draw(player, Args.parse(rest));
        }
    }

    private void surface(CommandSender sender, String[] rest) {
        Player player = player(sender, "mathcraft.draw");
        if (player != null) {
            plugin.plots().surface(player, Args.parse(rest));
        }
    }

    private void parametric(CommandSender sender, String[] rest) {
        Player player = player(sender, "mathcraft.draw");
        if (player != null) {
            plugin.plots().parametric(player, Args.parse(rest));
        }
    }

    private void polar(CommandSender sender, String[] rest) {
        Player player = player(sender, "mathcraft.draw");
        if (player != null) {
            plugin.plots().polar(player, Args.parse(rest));
        }
    }

    private void compare(CommandSender sender, String[] rest) {
        Player player = player(sender, "mathcraft.draw");
        if (player != null) {
            plugin.plots().compare(player, Args.parse(rest));
        }
    }

    private void clear(CommandSender sender) {
        Player player = player(sender, "mathcraft.draw");
        if (player != null) {
            plugin.plots().delete(player, "clear");
        }
    }

    private void delete(CommandSender sender, String[] rest) {
        Player player = player(sender, "mathcraft.draw");
        if (player == null) {
            return;
        }
        plugin.plots().delete(player, rest.length == 0 ? "all" : rest[0]);
    }

    private void list(CommandSender sender) {
        Player player = player(sender, "mathcraft.use");
        if (player != null) {
            plugin.plots().list(player);
        }
    }

    private void select(CommandSender sender, String[] rest) {
        Player player = player(sender, "mathcraft.use");
        if (player == null || rest.length == 0) {
            return;
        }
        try {
            int number = Integer.parseInt(rest[0]);
            Figure figure = plugin.canvas().byNumber(number);
            if (figure == null) {
                Texts.error(player, "没有 #" + number);
                return;
            }
            plugin.canvas().select(player.getUniqueId(), number);
            Texts.info(player, "选中 #" + number);
        } catch (NumberFormatException ex) {
            Texts.error(player, "用法：/math select <编号>");
        }
    }

    private void info(CommandSender sender) {
        Player player = player(sender, "mathcraft.use");
        if (player != null) {
            plugin.plots().info(player);
        }
    }

    private void vertex(CommandSender sender) {
        Player player = player(sender, "mathcraft.use");
        if (player != null) {
            plugin.plots().vertex(player);
        }
    }

    private void axis(CommandSender sender) {
        Player player = player(sender, "mathcraft.use");
        if (player != null) {
            plugin.plots().axis(player);
        }
    }

    private void roots(CommandSender sender) {
        Player player = player(sender, "mathcraft.use");
        if (player != null) {
            plugin.plots().roots(player);
        }
    }

    private void delta(CommandSender sender) {
        Player player = player(sender, "mathcraft.use");
        if (player != null) {
            plugin.plots().delta(player);
        }
    }

    private void parameter(CommandSender sender, String[] rest) {
        Player player = player(sender, "mathcraft.animate");
        if (player == null) {
            return;
        }
        if (rest.length == 2) {
            plugin.plots().setParameter(player, rest[0].toLowerCase(Locale.ROOT), Double.parseDouble(rest[1]));
            return;
        }
        if (rest.length == 3 || rest.length == 4) {
            double step = rest.length == 4 ? Double.parseDouble(rest[3]) : Math.abs(Double.parseDouble(rest[2]) - Double.parseDouble(rest[1])) / 16;
            plugin.animation().play(player, rest[0].toLowerCase(Locale.ROOT),
                    Double.parseDouble(rest[1]), Double.parseDouble(rest[2]), step);
            return;
        }
        Texts.error(player, "用法：/math parameter a -1    或    /math param a -2 2 0.25");
    }

    private void animate(CommandSender sender, String[] rest) {
        Player player = player(sender, "mathcraft.animate");
        if (player == null) {
            return;
        }
        String action = rest.length == 0 ? "stop" : rest[0].toLowerCase(Locale.ROOT);
        switch (action) {
            case "stop" -> plugin.animation().stop(player);
            case "pause" -> plugin.animation().pause(player, true);
            case "resume" -> plugin.animation().pause(player, false);
            case "speed" -> {
                if (rest.length < 2) {
                    Texts.error(player, "用法：/math animate speed <0.1-10>");
                    return;
                }
                plugin.animation().speed(player, Double.parseDouble(rest[1]));
            }
            default -> Texts.error(player, "用法：/math animate stop|pause|resume|speed");
        }
    }

    private void experiment(CommandSender sender, String[] rest) {
        Player player = player(sender, "mathcraft.experiment");
        if (player == null) {
            return;
        }
        if (rest.length == 0) {
            Texts.error(player, "用法：/math experiment parabola");
            return;
        }
        plugin.plots().experiment(player, rest[0].toLowerCase(Locale.ROOT));
    }

    private void range(CommandSender sender, String[] rest) {
        Player player = player(sender, "mathcraft.draw");
        if (player == null || rest.length == 0) {
            return;
        }
        plugin.plots().range(player, Double.parseDouble(rest[0]));
    }

    private void scale(CommandSender sender, String[] rest) {
        Player player = player(sender, "mathcraft.draw");
        if (player == null || rest.length == 0) {
            return;
        }
        plugin.plots().scale(player, Double.parseDouble(rest[0]));
    }

    private void mode(CommandSender sender, String[] rest) {
        Player player = player(sender, "mathcraft.draw");
        if (player == null || rest.length == 0) {
            return;
        }
        Recipe.Mode mode = Recipe.Mode.parse(rest[0]);
        if (mode == null) {
            Texts.error(player, "模式：block、particle、glow");
            return;
        }
        plugin.plots().mode(player, mode);
    }

    private void settings(CommandSender sender, String[] rest) {
        Player player = player(sender, "mathcraft.use");
        if (player == null) {
            return;
        }
        PlayerPrefs.Pref pref = plugin.prefs().get(player.getUniqueId());
        if (rest.length < 2) {
            Texts.info(player, "radius/step/scale/speed/color/mode 例如 /math settings mode block");
            return;
        }
        String key = rest[0].toLowerCase(Locale.ROOT);
        String value = rest[1];
        switch (key) {
            case "radius" -> pref.radius = Double.parseDouble(value);
            case "step" -> pref.step = Double.parseDouble(value);
            case "scale" -> pref.scale = Double.parseDouble(value);
            case "speed" -> pref.speed = Double.parseDouble(value);
            case "color" -> {
                pref.color = value;
            }
            case "mode" -> {
                Recipe.Mode mode = Recipe.Mode.parse(value);
                if (mode == null) {
                    Texts.error(player, "模式：block、particle、glow");
                    return;
                }
                pref.mode = mode;
            }
            default -> {
                Texts.error(player, "没有这项设置");
                return;
            }
        }
        plugin.storage().markDirty();
        Texts.info(player, "已保存 " + key + " = " + value);
    }

    private void undo(CommandSender sender) {
        Player player = player(sender, "mathcraft.draw");
        if (player == null) {
            return;
        }
        CanvasManager.Edit edit = plugin.canvas().pollUndo(player.getUniqueId());
        if (edit == null) {
            Texts.info(player, "没有可撤销的操作");
            return;
        }
        invert(edit);
        plugin.canvas().pushRedo(player.getUniqueId(), edit);
        plugin.storage().markDirty();
        Texts.info(player, "已撤销");
    }

    private void redo(CommandSender sender) {
        Player player = player(sender, "mathcraft.draw");
        if (player == null) {
            return;
        }
        CanvasManager.Edit edit = plugin.canvas().pollRedo(player.getUniqueId());
        if (edit == null) {
            Texts.info(player, "没有可重做的操作");
            return;
        }
        replay(edit);
        plugin.canvas().pushUndo(player.getUniqueId(), edit, false);
        plugin.storage().markDirty();
        Texts.info(player, "已重做");
    }

    private void invert(CanvasManager.Edit edit) {
        if (edit instanceof CanvasManager.Edit.Created created) {
            Figure live = plugin.canvas().byId(created.snapshot().id());
            if (live != null) {
                plugin.render().erase(live);
            }
            return;
        }
        restore(((CanvasManager.Edit.Removed) edit).snapshot());
    }

    private void replay(CanvasManager.Edit edit) {
        if (edit instanceof CanvasManager.Edit.Created created) {
            restore(created.snapshot());
            return;
        }
        Figure live = plugin.canvas().byId(((CanvasManager.Edit.Removed) edit).snapshot().id());
        if (live != null) {
            plugin.render().erase(live);
        }
    }

    private void restore(Figure snapshot) {
        Figure copy = snapshot.copy();
        plugin.canvas().add(copy);
        plugin.render().rebuild(copy, copy.recipe().expression);
    }

    private void calc(CommandSender sender, String[] rest) {
        if (!sender.hasPermission("mathcraft.calc") && !sender.hasPermission("mathcraft.admin")) {
            Texts.error(sender, "没有权限");
            return;
        }
        if (rest.length == 0) {
            Texts.error(sender, "用法：/math calc <表达式>");
            return;
        }
        String expression = String.join("", rest);
        try {
            Expressions.Parsed parsed = Expressions.parse(expression, plugin.config().maxExpressionLength());
            if (!parsed.variables().isEmpty()) {
                Texts.error(sender, "计算式里不能留变量 " + parsed.variables());
                return;
            }
            double value = new Evaluator().eval(parsed.node(), Map.of());
            Texts.info(sender, expression + " = " + Evaluator.format(value));
        } catch (ExprException ex) {
            Texts.error(sender, ex);
        }
    }

    private void reload(CommandSender sender) {
        if (!sender.hasPermission("mathcraft.admin")) {
            Texts.error(sender, "需要 mathcraft.admin");
            return;
        }
        plugin.reloadLocalConfig();
        Texts.info(sender, "配置已重载");
    }

    private void version(CommandSender sender) {
        boolean paper = false;
        try {
            Class.forName("io.papermc.paper.ServerBuildInfo");
            paper = true;
        } catch (ClassNotFoundException ignored) {
            paper = sender.getServer().getName().toLowerCase(Locale.ROOT).contains("paper");
        }
        Texts.info(sender, "MathCraft " + plugin.getDescription().getVersion()
                + (paper ? "，Paper API" : "，服务端 " + sender.getServer().getName()));
    }

    private Player player(CommandSender sender, String permission) {
        if (!(sender instanceof Player player)) {
            Texts.error(sender, "这个命令要在游戏里用");
            return null;
        }
        if (!player.hasPermission(permission) && !player.hasPermission("mathcraft.admin")
                && !player.hasPermission("mathcraft.draw") && !permission.equals("mathcraft.use")) {
            Texts.error(player, "没有权限 " + permission);
            return null;
        }
        if (permission.equals("mathcraft.use") && !player.hasPermission("mathcraft.use")
                && !player.hasPermission("mathcraft.draw") && !player.hasPermission("mathcraft.admin")) {
            Texts.error(player, "没有权限");
            return null;
        }
        return player;
    }

    /** Report whether this subcommand draws a figure and can take a mode word. */
    private static boolean isDraw(String sub) {
        return switch (sub) {
            case "draw", "plot", "surf", "para", "polar", "compare" -> true;
            default -> false;
        };
    }

    private static List<String> prefix(List<String> options, String token) {
        String lower = token.toLowerCase(Locale.ROOT);
        List<String> matched = new ArrayList<>();
        for (String option : options) {
            if (option.startsWith(lower)) {
                matched.add(option);
            }
        }
        return matched;
    }
}
