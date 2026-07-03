package b616.cq306.cluod01.app01.service;

import com.alibaba.fastjson.JSONObject;

import b616.cq306.cluod01.app01.constant.B616FieldConstants;
import b616.cq306.cluod01.app01.constant.B616StatusConstants;
import b616.cq306.cluod01.app01.dto.ServiceResult;
import kd.bos.dataentity.entity.DynamicObject;

public class ProjectRecommendationService {

    private final ProjectStatusService projectStatusService = new ProjectStatusService();
    private final TodoService todoService = new TodoService();

    public ServiceResult joinProject(String studentNo, JSONObject topic) {
        studentNo = projectStatusService.normalizeStudentNo(studentNo);
        if (topic == null) {
            topic = new JSONObject();
        }
        String title = first(topic.getString("title"), "未命名科创项目");
        String description = first(topic.getString("desc"), topic.getString("description"));
        String mentorNo = first(topic.getString("mentorNo"), "");
        String mentorName = first(topic.getString("mentorName"), topic.getString("mentor"));

        DynamicObject project = B616DataHelper.newObject(B616FieldConstants.PROJECT_APPLY);
        String projectNo = B616DataHelper.newBillNo("PRJ");
        project.set(B616FieldConstants.BILLNO, projectNo);
        project.set(B616FieldConstants.PROJECT_NO, projectNo);
        project.set(B616FieldConstants.PROJECT_NAME, title);
        project.set(B616FieldConstants.PROJECT_STUDENT_NO, studentNo);
        project.set(B616FieldConstants.PROJECT_STUDENT_NAME, first(topic.getString("studentName"), ""));
        project.set(B616FieldConstants.PROJECT_COLLEGE, first(topic.getString("college"), ""));
        project.set(B616FieldConstants.PROJECT_MAJOR, first(topic.getString("major"), ""));
        project.set(B616FieldConstants.PROJECT_MENTOR_NO, mentorNo);
        project.set(B616FieldConstants.PROJECT_MENTOR_NAME, mentorName);
        project.set(B616FieldConstants.PROJECT_BIZ_STATUS, "综合优化中");
        project.set(B616FieldConstants.PROJECT_STAGE, "项目申报");
        project.set(B616FieldConstants.PROJECT_NEXT_ACTION, "生成BP");
        project.set(B616FieldConstants.PROJECT_STATUS_TIME, B616DataHelper.now());
        project.set(B616FieldConstants.PROJECT_STATUS_SOURCE, "topic_recommendation");
        project.set(B616FieldConstants.PROJECT_STATUS_REASON_SHORT, "学生从选题推荐加入项目");
        project.set(B616FieldConstants.PROJECT_ORIGINAL_IDEA, description);
        project.set(B616FieldConstants.PROJECT_AI_SCHEME, description);
        project.set(B616FieldConstants.PROJECT_CURRENT_DIRECTION, title);
        B616DataHelper.save(B616FieldConstants.PROJECT_APPLY, project);

        updateProfileFocus(studentNo, projectNo, title);
        todoService.createTodo(studentNo, projectNo, B616StatusConstants.ACTION_OPTIMIZE_BP, "生成项目BP",
                "请基于新加入的选题生成第一版BP", "BP生成", "重要", projectNo, "topic_recommendation");

        ServiceResult status = projectStatusService.refreshProjectStatus(studentNo, projectNo, "joinProject",
                "topic_recommendation", projectNo);
        return ServiceResult.ok("已加入项目，项目申报单已生成")
                .put("projectNo", projectNo)
                .put("status", status.getData());
    }

    private void updateProfileFocus(String studentNo, String projectNo, String direction) {
        DynamicObject profile = B616DataHelper.first(B616FieldConstants.STUDENT_PROFILE,
                "id,billno,number,name,b616_textfield6,b616_textfield7,b616_textareafield5",
                new kd.bos.orm.query.QFilter[] { B616DataHelper.eq(B616FieldConstants.PROFILE_STUDENT_NO, studentNo) },
                null);
        if (profile == null) {
            return;
        }
        profile.set(B616FieldConstants.PROFILE_CURRENT_PROJECT_NO, projectNo);
        profile.set(B616FieldConstants.PROFILE_DIRECTION_TIME, B616DataHelper.now());
        profile.set(B616FieldConstants.PROFILE_CURRENT_DIRECTION, direction);
        B616DataHelper.save(B616FieldConstants.STUDENT_PROFILE, profile);
    }

    private String first(String value, String fallback) {
        return value != null && value.trim().length() > 0 ? value : fallback;
    }
}
