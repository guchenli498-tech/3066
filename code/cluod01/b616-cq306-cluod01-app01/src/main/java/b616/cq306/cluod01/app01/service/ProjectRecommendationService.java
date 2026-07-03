package b616.cq306.cluod01.app01.service;

import java.util.HashMap;
import java.util.Map;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;

import b616.cq306.cluod01.app01.constant.B616FieldConstants;
import b616.cq306.cluod01.app01.constant.B616StatusConstants;
import b616.cq306.cluod01.app01.dto.ServiceResult;
import kd.bos.dataentity.entity.DynamicObject;
import kd.bos.orm.query.QCP;
import kd.bos.orm.query.QFilter;
import kd.bos.servicehelper.BusinessDataServiceHelper;
import kd.bos.servicehelper.DispatchServiceHelper;

public class ProjectRecommendationService {

    private static final String TOPIC_RECOMMEND_PROMPT_NUMBER = "prompt-2607038395D6E7";
    private static final String DEFAULT_TOPIC = "未命名科创项目";
    private static final String STATUS_OPTIMIZING = "综合优化中";
    private static final String STAGE_APPLY = "项目申报";
    private static final String ACTION_GENERATE_BP_TEXT = "生成BP";
    private static final String JOIN_REASON = "学生从选题推荐加入项目";
    private static final String TODO_TITLE = "生成项目BP";
    private static final String TODO_CONTENT = "请基于新加入的选题生成第一版BP";
    private static final String TODO_TYPE = "BP生成";
    private static final String TODO_PRIORITY = "重要";
    private static final String JOIN_OK = "已加入项目，项目申报单已生成";

    private final ProjectStatusService projectStatusService = new ProjectStatusService();
    private final TodoService todoService = new TodoService();

    public ServiceResult recommendTopics(String studentNo, String userNeed) {
        studentNo = projectStatusService.normalizeStudentNo(studentNo);
        DynamicObject profile = findProfile(studentNo);
        String skills = B616DataHelper.text(profile, B616FieldConstants.PROFILE_SKILLS, "Java,AI应用,项目实践");
        String interests = firstNonBlank(userNeed, B616DataHelper.text(profile, B616FieldConstants.PROFILE_CURRENT_DIRECTION, "人工智能,创新创业"));
        String projectHistory = projectHistory(studentNo);

        try {
            Map<String, String> vars = new HashMap<String, String>();
            vars.put("skills", skills);
            vars.put("interests", interests);
            vars.put("projectHistory", projectHistory);
            vars.put("studentNo", studentNo);

            Object[] params = new Object[] {
                    getPromptFid(TOPIC_RECOMMEND_PROMPT_NUMBER),
                    "",
                    vars
            };
            Map<String, Object> promptResult = DispatchServiceHelper.invokeBizService(
                    "ai", "gai", "GaiPromptService", "syncCall", params);
            JSONObject resultJson = promptResult == null ? new JSONObject() : new JSONObject(promptResult);
            String raw = extractPromptText(resultJson);
            JSONArray topics = toTopics(raw);
            return ServiceResult.ok("选题推荐已生成")
                    .put("studentNo", studentNo)
                    .put("topics", topics)
                    .put("recommendations", topics)
                    .put("aiRaw", raw)
                    .put("promptNumber", TOPIC_RECOMMEND_PROMPT_NUMBER)
                    .put("promptResult", resultJson);
        } catch (Throwable ex) {
            return ServiceResult.fail("选题推荐失败: " + ex.getMessage())
                    .put("studentNo", studentNo)
                    .put("promptNumber", TOPIC_RECOMMEND_PROMPT_NUMBER)
                    .put("error", ex.getClass().getName() + ": " + ex.getMessage());
        }
    }

    public ServiceResult joinProject(String studentNo, JSONObject topic) {
        studentNo = projectStatusService.normalizeStudentNo(studentNo);
        if (topic == null) {
            topic = new JSONObject();
        }

        JSONObject mentor = topic.getJSONObject("mentor");
        String title = shortText(firstNonBlank(firstNonBlank(topic.getString("title"), topic.getString("projectTitle")), DEFAULT_TOPIC), 50);
        String description = firstNonBlank(firstNonBlank(topic.getString("desc"), topic.getString("description")), topic.getString("reason"));
        String mentorNo = shortText(firstNonBlank(topic.getString("mentorNo"), text(mentor, "number")), 50);
        String mentorName = shortText(firstNonBlank(firstNonBlank(topic.getString("mentorName"), topic.getString("recommendedAdvisor")), text(mentor, "name")), 50);
        String studentName = shortText(firstNonBlank(topic.getString("studentName"), ""), 50);
        String college = shortText(firstNonBlank(topic.getString("college"), ""), 50);
        String major = shortText(firstNonBlank(topic.getString("major"), ""), 50);

        DynamicObject project = B616DataHelper.newObject(B616FieldConstants.PROJECT_APPLY);
        String projectNo = B616DataHelper.newBillNo("PRJ");
        project.set(B616FieldConstants.BILLNO, projectNo);
        project.set(B616FieldConstants.PROJECT_NO, projectNo);
        project.set(B616FieldConstants.PROJECT_NAME, title);
        project.set(B616FieldConstants.PROJECT_STUDENT_NO, shortText(studentNo, 50));
        project.set(B616FieldConstants.PROJECT_STUDENT_NAME, studentName);
        project.set(B616FieldConstants.PROJECT_COLLEGE, college);
        project.set(B616FieldConstants.PROJECT_MAJOR, major);
        project.set(B616FieldConstants.PROJECT_MENTOR_NO, mentorNo);
        project.set(B616FieldConstants.PROJECT_MENTOR_NAME, mentorName);
        project.set(B616FieldConstants.PROJECT_BIZ_STATUS, STATUS_OPTIMIZING);
        project.set(B616FieldConstants.PROJECT_STAGE, STAGE_APPLY);
        project.set(B616FieldConstants.PROJECT_NEXT_ACTION, ACTION_GENERATE_BP_TEXT);
        project.set(B616FieldConstants.PROJECT_STATUS_TIME, B616DataHelper.now());
        project.set(B616FieldConstants.PROJECT_STATUS_SOURCE, "topic_recommendation");
        project.set(B616FieldConstants.PROJECT_STATUS_REASON_SHORT, JOIN_REASON);
        project.set(B616FieldConstants.PROJECT_ORIGINAL_IDEA, description);
        project.set(B616FieldConstants.PROJECT_AI_SCHEME, description);
        project.set(B616FieldConstants.PROJECT_CURRENT_DIRECTION, title);
        B616DataHelper.save(B616FieldConstants.PROJECT_APPLY, project);

        updateProfileFocus(studentNo, projectNo, title);
        todoService.createTodo(studentNo, projectNo, B616StatusConstants.ACTION_OPTIMIZE_BP, TODO_TITLE,
                TODO_CONTENT, TODO_TYPE, TODO_PRIORITY, projectNo, "topic_recommendation");

        ServiceResult status = projectStatusService.refreshProjectStatus(studentNo, projectNo, "joinProject",
                "topic_recommendation", projectNo);
        return ServiceResult.ok(JOIN_OK)
                .put("projectNo", projectNo)
                .put("status", status.getData());
    }

    private long getPromptFid(String billNo) {
        DynamicObject prompt = BusinessDataServiceHelper.loadSingle("gai_prompt",
                "number,id",
                new QFilter[] { new QFilter("number", QCP.equals, billNo) });
        if (prompt == null) {
            throw new IllegalStateException("AI prompt not found: " + billNo);
        }
        return prompt.getLong("id");
    }

    private String extractPromptText(JSONObject resultJson) {
        JSONObject data = resultJson.getJSONObject("data");
        if (data == null) {
            data = resultJson;
        }
        String value = firstNonBlank(data.getString("llmValue"), data.getString("result"));
        value = firstNonBlank(value, data.getString("output"));
        value = firstNonBlank(value, data.getString("text"));
        value = firstNonBlank(value, data.getString("recommendations"));
        return B616DataHelper.blank(value) ? data.toJSONString() : value;
    }

    private JSONArray toTopics(String raw) {
        JSONObject object = parseJsonObject(raw);
        JSONArray recommendations = object.getJSONArray("recommendations");
        if (recommendations == null) {
            recommendations = object.getJSONArray("topics");
        }
        if (recommendations == null) {
            recommendations = new JSONArray();
        }
        JSONArray topics = new JSONArray();
        for (int i = 0; i < recommendations.size() && i < 6; i++) {
            JSONObject source = recommendations.getJSONObject(i);
            if (source != null) {
                topics.add(toTopic(source, i));
            }
        }
        return topics;
    }

    private JSONObject parseJsonObject(String raw) {
        String json = raw == null ? "" : raw.trim();
        if (json.startsWith("```")) {
            json = json.replaceFirst("^```[a-zA-Z]*\\s*", "").replaceFirst("\\s*```$", "").trim();
        }
        int start = json.indexOf('{');
        int end = json.lastIndexOf('}');
        if (start >= 0 && end > start) {
            json = json.substring(start, end + 1);
        }
        if (B616DataHelper.blank(json)) {
            return new JSONObject();
        }
        return JSON.parseObject(json);
    }

    private JSONObject toTopic(JSONObject source, int index) {
        String title = firstNonBlank(firstNonBlank(source.getString("projectTitle"), source.getString("title")), DEFAULT_TOPIC);
        String reason = firstNonBlank(source.getString("reason"), source.getString("desc"));
        String advisor = firstNonBlank(firstNonBlank(source.getString("recommendedAdvisor"), source.getString("mentorName")), "待匹配导师");
        String nextSteps = firstNonBlank(source.getString("nextSteps"), "完善项目需求，联系导师确认研究边界");
        int score = source.getIntValue("matchScore");
        if (score <= 0) {
            score = source.getIntValue("match");
        }
        if (score <= 0) {
            score = Math.max(80, 92 - index * 3);
        }

        JSONObject topic = new JSONObject();
        topic.put("title", title);
        topic.put("projectTitle", title);
        topic.put("desc", reason);
        topic.put("description", reason);
        topic.put("match", score);
        topic.put("matchScore", score);
        topic.put("difficulty", firstNonBlank(source.getString("difficulty"), "中等"));
        topic.put("period", firstNonBlank(source.getString("period"), "4-8个月"));
        topic.put("reason", reason);
        topic.put("reasons", oneItemArray(reason));
        topic.put("nextSteps", oneItemArray(nextSteps));
        topic.put("recommendedAdvisor", advisor);
        JSONObject mentor = new JSONObject();
        mentor.put("name", advisor);
        mentor.put("label", firstNonBlank(source.getString("advisorTitle"), "推荐导师"));
        mentor.put("school", firstNonBlank(source.getString("advisorCollege"), "导师库匹配"));
        mentor.put("match", score);
        mentor.put("avatarUrl", "");
        topic.put("mentor", mentor);
        topic.put("tags", defaultTags(title));
        return topic;
    }

    private JSONArray defaultTags(String title) {
        JSONArray tags = new JSONArray();
        JSONObject tag = new JSONObject();
        tag.put("name", title.indexOf("AI") >= 0 || title.indexOf("智能") >= 0 ? "人工智能" : "创新项目");
        tag.put("color", "blue");
        tags.add(tag);
        return tags;
    }

    private JSONArray oneItemArray(String value) {
        JSONArray array = new JSONArray();
        array.add(value);
        return array;
    }

    private DynamicObject findProfile(String studentNo) {
        return B616DataHelper.first(B616FieldConstants.STUDENT_PROFILE,
                "id,billno,number,name,b616_textfield,b616_textfield1,b616_textfield2,b616_textfield6,b616_textfield7,b616_textareafield4,b616_textareafield5",
                new QFilter[] { B616DataHelper.eq(B616FieldConstants.PROFILE_STUDENT_NO, studentNo) }, null);
    }

    private String projectHistory(String studentNo) {
        DynamicObject[] projects = B616DataHelper.list(B616FieldConstants.PROJECT_APPLY,
                "id,billno,b616_textfield,b616_textfield1,b616_textareafield2,b616_textareafield3,b616_textareafield12,createtime",
                new QFilter[] { B616DataHelper.eq(B616FieldConstants.PROJECT_STUDENT_NO, studentNo) },
                B616FieldConstants.CREATE_TIME + " desc", 5);
        if (projects == null || projects.length == 0) {
            return "暂无已加入项目";
        }
        StringBuilder builder = new StringBuilder();
        for (int i = 0; i < projects.length; i++) {
            if (i > 0) {
                builder.append("；");
            }
            builder.append(B616DataHelper.text(projects[i], B616FieldConstants.PROJECT_NAME));
            String direction = B616DataHelper.text(projects[i], B616FieldConstants.PROJECT_CURRENT_DIRECTION);
            if (!B616DataHelper.blank(direction)) {
                builder.append("：").append(direction);
            }
        }
        return builder.toString();
    }

    private void updateProfileFocus(String studentNo, String projectNo, String direction) {
        DynamicObject profile = B616DataHelper.first(B616FieldConstants.STUDENT_PROFILE,
                "id,billno,number,name,b616_textfield6,b616_textfield7,b616_textareafield5",
                new kd.bos.orm.query.QFilter[] { B616DataHelper.eq(B616FieldConstants.PROFILE_STUDENT_NO, studentNo) },
                null);
        if (profile == null) {
            return;
        }
        profile.set(B616FieldConstants.PROFILE_CURRENT_PROJECT_NO, shortText(projectNo, 50));
        profile.set(B616FieldConstants.PROFILE_DIRECTION_TIME, B616DataHelper.now());
        profile.set(B616FieldConstants.PROFILE_CURRENT_DIRECTION, direction);
        B616DataHelper.save(B616FieldConstants.STUDENT_PROFILE, profile);
    }

    private String firstNonBlank(String value, String fallback) {
        return value != null && value.trim().length() > 0 ? value : fallback;
    }

    private String text(JSONObject object, String key) {
        return object == null ? "" : firstNonBlank(object.getString(key), "");
    }

    private String shortText(String value, int length) {
        return B616DataHelper.left(firstNonBlank(value, ""), length);
    }
}