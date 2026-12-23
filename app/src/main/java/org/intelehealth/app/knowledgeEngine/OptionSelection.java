package org.intelehealth.app.knowledgeEngine;

import java.util.ArrayList;
import java.util.List;

/**
 * The one place where tapping an answer option changes which options of a question are selected. Every
 * protocol question (history, associated symptoms, physical exam; top level and nested) is shown with
 * {@link org.intelehealth.app.ayu.visit.reason.adapter.OptionsChipsGridAdapter}, which uses this class.
 * <p>
 * Common fix for issues that kept coming back protocol by protocol (e.g. Skin Examination > Type of skin
 * lesions? > Other > Describe staying on screen and in the answers after another option was picked):
 * a tap can also unselect options the user did not tap (an exclusive "Other"/"None", the previous answer
 * of a single choice question), but the screens only cleaned up after the tapped option. The answers
 * under every option a tap unselects are now cleared here, so the screens, the validation and the
 * summary all see the same thing whichever protocol, and whichever option, it is.
 */
public final class OptionSelection {

    public static final String INPUT_TYPE_TEXT = "text";

    private OptionSelection() {
    }

    /**
     * Applies a tap on {@code items.get(index)} of {@code question} and clears the answers under every
     * option the tap unselected (the tapped one included, when the tap unselected it).
     *
     * @return the options the tap unselected
     */
    public static List<Node> toggle(Node question, List<Node> items, int index) {
        boolean[] wasSelected = new boolean[items.size()];
        for (int i = 0; i < items.size(); i++) wasSelected[i] = items.get(i).isSelected();

        applyTap(question, items, index);

        List<Node> unselected = new ArrayList<>();
        for (int i = 0; i < items.size(); i++) {
            Node option = items.get(i);
            if (wasSelected[i] && !option.isSelected()) {
                clearAnswers(option);
                unselected.add(option);
            }
        }
        return unselected;
    }

    /** The selection rules of a tap (from OptionsChipsGridAdapter), with "Take a picture" kept apart. */
    private static void applyTap(Node question, List<Node> items, int index) {
        Node node = items.get(index);
        // Fix for "Take a picture" and the answer replacing each other (physical exam Surgical scars,
        // Swelling: No / Yes / Take a picture; also Nutrition, Front of chest, Additional findings): these
        // questions are single choice, so choosing the picture unselected Yes, and choosing No unselected the
        // picture. A picture goes with the answer, it is not another answer: tapping it only toggles it, and
        // tapping an answer leaves it as it is. Whether its picture box is shown follows the answer (see
        // PictureAnswers.isBlockedByAnswer).
        if (PictureAnswers.isCamera(node)) {
            // Fix for "Take a picture" being selectable together with "Normal" (Parotid swelling and every
            // protocol asking for HEENT Face / Ears / Neck / Mouth, Nutrition, Finger nails, ...): a normal
            // finding has nothing to take a picture of, so "Normal" and the picture are never selected
            // together. Likewise "No" / "None" (Surgical scars, Swelling).
            // Choosing the picture while one of them is selected unselects that answer (toggle then clears
            // it), so the picture box opens; choosing that answer again unselects the picture (see below).
            if (!node.isSelected()) {
                for (Node item : items) {
                    if (item.isSelected() && PictureAnswers.isPictureBlockingAnswer(item)) item.setSelected(false);
                }
            }
            node.setSelected(!node.isSelected());
            return;
        }
        boolean[] pictureSelected = new boolean[items.size()];
        for (int i = 0; i < items.size(); i++) pictureSelected[i] = PictureAnswers.isCamera(items.get(i)) && items.get(i).isSelected();
        applyAnswerTap(question, items, index);
        // choosing "Normal", "No" or "None" unselects "Take a picture" (toggle then clears it like any
        // unselected option); choosing "Yes" selects it (Surgical scars, Swelling: No / Yes / Take a
        // picture); any other answer keeps it as it was
        boolean pictureDisabled = PictureAnswers.isPictureDisabled(items);
        boolean yesChosen = node.isSelected() && PictureAnswers.isYesAnswer(node);
        for (int i = 0; i < items.size(); i++) {
            if (PictureAnswers.isCamera(items.get(i)))
                items.get(i).setSelected((pictureSelected[i] || yesChosen) && !pictureDisabled);
        }
    }

    /** The selection rules of a tap on an answer, unchanged from OptionsChipsGridAdapter. */
    private static void applyAnswerTap(Node question, List<Node> items, int index) {
        Node node = items.get(index);
        if (!question.isMultiChoice()) {
            if (question.isEnableExclusiveOption()) {
                // Fix for an option that could not be unselected (e.g. Painful periods, physical exam Q2
                // "Nutrition status", whose options use enable-exclusive-option): the loop below also
                // unselects the tapped option, so toggling it afterwards always selected it again.
                // Toggle from the state it had before the tap instead.
                boolean wasSelected = node.isSelected();
                if (!node.isExclusiveOption()) {
                    for (int i = 0; i < items.size(); i++) {
                        if (!items.get(i).isExclusiveOption()) items.get(i).setSelected(false);
                    }
                }
                node.setSelected(!wasSelected);
            } else {
                for (int i = 0; i < items.size(); i++) {
                    if (i == index) node.setSelected(!node.isSelected());
                    else items.get(i).setSelected(false);
                }
            }
        } else {
            // Fix for "None" not unselecting the other answers: "None" counts as exclusive here even
            // when the protocol does not mark it (see Node.isExcludedFromMultiChoiceInMultiChoice)
            if (node.isExcludedFromMultiChoiceInMultiChoice()) {
                for (int i = 0; i < items.size(); i++) {
                    if (i != index && !items.get(i).isExclusiveOption()) items.get(i).setSelected(false);
                }
            } else {
                for (int i = 0; i < items.size(); i++) {
                    if (items.get(i).isExcludedFromMultiChoiceInMultiChoice() && !node.isExclusiveOption())
                        items.get(i).setSelected(false);
                }
            }
            node.setSelected(!node.isSelected());
        }
    }

    /**
     * Clears what was answered under an option that is no longer selected (its nested questions, its
     * "Describe" text field), so it is neither shown, counted as an answer, nor saved.
     */
    public static void clearAnswers(Node option) {
        option.setSelected(false);
        option.setDataCaptured(false);
        option.unselectAllNestedNode();
    }

    /**
     * Whether the option asks for typed input shown under the options: either it is a text field itself
     * (Skin Examination "Other") or its follow-up is one (Dry eyes "Other" > Describe, see
     * Node.isUserInputsTypeNode).
     */
    public static boolean isTextInput(Node option) {
        if (option == null) return false;
        return INPUT_TYPE_TEXT.equalsIgnoreCase(option.getInputType()) || option.isUserInputsTypeNode();
    }

    /**
     * Whether the text field of a question's options (e.g. "Other" > Describe) should still be shown:
     * only while an option asking for typed input is selected.
     */
    public static boolean hasSelectedTextInput(List<Node> options) {
        if (options == null) return false;
        for (Node option : options) {
            if (option.isSelected() && isTextInput(option)) return true;
        }
        return false;
    }
}
