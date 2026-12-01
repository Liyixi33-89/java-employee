package com.study.employee.service;

import com.study.employee.domain.BusinessException;
import com.study.employee.domain.Employee;
import com.study.employee.store.InMemoryStore;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 业务层单元测试：只测 {@link EmployeeService} 的规则，不碰文件系统。
 *
 * <p>用 {@link InMemoryStore} 而不是文件存储，因为：
 * <ul>
 *   <li>快——不写磁盘，一个用例 1ms</li>
 *   <li>无副作用——不需要清理临时文件</li>
 *   <li>证明 service 确实只依赖接口（若它偷偷用文件，这里会失败）</li>
 * </ul>
 */
@DisplayName("EmployeeService 业务规则")
class EmployeeServiceTest {

    private EmployeeService service;

    @BeforeEach
    void setUp() {
        // 每个测试方法前重新创建，保证用例之间互不影响（测试隔离）
        service = new EmployeeService(new InMemoryStore());
    }

    @Nested
    @DisplayName("新增员工")
    class Create {

        @Test
        @DisplayName("正常新增：字段正确保存")
        void createSuccess() {
            Employee created = service.create("E001", "张三", LocalDate.of(2024, 3, 1));

            assertEquals("E001", created.getEmployeeNo());
            assertEquals("张三", created.getName());
            assertEquals(LocalDate.of(2024, 3, 1), created.getHireDate());
            assertEquals(1, service.count());
        }

        @Test
        @DisplayName("不传日期时默认今天")
        void createDefaultsToToday() {
            Employee created = service.create("E001", "张三");
            assertEquals(LocalDate.now(), created.getHireDate());
        }

        @Test
        @DisplayName("重复工号被拒绝，且原记录不被覆盖")
        void createDuplicateRejected() {
            service.create("E001", "张三", LocalDate.of(2024, 3, 1));

            BusinessException ex = assertThrows(BusinessException.class,
                    () -> service.create("E001", "李四", LocalDate.of(2024, 4, 1)));

            assertTrue(ex.getMessage().contains("工号已存在"), "错误信息应说明工号已存在");
            assertTrue(ex.getMessage().contains("张三"), "错误信息应指出被谁占用");
            // 关键：原记录必须完好，不能被静默覆盖
            assertEquals("张三", service.findByNo("E001").orElseThrow().getName());
            assertEquals(1, service.count());
        }

        @ParameterizedTest(name = "空工号输入 \"{0}\" 应被拒绝")
        @ValueSource(strings = {"", "   ", "\t"})
        @DisplayName("空工号被拒绝")
        void createBlankEmployeeNo(String blank) {
            BusinessException ex = assertThrows(BusinessException.class,
                    () -> service.create(blank, "张三"));
            assertTrue(ex.getMessage().contains("工号不能为空"));
        }

        @ParameterizedTest(name = "非法工号 \"{0}\" 应被拒绝")
        @ValueSource(strings = {"A", "E001-", "E001 2", "工号001"})
        @DisplayName("工号格式非法被拒绝")
        void createInvalidEmployeeNo(String invalid) {
            BusinessException ex = assertThrows(BusinessException.class,
                    () -> service.create(invalid, "张三"));
            assertTrue(ex.getMessage().contains("工号格式错误"));
        }

        @Test
        @DisplayName("空姓名被拒绝")
        void createBlankName() {
            BusinessException ex = assertThrows(BusinessException.class,
                    () -> service.create("E001", "  "));
            assertTrue(ex.getMessage().contains("姓名不能为空"));
        }

        @Test
        @DisplayName("姓名超过 20 字符被拒绝")
        void createNameTooLong() {
            String longName = "一二三四五六七八九十".repeat(3);   // 30 字符
            BusinessException ex = assertThrows(BusinessException.class,
                    () -> service.create("E001", longName));
            assertTrue(ex.getMessage().contains("姓名过长"));
        }

        @Test
        @DisplayName("未来入职日期被拒绝")
        void createFutureDateRejected() {
            LocalDate tomorrow = LocalDate.now().plusDays(1);
            BusinessException ex = assertThrows(BusinessException.class,
                    () -> service.create("E001", "张三", tomorrow));
            assertTrue(ex.getMessage().contains("不能是未来日期"));
        }

        @Test
        @DisplayName("日期字符串格式非法被拒绝")
        void createInvalidDateText() {
            assertThrows(BusinessException.class, () -> service.create("E001", "张三", "2024/03/01"));
            assertThrows(BusinessException.class, () -> service.create("E002", "李四", "2024-13-01"));
            // 不存在的日期：严格模式下 2 月 30 日必须被拒绝，不能静默修正成 2 月 29 日
            assertThrows(BusinessException.class, () -> service.create("E003", "王五", "2024-02-30"));
        }

        @Test
        @DisplayName("闰年 2 月 29 日合法")
        void createLeapDayAccepted() {
            Employee e = service.create("E001", "张三", "2024-02-29");
            assertEquals(LocalDate.of(2024, 2, 29), e.getHireDate());
        }
    }

    @Nested
    @DisplayName("查询")
    class Query {

        @Test
        @DisplayName("按工号查询命中")
        void findByNoHit() {
            service.create("E001", "张三");
            assertTrue(service.findByNo("E001").isPresent());
        }

        @Test
        @DisplayName("按工号查询未命中返回空 Optional（不是抛异常）")
        void findByNoMiss() {
            assertTrue(service.findByNo("NOPE").isEmpty());
        }

        @Test
        @DisplayName("查找不存在的记录：requireExisting 抛业务异常")
        void requireExistingNotFound() {
            BusinessException ex = assertThrows(BusinessException.class,
                    () -> service.requireExisting("NOPE"));
            assertTrue(ex.getMessage().contains("工号不存在"));
        }

        @Test
        @DisplayName("搜索空关键词返回空列表（不返回全量）")
        void searchBlankReturnsEmpty() {
            service.create("E001", "张三");
            assertTrue(service.searchByName("  ").isEmpty());
        }

        @Test
        @DisplayName("搜索不区分大小写")
        void searchIgnoreCase() {
            service.create("E001", "Alice");
            service.create("E002", "BOB");
            assertEquals(1, service.searchByName("alice").size());
            assertEquals(1, service.searchByName("bo").size());
        }
    }

    @Nested
    @DisplayName("修改")
    class Update {

        @Test
        @DisplayName("修改姓名成功")
        void updateSuccess() {
            service.create("E001", "张三");
            Employee updated = service.updateName("E001", "张三丰");
            assertEquals("张三丰", updated.getName());
        }

        @Test
        @DisplayName("修改不存在的工号抛异常")
        void updateNotFound() {
            BusinessException ex = assertThrows(BusinessException.class,
                    () -> service.updateName("NOPE", "李四"));
            assertTrue(ex.getMessage().contains("工号不存在"));
        }

        @Test
        @DisplayName("修改为非法姓名被拒绝，原姓名保持不变")
        void updateInvalidName() {
            service.create("E001", "张三");
            assertThrows(BusinessException.class, () -> service.updateName("E001", "   "));
            assertEquals("张三", service.findByNo("E001").orElseThrow().getName());
        }
    }

    @Nested
    @DisplayName("删除")
    class Delete {

        @Test
        @DisplayName("删除成功并返回被删记录")
        void deleteSuccess() {
            service.create("E001", "张三");
            Employee removed = service.delete("E001");
            assertEquals("张三", removed.getName());
            assertEquals(0, service.count());
        }

        @Test
        @DisplayName("删除不存在的工号抛异常")
        void deleteNotFound() {
            assertThrows(BusinessException.class, () -> service.delete("NOPE"));
        }
    }

    @Nested
    @DisplayName("排序")
    class Sorting {

        @BeforeEach
        void seed() {
            service.create("E003", "王五", LocalDate.of(2024, 1, 1));
            service.create("E001", "张三", LocalDate.of(2024, 3, 1));
            service.create("E002", "李四", LocalDate.of(2024, 2, 1));
        }

        @Test
        @DisplayName("按工号升序")
        void sortByNo() {
            List<String> nos = service.findAllSortedByNo().stream()
                    .map(Employee::getEmployeeNo).toList();
            assertEquals(List.of("E001", "E002", "E003"), nos);
        }

        @Test
        @DisplayName("按入职日期降序（新人在前）")
        void sortByHireDateDesc() {
            List<String> nos = service.findAllSortedByHireDate().stream()
                    .map(Employee::getEmployeeNo).toList();
            assertEquals(List.of("E001", "E002", "E003"), nos);
        }

        @Test
        @DisplayName("按姓名升序（独立扩展）")
        void sortByName() {
            List<String> names = service.findAllSortedByName().stream()
                    .map(Employee::getName).toList();
            // 中文按 Unicode 码点排序：王(738B) < 张三(5F20) 不成立，
            // 实际顺序是 张三(5F20) < 李四(674E) < 王五(738B)
            assertEquals(List.of("张三", "李四", "王五"), names);
        }

        @Test
        @DisplayName("排序不改变 findAll 的原始顺序")
        void sortDoesNotMutateOriginal() {
            List<String> before = service.findAll().stream()
                    .map(Employee::getEmployeeNo).toList();
            service.findAllSortedByNo();          // 排一次
            List<String> after = service.findAll().stream()
                    .map(Employee::getEmployeeNo).toList();
            assertEquals(before, after, "排序必须在副本上做，不能改动存储顺序");
        }
    }
}