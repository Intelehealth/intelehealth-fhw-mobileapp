package org.intelehealth.cms.ui.internal.consent

/** The callbacks the screens raise; [ConsentActivity] adds the camera and permissions. */
internal class ConsentActions(
    val flow: ConsentFlow,
    val takePhoto: () -> Unit,
    val startRecording: () -> Unit,
    val play: () -> Unit,
)
