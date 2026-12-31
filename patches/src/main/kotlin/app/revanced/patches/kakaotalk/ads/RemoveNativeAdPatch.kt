package app.revanced.patches.kakaotalk.ads

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.patch.patch
import app.morphe.patcher.string
import app.morphe.patcher.util.returnEarly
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
    description = "Removes native and chat-list ads loaded via AdFit NativeAdLoader and TalkNativeAdProvider.",
) {
    compatibleWith(COMPATIBILITY_KAKAOTALK)

    execute {
        LoadNativeAdFingerprint.method.returnEarly(true)
        LoadNativeAdWithRequestFingerprint.method.returnEarly(false)
        TalkNativeAdProviderFirstLoadFingerprint.method.returnEarly()
        TalkNativeAdProviderLoadFingerprint.method.returnEarly()
    }
}
