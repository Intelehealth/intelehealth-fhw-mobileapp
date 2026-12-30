package org.intelehealth.app.ayu.visit.reason;

import android.app.Activity;
import android.content.Context;
import android.os.Bundle;
import android.os.Handler;
import org.intelehealth.app.utilities.CustomLog;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.gson.Gson;

import org.intelehealth.app.R;
import org.intelehealth.app.ayu.visit.VisitCreationActionListener;
import org.intelehealth.app.ayu.visit.VisitCreationActivity;
import org.intelehealth.app.ayu.visit.common.OnItemSelection;
import org.intelehealth.app.ayu.visit.common.VisitUtils;
import org.intelehealth.app.ayu.visit.common.adapter.QuestionsListingAdapter;
import org.intelehealth.app.ayu.visit.model.CommonVisitData;
import org.intelehealth.app.ayu.visit.model.ComplainBasicInfo;
import org.intelehealth.app.knowledgeEngine.Node;
import org.intelehealth.app.models.AnswerResult;
import org.intelehealth.app.utilities.DialogUtils;
import org.intelehealth.app.utilities.SessionManager;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * A simple {@link Fragment} subclass.
 * Use the {@link VisitReasonQuestionsFragment#newInstance} factory method to
 * create an instance of this fragment.
 */
public class VisitReasonQuestionsFragment extends Fragment {

    private List<String> mSelectedComplains = new ArrayList<>();
    private VisitCreationActionListener mActionListener;
    SessionManager sessionManager;
    private List<Node> mChiefComplainRootNodeList = new ArrayList<>();
    private int mCurrentComplainNodeIndex = 0;
    private Node mCurrentNode;
    private boolean mIsEditMode = false;

    public VisitReasonQuestionsFragment() {
        // Required empty public constructor
    }


    public static VisitReasonQuestionsFragment newInstance(CommonVisitData commonVisitData, boolean isEditMode, List<Node> nodeList) {
        VisitReasonQuestionsFragment fragment = new VisitReasonQuestionsFragment();
        fragment.mIsEditMode = isEditMode;
        fragment.mChiefComplainRootNodeList = nodeList;
        fragment.mCurrentNode = fragment.mChiefComplainRootNodeList.get(fragment.mCurrentComplainNodeIndex);
        return fragment;
    }

    /**
     * Whether the Associated symptoms section has answers that were not confirmed with its Submit button.
     * Its Submit marks the section as captured; selecting or changing any symptom answer clears that.
     */
    private boolean isAssociatedSymptomsSectionNotSubmitted() {
        if (mChiefComplainRootNodeList == null) return false;
        for (Node node : mChiefComplainRootNodeList) {
            if (node != null && node.getText() != null && node.getText().trim().equalsIgnoreCase(Node.ASSOCIATE_SYMPTOMS)
                    && node.getOptionsList() != null && !node.getOptionsList().isEmpty()
                    && !node.isDataCaptured()) {
                return true;
            }
        }
        return false;
    }

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

    }

    @Override
    public void onAttach(@NonNull Context context) {
        super.onAttach(context);
        mActionListener = (VisitCreationActionListener) context;
    }


    //private List<Node> mCurrentRootOptionList = new ArrayList<>();
    private int mCurrentComplainNodeOptionsIndex = 0;
    private QuestionsListingAdapter mQuestionsListingAdapter;
    private HashMap<Integer, ComplainBasicInfo> mRootComplainBasicInfoHashMap = new HashMap<>();

    // Fix for question numbers not matching the protocol index: the protocol's question number of the
    // Associated symptoms section when it is shown inside the first complaint (0 = shown at the end, as
    // before), and its position in the question list once it is shown (-1 = not shown yet).
    private int mInlineAssociateSymptomsQuestionNumber = 0;
    private int mInlineAssociateSymptomsAdapterPosition = -1;
    // The protocol the Associated symptoms section is shown in: the first one, or the last one when several
    // are selected and the common questions are asked once at the end
    private int mInlineProtocolIndex = 0;

    /**
     * @return the protocol's question number for the Associated symptoms section when it should be shown in
     * its place among the first complaint's questions, or 0 to show it after all the questions as before.
     * It is shown in its place only when the protocol numbers it ("index") and puts it after the first
     * question and before the last one; with several complaints, the combined section is shown after all
     * their own questions, before the common questions at the end of the last complaint.
     */
    private int findInlineAssociateSymptomsQuestionNumber() {
        if (mChiefComplainRootNodeList == null || mChiefComplainRootNodeList.size() < 2) return 0;
        Node firstComplain = mChiefComplainRootNodeList.get(0);
        Node lastRoot = mChiefComplainRootNodeList.get(mChiefComplainRootNodeList.size() - 1);
        if (!Node.ASSOCIATE_SYMPTOMS.equalsIgnoreCase(lastRoot.getText())
                || lastRoot.getOptionsList() == null || lastRoot.getOptionsList().isEmpty()) return 0;
        if (Node.ASSOCIATE_SYMPTOMS.equalsIgnoreCase(firstComplain.getText())) return 0;
        // several protocols (VisitUtils.moveCommonQuestionsToEnd): only the last one has the number
        mInlineProtocolIndex = firstComplain.getAssociateSymptomsQuestionNumber() > 0 ? 0 : mChiefComplainRootNodeList.size() - 2;
        Node inlineComplain = mChiefComplainRootNodeList.get(mInlineProtocolIndex);
        int number = inlineComplain.getAssociateSymptomsQuestionNumber();
        int questionCount = inlineComplain.getOptionsList() == null ? 0 : inlineComplain.getOptionsList().size();
        return number >= 2 && number <= questionCount ? number : 0;
    }

    /**
     * Converts a position in the question list to the position of that question in its complaint, as the
     * rest of this fragment counts them. With the Associated symptoms section shown in its place, the list
     * holds one extra item: the questions after it sit one place lower in the list, and the section itself
     * counts as the question before it (so its Submit goes on to the question after it).
     */
    /**
     * @return true when the first complaint's next question is the one the protocol puts right after the
     * Associated symptoms section, and that section has not been shown yet
     */
    private boolean isTimeToShowAssociateSymptomsInline() {
        return mInlineAssociateSymptomsQuestionNumber > 0
                && mCurrentComplainNodeIndex == mInlineProtocolIndex
                && mInlineAssociateSymptomsAdapterPosition < 0
                && !mQuestionsListingAdapter.isIsAssociateSymptomsLoaded()
                && mCurrentComplainNodeOptionsIndex == mInlineAssociateSymptomsQuestionNumber - 1;
    }

    private int toComplainQuestionIndex(int adapterPosition) {
        int position = adapterPosition;
        if (mInlineAssociateSymptomsAdapterPosition >= 0 && adapterPosition >= mInlineAssociateSymptomsAdapterPosition) position--;
        // Fix for the next question showing too early with several protocols: the questions of the protocols
        // before the current one were counted too, so changing an earlier protocol's answer moved the
        // current protocol on. They are now below 0, i.e. already answered.
        if (!mRootComplainBasicInfoHashMap.get(mCurrentComplainNodeIndex).isAssociateSymptom()) {
            for (int i = 0; i < mCurrentComplainNodeIndex; i++) position -= mChiefComplainRootNodeList.get(i).getOptionsList().size();
        }
        return position;
    }

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container,
                             Bundle savedInstanceState) {
        // Inflate the layout for this fragment


        View view = inflater.inflate(R.layout.fragment_visit_reason_questions, container, false);

        if (mIsEditMode) {
            view.findViewById(R.id.ll_footer).setVisibility(View.VISIBLE);
            view.findViewById(R.id.btn_submit).setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    // The Associated symptoms section has its own Submit. Changing any answer there clears its
                    // "submitted" state, so don't let Confirm skip it: ask the user to submit the section first.
                    if (isAssociatedSymptomsSectionNotSubmitted()) {
                        new DialogUtils().showCommonDialog(requireActivity(), 0, getString(R.string.alert_label_txt),
                                getString(R.string.submit_associated_symptoms_before_proceeding), true,
                                getString(R.string.generic_ok), getString(R.string.cancel), action -> {
                                });
                        return;
                    }
                    mActionListener.onFormSubmitted(VisitCreationActivity.STEP_3_VISIT_REASON_QUESTION_SUMMARY, mIsEditMode, null);

                }
            });
            view.findViewById(R.id.btn_cancel).setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    if (mIsEditMode && ((VisitCreationActivity) requireActivity()).isEditTriggerFromVisitSummary()) {
                        requireActivity().setResult(Activity.RESULT_OK);
                        requireActivity().finish();
                    }
                }
            });
        }
        RecyclerView recyclerView = view.findViewById(R.id.rcv_questions);
        LinearLayoutManager linearLayoutManager = new LinearLayoutManager(getActivity());
        linearLayoutManager.setOrientation(LinearLayoutManager.VERTICAL);
        linearLayoutManager.setStackFromEnd(!mIsEditMode);
        linearLayoutManager.setReverseLayout(false);
        linearLayoutManager.setSmoothScrollbarEnabled(true);
        recyclerView.setLayoutManager(linearLayoutManager);
        DefaultOnItemSelection itemSelectionListener = new DefaultOnItemSelection(recyclerView);
        //mCurrentRootOptionList = mCurrentNode.getOptionsList();

        for (int i = 0; i < mChiefComplainRootNodeList.size(); i++) {
            CustomLog.v("VISIT_REASON", new Gson().toJson(mChiefComplainRootNodeList.get(i)));
            ComplainBasicInfo complainBasicInfo = new ComplainBasicInfo();
            complainBasicInfo.setComplainName(mChiefComplainRootNodeList.get(i).getText());
            complainBasicInfo.setComplainNameByLocale(mChiefComplainRootNodeList.get(i).findDisplay());
            complainBasicInfo.setOptionSize(mChiefComplainRootNodeList.get(i).getOptionsList().size());
            // Fix for question numbers not matching the protocol index: pass on the Associated symptoms
            // question number so the question counter can skip it.
            complainBasicInfo.setAssociateSymptomsQuestionNumber(mChiefComplainRootNodeList.get(i).getAssociateSymptomsQuestionNumber());
            if (complainBasicInfo.getComplainName().equalsIgnoreCase(Node.ASSOCIATE_SYMPTOMS)) {
                complainBasicInfo.setComplainNameByLocale(getString(R.string.associated_symptoms_header_visit_creation));
                complainBasicInfo.setAssociateSymptom(true);
            }
            mRootComplainBasicInfoHashMap.put(i, complainBasicInfo);
        }
        // Fix for question numbers not matching the protocol index: show the Associated symptoms section at
        // the position the protocol gives it in the first complaint (e.g. question 6 of Abdominal distention)
        // instead of after all the questions.
        mInlineAssociateSymptomsQuestionNumber = findInlineAssociateSymptomsQuestionNumber();
        mInlineAssociateSymptomsAdapterPosition = -1;
        if (mInlineAssociateSymptomsQuestionNumber > 0)
            mRootComplainBasicInfoHashMap.get(mInlineProtocolIndex).setAssociateSymptomsShownInline(true);
        mQuestionsListingAdapter = new QuestionsListingAdapter(recyclerView, getActivity(), false, false, null, mCurrentComplainNodeIndex, mRootComplainBasicInfoHashMap, mIsEditMode, itemSelectionListener);
        mQuestionsListingAdapter.setAssociateSymptomsInline(mInlineAssociateSymptomsQuestionNumber > 0);
//        mQuestionsListingAdapter = new QuestionsListingAdapter(recyclerView, getActivity(), false, false, null, mCurrentComplainNodeIndex, mRootComplainBasicInfoHashMap, mIsEditMode, new OnItemSelection() {
//            @Override
//            public void onSelect(Node node, int index, boolean isSkipped, Node parentNode) {
//                Log.v("onSelect QuestionsListingAdapter", "index - " + index + " \t mCurrentComplainNodeOptionsIndex - " + mCurrentComplainNodeOptionsIndex);
//                Log.v("onSelect QuestionsListingAdapter", "node - " + node.getText());
//                // avoid the scroll for old data change
//                if (mCurrentComplainNodeOptionsIndex - index >= 1) {
//                    Log.v("onSelect", "Scrolling index - " + index);
//                    VisitUtils.scrollNow(recyclerView, 100, 0, 1000, mIsEditMode);
//                    return;
//                }
//                if (isSkipped) {
//                    boolean isRequiredToUnselectParent = mQuestionsListingAdapter.geItems().get(index).getOptionsList() == null || mQuestionsListingAdapter.geItems().get(index).size() <= 1;
//                    if (isRequiredToUnselectParent) {
//                        mQuestionsListingAdapter.geItems().get(index).setSelected(false);
//                        mQuestionsListingAdapter.geItems().get(index).setDataCaptured(false);
//                    }
//
//                    if (mQuestionsListingAdapter.geItems().get(index).getOptionsList() != null && mQuestionsListingAdapter.geItems().get(index).getOptionsList().size() > 0)
//                        for (int i = 0; i < mQuestionsListingAdapter.geItems().get(index).getOptionsList().size(); i++) {
//                            mQuestionsListingAdapter.geItems().get(index).getOptionsList().get(i).setSelected(false);
//                            mQuestionsListingAdapter.geItems().get(index).getOptionsList().get(i).setDataCaptured(false);
//                        }
//                    if (mQuestionsListingAdapter.geItems().get(index).isRequired()) {
//                        mQuestionsListingAdapter.notifyItemChanged(index);
//                        return;
//                    } else {
//                        new Handler().postDelayed(new Runnable() {
//                            @Override
//                            public void run() {
//                                mQuestionsListingAdapter.notifyItemChanged(index);
//                            }
//                        }, 1000);
//                    }
//                }
//
//                completeProcess(this, index);
////                if (mCurrentComplainNodeOptionsIndex < mCurrentNode.getOptionsList().size() - 1)
////                    mCurrentComplainNodeOptionsIndex++;
////                else {
////                    if (mChiefComplainRootNodeList.size() == 1) mCurrentComplainNodeIndex = 0;
////                    else mCurrentComplainNodeIndex += 1;
////                    mCurrentComplainNodeOptionsIndex = 0;
////                    mQuestionsListingAdapter.setRootNodeIndex(mCurrentComplainNodeIndex);
////                    mCurrentNode = mChiefComplainRootNodeList.get(mCurrentComplainNodeIndex);
////                }
////                if (mRootComplainBasicInfoHashMap.get(mCurrentComplainNodeIndex).isAssociateSymptom()) {
////                    //linearLayoutManager.setStackFromEnd(false);
////                    if (!mQuestionsListingAdapter.isIsAssociateSymptomsLoaded())
////                        mQuestionsListingAdapter.addItem(mCurrentNode, mChiefComplainRootNodeList.get(mCurrentComplainNodeIndex).getEngineVersion());
////                    mQuestionsListingAdapter.setAssociateSymptomsLoaded(true);
////                } else {
////                    //linearLayoutManager.setStackFromEnd(false);
////                    mQuestionsListingAdapter.addItem(mCurrentNode.getOptionsList().get(mCurrentComplainNodeOptionsIndex), mChiefComplainRootNodeList.get(mCurrentComplainNodeIndex).getEngineVersion());
////                }
//
//                VisitUtils.scrollNow(recyclerView, 300, 0, 500, mIsEditMode);
//
//                VisitUtils.scrollNow(recyclerView, 1400, 0, 1400, mIsEditMode);
//
//
//                mActionListener.onProgress((int) 60 / mCurrentNode.getOptionsList().size());
//                if (!mIsEditMode) linearLayoutManager.setStackFromEnd(false);
//            }
//
//            @Override
//            public void needTitleChange(String title) {
//                mActionListener.onTitleChange(title);
//            }
//
//            @Override
//            public void onAllAnswered(boolean isAllAnswered) {
//                if (!mIsEditMode)
//                    mActionListener.onFormSubmitted(VisitCreationActivity.STEP_2_VISIT_REASON_QUESTION_SUMMARY, mIsEditMode, null);
//                else
//                    Toast.makeText(getActivity(), getString(R.string.please_submit_to_proceed_next_step), Toast.LENGTH_SHORT).show();
//            }
//
//            @Override
//            public void onCameraRequest() {
//
//            }
//
//            @Override
//            public void onImageRemoved(int nodeIndex, int imageIndex, String image) {
//
//            }
//        });

        recyclerView.setAdapter(mQuestionsListingAdapter);
        mProtocolInTitle = null;
        // Called when the list scrolls and also when a new question changes which ones are on screen
        recyclerView.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override
            public void onScrolled(@NonNull RecyclerView list, int dx, int dy) {
                // after the list finished its layout, as the title above it may change height
                list.post(() -> updateProtocolInTitle(list));
            }
        });
        mQuestionsListingAdapter.setRootNodeIndex(mCurrentComplainNodeIndex);
        mQuestionsListingAdapter.addItem(mCurrentNode.getOptionsList().get(mCurrentComplainNodeOptionsIndex), mChiefComplainRootNodeList.get(mCurrentComplainNodeIndex).getEngineVersion());

        if (mIsEditMode) {
            boolean pendingForAddAll = true;
            while (pendingForAddAll) {

                pendingForAddAll = completeProcess(itemSelectionListener, mCurrentComplainNodeOptionsIndex);
//                if (mCurrentComplainNodeOptionsIndex < mCurrentNode.getOptionsList().size() - 1)
//                    mCurrentComplainNodeOptionsIndex++;
//                else {
//                    mCurrentComplainNodeOptionsIndex = 0;
//                    mCurrentComplainNodeIndex += 1;
//                    mQuestionsListingAdapter.setRootNodeIndex(mCurrentComplainNodeIndex);
//                    mCurrentNode = mChiefComplainRootNodeList.get(mCurrentComplainNodeIndex);
//                }
//                if (mRootComplainBasicInfoHashMap.get(mCurrentComplainNodeIndex).isAssociateSymptom()) {
//                    //linearLayoutManager.setStackFromEnd(false);
//                    if (!mQuestionsListingAdapter.isIsAssociateSymptomsLoaded())
//                        mQuestionsListingAdapter.addItem(mCurrentNode, mChiefComplainRootNodeList.get(mCurrentComplainNodeIndex).getEngineVersion());
//                    mQuestionsListingAdapter.setAssociateSymptomsLoaded(true);
//                    pendingForAddAll = false;
//                } else {
//                    //linearLayoutManager.setStackFromEnd(true);
//                    mQuestionsListingAdapter.addItem(mCurrentNode.getOptionsList().get(mCurrentComplainNodeOptionsIndex), mChiefComplainRootNodeList.get(mCurrentComplainNodeIndex).getEngineVersion());
//                }
            }
        }
        return view;
    }

    // The protocol (or Associated symptoms section) the title shows, null until it was set from here
    private Node mProtocolInTitle = null;

    /**
     * Fix for the title staying on the first protocol when several are selected (e.g. Runny nose + Wrist
     * pain): shows the protocol of the question on screen, also when scrolling back to an earlier protocol.
     * With one protocol the title is left as it is.
     */
    private void updateProtocolInTitle(RecyclerView recyclerView) {
        if (!isAdded() || !(getActivity() instanceof VisitCreationActivity) || !hasSeveralProtocols()) return;
        int position = findQuestionOnScreen(recyclerView);
        if (position < 0 || position >= mQuestionsListingAdapter.geItems().size()) return;
        Node protocol = findProtocolOfQuestion(mQuestionsListingAdapter.geItems().get(position));
        if (protocol == null || protocol == mProtocolInTitle) return;
        mProtocolInTitle = protocol;
        ((VisitCreationActivity) getActivity()).showProtocolInTitle(protocol);
    }

    private boolean hasSeveralProtocols() {
        int protocols = 0;
        for (Node root : mChiefComplainRootNodeList) {
            if (!Node.ASSOCIATE_SYMPTOMS.equalsIgnoreCase(root.getText())) protocols++;
        }
        return protocols > 1;
    }

    /**
     * While answering, the lowest question on screen is the one being asked. In edit mode every question is
     * listed already, so it is the one in the middle of the screen (or the last one at the end of the list).
     */
    private int findQuestionOnScreen(RecyclerView recyclerView) {
        LinearLayoutManager layoutManager = (LinearLayoutManager) recyclerView.getLayoutManager();
        if (layoutManager == null) return RecyclerView.NO_POSITION;
        if (mIsEditMode && recyclerView.canScrollVertically(1)) {
            View middle = recyclerView.findChildViewUnder(recyclerView.getWidth() / 2f, recyclerView.getHeight() / 2f);
            // no question exactly there (the gap between two): keep the title until the next scroll
            return middle == null ? RecyclerView.NO_POSITION : recyclerView.getChildAdapterPosition(middle);
        }
        return layoutManager.findLastVisibleItemPosition();
    }

    private Node findProtocolOfQuestion(Node question) {
        for (Node root : mChiefComplainRootNodeList) {
            if (root == question) return root; // the Associated symptoms section is listed as one item
            if (root.getOptionsList() == null) continue;
            for (Node option : root.getOptionsList()) {
                if (option != question) continue;
                // asked once for all the selected protocols, so it belongs to none of them
                boolean askedOnce = VisitUtils.isCommonQuestion(question) && !VisitUtils.hasCommonQuestion(mChiefComplainRootNodeList.get(0));
                return askedOnce ? question : root;
            }
        }
        return null;
    }

    private Set<String> mLoadedIds = new HashSet<String>();
    private class DefaultOnItemSelection implements OnItemSelection {

        private final RecyclerView recyclerView;

        public DefaultOnItemSelection(RecyclerView recyclerView) {
            this.recyclerView = recyclerView;
        }

        @Override
        public void onSelect(Node node, int index, boolean isSkipped, Node parentNode) {
            CustomLog.v("onSelect QuestionsListingAdapter", "index - " + index + " \t mCurrentComplainNodeOptionsIndex - " + mCurrentComplainNodeOptionsIndex);
            CustomLog.v("onSelect QuestionsListingAdapter", "node - " + node.getText());
            // avoid the scroll for old data change
            String parentRootQuestionId = mQuestionsListingAdapter.geItems().get(index).getId();
            String parentRootQuestionDisplay = mQuestionsListingAdapter.geItems().get(index).findDisplay();
            CustomLog.v("onSelect", "parentRootQuestionId - " + parentRootQuestionId);
            CustomLog.v("onSelect", "parentRootQuestionDisplay - " + parentRootQuestionDisplay);

            // Submit of the Associated symptoms section shown in its place, after all the questions were
            // already listed (it was changed and submitted again): it finishes the questions, as it does
            // when shown at the end.
            if (index == mInlineAssociateSymptomsAdapterPosition
                    && mRootComplainBasicInfoHashMap.get(mCurrentComplainNodeIndex).isAssociateSymptom()) {
                onAllAnswered(true);
                return;
            }
            // The fragment counts questions by their position in their complaint; with the Associated
            // symptoms section shown in its place, the list positions after it are one higher.
            int questionIndex = toComplainQuestionIndex(index);
            if (mCurrentComplainNodeOptionsIndex - questionIndex >= 1) {
//                mLoadedIds.add(parentRootQuestionId);
//                Log.v("onSelect", "Scrolling index - " + index);
//                VisitUtils.scrollNow(recyclerView, 100, 0, 1000, mIsEditMode, mLoadedIds.contains(parentRootQuestionId));
                return;
            }

            CustomLog.v("onSelect QuestionsListingAdapter", "mLoadedIds - " + mLoadedIds);
            if (isSkipped) {
                boolean isRequiredToUnselectParent = mQuestionsListingAdapter.geItems().get(index).getOptionsList() == null || mQuestionsListingAdapter.geItems().get(index).size() <= 1;
                if (isRequiredToUnselectParent) {
                    mQuestionsListingAdapter.geItems().get(index).setSelected(false);
                    mQuestionsListingAdapter.geItems().get(index).setDataCaptured(false);
                }

                if (mQuestionsListingAdapter.geItems().get(index).getOptionsList() != null && mQuestionsListingAdapter.geItems().get(index).getOptionsList().size() > 0)
                    for (int i = 0; i < mQuestionsListingAdapter.geItems().get(index).getOptionsList().size(); i++) {
                        mQuestionsListingAdapter.geItems().get(index).getOptionsList().get(i).setSelected(false);
                        mQuestionsListingAdapter.geItems().get(index).getOptionsList().get(i).setDataCaptured(false);
                    }
                if (mQuestionsListingAdapter.geItems().get(index).isRequired()) {
                    mQuestionsListingAdapter.notifyItemChanged(index);
                    return;
                } else {
                    new Handler().postDelayed(new Runnable() {
                        @Override
                        public void run() {
                            mQuestionsListingAdapter.notifyItemChanged(index);
                        }
                    }, 1000);
                }
            }


            completeProcess(this, questionIndex);
//            if (mCurrentComplainNodeOptionsIndex < mCurrentNode.getOptionsList().size() - 1)
//                mCurrentComplainNodeOptionsIndex++;
//            else {
//                // here we have only Women's Health chief complain and not more than one
//                // so this code written for more then 1 chief complain which is not require here
//                if (mChiefComplainRootNodeList.size() > 1) {
//                    mCurrentComplainNodeOptionsIndex = 0;
//                    mCurrentComplainNodeIndex += 1;
//                    mQuestionsListingAdapter.setRootNodeIndex(mCurrentComplainNodeIndex);
//                    mCurrentNode = mChiefComplainRootNodeList.get(mCurrentComplainNodeIndex);
//                } else {
//                    AnswerResult allAnswered = mChiefComplainRootNodeList.get(mCurrentComplainNodeIndex).checkAllRequiredAnsweredRootNode(requireContext());
//                    if (allAnswered.result) onAllAnswered(true);
//                }
//            }
//            if (mRootComplainBasicInfoHashMap.get(mCurrentComplainNodeIndex).isAssociateSymptom()) {
//                //linearLayoutManager.setStackFromEnd(false);
//                if (!mQuestionsListingAdapter.isIsAssociateSymptomsLoaded())
//                    mQuestionsListingAdapter.addItem(mCurrentNode, mChiefComplainRootNodeList.get(mCurrentComplainNodeIndex).getEngineVersion());
//                mQuestionsListingAdapter.setAssociateSymptomsLoaded(true);
//            } else {
//                //linearLayoutManager.setStackFromEnd(false);
//                if (mCurrentComplainNodeOptionsIndex != index)
//                    mQuestionsListingAdapter.addItem(mCurrentNode.getOptionsList().get(mCurrentComplainNodeOptionsIndex), mChiefComplainRootNodeList.get(mCurrentComplainNodeIndex).getEngineVersion());
//            }

            VisitUtils.scrollNow(recyclerView, 300, 0, 500, mIsEditMode, mLoadedIds.contains(parentRootQuestionId));

            VisitUtils.scrollNow(recyclerView, 1400, 0, 1400, mIsEditMode, mLoadedIds.contains(parentRootQuestionId));


            mActionListener.onProgress((int) 60 / mCurrentNode.getOptionsList().size());
            ((LinearLayoutManager) Objects.requireNonNull(recyclerView.getLayoutManager())).setStackFromEnd(false);
            mLoadedIds.add(parentRootQuestionId);
        }

        @Override
        public void needTitleChange(String title) {
            mActionListener.onTitleChange(title);
        }

        @Override
        public void onAllAnswered(boolean isAllAnswered) {
            if (!mIsEditMode)
                mActionListener.onFormSubmitted(VisitCreationActivity.STEP_3_VISIT_REASON_QUESTION_SUMMARY, mIsEditMode, null);
            else
                Toast.makeText(getActivity(), getString(R.string.please_submit_to_proceed_next_step), Toast.LENGTH_SHORT).show();
        }

        @Override
        public void onCameraRequest() {

        }

        @Override
        public void onImageRemoved(int nodeIndex, int imageIndex, String image) {

        }

        @Override
        public void onTerminalNodeAnsweredForParentUpdate(String parentNodeId) {

        }
    }

    private boolean completeProcess(OnItemSelection itemSelection, int index) {
        int previousComplainNodeIndex = mCurrentComplainNodeIndex;
        if (mCurrentComplainNodeOptionsIndex < mCurrentNode.getOptionsList().size() - 1)
            mCurrentComplainNodeOptionsIndex++;
        else {
            // here we have only Women's Health chief complain and not more than one
            // so this code written for more then 1 chief complain which is not require here
            if (mCurrentComplainNodeIndex < mChiefComplainRootNodeList.size() - 1) {
                mCurrentComplainNodeOptionsIndex = 0;
                mCurrentComplainNodeIndex += 1;
                mQuestionsListingAdapter.setRootNodeIndex(mCurrentComplainNodeIndex);
                mCurrentNode = mChiefComplainRootNodeList.get(mCurrentComplainNodeIndex);
            } else {
                AnswerResult allAnswered = mChiefComplainRootNodeList.get(mCurrentComplainNodeIndex).checkAllRequiredAnsweredRootNode(requireContext());
                if (allAnswered.result) itemSelection.onAllAnswered(true);
                return false;
            }
        }
        if (mRootComplainBasicInfoHashMap.get(mCurrentComplainNodeIndex).isAssociateSymptom()) {
            //linearLayoutManager.setStackFromEnd(false);
            if (mInlineAssociateSymptomsAdapterPosition >= 0) {
                // The section was already shown in its place and submitted before the questions after it,
                // so the last question finishes the visit reason questions (that section's Submit did this
                // when it was shown at the end).
                if (!mIsEditMode && mCurrentNode.isDataCaptured()
                        && mCurrentNode.checkAllRequiredAnsweredRootNode(requireContext()).result) {
                    itemSelection.onAllAnswered(true);
                }
                return false;
            }
            if (!mQuestionsListingAdapter.isIsAssociateSymptomsLoaded())
                mQuestionsListingAdapter.addItem(mCurrentNode, mChiefComplainRootNodeList.get(mCurrentComplainNodeIndex).getEngineVersion());
            mQuestionsListingAdapter.setAssociateSymptomsLoaded(true);
            return false;
        } else {
            //linearLayoutManager.setStackFromEnd(false);
            // Fix for the questions stopping after a protocol with a single question: the next protocol's
            // first question has the same index as the one just answered
            boolean isNextQuestion = mCurrentComplainNodeIndex != previousComplainNodeIndex || mCurrentComplainNodeOptionsIndex != index;
            if (isNextQuestion && isTimeToShowAssociateSymptomsInline()) {
                // Fix for question numbers not matching the protocol index: the next question comes after
                // the Associated symptoms section in the protocol, so show the section here first. The
                // question index steps back so that the section's Submit brings up that next question.
                Node associateSymptoms = mChiefComplainRootNodeList.get(mChiefComplainRootNodeList.size() - 1);
                mInlineAssociateSymptomsAdapterPosition = mQuestionsListingAdapter.geItems().size();
                mQuestionsListingAdapter.addItem(associateSymptoms, mChiefComplainRootNodeList.get(mCurrentComplainNodeIndex).getEngineVersion());
                mQuestionsListingAdapter.setAssociateSymptomsLoaded(true);
                mCurrentComplainNodeOptionsIndex--;
                return true;
            }
            if (isNextQuestion) {
                mQuestionsListingAdapter.addItem(mCurrentNode.getOptionsList().get(mCurrentComplainNodeOptionsIndex),
                        mChiefComplainRootNodeList.get(mCurrentComplainNodeIndex).getEngineVersion());
                return true;
            } else return false;
        }
    }
}
