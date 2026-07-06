package b616.cq306.cluod01.app01.service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import b616.cq306.cluod01.app01.constant.B616FieldConstants;
import b616.cq306.cluod01.app01.constant.B616StatusConstants;
import b616.cq306.cluod01.app01.dto.DashboardResult;
import kd.bos.dataentity.entity.DynamicObject;
import kd.bos.orm.query.QFilter;

public class DashboardService {

    private final ProjectStatusService projectStatusService = new ProjectStatusService();

    public DashboardResult getStudentDashboard(String studentNo, String projectNo) {
        studentNo = projectStatusService.normalizeStudentNo(studentNo);
        projectNo = projectStatusService.normalizeProjectNo(studentNo, projectNo);

        DashboardResult result = new DashboardResult();
        DynamicObject profile = getProfile(studentNo);
        DynamicObject latestProject = projectStatusService.findProject(studentNo, projectNo);
        if (latestProject == null) {
            latestProject = latestProject(studentNo);
            projectNo = B616DataHelper.text(latestProject, B616FieldConstants.PROJECT_NO);
        }

        DynamicObject[] projects = projects(studentNo);
        DynamicObject[] bps = bps(projects, projectNo);
        DynamicObject latestBp = bps.length > 0 ? bps[0] : projectStatusService.latestBp(projectNo);
        DynamicObject latestRoadshow = projectStatusService.latestRoadshow(studentNo, projectNo);
        DynamicObject latestFeedback = latestFeedback(studentNo, projectNo);
        DynamicObject latestStatusLog = latestStatusLog(studentNo, projectNo);
        DynamicObject[] todos = todos(studentNo, projectNo, null);
        DynamicObject[] openTodos = todos(studentNo, projectNo, B616StatusConstants.TODO_PENDING);
        DynamicObject[] roadshows = roadshows(projects, studentNo, projectNo);
        DynamicObject[] feedbacks = feedbacks(studentNo, projectNo);
        DynamicObject[] logs = statusLogs(studentNo, projectNo);

        result.put("student_info", mapProfile(profile, studentNo));
        result.put("stats", stats(projects, bps, roadshows, feedbacks, openTodos));
        result.put("latest_project", mapProject(latestProject));
        result.put("latest_bp", mapBp(latestBp));
        result.put("drill_progress", mapRoadshow(latestRoadshow));
        result.put("latest_feedback", mapFeedback(latestFeedback));
        result.put("latest_status_log", mapStatusLog(latestStatusLog));
        result.put("project_list", mapProjects(projects));
        result.put("todo_list", mapTodos(todos));
        result.put("open_todo_list", mapTodos(openTodos));
        result.put("bp_record_list", mapBps(bps));
        result.put("drill_record_list", mapRoadshows(roadshows));
        result.put("mentor_feedback_list", mapFeedbacks(feedbacks));
        result.put("status_log_list", mapStatusLogs(logs));
        result.put("studentNo", studentNo);
        result.put("projectNo", projectNo);
        return result;
    }

    private DynamicObject getProfile(String studentNo) {
        return B616DataHelper.first(B616FieldConstants.STUDENT_PROFILE,
                "id,billno,number,name,b616_textfield,b616_textfield1,b616_textfield2,b616_textfield6,b616_textfield7,b616_textareafield4,b616_textareafield5",
                new QFilter[] { B616DataHelper.eq(B616FieldConstants.PROFILE_STUDENT_NO, studentNo) }, null);
    }

    private DynamicObject latestProject(String studentNo) {
        return B616DataHelper.first(B616FieldConstants.PROJECT_APPLY, ProjectStatusService.selectProject(),
                new QFilter[] { B616DataHelper.eq(B616FieldConstants.PROJECT_STUDENT_NO, studentNo) },
                B616FieldConstants.CREATE_TIME + " desc");
    }

    private DynamicObject latestFeedback(String studentNo, String projectNo) {
        return B616DataHelper.first(B616FieldConstants.MENTOR_FEEDBACK, MentorFeedbackService.selectFeedback(),
                baseFilters(studentNo, projectNo, B616FieldConstants.FEEDBACK_STUDENT_NO,
                        B616FieldConstants.FEEDBACK_PROJECT_NO),
                B616FieldConstants.CREATE_TIME + " desc");
    }

    private DynamicObject latestStatusLog(String studentNo, String projectNo) {
        return B616DataHelper.first(B616FieldConstants.PROJECT_STATUS_LOG, selectStatusLog(),
                baseFilters(studentNo, projectNo, B616FieldConstants.STATUS_LOG_STUDENT_NO,
                        B616FieldConstants.STATUS_LOG_PROJECT_NO),
                B616FieldConstants.CREATE_TIME + " desc");
    }

    private DynamicObject[] projects(String studentNo) {
        return B616DataHelper.list(B616FieldConstants.PROJECT_APPLY, ProjectStatusService.selectProject(),
                new QFilter[] { B616DataHelper.eq(B616FieldConstants.PROJECT_STUDENT_NO, studentNo) },
                B616FieldConstants.CREATE_TIME + " desc", 100);
    }

    private DynamicObject[] todos(String studentNo, String projectNo, String status) {
        List<QFilter> filters = new ArrayList<QFilter>();
        filters.add(B616DataHelper.eq(B616FieldConstants.TODO_STUDENT_NO, studentNo));
        if (!B616DataHelper.blank(projectNo)) {
            filters.add(B616DataHelper.eq(B616FieldConstants.TODO_PROJECT_NO, projectNo));
        }
        if (!B616DataHelper.blank(status)) {
            filters.add(B616DataHelper.eq(B616FieldConstants.TODO_STATUS, status));
        }
        return B616DataHelper.list(B616FieldConstants.STUDENT_TODO, TodoService.selectTodo(),
                filters.toArray(new QFilter[filters.size()]), B616FieldConstants.CREATE_TIME + " desc", 100);
    }

    private DynamicObject[] bps(String projectNo) {
        return B616DataHelper.list(B616FieldConstants.BP_RECORD,
                "id,billno,b616_textfield,b616_textfield1,b616_textfield2,b616_textfield6,b616_textareafield4,createtime,billstatus",
                new QFilter[] { B616DataHelper.eq(B616FieldConstants.BP_PROJECT_NO, projectNo) },
                B616FieldConstants.CREATE_TIME + " desc", 50);
    }

    private DynamicObject[] bps(DynamicObject[] projects, String fallbackProjectNo) {
        List<DynamicObject> list = new ArrayList<DynamicObject>();
        if (projects != null) {
            for (int i = 0; i < projects.length; i++) {
                String projectNo = B616DataHelper.text(projects[i], B616FieldConstants.PROJECT_NO);
                appendBps(list, projectNo);
            }
        }
        if (list.isEmpty()) {
            appendBps(list, fallbackProjectNo);
        }
        return list.toArray(new DynamicObject[list.size()]);
    }

    private void appendBps(List<DynamicObject> list, String projectNo) {
        if (B616DataHelper.blank(projectNo)) {
            return;
        }
        DynamicObject[] objects = bps(projectNo);
        if (objects == null) {
            return;
        }
        for (int i = 0; i < objects.length; i++) {
            list.add(objects[i]);
        }
    }

    private DynamicObject[] roadshows(String studentNo, String projectNo) {
        return B616DataHelper.list(B616FieldConstants.ROADSHOW_DRILL,
                "id,billno,b616_textfield,b616_textfield1,b616_textfield2,b616_textfield3,b616_textfield4,b616_textfield9,b616_integerfield,b616_integerfield1,b616_integerfield2,b616_integerfield3,b616_integerfield4,b616_integerfield5,b616_integerfield6,b616_textareafield,b616_textareafield1,b616_textareafield2,b616_textareafield3,b616_textareafield4,b616_textareafield5,createtime",
                baseFilters(studentNo, projectNo, B616FieldConstants.ROADSHOW_STUDENT_NO,
                        B616FieldConstants.ROADSHOW_PROJECT_NO),
                B616FieldConstants.CREATE_TIME + " desc", 50);
    }

    private DynamicObject[] roadshows(DynamicObject[] projects, String studentNo, String fallbackProjectNo) {
        List<DynamicObject> list = new ArrayList<DynamicObject>();
        if (projects != null) {
            for (int i = 0; i < projects.length; i++) {
                String projectNo = B616DataHelper.text(projects[i], B616FieldConstants.PROJECT_NO);
                appendRoadshows(list, studentNo, projectNo);
            }
        }
        if (list.isEmpty()) {
            appendRoadshows(list, studentNo, fallbackProjectNo);
        }
        return list.toArray(new DynamicObject[list.size()]);
    }

    private void appendRoadshows(List<DynamicObject> list, String studentNo, String projectNo) {
        if (B616DataHelper.blank(projectNo)) {
            return;
        }
        DynamicObject[] objects = roadshows(studentNo, projectNo);
        if (objects == null) {
            return;
        }
        for (int i = 0; i < objects.length; i++) {
            list.add(objects[i]);
        }
    }

    private DynamicObject[] feedbacks(String studentNo, String projectNo) {
        return B616DataHelper.list(B616FieldConstants.MENTOR_FEEDBACK, MentorFeedbackService.selectFeedback(),
                baseFilters(studentNo, projectNo, B616FieldConstants.FEEDBACK_STUDENT_NO,
                        B616FieldConstants.FEEDBACK_PROJECT_NO),
                B616FieldConstants.CREATE_TIME + " desc", 50);
    }

    private DynamicObject[] statusLogs(String studentNo, String projectNo) {
        return B616DataHelper.list(B616FieldConstants.PROJECT_STATUS_LOG, selectStatusLog(),
                baseFilters(studentNo, projectNo, B616FieldConstants.STATUS_LOG_STUDENT_NO,
                        B616FieldConstants.STATUS_LOG_PROJECT_NO),
                B616FieldConstants.CREATE_TIME + " desc", 50);
    }

    private QFilter[] baseFilters(String studentNo, String projectNo, String studentField, String projectField) {
        List<QFilter> filters = new ArrayList<QFilter>();
        filters.add(B616DataHelper.eq(studentField, studentNo));
        if (!B616DataHelper.blank(projectNo)) {
            filters.add(B616DataHelper.eq(projectField, projectNo));
        }
        return filters.toArray(new QFilter[filters.size()]);
    }

    private Map<String, Object> stats(DynamicObject[] projects, DynamicObject[] bps, DynamicObject[] roadshows,
            DynamicObject[] feedbacks, DynamicObject[] openTodos) {
        Map<String, Object> map = new LinkedHashMap<String, Object>();
        map.put("project_count", length(projects));
        map.put("bp_count", length(bps));
        map.put("roadshow_count", length(roadshows));
        map.put("feedback_count", length(feedbacks));
        map.put("open_todo_count", length(openTodos));
        return map;
    }

    private int length(DynamicObject[] objects) {
        return objects == null ? 0 : objects.length;
    }

    private Map<String, Object> mapProfile(DynamicObject object, String studentNo) {
        Map<String, Object> map = B616DataHelper.baseMap(object);
        map.put("studentNo", studentNo);
        map.put("studentName", B616DataHelper.text(object, B616FieldConstants.PROFILE_STUDENT_NAME));
        map.put("college", B616DataHelper.text(object, B616FieldConstants.PROFILE_COLLEGE));
        map.put("major", B616DataHelper.text(object, B616FieldConstants.PROFILE_MAJOR));
        map.put("grade", B616DataHelper.text(object, B616FieldConstants.PROFILE_GRADE));
        map.put("currentProjectNo", B616DataHelper.text(object, B616FieldConstants.PROFILE_CURRENT_PROJECT_NO));
        map.put("skills", B616DataHelper.text(object, B616FieldConstants.PROFILE_SKILLS));
        map.put("currentDirection", B616DataHelper.text(object, B616FieldConstants.PROFILE_CURRENT_DIRECTION));
        return map;
    }

    private Map<String, Object> mapProject(DynamicObject object) {
        Map<String, Object> map = B616DataHelper.baseMap(object);
        map.put("projectNo", B616DataHelper.text(object, B616FieldConstants.PROJECT_NO));
        map.put("projectName", B616DataHelper.text(object, B616FieldConstants.PROJECT_NAME));
        map.put("studentName", B616DataHelper.text(object, B616FieldConstants.PROJECT_STUDENT_NAME));
        map.put("mentorNo", B616DataHelper.text(object, B616FieldConstants.PROJECT_MENTOR_NO));
        map.put("mentorName", B616DataHelper.text(object, B616FieldConstants.PROJECT_MENTOR_NAME));
        map.put("bizStatus", B616DataHelper.text(object, B616FieldConstants.PROJECT_BIZ_STATUS));
        map.put("stage", B616DataHelper.text(object, B616FieldConstants.PROJECT_STAGE));
        map.put("nextAction", B616DataHelper.text(object, B616FieldConstants.PROJECT_NEXT_ACTION));
        map.put("summary", B616DataHelper.text(object, B616FieldConstants.PROJECT_AI_SCHEME));
        map.put("direction", B616DataHelper.text(object, B616FieldConstants.PROJECT_CURRENT_DIRECTION));
        map.put("maturityScore", B616DataHelper.number(object, B616FieldConstants.PROJECT_MATURITY_SCORE));
        return map;
    }

    private Map<String, Object> mapTodo(DynamicObject object) {
        Map<String, Object> map = B616DataHelper.baseMap(object);
        map.put("studentNo", B616DataHelper.text(object, B616FieldConstants.TODO_STUDENT_NO));
        map.put("projectNo", B616DataHelper.text(object, B616FieldConstants.TODO_PROJECT_NO));
        map.put("title", B616DataHelper.text(object, B616FieldConstants.TODO_TITLE));
        map.put("type", B616DataHelper.text(object, B616FieldConstants.TODO_TYPE));
        map.put("status", B616DataHelper.text(object, B616FieldConstants.TODO_STATUS));
        map.put("actionCode", B616DataHelper.text(object, B616FieldConstants.TODO_ACTION_CODE));
        map.put("content", B616DataHelper.text(object, B616FieldConstants.TODO_CONTENT));
        return map;
    }

    private Map<String, Object> mapBp(DynamicObject object) {
        Map<String, Object> map = B616DataHelper.baseMap(object);
        map.put("projectNo", B616DataHelper.text(object, B616FieldConstants.BP_PROJECT_NO));
        map.put("projectName", B616DataHelper.text(object, B616FieldConstants.BP_PROJECT_NAME));
        String status = B616DataHelper.text(object, "billstatus");
        if("A".equals(status)){
            status="已生成";
        }else  if("B".equals(status)){
            status="审批中";
        }else  if("C".equals(status)){
            status="已定稿";
        }
        map.put("status", status);
        map.put("content", B616DataHelper.text(object, B616FieldConstants.BP_CONTENT));
        return map;
    }

    private Map<String, Object> mapRoadshow(DynamicObject object) {
        Map<String, Object> map = B616DataHelper.baseMap(object);
        map.put("studentNo", B616DataHelper.text(object, B616FieldConstants.ROADSHOW_STUDENT_NO));
        map.put("projectNo", B616DataHelper.text(object, B616FieldConstants.ROADSHOW_PROJECT_NO));
        map.put("title", B616DataHelper.text(object, B616FieldConstants.ROADSHOW_TITLE));
        map.put("status", B616DataHelper.text(object, B616FieldConstants.ROADSHOW_STATUS));
        map.put("analysisStatus", B616DataHelper.text(object, B616FieldConstants.ROADSHOW_ANALYSIS_STATUS));
        map.put("score", B616DataHelper.number(object, B616FieldConstants.ROADSHOW_SCORE));
        map.put("roundNo", B616DataHelper.number(object, "b616_integerfield"));
        map.put("logicScore", B616DataHelper.number(object, "b616_integerfield1"));
        map.put("expressionScore", B616DataHelper.number(object, "b616_integerfield2"));
        map.put("pptScore", B616DataHelper.number(object, "b616_integerfield3"));
        map.put("innovationScore", B616DataHelper.number(object, "b616_integerfield4"));
        map.put("responseScore", B616DataHelper.number(object, "b616_integerfield5"));
        map.put("overallScore", B616DataHelper.number(object, B616FieldConstants.ROADSHOW_SCORE));
        map.put("feedback", B616DataHelper.text(object, "b616_textareafield"));
        map.put("roadshowText", B616DataHelper.text(object, "b616_textareafield1"));
        map.put("pptSummary", B616DataHelper.text(object, "b616_textareafield2"));
        map.put("qaText", B616DataHelper.text(object, "b616_textareafield3"));
        map.put("scoreBasis", B616DataHelper.text(object, "b616_textareafield4"));
        map.put("optimizationSuggestions", B616DataHelper.text(object, "b616_textareafield5"));
        return map;
    }

    private Map<String, Object> mapFeedback(DynamicObject object) {
        Map<String, Object> map = B616DataHelper.baseMap(object);
        map.put("projectNo", B616DataHelper.text(object, B616FieldConstants.FEEDBACK_PROJECT_NO));
        map.put("studentNo", B616DataHelper.text(object, B616FieldConstants.FEEDBACK_STUDENT_NO));
        map.put("mentorName", B616DataHelper.text(object, B616FieldConstants.FEEDBACK_MENTOR_NAME));
        map.put("title", B616DataHelper.text(object, B616FieldConstants.FEEDBACK_TITLE));
        map.put("type", B616DataHelper.text(object, B616FieldConstants.FEEDBACK_TYPE));
        map.put("status", B616DataHelper.text(object, B616FieldConstants.FEEDBACK_STATUS));
        map.put("handleStatus", B616DataHelper.text(object, B616FieldConstants.FEEDBACK_HANDLE_STATUS));
        map.put("content", B616DataHelper.text(object, B616FieldConstants.FEEDBACK_CONTENT));
        map.put("reply", B616DataHelper.text(object, B616FieldConstants.FEEDBACK_REPLY));
        return map;
    }

    private Map<String, Object> mapStatusLog(DynamicObject object) {
        Map<String, Object> map = B616DataHelper.baseMap(object);
        map.put("projectNo", B616DataHelper.text(object, B616FieldConstants.STATUS_LOG_PROJECT_NO));
        map.put("oldStatus", B616DataHelper.text(object, B616FieldConstants.STATUS_LOG_OLD_STATUS));
        map.put("newStatus", B616DataHelper.text(object, B616FieldConstants.STATUS_LOG_NEW_STATUS));
        map.put("oldStage", B616DataHelper.text(object, B616FieldConstants.STATUS_LOG_OLD_STAGE));
        map.put("newStage", B616DataHelper.text(object, B616FieldConstants.STATUS_LOG_NEW_STAGE));
        map.put("time", B616DataHelper.text(object, B616FieldConstants.STATUS_LOG_TIME));
        map.put("reason", B616DataHelper.text(object, B616FieldConstants.STATUS_LOG_REASON));
        return map;
    }

    private List<Map<String, Object>> mapProjects(DynamicObject[] objects) { return mapArray(objects, "project"); }
    private List<Map<String, Object>> mapTodos(DynamicObject[] objects) { return mapArray(objects, "todo"); }
    private List<Map<String, Object>> mapBps(DynamicObject[] objects) { return mapArray(objects, "bp"); }
    private List<Map<String, Object>> mapRoadshows(DynamicObject[] objects) { return mapArray(objects, "roadshow"); }
    private List<Map<String, Object>> mapFeedbacks(DynamicObject[] objects) { return mapArray(objects, "feedback"); }
    private List<Map<String, Object>> mapStatusLogs(DynamicObject[] objects) { return mapArray(objects, "statusLog"); }

    private List<Map<String, Object>> mapArray(DynamicObject[] objects, String type) {
        List<Map<String, Object>> list = new ArrayList<Map<String, Object>>();
        if (objects == null) {
            return list;
        }
        for (int i = 0; i < objects.length; i++) {
            if ("project".equals(type)) {
                list.add(mapProject(objects[i]));
            } else if ("todo".equals(type)) {
                list.add(mapTodo(objects[i]));
            } else if ("bp".equals(type)) {
                list.add(mapBp(objects[i]));
            } else if ("roadshow".equals(type)) {
                list.add(mapRoadshow(objects[i]));
            } else if ("feedback".equals(type)) {
                list.add(mapFeedback(objects[i]));
            } else if ("statusLog".equals(type)) {
                list.add(mapStatusLog(objects[i]));
            }
        }
        return list;
    }

    static String selectStatusLog() {
        return "id,billno,b616_textfield,b616_textfield1,b616_textfield2,b616_textfield3,"
                + "b616_textfield4,b616_textfield5,b616_textfield6,b616_textfield7,"
                + "b616_textfield8,b616_textfield9,b616_textareafield,createtime";
    }
}
