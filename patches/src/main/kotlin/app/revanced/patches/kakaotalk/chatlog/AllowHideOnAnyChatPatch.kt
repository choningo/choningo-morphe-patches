package app.revanced.patches.kakaotalk.chatlog

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.methodCall
import app.morphe.patcher.patch.patch
import app.morphe.patcher.util.returnEarly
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
    description = "Users with hiding privileges can hide any chat, including their own messages.",
) {
    compatibleWith(COMPATIBILITY_KAKAOTALK)

    execute {
        CheckIsAllowedHideFingerprint.method.returnEarly(true)
    }
}
