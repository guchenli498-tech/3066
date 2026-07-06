package b616.cq306.cluod01.app01.service;

import b616.cq306.cluod01.app01.constant.B616FieldConstants;
import b616.cq306.cluod01.app01.constant.B616StatusConstants;
import b616.cq306.cluod01.app01.dto.ServiceResult;
import kd.bos.dataentity.entity.DynamicObject;
import kd.bos.openapi.service.save.service.SaveService;
import kd.bos.orm.query.QFilter;
import kd.bos.servicehelper.operation.SaveServiceHelper;

public class ProjectStatusService {

    private final TodoService todoService = new TodoService();

    public ServiceResult refreshProjectStatus(String studentNo, String projectNo, String triggerEvent,
            String sourceFlow, String relatedBillNo) {
        studentNo = normalizeStudentNo(studentNo);
        projectNo = normalizeProjectNo(studentNo, projectNo);
        if (B616DataHelper.blank(projectNo)) {
            return ServiceResult.fail("刷新项目状态失败：未找到当前项目");
        }

        DynamicObject project = findProject(studentNo, projectNo);
        if (project == null) {
            return ServiceResult.fail("刷新项目状态失败：项目不存在 " + projectNo);
        }

        DynamicObject bp = latestBp(projectNo);
        DynamicObject roadshow = latestRoadshow(studentNo, projectNo);
        boolean hasUnhandledFeedback = hasUnhandledFeedback(studentNo, projectNo);
        int roadshowScore = B616DataHelper.number(roadshow, B616FieldConstants.ROADSHOW_SCORE);
        String oldStatus = B616DataHelper.text(project, B616FieldConstants.PROJECT_BIZ_STATUS);
        String oldStage = B616DataHelper.text(project, B616FieldConstants.PROJECT_STAGE);

        StatusDecision decision = decide(project, bp, roadshow, hasUnhandledFeedback, roadshowScore);
        project.set(B616FieldConstants.PROJECT_BIZ_STATUS, decision.bizStatus);
        project.set(B616FieldConstants.PROJECT_STAGE, decision.stage);
        project.set(B616FieldConstants.PROJECT_NEXT_ACTION, decision.actionCode);
        project.set(B616FieldConstants.PROJECT_STATUS_TIME, B616DataHelper.now());
        project.set(B616FieldConstants.PROJECT_STATUS_SOURCE, sourceFlow);
        project.set(B616FieldConstants.PROJECT_STATUS_REASON_SHORT, B616DataHelper.left(decision.reason, 100));
        SaveServiceHelper.save(new DynamicObject[]{project});
        //B616DataHelper.save(B616FieldConstants.PROJECT_APPLY, project);

        todoService.closeStaleTodos(studentNo, projectNo, decision.actionCode);
        if (!B616StatusConstants.ACTION_PREPARE_SUBMIT.equals(decision.actionCode)) {
            todoService.createTodo(studentNo, projectNo, decision.actionCode, decision.todoTitle,
                    decision.reason, "项目推进", "普通", relatedBillNo, sourceFlow);
        }
        saveStatusLog(studentNo, projectNo, oldStatus, oldStage, decision, triggerEvent, sourceFlow, relatedBillNo);

        return ServiceResult.ok("项目状态已刷新")
                .put("studentNo", studentNo)
                .put("projectNo", projectNo)
                .put("status", decision.bizStatus)
                .put("stage", decision.stage)
                .put("actionCode", decision.actionCode);
    }

    public String normalizeStudentNo(String studentNo) {
        return B616DataHelper.blank(studentNo) ? B616StatusConstants.DEFAULT_STUDENT_NO : studentNo;
    }

    public String normalizeProjectNo(String studentNo, String projectNo) {
        if (!B616DataHelper.blank(projectNo)) {
            return projectNo;
        }
        DynamicObject profile = B616DataHelper.first(B616FieldConstants.STUDENT_PROFILE,
                "id,number,name,b616_textfield6",
                new QFilter[] { B616DataHelper.eq(B616FieldConstants.PROFILE_STUDENT_NO, studentNo) }, null);
        String focused = B616DataHelper.text(profile, B616FieldConstants.PROFILE_CURRENT_PROJECT_NO);
        if (!B616DataHelper.blank(focused)) {
            return focused;
        }
        DynamicObject project = B616DataHelper.first(B616FieldConstants.PROJECT_APPLY, selectProject(),
                new QFilter[] { B616DataHelper.eq(B616FieldConstants.PROJECT_STUDENT_NO, studentNo) },
                B616FieldConstants.CREATE_TIME + " desc");
        return B616DataHelper.text(project, B616FieldConstants.PROJECT_NO);
    }

    public DynamicObject findProject(String studentNo, String projectNo) {
        if (B616DataHelper.blank(projectNo)) {
            return null;
        }
        return B616DataHelper.first(B616FieldConstants.PROJECT_APPLY, selectProject(),
                new QFilter[] { B616DataHelper.eq(B616FieldConstants.PROJECT_NO, projectNo) }, null);
    }

    public ServiceResult deleteProject(String studentNo, String projectNo) {
        studentNo = normalizeStudentNo(studentNo);
        projectNo = normalizeProjectNo(studentNo, projectNo);
        if (B616DataHelper.blank(projectNo)) {
            return ServiceResult.fail("删除项目失败：未找到当前项目").put("studentNo", studentNo);
        }
        DynamicObject project = findProject(studentNo, projectNo);
        if (project == null) {
            return ServiceResult.fail("删除项目失败：项目不存在 " + projectNo)
                    .put("studentNo", studentNo)
                    .put("projectNo", projectNo);
        }
        String ownerStudentNo = B616DataHelper.text(project, B616FieldConstants.PROJECT_STUDENT_NO);
        if (!B616DataHelper.blank(ownerStudentNo) && !studentNo.equals(ownerStudentNo)) {
            return ServiceResult.fail("删除项目失败：当前学生无权删除该项目")
                    .put("studentNo", studentNo)
                    .put("projectNo", projectNo);
        }
        B616DataHelper.DeleteResult deleteResult = B616DataHelper.deleteWithDetail(B616FieldConstants.PROJECT_APPLY, project);
        if (!deleteResult.success) {
            return ServiceResult.fail("删除项目失败：" + (B616DataHelper.blank(deleteResult.detail) ? "单据删除操作未成功" : deleteResult.detail))
                    .put("studentNo", studentNo)
                    .put("projectNo", projectNo)
                    .put("deleteDetail", deleteResult.detail);
        }
        if (false) {
            return ServiceResult.fail("删除项目失败：单据删除操作未成功")
                    .put("studentNo", studentNo)
                    .put("projectNo", projectNo);
        }
        return ServiceResult.ok("项目已删除")
                .put("studentNo", studentNo)
                .put("projectNo", projectNo);
    }

    DynamicObject latestBp(String projectNo) {
        return B616DataHelper.first(B616FieldConstants.BP_RECORD,
                "id,billno,b616_textfield,b616_textfield1,b616_textfield2,b616_textfield6,b616_textareafield4,createtime,billstatus",
                new QFilter[] { B616DataHelper.eq(B616FieldConstants.BP_PROJECT_NO, projectNo) },
                B616FieldConstants.CREATE_TIME + " desc");
    }

    DynamicObject latestRoadshow(String studentNo, String projectNo) {
        return B616DataHelper.first(B616FieldConstants.ROADSHOW_DRILL,
                "id,billno,b616_textfield,b616_textfield1,b616_textfield2,b616_textfield3,b616_textfield4,b616_textfield9,b616_integerfield6,createtime",
                new QFilter[] { B616DataHelper.eq(B616FieldConstants.ROADSHOW_STUDENT_NO, studentNo),
                        B616DataHelper.eq(B616FieldConstants.ROADSHOW_PROJECT_NO, projectNo) },
                B616FieldConstants.CREATE_TIME + " desc");
    }

    boolean hasUnhandledFeedback(String studentNo, String projectNo) {
        DynamicObject feedback = B616DataHelper.first(B616FieldConstants.MENTOR_FEEDBACK,
                "id,billno,b616_textfield,b616_textfield1,b616_textfield6,b616_textfield11",
                new QFilter[] { B616DataHelper.eq(B616FieldConstants.FEEDBACK_STUDENT_NO, studentNo),
                        B616DataHelper.eq(B616FieldConstants.FEEDBACK_PROJECT_NO, projectNo),
                        B616DataHelper.eq(B616FieldConstants.FEEDBACK_HANDLE_STATUS,
                                B616StatusConstants.FEEDBACK_UNHANDLED) },
                B616FieldConstants.CREATE_TIME + " desc");
        return feedback != null;
    }

    private StatusDecision decide(DynamicObject project, DynamicObject bp, DynamicObject roadshow,
            boolean hasUnhandledFeedback, int roadshowScore) {
        String mentorNo = B616DataHelper.text(project, B616FieldConstants.PROJECT_MENTOR_NO);
        boolean hasBp = bp != null;
        boolean hasMentor = !B616DataHelper.blank(mentorNo);
        boolean hasRoadshow = roadshow != null;
        String analysisStatus = B616DataHelper.text(roadshow, B616FieldConstants.ROADSHOW_ANALYSIS_STATUS);
        boolean roadshowAnalyzed = hasRoadshow && !B616DataHelper.blank(analysisStatus);

        if (!hasBp) {
            return new StatusDecision(B616StatusConstants.PROJECT_WAIT_BP, B616StatusConstants.STAGE_BP_PREPARE,
                    B616StatusConstants.ACTION_OPTIMIZE_BP, "请先生成或完善项目 BP", "生成/完善项目BP");
        }
        if (!hasMentor) {
            return new StatusDecision(B616StatusConstants.PROJECT_WAIT_MENTOR,
                    B616StatusConstants.STAGE_MENTOR_MATCH, B616StatusConstants.ACTION_MENTOR_MATCH,
                    "BP 已生成，等待导师匹配或确认导师", "确认导师匹配");
        }
        if (hasUnhandledFeedback && roadshowAnalyzed && roadshowScore < 80) {
            return new StatusDecision(B616StatusConstants.PROJECT_COMPREHENSIVE_OPTIMIZE,
                    B616StatusConstants.STAGE_FEEDBACK_ROADSHOW_OPTIMIZE, B616StatusConstants.ACTION_VIEW_FEEDBACK,
                    "存在未处理导师反馈，且路演得分未达到 80 分", "处理导师反馈并优化路演");
        }
        if (hasUnhandledFeedback) {
            return new StatusDecision(B616StatusConstants.PROJECT_WAIT_FEEDBACK,
                    B616StatusConstants.STAGE_VIEW_FEEDBACK, B616StatusConstants.ACTION_VIEW_FEEDBACK,
                    "存在未处理导师反馈，请先查看并回复", "查看导师反馈");
        }
        if (!hasRoadshow) {
            return new StatusDecision(B616StatusConstants.PROJECT_WAIT_ROADSHOW,
                    B616StatusConstants.STAGE_ROADSHOW, B616StatusConstants.ACTION_ROADSHOW_TRAIN,
                    "导师反馈已处理，请进行路演训练", "进行路演训练");
        }
        if (!roadshowAnalyzed) {
            return new StatusDecision(B616StatusConstants.PROJECT_WAIT_ROADSHOW_ANALYSIS,
                    B616StatusConstants.STAGE_ROADSHOW_ANALYSIS, B616StatusConstants.ACTION_ROADSHOW_ANALYZE,
                    "路演记录已保存，等待 AI 评分分析", "生成路演AI评价");
        }
        if (roadshowScore < 80) {
            return new StatusDecision(B616StatusConstants.PROJECT_ROADSHOW_OPTIMIZE,
                    B616StatusConstants.STAGE_OPTIMIZE_ROADSHOW, B616StatusConstants.ACTION_OPTIMIZE_ROADSHOW,
                    "最近一次路演得分低于 80 分，请继续优化", "优化路演表达");
        }
        return new StatusDecision(B616StatusConstants.PROJECT_READY_DEFENSE,
                B616StatusConstants.STAGE_PREPARE_SUBMIT, B616StatusConstants.ACTION_PREPARE_SUBMIT,
                "导师反馈已处理，路演评分达标，可以准备正式答辩", "准备正式答辩");
    }

    private void saveStatusLog(String studentNo, String projectNo, String oldStatus, String oldStage, StatusDecision decision,
            String triggerEvent, String sourceFlow, String relatedBillNo) {
        DynamicObject log = B616DataHelper.newObject(B616FieldConstants.PROJECT_STATUS_LOG);
        log.set(B616FieldConstants.BILLNO, B616DataHelper.newBillNo("SL"));
        log.set(B616FieldConstants.STATUS_LOG_PROJECT_NO, projectNo);
        log.set(B616FieldConstants.STATUS_LOG_STUDENT_NO, studentNo);
        log.set(B616FieldConstants.STATUS_LOG_OLD_STATUS, oldStatus);
        log.set(B616FieldConstants.STATUS_LOG_NEW_STATUS, decision.bizStatus);
        log.set(B616FieldConstants.STATUS_LOG_OLD_STAGE, oldStage);
        log.set(B616FieldConstants.STATUS_LOG_NEW_STAGE, decision.stage);
        log.set(B616FieldConstants.STATUS_LOG_TRIGGER_EVENT, triggerEvent);
        log.set(B616FieldConstants.STATUS_LOG_SOURCE_FLOW, sourceFlow);
        log.set(B616FieldConstants.STATUS_LOG_RELATED_BILLNO, relatedBillNo);
        log.set(B616FieldConstants.STATUS_LOG_TIME, B616DataHelper.now());
        log.set(B616FieldConstants.STATUS_LOG_REASON, decision.reason);
        B616DataHelper.save(B616FieldConstants.PROJECT_STATUS_LOG, log);
    }

    static String selectProject() {
        return "id,billno,b616_textfield,b616_textfield1,b616_textfield2,b616_textfield3,"
                + "b616_textfield4,b616_textfield5,b616_textfield6,b616_textfield7,"
                + "b616_textfield8,b616_textfield9,b616_textfield10,b616_textfield11,"
                + "b616_textfield12,b616_textfield13,b616_textareafield,b616_textareafield1,"
                + "b616_textareafield2,b616_textareafield3,b616_textareafield10,"
                + "b616_textareafield12,b616_integerfield3,createtime";
    }

    private static class StatusDecision {
        final String bizStatus;
        final String stage;
        final String actionCode;
        final String reason;
        final String todoTitle;

        StatusDecision(String bizStatus, String stage, String actionCode, String reason, String todoTitle) {
            this.bizStatus = bizStatus;
            this.stage = stage;
            this.actionCode = actionCode;
            this.reason = reason;
            this.todoTitle = todoTitle;
        }
    }
}
