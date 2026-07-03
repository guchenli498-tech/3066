package b616.cq306.cluod01.app01.service;

import b616.cq306.cluod01.app01.constant.B616FieldConstants;
import b616.cq306.cluod01.app01.constant.B616StatusConstants;
import b616.cq306.cluod01.app01.dto.ServiceResult;
import kd.bos.dataentity.entity.DynamicObject;
import kd.bos.orm.query.QFilter;

public class MentorFeedbackService {

    private final TodoService todoService = new TodoService();
    private final ProjectStatusService projectStatusService = new ProjectStatusService();

    public ServiceResult replyFeedback(String studentNo, String projectNo, String feedbackNo, String todoNo,
            String replyContent) {
        studentNo = projectStatusService.normalizeStudentNo(studentNo);
        projectNo = projectStatusService.normalizeProjectNo(studentNo, projectNo);
        DynamicObject feedback = findFeedback(feedbackNo);
        if (feedback == null) {
            return ServiceResult.fail("回复反馈失败：未找到反馈 " + feedbackNo);
        }

        feedback.set(B616FieldConstants.FEEDBACK_STATUS, B616StatusConstants.FEEDBACK_REPLIED);
        feedback.set(B616FieldConstants.FEEDBACK_HANDLE_STATUS, B616StatusConstants.FEEDBACK_HANDLED);
        feedback.set(B616FieldConstants.FEEDBACK_REPLY_TIME, B616DataHelper.now());
        feedback.set(B616FieldConstants.FEEDBACK_REPLY, replyContent);
        B616DataHelper.save(B616FieldConstants.MENTOR_FEEDBACK, feedback);

        String relatedTodoNo = B616DataHelper.blank(todoNo)
                ? B616DataHelper.text(feedback, B616FieldConstants.FEEDBACK_RELATED_TODO)
                : todoNo;
        if (!B616DataHelper.blank(relatedTodoNo)) {
            todoService.closeTodo(relatedTodoNo, "学生已回复导师反馈");
        }

        if (!hasUnhandledFeedback(studentNo, projectNo)) {
            DynamicObject openTodo = todoService.findOpenTodoByAction(studentNo, projectNo,
                    B616StatusConstants.ACTION_VIEW_FEEDBACK);
            if (openTodo != null) {
                todoService.closeTodoObject(openTodo, "所有导师反馈已处理");
            }
        }

        ServiceResult status = projectStatusService.refreshProjectStatus(studentNo, projectNo, "replyFeedback",
                "mentor_feedback", B616DataHelper.text(feedback, B616FieldConstants.BILLNO));
        return ServiceResult.ok("反馈已回复")
                .put("feedbackNo", B616DataHelper.text(feedback, B616FieldConstants.BILLNO))
                .put("status", status.getData());
    }

    public ServiceResult submitFeedback(String studentNo, String projectNo, String mentorNo, String mentorName,
            String feedbackTitle, String feedbackType, String feedbackContent) {
        studentNo = projectStatusService.normalizeStudentNo(studentNo);
        projectNo = projectStatusService.normalizeProjectNo(studentNo, projectNo);
        if (B616DataHelper.blank(projectNo)) {
            return ServiceResult.fail("提交反馈失败：未找到当前项目");
        }

        DynamicObject feedback = B616DataHelper.newObject(B616FieldConstants.MENTOR_FEEDBACK);
        String feedbackNo = B616DataHelper.newBillNo("FB");
        feedback.set(B616FieldConstants.BILLNO, feedbackNo);
        feedback.set(B616FieldConstants.FEEDBACK_PROJECT_NO, projectNo);
        feedback.set(B616FieldConstants.FEEDBACK_STUDENT_NO, studentNo);
        feedback.set(B616FieldConstants.FEEDBACK_MENTOR_NO, mentorNo);
        feedback.set(B616FieldConstants.FEEDBACK_MENTOR_NAME, mentorName);
        feedback.set(B616FieldConstants.FEEDBACK_TITLE, feedbackTitle);
        feedback.set(B616FieldConstants.FEEDBACK_TYPE, feedbackType);
        feedback.set(B616FieldConstants.FEEDBACK_STATUS, B616StatusConstants.FEEDBACK_UNREAD);
        feedback.set(B616FieldConstants.FEEDBACK_HANDLE_STATUS, B616StatusConstants.FEEDBACK_UNHANDLED);
        feedback.set(B616FieldConstants.FEEDBACK_TIME, B616DataHelper.now());
        feedback.set(B616FieldConstants.FEEDBACK_SOURCE, "导师提交");
        feedback.set(B616FieldConstants.FEEDBACK_TODO_FLAG, B616StatusConstants.NO);
        feedback.set(B616FieldConstants.FEEDBACK_CONTENT, feedbackContent);
        B616DataHelper.save(B616FieldConstants.MENTOR_FEEDBACK, feedback);

        ServiceResult todoResult = todoService.createTodo(studentNo, projectNo,
                B616StatusConstants.ACTION_VIEW_FEEDBACK, "查看导师反馈", feedbackTitle, "导师反馈", "重要",
                feedbackNo, "mentor_feedback");
        Object todo = todoResult.getData().get("todo");
        if (todo instanceof DynamicObject) {
            feedback.set(B616FieldConstants.FEEDBACK_RELATED_TODO,
                    B616DataHelper.text((DynamicObject) todo, B616FieldConstants.BILLNO));
            feedback.set(B616FieldConstants.FEEDBACK_TODO_FLAG, B616StatusConstants.YES);
            B616DataHelper.save(B616FieldConstants.MENTOR_FEEDBACK, feedback);
        }

        ServiceResult status = projectStatusService.refreshProjectStatus(studentNo, projectNo, "submitFeedback",
                "mentor_feedback", feedbackNo);
        return ServiceResult.ok("导师反馈已提交")
                .put("feedbackNo", feedbackNo)
                .put("status", status.getData());
    }

    DynamicObject findFeedback(String feedbackNo) {
        if (B616DataHelper.blank(feedbackNo)) {
            return null;
        }
        return B616DataHelper.first(B616FieldConstants.MENTOR_FEEDBACK, selectFeedback(),
                new QFilter[] { B616DataHelper.eq(B616FieldConstants.BILLNO, feedbackNo) }, null);
    }

    boolean hasUnhandledFeedback(String studentNo, String projectNo) {
        DynamicObject feedback = B616DataHelper.first(B616FieldConstants.MENTOR_FEEDBACK, selectFeedback(),
                new QFilter[] { B616DataHelper.eq(B616FieldConstants.FEEDBACK_STUDENT_NO, studentNo),
                        B616DataHelper.eq(B616FieldConstants.FEEDBACK_PROJECT_NO, projectNo),
                        B616DataHelper.eq(B616FieldConstants.FEEDBACK_HANDLE_STATUS,
                                B616StatusConstants.FEEDBACK_UNHANDLED) },
                B616FieldConstants.CREATE_TIME + " desc");
        return feedback != null;
    }

    static String selectFeedback() {
        return "id,billno,b616_textfield,b616_textfield1,b616_textfield2,b616_textfield3,"
                + "b616_textfield4,b616_textfield5,b616_textfield6,b616_textfield7,"
                + "b616_textfield8,b616_textfield9,b616_textfield10,b616_textfield11,"
                + "b616_textfield12,b616_textareafield,b616_textareafield1,createtime";
    }
}
