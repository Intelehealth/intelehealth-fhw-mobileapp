package org.intelehealth.app.activities.visit;

import static org.intelehealth.app.utilities.ThreadingUtils.executeInBackground;
import static org.intelehealth.app.utilities.UuidDictionary.ENCOUNTER_VISIT_COMPLETE;
import static org.intelehealth.app.utilities.UuidDictionary.ENCOUNTER_VISIT_NOTE;
import static org.intelehealth.app.utilities.UuidDictionary.REFERRED_SPECIALIST;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.LocaleList;
import android.os.Looper;
import android.text.Html;
import android.util.DisplayMetrics;

import org.intelehealth.app.BuildConfig;
import org.intelehealth.app.activities.onboarding.PersonalConsentActivity;
import org.intelehealth.app.ui.home.HomeScreenQueriesRepository;
import org.intelehealth.app.utilities.AddPatientUtils;
import org.intelehealth.app.utilities.CustomLog;

import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.RelativeLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.cardview.widget.CardView;
import androidx.core.content.ContextCompat;
import androidx.core.widget.NestedScrollView;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.firebase.crashlytics.FirebaseCrashlytics;

import org.intelehealth.app.R;
import org.intelehealth.app.activities.onboarding.PrivacyPolicyActivity_New;
import org.intelehealth.app.app.IntelehealthApplication;
import org.intelehealth.app.database.dao.EncounterDAO;
import org.intelehealth.app.database.dao.VisitsDAO;
import org.intelehealth.app.models.PrescriptionModel;
import org.intelehealth.app.utilities.CustomLog;
import org.intelehealth.app.utilities.DialogUtils;
import org.intelehealth.app.utilities.PrescriptionLoadingListeners;
import org.intelehealth.app.utilities.SessionManager;
import org.intelehealth.app.utilities.VisitCountInterface;
import org.intelehealth.app.utilities.exception.DAOException;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

/**
 * Created by Prajwal Waingankar on 3/11/22.
 * Github : @prajwalmw
 * Email: prajwalwaingankar@gmail.com
 */
public class VisitPendingFragment extends Fragment {
    private RecyclerView recycler_recent, recycler_older /*, recycler_month*/;
    private CardView visit_pending_card_header;
    private List<PrescriptionModel> model;
    private static SQLiteDatabase db;
    private TextView pending_endvisit_no, allvisits_txt, priority_visits_txt;
    int totalCounts = 0, totalCounts_recent = 0, totalCounts_older = 0, totalCounts_month = 0;
    private ImageButton filter_icon, priority_cancel;
    private CardView filter_menu;
    private RelativeLayout filter_relative, no_patient_found_block, main_block;
    private List<PrescriptionModel> recentList = new ArrayList<>();
    private List<PrescriptionModel> olderList = new ArrayList<>();
    private VisitAdapter recent_adapter, older_adapter /*, months_adapter*/;
    TextView recent_nodata, older_nodata, month_nodata;
    private androidx.appcompat.widget.SearchView searchview_pending;
    private ImageView closeButton;
    private ProgressBar progress;
    private VisitCountInterface mlistener;
    private int recentLimit = 100, olderLimit = 15;
    private int recentStart = 0, recentEnd = recentStart + recentLimit;
    private boolean isRecentFullyLoaded = false;
    private int olderStart = 0, olderEnd = olderStart + olderLimit;
    private boolean isolderFullyLoaded = false;
    NestedScrollView nestedscrollview;
    List<PrescriptionModel> recent = new ArrayList<>();
    List<PrescriptionModel> older = new ArrayList<>();
    boolean isLoadingRecent = false, isLoadingOlder = false;
    private boolean isOlderPageLoading = false;
    private boolean isRecentPageLoading = false;
    PrescriptionLoadingListeners prescriptionLoadingListeners;
    private String searchQuery = "";
    private AlertDialog commonLoadingDialog;

    public VisitPendingFragment(PrescriptionLoadingListeners prescriptionLoadingListeners) {
        this.prescriptionLoadingListeners = prescriptionLoadingListeners;
    }

    /**
     * Required by the Fragment framework: after process death (e.g. the OS
     * reclaims memory while the user is away in a share-sheet/WhatsApp for
     * Share Prescription), FragmentManager restores this fragment by calling
     * this constructor via reflection — a fragment with only a parameterized
     * constructor crashes with "could not find Fragment constructor" the
     * moment restoration is attempted. prescriptionLoadingListeners is
     * re-resolved from the host Activity in onAttach() below for this path;
     * VisitPagerAdapter's normal (non-restoration) creation still explicitly
     * passes it via the constructor above, unchanged.
     */
    public VisitPendingFragment() {
    }

    @Override
    public void onAttach(@NonNull Context context) {
        super.onAttach(context);
        if (prescriptionLoadingListeners == null && context instanceof PrescriptionLoadingListeners) {
            // Only reached when this fragment was recreated via the no-arg
            // constructor above (state restoration) instead of VisitPagerAdapter.
            prescriptionLoadingListeners = (PrescriptionLoadingListeners) context;
        }
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_visit_pending, container, false);
        initUI(view);
        setLocale(getContext());
        mlistener = (VisitCountInterface) getActivity();
        return view;
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        db = IntelehealthApplication.inteleHealthDatabaseHelper.getWritableDatabase();
        defaultData();
        visitData();
    }


    public Context setLocale(Context context) {
        SessionManager sessionManager1 = new SessionManager(context);
        String appLanguage = sessionManager1.getAppLanguage();
        Resources res = context.getResources();
        Configuration conf = res.getConfiguration();
        Locale locale = new Locale(appLanguage);
        Locale.setDefault(locale);
        conf.setLocale(locale);
        context.createConfigurationContext(conf);
        DisplayMetrics dm = res.getDisplayMetrics();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            conf.setLocales(new LocaleList(locale));
        } else {
            conf.locale = locale;
        }
        res.updateConfiguration(conf, dm);
        return context;
    }

    private void initUI(View view) {
        progress = view.findViewById(R.id.progress);
        progress.setVisibility(View.VISIBLE);
        ((TextView) view.findViewById(R.id.search_pat_hint_txt)).setText(getString(R.string.empty_message_for_patinet_search_visit_screen));

        LinearLayout addPatientTV = view.findViewById(R.id.add_new_patientTV);

        addPatientTV.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                AddPatientUtils.navigate(getActivity());
                getActivity().finish();
            }
        });


        no_patient_found_block = view.findViewById(R.id.no_patient_found_block);
        main_block = view.findViewById(R.id.main_block);

        visit_pending_card_header = view.findViewById(R.id.visit_pending_card_header);
        searchview_pending = view.findViewById(R.id.searchview_pending);
        closeButton = searchview_pending.findViewById(androidx.appcompat.R.id.search_close_btn);

        recent_nodata = view.findViewById(R.id.recent_nodata);
        older_nodata = view.findViewById(R.id.older_nodata);
        month_nodata = view.findViewById(R.id.month_nodata);

        recycler_recent = view.findViewById(R.id.recycler_recent);
        LinearLayoutManager reLayoutManager = new LinearLayoutManager(getActivity().getApplicationContext());
        recycler_recent.setLayoutManager(reLayoutManager);

        recycler_older = view.findViewById(R.id.rv_older);
        LinearLayoutManager layoutManager = new LinearLayoutManager(getActivity().getApplicationContext());
        recycler_older.setLayoutManager(layoutManager);

        nestedscrollview = view.findViewById(R.id.nscPendingPrescription);
        nestedscrollview.setOnScrollChangeListener((NestedScrollView.OnScrollChangeListener) (v, scrollX, scrollY, oldScrollX, oldScrollY) -> {
            if (v.getChildAt(v.getChildCount() - 1) != null) {
                // Scroll Down
                if (scrollY > oldScrollY) {
                    // update recent data as it will not go at very bottom of list.
                    //this is calling everytime while user scroll
                    //hence lagging and ANR is happening
                    //moved this code to bottom

                    /*if (recentList != null && recentList.size() == 0) {
                        isRecentFullyLoaded = true;
                    }
                    if (!isRecentFullyLoaded && !isRecentPageLoading){
                        setRecentMoreDataIntoRecyclerView();
                    }
*/
                    // Last Item Scroll Down.
                    if (scrollY >= (v.getChildAt(v.getChildCount() - 1).getMeasuredHeight() - v.getMeasuredHeight())) {
                        if (recentList != null && recentList.size() == 0) {
                            isRecentFullyLoaded = true;
                        }
                        if (!isRecentFullyLoaded && !isRecentPageLoading){
                            setRecentMoreDataIntoRecyclerView();
                        }

                        // update older data as it will not go at very bottom of list.
                        if (olderList != null && olderList.size() == 0) {
                            isolderFullyLoaded = true;
                            //CustomLog.d("TAG", "pending: recent: " + recentList.size() + ", older: " + olderList.size());
                            return;
                        }
                        if (!isolderFullyLoaded && !isOlderPageLoading) {
                            if (recent != null && older != null) {
                                if (recent.size() > 0 || older.size() > 0) {

                                } else {
                                    Toast.makeText(getActivity(), getString(R.string.loading_more), Toast.LENGTH_SHORT).show();
                                    setOlderMoreDataIntoRecyclerView();
                                }
                            }
                        }
                    }
                }
            }
        });

        //recycler_month = view.findViewById(R.id.rv_thismonth);
        pending_endvisit_no = view.findViewById(R.id.pending_endvisit_no);

        filter_icon = view.findViewById(R.id.filter_icon);
        filter_menu = view.findViewById(R.id.filter_menu);
        allvisits_txt = view.findViewById(R.id.allvisits_txt);
        priority_visits_txt = view.findViewById(R.id.priority_visits_txt);
        filter_relative = view.findViewById(R.id.filter_relative);
        priority_cancel = view.findViewById(R.id.priority_cancel);
        //  olderList = new ArrayList<>();  // IDA-1347 ticket.
    }

    private void defaultData() {
        executeInBackground(fetchRecentData());
        executeInBackground(fetchOlderData());

        int totalCount = totalCounts_recent + totalCounts_older;
        CustomLog.d("rece", "defaultData: pending" + totalCount);

        // loaded month data 1st for showing the count in main ui
//        thisMonths_Visits();
        if (mlistener != null)
            mlistener.pendingCount(totalCount);   // To avoid duplicate counts.

        totalCounts = totalCounts_recent + totalCounts_older + totalCounts_month;
        progress.setVisibility(View.GONE);
    }

    private Runnable fetchOlderData() {
        return () -> {
            // pagination - start
            olderList = olderVisits(20, olderList.size());
            /*do {
                //   Timber.tag(TAG).v("fetchOlderData: 1st call: olderlimit, olderstart: " + olderLimit + " - " + olderStart);
                olderList = olderVisits(olderLimit, olderStart);
                if (olderList.isEmpty()) {
                    olderEnd = olderEnd + 40;
                    olderStart = olderStart + 40; // First update to 40, then double
                    *//*Timber.tag(TAG).v("do while loop older visits - start, end, limit: " + olderStart + "-" + olderEnd+ "-" + olderLimit);
                    Timber.tag(TAG).v("==========================");*//*
                }
            } while (olderList.isEmpty());*/ // Keep looping until we get some results


            CustomLog.d("TAG", "setPendingOlderMoreDataIntoRecyclerView: " + olderList.size());

            new Handler(Looper.getMainLooper()).post(() -> {
             //   recycler_older.setVisibility(View.VISIBLE); // Show RecyclerView
               if(older_adapter == null){
                   older_adapter = new VisitAdapter(getActivity(), olderList);
                   recycler_older.setNestedScrollingEnabled(false);
                   recycler_older.setAdapter(older_adapter);
               }else {
                   older_adapter.setData(olderList);
               }

                totalCounts_older = olderList.size();
                if (totalCounts_older == 0 || totalCounts_older < 0)
                    older_nodata.setVisibility(View.VISIBLE);
                else
                    older_nodata.setVisibility(View.GONE);
            });

            olderStart = olderEnd;
            olderEnd += olderLimit;
            prescriptionLoadingListeners.isPendingOldLoaded(true);
            // pagination - end
        };
    }

    private Runnable fetchRecentData() {
        return () -> {
            /*new Handler(Looper.getMainLooper()).post(() -> {    // Show loading indicator on UI thread
                Toast.makeText(getActivity(), getString(R.string.loading_more), Toast.LENGTH_LONG).show();
            });*/

            recentList = recentVisits(20, recentList.size());
            // pagination - start
            new Handler(Looper.getMainLooper()).post(() -> { // UI Thread.
                if(recent_adapter == null){
                    recent_adapter = new VisitAdapter(getActivity(), recentList);
                    recycler_recent.setNestedScrollingEnabled(false);
                    recycler_recent.setAdapter(recent_adapter);
                }else {
                    recent_adapter.setData(recentList);
                }

                totalCounts_recent = recentList.size();
                if (totalCounts_recent == 0 || totalCounts_recent < 0)
                    recent_nodata.setVisibility(View.VISIBLE);
                else
                    recent_nodata.setVisibility(View.GONE);
                    });

            recentStart = recentEnd;
            recentEnd += recentLimit;
            prescriptionLoadingListeners.isPendingRecentLoaded(true);
            // pagination - end
        };
    }

    // This method will be accessed every time the person scrolls the recyclerView further.
    private void setRecentMoreDataIntoRecyclerView() {
        isRecentPageLoading = true;
        if (recent.size() > 0 || older.size() > 0) {    // on scroll, new data loads issue fix.

        } else {
            if (recentList != null && recentList.size() == 0) {
                isRecentFullyLoaded = true;
                return;
            }

            //  recentList = recentVisits(recentLimit, recentStart); // for n iteration limit be fixed == 15 and start - offset will keep skipping each records.

            executeInBackground(()->{
                List<PrescriptionModel> tempList = recentVisits(20, recentList.size());  // for n iteration limit be fixed == 15 and start - offset will keep skipping each records.
                getActivity().runOnUiThread(()->{
                    if (!tempList.isEmpty()) {
                        recentList.addAll(tempList);
                        CustomLog.d("TAG", "setPendingRecentMoreDataIntoRecyclerView: " + recentList.size());
                        recent_adapter.list.addAll(tempList);
                        recent_adapter.notifyDataSetChanged();
                        recentStart = recentEnd;
                        recentEnd += recentLimit;
                    }
                });
            });

        }
        isRecentPageLoading = false;
    }

    private void setOlderMoreDataIntoRecyclerView() {
        isOlderPageLoading = true;
        if (recent.size() > 0 || older.size() > 0) {

        } else {
            if (olderList != null && olderList.size() == 0) {
                isolderFullyLoaded = true;
                return;
            }

            //  olderList = olderVisits(olderLimit, olderStart); // for n iteration limit be fixed == 15 and start - offset will keep skipping each records.
            executeInBackground(()->{
                List<PrescriptionModel> tempList = olderVisits(20, olderList.size()); // for n iteration limit be fixed == 15 and start - offset will keep skipping each records.
                getActivity().runOnUiThread(()->{
                    if (tempList.size() > 0) {
                        olderList.addAll(tempList);
                        CustomLog.d("TAG", "setPendingOlderMoreDataIntoRecyclerView: " + olderList.size());
                        older_adapter.list.addAll(tempList);
                        older_adapter.notifyDataSetChanged();
                        olderStart = olderEnd;
                        olderEnd += olderLimit;
                    }
                });
            });
        }

        isOlderPageLoading = false;
    }

    private void visitData() {
        // Total of End visits.
        new Thread(new Runnable() {
            @Override
            public void run() {
                /*int total = new VisitsDAO().getVisitCountsByStatus(false);//getPendingPrescCount();*/
                // Same count as the Pending tab label - referred visits are under Referrals.
                int total =  new HomeScreenQueriesRepository().getPendingTabVisitsCount(db);
                Activity activity = getActivity();
                if (activity != null && isAdded()) {
                    activity.runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            String htmlvalue = IntelehealthApplication.getInstance().getResources().getString(R.string.doctor_yet_to_send_prescription) + " " + "<b>" + total + " " + IntelehealthApplication.getInstance().getResources().getString(R.string.patients) + "</b>, " + IntelehealthApplication.getInstance().getResources().getString(R.string.you_can_remind_doctor);
                            pending_endvisit_no.setText(Html.fromHtml(htmlvalue));
                        }
                    });
                }
            }
        }).start();

        // Filter - start
        filter_icon.setOnClickListener(v -> {
            if (filter_menu.getVisibility() == View.VISIBLE)
                filter_menu.setVisibility(View.GONE);
            else
                filter_menu.setVisibility(View.VISIBLE);
        });

        priority_visits_txt.setOnClickListener(v -> {
            filter_relative.setVisibility(View.VISIBLE);    // display filter that is set tag.
            filter_menu.setVisibility(View.GONE);   // hide filter menu

            showOnlyPriorityVisits();
        });

        priority_cancel.setOnClickListener(v -> {
            filter_relative.setVisibility(View.GONE);   // on clicking on cancel for Priority remove the filter tag as well as reset the data as default one.
            defaultData();
        });
        // Filter - end

        // Search - start
        searchview_pending.setOnQueryTextListener(new androidx.appcompat.widget.SearchView.OnQueryTextListener() {
            @Override
            public boolean onQueryTextSubmit(String query) {
                if(!query.isEmpty()){
                    searchOperation(query);
                }

                return false;
            }

            @Override
            public boolean onQueryTextChange(String newText) {
                if (!newText.equalsIgnoreCase(""))
                    searchview_pending.setBackground(ContextCompat.getDrawable(getActivity(), R.drawable.blue_border_bg));
                else
                    searchview_pending.setBackground(ContextCompat.getDrawable(getActivity(), R.drawable.ui2_common_input_bg));
                return false;
            }
        });

        closeButton.setOnClickListener(v -> {
            searchQuery = "";
            resetData();
            no_patient_found_block.setVisibility(View.GONE);
            main_block.setVisibility(View.VISIBLE);
//            defaultData();
            searchview_pending.setQuery("", false);
        });
        // Search - end
    }

    /**
     * This function will display all the visit of Emergency who have been recived the presc.
     */
    private void showOnlyPriorityVisits() {
        // todays - start
        List<PrescriptionModel> prio_todays = new ArrayList<>();
        for (int i = 0; i < recentList.size(); i++) {
            if (recentList.get(i).isEmergency())
                prio_todays.add(recentList.get(i));
        }
        totalCounts_recent = prio_todays.size();
        if (totalCounts_recent == 0 || totalCounts_recent < 0)
            recent_nodata.setVisibility(View.VISIBLE);
        else
            recent_nodata.setVisibility(View.GONE);
        recent_adapter = new VisitAdapter(getActivity(), prio_todays);
        recycler_recent.setNestedScrollingEnabled(false);
        recycler_recent.setAdapter(recent_adapter);
        // todays - end

        // weeks - start
        List<PrescriptionModel> prio_weeks = new ArrayList<>();
        for (int i = 0; i < olderList.size(); i++) {
            if (olderList.get(i).isEmergency())
                prio_weeks.add(olderList.get(i));
        }
        totalCounts_older = prio_weeks.size();
        if (totalCounts_older == 0 || totalCounts_older < 0)
            older_nodata.setVisibility(View.VISIBLE);
        else
            older_nodata.setVisibility(View.GONE);
        older_adapter = new VisitAdapter(getActivity(), prio_weeks);
        recycler_older.setNestedScrollingEnabled(false);
        recycler_older.setAdapter(older_adapter);
        // weeks - end

        // months - start
        List<PrescriptionModel> prio_months = new ArrayList<>();
      /*  for (int i = 0; i < monthsList.size(); i++) {
            if (monthsList.get(i).isEmergency())
                prio_months.add(monthsList.get(i));
        }*/
        totalCounts_month = prio_months.size();
        if (totalCounts_month == 0 || totalCounts_month < 0)
            month_nodata.setVisibility(View.VISIBLE);
        else
            month_nodata.setVisibility(View.GONE);
        //months_adapter = new VisitAdapter(getActivity(), prio_months);
        //recycler_month.setNestedScrollingEnabled(false);
        //recycler_month.setAdapter(months_adapter);
        // months - end
    }


    private List<PrescriptionModel> recentVisits(int limit, int offset) {
        // new
        List<PrescriptionModel> recentList = new ArrayList<>();

        String searchQ = "";
        String middleName = "CASE WHEN p.middle_name IS NOT NULL THEN ' ' || p.middle_name || ' ' ELSE ' ' END";
        if (!searchQuery.isEmpty()) {
            // name or OpenMRS ID
            searchQ = "and ((patient_name_new LIKE '%" + searchQuery + "%') OR (p.openmrs_id LIKE '%" + searchQuery + "%')) ";
        }

        db.beginTransaction();

        Cursor cursor = db.rawQuery("select p.patient_photo," +
                        " p.first_name, p.middle_name, p.last_name, " +
                        "p.first_name || " + middleName + " || p.last_name as patient_name_new," +
                        "p.openmrs_id, p.date_of_birth, p.phone_number, " +
                        "p.gender, v.startdate, v.patientuuid, e.visituuid, " +
                        "e.uuid as euid," +
                        " o.uuid as ouid, o.obsservermodifieddate, o.sync as osync, " +
                        "CASE " +
                        "WHEN EXISTS (" +
                        "SELECT 1 FROM tbl_encounter e1 " +
                        " WHERE e1.visituuid = v.uuid " +
                        "AND e1.encounter_type_uuid = '629a9d0b-48eb-405e-953d-a5964c88dc30' " +
                        ") THEN 1 ELSE 0 " +
                        "END AS has_exit_survey," +
                        "CASE " +
                        "WHEN EXISTS (" +
                        "SELECT 1 FROM tbl_encounter e2 " +
                        "WHERE e2.visituuid = v.uuid " +
                        "AND e2.encounter_type_uuid = ?" +
                        ") THEN 1 ELSE 0 " +
                        "END AS has_visit_complete, "+
                        "CASE " +
                        "WHEN EXISTS (" +
                        "SELECT 1 FROM tbl_encounter e3, tbl_obs o3 " +
                        "WHERE e3.visituuid = v.uuid " +
                        "AND e3.encounter_type_uuid = ? " +
                        "AND e3.uuid = o3.encounteruuid " +
                        "AND o3.conceptuuid = ? " +
                        "AND o3.voided = 0 AND o3.value IS NOT NULL AND trim(o3.value) <> ''" +
                        // PHC: normal flow for now.
                        ") AND NOT " + EncounterDAO.phcReferralSql("v.uuid") + " THEN 1 ELSE 0 " +
                        "END AS has_referral "+
                        "from tbl_patient p, tbl_visit v, tbl_encounter e, tbl_obs o where" +
                        " p.uuid = v.patientuuid and v.uuid = e.visituuid and euid = o.encounteruuid and" +
                        //" v.enddate is null and" +
                        " (o.sync = 1 OR o.sync = 'TRUE' OR o.sync = 'true') AND o.voided = 0 and" +
                        " v.startdate > DATETIME('now', '-4 day') " +
                        "AND has_exit_survey = 0 "+
                        "AND has_visit_complete = 0 "+
                        "AND has_referral = 0 "+
                        searchQ +
                        " group by p.openmrs_id ORDER BY v.startdate DESC limit ? offset ?",

                new String[]{ENCOUNTER_VISIT_COMPLETE, ENCOUNTER_VISIT_NOTE, REFERRED_SPECIALIST, String.valueOf(limit), String.valueOf(offset)});

        db.setTransactionSuccessful();
        db.endTransaction();

        if (cursor != null && cursor.moveToFirst()) {
            do {
                PrescriptionModel model = new PrescriptionModel();
                model.setHasPrescription(false);
                // emergency - start
                String visitID = cursor.getString(cursor.getColumnIndexOrThrow("visituuid"));
                boolean isCompletedExitedSurvey = false;
                boolean isPrescriptionReceived = false;
                /*try {
                    isCompletedExitedSurvey = new EncounterDAO().isCompletedExitedSurvey(visitID);
                    isPrescriptionReceived = new EncounterDAO().isPrescriptionReceived(visitID);
                } catch (DAOException e) {
                    e.printStackTrace();
                }*/

               // if (!isCompletedExitedSurvey && !isPrescriptionReceived) {  // ie. visit is active and presc is pending.

                    String emergencyUuid = "";
                    EncounterDAO encounterDAO = new EncounterDAO();
                    try {
                        emergencyUuid = encounterDAO.getEmergencyEncounters(visitID, encounterDAO.getEncounterTypeUuid("EMERGENCY"));
                    } catch (DAOException e) {
                        FirebaseCrashlytics.getInstance().recordException(e);
                        emergencyUuid = "";
                    }

                    if (!emergencyUuid.equalsIgnoreCase("")) // ie. visit is emergency visit.
                        model.setEmergency(true);
                    else
                        model.setEmergency(false);
                    // emergency - end

                    model.setPatientUuid(cursor.getString(cursor.getColumnIndexOrThrow("patientuuid")));
                    model.setVisitUuid(visitID);
                    model.setVisit_start_date(cursor.getString(cursor.getColumnIndexOrThrow("startdate")));
                    model.setPatient_photo(cursor.getString(cursor.getColumnIndexOrThrow("patient_photo")));
                    model.setFirst_name(cursor.getString(cursor.getColumnIndexOrThrow("first_name")));
                    model.setMiddle_name(cursor.getString(cursor.getColumnIndexOrThrow("middle_name")));
                    model.setPhone_number(cursor.getString(cursor.getColumnIndexOrThrow("phone_number")));
                    model.setLast_name(cursor.getString(cursor.getColumnIndexOrThrow("last_name")));
                    model.setOpenmrs_id(cursor.getString(cursor.getColumnIndexOrThrow("openmrs_id")));
                    model.setDob(cursor.getString(cursor.getColumnIndexOrThrow("date_of_birth")));
                    model.setGender(cursor.getString(cursor.getColumnIndexOrThrow("gender")));
                    boolean isExist = false;
                    for (PrescriptionModel item : recentList) {
                        if (Objects.equals(item.getOpenmrs_id(), model.getOpenmrs_id())) { // openmrs_id is null until server assigns it
                            isExist = true;
                            break;
                        }
                    }
                    if (!isExist) {
                        recentList.add(model);
                    }
               // }
            }
            while (cursor.moveToNext());
        }
        cursor.close();

        return recentList;

    }

    private List<PrescriptionModel> recentVisits() {
        // new
        List<PrescriptionModel> recentList = new ArrayList<>();

        String searchQ = "";
        String middleName = "CASE WHEN p.middle_name IS NOT NULL THEN ' ' || p.middle_name || ' ' ELSE ' ' END";
        if (!searchQuery.isEmpty()) {
            searchQ = "and (p.first_name LIKE " + "'%" + searchQuery + "%') ";
        }

        db.beginTransaction();

        Cursor cursor = db.rawQuery("select p.patient_photo, " +
                "p.first_name, p.middle_name, p.last_name, " +
                "p.first_name || " + middleName + " || p.last_name as patient_name_new," +
                "p.openmrs_id, p.date_of_birth, p.phone_number, " +
                "p.gender, v.startdate, v.patientuuid, e.visituuid, " +
                "e.uuid as euid," +
                " o.uuid as ouid, o.obsservermodifieddate, o.sync as osync, " +
                "CASE " +
                "WHEN EXISTS (" +
                "SELECT 1 FROM tbl_encounter e1 " +
                " WHERE e1.visituuid = v.uuid " +
                "AND e1.encounter_type_uuid = '629a9d0b-48eb-405e-953d-a5964c88dc30' " +
                ") THEN 1 ELSE 0 " +
                "END AS has_exit_survey," +
                "CASE " +
                "WHEN EXISTS (" +
                "SELECT 1 FROM tbl_encounter e2 " +
                "WHERE e2.visituuid = v.uuid " +
                "AND e2.encounter_type_uuid = ?" +
                ") THEN 1 ELSE 0 " +
                "END AS has_visit_complete "+
                "from tbl_patient p, tbl_visit v, tbl_encounter e, tbl_obs o where" +
                " p.uuid = v.patientuuid and v.uuid = e.visituuid and euid = o.encounteruuid and" +
                //" v.enddate is null and" +
                " (o.sync = 1 OR o.sync = 'TRUE' OR o.sync = 'true') AND o.voided = 0 and" +
                " v.startdate > DATETIME('now', '-4 day') " +
                "AND has_exit_survey = 0 "+
                "AND has_visit_complete = 0 "+
                searchQ +
                "ORDER BY v.startdate DESC", new String[]{});

        db.setTransactionSuccessful();
        db.endTransaction();

        if (cursor != null && cursor.moveToFirst()) {
              // Move cursor to first row
            do {
                PrescriptionModel model = new PrescriptionModel();
                model.setHasPrescription(false);
                // emergency - start
                String visitID = cursor.getString(cursor.getColumnIndexOrThrow("visituuid"));
                boolean isCompletedExitedSurvey = false;
                boolean isPrescriptionReceived = false;
               /* try {
                    isCompletedExitedSurvey = new EncounterDAO().isCompletedExitedSurvey(visitID);
                    isPrescriptionReceived = new EncounterDAO().isPrescriptionReceived(visitID);
                } catch (DAOException e) {
                    e.printStackTrace();
                }
*/
              //  if (!isCompletedExitedSurvey && !isPrescriptionReceived) {  // ie. visit is active and presc is pending.

                    String emergencyUuid = "";
                    EncounterDAO encounterDAO = new EncounterDAO();
                    try {
                        emergencyUuid = encounterDAO.getEmergencyEncounters(visitID, encounterDAO.getEncounterTypeUuid("EMERGENCY"));
                    } catch (DAOException e) {
                        FirebaseCrashlytics.getInstance().recordException(e);
                        emergencyUuid = "";
                    }

                    if (!emergencyUuid.equalsIgnoreCase("")) // ie. visit is emergency visit.
                        model.setEmergency(true);
                    else
                        model.setEmergency(false);
                    // emergency - end

                    model.setPatientUuid(cursor.getString(cursor.getColumnIndexOrThrow("patientuuid")));
                    model.setVisitUuid(visitID);
                    model.setVisit_start_date(cursor.getString(cursor.getColumnIndexOrThrow("startdate")));
                    model.setPatient_photo(cursor.getString(cursor.getColumnIndexOrThrow("patient_photo")));
                    model.setFirst_name(cursor.getString(cursor.getColumnIndexOrThrow("first_name")));
                    model.setMiddle_name(cursor.getString(cursor.getColumnIndexOrThrow("middle_name")));
                    model.setPhone_number(cursor.getString(cursor.getColumnIndexOrThrow("phone_number")));
                    model.setLast_name(cursor.getString(cursor.getColumnIndexOrThrow("last_name")));
                    model.setOpenmrs_id(cursor.getString(cursor.getColumnIndexOrThrow("openmrs_id")));
                    model.setDob(cursor.getString(cursor.getColumnIndexOrThrow("date_of_birth")));
                    model.setGender(cursor.getString(cursor.getColumnIndexOrThrow("gender")));
                    boolean isExist = false;
                    for (PrescriptionModel item : recentList) {
                        if (Objects.equals(item.getOpenmrs_id(), model.getOpenmrs_id())) { // openmrs_id is null until server assigns it
                            isExist = true;
                            break;
                        }
                    }
                    if (!isExist) {
                        recentList.add(model);
                    }
               // }
            }
            while (cursor.moveToNext());
        }
        cursor.close();

        return recentList;

    }


    /*private List<PrescriptionModel> olderVisits(int limit, int offset) {
        List<PrescriptionModel> olderList = new ArrayList<>();
        String searchQ = "";
        String middleName = "CASE WHEN p.middle_name IS NOT NULL THEN ' ' || p.middle_name || ' ' ELSE ' ' END";
        if (!searchQuery.isEmpty()) {
            searchQ = "and (patient_name_new LIKE " + "'%" + searchQuery + "%') ";
        }

        db.beginTransaction();

        Cursor cursor = db.rawQuery("select p.patient_photo, p.first_name, p.middle_name, p.last_name," +
                        " p.openmrs_id, p.date_of_birth, p.phone_number," +
                        "p.first_name || " + middleName + " || p.last_name as patient_name_new," +
                        " p.gender, v.startdate, v.patientuuid, e.visituuid," +
                        " e.uuid as euid," +
                        " o.uuid as ouid, o.obsservermodifieddate, o.sync as osync, " +
                        "CASE " +
                        "WHEN EXISTS (" +
                        "SELECT 1 FROM tbl_encounter e1 " +
                        " WHERE e1.visituuid = v.uuid " +
                        "AND e1.encounter_type_uuid = '629a9d0b-48eb-405e-953d-a5964c88dc30' " +
                        ") THEN 1 ELSE 0 " +
                        "END AS has_exit_survey," +
                        "CASE " +
                        "WHEN EXISTS (" +
                        "SELECT 1 FROM tbl_encounter e2 " +
                        "WHERE e2.visituuid = v.uuid " +
                        "AND e2.encounter_type_uuid = ?" +
                        ") THEN 1 ELSE 0 " +
                        "END AS has_visit_complete "+
                        "from tbl_patient p, tbl_visit v, tbl_encounter e, tbl_obs o where" +
                        " p.uuid = v.patientuuid and v.uuid = e.visituuid and euid = o.encounteruuid and" +
                        " (o.sync = 1 OR o.sync = 'TRUE' OR o.sync = 'true') AND o.voided = 0 and" +
                        " v.startdate <= DATETIME('now', '-4 day') " +
                        "AND has_exit_survey = 0 "+
                        "AND has_visit_complete = 0 "+
                        searchQ +
                        "group by p.openmrs_id ORDER BY v.startdate DESC limit ? offset ?",

                new String[]{String.valueOf(limit), String.valueOf(offset)});

        if (cursor != null && cursor.moveToFirst()) {// Move cursor to first row
            do {
                PrescriptionModel model = new PrescriptionModel();
                model.setHasPrescription(false);
                String visitID = cursor.getString(cursor.getColumnIndexOrThrow("visituuid"));

                boolean isCompletedExitedSurvey = false;
                boolean isPrescriptionReceived = false;
//                try {
//                    isCompletedExitedSurvey = new EncounterDAO().isCompletedExitedSurvey(visitID);
//                    isPrescriptionReceived = new EncounterDAO().isPrescriptionReceived(visitID);
//                } catch (DAOException e) {
//                    e.printStackTrace();
//                }

              //  if (!isCompletedExitedSurvey && !isPrescriptionReceived) {  // ie. visit is active and presc is pending.

                    // emergency - start
                    EncounterDAO encounterDAO = new EncounterDAO();
                    String emergencyUuid = "";
                    try {
                        emergencyUuid = encounterDAO.getEmergencyEncounters(visitID, encounterDAO.getEncounterTypeUuid("EMERGENCY"));
                    } catch (DAOException e) {
                        FirebaseCrashlytics.getInstance().recordException(e);
                        emergencyUuid = "";
                    }

                    if (!emergencyUuid.isEmpty() || !emergencyUuid.equalsIgnoreCase("")) // ie. visit is emergency visit.
                        model.setEmergency(true);
                    else
                        model.setEmergency(false);
                    // emergency - end

                    model.setPatientUuid(cursor.getString(cursor.getColumnIndexOrThrow("patientuuid")));
                    model.setVisitUuid(visitID);
                    model.setVisit_start_date(cursor.getString(cursor.getColumnIndexOrThrow("startdate")));
                    model.setPatient_photo(cursor.getString(cursor.getColumnIndexOrThrow("patient_photo")));
                    model.setFirst_name(cursor.getString(cursor.getColumnIndexOrThrow("first_name")));
                    model.setMiddle_name(cursor.getString(cursor.getColumnIndexOrThrow("middle_name")));
                    model.setPhone_number(cursor.getString(cursor.getColumnIndexOrThrow("phone_number")));
                    model.setLast_name(cursor.getString(cursor.getColumnIndexOrThrow("last_name")));
                    model.setOpenmrs_id(cursor.getString(cursor.getColumnIndexOrThrow("openmrs_id")));
                    model.setDob(cursor.getString(cursor.getColumnIndexOrThrow("date_of_birth")));
                    model.setGender(cursor.getString(cursor.getColumnIndexOrThrow("gender")));
                    olderList.add(model);
               // }
            }
            while (cursor.moveToNext());
        }
        cursor.close();
        db.setTransactionSuccessful();
        db.endTransaction();

        return olderList;
    }*/

    //changed for oldervisit data not fetched correctly from IDA-developement_master
    private List<PrescriptionModel> olderVisits(int limit, int offset) {
        List<PrescriptionModel> olderList = new ArrayList<>();
        String searchQ = "";
        String middleName = "CASE WHEN p.middle_name IS NOT NULL THEN ' ' || p.middle_name || ' ' ELSE ' ' END";
        if (!searchQuery.isEmpty()) {
            // name or OpenMRS ID
            searchQ = "and ((patient_name_new LIKE '%" + searchQuery + "%') OR (p.openmrs_id LIKE '%" + searchQuery + "%')) ";
        }

        db.beginTransaction();

        Cursor cursor = db.rawQuery("select p.patient_photo, p.first_name, p.middle_name, p.last_name," +
                        " p.openmrs_id, p.date_of_birth, p.phone_number," +
                        "p.first_name || " + middleName + " || p.last_name as patient_name_new," +
                        " p.gender, v.startdate, v.patientuuid, e.visituuid," +
                        " e.uuid as euid," +
                        " o.uuid as ouid, o.obsservermodifieddate, o.sync as osync, " +
                        "CASE " +
                        "WHEN EXISTS (" +
                        "SELECT 1 FROM tbl_encounter e1 " +
                        " WHERE e1.visituuid = v.uuid " +
                        "AND e1.encounter_type_uuid = '629a9d0b-48eb-405e-953d-a5964c88dc30' " +
                        ") THEN 1 ELSE 0 " +
                        "END AS has_exit_survey," +
                        "CASE " +
                        "WHEN EXISTS (" +
                        "SELECT 1 FROM tbl_encounter e2 " +
                        "WHERE e2.visituuid = v.uuid " +
                        "AND e2.encounter_type_uuid = ?" +
                        ") THEN 1 ELSE 0 " +
                        "END AS has_visit_complete, "+
                        "CASE " +
                        "WHEN EXISTS (" +
                        "SELECT 1 FROM tbl_encounter e3, tbl_obs o3 " +
                        "WHERE e3.visituuid = v.uuid " +
                        "AND e3.encounter_type_uuid = ? " +
                        "AND e3.uuid = o3.encounteruuid " +
                        "AND o3.conceptuuid = ? " +
                        "AND o3.voided = 0 AND o3.value IS NOT NULL AND trim(o3.value) <> ''" +
                        // PHC: normal flow for now.
                        ") AND NOT " + EncounterDAO.phcReferralSql("v.uuid") + " THEN 1 ELSE 0 " +
                        "END AS has_referral "+
                        "from tbl_patient p, tbl_visit v, tbl_encounter e, tbl_obs o where" +
                        " p.uuid = v.patientuuid and v.uuid = e.visituuid and euid = o.encounteruuid and" +
                        " (o.sync = 1 OR o.sync = 'TRUE' OR o.sync = 'true') AND o.voided = 0 and" +
                        " v.startdate <= DATETIME('now', '-4 day') " +
                        "AND has_exit_survey = 0 "+
                        "AND has_visit_complete = 0 "+
                        "AND has_referral = 0 "+
                        searchQ +
                        "group by p.openmrs_id ORDER BY v.startdate DESC limit ? offset ?",

                new String[]{ENCOUNTER_VISIT_COMPLETE, ENCOUNTER_VISIT_NOTE, REFERRED_SPECIALIST, String.valueOf(limit), String.valueOf(offset)});

        if (cursor != null && cursor.moveToFirst()) {// Move cursor to first row
            do {
                PrescriptionModel model = new PrescriptionModel();
                model.setHasPrescription(false);
                String visitID = cursor.getString(cursor.getColumnIndexOrThrow("visituuid"));

                boolean isCompletedExitedSurvey = false;
                boolean isPrescriptionReceived = false;
//                try {
//                    isCompletedExitedSurvey = new EncounterDAO().isCompletedExitedSurvey(visitID);
//                    isPrescriptionReceived = new EncounterDAO().isPrescriptionReceived(visitID);
//                } catch (DAOException e) {
//                    e.printStackTrace();
//                }

                //  if (!isCompletedExitedSurvey && !isPrescriptionReceived) {  // ie. visit is active and presc is pending.

                // emergency - start
                EncounterDAO encounterDAO = new EncounterDAO();
                String emergencyUuid = "";
                try {
                    emergencyUuid = encounterDAO.getEmergencyEncounters(visitID, encounterDAO.getEncounterTypeUuid("EMERGENCY"));
                } catch (DAOException e) {
                    FirebaseCrashlytics.getInstance().recordException(e);
                    emergencyUuid = "";
                }

                if (!emergencyUuid.isEmpty() || !emergencyUuid.equalsIgnoreCase("")) // ie. visit is emergency visit.
                    model.setEmergency(true);
                else
                    model.setEmergency(false);
                // emergency - end

                model.setPatientUuid(cursor.getString(cursor.getColumnIndexOrThrow("patientuuid")));
                model.setVisitUuid(visitID);
                model.setVisit_start_date(cursor.getString(cursor.getColumnIndexOrThrow("startdate")));
                model.setPatient_photo(cursor.getString(cursor.getColumnIndexOrThrow("patient_photo")));
                model.setFirst_name(cursor.getString(cursor.getColumnIndexOrThrow("first_name")));
                model.setMiddle_name(cursor.getString(cursor.getColumnIndexOrThrow("middle_name")));
                model.setPhone_number(cursor.getString(cursor.getColumnIndexOrThrow("phone_number")));
                model.setLast_name(cursor.getString(cursor.getColumnIndexOrThrow("last_name")));
                model.setOpenmrs_id(cursor.getString(cursor.getColumnIndexOrThrow("openmrs_id")));
                model.setDob(cursor.getString(cursor.getColumnIndexOrThrow("date_of_birth")));
                model.setGender(cursor.getString(cursor.getColumnIndexOrThrow("gender")));
                olderList.add(model);
                // }
            }
            while (cursor.moveToNext());
        }
        cursor.close();
        db.setTransactionSuccessful();
        db.endTransaction();

        return olderList;
    }

    private List<PrescriptionModel> olderVisits() {
        List<PrescriptionModel> olderList = new ArrayList<>();
        db.beginTransaction();

        Cursor cursor = db.rawQuery("select p.patient_photo, p.first_name, p.middle_name, p.last_name, p.openmrs_id, p.date_of_birth, p.phone_number, p.gender, v.startdate, v.patientuuid, e.visituuid, e.uuid as euid," +
                        " o.uuid as ouid, o.obsservermodifieddate, o.sync as osync, " +
                        "CASE " +
                        "WHEN EXISTS (" +
                        "SELECT 1 FROM tbl_encounter e1 " +
                        " WHERE e1.visituuid = v.uuid " +
                        "AND e1.encounter_type_uuid = '629a9d0b-48eb-405e-953d-a5964c88dc30' " +
                        ") THEN 1 ELSE 0 " +
                        "END AS has_exit_survey," +
                        "CASE " +
                        "WHEN EXISTS (" +
                        "SELECT 1 FROM tbl_encounter e2 " +
                        "WHERE e2.visituuid = v.uuid " +
                        "AND e2.encounter_type_uuid = ?" +
                        ") THEN 1 ELSE 0 " +
                        "END AS has_visit_complete "+
                        "from tbl_patient p, tbl_visit v, tbl_encounter e, tbl_obs o where" +
                        " p.uuid = v.patientuuid and v.uuid = e.visituuid and euid = o.encounteruuid and" +
                        //" v.enddate is null and" +
                        " (o.sync = 1 OR o.sync = 'TRUE' OR o.sync = 'true') AND o.voided = 0 and" +
                        " v.startdate <= DATETIME('now', '-4 day') " +
                        "AND has_exit_survey = 0 "+
                        "AND has_visit_complete = 0 "+
                        "group by p.openmrs_id ORDER BY v.startdate DESC",

                new String[]{});

        if (cursor != null && cursor.moveToFirst()) {
            // Move cursor to first row
            do {
                PrescriptionModel model = new PrescriptionModel();
                model.setHasPrescription(false);
                String visitID = cursor.getString(cursor.getColumnIndexOrThrow("visituuid"));

                boolean isCompletedExitedSurvey = false;
                boolean isPrescriptionReceived = false;
              /*  try {
                    isCompletedExitedSurvey = new EncounterDAO().isCompletedExitedSurvey(visitID);
                    isPrescriptionReceived = new EncounterDAO().isPrescriptionReceived(visitID);
                } catch (DAOException e) {
                    e.printStackTrace();
                }*/

                //if (!isCompletedExitedSurvey && !isPrescriptionReceived) {  // ie. visit is active and presc is pending.

                    // emergency - start
                    EncounterDAO encounterDAO = new EncounterDAO();
                    String emergencyUuid = "";
                    try {
                        emergencyUuid = encounterDAO.getEmergencyEncounters(visitID, encounterDAO.getEncounterTypeUuid("EMERGENCY"));
                    } catch (DAOException e) {
                        FirebaseCrashlytics.getInstance().recordException(e);
                        emergencyUuid = "";
                    }

                    if (!emergencyUuid.isEmpty() || !emergencyUuid.equalsIgnoreCase("")) // ie. visit is emergency visit.
                        model.setEmergency(true);
                    else
                        model.setEmergency(false);
                    // emergency - end

                    model.setPatientUuid(cursor.getString(cursor.getColumnIndexOrThrow("patientuuid")));
                    model.setVisitUuid(visitID);
                    model.setVisit_start_date(cursor.getString(cursor.getColumnIndexOrThrow("startdate")));
                    model.setPatient_photo(cursor.getString(cursor.getColumnIndexOrThrow("patient_photo")));
                    model.setFirst_name(cursor.getString(cursor.getColumnIndexOrThrow("first_name")));
                    model.setMiddle_name(cursor.getString(cursor.getColumnIndexOrThrow("middle_name")));
                    model.setPhone_number(cursor.getString(cursor.getColumnIndexOrThrow("phone_number")));
                    model.setLast_name(cursor.getString(cursor.getColumnIndexOrThrow("last_name")));
                    model.setOpenmrs_id(cursor.getString(cursor.getColumnIndexOrThrow("openmrs_id")));
                    model.setDob(cursor.getString(cursor.getColumnIndexOrThrow("date_of_birth")));
                    model.setGender(cursor.getString(cursor.getColumnIndexOrThrow("gender")));
                    olderList.add(model);
                }
            //}
            while (cursor.moveToNext());
        }
        cursor.close();
        db.setTransactionSuccessful();
        db.endTransaction();

        return olderList;
    }

    /**
     * This function will perform the search operation.
     *
     * @param query
     */
    private void searchOperation(String query) {

        if (commonLoadingDialog == null) {
            commonLoadingDialog = new DialogUtils().showCommonLoadingDialog(getActivity(), getString(R.string.loading), "");
            commonLoadingDialog.setCancelable(false);
        }else {
            commonLoadingDialog.show();
        }

        CustomLog.v("Search", "Search Word: " + query);
        query = query.toLowerCase().trim();
        query = query.replaceAll(" {2}", " ");

        searchQuery = query;

        recentList.clear();
        olderList.clear();
        executeInBackground(()->{
            recentList = recentVisits(20, recentList.size());
            olderList = olderVisits(20, olderList.size());
            getActivity().runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    if(recent_adapter == null){
                        recent_adapter = new VisitAdapter(getActivity(), recentList);
                        recycler_recent.setNestedScrollingEnabled(false);
                        recycler_recent.setAdapter(recent_adapter);
                    }else {
                        recent_adapter.resetAndAddData(recentList);
                    }

                    if(older_adapter == null){
                        older_adapter = new VisitAdapter(getActivity(), olderList);
                        recycler_older.setNestedScrollingEnabled(false);
                        recycler_older.setAdapter(older_adapter);
                    }else {
                        older_adapter.resetAndAddData(olderList);
                    }

                    /**
                     * Checking here the query that is entered and it is not empty so check the size of all of these
                     * arraylists; if there size is 0 than show the no patient found view.
                     */
                    int allCount = recentList.size() + olderList.size();
                    allCountVisibility(allCount);
                    recent_older_visibility(recentList, olderList);

                    if (commonLoadingDialog.isShowing()) {
                        commonLoadingDialog.dismiss();
                    }
                }
            });
        });
    }

    private void allCountVisibility(int allCount) {
        if (allCount == 0 || allCount < 0) {
            no_patient_found_block.setVisibility(View.VISIBLE);
            main_block.setVisibility(View.GONE);
        } else {
            no_patient_found_block.setVisibility(View.GONE);
            main_block.setVisibility(View.VISIBLE);
        }
    }

    private void recent_older_visibility(List<PrescriptionModel> recent, List<PrescriptionModel> older) {
        if (recent.size() == 0 || recent.size() < 0)
            recent_nodata.setVisibility(View.VISIBLE);
        else
            recent_nodata.setVisibility(View.GONE);

        if (older.size() == 0 || older.size() < 0)
            older_nodata.setVisibility(View.VISIBLE);
        else
            older_nodata.setVisibility(View.GONE);
    }

    private void initLimits() {
        recentLimit = 15;
        olderLimit = 15;
        recentStart = 0;
        recentEnd = recentStart + recentLimit;
        olderStart = 0;
        olderEnd = olderStart + olderLimit;
    }

    /** Re-queries from the top (e.g. after a sync completes) - reuses the same
     *  reset-and-reload logic already wired to the search-close button. */
    public void reloadData() {
        resetData();
    }

    private void resetData() {
        if (commonLoadingDialog == null) {
            commonLoadingDialog = new DialogUtils().showCommonLoadingDialog(getActivity(), getString(R.string.loading), "");
            commonLoadingDialog.setCancelable(false);
        }else {
            commonLoadingDialog.show();
        }
        initLimits();
        recentList.clear();
        olderList.clear();
        executeInBackground(() -> {
            recentList = recentVisits(20, recentList.size());
            olderList = olderVisits(20, olderList.size());

            getActivity().runOnUiThread(() -> {
                recentStart = recentEnd;
                recentEnd += recentLimit;
                olderStart = olderEnd;
                olderEnd += olderLimit;

                //
                recent_older_visibility(recentList, olderList);
                CustomLog.d("TAG", "resetData: " + recentList.size() + ", " + olderList.size());

                recent_adapter = new VisitAdapter(getActivity(), recentList);
                recycler_recent.setNestedScrollingEnabled(false);
                recycler_recent.setAdapter(recent_adapter);

                older_adapter = new VisitAdapter(getActivity(), olderList);
                recycler_older.setNestedScrollingEnabled(false);
                recycler_older.setAdapter(older_adapter);

                if (commonLoadingDialog.isShowing()) {
                    commonLoadingDialog.dismiss();
                }
            });
        });
    }


}
