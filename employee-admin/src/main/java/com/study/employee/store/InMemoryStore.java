package com.study.employee.store;

import com.study.employee.domain.Employee;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 内存实现：用 {@link LinkedHashMap} 保存，进程结束数据消失。
 *
 * <p>存在意义（不是凑数）：
 * <ul>
 *   <li>测试时不必碰文件系统，跑得快、无副作用</li>
 *   <li>作为"切换存储"的对照组，证明业务层真的只依赖接口</li>
 * </ul>
 *
 * <p>用 {@code LinkedHashMap} 而非 {@code HashMap}：列表要按新增顺序展示。
 */
public class InMemoryStore implements EmployeeStore {

    private final Map<String, Employee> data = new LinkedHashMap<>();

    @Override
    public void put(String employeeNo, Employee employee) {
        data.put(employeeNo, employee);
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
        return data.remove(employeeNo);
    }

    /**
     * 返回副本，不是内部集合。
     *
     * <p>若直接 {@code return data.values()}，调用方一句 {@code clear()}
     * 就能清空内部数据。{@code new ArrayList<>(...)} 复制一份。
     *
     * <p>浅拷贝：元素仍是同一个对象，所以 {@code service.updateName()} 能通过引用改到它。
     */
    @Override
    public List<Employee> findAll() {
        return new ArrayList<>(data.values());
    }

    @Override
    public int size() {
        return data.size();
    }
}