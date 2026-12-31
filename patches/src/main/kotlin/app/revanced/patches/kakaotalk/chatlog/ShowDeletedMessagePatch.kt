package app.revanced.patches.kakaotalk.chatlog

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.instructions
import app.morphe.patcher.extensions.InstructionExtensions.replaceInstruction
import app.morphe.patcher.literal
import app.morphe.patcher.opcode
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.patch
import app.morphe.patcher.string
import app.revanced.patches.kakaotalk.settings.MORPHE_SETTINGS_CLASS
import app.revanced.patches.kakaotalk.settings.morpheSettingsPatch
import app.revanced.patches.kakaotalk.shared.Constants.COMPATIBILITY_KAKAOTALK
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction

internal object ReplaceToFeedFingerprint : Fingerprint(
    accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.FINAL),
    returnType = "V",
    filters = listOf(
        string("safeBot"),
        string("byHost"),
        string("previous_message"),
        string("previous_enc"),
    ),
    custom = { _, classDef -> classDef.sourceFile == "ChatLogsManager.kt" },
)

internal object ChatLogSetTextFingerprint : Fingerprint(
    accessFlags = listOf(AccessFlags.PUBLIC),
    returnType = "V",
    parameters = listOf("Ljava/lang/String;"),
    filters = listOf(
        literal(3999),
        opcode(Opcode.IF_LE),
    ),
    custom = { _, classDef -> classDef.sourceFile == "ChatLog.kt" },
)

internal object ChatLogGetTextFingerprint : Fingerprint(
    accessFlags = listOf(AccessFlags.PUBLIC),
    returnType = "Ljava/lang/String;",
    parameters = listOf(),
    filters = listOf(
        opcode(Opcode.IGET_BOOLEAN),
        opcode(Opcode.CONST_STRING),
        opcode(Opcode.IF_EQZ),
        opcode(Opcode.RETURN_OBJECT),
        opcode(Opcode.IGET_OBJECT),
        opcode(Opcode.IF_NEZ),
        opcode(Opcode.RETURN_OBJECT),
        opcode(Opcode.RETURN_OBJECT),
    ),
    custom = { method, classDef ->
        classDef.sourceFile == "ChatLog.kt" &&
            (method.implementation?.instructions?.count() ?: 0) <= 10
    },
)

@Suppress("unused")
val showDeletedMessagePatch = patch(
    name = "Show deleted messages",
    description = "Keeps deleted messages visible in chat logs with a [Deleted] prefix (toggleable in Morphe Settings).",
) {
    compatibleWith(COMPATIBILITY_KAKAOTALK)
    dependsOn(morpheSettingsPatch)

    execute {
        val method = ReplaceToFeedFingerprint.method
        val insns = method.instructions

        // In 26.11.1, ChatLogsManager.U(ChatLog p1, String p2, long p3, uz00 p5):
        //   [122] invoke-virtual {v12}, ChatLog->L0()I     (getType)
        //   [123] move-result v13                          (original type, e.g. 1 = Text)
        //   [124] or-int/lit16 v13, v13, 0x4000            (set deleted bit)
        //   [125] invoke-virtual {v12, v13}, ChatLog->j1(I)V (setType)
        // NOTE: Do NOT zero v13 — keeping v13 preserves the original message type!
        val orInsnIdx = insns.indexOfFirst { it.opcode == Opcode.OR_INT_LIT16 }
        if (orInsnIdx == -1) {
            throw PatchException("Could not find OR_INT_LIT16 deleted-flag instruction in ChatLogsManager.")
        }

        val flagReg = (insns[orInsnIdx] as OneRegisterInstruction).registerA
        val chatLogClass = ChatLogSetTextFingerprint.originalClassDef.type
        val getTextMethod = ChatLogGetTextFingerprint.originalMethod.name
        val setTextMethod = ChatLogSetTextFingerprint.originalMethod.name

        // Replace `or-int/lit16 vFlag, vFlag, 0x4000` with a runtime toggle check using only v0 (dead here).
        method.replaceInstruction(orInsnIdx, "nop")
        method.addInstructions(
            orInsnIdx + 1,
            """
                invoke-static {}, $MORPHE_SETTINGS_CLASS->isShowDeletedEnabled()Z
                move-result v0
                if-eqz v0, :do_normal_delete
                invoke-virtual {p1}, $chatLogClass->$getTextMethod()Ljava/lang/String;
                move-result-object v0
                invoke-static {v0}, $MORPHE_SETTINGS_CLASS->formatDeletedText(Ljava/lang/String;)Ljava/lang/String;
                move-result-object v0
                if-eqz v0, :after_delete_check
                invoke-virtual {p1, v0}, $chatLogClass->$setTextMethod(Ljava/lang/String;)V
                goto :after_delete_check
                :do_normal_delete
                or-int/lit16 v$flagReg, v$flagReg, 0x4000
                :after_delete_check
            """.trimIndent(),
        )
    }
}
