# 外部调研请求

## 调研主题
Paper 1.20+ 服务器如何正确注册 Brigadier 命令节点，使其接受任意参数（greedy string），并覆盖 plugin.yml 自动创建的无参数节点？

## 上下文背景
开发一个 Bukkit/Paper 插件，在 `plugin.yml` 中声明了 `/drcmd` 命令。命令处理器使用传统的 `CommandExecutor` 接口，能正确处理任意参数。

**问题**：客户端输入 `/drcmd all say test` 时，在按回车前就报错：
```
Incorrect argument for command at position 6: drcmd <--[HERE]
```

这是 Minecraft 客户端的 Brigadier 验证错误，说明客户端收到的命令树中 `/drcmd` 没有声明参数。

**已尝试方案**（无效）：
1. 延迟 1 tick 后通过反射获取 `CommandDispatcher`，调用 `addChild()` 添加 greedy string 参数节点
2. 先 `removeIf()` 移除旧节点再 `addChild()`
3. 延迟 20 ticks 并在玩家加入时调用 `player.updateCommands()`

## 相关伪代码
```pseudo
// plugin.yml
commands:
  drcmd:
    description: 跨服命令执行
    usage: "/drcmd [目标] <命令>"

// BukkitDrcmdCommand.java
class BukkitDrcmdCommand implements CommandExecutor, TabCompleter {

    void register(PluginCommand command) {
        command.setExecutor(this);
        command.setTabCompleter(this);

        // 延迟后注册 Brigadier 节点
        scheduler.runTaskLater(() -> {
            registerBrigadierNode("drcmd");  // ← 不确定：这个方法是否正确？
        }, 20L);
    }

    void registerBrigadierNode(String name) {
        // 反射获取 Paper 的 CommandDispatcher
        Object craftServer = Bukkit.getServer();
        Object commandDispatcher = craftServer.getCommandDispatcher();  // ← 不确定：Paper API？
        CommandDispatcher dispatcher = commandDispatcher.getDispatcher();

        // 尝试移除旧节点
        dispatcher.getRoot().getChildren().removeIf(n -> n.getName().equals(name));  // ← 不确定：是否可行？

        // 添加新节点
        LiteralArgumentBuilder root = literal(name)
            .then(argument("args", greedyString()).executes(ctx -> 0))
            .executes(ctx -> 0);

        dispatcher.getRoot().addChild(root.build());  // ← 不确定：为何不生效？

        // 同步给玩家
        for (Player p : Bukkit.getOnlinePlayers()) {
            p.updateCommands();  // ← 不确定：时机是否正确？
        }
    }

    // CommandExecutor 实现正常工作
    boolean onCommand(sender, command, label, args) {
        // 这里能收到完整 args，说明服务端处理没问题
        // 问题在于客户端 Brigadier 校验
        return true;
    }
}
```

## 技术约束
- 技术栈：Java 17, Paper 1.20.4+, Bukkit API
- 运行环境：Windows/Linux 服务器
- 已有限制：
  - 必须使用 `plugin.yml` 声明命令（不能纯 Brigadier）
  - 需要兼容 Paper 和 Spigot
  - 命令格式为 `/drcmd [target] <command...>`，参数数量不固定

## 待澄清问题
1. Paper 1.20+ 中，`plugin.yml` 声明的命令会自动创建什么样的 Brigadier 节点？如何覆盖它？
2. `dispatcher.getRoot().addChild()` 对于已存在的同名节点是什么行为？如何正确替换？
3. 是否有 Paper 官方 API 来注册 Brigadier 命令节点（而非反射）？
4. `player.updateCommands()` 的正确调用时机是什么？
5. 是否有其他方法让客户端接受任意参数而不报错（如禁用客户端验证）？

## 期望输出
1. Paper 1.20+ 正确注册/覆盖 Brigadier 命令节点的完整代码示例
2. 如果有多种方案，请说明优缺点
3. 如果反射方案不可行，请提供替代方案

---

## 调研 Prompt（直接复制给外部 AI）

我正在开发一个 Paper 1.20.4+ 的 Bukkit 插件，遇到 Brigadier 命令注册问题：

【背景】
插件在 `plugin.yml` 中声明了 `/drcmd` 命令，使用传统 `CommandExecutor` 处理。服务端能正确处理任意参数，但客户端在输入 `/drcmd all say test` 时报错：
```
Incorrect argument for command at position 6: drcmd <--[HERE]
```
这是客户端 Brigadier 验证错误，说明客户端的命令树中 `/drcmd` 没有声明参数。

【当前代码逻辑】
```java
// 尝试通过反射注册 Brigadier 节点
void registerBrigadierNode(String name) {
    Object craftServer = Bukkit.getServer();
    Method getCommandDispatcher = craftServer.getClass().getMethod("getCommandDispatcher");
    Object commandDispatcher = getCommandDispatcher.invoke(craftServer);
    Method getDispatcher = commandDispatcher.getClass().getMethod("getDispatcher");
    CommandDispatcher<?> dispatcher = (CommandDispatcher<?>) getDispatcher.invoke(commandDispatcher);

    // 移除旧节点
    dispatcher.getRoot().getChildren().removeIf(n -> n.getName().equals(name));

    // 添加新节点
    LiteralArgumentBuilder<Object> root = LiteralArgumentBuilder.literal(name)
        .then(RequiredArgumentBuilder.argument("args", StringArgumentType.greedyString())
            .executes(ctx -> 0))
        .executes(ctx -> 0);

    dispatcher.getRoot().addChild(root.build());
}
```

【技术环境】
- Paper 1.20.4+
- Java 17
- 必须在 plugin.yml 声明命令
- 需要兼容 Spigot

【具体问题】
1. Paper 1.20+ 中，plugin.yml 声明的命令会自动创建什么样的 Brigadier 节点？如何覆盖它？
2. `dispatcher.getRoot().addChild()` 对于已存在的同名节点是什么行为？如何正确替换？
3. 是否有 Paper 官方 API 来注册 Brigadier 命令（而非反射）？
4. `player.updateCommands()` 的正确调用时机？
5. 有无其他方法让客户端接受任意参数？

【期望回答】
请提供 Paper 1.20+ 正确注册/覆盖 Brigadier 命令节点的完整代码示例。如有多种方案，请说明优缺点和适用场景。
