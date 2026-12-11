package org.intelehealth.cms.core

/**
 * The fiduciary's active privacy policy: the version consent is given under, and the
 * purposes it asks about. Fetched by cms-policy, used by cms-consent; kept in core so
 * the two modules share it without depending on each other.
 */
public class ActivePolicy(
    public val policyId: String,
    public val version: String,
    public val purposes: List<Purpose>,
) {
    public fun purpose(id: PurposeId): Purpose? = purposes.firstOrNull { it.id == id }

    override fun toString(): String = "ActivePolicy($policyId v$version, ${purposes.size} purposes)"
}

@JvmInline
public value class PurposeId(
    public val value: String,
)

/** One purpose the patient says yes or no to. A [required] purpose gates registration. */
public class Purpose(
    public val id: PurposeId,
    public val name: String,
    public val description: String?,
    public val required: Boolean,
    /** The data point the purpose covers, sent as data_point_id. Open question B17. */
    public val dataPointId: String?,
) {
    override fun toString(): String = "Purpose(${id.value}, required=$required)"
}
