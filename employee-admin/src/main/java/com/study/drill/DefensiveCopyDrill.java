package com.study.drill;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 防御性拷贝的六种形态与它们的边界。
 *
 * <pre>
 * javac -encoding UTF-8 -d out src\DefensiveCopyDrill.java
 * java -cp out DefensiveCopyDrill
 * </pre>
 *
 * <p><b>先记一句话</b>：防御性拷贝只保护「容器」本身，不保护「容器里的元素」。
 * 要连元素一起保护，必须深拷贝——代价大得多，绝大多数情况不需要。
 */
public class DefensiveCopyDrill {

    public static void main(String[] args) {
        section("0. 不拷贝会怎样（反面例子）");
        noCopy();

        section("1. new ArrayList<>(...)  —— 最常用，可读可写副本");
        shallowCopyList();

        section("2. List.copyOf(...)  —— 不可变副本，调用方改不了");
        immutableCopy();

        section("3. Collections.unmodifiableList(...) —— 只读视图，不是副本");
        unmodifiableView();

        section("4. 浅拷贝的边界：容器安全了，元素没有");
        shallowNotDeep();

        section("5. 深拷贝：连元素一起复制");
        deepCopy();

        section("6. 入参也要拷贝（inbound copy）");
        inboundCopy();

        section("7. 数组、Map、可变日期对象各自的拷贝方式");
        otherTypes();
    }

    private static void section(String title) {
        System.out.println();
        System.out.println("===== " + title + " =====");
    }

    // ---------- 0. 不拷贝 ----------
    /** 反面例子：直接把内部集合暴露出去。 */
    private static class BadStore {
        private final List<String> data = new ArrayList<>(List.of("a", "b"));

        // ❌ 直接返回内部集合的引用
        List<String> findAll() {
            return data;
        }
    }

    private static void noCopy() {
        BadStore store = new BadStore();
        List<String> got = store.findAll();
        System.out.println("  拿到时: " + got);

        got.clear();                       // 调用方一句 clear
        System.out.println("  调用 clear() 之后，内部数据 = " + store.findAll());
        System.out.println("  ⚠️ 内部数据被外部清空了 —— 这就是必须拷贝的原因");
    }

    // ---------- 1. new ArrayList<> 浅拷贝 ----------
    /** 项目 `InMemoryStore.findAll()` 的做法。 */
    private static class ArrayListStore {
        private final Map<String, String> data = new LinkedHashMap<>();

        ArrayListStore() {
            data.put("E001", "张三");
            data.put("E002", "李四");
        }

        List<String> findAll() {
            return new ArrayList<>(data.values());   // ✅ 复制一份
        }
    }

    private static void shallowCopyList() {
        ArrayListStore store = new ArrayListStore();
        List<String> got = store.findAll();
        System.out.println("  拿到时: " + got);

        got.clear();
        System.out.println("  调用 clear() 之后，内部数据 = " + store.findAll() + "  ✅ 没被影响");

        got = store.findAll();
        got.add("外部乱加");
        got.remove(0);
        System.out.println("  外部增删后 内部 = " + store.findAll() + "  ✅ 依然没被影响");
    }

    // ---------- 2. List.copyOf ----------
    /**
     * {@code List.copyOf} 返回<b>不可变</b>副本（Java 10+）。
     *
     * <p>比 {@code new ArrayList<>()} 更严格：调用方连 {@code add} 都不许调，
     * 直接抛 {@code UnsupportedOperationException}。
     */
    private static void immutableCopy() {
        List<String> original = new ArrayList<>(List.of("a", "b"));
        List<String> copy = List.copyOf(original);

        System.out.println("  List.copyOf 结果 = " + copy);
        try {
            copy.add("c");
        } catch (UnsupportedOperationException e) {
            System.out.println("  ⚠️ copy.add() 抛 UnsupportedOperationException（副本不可变）");
        }
        System.out.println("  原列表仍可改: " + (original.add("c") && true) + "，现在 = " + original);
        System.out.println();
        System.out.println("  List.copyOf 的两个细节：");
        System.out.println("    · 不接受 null 元素 → 会抛 NullPointerException");
        try {
            List.copyOf(Arrays.asList("a", null));
        } catch (NullPointerException e) {
            System.out.println("    · 实测：List.copyOf([a, null]) → NullPointerException");
        }
    }

    // ---------- 3. unmodifiableList ----------
    /**
     * ⚠️ {@code Collections.unmodifiableList} 返回的是<b>视图</b>，不是副本。
     *
     * <p>它只把"写操作"堵住，底层数据仍然是同一个。原集合一变，视图跟着变。
     */
    private static void unmodifiableView() {
        List<String> original = new ArrayList<>(List.of("a", "b"));
        List<String> view = Collections.unmodifiableList(original);

        System.out.println("  原始 = " + original);
        System.out.println("  视图 = " + view);

        original.add("c");                 // 改原集合
        System.out.println("  original.add(\"c\") 之后：");
        System.out.println("    原始 = " + original);
        System.out.println("    视图 = " + view + "   ⚠️ 视图跟着变了（它是视图不是副本）");

        try {
            view.add("d");
        } catch (UnsupportedOperationException e) {
            System.out.println("  但从视图写入会被拦住 → UnsupportedOperationException");
        }
        System.out.println();
        System.out.println("  ★ 结论：要「防外部修改」用 new ArrayList<>(...)；");
        System.out.println("    要「禁止任何人写」用 List.copyOf(...)；");
        System.out.println("    unmodifiableList 适合「只读展示内部数据」的场景。");
    }

    // ---------- 4. 浅拷贝的边界 ----------
    /** 浅拷贝只复制「引用」，元素对象还是同一个。 */
    private static void shallowNotDeep() {
        // 用一个可变的小对象演示
        class Tag {
            String name;

            Tag(String name) {
                this.name = name;
            }

            @Override
            public String toString() {
                return name;
            }
        }

        List<Tag> inner = new ArrayList<>(List.of(new Tag("原值")));
        List<Tag> copy = new ArrayList<>(inner);        // 浅拷贝

        System.out.println("  拷贝前 inner = " + inner + "  copy = " + copy);

        copy.get(0).name = "被外部改了";                 // 改的是元素对象
        System.out.println("  copy.get(0).name = \"被外部改了\" 之后：");
        System.out.println("    copy  = " + copy);
        System.out.println("    inner = " + inner + "   ⚠️ 内部也被改了！");

        System.out.println();
        System.out.println("  ★ 浅拷贝保护的是「列表结构」，不是「列表里的对象」");
        System.out.println("    本项目正是因为这一点，updateName 才能通过引用改到 store 里的对象");
    }

    // ---------- 5. 深拷贝 ----------
    /** 深拷贝：连元素对象一起复制。 */
    private static void deepCopy() {
        class Tag {
            String name;

            Tag(String name) {
                this.name = name;
            }

            Tag copy() {
                return new Tag(this.name);      // 关键：造一个新对象
            }

            @Override
            public String toString() {
                return name;
            }
        }

        List<Tag> inner = new ArrayList<>(List.of(new Tag("原值")));

        // 深拷贝：逐个复制元素
        List<Tag> deep = new ArrayList<>();
        for (Tag t : inner) {
            deep.add(t.copy());
        }

        deep.get(0).name = "被外部改了";
        System.out.println("  深拷贝后改 deep[0]：");
        System.out.println("    deep  = " + deep);
        System.out.println("    inner = " + inner + "   ✅ 完全隔离");

        System.out.println();
        System.out.println("  ★ 代价：每个元素都要复制一次，元素里还有引用类型的要递归下去");
        System.out.println("    本项目不需要深拷贝——业务上就该共享同一个 Employee 对象");
    }

    // ---------- 6. 入参拷贝 ----------
    /**
     * 防御性拷贝是<b>双向</b>的：不只出口要拷，入口也要拷。
     *
     * <p>如果把调用方传进来的集合直接存成字段，调用方之后改它，
     * 你的内部数据就跟着变了。
     */
    private static class InboundBad {
        private final List<String> data;

        /** ❌ 直接保存调用方的集合引用 */
        InboundBad(List<String> items) {
            this.data = items;
        }

        List<String> snapshot() {
            return new ArrayList<>(data);
        }
    }

    private static class InboundGood {
        private final List<String> data;

        /** ✅ 构造时复制一份 */
        InboundGood(List<String> items) {
            this.data = new ArrayList<>(items);
        }

        List<String> snapshot() {
            return new ArrayList<>(data);
        }
    }

    private static void inboundCopy() {
        List<String> callerList = new ArrayList<>(List.of("a", "b"));

        InboundBad bad = new InboundBad(callerList);
        InboundGood good = new InboundGood(callerList);

        callerList.add("调用方后来加的");        // 调用方改自己那个列表

        System.out.println("  调用方列表          = " + callerList);
        System.out.println("  InboundBad.snapshot = " + bad.snapshot() + "   ⚠️ 被外部影响了");
        System.out.println("  InboundGood.snapshot= " + good.snapshot() + "   ✅ 隔离");
    }

    // ---------- 7. 其它类型 ----------
    private static void otherTypes() {
        System.out.println("--- 数组 ---");
        int[] arr = {1, 2, 3};
        int[] copy = arr.clone();              // 或 Arrays.copyOf(arr, arr.length)
        copy[0] = 999;
        System.out.println("  clone() 后改 copy[0]: arr=" + Arrays.toString(arr)
                + " copy=" + Arrays.toString(copy) + "  ✅ 独立");

        System.out.println();
        System.out.println("--- Map ---");
        Map<String, String> map = new HashMap<>();
        map.put("k", "v");
        Map<String, String> mapCopy = new HashMap<>(map);   // 构造器复制
        mapCopy.put("k2", "v2");
        System.out.println("  原 map = " + map + "  副本 = " + mapCopy + "  ✅ 独立");
        Map<String, String> mapImmutable = Map.copyOf(map);
        System.out.println("  Map.copyOf 结果 = " + mapImmutable + "（不可变）");

        System.out.println();
        System.out.println("--- 可变日期对象：Date 必须拷，LocalDate 不用 ---");
        Date d = new Date(0L);
        Date dCopy = new Date(d.getTime());     // Date 可变，必须复制
        dCopy.setTime(86400000L);
        System.out.println("  Date 复制后：原=" + d.getTime() + " 副本=" + dCopy.getTime() + "  ✅ 独立");

        System.out.println();
        System.out.println("  但本项目用的 LocalDate 是不可变类：");
        System.out.println("    LocalDate d = LocalDate.of(2024,1,1);");
        System.out.println("    d.plusDays(1)  → 返回新对象，d 本身不变");
        System.out.println("    → 所以 Employee.getHireDate() 直接返回引用就够了，无需拷贝");
        System.out.println();
        System.out.println("--- String 同理 ---");
        System.out.println("    String 不可变，Employee.getEmployeeNo() 直接返回引用就安全");

        System.out.println();
        System.out.println("===== 判断口诀 =====");
        System.out.println("  返回的字段是「可变容器」→ 要拷贝（List/Map/数组）");
        System.out.println("  返回的字段是「不可变对象」→ 不用拷（String/LocalDate/Integer/枚举）");
        System.out.println("  元素里含可变对象且不想共享 → 深拷贝");
        System.out.println("  构造参数是可变容器 → 入口也要拷贝");
    }
}