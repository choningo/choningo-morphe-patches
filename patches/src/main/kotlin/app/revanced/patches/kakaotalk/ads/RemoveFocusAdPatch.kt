package app.revanced.patches.kakaotalk.ads

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.patch.patch
import app.morphe.patcher.string
import app.morphe.patcher.util.returnEarly
import app.revanced.patches.kakaotalk.shared.Constants.COMPATIBILITY_KAKAOTALK
import com.android.tools.smali.dexlib2.AccessFlags

internal object LoadFocusAdFingerprint : Fingerprint(
    accessFlags = listOf(AccessFlags.PUBLIC),
    returnType = "Z",
    parameters = listOf("Lcom/kakao/adfit/ads/focus/FocusAdLoader\$OnAdLoadListener;"),
    filters = listOf(
        string(" owner is destroyed."),
        string("Request Focus AD"),
    ),
)

@Suppress("unused")
val removeFocusAdPatch = patch(
    name = "Remove focus ad",
    description = "Removes Focus ads loaded via AdFit FocusAdLoader.",
) {
    compatibleWith(COMPATIBILITY_KAKAOTALK)

    execute {
        LoadFocusAdFingerprint.method.returnEarly(true)
    }
}
