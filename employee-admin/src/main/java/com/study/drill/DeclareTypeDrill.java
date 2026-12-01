package com.study.drill;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 实验：为什么字段声明成接口 Map，而不是具体类 LinkedHashMap。
 *
 * <pre>
 * javac -encoding UTF-8 -d out src\DeclareTypeDrill.java
 * java -cp out DeclareTypeDrill
 * </pre>
 *
 * <p>核心一句话：<b>声明类型决定"你被允许调用什么"，实现类型决定"实际怎么执行"。</b>
 */
public class DeclareTypeDrill {

    // ============================================================
    // 写法 A：声明成具体类 LinkedHashMap
    // ============================================================
    /**
     * ⚠️ 这样写会把「用哪个实现」写死在类型里。
     *
     * <p>编译器因此认为这个字段永远是 LinkedHashMap，于是<b>允许</b>你调用
     * JDK 21 新增的 {@code putFirst} / {@code putLast} / {@code reversed}
     * 这些 LinkedHashMap 独有（准确说是 SequencedMap）的方法。
     */
    private final LinkedHashMap<String, String> concreteType = new LinkedHashMap<>();

    // ============================================================
    // 写法 B：声明成接口 Map（本项目 InMemoryStore 的做法）
    // ============================================================
    /**
     * ✅ 这样写只说"我需要一个键值容器"，不承诺是哪个实现。
     *
     * <p>代价是<b>不能</b>调用 LinkedHashMap 独有的方法——编译器直接拦住你。
     * 这不是限制，是保护：它强迫你只用 Map 契约里的 14 个方法，
     * 代码因此可以在任何 Map 实现之间自由切换。
     */
    private final Map<String, String> interfaceType = new LinkedHashMap<>();

    public static void main(String[] args) {
        DeclareTypeDrill d = new DeclareTypeDrill();

        section("1. 两种写法都能正常存取");
        d.concreteType.put("E001", "张三");
        d.interfaceType.put("E001", "张三");
        System.out.println("  concreteType = " + d.concreteType);
        System.out.println("  interfaceType = " + d.interfaceType);
        System.out.println("  → 日常使用时看不出任何区别");

        section("2. 差别一：能调用的方法不一样");
        // 下面这行能编译（LinkedHashMap 在 JDK 21 有 putFirst）
        d.concreteType.putFirst("E000", "插到最前面");
        System.out.println("  concreteType.putFirst(...) 调用成功 → " + d.concreteType);

        // 下面这行【故意注释掉】——取消注释就会编译失败：
        // d.interfaceType.putFirst("E000", "插到最前面");
        // 错误: 找不到符号  符号: 方法 putFirst(String,String)  位置: 接口 Map
        System.out.println("  interfaceType.putFirst(...) → 编译不通过（Map 里没这个方法）");
        System.out.println("  ⚠️ 这不是坏事：它替你挡住了「依赖实现细节」的写法");

        section("3. 差别二：换实现时，报错范围天差地别");
        System.out.println("  情景：哪天想把 LinkedHashMap 换成 HashMap（不再需要保序）");
        System.out.println();
        System.out.println("  写法 A（声明成 LinkedHashMap）：");
        System.out.println("    改一行类型还不够——凡是调过 putFirst/putLast/reversed 的地方");
        System.out.println("    全部编译失败，可能散落在十几个方法里，只能一处一处找");
        System.out.println();
        System.out.println("  写法 B（声明成 Map）：");
        System.out.println("    只改右边 new 的那一处：");
        System.out.println("      Map<String,String> x = new HashMap<>();   ← 只改这里");
        System.out.println("    左边声明一个字符都不用动，其余代码零改动");

        section("4. 实测：写法 B 换实现，代码完全不用改");
        Map<String, String> switched = new LinkedHashMap<>();
        switched.put("E003", "丙");
        switched.put("E001", "甲");
        switched.put("E002", "乙");
        System.out.println("  LinkedHashMap 顺序 = " + switched.keySet());

        // 只改这一行：LinkedHashMap → HashMap
        switched = new HashMap<>();
        switched.put("E003", "丙");
        switched.put("E001", "甲");
        switched.put("E002", "乙");
        System.out.println("  HashMap       顺序 = " + switched.keySet() + "   ← 顺序变了");
        System.out.println("  但 put/get/keySet 这些调用代码，一个字都没改");

        section("5. 那为什么不干脆全都写 Map？");
        System.out.println("  反过来看：什么时候该写具体类型？");
        System.out.println("  · 你真的需要那个实现独有的能力（比如 putFirst）→ 写具体类型");
        System.out.println("  · 你的方法返回值/字段只用于接口能力 → 写接口");
        System.out.println();
        System.out.println("  本项目 InMemoryStore 的 data 字段只做 put/get/remove/keySet，");
        System.out.println("  Map 契约全都覆盖了，所以声明成 Map 更合适。");

        section("6. 关键区分：左边和右边管的事不同");
        System.out.println("  Map<String, Employee> store = new LinkedHashMap<>();");
        System.out.println("  └──── 左边：类型声明 ────┘   └──── 右边：实际创建 ────┘");
        System.out.println();
        System.out.println("  左边 = 编译器视角：这个变量「是什么类型」，能用哪些方法");
        System.out.println("  右边 = 运行时视角：内存里实际造出来的是哪个类的对象");
        System.out.println();
        System.out.println("  ★ 用接口做左边，是为了让「编译期约束」尽量宽松；");
        System.out.println("    用具体类做右边，是因为「运行期必须有人真的干活」。");
        System.out.println("    两者不是重复，是分工。");
    }

    private static void section(String title) {
        System.out.println();
        System.out.println("===== " + title + " =====");
    }
}