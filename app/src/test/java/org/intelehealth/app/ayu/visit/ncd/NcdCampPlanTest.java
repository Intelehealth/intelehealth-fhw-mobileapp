package org.intelehealth.app.ayu.visit.ncd;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.intelehealth.app.ayu.visit.ncd.NcdCampRules.Condition;
import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;

public class NcdCampPlanTest {

    private static final NcdCampPlan DIABETES = new NcdCampPlan(EnumSet.of(Condition.DIABETES));
    private static final NcdCampPlan HYPERTENSION = new NcdCampPlan(EnumSet.of(Condition.HYPERTENSION));
    private static final NcdCampPlan BOTH = new NcdCampPlan(EnumSet.allOf(Condition.class));
    private static final NcdCampPlan UNKNOWN = new NcdCampPlan(EnumSet.noneOf(Condition.class));

    @Test
    public void confirmationsFollowTheScreenedConditions() {
        assertEquals(Collections.singletonList("Diabetes Confirmation"), DIABETES.confirmations());
        assertEquals(Collections.singletonList("Hypertension Confirmation"), HYPERTENSION.confirmations());
        assertEquals(Arrays.asList("Diabetes Confirmation", "Hypertension Confirmation"), BOTH.confirmations());
        assertTrue(UNKNOWN.confirmations().isEmpty());
    }

    // Normal and screening visits have no camp plan
    @Test
    public void confirmationsAreHiddenOutsideACampVisit() {
        assertTrue(NcdCampPlan.isHidden(null, "Diabetes Confirmation"));
        assertTrue(NcdCampPlan.isHidden(null, "Hypertension Confirmation"));
    }

    @Test
    public void onlyTheOtherConditionIsHiddenInACampVisit() {
        assertFalse(NcdCampPlan.isHidden(DIABETES, "Diabetes Confirmation"));
        assertTrue(NcdCampPlan.isHidden(DIABETES, "Hypertension Confirmation"));
        assertTrue(NcdCampPlan.isHidden(HYPERTENSION, "Diabetes Confirmation"));
        assertFalse(NcdCampPlan.isHidden(BOTH, "Hypertension Confirmation"));
    }

    @Test
    public void otherProtocolsAreNeverHiddenByTheCampPlan() {
        for (String name : new String[]{"Fever", "Screening for Diabetes", "Screening for Hypertension", "NCD - No complaints"}) {
            assertFalse(NcdCampPlan.isHidden(null, name));
            assertFalse(NcdCampPlan.isHidden(BOTH, name));
        }
    }

    @Test
    public void onlyCampForHypertensionTakesSeveralBpReadings() {
        assertTrue(NcdCampPlan.usesMultipleReadings(HYPERTENSION));
        assertTrue(NcdCampPlan.usesMultipleReadings(BOTH));
        assertFalse(NcdCampPlan.usesMultipleReadings(DIABETES));
        assertFalse(NcdCampPlan.usesMultipleReadings(UNKNOWN));
        assertFalse(NcdCampPlan.usesMultipleReadings(null));
    }
}
