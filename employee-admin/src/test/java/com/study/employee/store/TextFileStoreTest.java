package com.study.employee.store;

import com.study.employee.domain.Employee;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 文件存储测试。
 *
 * <p><b>所有用例都在 {@link TempDir} 里跑</b>——JUnit 为每个测试方法创建独立临时目录，
 * 测试结束自动删除。这样绝不会污染项目里的真实数据文件，
 * 也不会因为"上一个测试留下的数据"导致结果不稳定。
 *
 * <p>这是路线 T05 的要求：「核心业务单元测试与临时目录文件读写测试，
 * 避免测试污染真实数据」。
 */
@DisplayName("TextFileStore 文件存储")
class TextFileStoreTest {

    private static Employee employee(String no, String name, String date) {
        return new Employee(no, name, LocalDate.parse(date, Employee.DATE_FORMAT));
    }

    @Nested
    @DisplayName("加载与初始化")
    class Load {

        @Test
        @DisplayName("文件不存在时自动创建空文件，不报错")
        void createsMissingFile(@TempDir Path dir) throws IOException {
            Path file = dir.resolve("data/employees.txt");

            TextFileStore store = new TextFileStore(file);

            assertTrue(Files.exists(file), "应自动创建数据文件");
            assertEquals(0, store.size());
            assertTrue(Files.readString(file, StandardCharsets.UTF_8).contains("#"),
                    "新文件应含头注释");
        }

        @Test
        @DisplayName("空文件（仅注释）视为合法空数据")
        void emptyFileIsValid(@TempDir Path dir) throws IOException {
            Path file = dir.resolve("emp.txt");
            Files.writeString(file, "# only header\n", StandardCharsets.UTF_8);

            assertEquals(0, new TextFileStore(file).size());
        }

        @Test
        @DisplayName("中文姓名按 UTF-8 正确读取")
        void readsChinese(@TempDir Path dir) throws IOException {
            Path file = dir.resolve("emp.txt");
            Files.writeString(file,
                    "# h\nE001|张三|2024-03-01\nE002|李四|2023-07-15\n",
                    StandardCharsets.UTF_8);

            TextFileStore store = new TextFileStore(file);

            assertEquals("张三", store.get("E001").getName());
            assertEquals("李四", store.get("E002").getName());
        }

        @Test
        @DisplayName("空行与注释行被跳过")
        void skipsBlankAndComment(@TempDir Path dir) throws IOException {
            Path file = dir.resolve("emp.txt");
            Files.writeString(file,
                    "# c1\n\nE001|张三|2024-03-01\n   \n# c2\n",
                    StandardCharsets.UTF_8);

            assertEquals(1, new TextFileStore(file).size());
        }
    }

    @Nested
    @DisplayName("写入与持久化")
    class Persist {

        @Test
        @DisplayName("put 后立即落盘，重新打开能看到")
        void putIsPersisted(@TempDir Path dir) {
            Path file = dir.resolve("emp.txt");

            new TextFileStore(file).put("E001", employee("E001", "张三", "2024-03-01"));

            // 模拟"重启"：新建一个 store 读同一个文件
            TextFileStore reopened = new TextFileStore(file);
            assertEquals(1, reopened.size());
            assertEquals("张三", reopened.get("E001").getName());
            assertEquals(LocalDate.of(2024, 3, 1), reopened.get("E001").getHireDate());
        }

        @Test
        @DisplayName("remove 后立即落盘，重新打开已消失")
        void removeIsPersisted(@TempDir Path dir) {
            Path file = dir.resolve("emp.txt");
            TextFileStore store = new TextFileStore(file);
            store.put("E001", employee("E001", "张三", "2024-03-01"));
            store.put("E002", employee("E002", "李四", "2024-01-01"));

            store.remove("E001");

            TextFileStore reopened = new TextFileStore(file);
            assertEquals(1, reopened.size());
            assertNull(reopened.get("E001"));
            assertEquals("李四", reopened.get("E002").getName());
        }

        @Test
        @DisplayName("多条记录保持写入顺序")
        void preservesOrder(@TempDir Path dir) {
            Path file = dir.resolve("emp.txt");
            TextFileStore store = new TextFileStore(file);
            store.put("E003", employee("E003", "王五", "2024-01-01"));
            store.put("E001", employee("E001", "张三", "2024-01-01"));
            store.put("E002", employee("E002", "李四", "2024-01-01"));

            List<String> nos = new TextFileStore(file).findAll().stream()
                    .map(Employee::getEmployeeNo).toList();
            assertEquals(List.of("E003", "E001", "E002"), nos);
        }

        @Test
        @DisplayName("文件名含中文与空格也能正常工作")
        void handlesUnusualFileName(@TempDir Path dir) {
            Path file = dir.resolve("员工 数据.txt");
            TextFileStore store = new TextFileStore(file);
            store.put("E001", employee("E001", "张三", "2024-01-01"));

            assertEquals("张三", new TextFileStore(file).get("E001").getName());
        }
    }

    @Nested
    @DisplayName("损坏数据必须报错，不能静默")
    class Corrupted {

        @Test
        @DisplayName("字段数不足 → 报错并指出行号")
        void tooFewFields(@TempDir Path dir) throws IOException {
            Path file = dir.resolve("emp.txt");
            Files.writeString(file, "# h\nE001|张三\n", StandardCharsets.UTF_8);

            StoreException ex = assertThrows(StoreException.class, () -> new TextFileStore(file));
            assertTrue(ex.getMessage().contains("第 2 行"), "应指出行号，实际：" + ex.getMessage());
            assertTrue(ex.getMessage().contains("3 段") || ex.getMessage().contains("2 段"));
        }

        @Test
        @DisplayName("字段过多 → 报错")
        void tooManyFields(@TempDir Path dir) throws IOException {
            Path file = dir.resolve("emp.txt");
            Files.writeString(file, "E001|张三|2024-01-01|多余\n", StandardCharsets.UTF_8);

            assertThrows(StoreException.class, () -> new TextFileStore(file));
        }

        @Test
        @DisplayName("日期格式非法 → 报错")
        void badDate(@TempDir Path dir) throws IOException {
            Path file = dir.resolve("emp.txt");
            Files.writeString(file, "E001|张三|2024/01/01\n", StandardCharsets.UTF_8);

            StoreException ex = assertThrows(StoreException.class, () -> new TextFileStore(file));
            assertTrue(ex.getMessage().contains("入职日期格式错误"));
        }

        @Test
        @DisplayName("不存在的日期（2月30日）→ 报错，不静默修正成 2月29日")
        void impossibleDate(@TempDir Path dir) throws IOException {
            Path file = dir.resolve("emp.txt");
            Files.writeString(file, "E001|张三|2024-02-30\n", StandardCharsets.UTF_8);

            assertThrows(StoreException.class, () -> new TextFileStore(file));
        }

        @Test
        @DisplayName("重复工号 → 报错并指出两处行号")
        void duplicateEmployeeNo(@TempDir Path dir) throws IOException {
            Path file = dir.resolve("emp.txt");
            Files.writeString(file, "# h\nE001|张三|2024-01-01\nE001|李四|2024-02-01\n",
                    StandardCharsets.UTF_8);

            StoreException ex = assertThrows(StoreException.class, () -> new TextFileStore(file));
            assertTrue(ex.getMessage().contains("工号重复"));
            assertTrue(ex.getMessage().contains("第 2 行"), "应指出首次出现的行号");
        }

        @Test
        @DisplayName("加载失败时原文件不被改动、不被清空")
        void originalFileUntouchedOnFailure(@TempDir Path dir) throws IOException {
            Path file = dir.resolve("emp.txt");
            String original = "# h\nE001|张三\nE002|李四|2024-01-01\n";
            Files.writeString(file, original, StandardCharsets.UTF_8);

            assertThrows(StoreException.class, () -> new TextFileStore(file));

            assertEquals(original, Files.readString(file, StandardCharsets.UTF_8),
                    "报错后原文件必须完好无损");
        }

        @Test
        @DisplayName("姓名为空 → 报错")
        void blankName(@TempDir Path dir) throws IOException {
            Path file = dir.resolve("emp.txt");
            Files.writeString(file, "E001|  |2024-01-01\n", StandardCharsets.UTF_8);

            assertThrows(StoreException.class, () -> new TextFileStore(file));
        }
    }

    @Nested
    @DisplayName("编码与转义")
    class Encoding {

        @Test
        @DisplayName("姓名含分隔符 → 拒绝写入，不产生歧义文件")
        void rejectNameWithSeparator(@TempDir Path dir) {
            TextFileStore store = new TextFileStore(dir.resolve("emp.txt"));

            StoreException ex = assertThrows(StoreException.class,
                    () -> store.put("E001", employee("E001", "张|三", "2024-01-01")));
            assertTrue(ex.getMessage().contains("分隔符"));
        }

        @Test
        @DisplayName("姓名含换行符 → 拒绝写入（否则一行变两行，读回来就错乱）")
        void rejectNameWithNewline(@TempDir Path dir) {
            TextFileStore store = new TextFileStore(dir.resolve("emp.txt"));

            StoreException ex = assertThrows(StoreException.class,
                    () -> store.put("E001", employee("E001", "张\n三", "2024-01-01")));
            assertTrue(ex.getMessage().contains("换行符"));
        }

        @Test
        @DisplayName("被拒绝的写入不会污染已有数据")
        void rejectedWriteKeepsOldData(@TempDir Path dir) {
            Path file = dir.resolve("emp.txt");
            TextFileStore store = new TextFileStore(file);
            store.put("E001", employee("E001", "张三", "2024-01-01"));

            assertThrows(StoreException.class,
                    () -> store.put("E002", employee("E002", "李|四", "2024-01-01")));

            TextFileStore reopened = new TextFileStore(file);
            assertEquals(1, reopened.size(), "坏数据不应写入文件");
            assertEquals("张三", reopened.get("E001").getName());
        }

        @Test
        @DisplayName("回归：被拒绝的写入不能让内存留下脏数据")
        void rejectedWriteLeavesNoDirtyState(@TempDir Path dir) {
            Path file = dir.resolve("emp.txt");
            TextFileStore store = new TextFileStore(file);

            // 一次必然失败的写入（姓名含分隔符）
            assertThrows(StoreException.class,
                    () -> store.put("E001", employee("E001", "张|三", "2024-01-01")));

            // 内存里必须什么都没有——初版 bug 会让 E001 留在内存但文件是空的
            assertEquals(0, store.size(), "失败后内存不应残留该记录");
            assertFalse(store.containsKey("E001"), "失败后该工号应可再次使用");

            // 之后用同一工号正常新增应当成功（初版会误报"工号已存在"）
            store.put("E001", employee("E001", "张,三", "2024-01-01"));
            assertEquals(1, store.size());
            assertEquals("张,三", new TextFileStore(file).get("E001").getName(),
                    "重试成功后应正确落盘");
        }

        @Test
        @DisplayName("姓名中含逗号是合法的（我们没用逗号做分隔符）")
        void commaInNameIsFine(@TempDir Path dir) {
            Path file = dir.resolve("emp.txt");
            new TextFileStore(file).put("E001", employee("E001", "张三,别名", "2024-01-01"));

            assertEquals("张三,别名", new TextFileStore(file).get("E001").getName());
        }
    }

    @Nested
    @DisplayName("切换存储：两种实现行为一致")
    class Switchable {

        @Test
        @DisplayName("同一批操作在内存与文件实现上结果相同")
        void sameBehavior(@TempDir Path dir) {
            EmployeeStore memory = new InMemoryStore();
            EmployeeStore file = new TextFileStore(dir.resolve("emp.txt"));

            for (EmployeeStore store : List.of(memory, file)) {
                store.put("E001", employee("E001", "张三", "2024-03-01"));
                store.put("E002", employee("E002", "李四", "2024-01-01"));
            }

            assertEquals(memory.size(), file.size());
            assertEquals(memory.get("E001").getName(), file.get("E001").getName());

            for (EmployeeStore store : List.of(memory, file)) {
                store.remove("E001");
            }
            assertEquals(memory.size(), file.size());
            assertFalse(file.containsKey("E001"));
        }
    }
}