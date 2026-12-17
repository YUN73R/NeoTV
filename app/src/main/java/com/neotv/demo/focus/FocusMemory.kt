package com.neotv.demo.focus

/**
 * 焦点记忆容器（普通对象，不是 Compose State）。
 *
 * 为什么不用 State：焦点每次移动都 setContent，若用 State 会导致整个页面树重组——
 * TV 上每按一次方向键全屏重组，明显卡顿。这里用普通对象，写入不触发重组；
 * 只在进入页面时读一次快照来决定恢复目标。
 */
class FocusMemory(var currentId: String? = null) {
    /** 进入页面时取快照，之后焦点移动不再影响已取到的目标 */
    fun snapshot(): String? = currentId
}
