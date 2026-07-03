package b616.cq306.cluod01.app01.service;

import java.util.ArrayList;
import java.util.List;

import b616.cq306.cluod01.app01.constant.B616FieldConstants;
import b616.cq306.cluod01.app01.constant.B616StatusConstants;
import b616.cq306.cluod01.app01.dto.ServiceResult;
import kd.bos.dataentity.entity.DynamicObject;
import kd.bos.orm.query.QFilter;

public class TodoService {

    public ServiceResult createTodo(String studentNo, String projectNo, String actionCode, String title,
            String content, String type, String priority, String relatedBillNo, String source) {
        if (B616DataHelper.blank(studentNo) || B616DataHelper.blank(projectNo)
                || B616DataHelper.blank(actionCode)) {
            return ServiceResult.fail("创建待办失败：学生、项目或动作码为空");
        }

        DynamicObject openTodo = findOpenTodoByAction(studentNo, projectNo, actionCode);
        if (openTodo != null) {
            return ServiceResult.ok("待办已存在").put("todo", openTodo);
        }

        DynamicObject todo = B616DataHelper.newObject(B616FieldConstants.STUDENT_TODO);
        todo.set(B616FieldConstants.BILLNO, B616DataHelper.newBillNo("TD"));
        todo.set(B616FieldConstants.TODO_STUDENT_NO, studentNo);
        todo.set(B616FieldConstants.TODO_PROJECT_NO, projectNo);
        todo.set(B616FieldConstants.TODO_TITLE, title);
        todo.set(B616FieldConstants.TODO_TYPE, type);
        todo.set(B616FieldConstants.TODO_STATUS, B616StatusConstants.TODO_PENDING);
        todo.set(B616FieldConstants.TODO_PRIORITY, B616DataHelper.blank(priority) ? "普通" : priority);
        todo.set(B616FieldConstants.TODO_RELATED_BILLNO, relatedBillNo);
        todo.set(B616FieldConstants.TODO_CREATE_TIME, B616DataHelper.now());
        todo.set(B616FieldConstants.TODO_SOURCE, source);
        todo.set(B616FieldConstants.TODO_AUTO_FLAG, B616StatusConstants.YES);
        todo.set(B616FieldConstants.TODO_ACTION_CODE, actionCode);
        todo.set(B616FieldConstants.TODO_CONTENT, content);

        B616DataHelper.save(B616FieldConstants.STUDENT_TODO, todo);
        return ServiceResult.ok("待办已创建").put("todo", todo);
    }

    public ServiceResult closeTodo(String todoNo, String result) {
        if (B616DataHelper.blank(todoNo)) {
            return ServiceResult.fail("关闭待办失败：待办编号为空");
        }
        DynamicObject todo = B616DataHelper.first(B616FieldConstants.STUDENT_TODO, selectTodo(),
                new QFilter[] { B616DataHelper.eq(B616FieldConstants.BILLNO, todoNo) }, null);
        if (todo == null) {
            return ServiceResult.fail("关闭待办失败：未找到待办 " + todoNo);
        }
        closeTodoObject(todo, result);
        return ServiceResult.ok("待办已关闭");
    }

    public DynamicObject findOpenTodoByAction(String studentNo, String projectNo, String actionCode) {
        if (B616DataHelper.blank(studentNo) || B616DataHelper.blank(projectNo)
                || B616DataHelper.blank(actionCode)) {
            return null;
        }
        QFilter[] filters = new QFilter[] {
                B616DataHelper.eq(B616FieldConstants.TODO_STUDENT_NO, studentNo),
                B616DataHelper.eq(B616FieldConstants.TODO_PROJECT_NO, projectNo),
                B616DataHelper.eq(B616FieldConstants.TODO_ACTION_CODE, actionCode),
                B616DataHelper.eq(B616FieldConstants.TODO_STATUS, B616StatusConstants.TODO_PENDING) };
        return B616DataHelper.first(B616FieldConstants.STUDENT_TODO, selectTodo(), filters,
                B616FieldConstants.CREATE_TIME + " desc");
    }

    public ServiceResult closeStaleTodos(String studentNo, String projectNo, String keepActionCode) {
        List<String> closed = new ArrayList<String>();
        DynamicObject[] todos = B616DataHelper.list(B616FieldConstants.STUDENT_TODO, selectTodo(),
                new QFilter[] {
                        B616DataHelper.eq(B616FieldConstants.TODO_STUDENT_NO, studentNo),
                        B616DataHelper.eq(B616FieldConstants.TODO_PROJECT_NO, projectNo),
                        B616DataHelper.eq(B616FieldConstants.TODO_STATUS, B616StatusConstants.TODO_PENDING) },
                B616FieldConstants.CREATE_TIME + " desc", 200);
        if (todos != null) {
            for (int i = 0; i < todos.length; i++) {
                String actionCode = B616DataHelper.text(todos[i], B616FieldConstants.TODO_ACTION_CODE);
                if (!keepActionCode.equals(actionCode)) {
                    closeTodoObject(todos[i], "阶段已流转，自动关闭旧待办");
                    closed.add(B616DataHelper.text(todos[i], B616FieldConstants.BILLNO));
                }
            }
        }
        return ServiceResult.ok("旧阶段待办已关闭").put("closed", closed);
    }

    void closeTodoObject(DynamicObject todo, String result) {
        todo.set(B616FieldConstants.TODO_STATUS, B616StatusConstants.TODO_DONE);
        todo.set(B616FieldConstants.TODO_COMPLETE_TIME, B616DataHelper.now());
        todo.set(B616FieldConstants.TODO_RESULT, result);
        B616DataHelper.save(B616FieldConstants.STUDENT_TODO, todo);
    }

    static String selectTodo() {
        return "id,billno,b616_textfield,b616_textfield1,b616_textfield2,b616_textfield3,"
                + "b616_textfield4,b616_textfield5,b616_textfield6,b616_textfield7,"
                + "b616_textfield8,b616_textfield9,b616_textfield10,b616_textfield11,"
                + "b616_textfield12,b616_textfield13,b616_textareafield,createtime";
    }
}
