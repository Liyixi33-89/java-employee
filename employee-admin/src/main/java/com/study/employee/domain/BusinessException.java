package com.study.employee.domain;

/**
 * 业务规则被违反。<b>非受检异常</b>（继承 {@code RuntimeException}）。
 *
 * <p>为什么是非受检（V0.2 补充说明）：
 * <ul>
 *   <li>受检异常要求每一层都 {@code throws} 声明或 {@code catch}。中间层
 *       （菜单、控制器）实际什么都做不了，只能被迫传递声明，代码被淹没。</li>
 *   <li>业务规则违反（工号重复、姓名为空）属于"调用方用错了"，
 *       应该在调用前用校验避免，而不是靠 catch 兜。</li>
 *   <li>与后续 Spring 事务一致：只有非受检异常才触发回滚。</li>
 * </ul>
 *
 * <p>对比 V0.2 新引入的 {@link com.study.employee.store.StoreException}：
 * 那是"外部环境出问题"（文件写不进去、内容损坏），调用方必须做决策，
 * 但仍设计成非受检——理由见该类的注释。
 */
public class BusinessException extends RuntimeException {

    public BusinessException(String message) {
        super(message);
    }

    public BusinessException(String message, Throwable cause) {
        super(message, cause);
    }
}