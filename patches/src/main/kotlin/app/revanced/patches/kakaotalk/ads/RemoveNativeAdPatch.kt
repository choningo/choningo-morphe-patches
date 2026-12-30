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

@Suppress("unused")
val removeNativeAdPatch = patch(
    name = "Remove native ad",
    description = "Removes native ads loaded via AdFit NativeAdLoader.",
) {
    compatibleWith(COMPATIBILITY_KAKAOTALK)

    execute {
        LoadNativeAdFingerprint.method.returnEarly(true)
    }
}
