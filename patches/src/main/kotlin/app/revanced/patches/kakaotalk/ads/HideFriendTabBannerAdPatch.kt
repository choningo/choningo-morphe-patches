package app.revanced.patches.kakaotalk.ads

import app.morphe.patcher.patch.document
import app.morphe.patcher.patch.patch
import app.revanced.patches.kakaotalk.shared.Constants.COMPATIBILITY_KAKAOTALK

private val AD_SLOT_LAYOUTS = listOf(
    "res/layout/friend_list_chip_biz_board_ad_view_holder.xml",
    "res/layout/friend_feed_chip_biz_board_ad_view_holder.xml",
    "res/layout/friend_tab_birthday_friends_biz_board_ad_view_holder.xml",
    "res/layout/updated_profile_ad_fragment.xml",
)

@Suppress("unused")
val hideFriendTabBannerAdPatch = patch(
    name = "Hide Friends tab & updated profile ad slots",
    description = "Collapses empty BizBoard and ad banner slots in the Friends tab, Feed, and Updated Profile " +
        "views so no blank space remains while preserving Updated Profiles.",
) {
    compatibleWith(COMPATIBILITY_KAKAOTALK)

    execute {
        AD_SLOT_LAYOUTS.forEach { layoutPath ->
            runCatching {
                document(layoutPath).use { doc ->
                    val root = doc.documentElement
                    root.setAttribute("android:layout_height", "0.0dip")
                    root.setAttribute("android:visibility", "gone")
                }
            }
        }
    }
}
