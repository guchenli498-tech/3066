package b616.cq306.cluod01.app01.service;

import java.util.ArrayList;
import java.util.List;

import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;

import b616.cq306.cluod01.app01.constant.B616FieldConstants;
import b616.cq306.cluod01.app01.dto.ServiceResult;
import kd.bos.dataentity.entity.DynamicObject;
import kd.bos.orm.query.QFilter;

public class StudentProfileService {

    public ServiceResult saveProfile(String studentNo, JSONObject profile) {
        studentNo = B616DataHelper.blank(studentNo) ? "S001" : studentNo;
        if (profile == null) {
            profile = new JSONObject();
        }

        DynamicObject object = findProfile(studentNo);
        boolean created = false;
        if (object == null) {
            object = B616DataHelper.newObject(B616FieldConstants.STUDENT_PROFILE);
            object.set(B616FieldConstants.BILLNO, B616DataHelper.newBillNo("SP"));
            object.set(B616FieldConstants.NUMBER, studentNo);
            created = true;
        }

        setIfPresent(object, B616FieldConstants.NAME, profile.getString("name"));
        setIfPresent(object, B616FieldConstants.PROFILE_COLLEGE, profile.getString("school"));
        setIfPresent(object, B616FieldConstants.PROFILE_MAJOR, profile.getString("major"));
        setIfPresent(object, B616FieldConstants.PROFILE_GRADE, profile.getString("grade"));
        setIfPresent(object, B616FieldConstants.PROFILE_CURRENT_DIRECTION, profile.getString("bio"));

        String skills = joinTags(profile.getJSONArray("tags"));
        if (!B616DataHelper.blank(skills)) {
            object.set(B616FieldConstants.PROFILE_SKILLS, skills);
        }
        object.set(B616FieldConstants.PROFILE_DIRECTION_TIME, B616DataHelper.now());

        boolean success = B616DataHelper.save(B616FieldConstants.STUDENT_PROFILE, object);
        if (!success) {
            return ServiceResult.fail("学生画像保存失败");
        }
        return ServiceResult.ok(created ? "学生画像已创建" : "学生画像已更新")
                .put("studentNo", studentNo)
                .put("profileBillno", B616DataHelper.text(object, B616FieldConstants.BILLNO));
    }

    public ServiceResult recordProfileFile(String studentNo, String fileName, long fileSize) {
        studentNo = B616DataHelper.blank(studentNo) ? "S001" : studentNo;
        DynamicObject object = findProfile(studentNo);
        if (object == null) {
            object = B616DataHelper.newObject(B616FieldConstants.STUDENT_PROFILE);
            object.set(B616FieldConstants.BILLNO, B616DataHelper.newBillNo("SP"));
            object.set(B616FieldConstants.NUMBER, studentNo);
        }

        String note = "已上传画像材料：" + safe(fileName) + "，大小：" + fileSize + " 字节，时间：" + B616DataHelper.now();
        object.set(B616FieldConstants.PROFILE_DIRECTION_TIME, B616DataHelper.now());
        String oldDirection = B616DataHelper.text(object, B616FieldConstants.PROFILE_CURRENT_DIRECTION);
        if (B616DataHelper.blank(oldDirection)) {
            object.set(B616FieldConstants.PROFILE_CURRENT_DIRECTION, note);
        }
        boolean success = B616DataHelper.save(B616FieldConstants.STUDENT_PROFILE, object);
        if (!success) {
            return ServiceResult.fail("画像材料上传记录保存失败");
        }
        return ServiceResult.ok("画像材料上传事件已记录，等待接入AI解析工作流")
                .put("studentNo", studentNo)
                .put("fileName", fileName);
    }

    private DynamicObject findProfile(String studentNo) {
        return B616DataHelper.first(B616FieldConstants.STUDENT_PROFILE,
                "id,billno,number,name,b616_textfield,b616_textfield1,b616_textfield2,b616_textfield6,b616_textfield7,b616_textareafield4,b616_textareafield5",
                new QFilter[] { B616DataHelper.eq(B616FieldConstants.PROFILE_STUDENT_NO, studentNo) }, null);
    }

    private void setIfPresent(DynamicObject object, String field, String value) {
        if (!B616DataHelper.blank(value)) {
            object.set(field, value);
        }
    }

    private String joinTags(JSONArray array) {
        if (array == null || array.isEmpty()) {
            return "";
        }
        List<String> tags = new ArrayList<String>();
        for (int i = 0; i < array.size(); i++) {
            String tag = array.getString(i);
            if (!B616DataHelper.blank(tag)) {
                tags.add(tag.trim());
            }
        }
        StringBuilder builder = new StringBuilder();
        for (int i = 0; i < tags.size(); i++) {
            if (i > 0) {
                builder.append(",");
            }
            builder.append(tags.get(i));
        }
        return builder.toString();
    }

    private String safe(String value) {
        return value == null ? "" : value;
    }
}
