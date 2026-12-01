package dev.mathcraft.plot;

import dev.mathcraft.MathCraftPlugin;
import dev.mathcraft.canvas.CanvasManager;
import dev.mathcraft.canvas.Figure;
import dev.mathcraft.canvas.Recipe;
import dev.mathcraft.command.Args;
import dev.mathcraft.command.Texts;
import dev.mathcraft.expression.Evaluator;
import dev.mathcraft.expression.ExprException;
import dev.mathcraft.expression.Expressions;
import dev.mathcraft.expression.Node;
import dev.mathcraft.function.Analysis;
import dev.mathcraft.function.Quadratic;
import dev.mathcraft.geom.Sample;
import dev.mathcraft.geom.Sampler;
import dev.mathcraft.geom.Vec3;
import dev.mathcraft.geom.ViewFrame;
import dev.mathcraft.render.Colors;
import dev.mathcraft.storage.PlayerPrefs;
import org.bukkit.Location;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.DoubleBinaryOperator;
import java.util.function.DoubleUnaryOperator;

/**
 * PlotService parses a command into a recipe, samples it off the server thread,
 * then places the result on the horizontal ray in front of the player's eyes.
 * The whole math window is scaled so every corner stays inside the view and
 * above the feet. Block-mode curves keep that pose while a parameter animation
 * only replaces blocks. A parse error returns before any reservation is turned
 * into a figure, so the world is not touched.
 */
public final class PlotService {
    private static final Set<String> PARAMS = Set.of("a", "b", "c", "d", "h", "k");
    private static final String[] COMPARE_COLORS = {"red", "blue", "gold", "lime", "aqua", "purple"};

    private final MathCraftPlugin plugin;
    private final Evaluator evaluator = new Evaluator();

    /** Bind the plugin. Scheduler and config are read later, not during construction. */
    public PlotService(MathCraftPlugin plugin) {
        this.plugin = plugin;
    }

    /** Draw y=f(x) on a vertical board in front of the player. */
    public void draw(Player player, Args args) {
        drawKind(player, args, Recipe.Kind.CURVE, null);
    }

    /** Draw z=f(x,y) as a volume whose height is the math z axis. */
    public void surface(Player player, Args args) {
        Recipe recipe = recipe(player, args, Recipe.Kind.SURFACE);
        if (recipe == null) {
            return;
        }
        recipe.wall = false;
        recipe.mode = args.option("mode") == null ? Recipe.Mode.PARTICLE : recipe.mode;
        recipe.windowMinX = -recipe.radius;
        recipe.windowMaxX = recipe.radius;
        recipe.windowMinY = -recipe.radius;
        recipe.windowMaxY = recipe.radius;
        submit(player, recipe, true, null);
    }

    /** Draw a polar curve r(theta) on the vertical board. */
    public void polar(Player player, Args args) {
        Recipe recipe = recipe(player, args, Recipe.Kind.POLAR);
        if (recipe == null) {
            return;
        }
        recipe.wall = true;
        submit(player, recipe, false, null);
    }

    /**
     * Draw a parametric curve. Each component is its own token, because joining
     * them would turn cos(t) sin(t) into a product.
     */
    public void parametric(Player player, Args args) {
        if (args.parts().size() < 2) {
            Texts.error(player, "用法：/math para <x(t)> <y(t)> [z(t)] [-t 起:止]");
            return;
        }
        Recipe recipe = recipe(player, args, Recipe.Kind.PARAMETRIC);
        if (recipe == null) {
            return;
        }
        recipe.expression = args.parts().get(0);
        recipe.second = args.parts().get(1);
        recipe.third = args.parts().size() > 2 ? args.parts().get(2) : "";
        recipe.wall = recipe.third.isBlank();
        String span = args.option("t");
        if (span != null && span.contains(":")) {
            String[] ends = span.split(":");
            recipe.tMin = Double.parseDouble(ends[0]);
            recipe.tMax = Double.parseDouble(ends[1]);
        }
        submit(player, recipe, false, null);
    }

    /** Add another curve on the selected figure's board, or start a new board. */
    public void compare(Player player, Args args) {
        Figure base = plugin.canvas().selected(player.getUniqueId());
        if (base == null) {
            draw(player, args);
            return;
        }
        Recipe recipe = recipe(player, args, Recipe.Kind.CURVE);
        if (recipe == null) {
            return;
        }
        recipe.axes = false;
        recipe.grid = false;
        int index = plugin.canvas().owned(player.getUniqueId()).size();
        applyColor(recipe, COMPARE_COLORS[index % COMPARE_COLORS.length]);
        submit(player, recipe, false, () -> {
            Figure created = plugin.canvas().selected(player.getUniqueId());
            Figure still = plugin.canvas().byId(base.id());
            if (created != null && still != null && created != still) {
                created.copyPose(still);
                String info = resample(created);
                plugin.render().retarget(created, info, true);
            }
        });
    }

    /**
     * Set one parameter and rebuild blocks immediately. Every owned figure that
     * actually uses the letter is updated, so a comparison stays consistent.
     */
    public void setParameter(Player player, String name, double value) {
        List<Figure> targets = using(player, name);
        if (targets.isEmpty()) {
            Texts.error(player, "没有包含参数 " + name + " 的图像。先 /math draw y=a*x^2");
            return;
        }
        for (Figure figure : targets) {
            figure.params().put(name, value);
            String info = resample(figure);
            plugin.render().retarget(figure, info, true);
        }
        Texts.info(player, "参数 " + name + " = " + Evaluator.format(value) + "，方块已更新");
        plugin.storage().markDirty();
    }

    /** Owned figures whose expression reads this parameter letter. */
    public List<Figure> using(Player player, String name) {
        List<Figure> list = new ArrayList<>();
        for (Figure figure : plugin.canvas().owned(player.getUniqueId())) {
            if (uses(figure, name)) {
                list.add(figure);
            }
        }
        return list;
    }

    /** Chat the closed form, or say the curve is not a line or parabola. */
    public void info(Player player) {
        Figure figure = needSelected(player);
        if (figure == null) {
            return;
        }
        for (String line : describe(figure).split("\n")) {
            Texts.info(player, line);
        }
    }

    /** Chat and mark the vertex when the selected curve is quadratic. */
    public void vertex(Player player) {
        Figure figure = needSelected(player);
        if (figure == null) {
            return;
        }
        Quadratic quadratic = quadratic(figure);
        if (quadratic == null) {
            Texts.error(player, "当前图像不是二次函数");
            return;
        }
        figure.recipe().markVertex = true;
        plugin.render().retarget(figure, resample(figure), true);
        Texts.info(player, "顶点 (" + Evaluator.format(quadratic.axis()) + ", " + Evaluator.format(quadratic.vertexY()) + ")");
    }

    /** Chat the axis of symmetry and keep the vertex marker on the board. */
    public void axis(Player player) {
        Figure figure = needSelected(player);
        if (figure == null) {
            return;
        }
        Quadratic quadratic = quadratic(figure);
        if (quadratic == null) {
            Texts.error(player, "当前图像不是二次函数");
            return;
        }
        Texts.info(player, "对称轴 x = " + Evaluator.format(quadratic.axis()));
    }

    /** Chat the discriminant and how many x-intercepts that implies. */
    public void delta(Player player) {
        Figure figure = needSelected(player);
        if (figure == null) {
            return;
        }
        Quadratic quadratic = quadratic(figure);
        if (quadratic == null) {
            Texts.error(player, "当前图像不是二次函数，没有判别式");
            return;
        }
        figure.recipe().markRoots = true;
        plugin.render().retarget(figure, resample(figure), true);
        int count = quadratic.rootCount();
        String word = count == 2 ? "两个交点" : count == 1 ? "一个交点（相切）" : "没有交点";
        Texts.info(player, "Δ = " + Evaluator.format(quadratic.discriminant()) + "，" + word);
    }

    /** Turn root markers on and report each real root. */
    public void roots(Player player) {
        delta(player);
    }

    /**
     * Start a classroom scene in front of the player and, for the parabola and
     * translation labs, immediately play it as a block animation.
     */
    public void experiment(Player player, String name) {
        switch (name) {
            case "parabola", "抛物线" -> lab(player, "y=a*x^2+b*x+c", true, () ->
                    plugin.animation().play(player, "a", -2, 2, 0.25));
            case "delta", "判别式" -> lab(player, "y=a*x^2+b*x+c", true, () -> {
                Figure figure = plugin.canvas().selected(player.getUniqueId());
                if (figure != null) {
                    figure.params().put("c", 1.0);
                    plugin.render().retarget(figure, resample(figure), true);
                }
                Texts.info(player, "现在 Δ < 0，没有交点。试 /math parameter c -1");
            });
            case "translate", "平移" -> lab(player, "y=a*(x-h)^2+k", true, () ->
                    plugin.animation().play(player, "h", -3, 3, 0.25));
            case "compare", "对比" -> compareLab(player);
            default -> Texts.error(player, "实验：parabola、delta、translate、compare");
        }
    }

    /** Change the selected board's domain and place it in front of the player again. */
    public void range(Player player, double radius) {
        Figure figure = needSelected(player);
        if (figure == null) {
            plugin.prefs().get(player.getUniqueId()).radius = radius;
            Texts.info(player, "之后的图像半径为 " + Evaluator.format(radius));
            return;
        }
        figure.recipe().radius = radius;
        figure.recipe().windowMinX = -radius;
        figure.recipe().windowMaxX = radius;
        reframe(player, figure);
    }

    /** Set the preferred blocks-per-unit scale and reframe the selected board so it still fits. */
    public void scale(Player player, double scale) {
        double clamped = Math.max(0.25, Math.min(4, scale));
        plugin.prefs().get(player.getUniqueId()).scale = clamped;
        Figure figure = plugin.canvas().selected(player.getUniqueId());
        if (figure == null) {
            Texts.info(player, "之后的比例最多 " + Evaluator.format(clamped) + " 格/单位");
            return;
        }
        figure.recipe().maxScale = clamped;
        reframe(player, figure);
    }

    /** Switch the selected curve between block and particle rendering and rebuild it in place. */
    public void mode(Player player, Recipe.Mode mode) {
        Figure figure = needSelected(player);
        if (figure == null) {
            return;
        }
        figure.recipe().mode = mode;
        plugin.render().retarget(figure, resample(figure), true);
        Texts.info(player, mode == Recipe.Mode.PARTICLE ? "这条曲线改为粒子" : "这条曲线改为方块，可以用 /math param 播放方块动画");
    }

    /**
     * Resample a live figure inside its frozen window and return the hologram
     * text. Called on the server thread by parameter changes and block animation.
     * Returns the previous expression text when the expression no longer parses.
     */
    public String resample(Figure figure) {
        try {
            Sampler.Cloud cloud = sampleCloud(figure.recipe(), figure.params());
            figure.samples(compose(figure, cloud.samples(), figure.minX(), figure.maxX(), figure.minY(), figure.maxY()));
            return describe(figure);
        } catch (ExprException ex) {
            return figure.recipe().expression;
        }
    }

    /** Delete one id, the caller's figures, or every figure when an admin says all. */
    public void delete(Player player, String which) {
        List<Figure> targets = new ArrayList<>();
        if (which.equals("all") || which.equals("clear")) {
            boolean global = which.equals("all") && player.hasPermission("mathcraft.admin");
            targets.addAll(global ? plugin.canvas().all() : plugin.canvas().owned(player.getUniqueId()));
        } else {
            try {
                Figure figure = plugin.canvas().byNumber(Integer.parseInt(which));
                if (figure == null) {
                    Texts.error(player, "没有 #" + which);
                    return;
                }
                if (!figure.owner().equals(player.getUniqueId()) && !player.hasPermission("mathcraft.admin")) {
                    Texts.error(player, "这不是你的图像");
                    return;
                }
                targets.add(figure);
            } catch (NumberFormatException ex) {
                Texts.error(player, "用法：/math delete <编号|all>");
                return;
            }
        }
        for (Figure figure : targets) {
            plugin.canvas().pushRemove(figure);
            plugin.render().erase(figure);
        }
        plugin.storage().markDirty();
        Texts.info(player, "已清除 " + targets.size() + " 个图像，方块已还原");
    }

    public void list(Player player) {
        List<Figure> owned = plugin.canvas().owned(player.getUniqueId());
        if (owned.isEmpty()) {
            Texts.info(player, "你还没有图像");
            return;
        }
        for (Figure figure : owned) {
            Texts.info(player, "#" + figure.number() + " " + figure.recipe().mode.name().toLowerCase(Locale.ROOT)
                    + " " + figure.recipe().expression);
        }
    }

    private void lab(Player player, String expression, boolean roots, Runnable after) {
        Recipe recipe = new Recipe();
        recipe.kind = Recipe.Kind.CURVE;
        recipe.expression = expression;
        recipe.radius = 4;
        recipe.step = 0.25;
        recipe.mode = Recipe.Mode.BLOCK;
        recipe.axes = true;
        recipe.markRoots = roots;
        recipe.markVertex = true;
        recipe.maxScale = preferredScale(player);
        recipe.windowMinX = -4.0;
        recipe.windowMaxX = 4.0;
        recipe.windowMinY = -8.0;
        recipe.windowMaxY = 8.0;
        applyColor(recipe, "red");
        submit(player, recipe, false, after);
    }

    private void compareLab(Player player) {
        if (!plugin.canvas().tryReserve(player.getUniqueId(), false, plugin.config().maxCurves(), plugin.config().maxSurfaces())) {
            Texts.error(player, "曲线数量到上限了");
            return;
        }
        Look look = capture(player);
        UUID owner = player.getUniqueId();
        plugin.getServer().getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                String[] exprs = {"y=x^2", "y=2*x^2", "y=0.5*x^2"};
                List<List<Sample>> clouds = new ArrayList<>();
                for (String expr : exprs) {
                    Recipe recipe = bare(expr);
                    clouds.add(sampleCloud(recipe, seed()).samples());
                }
                plugin.getServer().getScheduler().runTask(plugin, () -> {
                    plugin.canvas().cancelReserve(owner, false);
                    if (!player.isOnline()) {
                        return;
                    }
                    Figure first = null;
                    for (int i = 0; i < exprs.length; i++) {
                        if (i > 0 && !plugin.canvas().tryReserve(owner, false, plugin.config().maxCurves(), plugin.config().maxSurfaces())) {
                            break;
                        }
                        if (i > 0) {
                            plugin.canvas().cancelReserve(owner, false);
                        }
                        Recipe recipe = bare(exprs[i]);
                        applyColor(recipe, COMPARE_COLORS[i]);
                        recipe.axes = i == 0;
                        Figure figure = plugin.canvas().create(owner, player.getName(), recipe);
                        figure.params().putAll(seed());
                        if (first == null) {
                            finishFigure(player, look, figure, clouds.get(i), true, true);
                            first = figure;
                        } else {
                            figure.copyPose(first);
                            figure.samples(compose(figure, clouds.get(i), first.minX(), first.maxX(), first.minY(), first.maxY()));
                            plugin.canvas().add(figure);
                            plugin.render().show(figure, describe(figure), true);
                            plugin.canvas().pushCreate(figure);
                        }
                    }
                    Texts.info(player, "三条抛物线叠在同一块坐标系上，开口不同");
                });
            } catch (ExprException ex) {
                plugin.getServer().getScheduler().runTask(plugin, () -> {
                    plugin.canvas().cancelReserve(owner, false);
                    Texts.error(player, ex);
                });
            }
        });
    }

    private static Recipe bare(String expression) {
        Recipe recipe = new Recipe();
        recipe.expression = expression;
        recipe.radius = 4;
        recipe.step = 0.25;
        recipe.mode = Recipe.Mode.BLOCK;
        recipe.windowMinX = -4.0;
        recipe.windowMaxX = 4.0;
        recipe.windowMinY = -8.0;
        recipe.windowMaxY = 8.0;
        recipe.maxScale = 2;
        return recipe;
    }

    private void drawKind(Player player, Args args, Recipe.Kind kind, Runnable after) {
        Recipe recipe = recipe(player, args, kind);
        if (recipe == null) {
            return;
        }
        submit(player, recipe, false, after);
    }

    private void submit(Player player, Recipe recipe, boolean surface, Runnable after) {
        if (!plugin.canvas().tryReserve(player.getUniqueId(), surface, plugin.config().maxCurves(), plugin.config().maxSurfaces())) {
            Texts.error(player, surface ? "曲面数量到上限了" : "曲线数量到上限了");
            return;
        }
        Look look = capture(player);
        UUID owner = player.getUniqueId();
        Map<String, Double> params = seed();
        plugin.getServer().getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                Sampler.Cloud cloud = sampleCloud(recipe, params);
                plugin.getServer().getScheduler().runTask(plugin, () -> {
                    plugin.canvas().cancelReserve(owner, surface);
                    if (!plugin.isEnabled() || !player.isOnline()) {
                        return;
                    }
                    if (cloud.samples().isEmpty()) {
                        Texts.error(player, "没有可绘制的点");
                        return;
                    }
                    Figure figure = plugin.canvas().create(owner, player.getName(), recipe);
                    figure.params().putAll(params);
                    finishFigure(player, look, figure, cloud.samples(), true, true);
                    if (!cloud.note().isBlank()) {
                        Texts.info(player, cloud.note());
                    }
                    if (after != null) {
                        after.run();
                    }
                });
            } catch (ExprException ex) {
                plugin.getServer().getScheduler().runTask(plugin, () -> {
                    plugin.canvas().cancelReserve(owner, surface);
                    if (player.isOnline()) {
                        Texts.error(player, ex);
                    }
                });
            } catch (RuntimeException ex) {
                plugin.getServer().getScheduler().runTask(plugin, () -> plugin.canvas().cancelReserve(owner, surface));
                plugin.getLogger().warning("Sampling failed: " + ex.getMessage());
            }
        });
    }

    private void finishFigure(Player player, Look look, Figure figure, List<Sample> raw, boolean register, boolean announce) {
        double[] window = window(figure.recipe(), raw);
        boolean wall = figure.recipe().wall && !figure.recipe().flat;
        place(figure, look, window, wall, raw);
        figure.samples(compose(figure, raw, window[0], window[1], window[2], window[3]));
        if (register) {
            plugin.canvas().add(figure);
            plugin.canvas().pushCreate(figure);
        }
        plugin.render().show(figure, describe(figure), true);
        plugin.storage().markDirty();
        if (!announce) {
            return;
        }
        double dist = Math.hypot(figure.originX() - look.eyeX(), figure.originZ() - look.eyeZ());
        String scale = String.format(Locale.ROOT, "%.2f 格 = 1 单位", figure.scale());
        Texts.info(player, "已绘制 #" + figure.number() + "  " + figure.recipe().expression);
        Texts.info(player, String.format(Locale.ROOT, "位置：正前方 %.1f 格，%s", dist, scale));
    }

    private void reframe(Player player, Figure figure) {
        try {
            Sampler.Cloud cloud = sampleCloud(figure.recipe(), figure.params());
            finishFigure(player, capture(player), figure, cloud.samples(), false, true);
        } catch (ExprException ex) {
            Texts.error(player, ex);
        }
    }

    private void place(Figure figure, Look look, double[] window, boolean wall, List<Sample> raw) {
        double maxScale = figure.recipe().maxScale <= 0 ? 2 : figure.recipe().maxScale;
        if (figure.recipe().originX != null && figure.recipe().originY != null && figure.recipe().originZ != null) {
            Vec3 forward = Vec3.fromYaw(look.yaw());
            Vec3 right = forward.cross(Vec3.UP).normalize();
            Vec3 yAxis = wall ? Vec3.UP : forward;
            Vec3 zAxis = wall ? forward : Vec3.UP;
            figure.place(look.world(), figure.recipe().originX, figure.recipe().originY, figure.recipe().originZ,
                    right, yAxis, zAxis, Math.min(maxScale, 2), window[0], window[1], window[2], window[3]);
            return;
        }
        if (wall) {
            ViewFrame.RelativePose pose = ViewFrame.wall(window[0], window[1], window[2], window[3],
                    look.eyeHeight(), plugin.config().view(), maxScale);
            ViewFrame.Placed placed = ViewFrame.placeWall(look.eyeX(), look.eyeY(), look.eyeZ(), look.yaw(), pose);
            figure.place(look.world(), placed.x(), placed.y(), placed.z(), placed.axisX(), placed.axisY(), placed.axisZ(),
                    placed.scale(), window[0], window[1], window[2], window[3]);
            return;
        }
        double minZ = 0;
        double maxZ = 0;
        boolean any = false;
        for (Sample sample : raw) {
            if (sample.role() != Sample.Role.CURVE || !Double.isFinite(sample.z())) {
                continue;
            }
            minZ = any ? Math.min(minZ, sample.z()) : sample.z();
            maxZ = any ? Math.max(maxZ, sample.z()) : sample.z();
            any = true;
        }
        ViewFrame.RelativePose pose = ViewFrame.space(window[0], window[1], window[2], window[3], minZ, maxZ,
                look.eyeHeight(), plugin.config().view(), maxScale);
        ViewFrame.Placed placed = ViewFrame.placeSpace(look.eyeX(), look.eyeY(), look.eyeZ(), look.yaw(), pose);
        figure.place(look.world(), placed.x(), placed.y(), placed.z(), placed.axisX(), placed.axisY(), placed.axisZ(),
                placed.scale(), window[0], window[1], window[2], window[3]);
        figure.verticalRange(minZ, maxZ);
    }

    private List<Sample> compose(Figure figure, List<Sample> raw, double minX, double maxX, double minY, double maxY) {
        List<Sample> samples = new ArrayList<>();
        for (Sample sample : raw) {
            if (sample.role() == Sample.Role.CURVE || sample.role() == Sample.Role.FILL || sample.role() == Sample.Role.TANGENT) {
                if (sample.x() >= minX - 0.2 && sample.x() <= maxX + 0.2
                        && sample.y() >= minY - 0.2 && sample.y() <= maxY + 0.2) {
                    samples.add(sample);
                }
            }
        }
        if (figure.recipe().axes) {
            samples.addAll(Sampler.coordinates(minX, maxX, minY, maxY, figure.recipe().grid));
        }
        DoubleUnaryOperator fn = curveFunction(figure);
        if (fn != null) {
            Analysis.Report report = Analysis.of(fn);
            Quadratic quadratic = report.quadratic();
            if (quadratic != null && figure.recipe().markVertex) {
                double x = quadratic.axis();
                double y = quadratic.vertexY();
                if (x >= minX && x <= maxX && y >= minY && y <= maxY) {
                    samples.add(Sample.of(x, y, 0, Sample.Role.VERTEX));
                }
            }
            if (quadratic != null && figure.recipe().markRoots) {
                addRoot(samples, quadratic.smallerRoot(), minX, maxX);
                if (quadratic.rootCount() == 2) {
                    addRoot(samples, quadratic.largerRoot(), minX, maxX);
                }
            }
        }
        return samples;
    }

    private static void addRoot(List<Sample> samples, Double root, double minX, double maxX) {
        if (root != null && root >= minX && root <= maxX) {
            samples.add(Sample.of(root, 0, 0, Sample.Role.MARKER));
        }
    }

    private Sampler.Cloud sampleCloud(Recipe recipe, Map<String, Double> env) throws ExprException {
        int max = plugin.config().maxSamples();
        if (recipe.kind == Recipe.Kind.CURVE) {
            Node node = compile(recipe.expression, "y", Set.of("x"));
            Map<String, Double> local = new HashMap<>(env);
            DoubleUnaryOperator fn = x -> {
                local.put("x", x);
                return evaluator.eval(node, local);
            };
            return Sampler.curve(fn, recipe.radius, recipe.step, max, false, false, recipe.fillFrom, recipe.fillTo);
        }
        if (recipe.kind == Recipe.Kind.POLAR) {
            Node node = compile(recipe.expression, "r", Set.of("theta", "t"));
            Map<String, Double> local = new HashMap<>(env);
            DoubleUnaryOperator fn = theta -> {
                local.put("theta", theta);
                local.put("t", theta);
                return evaluator.eval(node, local);
            };
            return Sampler.polar(fn, Math.max(recipe.step, 0.05), max, false, false);
        }
        if (recipe.kind == Recipe.Kind.PARAMETRIC) {
            Node xNode = compile(recipe.expression, null, Set.of("t"));
            Node yNode = compile(recipe.second, null, Set.of("t"));
            Node zNode = recipe.third == null || recipe.third.isBlank() ? null : compile(recipe.third, null, Set.of("t"));
            Map<String, Double> local = new HashMap<>(env);
            DoubleUnaryOperator xFn = t -> {
                local.put("t", t);
                return evaluator.eval(xNode, local);
            };
            DoubleUnaryOperator yFn = t -> {
                local.put("t", t);
                return evaluator.eval(yNode, local);
            };
            DoubleUnaryOperator zFn = zNode == null ? null : t -> {
                local.put("t", t);
                return evaluator.eval(zNode, local);
            };
            return Sampler.parametric(xFn, yFn, zFn, recipe.tMin, recipe.tMax, Math.max(recipe.step, 0.05), max, false, false);
        }
        if (recipe.kind == Recipe.Kind.SURFACE) {
            Node node = compile(recipe.expression, "z", Set.of("x", "y"));
            Map<String, Double> local = new HashMap<>(env);
            DoubleBinaryOperator fn = (x, y) -> {
                local.put("x", x);
                local.put("y", y);
                return evaluator.eval(node, local);
            };
            return Sampler.surface(fn, recipe.radius, recipe.step, max, false, false);
        }
        throw new ExprException(recipe.expression, 0, "这种图像还不能采样");
    }

    private Node compile(String expression, String expected, Set<String> axes) throws ExprException {
        Expressions.Parsed parsed = Expressions.parse(expression, plugin.config().maxExpressionLength());
        if (expected != null && parsed.definedAs() != null && !parsed.definedAs().equals(expected)) {
            throw new ExprException(expression, 0, "这里应写成 " + expected + "=...");
        }
        if (parsed.implicit()) {
            throw new ExprException(expression, 0, "这是方程，不是函数。隐函数请用 /math implicit");
        }
        for (String variable : parsed.variables()) {
            if (!axes.contains(variable) && !PARAMS.contains(variable)) {
                throw new ExprException(expression, 0, "不能使用变量 " + variable);
            }
        }
        return parsed.node();
    }

    private DoubleUnaryOperator curveFunction(Figure figure) {
        if (figure.recipe().kind != Recipe.Kind.CURVE) {
            return null;
        }
        try {
            Node node = compile(figure.recipe().expression, "y", Set.of("x"));
            Map<String, Double> local = new HashMap<>(figure.params());
            return x -> {
                local.put("x", x);
                return evaluator.eval(node, local);
            };
        } catch (ExprException ex) {
            return null;
        }
    }

    private String describe(Figure figure) {
        DoubleUnaryOperator fn = curveFunction(figure);
        if (fn == null) {
            return figure.recipe().expression;
        }
        Analysis.Report report = Analysis.of(fn);
        if (report.shape() == Analysis.Shape.OTHER) {
            return figure.recipe().expression;
        }
        return report.text();
    }

    private Quadratic quadratic(Figure figure) {
        DoubleUnaryOperator fn = curveFunction(figure);
        if (fn == null) {
            return null;
        }
        return Analysis.of(fn).quadratic();
    }

    private boolean uses(Figure figure, String name) {
        try {
            return Expressions.parse(figure.recipe().expression, plugin.config().maxExpressionLength()).variables().contains(name);
        } catch (ExprException ex) {
            return false;
        }
    }

    private Recipe recipe(Player player, Args args, Recipe.Kind kind) {
        if (args.expression().isBlank()) {
            Texts.error(player, "缺少表达式，例如 /math draw y=x^2");
            return null;
        }
        Recipe recipe = new Recipe();
        recipe.kind = kind;
        recipe.expression = args.expression();
        recipe.radius = value(args.decimal("r"), pref(player).radius, plugin.config().defaultRadius(), 1, 32);
        recipe.step = value(args.decimal("step"), pref(player).step, plugin.config().defaultStep(), 0.05, 2);
        recipe.maxScale = value(args.decimal("scale"), pref(player).scale, 2, 0.25, 4);
        recipe.axes = !args.flag("bare");
        recipe.grid = args.flag("grid");
        recipe.flat = args.flag("flat");
        recipe.wall = kind == Recipe.Kind.CURVE && !recipe.flat;
        if (args.flag("fill")) {
            recipe.fillFrom = -recipe.radius;
            recipe.fillTo = recipe.radius;
            String interval = args.option("fill");
            if (interval != null && interval.contains(":")) {
                try {
                    String[] parts = interval.split(":");
                    recipe.fillFrom = Double.parseDouble(parts[0]);
                    recipe.fillTo = Double.parseDouble(parts[1]);
                } catch (RuntimeException ex) {
                    Texts.error(player, "填充区间写成 a:b，例如 --fill -2:2");
                    return null;
                }
            }
        }
        String color = args.option("color");
        if (color == null) {
            color = pref(player).color != null ? pref(player).color : plugin.config().defaultColor();
        }
        try {
            applyColor(recipe, color);
        } catch (IllegalArgumentException ex) {
            Texts.error(player, ex.getMessage());
            return null;
        }
        Recipe.Mode mode = Recipe.Mode.parse(args.option("mode"));
        if (mode == null) {
            mode = pref(player).mode != null ? pref(player).mode : plugin.config().defaultMode();
        }
        recipe.mode = mode;
        if (mode != Recipe.Mode.PARTICLE) {
            recipe.step = Math.max(recipe.step, 0.2);
        }
        String origin = args.option("origin");
        if (origin != null) {
            String[] parts = origin.split(",");
            if (parts.length != 3) {
                Texts.error(player, "原点格式是 x,y,z");
                return null;
            }
            try {
                recipe.originX = Double.parseDouble(parts[0]);
                recipe.originY = Double.parseDouble(parts[1]);
                recipe.originZ = Double.parseDouble(parts[2]);
            } catch (NumberFormatException ex) {
                Texts.error(player, "原点格式是 x,y,z");
                return null;
            }
        }
        if (recipe.windowMinX == null) {
            recipe.windowMinX = null;
        }
        return recipe;
    }

    private void applyColor(Recipe recipe, String name) {
        Colors.Swatch swatch = Colors.parse(name);
        recipe.colorName = swatch.name();
        recipe.rgb = swatch.rgb();
    }

    private PlayerPrefs.Pref pref(Player player) {
        return plugin.prefs().get(player.getUniqueId());
    }

    private double preferredScale(Player player) {
        Double scale = pref(player).scale;
        return scale == null ? 2 : scale;
    }

    private static double value(Double option, Double pref, double fallback, double min, double max) {
        double raw = option != null ? option : pref != null ? pref : fallback;
        return Math.max(min, Math.min(max, raw));
    }

    private static Map<String, Double> seed() {
        Map<String, Double> env = new HashMap<>();
        env.put("a", 1.0);
        env.put("b", 0.0);
        env.put("c", 0.0);
        env.put("d", 1.0);
        env.put("h", 0.0);
        env.put("k", 0.0);
        return env;
    }

    private double[] window(Recipe recipe, List<Sample> samples) {
        if (recipe.windowMinX != null && recipe.windowMaxX != null && recipe.windowMinY != null && recipe.windowMaxY != null) {
            return new double[]{recipe.windowMinX, recipe.windowMaxX, recipe.windowMinY, recipe.windowMaxY};
        }
        double minY = 0;
        double maxY = 0;
        for (Sample sample : samples) {
            if (sample.role() != Sample.Role.CURVE || !Double.isFinite(sample.y())) {
                continue;
            }
            double y = Math.max(-recipe.radius * 4, Math.min(recipe.radius * 4, sample.y()));
            minY = Math.min(minY, y);
            maxY = Math.max(maxY, y);
        }
        double pad = Math.max(0.6, (maxY - minY) * 0.12);
        minY = Math.min(0, minY) - pad;
        maxY = Math.max(0, maxY) + pad;
        return new double[]{-recipe.radius, recipe.radius, minY, maxY};
    }

    private Figure needSelected(Player player) {
        Figure figure = plugin.canvas().selected(player.getUniqueId());
        if (figure == null) {
            Texts.error(player, "先绘制一条曲线，或 /math select <编号>");
        }
        return figure;
    }

    private static Look capture(Player player) {
        Location eye = player.getEyeLocation();
        return new Look(eye.getWorld().getName(), eye.getX(), eye.getY(), eye.getZ(), player.getEyeHeight(), eye.getYaw());
    }

    private record Look(String world, double eyeX, double eyeY, double eyeZ, double eyeHeight, float yaw) {
    }
}
