package com.neotv.demo.config

/**
 * 数据源与播放源配置。
 *
 * 1. 影视信息 / 封面：豆瓣 rexxar 移动接口（直连）。
 * 2. 播放源：与旧项目 aifreetvapp 的 API_SITES 配置保持一致（CMS 聚合协议），
 *    在设置页还可以继续追加自己的源，运行时会与内置列表合并后并发查询。
 *    接口约定：
 *      搜索：{api}/api.php/provide/vod/?ac=videolist&wd={关键词}
 *      返回 JSON 的 list[].vod_douban_id 用来和豆瓣 id 对齐；
 *      list[].vod_play_url 用 $$$ 分播放源、# 分集、$ 分「集名,地址」。
 */
data class SourceSite(val key: String, val name: String, val api: String, val detail: String? = null)

/** 用户保存的直播源：id 用于增删，name 展示在设置页，url 为完整 m3u/m3u8 地址 */
data class LiveSourceEntry(val id: String, val name: String, val url: String)

object AppConfig {
    /** 内置聚合源：移植自旧项目配置，全部参与并发查询 */
    val PLAY_SOURCES: List<SourceSite> = listOf(
        SourceSite("ruyi", "如意", "https://cj.rycjapi.com"),
        SourceSite("dyttzy", "电影天堂", "http://caiji.dyttzyapi.com", "http://caiji.dyttzyapi.com"),
        SourceSite("bfzy", "暴风", "https://bfzyapi.com"),
        SourceSite("tyyszy", "天涯", "https://tyyszy.com"),
        SourceSite("xiaomaomi", "小猫咪", "https://zy.xiaomaomi.cc"),
        SourceSite("ffzy", "非凡影视", "http://ffzy5.tv", "http://ffzy5.tv"),
        SourceSite("heimuer", "黑木耳", "https://json.heimuer.xyz", "https://heimuer.tv"),
        SourceSite("zy360", "360", "https://360zy.com"),
        SourceSite("wolong", "卧龙", "https://wolongzyw.com"),
        SourceSite("jisu", "极速", "https://jszyapi.com", "https://jszyapi.com"),
        SourceSite("dbzy", "豆瓣源", "https://dbzy.com"),
        SourceSite("mozhua", "魔爪", "https://mozhuazy.com"),
        SourceSite("mdzy", "魔都", "https://www.mdzyapi.com"),
        SourceSite("zuid", "最大", "https://api.zuidapi.com"),
        SourceSite("yinghua", "樱花", "https://m3u8.apiyhzy.com"),
        SourceSite("baidu", "百度云", "https://api.apibdzy.com"),
        SourceSite("wujin", "无尽", "https://api.wujinapi.me"),
        SourceSite("wwzy", "旺旺短剧", "https://wwzy.tv"),
        SourceSite("ikun", "iKun", "https://ikunzyapi.com"),
    )

    /**
     * 代理通道（来自旧项目 movieService.ts 的 getBaseURL 逻辑）：
     * https://videores.netlify.app/proxy/{encodeURIComponent(原始地址)}
     * 当前网络下部分源域名被 DNS 污染（解析到 2a03:2880 段，连接必超时），
     * 直连与代理通道并发查询、谁先拿到匹配结果用谁，最大程度保证与旧项目命中同一批源。
     */
    const val PROXY_BASE = "https://videores.netlify.app/proxy/"

    /**
     * 公开测试流：当某个影片没匹配到可用播放源时兜底，
     * 也用于直播页默认频道。全部选用国内网络可直连的地址。
     */
    const val DEMO_HLS = "https://sf1-cdn-tos.huoshanstatic.com/obj/media-fe/xgplayer_doc_video/hls/xgplayer-demo.m3u8"
    const val DEMO_HLS_2 = "https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8"
    const val DEMO_MP4 = "https://media.w3.org/2010/05/sintel/trailer.mp4"

    /**
     * 公开直播频道列表（默认直播源，标准 m3u 格式：央视频道 / 卫视频道 / 地方频道 / 电影频道等）：
     * 首次加载成功后写入本地缓存，之后优先用缓存并支持手动/过期刷新；
     * 拉取失败时依次回退到缓存、内置公开测试流。
     */
    const val LIVE_PUBLIC_M3U = "https://live.zbds.top/tv/iptv4.m3u"

    /**
     * 内置预设直播源（设置页可一键切换，与自定义源一样进入列表后即可换频道）。
     * - 宝盒动态源 cs.php：堡盒TV 实际在用的直播接口，返回 m3u（虎牙直播聚合），
     *   实测 723 个频道地址 10/10 可用，是真正能播的源。
     * - 注意：曾试过 bhzb.txt（APK 内置备用清单），但它的频道地址已全部失效，未采用。
     */
    val PRESET_LIVE_SOURCES: List<LiveSourceEntry> = listOf(
        LiveSourceEntry("preset_bh_dynamic", "动态源", "https://bh.bhkj.de5.net/cs.php"),
    )

    /** 已失效的历史直播源地址：命中时自动回退到默认源，避免用户卡在播不出的源上 */
    val DEAD_LIVE_SOURCES = setOf("https://3043.kstore.space/bhvip/bhzb.txt")

    const val DOUBAN_BASE = "https://m.douban.com/rexxar/api/v2/"
    const val DOUBAN_REFERER = "https://m.douban.com/"
    const val UA =
        "Mozilla/5.0 (iPhone; CPU iPhone OS 14_0 like Mac OS X) AppleWebKit/605.1.15 " +
            "(KHTML, like Gecko) Version/14.0 Mobile/15E148 Safari/604.1"

    /** CMS 聚合源请求用的 UA（与旧项目一致，部分站点会拒绝移动端 UA） */
    const val CMS_UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) " +
            "Chrome/122.0.0.0 Safari/537.36"

    /** 豆瓣分类 Tab：url 对应 rexxar 的 subject/recent_hot/{url} */
    data class DoubanTab(val title: String, val url: String, val category: String, val type: String, val limit: Int = 20)

    val DOUBAN_TABS = listOf(

        DoubanTab("电影", "movie", "热门", "全部"),
        DoubanTab("国产剧", "tv", "tv", "tv_domesti"),
        DoubanTab("欧美剧", "tv", "tv", "tv_american"),
        DoubanTab("综艺", "tv", "show", "show"),
        DoubanTab("日剧", "tv", "tv", "tv_japanese"),
        DoubanTab("韩剧", "tv", "tv", "tv_korean"),
        DoubanTab("动画", "tv", "tv", "tv_animation"),
        DoubanTab("纪录片", "tv", "tv", "tv_documentary"),
    )

    // ---- 开源仓库（GitHub 源 + Gitee 同步镜像）----
    const val REPO_OWNER = "YUN73R"
    const val REPO_NAME = "NeoTV"

    /**
     * App 内自更新的版本清单地址（用户不可见，内置在 App 里）。
     * 项目根目录的 version.json 和 app-release.apk 已上传到 Gitee 仓库 main 分支。
     */
    const val UPDATE_INFO_URL = "https://gitee.com/$REPO_OWNER/$REPO_NAME/raw/main/version.json"
}
