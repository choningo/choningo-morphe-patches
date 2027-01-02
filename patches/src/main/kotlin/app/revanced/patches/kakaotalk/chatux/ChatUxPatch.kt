package app.revanced.patches.kakaotalk.chatux

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.instructions
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.patch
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

internal object ViewHolderMainBindDispatcherFingerprint : Fingerprint(
    returnType = "V",
    custom = { method, classDef ->
        method.name == "j0" &&
            method.parameterTypes.size == 1 &&
            method.implementation?.instructions?.any { insn ->
                insn.opcode == Opcode.INVOKE_VIRTUAL &&
                    insn.getReference<MethodReference>()?.name == "d1" &&
                    insn.getReference<MethodReference>()?.parameterTypes?.isEmpty() == true
            } == true &&
            classDef.sourceFile == "ViewHolder.kt"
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

internal object EmoticonListAdapterSubmitFingerprint : Fingerprint(
    returnType = "V",
    parameters = listOf("Ljava/util/List;"),
    custom = { method, classDef ->
        method.name == "submitList" && classDef.type == "Landroidx/recyclerview/widget/r;"
    },
)

internal object EmoticonTabItemClassFingerprint : Fingerprint(
    returnType = "Ljava/lang/String;",
    parameters = listOf(),
    custom = { method, classDef ->
        method.name == "toString" && classDef.sourceFile == "EmoticonTabItem.kt"
    },
)

internal object ItemBasedEmoticonTabClassFingerprint : Fingerprint(
    returnType = "I",
    parameters = listOf(),
    custom = { method, classDef ->
        method.name == "hashCode" && classDef.sourceFile == "ItemBasedEmoticonTabItem.kt"
    },
)

internal object EmoticonItemClassFingerprint : Fingerprint(
    returnType = "Z",
    parameters = listOf(),
    custom = { method, classDef ->
        method.name == "d" && classDef.sourceFile == "Item.kt" &&
            classDef.fields.any { it.name == "V0" && it.type == "Ljava/lang/Boolean;" }
    },
)

/**
 * Shared unnamed dependency patch that installs the universal ChatLogViewHolder.k0() post-d1() hook once.
 */
internal val chatBubbleHookPatch = patch {
    extendWith("extensions/kakaotalk.mpe")

    execute {
        // Hook BOTH main bind (ViewHolder.j0) and payload bind (ChatLogViewHolder.k0) right after d1()
        listOf(
            ViewHolderMainBindDispatcherFingerprint.method,
            ChatLogViewHolderBindDispatcherFingerprint.method,
        ).forEach { bindMethod ->
            val d1CallIdx = bindMethod.instructions.indexOfFirst { insn ->
                insn.opcode == Opcode.INVOKE_VIRTUAL &&
                    insn.getReference<MethodReference>()?.name == "d1" &&
                    insn.getReference<MethodReference>()?.parameterTypes?.isEmpty() == true
            }
            if (d1CallIdx == -1) {
                throw PatchException("Could not find d1() call in ${bindMethod.definingClass}->${bindMethod.name}")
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
}

private fun registerFeatureInAppOnCreate(featureId: String) {
    AppOnCreateForChatUxFingerprint.method.addInstructions(
        0,
        """
            const-string v0, "$featureId"
            invoke-static {v0}, $MORPHE_SETTINGS_CLASS->registerFeature(Ljava/lang/String;)V
        """.trimIndent(),
    )
}

// 1-1. Original media quality & per-room media auto-download
@Suppress("unused")
val originalMediaQualityPatch = patch(
    name = "Original media quality & auto-download",
    description = "Fixes default photo/video send quality to Original and lets you block media auto-download globally or per chatroom.",
) {
    compatibleWith(COMPATIBILITY_KAKAOTALK)
    extendWith("extensions/kakaotalk.mpe")
    dependsOn(chatBubbleHookPatch)

    execute {
        registerFeatureInAppOnCreate("p1_media_quality")

        val qualityEnumType = MediaQualityGetImageFingerprint.method.returnType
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
    }
}

// 1-2. Fold long / spam messages
@Suppress("unused")
val foldLongMessagesPatch = patch(
    name = "Fold long messages",
    description = "Automatically collapses long or spam messages exceeding a configurable line/character limit with a tap-to-expand '더보기' toggle.",
) {
    compatibleWith(COMPATIBILITY_KAKAOTALK)
    extendWith("extensions/kakaotalk.mpe")
    dependsOn(chatBubbleHookPatch)

    execute {
        registerFeatureInAppOnCreate("p1_fold_long")
    }
}

// 1-3. Keyword & regex local highlight
@Suppress("unused")
val keywordHighlightPatch = patch(
    name = "Keyword highlight",
    description = "Highlights custom keywords or /regex/ patterns locally inside chat bubbles with selectable highlight colors.",
) {
    compatibleWith(COMPATIBILITY_KAKAOTALK)
    extendWith("extensions/kakaotalk.mpe")
    dependsOn(chatBubbleHookPatch)

    execute {
        registerFeatureInAppOnCreate("p1_keyword_highlight")
    }
}

// 1-4. Emoticon & link preview size + domain hide
@Suppress("unused")
val emoticonAndLinkPreviewPatch = patch(
    name = "Emoticon & link preview controls",
    description = "Scales chatroom emoticons and link preview cards and hides link previews for specified domains.",
) {
    compatibleWith(COMPATIBILITY_KAKAOTALK)
    extendWith("extensions/kakaotalk.mpe")
    dependsOn(chatBubbleHookPatch)

    execute {
        registerFeatureInAppOnCreate("p1_emoticon_link")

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
    }
}

// 1-5. Custom bubble swipe actions
@Suppress("unused")
val customBubbleSwipePatch = patch(
    name = "Custom bubble swipe actions",
    description = "Maps opposite-direction (right) swipe on chat bubbles to Copy, Translate, or Bookmark.",
) {
    compatibleWith(COMPATIBILITY_KAKAOTALK)
    extendWith("extensions/kakaotalk.mpe")
    dependsOn(chatBubbleHookPatch)

    execute {
        registerFeatureInAppOnCreate("p1_swipe_action")
    }
}

// 1-6. Inline message translator
@Suppress("unused")
val inlineTranslatorPatch = patch(
    name = "Inline message translator",
    description = "Toggles original and translated text inline on chat bubbles via double-tap or swipe (Google Free / DeepL / Gemini API).",
) {
    compatibleWith(COMPATIBILITY_KAKAOTALK)
    extendWith("extensions/kakaotalk.mpe")
    dependsOn(chatBubbleHookPatch)

    execute {
        registerFeatureInAppOnCreate("p1_translator")
    }
}

// 1-7. Emoticon tab organizer (hide expired tabs & pin favorites)
@Suppress("unused")
val emoticonTabOrganizerPatch = patch(
    name = "Emoticon tab organizer",
    description = "Hides expired emoticon tabs and pins frequently used emoticon tabs to the front in custom priority order.",
) {
    compatibleWith(COMPATIBILITY_KAKAOTALK)
    extendWith("extensions/kakaotalk.mpe")

    execute {
        registerFeatureInAppOnCreate("p1_emoticon_tabs")

        val baseTabClass = EmoticonTabItemClassFingerprint.originalClassDef.type
        val itemBasedTabClass = ItemBasedEmoticonTabClassFingerprint.originalClassDef.type
        val itemClass = EmoticonItemClassFingerprint.originalClassDef.type

        AppOnCreateForChatUxFingerprint.method.addInstructions(
            0,
            """
                const-class v0, $baseTabClass
                const-class v1, $itemBasedTabClass
                const-class v2, $itemClass
                invoke-static {v0, v1, v2}, $CHAT_UX_EXT_CLASS->registerEmoticonTabClasses(Ljava/lang/Class;Ljava/lang/Class;Ljava/lang/Class;)V
            """.trimIndent(),
        )

        EmoticonListAdapterSubmitFingerprint.method.addInstructions(
            0,
            """
                invoke-static {p1}, $CHAT_UX_EXT_CLASS->filterEmoticonTabsIfNeeded(Ljava/util/List;)Ljava/util/List;
                move-result-object p1
            """.trimIndent(),
        )
    }
}
