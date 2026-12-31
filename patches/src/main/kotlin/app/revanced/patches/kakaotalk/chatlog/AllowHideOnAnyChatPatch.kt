package app.revanced.patches.kakaotalk.chatlog

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.methodCall
import app.morphe.patcher.patch.patch
import app.revanced.patches.kakaotalk.settings.MORPHE_SETTINGS_CLASS
import app.revanced.patches.kakaotalk.settings.morpheSettingsPatch
import app.revanced.patches.kakaotalk.shared.Constants.COMPATIBILITY_KAKAOTALK
import com.android.tools.smali.dexlib2.AccessFlags

internal object CheckIsAllowedHideFingerprint : Fingerprint(
    accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.STATIC),
    returnType = "Z",
    filters = listOf(
        methodCall(
            definingClass = "Lcom/kakao/talk/module/openlink/contract/OpenLinkModuleFacade;",
            name = "openLinkMoreSettings",
        ),
    ),
    custom = { _, classDef -> classDef.sourceFile == "DeletableAction.kt" },
)

@Suppress("unused")
val allowHideOnAnyChatPatch = patch(
    name = "Allow Hide on Any Chat",
    description = "Users with hiding privileges can hide any chat, including their own messages (toggleable in Morphe Settings).",
) {
    compatibleWith(COMPATIBILITY_KAKAOTALK)
    dependsOn(morpheSettingsPatch)

    execute {
        CheckIsAllowedHideFingerprint.method.addInstructions(
            0,
            """
                invoke-static {}, $MORPHE_SETTINGS_CLASS->isAllowHideAnyChatEnabled()Z
                move-result v0
                if-eqz v0, :allow_hide_disabled
                const/4 v0, 0x1
                return v0
                :allow_hide_disabled
            """.trimIndent(),
        )
    }
}
