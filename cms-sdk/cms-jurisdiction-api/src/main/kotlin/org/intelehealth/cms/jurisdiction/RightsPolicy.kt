package org.intelehealth.cms.jurisdiction

/** Which data principal rights exist in this jurisdiction. */
public interface RightsPolicy {
    public val supportedRights: Set<DataPrincipalRight>

    public fun supports(right: DataPrincipalRight): Boolean = right in supportedRights
}

/** A right a data principal can exercise. Open set. */
@JvmInline
public value class DataPrincipalRight(
    public val value: String,
) {
    public companion object {
        public val ACCESS: DataPrincipalRight = DataPrincipalRight("ACCESS")
        public val CORRECTION: DataPrincipalRight = DataPrincipalRight("CORRECTION")
        public val ERASURE: DataPrincipalRight = DataPrincipalRight("ERASURE")
        public val NOMINATION: DataPrincipalRight = DataPrincipalRight("NOMINATION")
        public val WITHDRAWAL: DataPrincipalRight = DataPrincipalRight("WITHDRAWAL")
        public val PORTABILITY: DataPrincipalRight = DataPrincipalRight("PORTABILITY")
    }
}
