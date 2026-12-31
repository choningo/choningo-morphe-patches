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
    description = "Keeps deleted messages visible in chat logs with a [Deleted] prefix.",
) {
    compatibleWith(COMPATIBILITY_KAKAOTALK)

    execute {
        val method = ReplaceToFeedFingerprint.method
        val insns = method.instructions

        // In 26.11.1, ChatLogsManager.U(ChatLog p1, String p2, long p3, ...) is an instance method.
        // Locate `or-int/lit16 vX, vX, 0x4000` (16384 = deleted flag bit).
        val orInsnIdx = insns.indexOfFirst { it.opcode == Opcode.OR_INT_LIT16 }
        if (orInsnIdx == -1) {
            throw PatchException("Could not find OR_INT_LIT16 deleted-flag instruction in ChatLogsManager.")
        }

        val flagReg = (insns[orInsnIdx] as OneRegisterInstruction).registerA
        val chatLogClass = ChatLogSetTextFingerprint.originalClassDef.type
        val getTextMethod = ChatLogGetTextFingerprint.originalMethod.name
        val setTextMethod = ChatLogSetTextFingerprint.originalMethod.name

        // Replace `or-int/lit16 vFlag, vFlag, 0x4000` with `nop` so the deleted bit is not set,
        // and prepend "[Deleted]\u200b " to the ChatLog message text via p1.
        // Use v0, v1, v2 (all dead at this point before k0() range call v1..v7; v7 holds live uz00).
        method.replaceInstruction(orInsnIdx, "nop")
        method.addInstructions(
            orInsnIdx + 1,
            """
                invoke-virtual {p1}, $chatLogClass->$getTextMethod()Ljava/lang/String;
                move-result-object v0
                if-eqz v0, :skip_deleted_prefix
                const-string v1, "[Deleted]\u200b "
                invoke-virtual {v0, v1}, Ljava/lang/String;->startsWith(Ljava/lang/String;)Z
                move-result v2
                if-nez v2, :skip_deleted_prefix
                new-instance v2, Ljava/lang/StringBuilder;
                invoke-direct {v2}, Ljava/lang/StringBuilder;-><init>()V
                invoke-virtual {v2, v1}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;
                invoke-virtual {v2, v0}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;
                invoke-virtual {v2}, Ljava/lang/StringBuilder;->toString()Ljava/lang/String;
                move-result-object v0
                invoke-virtual {p1, v0}, $chatLogClass->$setTextMethod(Ljava/lang/String;)V
                :skip_deleted_prefix
                const/4 v$flagReg, 0x0
            """.trimIndent(),
        )
    }
}
