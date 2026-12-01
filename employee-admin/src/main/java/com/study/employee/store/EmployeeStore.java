package com.study.employee.store;

import com.study.employee.domain.Employee;

import java.util.List;

/**
 * 员工存储契约。<b>只声明"能做什么"，不关心"怎么存"。</b>
 *
 * <p>V0.2 有两种实现：
 * <ul>
 *   <li>{@link InMemoryStore}：进程内内存，重启即丢，用于测试与对照</li>
 *   <li>{@link TextFileStore}：纯文本文件，重启后数据还在</li>
 * </ul>
 *
 * <p>业务层 {@code EmployeeService} 只依赖本接口，所以两种实现可以互换——
 * 这是路线 §5.2 验收项「业务层可以切换内存/文件存储，不重写菜单与全部规则」的落地方式。
 *
 * <p><b>为什么这些方法都不声明 {@code throws}？</b>
 * 文件实现会遇到 {@code IOException}，但接口一旦声明受检异常，
 * 内存实现也得跟着写 {@code throws IOException}（虽然它根本不抛），
 * 所有调用方都要处理一个不会发生的异常。所以文件实现把 IOException
 * 包装成非受检的 {@link StoreException}，接口保持干净。
 */
public interface EmployeeStore {

    /**
     * 存入/覆盖一条记录，并立即持久化（文件实现）或写入内存（内存实现）。
     *
     * <p>唯一性由上层 {@code EmployeeService} 校验——存储层只管存。
     * 这样换成数据库后，唯一约束由数据库承担，业务层错误文案不用变。
     *
     * @throws StoreException 持久化失败（如文件不可写）
     */
    void put(String employeeNo, Employee employee);

    /** 按工号取，没有返回 {@code null}。 */
    Employee get(String employeeNo);

    /** 工号是否存在。 */
    boolean containsKey(String employeeNo);

    /** 删除并返回，没有返回 {@code null}。 */
    Employee remove(String employeeNo);

    /**
     * 全部记录，按实现约定顺序返回<b>副本</b>。
     *
     * <p>返回副本是为了防止调用方 {@code clear()} 掉内部数据。
     * 注意是<b>浅拷贝</b>：元素仍是同一个 {@code Employee} 对象。
     */
    List<Employee> findAll();

    /** 当前条数。 */
    int size();
}