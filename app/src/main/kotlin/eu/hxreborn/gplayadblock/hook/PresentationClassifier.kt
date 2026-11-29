package eu.hxreborn.gplayadblock.hook

import eu.hxreborn.gplayadblock.Logger
import eu.hxreborn.gplayadblock.discovery.ResolvedTargets
import eu.hxreborn.gplayadblock.hook.ProtoWire.LENGTH_DELIMITED
import eu.hxreborn.gplayadblock.hook.ProtoWire.VARINT
import eu.hxreborn.gplayadblock.hook.ProtoWire.fieldEnd
import eu.hxreborn.gplayadblock.hook.ProtoWire.fieldNumber
import eu.hxreborn.gplayadblock.hook.ProtoWire.readVarint
import eu.hxreborn.gplayadblock.hook.ProtoWire.wireType
import java.lang.reflect.Field
import java.lang.reflect.Method
import java.util.Collections
import java.util.WeakHashMap

class PresentationClassifier(
    private val presentationKindField: Field,
    private val presentationPayloadField: Field,
    private val clusterCaseField: Field,
    private val clusterPayloadField: Field,
    private val clusterServerLogsField: Field,
    private val byteStringToByteArrayMethod: Method,
    private val protobufToByteArrayMethod: Method,
    private val cardKindField: Field,
    private val cardPayloadField: Field,
    private val cardAdMetadataFields: Map<Class<*>, List<Field>>,
    private val adPresenceField: Field,
) : RemovalPolicy {
    private val cases = Collections.synchronizedMap(WeakHashMap<Any, Int>())

    override fun classify(presentation: Any): Int {
        cases[presentation]?.let { return it }
        val kind = presentationKindField.getInt(presentation)
        val result =
            when (kind) {
                CLUSTER_PRESENTATION -> clusterCase(presentation)
                CARD_PRESENTATION -> cardCase(presentation)
                else -> 0
            }
        cases[presentation] = result
        logForDiscovery(presentation, kind, result)
        return result
    }

    // Temporary: prints readable strings of every presentation so shelf identifiers can be found.
    private fun logForDiscovery(
        presentation: Any,
        kind: Int,
        result: Int,
    ) {
        try {
            val payload = presentationPayloadField.get(presentation)
            val line =
                when {
                    kind == CLUSTER_PRESENTATION &&
                        clusterCaseField.declaringClass.isInstance(payload) -> {
                        val logs =
                            clusterServerLogsField.get(payload)?.let {
                                byteStringToByteArrayMethod.invoke(it) as? ByteArray
                            }
                        val generic = protoBytes(clusterPayloadField.get(payload))
                        "cluster case=${clusterCaseField.getInt(payload)} result=$result " +
                            "logs=[${readableRuns(logs)}] payload=[${readableRuns(generic)}]"
                    }

                    kind == CARD_PRESENTATION &&
                        cardKindField.declaringClass.isInstance(payload) -> {
                        val bytes = protoBytes(cardPayloadField.get(payload))
                        "card kind=${cardKindField.getInt(payload)} result=$result " +
                            "payload=[${readableRuns(bytes)}]"
                    }

                    else -> {
                        "other kind=$kind result=$result ${describe(payload)}"
                    }
                }
            Logger.info("DISCOVERY $line")
        } catch (exception: Exception) {
            Logger.info("DISCOVERY failed kind=$kind: $exception")
        }
    }

    override fun label(presentation: Any): String =
        try {
            val kind = presentationKindField.getInt(presentation)
            val payload = presentationPayloadField.get(presentation)
            when {
                kind == CLUSTER_PRESENTATION &&
                    clusterCaseField.declaringClass.isInstance(payload) -> {
                    "cluster${clusterCaseField.getInt(payload)}"
                }

                kind == CARD_PRESENTATION && cardKindField.declaringClass.isInstance(payload) -> {
                    "card${cardKindField.getInt(payload)}"
                }

                else -> {
                    "kind$kind"
                }
            }
        } catch (_: Exception) {
            "?"
        }

    // Temporary: readable strings of the whole node, so shelf titles can be found.
    override fun dumpNode(
        index: Int,
        node: Any,
        hasPresentation: Boolean,
    ) {
        try {
            val text = readableRuns(protoBytes(node), NODE_MAX_CHARS)
            Logger.info("DISCOVERY node #$index presentation=$hasPresentation strings=[$text]")
            val full = readableRuns(protoBytes(node), HIT_MAX_CHARS)
            if (HIT_WORDS.any { full.contains(it, ignoreCase = true) }) {
                Logger.info("DISCOVERY HIT node #$index strings=[$full]")
            }
        } catch (exception: Exception) {
            Logger.info("DISCOVERY node #$index failed: $exception")
        }
    }

    private fun protoBytes(value: Any?): ByteArray? =
        value
            ?.takeIf { protobufToByteArrayMethod.declaringClass.isInstance(it) }
            ?.let { protobufToByteArrayMethod.invoke(it) as? ByteArray }

    private fun describe(payload: Any?): String {
        if (payload == null) return "payload=null"
        val parts =
            payload.javaClass.declaredFields
                .filterNot { java.lang.reflect.Modifier.isStatic(it.modifiers) }
                .mapNotNull { field ->
                    try {
                        field.isAccessible = true
                        val value = field.get(payload) ?: return@mapNotNull null
                        when {
                            value is CharSequence || value is Number || value is Boolean -> {
                                "${field.name}=$value"
                            }

                            byteStringToByteArrayMethod.declaringClass.isInstance(value) -> {
                                val bytes = byteStringToByteArrayMethod.invoke(value) as? ByteArray
                                "${field.name}=<${readableRuns(bytes)}>"
                            }

                            protobufToByteArrayMethod.declaringClass.isInstance(value) -> {
                                "${field.name}=<${readableRuns(protoBytes(value))}>"
                            }

                            else -> {
                                null
                            }
                        }
                    } catch (_: Exception) {
                        null
                    }
                }
        val summary = parts.joinToString(" ")
        return "class=${payload.javaClass.name} $summary".take(DISCOVERY_MAX_CHARS)
    }

    private fun readableRuns(
        bytes: ByteArray?,
        limit: Int = DISCOVERY_MAX_CHARS,
    ): String {
        if (bytes == null) return ""
        val runs = mutableListOf<String>()
        val current = StringBuilder()
        for (byte in bytes) {
            val code = byte.toInt() and 0xFF
            if (code in 0x20..0x7E) {
                current.append(code.toChar())
            } else {
                if (current.length >= DISCOVERY_MIN_RUN) runs += current.toString()
                current.setLength(0)
            }
        }
        if (current.length >= DISCOVERY_MIN_RUN) runs += current.toString()
        return runs.joinToString(" | ").take(limit)
    }

    fun isAd(case: Int): Boolean =
        case in AD_CLUSTER_CASES ||
            case == GENERIC_AD_CARD ||
            case == GENERIC_AD_CLUSTER ||
            case == GENERIC_AD_DISCLOSURE_CLUSTER

    override fun isRemovable(case: Int): Boolean = isAd(case)

    override fun caseName(case: Int): String =
        when (case) {
            GENERIC_AD_CARD -> "card:itemAdInfo"
            GENERIC_AD_CLUSTER -> "cluster:adSlot"
            GENERIC_AD_DISCLOSURE_CLUSTER -> "cluster:adDisclosure"
            else -> case.toString()
        }

    private fun clusterCase(presentation: Any): Int {
        val payload = presentationPayloadField.get(presentation)
        if (payload == null || !clusterCaseField.declaringClass.isInstance(payload)) return 0
        val case = clusterCaseField.getInt(payload)
        return when {
            case in AD_CLUSTER_CASES -> case

            hasAdSlotMetadata(payload) -> GENERIC_AD_CLUSTER

            case == GENERIC_CLUSTER &&
                hasAdDisclosureMetadata(
                    payload,
                )
            -> GENERIC_AD_DISCLOSURE_CLUSTER

            else -> case
        }
    }

    private fun hasAdDisclosureMetadata(cluster: Any): Boolean {
        val genericPayload = clusterPayloadField.get(cluster) ?: return false
        val bytes = protobufToByteArrayMethod.invoke(genericPayload) as? ByteArray ?: return false
        val header = lengthDelimitedField(bytes, 6) ?: return false
        val controls = lengthDelimitedField(header, 7) ?: return false
        val primaryAction = lengthDelimitedField(controls, 14) ?: return false
        val overflow = lengthDelimitedField(primaryAction, 4) ?: return false
        return varintField(overflow, 1) == AD_OVERFLOW_ENUM.toLong() &&
            lengthDelimitedField(primaryAction, 10) != null
    }

    private fun hasAdSlotMetadata(cluster: Any): Boolean {
        val serverLogs = clusterServerLogsField.get(cluster) ?: return false
        val bytes = byteStringToByteArrayMethod.invoke(serverLogs) as? ByteArray ?: return false
        return bytes.containsSubsequence(AD_SLOT_MARKER) ||
            bytes.containsSubsequence(SPONSORED_CLUSTER_MARKER)
    }

    private fun ByteArray.containsSubsequence(needle: ByteArray): Boolean {
        if (needle.isEmpty() || needle.size > size) return false
        outer@ for (start in 0..size - needle.size) {
            for (offset in needle.indices) {
                if (this[start + offset] != needle[offset]) continue@outer
            }
            return true
        }
        return false
    }

    private fun lengthDelimitedField(
        message: ByteArray,
        target: Int,
    ): ByteArray? {
        var index = 0
        while (index < message.size) {
            val tag = readVarint(message, index) ?: return null
            val end = fieldEnd(message, tag) ?: return null
            if (fieldNumber(tag) == target && wireType(tag) == LENGTH_DELIMITED) {
                val length = readVarint(message, tag.nextIndex) ?: return null
                return message.copyOfRange(length.nextIndex, end)
            }
            index = end
        }
        return null
    }

    private fun varintField(
        message: ByteArray,
        target: Int,
    ): Long? {
        var index = 0
        while (index < message.size) {
            val tag = readVarint(message, index) ?: return null
            val end = fieldEnd(message, tag) ?: return null
            if (fieldNumber(tag) == target && wireType(tag) == VARINT) {
                return readVarint(message, tag.nextIndex)?.value
            }
            index = end
        }
        return null
    }

    private fun cardCase(presentation: Any): Int {
        val card = presentationPayloadField.get(presentation)
        if (card == null || !cardKindField.declaringClass.isInstance(card)) return 0
        val payload = cardPayloadField.get(card) ?: return 0
        val metadataFields = cardAdMetadataFields[payload.javaClass] ?: return 0
        return if (metadataFields.any { field ->
                val metadata = field.get(payload)
                metadata != null &&
                    adPresenceField.declaringClass.isInstance(metadata) &&
                    adPresenceField.getInt(metadata) and AD_INFO_PRESENT != 0
            }
        ) {
            GENERIC_AD_CARD
        } else {
            0
        }
    }

    companion object {
        fun from(
            classLoader: ClassLoader,
            targets: ResolvedTargets.Resolved,
        ): PresentationClassifier =
            PresentationClassifier(
                presentationKindField = targets.presentationKindField.resolve(classLoader),
                presentationPayloadField = targets.presentationPayloadField.resolve(classLoader),
                clusterCaseField = targets.clusterCaseField.resolve(classLoader),
                clusterPayloadField = targets.clusterPayloadField.resolve(classLoader),
                clusterServerLogsField = targets.clusterServerLogsField.resolve(classLoader),
                byteStringToByteArrayMethod =
                    targets.byteStringToByteArrayMethod.resolve(classLoader),
                protobufToByteArrayMethod = targets.protobufToByteArrayMethod.resolve(classLoader),
                cardKindField = targets.cardKindField.resolve(classLoader),
                cardPayloadField = targets.cardPayloadField.resolve(classLoader),
                cardAdMetadataFields =
                    targets.cardAdMetadataFields
                        .map { field -> field.resolve(classLoader) }
                        .groupBy(Field::getDeclaringClass),
                adPresenceField = targets.adPresenceField.resolve(classLoader),
            )

        private const val DISCOVERY_MIN_RUN = 5
        private const val DISCOVERY_MAX_CHARS = 1500
        private const val HIT_MAX_CHARS = 12_000
        private val HIT_WORDS = listOf("webtoon", "webcomic", "where to read")
        private const val NODE_MAX_CHARS = 4000
        val AD_CLUSTER_CASES = setOf(69, 85, 86, 224)
        const val CLUSTER_PRESENTATION = 1
        const val CARD_PRESENTATION = 2
        const val GENERIC_CLUSTER = 2
        const val AD_INFO_PRESENT = 2
        const val GENERIC_AD_CARD = -1
        const val GENERIC_AD_CLUSTER = -2
        const val GENERIC_AD_DISCLOSURE_CLUSTER = -3
        const val AD_OVERFLOW_ENUM = 3
        val AD_SLOT_MARKER = "ads_slot_".toByteArray(Charsets.US_ASCII)
        val SPONSORED_CLUSTER_MARKER = "sponsored_cluster".toByteArray(Charsets.US_ASCII)
    }
}
