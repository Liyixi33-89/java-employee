package com.study.employee.ui;

import com.study.employee.domain.BusinessException;
import com.study.employee.domain.Employee;
import com.study.employee.service.EmployeeService;
import com.study.employee.store.StoreException;

import java.io.PrintStream;
import java.util.List;
import java.util.Optional;
import java.util.Scanner;

/**
 * 控制台菜单：读取选择、分发到业务分支、把异常翻译成用户能懂的提示。
 *
 * <p>职责：<b>只做交互</b>。不含校验规则（在 service），不碰存储（在 store）。
 *
 * <p>V0.2 新增：区分两类异常给用户
 * <ul>
 *   <li>{@link BusinessException} → "新增失败：工号已存在…"（用户输入问题，可重试）</li>
 *   <li>{@link StoreException} → "保存失败：文件不可写…"（环境问题，需人工介入）</li>
 * </ul>
 * 两者都不吞掉，都给出原因——这是路线 T04 的要求。
 */
public class ConsoleMenu {

    private static final String LINE = "----------------------------------------";
    private static final String DELETE_CONFIRM_WORD = "DELETE";

    private final Scanner scanner;
    private final PrintStream out;
    private final EmployeeService service;

    private boolean running = true;

    public ConsoleMenu(Scanner scanner, PrintStream out, EmployeeService service) {
        this.scanner = scanner;
        this.out = out;
        this.service = service;
    }

    /** 菜单主循环：直到用户选择退出，或输入流结束（EOF）。 */
    public void run() {
        out.println("=== 员工后台管理系统 ===");
        while (running) {
            printMenu();
            String input = readLine("请选择操作: ");
            if (input == null) {
                out.println();
                out.println("输入流已结束，程序退出。");
                break;
            }
            dispatch(normalize(input));
        }
        out.println("已退出，再见。");
    }

    private void printMenu() {
        out.println(LINE);
        out.println(" 1. 新增员工");
        out.println(" 2. 员工列表");
        out.println(" 3. 查询员工");
        out.println(" 4. 修改员工");
        out.println(" 5. 删除员工");
        out.println(" 6. 按姓名搜索");
        out.println(" 7. 按工号排序");
        out.println(" 8. 按入职日期排序");
        out.println(" 9. 按姓名排序");
        out.println(" 0. 退出");
        out.println(LINE);
    }

    private void dispatch(String choice) {
        switch (choice) {
            case "1" -> handleCreate();
            case "2" -> handleList();
            case "3" -> handleFind();
            case "4" -> handleUpdate();
            case "5" -> handleDelete();
            case "6" -> handleSearch();
            case "7" -> handleSortedByNo();
            case "8" -> handleSortedByHireDate();
            case "9" -> handleSortedByName();
            case "0" -> running = false;
            case "" -> out.println("输入为空，请输入 0-9 之间的数字。");
            default -> out.println("无效选项：\"" + choice + "\"，请输入 0-9 之间的数字。");
        }
    }

    // ==================== 各功能分支 ====================

    private void handleCreate() {
        String employeeNo = readLine("工号: ");
        if (employeeNo == null) {
            return;
        }
        String name = readLine("姓名: ");
        if (name == null) {
            return;
        }
        String hireDate = readLine("入职日期 yyyy-MM-dd（直接回车默认今天）: ");
        if (hireDate == null) {
            return;
        }
        try {
            String no = normalize(employeeNo);
            String employeeName = normalize(name);
            String dateText = normalize(hireDate);

            Employee created = dateText.isEmpty()
                    ? service.create(no, employeeName)
                    : service.create(no, employeeName, dateText);
            out.println("新增成功：" + created);
        } catch (BusinessException e) {
            out.println("新增失败：" + e.getMessage());
        } catch (StoreException e) {
            out.println("保存失败：" + e.getMessage());
            out.println("（数据未写入文件，请检查磁盘空间与文件权限后重试）");
        }
    }

    private void handleList() {
        printEmployees(service.findAll(), "当前没有员工记录。");
    }

    private void handleSortedByNo() {
        printEmployees(service.findAllSortedByNo(), "当前没有员工记录。");
    }

    private void handleSortedByHireDate() {
        printEmployees(service.findAllSortedByHireDate(), "当前没有员工记录。");
    }

    private void handleSortedByName() {
        printEmployees(service.findAllSortedByName(), "当前没有员工记录。");
    }

    /** 列表输出统一走这里，避免四处各写一遍 printf。 */
    private void printEmployees(List<Employee> employees, String emptyHint) {
        if (employees.isEmpty()) {
            out.println(emptyHint);
            return;
        }
        out.println("共 " + employees.size() + " 条：");
        int index = 1;
        for (Employee employee : employees) {
            out.printf("%d. %s%n", index++, employee);
        }
    }

    private void handleFind() {
        String no = readLine("要查询的工号: ");
        if (no == null) {
            return;
        }
        String employeeNo = normalize(no);
        Optional<Employee> found = service.findByNo(employeeNo);
        if (found.isPresent()) {
            out.println("查询结果：" + found.get());
        } else {
            out.println("未找到工号为 \"" + employeeNo + "\" 的员工。");
        }
    }

    /**
     * 修改员工：只改姓名，工号作为唯一标识不可变。
     *
     * <p>直接回车保留原姓名，这样只想看看记录的用户不会误清空数据。
     */
    private void handleUpdate() {
        String no = readLine("要修改的工号: ");
        if (no == null) {
            return;
        }
        String employeeNo = normalize(no);

        Employee existing;
        try {
            existing = service.requireExisting(employeeNo);
        } catch (BusinessException e) {
            out.println("修改失败：" + e.getMessage());
            return;
        }
        out.println("当前记录：" + existing);

        String name = readLine("新姓名（直接回车保持不变）: ");
        if (name == null) {
            return;
        }
        String newName = normalize(name);
        if (newName.isEmpty()) {
            out.println("已取消修改，记录保持不变。");
            return;
        }
        try {
            Employee updated = service.updateName(employeeNo, newName);
            out.println("修改成功：" + updated);
        } catch (BusinessException e) {
            out.println("修改失败：" + e.getMessage());
        } catch (StoreException e) {
            out.println("保存失败：" + e.getMessage());
            out.println("（内存中的记录已改变，但未写入文件，重启后会丢失这次修改）");
        }
    }

    /**
     * 删除员工。需要二次确认，避免误删；
     * 确认词必须完整输入 DELETE 才算数，其余输入一律视为取消。
     */
    private void handleDelete() {
        String no = readLine("要删除的工号: ");
        if (no == null) {
            return;
        }
        String employeeNo = normalize(no);

        Employee existing;
        try {
            existing = service.requireExisting(employeeNo);
        } catch (BusinessException e) {
            out.println("删除失败：" + e.getMessage());
            return;
        }
        out.println("即将删除：" + existing);

        String confirm = readLine("确认删除请输入 " + DELETE_CONFIRM_WORD + "（其他任意输入取消）: ");
        if (confirm == null) {
            return;
        }
        if (!DELETE_CONFIRM_WORD.equals(normalize(confirm))) {
            out.println("已取消删除，记录保持不变。");
            return;
        }
        try {
            Employee removed = service.delete(employeeNo);
            out.println("删除成功：" + removed);
        } catch (BusinessException e) {
            out.println("删除失败：" + e.getMessage());
        } catch (StoreException e) {
            out.println("保存失败：" + e.getMessage());
        }
    }

    /** 按姓名关键词搜索：与"查询"区分，这是模糊匹配多条。 */
    private void handleSearch() {
        String keyword = readLine("姓名关键词: ");
        if (keyword == null) {
            return;
        }
        String trimmed = normalize(keyword);
        if (trimmed.isEmpty()) {
            out.println("搜索关键词不能为空。");
            return;
        }
        List<Employee> matched = service.searchByName(trimmed);
        if (matched.isEmpty()) {
            out.println("没有姓名包含 \"" + trimmed + "\" 的员工。");
            return;
        }
        out.println("匹配 " + matched.size() + " 条：");
        int index = 1;
        for (Employee employee : matched) {
            out.printf("%d. %s%n", index++, employee);
        }
    }

    // ==================== 输入工具 ====================

    /**
     * 归一化输入：去掉首尾空白，并剔除可能被粘贴进来的 BOM / 零宽字符。
     *
     * <p>从网页/文件复制内容时，首字符可能是 U+FEFF，会让人看着"输入了 1"
     * 却被告知非法。统一在这里清理，而不是散落各处判断。
     */
    private String normalize(String raw) {
        return raw.replace("\uFEFF", "").replace("\u200B", "").trim();
    }

    /** 读取一行输入。直接回车视为空串；流结束返回 null。 */
    private String readLine(String prompt) {
        out.print(prompt);
        out.flush();
        if (!scanner.hasNextLine()) {
            return null;
        }
        return scanner.nextLine();
    }
}