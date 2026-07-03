package b616.cq306.cluod01.app01.service;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.Map;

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
