package org.intelehealth.app.knowledgeEngine;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * The one place that decides what a "Take a picture" answer of the physical examination means: where its
 * picture box is drawn, whether it counts as an answer, whether its pictures were uploaded and how it reads
 * in the summary. The exam screen, Confirm's validation, the picture upload check and the summary all use
 * it, so the same rule holds for every exam (and every protocol that asks for its exams).
 * <p>
 * The exam mind map asks for a picture in three ways, and the pictures are kept on the exam's question
 * (where they are saved from, with their section tag) in all of them:
 * <ul>
 *     <li>as one of the question's answers, e.g. Face / Left eye / Nutrition &gt; "Take a picture"</li>
 *     <li>as the only follow-up of an answer, e.g. Pallor / Jaundice &gt; Yes &gt; "Take a picture"; the
 *     picture box is shown right away and the "Take a picture" node is never tapped</li>
 *     <li>as one of several follow-up questions of an answer, e.g. Oedema / Cyanosis / Joint swelling &gt;
 *     Yes, Skin &gt; Skin lesions present &gt; "Take a picture"; these are asked one after another in a
 *     nested list, which shows the picture box and also keeps the pictures on the "Take a picture" node</li>
 * </ul>
 */
public final class PictureAnswers {

    public static final String INPUT_TYPE_CAMERA = "camera";

    private PictureAnswers() {
    }

    public static boolean isCamera(Node node) {
        return node != null && INPUT_TYPE_CAMERA.equalsIgnoreCase(node.getInputType());
    }

    private static boolean hasOwnPictures(Node node) {
        return node != null && node.getImagePathList() != null && !node.getImagePathList().isEmpty();
    }

    /**
     * Fix for the Upload button staying after Yes was changed to No (physical exam Surgical scars, Swelling:
     * No / Yes / Take a picture): whether the selected answer of the question says there is nothing to show
     * ("No", "None"), so its picture box (and Upload) is hidden and "Take a picture" is unselected and
     * disabled (see {@link #isPictureDisabled(List)}).
     */
    public static boolean isBlockedByAnswer(Node question) {
        return question != null && isBlockedByAnswer(question.getOptionsList());
    }

    /** {@link #isBlockedByAnswer(Node)} for the question's options. */
    public static boolean isBlockedByAnswer(List<Node> options) {
        if (options == null) return false;
        for (Node option : options) {
            if (option.isSelected() && !isCamera(option) && isNoFindingAnswer(option)) return true;
        }
        return false;
    }

    private static boolean isNoFindingAnswer(Node option) {
        String text = option.getText() == null ? "" : option.getText().trim();
        return text.equalsIgnoreCase("No") || text.equalsIgnoreCase("None");
    }

    /**
     * Whether "Take a picture" is disabled: "Normal" is selected (e.g. Parotid swelling / Dry eyes physical
     * exam Face, Left eye, Right Eye, Ears, Neck, Mouth: Normal / findings / Take a picture). A normal finding
     * has nothing to take a picture of, so choosing "Normal" unselects the picture (see OptionSelection) and
     * its chip is shown disabled; picking a finding instead enables it again.
     * <p>
     * Fix for "Take a picture" staying selected next to "No" (Abdomen Examination Surgical scars / Swelling:
     * No / Yes / Take a picture, every protocol asking for them): "No" (or "None") has nothing to take a
     * picture of either, so it disables the picture the same way; "Yes" enables (and selects) it again (see
     * {@link #isYesAnswer(Node)}).
     */
    public static boolean isPictureDisabled(List<Node> options) {
        if (options == null) return false;
        if (isBlockedByAnswer(options)) return true;
        for (Node option : options) {
            if (option.isSelected() && !isCamera(option) && isNormalAnswer(option)) return true;
        }
        return false;
    }

    /**
     * Whether the option is the "Yes" answer of a question that also has "Take a picture" next to it (e.g.
     * Surgical scars, Swelling: No / Yes / Take a picture). Choosing it selects the picture (see
     * OptionSelection), so the picture box shows right away.
     */
    public static boolean isYesAnswer(Node option) {
        return option != null && !isCamera(option) && option.getText() != null
                && option.getText().trim().equalsIgnoreCase("Yes");
    }

    /**
     * Whether the option is an answer that leaves nothing to take a picture of ("Normal", "No", "None"), so
     * it and "Take a picture" are never selected together: choosing one unselects the other (see
     * OptionSelection).
     */
    public static boolean isPictureBlockingAnswer(Node option) {
        return option != null && !isCamera(option) && (isNormalAnswer(option) || isNoFindingAnswer(option));
    }

    private static boolean isNormalAnswer(Node option) {
        return option.getText() != null && option.getText().trim().equalsIgnoreCase("Normal");
    }

    /** The question's "Take a picture" answer that is selected, or null. */
    public static Node selectedPictureAnswer(Node question) {
        if (question == null || question.getOptionsList() == null) return null;
        for (Node option : question.getOptionsList()) {
            if (isCamera(option) && option.isSelected()) return option;
        }
        return null;
    }

    /** Whether a picture was taken for this node or anything below it. */
    public static boolean hasPicture(Node node) {
        if (node == null) return false;
        if (hasOwnPictures(node)) return true;
        if (node.getOptionsList() == null) return false;
        for (Node option : node.getOptionsList()) {
            if (hasPicture(option)) return true;
        }
        return false;
    }

    /**
     * Fix for two Upload buttons for one picture (Oedema / Cyanosis / Clubbing / Joint swelling / Deformity
     * of joint &gt; Yes, Skin &gt; Skin lesions present &gt; Take a picture): those pictures are drawn by the
     * nested question list, but they are also kept on the question, and the question drew its own picture
     * box (with its own Upload) for any picture it holds. Whether the question's pictures belong to a
     * picture question of such a nested list, so the question must not draw them again.
     */
    public static boolean isShownInNestedList(Node question) {
        if (question == null || isCamera(question) || question.getOptionsList() == null) return false;
        for (Node option : question.getOptionsList()) {
            if (!option.isSelected() || isCamera(option)) continue;
            List<Node> followUps = option.getOptionsList();
            if (followUps == null || followUps.size() < 2) continue;
            for (Node followUp : followUps) {
                if (isCamera(followUp)) return true;
            }
        }
        return false;
    }

    /**
     * Fix for Confirm saying a picture was not uploaded after its Upload was tapped (edit mode): the Upload
     * of a picture asked in a nested list marks that picture node, and the question was only marked as well
     * when the tap reached the question. Pictures count as uploaded when the question or every picture node
     * holding pictures was uploaded.
     */
    public static boolean isUploaded(Node question) {
        if (question == null) return true;
        if (question.isImageUploaded()) return true;
        boolean[] foundUploadedNode = {false};
        boolean noneMissing = allPictureNodesUploaded(question, foundUploadedNode);
        return foundUploadedNode[0] && noneMissing;
    }

    private static boolean allPictureNodesUploaded(Node node, boolean[] foundUploadedNode) {
        if (node.getOptionsList() == null) return true;
        for (Node option : node.getOptionsList()) {
            if (isCamera(option) && hasOwnPictures(option)) {
                if (!option.isImageUploaded()) return false;
                foundUploadedNode[0] = true;
            }
            if (!allPictureNodesUploaded(option, foundUploadedNode)) return false;
        }
        return true;
    }

    /**
     * Fix for the Physical Examination summary not showing "Picture taken" for a picture that was taken
     * and uploaded (e.g. Pallor &gt; Yes &gt; Take a picture): the summary lists the selected answers, and a
     * picture asked as the only follow-up of an answer is never tapped, so it was never selected. Marks
     * every "Take a picture" answer of the question as answered exactly when it has a picture, so the
     * summary and the validation read the same answers as the screen shows.
     */
    public static void syncAnswers(Node question) {
        if (question == null || question.getOptionsList() == null) return;
        dropPicturesNotAskedFor(question);
        boolean questionHasPictures = hasOwnPictures(question);
        // with "No" or "Normal" the pictures were dropped above (choosing "Normal" unselects "Take a picture")
        boolean blocked = isBlockedByAnswer(question) || isPictureDisabled(question.getOptionsList());
        boolean picturesOnThisAnswer = questionHasPictures && !isShownInNestedList(question);
        for (Node option : question.getOptionsList()) {
            if (isCamera(option)) {
                // asked as one of the question's answers: its pictures are kept on the question
                boolean taken = !blocked && (picturesOnThisAnswer || hasOwnPictures(option));
                if (option.isSelected() && !taken) {
                    option.setSelected(false);
                    option.setDataCaptured(false);
                } else if (!option.isSelected() && taken) {
                    // Fix for the summary showing no "Picture taken" for a picture that is saved: the saved
                    // picture is an answer too
                    option.setSelected(true);
                    option.setDataCaptured(true);
                }
                continue;
            }
            syncFollowUps(option, questionHasPictures);
        }
    }

    /**
     * Whether a selected answer of the question asks for a picture: "Take a picture" itself, or right below
     * it (Pallor &gt; Yes &gt; Take a picture, or a nested question list with one, as in Oedema &gt; Yes). With a
     * "No" answer it does not (see {@link #isBlockedByAnswer(Node)}), nor with "Normal" (see
     * {@link #isPictureDisabled(List)}). The exam screen shows the picture box exactly when this is true.
     */
    public static boolean isAskedForPicture(List<Node> options) {
        if (options == null || isBlockedByAnswer(options) || isPictureDisabled(options)) return false;
        for (Node option : options) {
            if (!option.isSelected()) continue;
            if (isCamera(option)) return true;
            if (option.getOptionsList() == null) continue;
            for (Node child : option.getOptionsList()) {
                if (isCamera(child)) return true;
            }
        }
        return false;
    }

    /**
     * Fix for the "Please answer all general exam questions" alert and the "upload pending" message on
     * Confirm after the answers were changed (edit mode, e.g. Dry eyes physical exam Skin: Skin lesions
     * present &gt; Take a picture, then other answers): the question kept pictures that no selected answer
     * asks for any more and that are not shown on screen. They counted as an answer and, never uploaded,
     * blocked Confirm. Drops them, as the screen does when it removes the picture box:
     * <ul>
     *     <li>no selected answer asks for a picture: all the question's pictures</li>
     *     <li>the picture is asked in a nested question list: the pictures that are not on a picture
     *     question of that list (those are the ones shown, and uploaded, there)</li>
     * </ul>
     */
    public static void dropPicturesNotAskedFor(Node question) {
        if (question == null || question.getOptionsList() == null || !hasOwnPictures(question)) return;
        List<String> keep;
        if (!isAskedForPicture(question.getOptionsList())) {
            keep = new ArrayList<>();
        } else if (isShownInNestedList(question) && selectedPictureAnswer(question) == null) {
            // Fix for pictures lost on Confirm (edit mode, Skin > Skin lesions present > Take a picture): the
            // pictures are kept on the question, but its nested "Take a picture" did not always hold them, and
            // they were dropped here as "not shown". Show them on that nested picture question instead.
            showQuestionPicturesInNestedList(question);
            return;
        } else {
            return;
        }
        if (keep.size() == question.getImagePathList().size()) return;
        for (String image : new ArrayList<>(question.getImagePathList())) {
            if (!keep.contains(image) && question.getImagePathListWithSectionTag() != null)
                question.getImagePathListWithSectionTag().remove(image);
        }
        question.setImagePathList(keep);
        if (keep.isEmpty()) question.setImageUploaded(false);
    }

    /**
     * Fix for pictures that were taken but not shown, uploaded or summarised (edit mode, e.g. Skin > Skin
     * lesions present / Oedema / Deformity of joint &gt; Yes &gt; Take a picture): such a picture is asked in a
     * nested question list. The question keeps the pictures (they are saved from there) and only the nested
     * "Take a picture" draws them ({@link #isShownInNestedList(Node)}). When that nested node lost them (the
     * answer was redrawn or reopened for editing), the question drew nothing either, so:
     * <ul>
     *     <li>the pictures were invisible, and a new one was taken next to the old ones (shown twice)</li>
     *     <li>Confirm dropped them, so the summary showed "Take a picture" instead of "Picture taken"</li>
     *     <li>Upload marked only the nested node, while the question's pictures stayed "not uploaded"</li>
     * </ul>
     * Puts the question's pictures that are missing on the selected answer's nested "Take a picture" there,
     * with the question's upload state, so the screen, Confirm and the summary see the same pictures.
     */
    public static void showQuestionPicturesInNestedList(Node question) {
        if (!hasOwnPictures(question) || !isShownInNestedList(question)) return;
        Node pictureQuestion = null;
        for (Node option : question.getOptionsList()) {
            if (!option.isSelected() || isCamera(option) || option.getOptionsList() == null) continue;
            for (Node followUp : option.getOptionsList()) {
                if (isCamera(followUp)) {
                    pictureQuestion = followUp;
                    break;
                }
            }
            if (pictureQuestion != null) break;
        }
        if (pictureQuestion == null) return;
        if (pictureQuestion.getImagePathList() == null) pictureQuestion.setImagePathList(new ArrayList<>());
        boolean hadOwnPictures = hasOwnPictures(pictureQuestion);
        Set<String> onPictureQuestion = new HashSet<>(pictureQuestion.getImagePathList());
        boolean added = false;
        for (String image : question.getImagePathList()) {
            if (onPictureQuestion.add(image)) {
                pictureQuestion.getImagePathList().add(image);
                added = true;
            }
        }
        if (!added) return;
        // the question's Upload state covers its pictures; one the nested node did not have needs uploading
        // only when the question's pictures were not uploaded
        pictureQuestion.setImageUploaded(question.isImageUploaded() && (!hadOwnPictures || pictureQuestion.isImageUploaded()));
        if (pictureQuestion.isImageUploaded()) {
            pictureQuestion.setSelected(true);
            pictureQuestion.setDataCaptured(true);
        }
    }

    private static void syncFollowUps(Node answer, boolean questionHasPictures) {
        List<Node> followUps = answer.getOptionsList();
        if (followUps == null || followUps.isEmpty()) return;
        for (Node followUp : followUps) {
            if (isCamera(followUp)) {
                boolean taken;
                if (!answer.isSelected()) taken = false;
                else if (followUps.size() == 1) taken = questionHasPictures || hasOwnPictures(followUp);
                else taken = hasOwnPictures(followUp);
                followUp.setSelected(taken);
                followUp.setDataCaptured(taken);
            } else {
                syncFollowUps(followUp, questionHasPictures);
            }
        }
    }
}
