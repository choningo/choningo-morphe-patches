package app.revanced.patches.kakaotalk.integrity

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.patch
import app.morphe.patcher.string
import app.revanced.patches.kakaotalk.shared.Constants.COMPATIBILITY_KAKAOTALK
import com.android.tools.smali.dexlib2.AccessFlags

internal object PaySecurityWorkerDoWorkFingerprint : Fingerprint(
    accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.FINAL),
    returnType = "Ljava/lang/Object;",
    parameters = listOf("Lkotlin/coroutines/Continuation;"),
    filters = listOf(
        string("KEY_RESERVED"),
    ),
    custom = { method, classDef ->
        method.name == "doWork" &&
            classDef.type == "Lcom/kakaopay/shared/security/moat/PaySecurityWorker;"
    },
)

internal object ListenableWorkerSuccessFingerprint : Fingerprint(
    accessFlags = listOf(AccessFlags.PUBLIC),
    returnType = "Ljava/lang/String;",
    parameters = listOf(),
    filters = listOf(
        string("Success {mOutputData="),
    ),
    custom = { method, classDef ->
        method.name == "toString" && classDef.sourceFile == "ListenableWorker.java"
    },
)

@Suppress("unused")
val bypassMoatCheckPatch = patch(
    name = "Bypass Moat check",
    description = "Prevents PaySecurityWorker Moat integrity checks from terminating the patched app.",
) {
    compatibleWith(COMPATIBILITY_KAKAOTALK)

    execute {
        val successClass = ListenableWorkerSuccessFingerprint.originalClassDef.type
        PaySecurityWorkerDoWorkFingerprint.method.addInstructions(
            0,
            """
                new-instance v0, $successClass
                invoke-direct {v0}, $successClass-><init>()V
                return-object v0
            """.trimIndent(),
        )
    }
}
