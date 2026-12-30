package app.revanced.patches.kakaotalk.integrity

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.patch.patch
import app.morphe.patcher.util.returnEarly
import app.revanced.patches.kakaotalk.shared.Constants.COMPATIBILITY_KAKAOTALK
import com.android.tools.smali.dexlib2.AccessFlags

internal object KDocProviderSignatureCheckFingerprint : Fingerprint(
    accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.FINAL),
    returnType = "Z",
    parameters = listOf(),
    custom = { method, classDef ->
        classDef.sourceFile == "KDocProvider.kt" && method.name == "e"
    },
)

@Suppress("unused")
val verifyingSignaturePatch = patch(
    name = "Disable verifying signature",
    description = "Disables APK signature verification checks so the re-signed app can run.",
) {
    compatibleWith(COMPATIBILITY_KAKAOTALK)

    execute {
        KDocProviderSignatureCheckFingerprint.method.returnEarly(true)
    }
}
