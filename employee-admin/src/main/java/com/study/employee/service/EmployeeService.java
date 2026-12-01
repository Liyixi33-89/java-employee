package com.study.employee.service;

import com.study.employee.domain.BusinessException;
import com.study.employee.domain.Employee;
import com.study.employee.store.EmployeeStore;
import com.study.employee.store.InMemoryStore;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * 员工业务规则。
 *
 * <p><b>本类只依赖 {@link EmployeeStore} 接口</b>，不知道数据在内存还是文件里。
 * 换存储实现时这里一行都不用改——这就是路线 §5.2 验收项
 * 「业务层可以切换内存/文件存储，不重写菜单与全部规则」的落地方式。
 *
 * <p>职责边界：
 * <ul>
 *   <li>✅ 校验输入（工号格式、姓名长度、日期合法性）</li>
 *   <li>✅ 执行业务规则（工号不可重复、日期不能是未来）</li>
 *   <li>✅ 组织查询与排序</li>
 *   <li>❌ 不负责读写文件（那是 {@code EmployeeStore}）</li>
 *   <li>❌ 不负责打印菜单、读键盘（那是 {@code ui} 层）</li>
 * </ul>
 */
public class EmployeeService {

    /** 工号格式：字母或数字，2—10 位。 */
    private static final String EMPLOYEE_NO_PATTERN = "[A-Za-z0-9]{2,10}";
    /** 姓名长度上限（按字符数，中文姓名足够）。 */
    private static final int NAME_MAX_LENGTH = 20;

    /** 按工号升序。Comparator 是排序规则对象，可复用、可组合。 */
    private static final Comparator<Employee> BY_NO_ASC =
            Comparator.comparing(Employee::getEmployeeNo);
    /** 按入职日期降序：新入职的排在前面。 */
    private static final Comparator<Employee> BY_HIRE_DATE_DESC =
            Comparator.comparing(Employee::getHireDate).reversed();
    /**
     * 按姓名升序（V0.2 独立扩展）。
     *
     * <p>注意这不是"重写持久化契约"——它只在 {@code findAll()} 返回的副本上排序，
     * 不改变存储顺序，也不改变文件内容。这正是路线要求的
     * 「按姓名排序，不改变原有持久化契约」。
     *
     * <p>用 {@code Collator} 而不是直接比较字符串？中文按 Unicode 码点排序
     * 不等于拼音顺序，但引入 Collator 会让"同一份数据在不同 JDK 上顺序不同"。
     * 本阶段用最简单的字符串比较，可预期、可测试。
     */
    private static final Comparator<Employee> BY_NAME_ASC =
            Comparator.comparing(Employee::getName);

    private final EmployeeStore store;

    /** 无参构造：默认内存存储，方便快速试验与部分测试。 */
    public EmployeeService() {
        this(new InMemoryStore());
    }

    /** 由外部决定用哪种存储（依赖注入）。 */
    public EmployeeService(EmployeeStore store) {
        if (store == null) {
            throw new BusinessException("存储实现不能为 null");
        }
        this.store = store;
    }

    // ==================== 写操作 ====================

    /** 新增员工（不指定入职日期时默认今天）。 */
    public Employee create(String employeeNo, String name) {
        return create(employeeNo, name, LocalDate.now());
    }

    /**
     * 新增员工。
     *
     * @throws BusinessException 工号为空/格式非法/重复，姓名为空/过长，日期非法
     */
    public Employee create(String employeeNo, String name, LocalDate hireDate) {
        String no = requireEmployeeNo(employeeNo);
        String employeeName = requireName(name);
        LocalDate date = requireHireDate(hireDate);

        if (store.containsKey(no)) {
            Employee existing = store.get(no);
            String holder = existing == null ? "未知" : existing.getName();
            throw new BusinessException("工号已存在：\"" + no + "\" 已被 " + holder + " 使用");
        }

        Employee employee = new Employee(no, employeeName, date);
        store.put(no, employee);
        return employee;
    }

    /** 新增员工（日期以字符串传入）。 */
    public Employee create(String employeeNo, String name, String hireDateText) {
        return create(employeeNo, name, parseDateText(hireDateText));
    }

    /**
     * 修改员工姓名。工号不可变。
     *
     * @throws BusinessException 工号或姓名为空、姓名过长、工号不存在
     */
    public Employee updateName(String employeeNo, String newName) {
        Employee existing = requireExisting(employeeNo);
        existing.setName(requireName(newName));
        // 姓名已改，但存储里放的还是同一个对象引用。
        // 内存实现天然生效；文件实现必须重新 put 才会落盘。
        store.put(existing.getEmployeeNo(), existing);
        return existing;
    }

    /**
     * 删除员工。
     *
     * @throws BusinessException 工号为空/格式非法/不存在
     */
    public Employee delete(String employeeNo) {
        Employee existing = requireExisting(employeeNo);
        store.remove(existing.getEmployeeNo());
        return existing;
    }

    // ==================== 读操作 ====================

    /**
     * 取一条必须存在的员工。先校验工号格式，再校验存在性。
     *
     * <p>修改/删除这类「针对已有记录」的操作都走这里，
     * 避免上层先查存在性而绕过格式校验——那样空工号会被报成"不存在"，
     * 语义是错的：空工号根本不是合法工号。
     */
    public Employee requireExisting(String employeeNo) {
        String no = requireEmployeeNo(employeeNo);
        Employee existing = store.get(no);
        if (existing == null) {
            throw new BusinessException("工号不存在：\"" + no + "\"");
        }
        return existing;
    }

    /** 全部员工，按存储顺序（文件实现=文件行序，内存实现=插入顺序）。 */
    public List<Employee> findAll() {
        return store.findAll();
    }

    /** 按工号升序。排序在副本上做，不影响存储顺序。 */
    public List<Employee> findAllSortedByNo() {
        List<Employee> copy = findAll();
        copy.sort(BY_NO_ASC);
        return copy;
    }

    /** 按入职日期降序（新人在前）。 */
    public List<Employee> findAllSortedByHireDate() {
        List<Employee> copy = findAll();
        copy.sort(BY_HIRE_DATE_DESC);
        return copy;
    }

    /**
     * 按姓名升序（V0.2 独立扩展）。
     *
     * <p>与 {@code findAllSortedByNo} 一样只在副本上排序，
     * 持久化契约（文件格式、行顺序）完全不变。
     */
    public List<Employee> findAllSortedByName() {
        List<Employee> copy = findAll();
        copy.sort(BY_NAME_ASC);
        return copy;
    }

    /**
     * 按姓名关键词模糊搜索（不区分大小写）。
     *
     * <p>关键词为空时返回空列表而不是全部——"搜索"语义下，
     * 空条件通常是误操作，静默返回全量会掩盖输入问题。
     */
    public List<Employee> searchByName(String keyword) {
        String trimmed = keyword == null ? "" : keyword.trim();
        if (trimmed.isEmpty()) {
            return List.of();
        }
        String lower = trimmed.toLowerCase(Locale.ROOT);
        List<Employee> matched = new ArrayList<>();
        for (Employee employee : store.findAll()) {
            if (employee.getName().toLowerCase(Locale.ROOT).contains(lower)) {
                matched.add(employee);
            }
        }
        return matched;
    }

    /** 按工号查询，找不到返回空。 */
    public Optional<Employee> findByNo(String employeeNo) {
        if (employeeNo == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(store.get(employeeNo.trim()));
    }

    public int count() {
        return store.size();
    }

    // ==================== 校验 ====================

    private LocalDate parseDateText(String text) {
        String value = requireText(text, "入职日期");
        try {
            return LocalDate.parse(value, Employee.DATE_FORMAT);
        } catch (DateTimeParseException e) {
            throw new BusinessException("日期格式错误：需为 yyyy-MM-dd，当前为 \"" + value + "\"");
        }
    }

    private LocalDate requireHireDate(LocalDate hireDate) {
        if (hireDate == null) {
            throw new BusinessException("入职日期不能为空");
        }
        if (hireDate.isAfter(LocalDate.now())) {
            throw new BusinessException("入职日期不能是未来日期：" + hireDate.format(Employee.DATE_FORMAT));
        }
        return hireDate;
    }

    private String requireEmployeeNo(String employeeNo) {
        String no = requireText(employeeNo, "工号");
        if (!no.matches(EMPLOYEE_NO_PATTERN)) {
            throw new BusinessException("工号格式错误：需为 2—10 位字母或数字，当前为 \"" + no + "\"");
        }
        return no;
    }

    private String requireName(String name) {
        String employeeName = requireText(name, "姓名");
        if (employeeName.length() > NAME_MAX_LENGTH) {
            throw new BusinessException(
                    "姓名过长：最多 " + NAME_MAX_LENGTH + " 个字符，当前 " + employeeName.length() + " 个");
        }
        return employeeName;
    }

    private String requireText(String value, String fieldName) {
        String trimmed = value == null ? "" : value.trim();
        if (trimmed.isEmpty()) {
            throw new BusinessException(fieldName + "不能为空");
        }
        return trimmed;
    }
}