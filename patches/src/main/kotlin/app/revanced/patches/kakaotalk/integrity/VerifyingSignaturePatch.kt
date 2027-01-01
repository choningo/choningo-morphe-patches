package app.revanced.patches.kakaotalk.integrity

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.methodCall
import app.morphe.patcher.patch.patch
import app.morphe.patcher.util.returnEarly
import app.revanced.patches.kakaotalk.shared.Constants.COMPATIBILITY_KAKAOTALK
import com.android.tools.smali.dexlib2.AccessFlags

internal object PlatformUtilsVerifySignatureFingerprint : Fingerprint(
    accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.STATIC),
    returnType = "Z",
    parameters = listOf(),
    filters = listOf(
        methodCall(
            definingClass = "Landroid/content/Context;",
            name = "getPackageName",
        ),
    ),
    custom = { _, classDef -> classDef.sourceFile == "PlatformUtils.kt" },
)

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
    description = "Disables APK signature verification checks in PlatformUtils and KDocProvider so the re-signed app initializes and restores backups properly.",
) {
    compatibleWith(COMPATIBILITY_KAKAOTALK)

    execute {
        PlatformUtilsVerifySignatureFingerprint.method.returnEarly(true)
        KDocProviderSignatureCheckFingerprint.method.returnEarly(true)
    }
}
