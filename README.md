# MathCraft

MathCraft 是 Paper 1.21 插件。在游戏里输入表达式，图像会竖在你视线正前方，默认用方块搭出来。改参数时方块逐帧拆掉再放上，能看见抛物线开口、平移和交点在变。

## 环境

- 服务端：Paper 1.21（按 Paper API `1.21.8` 编译）
- Java：21
- 构建：Maven。用 IntelliJ IDEA 自带的 Maven 即可

## 构建

用 IDEA 打开本目录，导入 `pom.xml`（View → Tool Windows → Maven），JDK 选 21。

命令行：

```bash
mvn test
mvn package
```

产物是 `target/MathCraft-1.0.0.jar`。本机没有独立安装 Maven 时，用 IDEA 自带的：


把 jar 放进服务器的 `plugins/`，重启。配置在 `plugins/MathCraft/config.yml`，改完执行 `/math reload`。

## 图像位置

玩家是参照点。图像摆在水平视线的正前方，俯仰角不参与取景。距离和缩放会缩到整块图都落在视野里，底边不低于脚。对称窗口的原点在正前方。

`--origin x,y,z` 可以改成固定世界坐标。

## 快速开始

```text
/math draw y=a*x^2
/math param a -2 2 0.25
/math experiment parabola
/math delta
/math clear
```

`/math param a -2 2 0.25` 把参数 `a` 从 -2 走到 2，步长 0.25，每一帧改一次方块。两个参数是立刻赋值：`/math parameter a -1`。

如果当前图是粒子模式，参数动画会先把它改成方块再播。

## 命令

命令是 `/math`，别名 `/mathcraft`。

| 命令 | 作用 |
| --- | --- |
| `/math draw y=sin(x) 方块` | 画曲线。`粒子` 改用粒子，`plot` 与 `draw` 相同 |
| `/math surf z=x^2+y^2` | 画曲面。未指定模式时曲面用粒子 |
| `/math polar r=2*sin(3*theta)` | 极坐标，画在竖板上 |
| `/math para cos(t) sin(t) -t 0:6.28` | 参数曲线。两个分量是竖板，三个分量是空间曲线 |
| `/math compare y=2*x^2` | 叠到当前坐标系。没有选中图时新开一块板 |
| `/math experiment parabola` | 课堂实验，见下表 |
| `/math param a -2 2 0.25` | 方块动画。两个数则立刻赋值 |
| `/math animate stop` | `stop`、`pause`、`resume`、`speed <0.1-10>` |
| `/math info` | 当前图是直线还是二次函数，以及顶点、对称轴、判别式 |
| `/math vertex` / `axis` / `delta` / `roots` | 单独看一项。`roots` 同时打开交点标记 |
| `/math range 6` | 改窗口半径并重新摆到面前。没有选中图时记成个人默认 |
| `/math scale 2` | 期望的每单位方块数，仍会缩到能看全。范围 0.25 到 4 |
| `/math mode block` | `block`、`particle`、`glow` |
| `/math settings mode block` | 个人默认：`radius`、`step`、`scale`、`speed`、`color`、`mode` |
| `/math list` / `select <编号>` | 列出或选中自己的图 |
| `/math clear` | 清除自己的图，方块还原 |
| `/math delete <编号>` | 删一张。管理员 `/math delete all` 清全服 |
| `/math undo` / `redo` | 撤销或重做创建和删除，不记录动画的每一帧 |
| `/math calc 2^3^2` | 算不含变量的式子 |
| `/math reload` | 重载配置，需要 `mathcraft.admin` |
| `/math version` | 插件版本 |

画图可以加这些选项：

```text
/math draw y=x^2 方块
/math draw y=sin(x) 粒子
/math draw y=x^2 -r 6 --step 0.25 --color blue --mode block --scale 1.5
/math draw y=sin(x) --fill -3.14:3.14 --grid --flat
/math draw y=x^2 --origin 0,80,0
```

`方块`、`粒子`、`发光` 可以写在表达式前面或后面，也可以写成 `block`、`particle`、`glow`，或者 `--mode block`。没写时用你的个人设置，再没有就用配置里的 `default-mode`（默认方块）。曲面没写模式时用粒子。坐标轴和刻度始终是方块。

`--axes` 画坐标轴（曲线默认就有）。`--grid` 画完整整数网格，默认只有坐标轴和刻度。`--bare` 不要坐标轴。`--flat` 把曲线放在水平面上。颜色可以写染料名、中文（红、蓝、绿、黄、白、黑、青、紫、橙、粉、金）、`#RRGGBB` 或 `r,g,b`。自定义颜色的方块会落到最接近的染料上。

参数名是 `a`、`b`、`c`、`d`、`h`、`k`。未赋值时 `a=1`、`d=1`，其余为 0。

### 实验

| 名称 | 内容 |
| --- | --- |
| `parabola` / `抛物线` | `y=a*x^2+b*x+c`，然后自动播放 `a` 从 -2 到 2 |
| `delta` / `判别式` | 同一条抛物线，先把 `c` 设成 1（没有交点），再试 `/math parameter c -1` |
| `translate` / `平移` | `y=a*(x-h)^2+k`，自动播放 `h` 从 -3 到 3 |
| `compare` / `对比` | 在同一块板上画 `y=x^2`、`y=2*x^2`、`y=0.5*x^2` |

## 表达式

长度上限默认 200。解析失败只在聊天里指出出错位置，不会改世界。

- `y=2x+3`、`y=x^2-3x+2` 这类定义只计算等号右边。
- `x^2+y^2=25` 当作左右两边的差。
- `-2^2` 是 `-4`。`2^3^2` 是 `512`。`**` 和 `^` 一样。
- 并列相乘：`3x`、`ax^2`、`2sin(x)`。
- 常数：`pi`、`e`、`tau`，也可以写 `π`、`τ`。`θ` 和 `theta` 是同一个变量。
- 函数：`sin` `cos` `tan` `asin` `acos` `atan` `sqrt` `abs` `ln` `log` `exp` `floor` `ceil` `round` `sign` `min` `max` `mod`。`log(x)` 是常用对数，`log(x,底)` 换底。`atan(y,x)` 是 `atan2`。

## 配置

`config.yml` 里常用的几项：

| 项 | 默认 | 含义 |
| --- | --- | --- |
| `performance` | `medium` | `low` / `medium` / `high`，决定每 tick 放多少方块、采样上限、曲线和曲面数量 |
| `default-mode` | `block` | 新曲线的默认显示 |
| `block-animation-ticks` | `4` | 方块动画两帧之间的 tick |
| `persist-figures` | `true` | 重启后按保存的原始方块恢复图像 |
| `board-protect` | `true` | 非管理员不能破坏或放置已被图像占用的方块 |
| `default-radius` | `8` | 默认窗口半径 |
| `default-step` | `0.25` | 采样步长。方块模式不会小于 0.2 |
| `undo-history` | `20` | 每人撤销条数 |
| `view.max-distance` | `48` | 图像最远不超过这么多格 |

`profiles.<档位>.blocks-per-tick` 是每 tick 能改的方块数。动画进行时，渲染队列忙完才会进入下一帧。

## 权限

学生默认拥有 `mathcraft.use`、`draw`、`plot`、`experiment`、`annotate`、`animate`、`calc`。`mathcraft.board` 和 `mathcraft.admin` 默认只给 OP。

`/math clear` 只清自己的图。`/math delete all` 只有 `mathcraft.admin` 会清全服，其他人仍然只清自己的。

## 还原

每张图记住自己盖住的原始方块。删除、清除、撤销都会放回去。两张图叠在同一格时，先记住的那一块原方块不会被后一张图覆盖；后一张删掉后露出前一张，前一张再删掉才回到地面。

`persist-figures: true` 时，关闭服务器只拆掉文字展示，方块留在原地，下次启动按存档里的原始方块重建。设成 `false` 时，关闭和启动都会把方块还原，并删掉存档。
