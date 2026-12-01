package com.study.employee;

import com.study.employee.service.EmployeeService;
import com.study.employee.store.EmployeeStore;
import com.study.employee.store.InMemoryStore;
import com.study.employee.store.StoreException;
import com.study.employee.store.TextFileStore;
import com.study.employee.ui.ConsoleMenu;

import java.io.FileDescriptor;
import java.io.FileOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Scanner;

/**
 * 程序入口：只负责「选用哪种存储 → 组装服务 → 启动界面」。
 *
 * <h3>用法</h3>
 * <pre>
 * java -cp target/classes com.study.employee.Main                 # 默认 data/employees.txt
 * java -cp target/classes com.study.employee.Main --memory        # 内存模式，不落盘
 * java -cp target/classes com.study.employee.Main --file D:/x.txt # 指定数据文件
 * </pre>
 *
 * <p><b>为什么存储实现在这里选，而不是在 EmployeeService 里写死？</b>
 * 因为"用哪种存储"是<b>部署/运行时的决策</b>，不是业务规则。
 * 放在入口，测试就能传自己的临时目录，生产也能改路径而不用动代码——
 * 这就是依赖注入的实际收益。
 */
public final class Main {

    /** 默认数据文件（相对当前工作目录）。 */
    private static final String DEFAULT_DATA_FILE = "data/employees.txt";

    public static void main(String[] args) {
        // 显式用 UTF-8 包装标准流，避免 Windows 控制台按 GBK 输出中文乱码。
        // 详见 utf8Stream 的注释。
        PrintStream out = utf8Stream(FileDescriptor.out);
        PrintStream err = utf8Stream(FileDescriptor.err);

        String filePath = DEFAULT_DATA_FILE;
        boolean useMemory = false;

        for (int i = 0; i < args.length; i++) {
            switch (args[i]) {
                case "--memory" -> useMemory = true;
                case "--file" -> {
                    if (i + 1 >= args.length) {
                        err.println("--file 后面要跟文件路径");
                        System.exit(2);
                        return;
                    }
                    filePath = args[++i];
                }
                case "--help", "-h" -> {
                    printUsage(out);
                    return;
                }
                default -> {
                    err.println("未知参数：" + args[i]);
                    printUsage(err);
                    System.exit(2);
                    return;
                }
            }
        }

        EmployeeStore store;
        if (useMemory) {
            store = new InMemoryStore();
            err.println("[启动] 内存模式：退出后数据不保留");
        } else {
            Path path = Paths.get(filePath);
            try {
                store = new TextFileStore(path);
                err.println("[启动] 数据文件：" + path.toAbsolutePath());
            } catch (StoreException e) {
                // 加载失败必须让用户看见，而不是"看起来启动成功但数据全没"
                err.println("[启动失败] " + e.getMessage());
                err.println("请修复数据文件后重试。程序不会自动清空或覆盖它。");
                System.exit(1);
                return;
            }
        }

        EmployeeService service = new EmployeeService(store);
        Scanner scanner = new Scanner(System.in, StandardCharsets.UTF_8);
        new ConsoleMenu(scanner, out, service).run();
    }

    /**
     * 创建一个按 UTF-8 编码输出的 {@link PrintStream}，包装标准输出/错误。
     *
     * <p>⚠️ 踩坑记录（这是一个真实修复，不是多余代码）：
     * <ol>
     *   <li>{@code System.setProperty("stdout.encoding", "UTF-8")} 在 {@code main()}
     *       里<b>无效</b>——{@code System.out}/{@code err} 在 JVM 启动时已按当时的
     *       编码初始化完毕，之后再改属性不会影响它们。</li>
     *   <li>{@code System.err} 完全不受 {@code stdout.encoding} 影响，
     *       它读的是 {@code stderr.encoding}。</li>
     *   <li>即使命令行走 {@code -Dstdout.encoding=UTF-8}，也只解决 stdout，
     *       stderr 在 Windows 下依然是 GBK → 错误提示变乱码。</li>
     * </ol>
     *
     * <p>{@code new PrintStream(stream, autoFlush, charset)} 显式指定字符集，
     * 不依赖任何系统属性。{@code @SuppressWarnings("IO")} 是必要的：
     * 包装 {@link FileDescriptor} 不需要关闭，关闭它会连 stdout 一起关掉。
     */
    private static PrintStream utf8Stream(FileDescriptor fd) {
        return new PrintStream(new FileOutputStream(fd), true, StandardCharsets.UTF_8);
    }

    private static void printUsage(PrintStream out) {
        out.println("""
                员工后台管理系统 V0.2

                用法:
                  java -cp target/classes com.study.employee.Main [选项]

                选项:
                  --memory          使用内存存储（不写文件，退出即丢）
                  --file <路径>     指定数据文件，默认 data/employees.txt
                  --help, -h        显示本帮助

                数据文件格式:
                  一行一条，字段用 | 分隔：  工号|姓名|yyyy-MM-dd
                  以 # 开头的行为注释，空行忽略。
                """);
    }
}