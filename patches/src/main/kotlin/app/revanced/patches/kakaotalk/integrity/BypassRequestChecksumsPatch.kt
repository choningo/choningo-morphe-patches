package app.revanced.patches.kakaotalk.integrity

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.methodCall
import app.morphe.patcher.patch.patch
import app.revanced.patches.kakaotalk.shared.Constants.COMPATIBILITY_KAKAOTALK
import com.android.tools.smali.dexlib2.AccessFlags

internal object AbuseDetectRequestChecksumsFingerprint : Fingerprint(
    accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.FINAL),
    returnType = "Ljava/lang/Object;",
    parameters = listOf(
        "Landroid/content/Context;",
        "Lkotlin/coroutines/jvm/internal/ContinuationImpl;",
    ),
    filters = listOf(
        methodCall(
            definingClass = "Landroid/content/Context;",
            name = "getPackageManager",
        ),
    ),
    custom = { _, classDef ->
        classDef.type == "Lcom/kakao/talk/util/AbuseDetectUtil;"
    },
)

@Suppress("unused")
val bypassRequestChecksumsPatch = patch(
    name = "Bypass requestChecksums",
    description = "Prevents AbuseDetectUtil from querying APK checksums via PackageManager.requestChecksums.",
) {
    compatibleWith(COMPATIBILITY_KAKAOTALK)

    execute {
        AbuseDetectRequestChecksumsFingerprint.method.addInstructions(
            0,
            """
                sget-object v0, Lkotlin/Unit;->a:Lkotlin/Unit;
                return-object v0
            """.trimIndent(),
        )
    }
}
