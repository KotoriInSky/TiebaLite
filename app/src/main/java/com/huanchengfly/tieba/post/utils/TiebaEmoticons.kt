package com.huanchengfly.tieba.post.utils

/**
 * The emoticons of Tieba itself that Baidu's picture server offers. The emoji shared with other
 * Baidu products (`shoubai_emoji_face_*`) are left out on purpose.
 */
object TiebaEmoticons {
    private val NAMES: Map<Int, String> = mapOf(
        1 to "呵呵", 2 to "哈哈", 3 to "吐舌", 4 to "啊", 5 to "酷",
        6 to "怒", 7 to "开心", 8 to "汗", 9 to "泪", 10 to "黑线",
        11 to "鄙视", 12 to "不高兴", 13 to "真棒", 14 to "钱", 15 to "疑问",
        16 to "阴险", 17 to "吐", 18 to "咦", 19 to "委屈", 20 to "花心",
        21 to "呼~", 22 to "笑眼", 23 to "冷", 24 to "太开心", 25 to "滑稽",
        26 to "勉强", 27 to "狂汗", 28 to "乖", 29 to "睡觉", 30 to "惊哭",
        31 to "升起", 32 to "惊讶", 33 to "喷", 34 to "爱心", 35 to "心碎",
        36 to "玫瑰", 37 to "礼物", 38 to "彩虹", 39 to "星星月亮", 40 to "太阳",
        41 to "钱币", 42 to "灯泡", 43 to "茶杯", 44 to "蛋糕", 45 to "音乐",
        46 to "haha", 47 to "胜利", 48 to "大拇指", 49 to "弱", 50 to "OK",
        61 to "哼", 62 to "吃瓜", 63 to "扔便便", 64 to "惊恐", 65 to "哎呦",
        66 to "小乖", 67 to "捂嘴笑", 68 to "你懂的", 69 to "what", 70 to "酸爽",
        71 to "呀咩爹", 72 to "笑尿", 73 to "挖鼻", 74 to "犀利", 75 to "小红脸",
        76 to "懒得理", 77 to "沙发", 78 to "手纸", 79 to "香蕉", 80 to "便便",
        81 to "药丸", 82 to "红领巾", 83 to "蜡烛", 84 to "三道杠", 85 to "暗中观察",
        86 to "吃瓜", 87 to "喝酒", 88 to "嘿嘿嘿", 89 to "噗", 90 to "困成狗",
        91 to "微微一笑", 92 to "托腮", 93 to "摊手", 94 to "柯基暗中观察", 95 to "欢呼",
        96 to "炸药", 97 to "突然兴奋", 98 to "紧张", 99 to "黑头瞪眼", 100 to "黑头高兴",
        101 to "不跟丑人说话", 125 to "奥特曼", 126 to "不听", 127 to "干饭", 128 to "望远镜",
        129 to "菜狗", 130 to "老虎", 131 to "嗷呜", 132 to "烟花", 133 to "香槟",
        134 to "文字啊", 135 to "文字对", 136 to "鼠1", 137 to "鼠2",
    )

    /** Names that are no longer offered but still appear in posts. */
    private val OLD_NAMES: Map<String, Int> = mapOf("生气" to 31)

    // The order of the official client, followed by the ones it no longer offers.
    // 62 is an older picture for the name of 86, which is the one the name stands for.
    private val PANEL_ORDER: List<Int> = listOf(
        1, 2, 3, 24, 22, 20, 66, 28, 67, 25, 68, 12, 6, 8, 10, 9,
        13, 33, 30, 16, 11, 5, 4, 27, 69, 15, 70, 71, 19, 32, 29, 72,
        73, 17, 74, 75, 76, 26, 7, 14, 18, 21, 23, 31, 97, 100, 95, 88,
        91, 86, 92, 93, 90, 85, 94, 87, 89, 98, 96, 133, 99, 128, 126, 127,
        130, 131, 136, 137, 134, 135, 132, 129, 125, 34, 35, 36, 37, 38, 40, 39,
        41, 43, 44, 48, 47, 46, 50, 77, 78, 79, 80, 81, 82, 83, 84, 45,
        42, 49, 61, 63, 64, 65, 101,
    )

    fun idOf(number: Int): String = "image_emoticon$number"

    val ids: List<String> = NAMES.keys.map(::idOf)

    val panel: List<Emoticon> = PANEL_ORDER.map { Emoticon(idOf(it), NAMES.getValue(it)) }

    /** The ID for each name that can appear in a post. */
    val idsByName: Map<String, String> =
        (NAMES.entries.associate { (number, name) -> name to number } + OLD_NAMES)
            .mapValues { (_, number) -> idOf(number) }

    fun pictureUrl(id: String): String =
        "https://tb3.bdstatic.com/tb/editor/images/client/$id.png"
}
