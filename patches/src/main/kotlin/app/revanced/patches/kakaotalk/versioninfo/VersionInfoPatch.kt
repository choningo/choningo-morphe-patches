package app.revanced.patches.kakaotalk.versioninfo

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.patch
import app.revanced.patches.kakaotalk.shared.Constants.COMPATIBILITY_KAKAOTALK
import com.android.tools.smali.dexlib2.AccessFlags

internal object VersionSettingItemTextFingerprint : Fingerprint(
    accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.STATIC, AccessFlags.FINAL),
    returnType = "V",
    parameters = listOf("Ljava/lang/String;", "Landroidx/compose/runtime/b;", "I"),
    custom = { _, classDef -> classDef.sourceFile == "VersionSettingItem.kt" },
)

@Suppress("unused")
val versionInfoPatch = patch(
    name = "Version info patch",
    description = "Appends '(Patched)' to the KakaoTalk version string in Settings.",
) {
    compatibleWith(COMPATIBILITY_KAKAOTALK)

    execute {
        VersionSettingItemTextFingerprint.method.addInstructions(
            0,
            """
                new-instance v0, Ljava/lang/StringBuilder;
                invoke-direct {v0}, Ljava/lang/StringBuilder;-><init>()V
                invoke-virtual {v0, p0}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;
                const-string v1, " (Patched)"
                invoke-virtual {v0, v1}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;
                invoke-virtual {v0}, Ljava/lang/StringBuilder;->toString()Ljava/lang/String;
                move-result-object p0
            """.trimIndent(),
        )
    }
}
