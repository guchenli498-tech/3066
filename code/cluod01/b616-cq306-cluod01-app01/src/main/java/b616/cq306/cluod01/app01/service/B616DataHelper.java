package b616.cq306.cluod01.app01.service;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.Map;
import java.lang.reflect.Method;

import kd.bos.dataentity.OperateOption;
import kd.bos.dataentity.entity.DynamicObject;
import kd.bos.entity.operate.result.OperationResult;
import kd.bos.orm.query.QCP;
import kd.bos.orm.query.QFilter;
import kd.bos.servicehelper.BusinessDataServiceHelper;
import kd.bos.servicehelper.operation.OperationServiceHelper;

final class B616DataHelper {

    private static final SimpleDateFormat DATETIME = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss");
    private static final SimpleDateFormat BILLNO = new SimpleDateFormat("yyyyMMddHHmmssSSS");

    private B616DataHelper() {
    }

    static String now() {
        return DATETIME.format(new Date());
    }

    static String newBillNo(String prefix) {
        return prefix + BILLNO.format(new Date());
    }

    static String text(DynamicObject object, String field) {
        return text(object, field, "");
    }

    static String text(DynamicObject object, String field, String defaultValue) {
        if (object == null || field == null) {
            return defaultValue;
        }
        try {
            Object value = object.get(field);
            if (value == null) {
                return defaultValue;
            }
            String text = value.toString();
            return text.trim().length() == 0 ? defaultValue : text;
        } catch (Exception ex) {
            return defaultValue;
        }
    }

    static int number(DynamicObject object, String field) {
        if (object == null || field == null) {
            return 0;
        }
        try {
            Object value = object.get(field);
            if (value instanceof Number) {
                return ((Number) value).intValue();
            }
            if (value != null && value.toString().trim().length() > 0) {
                return Integer.parseInt(value.toString().trim());
            }
        } catch (Exception ex) {
            return 0;
        }
        return 0;
    }

    static boolean blank(String value) {
        return value == null || value.trim().length() == 0;
    }

    static String left(String value, int length) {
        if (value == null) {
            return "";
        }
        return value.length() <= length ? value : value.substring(0, length);
    }

    static QFilter eq(String field, String value) {
        return new QFilter(field, QCP.equals, value);
    }

    static DynamicObject first(String entity, String select, QFilter[] filters, String orderBy) {
        DynamicObject[] objects = BusinessDataServiceHelper.load(entity, select, filters, orderBy, 1);
        return objects == null || objects.length == 0 ? null : objects[0];
    }

    static DynamicObject[] list(String entity, String select, QFilter[] filters, String orderBy, int limit) {
        return BusinessDataServiceHelper.load(entity, select, filters, orderBy, limit);
    }

    static DynamicObject newObject(String entity) {
        return BusinessDataServiceHelper.newDynamicObject(entity);
    }

    static boolean save(String entity, DynamicObject object) {
        OperationResult result = OperationServiceHelper.executeOperate("save", entity,
                new DynamicObject[] { object }, OperateOption.create());
        return result == null || result.isSuccess();
    }

    static DeleteResult deleteWithDetail(String entity, DynamicObject object) {
        OperationResult result = OperationServiceHelper.executeOperate("delete", entity,
                new DynamicObject[] { object }, OperateOption.create());
        boolean success = result == null || result.isSuccess();
        return new DeleteResult(success, operationDetail(result));
    }

    static boolean delete(String entity, DynamicObject object) {
        return deleteWithDetail(entity, object).success;
    }

    private static String operationDetail(OperationResult result) {
        if (result == null) {
            return "";
        }
        StringBuilder detail = new StringBuilder();
        appendInvoke(detail, result, "getMessage");
        appendInvoke(detail, result, "getMessageInfo");
        appendInvoke(detail, result, "getErrMsg");
        appendInvoke(detail, result, "getValidateResult");
        appendInvoke(detail, result, "getAllErrorOrValidateInfo");
        appendInvoke(detail, result, "getErrorOrValidateInfo");
        appendInvoke(detail, result, "getSuccessPkIds");
        appendInvoke(detail, result, "getFailPkIds");
        if (detail.length() == 0) {
            detail.append(result.toString());
        }
        return detail.toString();
    }

    private static void appendInvoke(StringBuilder detail, Object target, String methodName) {
        try {
            Method method = target.getClass().getMethod(methodName);
            Object value = method.invoke(target);
            appendDetail(detail, methodName, value);
        } catch (Exception ex) {
            // Different Cosmic versions expose different OperationResult accessors.
        }
    }

    private static void appendDetail(StringBuilder detail, String name, Object value) {
        if (value == null) {
            return;
        }
        String text = String.valueOf(value).trim();
        if (text.length() == 0 || "[]".equals(text) || "{}".equals(text)) {
            return;
        }
        if (detail.length() > 0) {
            detail.append(" | ");
        }
        detail.append(name).append(": ").append(text);
    }

    static final class DeleteResult {
        final boolean success;
        final String detail;

        DeleteResult(boolean success, String detail) {
            this.success = success;
            this.detail = detail == null ? "" : detail;
        }
    }

    static Map<String, Object> baseMap(DynamicObject object) {
        Map<String, Object> map = new LinkedHashMap<String, Object>();
        if (object == null) {
            return map;
        }
        map.put("id", text(object, "id"));
        map.put("billno", text(object, "billno"));
        return map;
    }
}
