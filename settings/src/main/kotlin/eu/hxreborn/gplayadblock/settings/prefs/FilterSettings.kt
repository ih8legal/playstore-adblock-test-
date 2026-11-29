package eu.hxreborn.gplayadblock.settings.prefs

enum class FilterCategory {
    CONTENT,
    ACCOUNT_MENU,
    MANAGE_APPS,
    NAVIGATION,
    PLAY_STORE_UPDATES,
}

enum class MinimumRatings(
    val count: Int,
) {
    TEN(10),
    FIFTY(50),
    ONE_HUNDRED(100),
    FIVE_HUNDRED(500),
    ONE_THOUSAND(1_000),
}

enum class StartTab {
    UNCHANGED,
    GAMES,
    APPS,
    SEARCH,
    BOOKS,
    YOU,
}

enum class FilterSwitch(
    val key: String,
    val category: FilterCategory,
    val hiddenTab: StartTab? = null,
    val experimentalCluster: Int? = null,
    val experimentalCard: Int? = null,
    val experimentalTag: String? = null,
) {
    HIDE_LIVE_OPS("hide_live_ops", FilterCategory.CONTENT),
    HIDE_PRE_REGISTRATION_GAMES("hide_pre_registration_games", FilterCategory.CONTENT),
    HIDE_SEARCH_PROMOTIONS("hide_search_promotions", FilterCategory.CONTENT),
    SORT_SEARCH_RESULTS("sort_search_results", FilterCategory.CONTENT),
    EXP_CLUSTER_216("exp_cluster_216", FilterCategory.CONTENT, experimentalCluster = 216),
    EXP_CLUSTER_106("exp_cluster_106", FilterCategory.CONTENT, experimentalCluster = 106),
    EXP_CLUSTER_141("exp_cluster_141", FilterCategory.CONTENT, experimentalCluster = 141),
    EXP_CLUSTER_142("exp_cluster_142", FilterCategory.CONTENT, experimentalCluster = 142),
    EXP_CLUSTER_90("exp_cluster_90", FilterCategory.CONTENT, experimentalCluster = 90),
    EXP_CLUSTER_140("exp_cluster_140", FilterCategory.CONTENT, experimentalCluster = 140),
    EXP_CARD_63("exp_card_63", FilterCategory.CONTENT, experimentalCard = 63),
    EXP_CARD_88("exp_card_88", FilterCategory.CONTENT, experimentalCard = 88),
    EXP_CARD_133("exp_card_133", FilterCategory.CONTENT, experimentalCard = 133),
    EXP_CARD_103("exp_card_103", FilterCategory.CONTENT, experimentalCard = 103),
    EXP_CLUSTER_164("exp_cluster_164", FilterCategory.CONTENT, experimentalCluster = 164),
    EXP_CARD_108("exp_card_108", FilterCategory.CONTENT, experimentalCard = 108),
    EXP_CARD_105("exp_card_105", FilterCategory.CONTENT, experimentalCard = 105),
    EXP_CARD_116("exp_card_116", FilterCategory.CONTENT, experimentalCard = 116),
    EXP_TAG_WEBTOON("exp_tag_webtoon", FilterCategory.CONTENT, experimentalTag = "COMIC_PRE_READ_WEBTOON"),
    EXP_TAG_MANGA("exp_tag_manga", FilterCategory.CONTENT, experimentalTag = "COMIC_PRE_READ_MANGA"),
    EXP_TAG_EVENTS("exp_tag_events", FilterCategory.CONTENT, experimentalTag = "mid_stream_live_ops_cluster"),
    EXP_TAG_DEALS("exp_tag_deals", FilterCategory.CONTENT, experimentalTag = "hardware_shop_cluster"),
    SUPPRESS_NOTIFICATION_BADGE("suppress_notification_badge", FilterCategory.ACCOUNT_MENU),
    HIDE_HELP("hide_help", FilterCategory.ACCOUNT_MENU),
    HIDE_PERSONALIZATION("hide_personalization", FilterCategory.ACCOUNT_MENU),
    HIDE_PLAY_POINTS_REMINDER("hide_play_points_reminder", FilterCategory.ACCOUNT_MENU),
    HIDE_NOTIFICATIONS("hide_notifications", FilterCategory.ACCOUNT_MENU),
    HIDE_PAYMENTS_AND_SUBSCRIPTIONS("hide_payments_and_subscriptions", FilterCategory.ACCOUNT_MENU),
    HIDE_EXPERIMENTAL_FEATURES("hide_experimental_features", FilterCategory.ACCOUNT_MENU),
    HIDE_LIBRARY("hide_library", FilterCategory.ACCOUNT_MENU),
    HIDE_PLAY_PASS("hide_play_pass", FilterCategory.ACCOUNT_MENU),
    HIDE_PLAY_PROTECT("hide_play_protect", FilterCategory.MANAGE_APPS),
    HIDE_DEVICE_SYNC("hide_device_sync", FilterCategory.MANAGE_APPS),
    HIDE_RATINGS_AND_REVIEWS("hide_ratings_and_reviews", FilterCategory.MANAGE_APPS),
    HIDE_CONTRIBUTIONS("hide_contributions", FilterCategory.MANAGE_APPS),
    HIDE_GAMES_TAB("hide_games_tab", FilterCategory.NAVIGATION, StartTab.GAMES),
    HIDE_APPS_TAB("hide_apps_tab", FilterCategory.NAVIGATION, StartTab.APPS),
    HIDE_BOOKS_TAB("hide_books_tab", FilterCategory.NAVIGATION, StartTab.BOOKS),
    HIDE_YOU_TAB("hide_you_tab", FilterCategory.NAVIGATION, StartTab.YOU),
    MINIMAL_SEARCH_HOME("minimal_search_home", FilterCategory.NAVIGATION),
    BLOCK_STORE_SELF_UPDATES("block_store_self_updates", FilterCategory.PLAY_STORE_UPDATES),
}

data class FilterSettings(
    val enabled: Set<FilterSwitch> = emptySet(),
    val startTab: StartTab = StartTab.UNCHANGED,
    val minimumRatings: MinimumRatings = MinimumRatings.ONE_HUNDRED,
) {
    fun isOn(filter: FilterSwitch): Boolean = filter in enabled

    fun hiddenTabs(): Set<StartTab> = enabled.mapNotNullTo(mutableSetOf(), FilterSwitch::hiddenTab)

    fun with(
        filter: FilterSwitch,
        on: Boolean,
    ): FilterSettings {
        val switched = if (on) enabled + filter else enabled - filter
        val keptStartTab = if (on && filter.hiddenTab == startTab) StartTab.UNCHANGED else startTab
        return copy(enabled = switched, startTab = keptStartTab)
    }

    fun withStartTab(tab: StartTab): FilterSettings =
        if (tab in hiddenTabs()) this else copy(startTab = tab)

    fun differingSwitches(other: FilterSettings): Set<FilterSwitch> =
        (enabled - other.enabled) + (other.enabled - enabled)

    fun changesStreamContent(other: FilterSettings): Boolean =
        differingSwitches(other).any {
            it.category == FilterCategory.CONTENT && it != FilterSwitch.SORT_SEARCH_RESULTS
        }

    fun countDifferences(other: FilterSettings): Int =
        differingSwitches(other).size +
            (if (startTab == other.startTab) 0 else 1) +
            (if (minimumRatings == other.minimumRatings) 0 else 1)
}
