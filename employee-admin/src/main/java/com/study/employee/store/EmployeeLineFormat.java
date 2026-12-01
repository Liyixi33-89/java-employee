package com.study.employee.store;

import com.study.employee.domain.Employee;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;

/**
 * 文本行格式的编解码：{@code 工号|姓名|入职日期}。
 *
 * <p><b>为什么单独一个类？</b>格式化逻辑既要被存储用（读写文件），
 * 又要被测试用（构造/校验样本）。抽出来可以单独测，不必每次都写文件。
 *
 * <h3>格式定义</h3>
 * <pre>
 * E001|张三|2024-03-01
 * E002|李四|2023-07-15
 * </pre>
 *
 * <h3>为什么选 {@code |} 作分隔符</h3>
 * 逗号在姓名里可能出现（"张三,别名"），{@code |} 出现的概率更低。
 * 但"概率低"不是"不可能"，所以必须<b>主动禁止</b>这两种字符——
 * 见 {@link #encode(Employee)} 的校验。
 *
 * <h3>为什么禁止换行符</h3>
 * 文件是"一行一条记录"。姓名里若含 {@code \n}，一行会被拆成两行，
 * 下次读回来就变成两条错乱的记录，而且<b>不会报错</b>——这是静默数据损坏。
 */
public final class EmployeeLineFormat {

    /** 字段分隔符。 */
    public static final String SEPARATOR = "|";

    /** 文件头注释前缀，读取时跳过。 */
    public static final String COMMENT_PREFIX = "#";

    private EmployeeLineFormat() {
    }

    /**
     * 把员工编码成一行文本。
     *
     * @throws StoreException 姓名含分隔符或换行符（无法安全写入单行）
     */
    public static String encode(Employee employee) {
        String name = employee.getName();

        if (name.contains(SEPARATOR)) {
            throw new StoreException(
                    "姓名不能包含分隔符 \"" + SEPARATOR + "\"：" + name);
        }
        if (name.indexOf('\n') >= 0 || name.indexOf('\r') >= 0) {
            throw new StoreException("姓名不能包含换行符：" + name.replace("\n", "\\n").replace("\r", "\\r"));
        }

        return employee.getEmployeeNo()
                + SEPARATOR + name
                + SEPARATOR + employee.getHireDate().format(Employee.DATE_FORMAT);
    }

    /**
     * 把一行文本解码成员工。
     *
     * <p>用 {@code split(separator, -1)} 而不是 {@code split(separator)}：
     * 后者会丢弃末尾的空字段，导致 {@code "E001|张三|"} 被当成 2 段而不是 3 段，
     * 错误信息会变得莫名其妙。
     *
     * @param lineNo 行号（从 1 开始），仅用于错误提示
     * @throws StoreException 字段数不对、工号/姓名为空、日期格式非法
     */
    public static Employee decode(String line, int lineNo) {
        String[] parts = line.split("\\|", -1);

        if (parts.length != 3) {
            throw new StoreException(
                    "第 " + lineNo + " 行格式错误：应为「工号|姓名|入职日期」三段，实际 "
                            + parts.length + " 段 → " + line);
        }

        String employeeNo = parts[0].trim();
        String name = parts[1].trim();
        String dateText = parts[2].trim();

        if (employeeNo.isEmpty()) {
            throw new StoreException("第 " + lineNo + " 行工号为空 → " + line);
        }
        if (name.isEmpty()) {
            throw new StoreException("第 " + lineNo + " 行姓名为空 → " + line);
        }

        LocalDate hireDate;
        try {
            hireDate = LocalDate.parse(dateText, Employee.DATE_FORMAT);
        } catch (DateTimeParseException e) {
            throw new StoreException(
                    "第 " + lineNo + " 行入职日期格式错误（应为 uuuu-MM-dd）：\"" + dateText + "\"", e);
        }

        return new Employee(employeeNo, name, hireDate);
    }

    /** 判断是否应跳过的行（空行 / 注释行）。 */
    public static boolean isSkippable(String line) {
        String trimmed = line.trim();
        return trimmed.isEmpty() || trimmed.startsWith(COMMENT_PREFIX);
    }
}