package eu.hxreborn.gplayadblock.full

import eu.hxreborn.gplayadblock.hook.PresentationClassifier
import eu.hxreborn.gplayadblock.hook.PresentationClassifierTest.AdMetadata
import eu.hxreborn.gplayadblock.hook.PresentationClassifierTest.AppCard
import eu.hxreborn.gplayadblock.hook.PresentationClassifierTest.ByteString
import eu.hxreborn.gplayadblock.hook.PresentationClassifierTest.Card
import eu.hxreborn.gplayadblock.hook.PresentationClassifierTest.Cluster
import eu.hxreborn.gplayadblock.hook.PresentationClassifierTest.GenericPayload
import eu.hxreborn.gplayadblock.hook.PresentationClassifierTest.Presentation
import eu.hxreborn.gplayadblock.hook.ProtoEditor
import eu.hxreborn.gplayadblock.settings.prefs.FilterSwitch
import eu.hxreborn.gplayadblock.settings.prefs.ShelfMatch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Field

class FullRemovalPolicyTest {
    private val sponsored =
        PresentationClassifier(
            presentationKindField = field<Presentation>("kind"),
            presentationPayloadField = field<Presentation>("payload"),
            clusterCaseField = field<Cluster>("case"),
            clusterPayloadField = field<Cluster>("payload"),
            clusterServerLogsField = field<Cluster>("serverLogs"),
            byteStringToByteArrayMethod = ByteString::class.java.getDeclaredMethod("toByteArray"),
            protobufToByteArrayMethod = GenericPayload::class.java.getDeclaredMethod("toByteArray"),
            cardKindField = field<Card>("kind"),
            cardPayloadField = field<Card>("payload"),
            cardAdMetadataFields =
                mapOf(
                    AppCard::class.java to listOf(field<AppCard>("itemAdInfo")),
                ),
            adPresenceField = field<AdMetadata>("bitField"),
        )

    private fun policy(
        hideLiveOps: Boolean = false,
        hidePreRegistrationGames: Boolean = false,
        hideSearchPromotions: Boolean = false,
        shelfClusters: Set<Int> = emptySet(),
        shelfMarkers: Set<String> = emptySet(),
    ) = FullRemovalPolicy(
        sponsored = sponsored,
        presentationKindField = field<Presentation>("kind"),
        presentationPayloadField = field<Presentation>("payload"),
        clusterCaseField = field<Cluster>("case"),
        clusterServerLogsField = field<Cluster>("serverLogs"),
        byteStringToByteArrayMethod = ByteString::class.java.getDeclaredMethod("toByteArray"),
        cardKindField = field<Card>("kind"),
        cardPayloadField = field<Card>("payload"),
        protobufToByteArrayMethod = GenericPayload::class.java.getDeclaredMethod("toByteArray"),
        hideLiveOps = hideLiveOps,
        hidePreRegistrationGames = hidePreRegistrationGames,
        hideSearchPromotions = hideSearchPromotions,
        shelfClusters = shelfClusters,
        shelfMarkers = shelfMarkers,
    )

    private val everyFilterOn =
        policy(hideLiveOps = true, hidePreRegistrationGames = true, hideSearchPromotions = true)

    @Test
    fun `with every content filter off it removes what the sponsored classifier removes`() {
        val off = policy()
        val samples =
            listOf(
                cluster(69),
                cluster(109),
                cluster(2, serverLogs = "searchpage_ads_slot_1_mdp"),
                cluster(2, serverLogs = "promotion_3000000d51_pre_registration_games"),
                cluster(67, serverLogs = "search_quality_cluster_COLLAPSED_DEV_SUCCESS_CLUSTER_0"),
                card(AppCard(itemAdInfo = null), kind = LIVE_OPS_CARD_KIND),
                card(AppCard(AdMetadata(bitField = ITEM_AD_INFO_BIT)), kind = 1),
            )
        for (presentation in samples) {
            assertEquals(
                sponsored.isRemovable(sponsored.classify(presentation)),
                off.isRemovable(off.classify(presentation)),
            )
        }
    }

    @Test
    fun `an optional check that throws leaves the sponsored result in place`() {
        val reported = ArrayList<Exception>()
        val failing =
            FullRemovalPolicy(
                sponsored = sponsored,
                presentationKindField = field<Presentation>("kind"),
                presentationPayloadField = field<Presentation>("payload"),
                clusterCaseField = field<Cluster>("case"),
                clusterServerLogsField = field<Cluster>("serverLogs"),
                byteStringToByteArrayMethod = String::class.java.getDeclaredMethod("getBytes"),
                cardKindField = field<Card>("kind"),
                cardPayloadField = field<Card>("payload"),
                protobufToByteArrayMethod =
                    GenericPayload::class.java.getDeclaredMethod("toByteArray"),
                hideLiveOps = true,
                hidePreRegistrationGames = true,
                hideSearchPromotions = true,
                reportFailure = reported::add,
            )
        val sponsoredShelf = cluster(69)
        val markedShelf = cluster(2, serverLogs = "promotion_3000000d51_pre_registration_games")

        assertTrue(failing.isRemovable(failing.classify(sponsoredShelf)))
        assertFalse(failing.isRemovable(failing.classify(markedShelf)))
        assertEquals(1, reported.size)
    }

    @Test
    fun `a card without embedded LiveOps details keeps its presentation`() {
        val unusedEditor =
            ProtoEditor(
                newBuilderMethod = Any::class.java.getDeclaredMethod("toString"),
                mergeMethod = Any::class.java.getDeclaredMethod("toString"),
                buildMethod = Any::class.java.getDeclaredMethod("toString"),
                builderMessageField = field<Card>("payload"),
                parseMethod = Any::class.java.getDeclaredMethod("toString"),
                registry = Any(),
                toByteArrayMethod = Any::class.java.getDeclaredMethod("toString"),
                repeatedListCopyMethod = Any::class.java.getDeclaredMethod("toString"),
            )
        val presentation = card(GenericPayload(byteArrayOf(0x08, 0x01)), kind = 1)
        assertNull(policy().strippedPresentation(presentation, unusedEditor))
        assertNull(everyFilterOn.strippedPresentation(presentation, unusedEditor))
    }

    @Test
    fun `a sponsored editorial card stays sponsored with editorial filtering on and off`() {
        val presentation =
            card(AppCard(AdMetadata(bitField = ITEM_AD_INFO_BIT)), kind = LIVE_OPS_CARD_KIND)
        for (candidate in listOf(policy(), everyFilterOn)) {
            assertEquals(PresentationClassifier.GENERIC_AD_CARD, candidate.classify(presentation))
            assertTrue(candidate.isRemovable(candidate.classify(presentation)))
        }
    }

    @Test
    fun `an unsponsored editorial card is removed only when its filter is on`() {
        val presentation = card(AppCard(itemAdInfo = null), kind = LIVE_OPS_CARD_KIND)
        assertFalse(policy().isRemovable(policy().classify(presentation)))
        val on = policy(hideLiveOps = true)
        assertEquals(FullRemovalPolicy.EDITORIAL_PROMOTION_CARD, on.classify(presentation))
        assertTrue(on.isRemovable(on.classify(presentation)))
    }

    @Test
    fun `a promotion card of another kind is recognised by its editorial page link`() {
        val link = "browseEditorialContentPage?id=apps_mc_games_apps_cmp_bestof2026_xfn_hub_fcp"
        val promotion = card(GenericPayload(link.toByteArray()), kind = 26)
        val plainApp = card(GenericPayload("details?doc=com.truecaller".toByteArray()), kind = 18)
        assertFalse(policy().isRemovable(policy().classify(promotion)))
        val on = policy(hideLiveOps = true)
        assertEquals(FullRemovalPolicy.EDITORIAL_PROMOTION_CARD, on.classify(promotion))
        assertFalse(on.isRemovable(on.classify(plainApp)))
    }

    @Test
    fun `a row of promo banners is removed only when the editorial filter is on`() {
        val on = policy(hideLiveOps = true)
        val rows =
            listOf(
                "mc_games_cmp_winter_holiday_2026_fcc_in_baselist_fcc",
                "mc_books_global__best_of_2026_on_base_list_fcc",
                "gamer_profile_generated_avatars_engagement_cluster",
            )
        for (tag in rows) {
            val row = cluster(MULTI_CONTENT_CLUSTER, serverLogs = tag)
            assertFalse(policy().isRemovable(policy().classify(row)))
            assertEquals(FullRemovalPolicy.EDITORIAL_PROMOTION_CLUSTER, on.classify(row))
            assertTrue(on.isUserFilter(on.classify(row)))
        }
        val games = cluster(MULTI_CONTENT_CLUSTER, serverLogs = "recommended_for_you_GAME")
        assertFalse(on.isRemovable(on.classify(games)))
    }

    @Test
    fun `each shelf switch hides its own shelves and no other`() {
        val served =
            mapOf(
                FilterSwitch.HIDE_MOVIES_AND_TV to
                    listOf(
                        "media_and_entertainment_engagement_content_cluster",
                        "media_and_entertainment_multi_content_cluster",
                    ),
                FilterSwitch.HIDE_CONTENT_FROM_APPS to
                    listOf(
                        "cubes_engage_content_cluster_id",
                        "engage_sdk_content_async_wrapper_cluster_id_you_home",
                        "engage_sdk_content_populated_cluster_id_you_home",
                    ),
                FilterSwitch.HIDE_BOOKS_AND_AUDIOBOOKS to
                    listOf(
                        "audiobook_samples_cluster",
                        "audio_samples_cluster",
                        "promotion_books_deals_genre_filtered",
                        "promotion_audiobook_deals_genre_filtered",
                        "promotion_books_global__our_favorite_picks_collection",
                        "promotion_audiobooks_global__our_favorite_listens_collection",
                    ),
                FilterSwitch.HIDE_PLAY_PASS_PROMO to
                    listOf("play_pass_ipd_cluster_APPLICATION", "play_pass_ipd_cluster_GAME"),
                FilterSwitch.HIDE_INTEREST_SURVEY to
                    listOf("interest_picker_trusted_genome_taxonomy_APPLICATION"),
                FilterSwitch.HIDE_GAMES_HIGHLIGHTS to listOf("now_cluster_GAME"),
                FilterSwitch.HIDE_CONTINUE_PLAYING to listOf("apps_launcher_cluster_GAMES_HOME"),
                FilterSwitch.HIDE_PC_GAMES to
                    listOf("pc_games_rfy_cluster", "battlestar_game_promo"),
                FilterSwitch.HIDE_OPEN_BETA_GAMES to listOf("promotion_30029b2_earlyaccessgames"),
                FilterSwitch.HIDE_CHALLENGES to listOf("challenge_cluster"),
                FilterSwitch.HIDE_GAME_STREAKS to listOf("game_streaks_enrolled"),
                FilterSwitch.HIDE_PLAY_POINTS_REWARDS to
                    listOf("play_points_reward_cluster", "you_tab_spend_points_play_credit"),
                FilterSwitch.HIDE_RECENT_GAMES to
                    listOf(
                        "apps_launcher_cluster_YOU_HOME",
                        "games_engagement_app_header_com.example.game",
                        "games_engagement_thumb_time_com.example.game",
                        "games_engagement_see_more_com.example.game",
                        "game_hub_achievement_cluster_com.example.game",
                        "game_hub_post_replies_cluster_com.example.game",
                    ),
                FilterSwitch.HIDE_REVIEW_REQUESTS to
                    listOf("contribution_hub_cluster", "apps_ratings_and_reviews_APPLICATION"),
                FilterSwitch.HIDE_ACHIEVEMENTS to listOf("top_upcoming_achievements_cluster"),
                FilterSwitch.HIDE_GAME_STATS to listOf("thumb_time_compact_cluster"),
                FilterSwitch.HIDE_FOLLOW_SUGGESTIONS to
                    listOf("gamer_profile_follow_suggestions_cluster"),
                FilterSwitch.HIDE_RECENTLY_INSTALLED to
                    listOf("recently_installed_apps_cluster_com.example.game"),
                FilterSwitch.HIDE_WISHLIST to
                    listOf("user_wishlist_async_refresh", "user_wishlisted_you_home"),
                FilterSwitch.HIDE_INSTANT_GAMES to listOf("mini_games"),
            )
        val lists =
            listOf(
                "recommended_for_you_APPLICATION",
                "recommended_for_you_GAME",
                "recommended_for_you_HOME_PREMIUM_GAME",
                "recommended_for_you_recs_topic_ouBJ7RBobRE_RECOMMENDED_IN_TOPIC",
                "promotion_3000791_new_releases_games",
                "promotion_ebook_new_releases",
                "price_drops_for_you",
            )
        for ((switch, own) in served) {
            val on = policy(shelfMarkers = (switch.shelf as ShelfMatch.ServerLog).markers)
            for (tag in lists + served.values.flatten()) {
                val shelf = cluster(MULTI_CONTENT_CLUSTER, serverLogs = tag)
                val removed = on.isRemovable(on.classify(shelf))
                assertEquals("$switch and $tag", tag in own, removed)
            }
        }
    }

    @Test
    fun `a pre-registration shelf is removed only when its filter is on`() {
        val presentation = cluster(2, serverLogs = "promotion_3000000d51_pre_registration_games")
        val searchOnly = policy(hideSearchPromotions = true)
        assertFalse(searchOnly.isRemovable(searchOnly.classify(presentation)))
        val on = policy(hidePreRegistrationGames = true)
        assertEquals(FullRemovalPolicy.PRE_REGISTRATION_GAMES_CLUSTER, on.classify(presentation))
    }

    @Test
    fun `a promoted search shelf is removed only when its filter is on`() {
        val presentation =
            cluster(67, serverLogs = "search_quality_cluster_COLLAPSED_DEV_SUCCESS_CLUSTER_0")
        assertFalse(policy().isRemovable(policy().classify(presentation)))
        val on = policy(hideSearchPromotions = true)
        assertEquals(FullRemovalPolicy.SEARCH_PROMOTION_CLUSTER, on.classify(presentation))
    }

    @Test
    fun `a shorts and dramas shelf is removed only when its filter is on`() {
        val presentation = cluster(SHORTS_AND_DRAMAS_CLUSTER)
        assertFalse(everyFilterOn.isRemovable(everyFilterOn.classify(presentation)))
        val on = policy(shelfClusters = setOf(SHORTS_AND_DRAMAS_CLUSTER))
        val case = on.classify(presentation)
        assertTrue(on.isRemovable(case))
        assertTrue(on.isUserFilter(case))
        assertEquals("shelf:cluster216", on.caseName(case))
        assertFalse(on.isRemovable(on.classify(cluster(2))))
    }

    @Test
    fun `a sponsored shelf of the filtered cluster type stays an ad`() {
        val presentation = cluster(SHORTS_AND_DRAMAS_CLUSTER, serverLogs = "apps_ads_slot_1")
        val on = policy(shelfClusters = setOf(SHORTS_AND_DRAMAS_CLUSTER))
        val case = on.classify(presentation)
        assertEquals(PresentationClassifier.GENERIC_AD_CLUSTER, case)
        assertFalse(on.isUserFilter(case))
    }

    @Test
    fun `a device deals shelf is removed only when its filter is on`() {
        val presentation = cluster(MULTI_CONTENT_CLUSTER, serverLogs = DEVICE_DEALS_MARKER)
        assertFalse(everyFilterOn.isRemovable(everyFilterOn.classify(presentation)))
        val on = policy(shelfMarkers = setOf(DEVICE_DEALS_MARKER))
        val case = on.classify(presentation)
        assertTrue(on.isRemovable(case))
        assertTrue(on.isUserFilter(case))
        assertEquals("shelf:log:$DEVICE_DEALS_MARKER", on.caseName(case))
    }

    @Test
    fun `the device deals switch covers the shelf the home page serves per campaign`() {
        val shelf = FilterSwitch.HIDE_DEVICE_DEALS.shelf as ShelfMatch.ServerLog
        val on = policy(shelfMarkers = shelf.markers)
        val served =
            listOf(
                cluster(MULTI_CONTENT_CLUSTER, serverLogs = "hardware_shop_deals_cluster"),
                cluster(MULTI_CONTENT_CLUSTER, serverLogs = "hardware_shop_cluster_google_fi"),
                cluster(18, serverLogs = "hardware_shop_cluster_seasonal"),
            )
        for (presentation in served) {
            assertTrue(on.isRemovable(on.classify(presentation)))
        }
    }

    @Test
    fun `the webcomic previews switch removes its shelf and leaves the others`() {
        val shelf = FilterSwitch.HIDE_WEBCOMIC_PREVIEWS.shelf as ShelfMatch.ServerLog
        val on = policy(shelfMarkers = shelf.markers)
        val own = listOf("COMIC_PRE_READ_WEBTOON")
        val others = listOf("COMIC_PRE_READ_MANGA", "recommended_for_you_APPLICATION")
        for (tag in own) {
            val presentation = cluster(MULTI_CONTENT_CLUSTER, serverLogs = tag)
            assertFalse(everyFilterOn.isRemovable(everyFilterOn.classify(presentation)))
            val case = on.classify(presentation)
            assertTrue(on.isRemovable(case))
            assertTrue(on.isUserFilter(case))
        }
        for (tag in others) {
            val presentation = cluster(MULTI_CONTENT_CLUSTER, serverLogs = tag)
            assertFalse(on.isRemovable(on.classify(presentation)))
        }
    }

    @Test
    fun `the manga previews switch removes its shelf and leaves the others`() {
        val shelf = FilterSwitch.HIDE_MANGA_PREVIEWS.shelf as ShelfMatch.ServerLog
        val on = policy(shelfMarkers = shelf.markers)
        val own = listOf("COMIC_PRE_READ_MANGA")
        val others = listOf("COMIC_PRE_READ_WEBTOON", "recommended_for_you_APPLICATION")
        for (tag in own) {
            val presentation = cluster(MULTI_CONTENT_CLUSTER, serverLogs = tag)
            assertFalse(everyFilterOn.isRemovable(everyFilterOn.classify(presentation)))
            val case = on.classify(presentation)
            assertTrue(on.isRemovable(case))
            assertTrue(on.isUserFilter(case))
        }
        for (tag in others) {
            val presentation = cluster(MULTI_CONTENT_CLUSTER, serverLogs = tag)
            assertFalse(on.isRemovable(on.classify(presentation)))
        }
    }

    @Test
    fun `the movies and TV picks switch removes its shelf and leaves the others`() {
        val shelf = FilterSwitch.HIDE_MOVIES_AND_TV.shelf as ShelfMatch.ServerLog
        val on = policy(shelfMarkers = shelf.markers)
        val presentation =
            cluster(106, serverLogs = "media_and_entertainment_engagement_content_cluster")
        assertFalse(everyFilterOn.isRemovable(everyFilterOn.classify(presentation)))
        val case = on.classify(presentation)
        assertTrue(on.isRemovable(case))
        assertTrue(on.isUserFilter(case))
        for (tag in listOf("apps_sports_cluster_/m/05jvx", "recommended_for_you_APPLICATION")) {
            assertFalse(on.isRemovable(on.classify(cluster(106, serverLogs = tag))))
        }
    }

    @Test
    fun `the sports shelves switch removes its shelf and leaves the others`() {
        val shelf = FilterSwitch.HIDE_SPORTS_SHELVES.shelf as ShelfMatch.ServerLog
        val on = policy(shelfMarkers = shelf.markers)
        val presentation = cluster(164, serverLogs = "apps_sports_cluster_/m/05jvx")
        assertFalse(everyFilterOn.isRemovable(everyFilterOn.classify(presentation)))
        val case = on.classify(presentation)
        assertTrue(on.isRemovable(case))
        assertTrue(on.isUserFilter(case))
        for (tag in listOf(
            "media_and_entertainment_engagement_content_cluster",
            "recommended_for_you_APPLICATION",
        )) {
            assertFalse(on.isRemovable(on.classify(cluster(164, serverLogs = tag))))
        }
    }

    @Test
    fun `a device deals filter leaves other shelves of the same cluster type`() {
        val shelf = FilterSwitch.HIDE_DEVICE_DEALS.shelf as ShelfMatch.ServerLog
        val on = policy(shelfMarkers = shelf.markers)
        val others =
            listOf(
                cluster(MULTI_CONTENT_CLUSTER, serverLogs = "COMIC_PRE_READ_WEBTOON"),
                cluster(MULTI_CONTENT_CLUSTER),
                cluster(247, serverLogs = "hardware_shop_all_devices_cluster"),
                cluster(62, serverLogs = "shop_destination_footer_terms_and_conditions"),
            )
        for (presentation in others) {
            assertFalse(on.isRemovable(on.classify(presentation)))
        }
    }

    @Test
    fun `a device deals marker inside the cluster payload does not classify the cluster`() {
        val on = policy(shelfMarkers = setOf(DEVICE_DEALS_MARKER))
        val presentation =
            cluster(
                MULTI_CONTENT_CLUSTER,
                payload = DEVICE_DEALS_MARKER.toByteArray(Charsets.US_ASCII),
            )
        assertFalse(on.isRemovable(on.classify(presentation)))
    }

    @Test
    fun `a sponsored shelf carrying the device deals marker stays an ad`() {
        val on = policy(shelfMarkers = setOf(DEVICE_DEALS_MARKER))
        val case =
            on.classify(cluster(MULTI_CONTENT_CLUSTER, "${DEVICE_DEALS_MARKER}_ads_slot_1"))
        assertEquals(PresentationClassifier.GENERIC_AD_CLUSTER, case)
        assertFalse(on.isUserFilter(case))
    }

    @Test
    fun `a marker shelf sentinel never collides with a cluster shelf sentinel`() {
        val both =
            policy(
                shelfClusters = setOf(SHORTS_AND_DRAMAS_CLUSTER, MULTI_CONTENT_CLUSTER),
                shelfMarkers = setOf(DEVICE_DEALS_MARKER, "other_marker"),
            )
        val clusterCases =
            listOf(SHORTS_AND_DRAMAS_CLUSTER, MULTI_CONTENT_CLUSTER).map { case ->
                both.classify(cluster(case))
            }
        val markerCases =
            listOf(DEVICE_DEALS_MARKER, "other_marker").map { marker ->
                both.classify(cluster(2, serverLogs = marker))
            }
        assertEquals(4, (clusterCases + markerCases).toSet().size)
        assertTrue(markerCases.all { both.isUserFilter(it) })
        assertEquals("shelf:cluster216", both.caseName(clusterCases.first()))
    }

    @Test
    fun `a marker inside the cluster payload does not classify the cluster`() {
        val presentation =
            cluster(2, payload = "pre_registration_games".toByteArray(Charsets.US_ASCII))
        assertFalse(everyFilterOn.isRemovable(everyFilterOn.classify(presentation)))
    }

    @Test
    fun `a sponsored cluster keeps its sponsored case whatever markers it carries`() {
        val presentation = cluster(2, serverLogs = "pre_registration_games_ads_slot_1")
        assertEquals(
            PresentationClassifier.GENERIC_AD_CLUSTER,
            everyFilterOn.classify(presentation),
        )
        assertEquals("cluster:adSlot", everyFilterOn.caseName(everyFilterOn.classify(presentation)))
    }

    private fun cluster(
        case: Int,
        serverLogs: String? = null,
        payload: ByteArray? = null,
    ): Presentation =
        Presentation(
            kind = PresentationClassifier.CLUSTER_PRESENTATION,
            payload =
                Cluster(
                    case = case,
                    payload = payload?.let(::GenericPayload),
                    serverLogs = serverLogs?.let { logs -> ByteString(logs.toByteArray()) },
                ),
        )

    private fun card(
        payload: Any,
        kind: Int,
    ): Presentation =
        Presentation(
            kind = PresentationClassifier.CARD_PRESENTATION,
            payload = Card(kind = kind, payload = payload),
        )

    private inline fun <reified T> field(name: String): Field =
        T::class.java.getDeclaredField(name).apply { isAccessible = true }

    private companion object {
        const val LIVE_OPS_CARD_KIND = 32
        const val ITEM_AD_INFO_BIT = 2
        const val SHORTS_AND_DRAMAS_CLUSTER = 216
        const val MULTI_CONTENT_CLUSTER = 111
        const val DEVICE_DEALS_MARKER = "hardware_shop_deals_cluster"
    }
}
