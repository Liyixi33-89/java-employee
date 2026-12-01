package com.study.employee.store;

import com.study.employee.domain.Employee;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 文本文件实现：一行一条记录，{@code 工号|姓名|入职日期}。
 *
 * <h3>生命周期</h3>
 * <pre>
 * 构造 → load() 一次性读入内存 → 之后所有读操作走内存
 * 每次 put/remove → 立即 writeAll() 写回文件
 * </pre>
 *
 * <p>为什么"读一次、常驻内存、写全量"而不是每次读文件？
 * 因为数据量在教学项目里是几十条，全量重写简单可靠。
 * 真实系统会换成数据库——这正是 V0.3 要做的。
 *
 * <h3>⚠️ 这一层的能力边界（务必如实理解）</h3>
 * <table border="1">
 *   <caption>有 / 没有</caption>
 *   <tr><th>有</th><td>进程正常退出后重启，数据还在；中文按 UTF-8 正确读写</td></tr>
 *   <tr><th>没有</th><td>事务、并发控制、崩溃恢复、断电保护（write+fsync 之外）</td></tr>
 *   <tr><th>没有</th><td>多进程同时读写同一文件（后写的会覆盖前写的）</td></tr>
 * </table>
 * <b>这是单进程教学存储，不是数据库。</b>
 *
 * <h3>两个防"静默损坏"的设计</h3>
 * <ol>
 *   <li><b>先写临时文件再原子替换</b>：写失败时原文件完好，不会被截断成空文件。</li>
 *   <li><b>读取失败直接抛异常</b>：不"跳过坏行继续跑"，否则用户以为数据还在，
 *       实际已经丢了一部分。</li>
 * </ol>
 */
public class TextFileStore implements EmployeeStore {

    private static final String HEADER = "# employee-admin data file (UTF-8, 一行一条: 工号|姓名|入职日期)";

    private final Path file;
    private final Map<String, Employee> data = new LinkedHashMap<>();

    /**
     * @param file 数据文件路径；父目录不存在会自动创建
     * @throws StoreException 读取或初始化失败
     */
    public TextFileStore(Path file) {
        this.file = file.toAbsolutePath().normalize();
        load();
    }

    public Path getFile() {
        return file;
    }

    // ==================== EmployeeStore 实现 ====================

    /**
     * 存入并立即落盘。
     *
     * <p><b>顺序很重要：先校验、再改内存、最后写文件。</b>
     *
     * <p>⚠️ 这里踩过一个真实的 bug：初版写成 {@code data.put(...)} 然后 {@code writeAll()}。
     * 当姓名含分隔符时，{@code encode} 在写文件阶段才失败——
     * 此时<b>内存已经被污染</b>（脏数据进了 data），而文件仍是空的。
     * 结果是：内存与文件不一致；用户重试同一工号会被误报"工号已存在"；
     * 列表里能看到一条根本没存进文件的记录。
     *
     * <p>修复分两步：
     * <ol>
     *   <li><b>前置校验</b>：先调 {@code encode} 试编码，失败就直接抛，不碰任何状态</li>
     *   <li><b>失败回滚</b>：即使 writeAll 因磁盘问题失败，也把内存恢复成原样，
     *       保证"内存与文件永远描述同一个状态"</li>
     * </ol>
     */
    @Override
    public void put(String employeeNo, Employee employee) {
        // ① 前置校验：编码不通过就不应该走到修改状态这一步
        EmployeeLineFormat.encode(employee);

        // ② 改内存，记住原值以便回滚
        Employee previous = data.put(employeeNo, employee);

        // ③ 写文件；失败则回滚内存，避免"内存有、文件无"
        try {
            writeAll();
        } catch (StoreException e) {
            restore(employeeNo, previous);
            throw e;
        }
    }

    /** 把某个键恢复成调用前的状态（不存在则删除）。 */
    private void restore(String employeeNo, Employee previous) {
        if (previous == null) {
            data.remove(employeeNo);
        } else {
            data.put(employeeNo, previous);
        }
    }

    @Override
    public Employee get(String employeeNo) {
        return data.get(employeeNo);
    }

    @Override
    public boolean containsKey(String employeeNo) {
        return data.containsKey(employeeNo);
    }

    @Override
    public Employee remove(String employeeNo) {
        Employee removed = data.remove(employeeNo);
        if (removed == null) {
            return null;
        }
        try {
            writeAll();
        } catch (StoreException e) {
            // 写失败则把记录放回去，保持内存与文件一致
            data.put(employeeNo, removed);
            throw e;
        }
        return removed;
    }

    @Override
    public List<Employee> findAll() {
        return new ArrayList<>(data.values());
    }

    @Override
    public int size() {
        return data.size();
    }

    // ==================== 读写实现 ====================

    /**
     * 启动时读取。
     *
     * <p>三种情况的处理：
     * <table border="1">
     *   <caption>load 的分支</caption>
     *   <tr><th>文件状态</th><th>行为</th><th>理由</th></tr>
     *   <tr><td>不存在</td><td>创建父目录 + 空文件（只含头注释），数据为空</td>
     *       <td>首次运行是正常情况，不该报错</td></tr>
     *   <tr><td>存在但为空</td><td>数据为空，不报错</td><td>空文件是合法状态</td></tr>
     *   <tr><td>存在且有内容但有一行坏了</td><td><b>抛异常，不加载任何数据</b></td>
     *       <td>静默跳过坏行 = 让用户以为数据完好，实际已经丢了。宁可失败也不静默</td></tr>
     * </table>
     *
     * @throws StoreException 读取失败或存在损坏/重复记录
     */
    private void load() {
        if (!Files.exists(file)) {
            createEmptyFile();
            return;
        }
        if (!Files.isReadable(file)) {
            throw new StoreException("数据文件不可读：" + file);
        }

        List<String> lines;
        try {
            lines = Files.readAllLines(file, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new StoreException("读取数据文件失败：" + file + "（" + e.getMessage() + "）", e);
        }

        Map<String, Employee> loaded = new LinkedHashMap<>();
        for (int i = 0; i < lines.size(); i++) {
            String line = lines.get(i);
            if (EmployeeLineFormat.isSkippable(line)) {
                continue;
            }
            int lineNo = i + 1;
            Employee employee = EmployeeLineFormat.decode(line, lineNo);

            // 重复工号：文件被人手工改坏，或并发写入冲突
            if (loaded.containsKey(employee.getEmployeeNo())) {
                throw new StoreException(
                        "第 " + lineNo + " 行工号重复：" + employee.getEmployeeNo()
                                + "（同一工号在第 " + findFirstLineOf(lines, employee.getEmployeeNo()) + " 行已出现）");
            }
            loaded.put(employee.getEmployeeNo(), employee);
        }
        data.clear();
        data.putAll(loaded);
    }

    /** 定位某个工号首次出现的行号，仅用于错误提示。 */
    private int findFirstLineOf(List<String> lines, String employeeNo) {
        for (int i = 0; i < lines.size(); i++) {
            String line = lines.get(i);
            if (EmployeeLineFormat.isSkippable(line)) {
                continue;
            }
            if (line.startsWith(employeeNo + EmployeeLineFormat.SEPARATOR)) {
                return i + 1;
            }
        }
        return -1;
    }

    /**
     * 全量写回。
     *
     * <p><b>关键：先写临时文件，再用它替换原文件。</b>
     * 直接覆盖原文件的风险是——写到一半断电/磁盘满，原文件已经被截断，
     * 旧数据和新数据都没了。用临时文件 + 原子移动，要么是完整的旧内容，
     * 要么是完整的新内容，不会出现"半截文件"。
     *
     * <p>注意：这只是"减少损坏概率"，不是数据库级事务。
     * 真正的原子性/持久性需要 {@code fsync} + 日志，超出本阶段范围。
     *
     * @throws StoreException 写入失败（此时原文件未被改动）
     */
    private void writeAll() {
        List<String> lines = new ArrayList<>();
        lines.add(HEADER);
        for (Employee employee : data.values()) {
            lines.add(EmployeeLineFormat.encode(employee));
        }

        Path tmp = null;
        try {
            Path parent = file.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            tmp = Files.createTempFile(parent, "employees-", ".tmp");
            Files.write(tmp, lines, StandardCharsets.UTF_8);
            // 原子替换：同一文件系统内 rename 是原子操作
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            tmp = null;
        } catch (IOException e) {
            throw new StoreException("保存数据失败：" + file + "（" + e.getMessage() + "）。原文件未被修改。", e);
        } finally {
            if (tmp != null) {
                try {
                    Files.deleteIfExists(tmp);
                } catch (IOException ignored) {
                    // 清理失败不影响主流程，但也不该静默——这里只在调试时需要看
                }
            }
        }
    }

    /** 文件缺失时创建空数据文件（含头注释），保证后续写入有目标目录。 */
    private void createEmptyFile() {
        try {
            Path parent = file.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Files.write(file, List.of(HEADER), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new StoreException("创建数据文件失败：" + file + "（" + e.getMessage() + "）", e);
        }
    }
}