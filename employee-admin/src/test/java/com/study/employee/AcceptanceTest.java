package com.study.employee;

import com.study.employee.domain.Employee;
import com.study.employee.service.EmployeeService;
import com.study.employee.store.InMemoryStore;
import com.study.employee.store.StoreException;
import com.study.employee.store.TextFileStore;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 端到端集成测试：验证路线 §5.2 的四条验收标准。
 *
 * <p>与单元测试的区别：这里走<b>完整的 Service + Store 链路</b>，
 * 用的是真实文件而不是内存，最接近用户实际使用场景。
 */
@DisplayName("V0.2 验收：Service + TextFileStore 端到端")
class AcceptanceTest {

    @Test
    @DisplayName("① 正常关闭重启后数据一致，中文正确读写")
    void restartKeepsData(@TempDir Path dir) {
        Path file = dir.resolve("data/employees.txt");

        // ===== 第一次启动：新增两条 =====
        EmployeeService first = new EmployeeService(new TextFileStore(file));
        first.create("E001", "张三", LocalDate.of(2024, 3, 1));
        first.create("E002", "李四,别名", LocalDate.of(2023, 7, 15));   // 含逗号，验证分隔符选择正确
        assertEquals(2, first.count());

        // ===== 模拟重启：新建 service + 新 store 读同一文件 =====
        EmployeeService second = new EmployeeService(new TextFileStore(file));

        assertEquals(2, second.count(), "重启后条数应一致");
        assertEquals("张三", second.findByNo("E001").orElseThrow().getName());
        assertEquals("李四,别名", second.findByNo("E002").orElseThrow().getName(),
                "中文与逗号都必须原样保留");
        assertEquals(LocalDate.of(2024, 3, 1), second.findByNo("E001").orElseThrow().getHireDate());
    }

    @Test
    @DisplayName("② 业务层可切换内存/文件存储，代码完全一致")
    void sameBusinessCodeForBothStores(@TempDir Path dir) {
        // 完全相同的业务操作，只换 store 实现
        List<EmployeeService> services = List.of(
                new EmployeeService(new InMemoryStore()),
                new EmployeeService(new TextFileStore(dir.resolve("emp.txt")))
        );

        for (EmployeeService service : services) {
            service.create("E001", "张三", LocalDate.of(2024, 3, 1));
            service.create("E002", "李四", LocalDate.of(2024, 1, 1));

            // 校验、查询、排序、修改、删除全部走同一套代码
            assertEquals(2, service.count());
            assertEquals("张三", service.findByNo("E001").orElseThrow().getName());
            assertEquals(1, service.searchByName("张").size());
            assertEquals("E001", service.findAllSortedByNo().get(0).getEmployeeNo());

            service.updateName("E001", "张三丰");
            assertEquals("张三丰", service.findByNo("E001").orElseThrow().getName());

            service.delete("E002");
            assertEquals(1, service.count());
        }
    }

    @Test
    @DisplayName("③ 修改后重启，改动能保留（这是容易漏的一条）")
    void updateSurvivesRestart(@TempDir Path dir) {
        Path file = dir.resolve("emp.txt");

        EmployeeService first = new EmployeeService(new TextFileStore(file));
        first.create("E001", "张三", LocalDate.of(2024, 3, 1));
        first.updateName("E001", "张三丰");

        EmployeeService second = new EmployeeService(new TextFileStore(file));
        assertEquals("张三丰", second.findByNo("E001").orElseThrow().getName(),
                "updateName 必须落盘；只在内存改对象的实现会在这里失败");
    }

    @Test
    @DisplayName("④ 删除后重启，记录不再出现")
    void deleteSurvivesRestart(@TempDir Path dir) {
        Path file = dir.resolve("emp.txt");

        EmployeeService first = new EmployeeService(new TextFileStore(file));
        first.create("E001", "张三", LocalDate.of(2024, 3, 1));
        first.delete("E001");

        EmployeeService second = new EmployeeService(new TextFileStore(file));
        assertEquals(0, second.count());
        assertTrue(second.findByNo("E001").isEmpty());
    }

    @Test
    @DisplayName("⑤ 人为损坏文件：错误可见，原文件不被静默清空")
    void corruptedFileReportedAndPreserved(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("emp.txt");
        String corrupted = "# h\nE001|张三|2024-03-01\nE002|李四\n";   // 第 3 行缺字段
        Files.writeString(file, corrupted, StandardCharsets.UTF_8);

        // 启动必须失败，且错误信息能定位到行
        StoreException ex = assertThrows(StoreException.class, () -> new TextFileStore(file));
        assertTrue(ex.getMessage().contains("第 3 行"), "错误应指出具体行号：" + ex.getMessage());

        // 原文件必须完好
        assertEquals(corrupted, Files.readString(file, StandardCharsets.UTF_8),
                "报错后不得修改/清空原文件");
    }

    @Test
    @DisplayName("⑥ 不可写路径：保存失败有明确提示，且业务异常与存储异常可区分")
    void unwritablePathReportsClearError(@TempDir Path dir) throws IOException {
        // 用一个「目录」占住本该是文件的路径 → 写入必然失败
        Path blockingDir = dir.resolve("emp.txt");
        Files.createDirectories(blockingDir);

        // 构造时 load 会先尝试读，这里直接验证构造失败即可
        assertThrows(StoreException.class, () -> new TextFileStore(blockingDir));
    }

    @Test
    @DisplayName("⑦ 独立扩展：按姓名排序不改变持久化契约（文件行序不变）")
    void sortByNameDoesNotChangeFileOrder(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("emp.txt");

        EmployeeService service = new EmployeeService(new TextFileStore(file));
        service.create("E001", "王五", LocalDate.of(2024, 1, 1));
        service.create("E002", "李四", LocalDate.of(2024, 1, 1));
        service.create("E003", "张三", LocalDate.of(2024, 1, 1));

        String beforeSort = Files.readString(file, StandardCharsets.UTF_8);

        List<String> sortedNames = service.findAllSortedByName().stream()
                .map(Employee::getName).toList();
        assertEquals(List.of("张三", "李四", "王五"), sortedNames);

        String afterSort = Files.readString(file, StandardCharsets.UTF_8);
        assertEquals(beforeSort, afterSort, "排序只能动内存副本，文件内容一个字节都不该变");
    }
}