package cn.drcomo.crosscommand.proxy.command.subcommand;

import cn.drcomo.crosscommand.proxy.config.ProxyConfig;
import cn.drcomo.crosscommand.proxy.lang.LangManager;
import cn.drcomo.crosscommand.proxy.security.RateLimiter;
import com.velocitypowered.api.command.CommandSource;
import org.jetbrains.annotations.NotNull;

import java.util.List;

/**
 * Reload 子命令处理器。
 * <p>
 * 处理 /drcmd reload 命令，用于热重载配置。
 * </p>
 *
 * @author Drcomo
 * @since 1.0.0
 */
public class ReloadSubCommand {

    private static final String PERMISSION = "drcomo.crosscommand.reload";

    private final ProxyConfig config;
    private final LangManager lang;
    private final RateLimiter rateLimiter;

    /**
     * 创建 Reload 子命令处理器。
     *
     * @param config      配置管理器
     * @param lang        语言管理器
     * @param rateLimiter 频率限制器
     */
    public ReloadSubCommand(@NotNull ProxyConfig config,
                            @NotNull LangManager lang,
                            @NotNull RateLimiter rateLimiter) {
        this.config = config;
        this.lang = lang;
        this.rateLimiter = rateLimiter;
    }

    /**
     * 执行命令。
     *
     * @param source 命令源
     * @param args   参数（不包含 "reload"）
     */
    public void execute(@NotNull CommandSource source, @NotNull String[] args) {
        // 权限检查
        if (!source.hasPermission(PERMISSION)) {
            source.sendMessage(lang.getWithPrefix("no_permission"));
            return;
        }

        // 重新加载配置
        boolean success = config.reload();

        if (success) {
            // 重新加载语言文件
            lang.load("zh_CN");

            // 重新加载频率限制器
            rateLimiter.reload();

            source.sendMessage(lang.getWithPrefix("reload_success"));
        } else {
            source.sendMessage(lang.getWithPrefix("reload_failed"));
        }
    }

    /**
     * 提供 Tab 补全。
     *
     * @param source 命令源
     * @param args   当前参数
     * @return 补全列表
     */
    @NotNull
    public List<String> suggest(@NotNull CommandSource source, @NotNull String[] args) {
        return List.of();
    }
}
