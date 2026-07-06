package b616.cq306.cluod01.app01.service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;

import b616.cq306.cluod01.app01.constant.B616FieldConstants;
import b616.cq306.cluod01.app01.constant.B616StatusConstants;
import b616.cq306.cluod01.app01.dto.ServiceResult;
import kd.ai.sdk.SDKClient;
import kd.ai.sdk.config.SDKConfig;
import kd.ai.sdk.model.agent.RunAgentRequest;
import kd.ai.sdk.model.assistant.ConversationMessage;
import kd.ai.sdk.model.assistant.ConversationRequest;
import kd.ai.sdk.model.assistant.SkillTypeEnum;
import kd.bos.dataentity.entity.DynamicObject;
import kd.bos.orm.query.QCP;
import kd.bos.orm.query.QFilter;
import kd.bos.servicehelper.BusinessDataServiceHelper;
import kd.bos.servicehelper.DispatchServiceHelper;

public class ProjectRecommendationService {

    private static final String TOPIC_RECOMMEND_PROMPT_NUMBER = "prompt-2607038395D6E7";
    private static final String[] TOPIC_KNOWLEDGE_ENTITIES = new String[] {
            "b616_xt",
            "xt",
            "b616_topic_knowledge",
            "b616_topic_library",
            "b616_topic_kb",
            "b616_camp_topic_knowledge",
            "b616_camp_topic_library",
            "b616_project_topic",
            "b616_topic_bank"
    };
    private static final String[] TOPIC_KNOWLEDGE_FIELDS = new String[] {
            "billno", "number", "name",
            "b616_textfield", "b616_textfield1", "b616_textfield2", "b616_textfield3", "b616_textfield4",
            "b616_textfield5", "b616_textfield6", "b616_textfield7", "b616_textfield8", "b616_textfield9",
            "b616_textareafield", "b616_textareafield1", "b616_textareafield2", "b616_textareafield3",
            "b616_integerfield", "createtime"
    };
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
        return recommendTopics(studentNo, userNeed, null, 0);
    }

    public ServiceResult recommendTopics(String studentNo, String userNeed, JSONArray excludeTitles, int batchNo) {
        studentNo = projectStatusService.normalizeStudentNo(studentNo);
        DynamicObject profile = findProfile(studentNo);
        String skills = B616DataHelper.text(profile, B616FieldConstants.PROFILE_SKILLS, "Java,AI应用,项目实践");
        String profileDirection = B616DataHelper.text(profile, B616FieldConstants.PROFILE_CURRENT_DIRECTION, "人工智能,创新创业");
        String interests = firstNonBlank(userNeed, profileDirection);
        String knowledgeNeed = joinNeed(skills, profileDirection, userNeed);
        String projectHistory = projectHistory(studentNo);
        JSONArray knowledgeTopics = loadKnowledgeTopics(knowledgeNeed, excludeTitles, batchNo);
        if (!knowledgeTopics.isEmpty()) {
            return ServiceResult.ok("Topic recommendations loaded from knowledge base.")
                    .put("studentNo", studentNo)
                    .put("need", userNeed)
                    .put("batchNo", batchNo)
                    .put("topics", knowledgeTopics)
                    .put("recommendations", knowledgeTopics)
                    .put("dataSource", "topic_knowledge_base");
        }

        try {
            Map<String, String> vars = new HashMap<String, String>();
            vars.put("skills", skills);
            vars.put("interests", interests);
           // vars.put("projectHistory", projectHistory);
            vars.put("studentNo", studentNo);

            Object[] params = new Object[] {
                    getPromptFid(TOPIC_RECOMMEND_PROMPT_NUMBER),
                    "",
                    vars
            };
//            Map<String, Object> promptResult = DispatchServiceHelper.invokeBizService(
//                    "ai", "gai", "GaiPromptService", "syncCall", params);
//            JSONObject resultJson = promptResult == null ? new JSONObject() : new JSONObject(promptResult);
//
                SDKConfig config = SDKConfig.builder()
                        .debug(true)         // 启用调试模式
                        .build();

                SDKClient client = new SDKClient(config);
                // 创建智能体执行请求
                RunAgentRequest request = RunAgentRequest.builder()
                        .agentNumber("agent-3CBA638F")
                        .query(vars.toString())
                        .build();
                StringBuilder messageContent = new StringBuilder();
                // 执行智能体（流式响应）
                client.getAgentService().runAgent(request).forEach(
                        message -> {
                            // 消息处理回调(**共23种消息**)，以下只是其中的部分消息
                            if (message.isChat()) {
                                messageContent.append(message.getChatData().getMessage());
                            } else if (message.isStreamStart()) {
                                System.err.println("流式消息: " + message.getStreamStartData());
                            } else if (message.isStreamDone()) {
                                System.err.println("流式消息结束: " + message.getStreamDoneData());
                            } else if (message.isError()) {
                                System.err.println("智能体错误: " + message.getErrorData().getDesc());
                            }
                        });

                String msg = messageContent.toString().replace("```json", "").replace("```", "");
                JSONObject resultJson = msg == null ? new JSONObject() : JSONObject.parseObject(msg);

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

        DynamicObject profile = findProfile(studentNo);
        JSONObject mentor = topic.getJSONObject("mentor");
        String title = shortText(firstNonBlank(firstNonBlank(topic.getString("title"), topic.getString("projectTitle")), DEFAULT_TOPIC), 50);
        String description = firstNonBlank(firstNonBlank(topic.getString("desc"), topic.getString("description")), topic.getString("reason"));
        String mentorNo = shortText(firstNonBlank(topic.getString("mentorNo"), text(mentor, "number")), 50);
        String mentorName = shortText(firstNonBlank(firstNonBlank(topic.getString("mentorName"), topic.getString("recommendedAdvisor")), text(mentor, "name")), 50);
        String studentName = shortText(firstNonBlank(topic.getString("studentName"), B616DataHelper.text(profile, B616FieldConstants.PROFILE_STUDENT_NAME)), 50);
        String college = shortText(firstNonBlank(firstNonBlank(topic.getString("college"), topic.getString("school")), B616DataHelper.text(profile, B616FieldConstants.PROFILE_COLLEGE)), 50);
        String major = shortText(firstNonBlank(topic.getString("major"), B616DataHelper.text(profile, B616FieldConstants.PROFILE_MAJOR)), 50);
        String skillDirection = firstNonBlank(topic.getString("skillDirection"), B616DataHelper.text(profile, B616FieldConstants.PROFILE_SKILLS));
        String profileDirection = B616DataHelper.text(profile, B616FieldConstants.PROFILE_CURRENT_DIRECTION);
        String projectExperience = firstNonBlank(topic.getString("experience"), profileDirection);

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
        project.set(B616FieldConstants.PROJECT_SKILL_DIRECTION, skillDirection);
        project.set(B616FieldConstants.PROJECT_EXPERIENCE, projectExperience);
        project.set(B616FieldConstants.PROJECT_ORIGINAL_IDEA, description);
        project.set(B616FieldConstants.PROJECT_AI_SCHEME, description);
        project.set(B616FieldConstants.PROJECT_CURRENT_DIRECTION, firstNonBlank(profileDirection, title));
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

    private JSONArray loadKnowledgeTopics(String need, JSONArray excludeTitles, int batchNo) {
        List<JSONObject> candidates = new ArrayList<JSONObject>();
        for (int i = 0; i < TOPIC_KNOWLEDGE_ENTITIES.length && candidates.isEmpty(); i++) {
            DynamicObject[] rows = loadKnowledgeRows(TOPIC_KNOWLEDGE_ENTITIES[i]);
            if (rows == null || rows.length == 0) {
                continue;
            }
            for (int j = 0; j < rows.length; j++) {
                JSONObject topic = toKnowledgeTopic(rows[j], j, need);
                if (topic != null) {
                    topic.put("knowledgeEntity", TOPIC_KNOWLEDGE_ENTITIES[i]);
                    candidates.add(topic);
                }
            }
        }
        java.util.Collections.sort(candidates, new java.util.Comparator<JSONObject>() {
            public int compare(JSONObject left, JSONObject right) {
                return right.getIntValue("matchScore") - left.getIntValue("matchScore");
            }
        });
        List<JSONObject> filtered = new ArrayList<JSONObject>();
        for (int i = 0; i < candidates.size(); i++) {
            JSONObject topic = candidates.get(i);
            if (!containsTitle(excludeTitles, topic.getString("title"))) {
                filtered.add(topic);
            }
        }
        if (filtered.isEmpty()) {
            filtered = candidates;
        }
        rotate(filtered, batchNo);
        JSONArray topics = new JSONArray();
        for (int i = 0; i < filtered.size() && topics.size() < 6; i++) {
            topics.add(filtered.get(i));
        }
        return topics;
    }

    private boolean containsTitle(JSONArray titles, String title) {
        if (titles == null || B616DataHelper.blank(title)) {
            return false;
        }
        for (int i = 0; i < titles.size(); i++) {
            String value = titles.getString(i);
            if (!B616DataHelper.blank(value) && title.trim().equalsIgnoreCase(value.trim())) {
                return true;
            }
        }
        return false;
    }

    private void rotate(List<JSONObject> topics, int batchNo) {
        if (topics == null || topics.size() <= 1 || batchNo <= 1) {
            return;
        }
        java.util.Collections.rotate(topics, -((batchNo - 1) % topics.size()));
    }

    private DynamicObject[] loadKnowledgeRows(String entity) {
        try {
            DynamicObject[] probe = B616DataHelper.list(entity, "id", null, null, 1);
            if (probe == null || probe.length == 0) {
                return probe;
            }
        } catch (Throwable ex) {
            return null;
        }

        List<String> fields = new ArrayList<String>();
        fields.add("id");
        for (int i = 0; i < TOPIC_KNOWLEDGE_FIELDS.length; i++) {
            String field = TOPIC_KNOWLEDGE_FIELDS[i];
            try {
                B616DataHelper.list(entity, "id," + field, null, null, 1);
                fields.add(field);
            } catch (Throwable ignore) {
                // Field does not exist on this deployed knowledge entity; skip it.
            }
        }
        return B616DataHelper.list(entity, join(fields), null, null, 20);
    }

    private String join(List<String> values) {
        StringBuilder builder = new StringBuilder();
        for (int i = 0; i < values.size(); i++) {
            if (i > 0) {
                builder.append(",");
            }
            builder.append(values.get(i));
        }
        return builder.toString();
    }
    private JSONObject toKnowledgeTopic(DynamicObject row, int index, String need) {
        if (row == null) {
            return null;
        }
        String title = firstNonBlank(firstNonBlank(B616DataHelper.text(row, "name"),
                B616DataHelper.text(row, "b616_textfield")), B616DataHelper.text(row, "b616_textfield1"));
        if (B616DataHelper.blank(title)) {
            title = firstNonBlank(B616DataHelper.text(row, "billno"), DEFAULT_TOPIC);
        }
        String desc = firstNonBlank(firstNonBlank(B616DataHelper.text(row, "b616_textareafield"),
                B616DataHelper.text(row, "b616_textareafield1")), B616DataHelper.text(row, "b616_textfield2"));
        if (B616DataHelper.blank(desc)) {
            desc = "Knowledge base topic: " + title;
        }
        String tagsText = firstNonBlank(B616DataHelper.text(row, "b616_textfield3"), B616DataHelper.text(row, "b616_textfield4"));
        String mentorName = firstNonBlank(B616DataHelper.text(row, "b616_textfield5"), B616DataHelper.text(row, "b616_textfield6"));
        String mentorLabel = firstNonBlank(B616DataHelper.text(row, "b616_textfield7"), "Knowledge base advisor");
        String school = firstNonBlank(B616DataHelper.text(row, "b616_textfield8"), "");
        String difficulty = firstNonBlank(B616DataHelper.text(row, "b616_textfield9"), "中等");
        String period = firstNonBlank(B616DataHelper.text(row, "b616_textareafield2"), "4-8个月");
        int score = B616DataHelper.number(row, "b616_integerfield");
        if (score <= 0) {
            score = matchScore(title + " " + desc + " " + tagsText, need, index);
        }

        JSONObject topic = new JSONObject();
        topic.put("title", title);
        topic.put("projectTitle", title);
        topic.put("desc", desc);
        topic.put("description", desc);
        topic.put("match", score);
        topic.put("matchScore", score);
        topic.put("difficulty", difficulty);
        topic.put("period", period);
        topic.put("reason", "来自选题知识库，已按学生画像和当前需求进行匹配。");
        topic.put("reasons", knowledgeReasons(title, need));
        topic.put("nextSteps", oneItemArray("完善项目边界、确认导师方向，并补充申报所需材料。"));
        topic.put("recommendedAdvisor", firstNonBlank(mentorName, "待匹配导师"));
        topic.put("knowledgeNo", firstNonBlank(B616DataHelper.text(row, "number"), B616DataHelper.text(row, "billno")));

        JSONObject mentor = new JSONObject();
        mentor.put("name", firstNonBlank(mentorName, "待匹配导师"));
        mentor.put("label", mentorLabel);
        mentor.put("school", school);
        mentor.put("match", score);
        mentor.put("avatarUrl", "");
        topic.put("mentor", mentor);
        topic.put("tags", knowledgeTags(tagsText, title));
        return topic;
    }

    private int matchScore(String source, String need, int index) {
        int score = 82 - index;
        String haystack = source == null ? "" : source.toLowerCase();
        String[] words = splitWords(need);
        for (int i = 0; i < words.length; i++) {
            String word = words[i].toLowerCase();
            if (haystack.indexOf(word) >= 0) {
                score += word.length() > 3 ? 6 : 3;
            }
        }
        if (score > 98) {
            return 98;
        }
        return score < 80 ? 80 : score;
    }

    private JSONArray knowledgeReasons(String title, String need) {
        JSONArray reasons = new JSONArray();
        reasons.add("来源于真实选题知识库记录：" + title);
        if (!B616DataHelper.blank(need)) {
            reasons.add("结合当前需求进行关键词匹配：" + B616DataHelper.left(need, 40));
        }
        reasons.add("可直接加入项目并进入后续BP生成流程");
        return reasons;
    }

    private JSONArray knowledgeTags(String tagsText, String title) {
        JSONArray tags = new JSONArray();
        String[] words = splitWords(firstNonBlank(tagsText, title));
        for (int i = 0; i < words.length && tags.size() < 3; i++) {
            JSONObject tag = new JSONObject();
            tag.put("name", words[i]);
            tag.put("color", i == 0 ? "blue" : (i == 1 ? "purple" : "green"));
            tags.add(tag);
        }
        if (tags.isEmpty()) {
            return defaultTags(title);
        }
        return tags;
    }

    private String joinNeed(String skills, String profileDirection, String userNeed) {
        StringBuilder builder = new StringBuilder();
        if (!B616DataHelper.blank(skills)) {
            builder.append(skills);
        }
        if (!B616DataHelper.blank(profileDirection)) {
            if (builder.length() > 0) {
                builder.append(" ");
            }
            builder.append(profileDirection);
        }
        if (!B616DataHelper.blank(userNeed)) {
            if (builder.length() > 0) {
                builder.append(" ");
            }
            builder.append(userNeed);
        }
        return builder.toString();
    }

    private String[] splitWords(String value) {
        if (B616DataHelper.blank(value)) {
            return new String[0];
        }
        String normalized = value
                .replace("知识库检索需求", " ")
                .replace("请优先从选题知识库中匹配包含该方向、行业、技术或场景的项目案例，并结合我的学生画像推荐", " ")
                .replace("User requirement", " ")
                .replace("我想做", " ")
                .replace("我想要", " ")
                .replace("想做", " ")
                .replace("相关的项目", " ")
                .replace("相关项目", " ")
                .replace("相关", " ")
                .replace("项目", " ")
                .replace("方向", " ")
                .replace("需求", " ")
                .replace("：", " ")
                .replace(":", " ")
                .replace('，', ' ')
                .replace('、', ' ')
                .replace('；', ' ')
                .replace(';', ' ')
                .replace('。', ' ');
        normalized = normalized.trim();
        if (B616DataHelper.blank(normalized)) {
            return new String[0];
        }
        return normalized.split("\\s+");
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
        JSONArray recommendations = null;
        if(raw.startsWith("{") && raw.endsWith("}")) {
            JSONObject object = parseJsonObject(raw);
            recommendations = object.getJSONArray("recommendations");
            if (recommendations == null) {
                recommendations = object.getJSONArray("topics");
            }
        }else if(raw.startsWith("[") && raw.endsWith("]")) {
             recommendations = JSONObject.parseArray(raw);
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
        JSONObject sourceMentor = source.getJSONObject("mentor");
        String title = firstNonBlank(firstNonBlank(source.getString("projectTitle"), source.getString("title")),
                firstNonBlank(source.getString("topicName"), DEFAULT_TOPIC));
        String reason = firstNonBlank(firstNonBlank(source.getString("reason"), source.getString("desc")),
                firstNonBlank(firstNonBlank(source.getString("recommendReason"), source.getString("description")), source.getString("summary")));
        String advisor = firstNonBlank(firstNonBlank(source.getString("recommendedAdvisor"), source.getString("mentorName")),
                firstNonBlank(text(sourceMentor, "name"), "待匹配导师"));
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
        topic.put("reasons", arrayOrOne(source.getJSONArray("reasons"), reason));
        topic.put("nextSteps", arrayOrOne(source.getJSONArray("nextSteps"), nextSteps));
        topic.put("recommendedAdvisor", advisor);
        JSONObject mentor = new JSONObject();
        mentor.put("name", advisor);
        mentor.put("label", firstNonBlank(firstNonBlank(source.getString("advisorTitle"), text(sourceMentor, "label")), "推荐导师"));
        mentor.put("school", firstNonBlank(firstNonBlank(source.getString("advisorCollege"), text(sourceMentor, "school")), "导师库匹配"));
        mentor.put("match", score);
        mentor.put("avatarUrl", text(sourceMentor, "avatarUrl"));
        topic.put("mentor", mentor);
        topic.put("tags", tagsOrDefault(source, title));
        return topic;
    }

    private JSONArray arrayOrOne(JSONArray source, String fallback) {
        JSONArray array = new JSONArray();
        if (source != null) {
            for (int i = 0; i < source.size(); i++) {
                String value = source.getString(i);
                if (!B616DataHelper.blank(value)) {
                    array.add(value);
                }
            }
        }
        if (array.isEmpty()) {
            array.add(fallback);
        }
        return array;
    }

    private JSONArray tagsOrDefault(JSONObject source, String title) {
        JSONArray sourceTags = source.getJSONArray("tags");
        if (sourceTags != null && !sourceTags.isEmpty()) {
            return sourceTags;
        }
        String topicType = source.getString("topicType");
        if (!B616DataHelper.blank(topicType)) {
            JSONArray tags = new JSONArray();
            JSONObject tag = new JSONObject();
            tag.put("name", topicType);
            tag.put("color", "blue");
            tags.add(tag);
            return tags;
        }
        return defaultTags(title);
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
