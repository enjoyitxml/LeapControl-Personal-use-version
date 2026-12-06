package com.leapcontrol.app

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 「我的」页页脚的作者联系方式（2026-12-06 用户要求）。
 *
 * 用户的原话是「完整版和公开版我的页面最下面留一个我的 QQ 信息」——
 * 这条需求唯一的风险就是「只在某一版显示」，所以钉两件事：
 * 1. 文案只有一份常量，别哪天在两版里各写一句、悄悄分叉；
 * 2. 页面上确实渲染了它，且渲染处不带 `PERSONAL_EDITION` 分支。
 *
 * 全部是源码断言：单测只跑 `full` 变体，`personal` 那一支在测试进程里走不到。
 */
class ProfileFooterTest {

    private val root: File = generateSequence(File(requireNotNull(System.getProperty("user.dir")))) {
        it.parentFile
    }.first { File(it, "app").isDirectory }

    private val profileSrc = File(
        root,
        "app/src/main/java/com/leapcontrol/app/ui/ProfileScreen.kt",
    ).readText()

    private val contact = "作者QQ：1152428830，一起交流学习"

    @Test
    fun `页脚联系方式只有一份文案`() {
        assertEquals(
            "「我的」页的 QQ 文案应只有常量里那一份",
            1,
            Regex(Regex.escape(contact)).findAll(profileSrc).count(),
        )
        assertTrue(
            "常量没定义在 ProfileScreen.kt 里",
            profileSrc.contains("private const val AUTHOR_CONTACT: String = \"$contact\""),
        )
    }

    @Test
    fun `页脚在两种版本里都渲染`() {
        assertTrue("页脚没有渲染到界面上", profileSrc.contains("text = AUTHOR_CONTACT,"))
        // 渲染处（往下 400 字符内就是这一行 Text 的参数）不许出现版本开关：
        // 一旦有人套上 if (PERSONAL_EDITION)，公开版或完整版就会静默丢掉这行联系方式。
        val useAt = profileSrc.indexOf("text = AUTHOR_CONTACT,")
        val block = profileSrc.substring(useAt, minOf(profileSrc.length, useAt + 400))
        assertTrue(
            "页脚渲染处带了版本开关，两版必须都显示",
            !block.contains("PERSONAL_EDITION"),
        )
    }
}
