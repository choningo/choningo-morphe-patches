package app.revanced.patches.kakaotalk.ads

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.patch
import app.morphe.patcher.string
import app.revanced.patches.kakaotalk.settings.MORPHE_SETTINGS_CLASS
import app.revanced.patches.kakaotalk.settings.morpheSettingsPatch
import app.revanced.patches.kakaotalk.shared.Constants.COMPATIBILITY_KAKAOTALK
import com.android.tools.smali.dexlib2.AccessFlags

internal object LoadNativeAdFingerprint : Fingerprint(
    accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.FINAL),
    returnType = "Z",
    parameters = listOf("I", "Lcom/kakao/adfit/ads/media/NativeAdLoader\$AdLoadListener;"),
    filters = listOf(
        string(" owner is destroyed."),
        string("Request Native AD"),
    ),
    custom = { method, _ -> method.name == "load" },
)

internal object LoadNativeAdWithRequestFingerprint : Fingerprint(
    accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.FINAL),
    returnType = "Z",
    parameters = listOf(
        "Lcom/kakao/adfit/ads/media/NativeAdRequest;",
        "Lcom/kakao/adfit/ads/media/NativeAdLoader\$AdLoadWithRequestListener;",
    ),
    custom = { method, classDef ->
        method.name == "load" && classDef.type == "Lcom/kakao/adfit/ads/media/NativeAdLoader;"
    },
)

internal object TalkNativeAdProviderFirstLoadFingerprint : Fingerprint(
    accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.FINAL),
    returnType = "V",
    parameters = listOf(),
    custom = { method, classDef ->
        method.name == "firstLoad" && classDef.type == "Lcom/kakao/adfit/ads/talk/TalkNativeAdProvider;"
    },
)

internal object TalkNativeAdProviderLoadFingerprint : Fingerprint(
    accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.FINAL),
    returnType = "V",
    parameters = listOf(),
    custom = { method, classDef ->
        method.name == "load" && classDef.type == "Lcom/kakao/adfit/ads/talk/TalkNativeAdProvider;"
    },
)

@Suppress("unused")
val removeNativeAdPatch = patch(
    name = "Remove native ad",
    description = "Removes native and chat-list ads loaded via AdFit NativeAdLoader and TalkNativeAdProvider (toggleable in Morphe Settings).",
) {
    compatibleWith(COMPATIBILITY_KAKAOTALK)
    dependsOn(morpheSettingsPatch)

    execute {
        LoadNativeAdFingerprint.method.addInstructions(
            0,
            """
                invoke-static {}, $MORPHE_SETTINGS_CLASS->isRemoveAdsEnabled()Z
                move-result v0
                if-eqz v0, :ads_enabled_native_1
                const/4 v0, 0x1
                return v0
                :ads_enabled_native_1
            """.trimIndent(),
        )
        LoadNativeAdWithRequestFingerprint.method.addInstructions(
            0,
            """
                invoke-static {}, $MORPHE_SETTINGS_CLASS->isRemoveAdsEnabled()Z
                move-result v0
                if-eqz v0, :ads_enabled_native_2
                const/4 v0, 0x0
                return v0
                :ads_enabled_native_2
            """.trimIndent(),
        )
        val voidGate = """
            invoke-static {}, $MORPHE_SETTINGS_CLASS->isRemoveAdsEnabled()Z
            move-result v0
            if-eqz v0, :ads_enabled_talk_native
            return-void
            :ads_enabled_talk_native
        """.trimIndent()
        TalkNativeAdProviderFirstLoadFingerprint.method.addInstructions(0, voidGate)
        TalkNativeAdProviderLoadFingerprint.method.addInstructions(0, voidGate)
    }
}
