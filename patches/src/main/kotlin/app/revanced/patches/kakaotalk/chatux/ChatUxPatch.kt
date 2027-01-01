package app.revanced.patches.kakaotalk.chatux

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.instructions
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.patch
import app.morphe.patcher.string
import app.morphe.patcher.util.getReference
import app.revanced.patches.kakaotalk.shared.Constants.COMPATIBILITY_KAKAOTALK
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.FiveRegisterInstruction
import com.android.tools.smali.dexlib2.iface.reference.MethodReference

internal const val MORPHE_SETTINGS_CLASS = "Lapp/revanced/extension/kakaotalk/MorpheSettings;"
internal const val CHAT_UX_EXT_CLASS = "Lapp/revanced/extension/kakaotalk/ChatUxExtension;"

internal object AppOnCreateForChatUxFingerprint : Fingerprint(
    returnType = "V",
    parameters = listOf(),
    custom = { method, classDef ->
        method.name == "onCreate" && classDef.type == "Lcom/kakao/talk/application/App;"
    },
)

internal object MediaQualityEnumFingerprint : Fingerprint(
    returnType = "V",
    parameters = listOf(),
    filters = listOf(string("ORIGINAL"), string("HIGH"), string("LOW")),
    custom = { method, classDef ->
        method.name == "<clinit>" && classDef.sourceFile == "MediaQuality.kt"
    },
)

internal object MediaQualityGetImageFingerprint : Fingerprint(
    parameters = listOf(),
    custom = { method, classDef ->
        classDef.sourceFile == "MediaQualitySettings.kt" && method.name == "a"
    },
)

internal object MediaQualityGetVideoFingerprint : Fingerprint(
    parameters = listOf(),
    custom = { method, classDef ->
        classDef.sourceFile == "MediaQualitySettings.kt" && method.name == "b"
    },
)

internal object MediaAutoDownloadCheckFingerprint : Fingerprint(
    returnType = "Z",
    custom = { method, classDef ->
        classDef.sourceFile == "MediaAutoDownloadRepositoryImpl.kt" &&
            method.name == "d" &&
            method.parameterTypes.size == 3 &&
            method.parameterTypes[2] == "J"
    },
)

internal object ChatLogViewHolderBindDispatcherFingerprint : Fingerprint(
    returnType = "V",
    custom = { method, classDef ->
        method.name == "k0" &&
            method.parameterTypes.size == 2 &&
            method.parameterTypes[1] == "Ljava/util/Set;" &&
            method.implementation?.instructions?.any { insn ->
                insn.opcode == Opcode.INVOKE_VIRTUAL &&
                    insn.getReference<MethodReference>()?.name == "d1" &&
                    insn.getReference<MethodReference>()?.parameterTypes?.isEmpty() == true
            } == true &&
            classDef.sourceFile == "ChatLogViewHolder.kt"
    },
)

internal object ChatTextWithScrapHolderFingerprint : Fingerprint(
    returnType = "V",
    parameters = listOf(),
    custom = { method, classDef ->
        classDef.sourceFile == "ChatTextWithScrapViewHolder.kt" && method.name == "d1"
    },
)

internal object ChatAnimatedEmoticonHolderFingerprint : Fingerprint(
    returnType = "V",
    parameters = listOf(),
    custom = { method, classDef ->
        classDef.sourceFile == "ChatAnimatedEmoticonViewHolder.kt" && method.name == "d1"
    },
)

internal object ChatEmoticonHolderFingerprint : Fingerprint(
    returnType = "V",
    parameters = listOf(),
    custom = { method, classDef ->
        classDef.sourceFile == "ChatEmoticonViewHolder.kt" && method.name == "d1"
    },
)

@Suppress("unused")
val chatUxPatch = patch(
    name = "Chat & Message UX",
    description = "Adds Phase 1 Chat UX features: original media quality default, auto-download control, long message folding, keyword highlight, emoticon & link preview controls, swipe actions, inline translation, and emoticon tab cleanup.",
) {
    compatibleWith(COMPATIBILITY_KAKAOTALK)
    extendWith("extensions/kakaotalk.mpe")

    execute {
        // 0. Register ViewHolder classes in App.onCreate()
        val scrapClass = ChatTextWithScrapHolderFingerprint.originalClassDef.type
        val animEmoClass = ChatAnimatedEmoticonHolderFingerprint.originalClassDef.type
        val staticEmoClass = ChatEmoticonHolderFingerprint.originalClassDef.type

        AppOnCreateForChatUxFingerprint.method.addInstructions(
            0,
            """
                const-class v0, $scrapClass
                invoke-static {v0}, $CHAT_UX_EXT_CLASS->registerScrapHolderClass(Ljava/lang/Class;)V
                const-class v0, $animEmoClass
                invoke-static {v0}, $CHAT_UX_EXT_CLASS->registerEmoticonHolderClass(Ljava/lang/Class;)V
                const-class v0, $staticEmoClass
                invoke-static {v0}, $CHAT_UX_EXT_CLASS->registerEmoticonHolderClass(Ljava/lang/Class;)V
            """.trimIndent(),
        )

        // 1-1a. Force original media quality (image & video)
        val qualityEnumType = MediaQualityEnumFingerprint.originalClassDef.type
        listOf(MediaQualityGetImageFingerprint.method, MediaQualityGetVideoFingerprint.method).forEach { m ->
            m.addInstructions(
                0,
                """
                    invoke-static {}, $MORPHE_SETTINGS_CLASS->isForceOriginalQualityEnabled()Z
                    move-result v0
                    if-eqz v0, :default_quality
                    sget-object v0, $qualityEnumType->ORIGINAL:$qualityEnumType
                    return-object v0
                    :default_quality
                """.trimIndent(),
            )
        }

        // 1-1b. Media auto-download block (global or per-room)
        MediaAutoDownloadCheckFingerprint.method.addInstructions(
            0,
            """
                invoke-static {}, $CHAT_UX_EXT_CLASS->isAutoDownloadBlocked()Z
                move-result v0
                if-eqz v0, :allow_auto_dl
                const/4 v0, 0x0
                return v0
                :allow_auto_dl
            """.trimIndent(),
        )

        // 1-2..1-6. Universal zero-extra-register hook right after ChatLogViewHolder.d1() in k0()
        val bindMethod = ChatLogViewHolderBindDispatcherFingerprint.method
        val d1CallIdx = bindMethod.instructions.indexOfFirst { insn ->
            insn.opcode == Opcode.INVOKE_VIRTUAL &&
                insn.getReference<MethodReference>()?.name == "d1" &&
                insn.getReference<MethodReference>()?.parameterTypes?.isEmpty() == true
        }
        if (d1CallIdx == -1) {
            throw PatchException("Could not find d1() call in ChatLogViewHolder.k0()")
        }
        val thisReg = (bindMethod.instructions[d1CallIdx] as FiveRegisterInstruction).registerC
        bindMethod.addInstructions(
            d1CallIdx + 1,
            """
                invoke-static {v$thisReg}, $CHAT_UX_EXT_CLASS->onChatLogViewHolderBound(Ljava/lang/Object;)V
            """.trimIndent(),
        )
    }
}
