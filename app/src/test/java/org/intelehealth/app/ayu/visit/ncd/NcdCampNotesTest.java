package org.intelehealth.app.ayu.visit.ncd;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;

public class NcdCampNotesTest {

    @Test
    public void titleThenIntroThenOneBulletPerPoint() {
        NcdCampNotes notes = new NcdCampNotes("Title", "Intro.", Arrays.asList("First.", "Second."));
        assertEquals("Title\nIntro.\n• First.\n• Second.", notes.asText());
    }

    @Test
    public void titleAndIntroWithoutPoints() {
        assertEquals("Title\nIntro.", new NcdCampNotes("Title", "Intro.", Collections.emptyList()).asText());
    }
}
