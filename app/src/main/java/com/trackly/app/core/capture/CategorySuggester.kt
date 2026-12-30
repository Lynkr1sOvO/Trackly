package com.trackly.app.core.capture

import com.trackly.app.core.model.AccountType
import com.trackly.app.core.model.CategoryType
import com.trackly.app.core.model.TransactionType

/**
 * 推荐的分类。分类按预置分类的图标 key 找（用户改过分类名也认得出）；
 * 子分类按预置子分类列表里的序号找（见 DefaultData 里的 seed_sub_* 数组），名称按当前语言取。
 */
data class CategoryHint(val type: CategoryType, val iconKey: String, val subcategoryIndex: Int? = null)

/** 按商户名关键词推荐分类，按支付方式推荐账户类型。都是纯函数。 */
object CategorySuggester {

    private class Rule(val iconKey: String, val subcategoryIndex: Int?, val keywords: List<String>)

    private fun rule(iconKey: String, subcategoryIndex: Int?, vararg keywords: String) =
        Rule(iconKey, subcategoryIndex, keywords.map { it.lowercase() })

    // 顺序就是优先级：具体的放前面（“美团外卖”先于“超市”之类的泛称）。
    // 子分类序号对应 seed_sub_* 数组：餐饮 0 早餐 1 午餐 2 晚餐 3 夜宵 4 外卖 5 买菜 6 水果 7 零食 8 饮品 9 聚餐……
    private val expenseRules = listOf(
        rule("restaurant", 4, "美团外卖", "饿了么", "外卖"),
        rule(
            "restaurant", 8, "瑞幸", "luckin", "星巴克", "starbucks", "喜茶", "奈雪", "蜜雪冰城", "茶百道",
            "古茗", "霸王茶姬", "库迪", "manner", "咖啡", "奶茶", "茶饮",
        ),
        rule("restaurant", 5, "盒马", "叮咚买菜", "朴朴", "美团买菜", "菜市场", "生鲜"),
        rule("restaurant", 6, "百果园", "水果", "果园"),
        rule("restaurant", 7, "良品铺子", "三只松鼠", "来伊份", "零食"),
        rule("bus", 2, "滴滴", "高德打车", "曹操出行", "t3出行", "花小猪", "如祺", "出租", "网约车"),
        rule("bus", 0, "地铁", "轨道交通", "metro"),
        rule("bus", 1, "公交", "巴士"),
        rule("bus", 3, "哈啰", "青桔", "美团单车", "单车"),
        rule("bus", 4, "中国石化", "中石化", "中国石油", "中石油", "壳牌", "加油"),
        rule("bus", 5, "停车"),
        rule("bus", 6, "12306", "铁路"),
        rule("bus", 7, "航空", "机票"),
        rule("travel", 1, "酒店", "宾馆", "民宿", "携程", "飞猪", "去哪儿", "同程"),
        rule("travel", 2, "门票", "景区"),
        rule(
            "basket", 0, "便利店", "超市", "7-eleven", "7-11", "全家", "罗森", "美宜佳", "沃尔玛", "永辉",
            "物美", "大润发", "山姆", "华润万家", "家乐福",
        ),
        rule("basket", 4, "顺丰", "中通", "圆通", "韵达", "申通", "京东物流", "菜鸟", "快递"),
        rule("basket", 3, "理发", "美发"),
        rule("phone", 0, "中国移动", "中国联通", "中国电信", "话费"),
        rule("phone", 1, "宽带"),
        rule("home", 4, "国家电网", "南方电网", "电费"),
        rule("home", 3, "水务", "自来水", "水费"),
        rule("home", 5, "燃气"),
        rule("home", 2, "物业"),
        rule("home", 0, "房租", "自如"),
        rule(
            "movie", 2, "腾讯视频", "爱奇艺", "优酷", "芒果tv", "哔哩哔哩", "bilibili", "网易云音乐", "qq音乐",
            "酷狗", "会员",
        ),
        rule("movie", 0, "猫眼", "淘票票", "影城", "影院", "电影"),
        rule("movie", 1, "steam", "游戏"),
        rule("movie", 5, "健身", "运动", "球馆", "游泳"),
        rule("medical", 1, "大药房", "药房", "药店", "医药"),
        rule("medical", 2, "体检"),
        rule("medical", 0, "医院", "诊所", "卫生院"),
        rule("school", 2, "书店", "当当", "图书"),
        rule("school", 1, "网课", "课程", "培训"),
        rule("shopping_bag", 0, "优衣库", "zara", "h&m"),
        rule("shopping_bag", 2, "华为商城", "小米商城"),
        rule("shopping_bag", null, "淘宝", "天猫", "京东", "拼多多", "唯品会", "抖音商城"),
    )

    /** 一般的餐厅：按时间推荐早餐、午餐、晚餐或夜宵。 */
    private val restaurants = listOf(
        "餐厅", "饭店", "食堂", "面馆", "快餐", "小吃", "火锅", "烧烤", "寿司", "麦当劳", "肯德基", "kfc",
        "必胜客", "汉堡王", "老乡鸡", "餐饮",
    )

    /** @param hour 付款时刻（0–23），用来区分三餐 */
    fun suggest(type: TransactionType, kind: PageKind, merchant: String, hour: Int): CategoryHint? {
        if (kind == PageKind.REFUND) return CategoryHint(CategoryType.INCOME, "refund")
        if (type != TransactionType.EXPENSE) return null
        val name = merchant.lowercase()
        if (name.isBlank()) return null
        expenseRules.firstOrNull { rule -> rule.keywords.any { it in name } }?.let {
            return CategoryHint(CategoryType.EXPENSE, it.iconKey, it.subcategoryIndex)
        }
        if (restaurants.any { it in name }) {
            val meal = when (hour) {
                in 5..9 -> 0
                in 10..14 -> 1
                in 15..20 -> 2
                else -> 3
            }
            return CategoryHint(CategoryType.EXPENSE, "restaurant", meal)
        }
        return null
    }

    /** 支付方式里看得出卡种就按卡种，否则按付款 App 推荐对应的钱包账户。 */
    fun accountType(app: PaymentApp, method: String): AccountType? = when {
        listOf("信用卡", "花呗", "白条", "信用购").any { it in method } -> AccountType.CREDIT_CARD
        listOf("储蓄卡", "借记卡", "银行卡", "银行").any { it in method } -> AccountType.DEBIT_CARD
        app == PaymentApp.WECHAT -> AccountType.WECHAT
        app == PaymentApp.ALIPAY -> AccountType.ALIPAY
        else -> null
    }
}
