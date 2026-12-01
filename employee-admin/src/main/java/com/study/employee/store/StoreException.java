package com.study.employee.store;

/**
 * 存储层失败（文件读写错误、数据损坏、格式非法）。
 *
 * <p><b>为什么是非受检？</b>这是个真实的权衡，两种做法都有代价：
 *
 * <table border="1">
 *   <caption>两种方案对比</caption>
 *   <tr><th>方案</th><th>好处</th><th>代价</th></tr>
 *   <tr>
 *     <td>受检（{@code extends Exception}）</td>
 *     <td>编译器强制每个调用方想清楚失败时怎么办</td>
 *     <td>接口每个方法都要 {@code throws}；内存实现被迫声明它不抛的异常；
 *         菜单层每一层都要写 {@code throws} 或 {@code catch}</td>
 *   </tr>
 *   <tr>
 *     <td>非受检（本类采用）</td>
 *     <td>接口干净，换实现无需改签名</td>
 *     <td>调用方可能忘记处理</td>
 *   </tr>
 * </table>
 *
 * <p>选非受检的<b>实际理由</b>：
 * <ol>
 *   <li>存储失败在控制台程序里的处理方式只有一种——告诉用户"存不了"+ 原因，
 *       然后让当前操作失败。中间层没有别的决策可做，受检异常逼出来的
 *       {@code throws} 只是噪音。</li>
 *   <li>本项目只允许在 {@code AppConfig}/{@code Main} 这一处选定存储实现，
 *       UI 层通过统一的 {@code catch} 兜住，不会漏。</li>
 * </ol>
 *
 * <p>⚠️ 如果将来接入 Web 层（V0.4），应该在 Controller 统一转换成 HTTP 500，
 * 而不是让异常冒到框架默认处理器。那时可以考虑加一个
 * {@code @ControllerAdvice} 来集中处理。
 */
public class StoreException extends RuntimeException {

    public StoreException(String message) {
        super(message);
    }

    public StoreException(String message, Throwable cause) {
        super(message, cause);
    }
}