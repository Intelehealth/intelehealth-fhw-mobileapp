package org.intelehealth.app.ayu.visit.ncd;

import androidx.annotation.Nullable;

import org.intelehealth.app.ayu.visit.ncd.NcdCampRules.Condition;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * What a camp visit adds to a normal visit, from the conditions its screening visit flagged (no Android code,
 * so it is unit tested). Other visits have no camp plan (null).
 */
public final class NcdCampPlan {

    // Protocol (file) names in engines/
    public static final String DM_CONFIRMATION = "Diabetes Confirmation";
    public static final String HTN_CONFIRMATION = "Hypertension Confirmation";

    private final Set<Condition> conditions;

    NcdCampPlan(Set<Condition> conditions) {
        this.conditions = conditions;
    }

    // The confirmation protocols for this patient (Diabetes first); Visit reason pre-selects and locks these
    public List<String> confirmations() {
        List<String> names = new ArrayList<>();
        if (conditions.contains(Condition.DIABETES)) names.add(DM_CONFIRMATION);
        if (conditions.contains(Condition.HYPERTENSION)) names.add(HTN_CONFIRMATION);
        return names;
    }

    // Confirmation protocols are left out of every visit except a camp visit for that condition
    public static boolean isHidden(@Nullable NcdCampPlan plan, String protocolName) {
        for (String name : new String[]{DM_CONFIRMATION, HTN_CONFIRMATION}) {
            if (name.equalsIgnoreCase(protocolName)) return plan == null || !plan.confirmations().contains(name);
        }
        return false;
    }

    // Camp for hypertension takes up to 3 BP readings, by the same rule as screening; camp for diabetes only takes one
    public static boolean usesMultipleReadings(@Nullable NcdCampPlan plan) {
        return plan != null && plan.conditions.contains(Condition.HYPERTENSION);
    }
}
