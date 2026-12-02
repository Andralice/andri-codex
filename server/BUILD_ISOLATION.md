# Andri 构建隔离

服务器上的 Android 构建必须通过受管入口进入独立的用户 systemd 资源组。多个对话及 Git 工作树共用一个文件锁；等待中的构建只运行轻量 Python 进程，获得锁后才启动 JVM。

## 当前策略

- `andri-build.slice` 汇总所有构建的内存：3 GiB 开始回收/节流，4 GiB 硬上限，最多 512 个线程/进程。
- 构建资源组独立于 `codex-mobile.service`；构建超限不会触发聊天服务的 `OOMPolicy=stop`。
- 单个构建强制使用 `--no-daemon --max-workers=1`，Gradle 堆 768 MiB、元空间 512 MiB、JVM 可见处理器数 2，Kotlin 在 Gradle 进程内编译。
- 每个构建结束后退出单次 Gradle daemon，避免多个闲置 daemon 长期占用内存。
- 构建子组配置的 swap 上限为 1 GiB；这不会创建 swap。本次没有在主机上启用 swap。
- 用户 manager 的 linger 已开启，使隔离入口在 SSH 登出后与机器重启后仍可使用。

## 入口及拦截

受管主机中，项目 `gradlew` 会调用 `~/.local/bin/andri-build`，然后由 `server/build_runner.py` 通过 `systemd-run --user --scope` 启动独立 worker。worker 在资源组内持有构建锁，直到 Gradle 返回。聊天进程退出不应使仍在构建的 worker 提前释放锁。

配置位于 `~/.config/andri-build/config.json`；它只包含仓库公共 Git 目录和锁文件位置，没有凭据。锁位于主工作树的 `codex/build-runtime/gradle.lock`，不要删除正在被持有的锁文件，否则会产生另一把锁。

主工作树和现有有效的 Git 工作树已经安装入口。全局 `~/.gradle/init.d/andri-build-guard.init.gradle` 还会检查实际 cgroup，阻止这个仓库在聊天服务内直接构建。

未来从旧提交创建的工作树可能没有入口 hook。这时直接使用：

```sh
~/.local/bin/andri-build /path/to/worktree/gradlew :app:compileDebugKotlin --console=plain
```

不要设置 `ANDRI_BUILD_ISOLATED=1` 来绕过入口；init 脚本仍会检查真实 cgroup。`--max-workers=1` 只限制一次 Gradle 调用，不能替代跨进程锁。

## 运维

用户 manager 连接需要：

```sh
export XDG_RUNTIME_DIR=/run/user/$(id -u)
export DBUS_SESSION_BUS_ADDRESS=unix:path=$XDG_RUNTIME_DIR/bus
systemctl --user show andri-build.slice -p MemoryHigh -p MemoryMax -p MemorySwapMax -p TasksMax
systemctl --user list-units 'andri-build*'
```

修改策略时同步更新源码 `server/andri-build.slice` 和用户 unit 文件，并执行用户 manager 的 `daemon-reload`；正在运行的资源组需要显式应用新预算或在全部构建完成后重新创建。不要重启聊天后端来更新构建限制。

网关恢复修复只需要重启 `codex-thread-gateway.service`，不需要重启 `codex-mobile.service`。手机连接会重新建立；不重放发送请求，也不自动回答问题。

回滚须先确认没有正在运行或等待的构建，再移除全局 guard、恢复 wrapper 备份，最后移除构建 launcher、用户 slice 和配置。本次安装备份位于项目 `codex/long-term-repair/backups/`。不要在构建持锁期间更换锁路径或删除锁文件。

这项保护针对 Gradle/Android 构建。直接启动的其他高内存工具仍需要自己的资源预算。
