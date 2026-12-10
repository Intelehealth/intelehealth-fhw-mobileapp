package org.intelehealth.cms.core

/**
 * Identifies an SDK feature module. A value class rather than an enum so a new
 * module can be added without breaking `when` statements in host apps.
 */
@JvmInline
public value class ModuleId(
    public val value: String,
) {
    public companion object {
        public val AUTH: ModuleId = ModuleId("auth")
        public val DIRECTORY: ModuleId = ModuleId("directory")
        public val POLICY: ModuleId = ModuleId("policy")
        public val CONSENT: ModuleId = ModuleId("consent")
        public val EVIDENCE: ModuleId = ModuleId("evidence")
        public val RIGHTS: ModuleId = ModuleId("rights")
        public val GRIEVANCE: ModuleId = ModuleId("grievance")
        public val NOTIFICATIONS: ModuleId = ModuleId("notifications")
        public val WALLET: ModuleId = ModuleId("wallet")
    }
}
