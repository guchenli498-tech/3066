# 智创星航自定义控件调用模板

## 1. 页面和控件标识

所有页面都是动态表单，且每个页面只有一个自定义控件。第一版按下面命名绑定：

| 页面 | 表单标识 | 自定义控件标识 |
| --- | --- | --- |
| 学生工作台（新） | `b616_studentaidashboard` | `b616-student-dashboard-ctrl` |
| BP生成 | `b616_bpgenerator` | `b616-bp-generator-ctrl` |
| 智创星航驾驶舱 | `b616_camp_dashboard` | `b616-camp-dashboard-ctrl` |
| 应用首页 | `b616_camp_innovate_apphome` | `b616-app-home-ctrl` |
| 导师反馈 | `b616_mentorfeedback` | `b616-mentor-feedback-ctrl` |
| 路演训练 | `b616_roadshow` | `b616-roadshow-ctrl` |
| 选题推荐 | `b616_topicrecommendation` | `b616-topic-recommendation-ctrl` |

这些动态表单统一绑定后端表单插件：

```text
b616.cq306.cluod01.app01.plugin.form.B616CustomControlFormPlugin
```

学生工作台也可以继续绑定：

```text
b616.cq306.cluod01.app01.plugin.form.DashboardPlugin
```

但推荐所有新页面统一绑定 `B616CustomControlFormPlugin`。

## 2. 后端给前端数据

后端插件会调用：

```java
control.setData(data)
```

前端自定义控件从 `props.data` 读取。第一版数据结构大致是：

```js
{
  reason: 'load',
  dashboard: {
    student_info: {},
    stats: {},
    latest_project: {},
    latest_bp: {},
    drill_progress: {},
    latest_feedback: {},
    latest_status_log: {},
    project_list: [],
    todo_list: [],
    open_todo_list: [],
    bp_record_list: [],
    drill_record_list: [],
    mentor_feedback_list: [],
    status_log_list: [],
    studentNo: 'S001',
    projectNo: 'PRJ...'
  }
}
```

所有列表项都会包含 `id` 和 `billno`。

## 3. 前端发事件给插件

自定义控件统一发送 `b616Event`，参数是 JSON 字符串。

标准写法如下：

```js
function sendB616Event(action, payload = {}) {
  const args = JSON.stringify({
    action,
    studentNo: payload.studentNo || 'S001',
    projectNo: payload.projectNo,
    ...payload,
  })

  // 事件名必须是 b616Event，后端插件从 CustomEventArgs.getEventArgs() 收 JSON。
  model.invoke('b616Event', args)
}
```

## 4. 打开其他页面

后端插件使用 `showForm + NewTabPage` 打开新页签，并传：

```text
studentNo
projectNo
sourceForm
actionCode
```

前端调用：

```js
sendB616Event('openPage', {
  target: 'roadshow',
  studentNo: 'S001',
  projectNo: currentProject.projectNo,
  actionCode: 'roadshow_train',
})
```

可用 `target`：

```text
dashboard
bp
campDashboard
appHome
feedback
roadshow
recommendation
```

## 5. 刷新当前页

```js
sendB616Event('refreshData', {
  studentNo: 'S001',
  projectNo: currentProject.projectNo,
})
```

## 6. 回复导师反馈

导师反馈页提交回复后，留在当前页并刷新：

```js
sendB616Event('replyFeedback', {
  studentNo: 'S001',
  projectNo: currentProject.projectNo,
  feedbackNo: feedback.billno,
  todoNo: feedback.relatedTodoNo,
  replyContent: replyText,
})
```

## 7. 手动触发项目状态刷新

BP生成完成、路演AI评分完成、反馈处理完成后都可以调用：

```js
sendB616Event('refreshProjectStatus', {
  studentNo: 'S001',
  projectNo: currentProject.projectNo,
  triggerEvent: 'roadshowScored',
  sourceFlow: 'roadshow_agent',
  relatedBillNo: drillRecord.billno,
})
```

## 8. 页面行为约定

- 默认学生号：`S001`
- 没传 `projectNo` 时，后端优先使用学生画像的当前关注项目。
- 选题推荐点击加入项目后，留在选题推荐页，前端弹加入成功提示，然后调用 `refreshData`。
- BP生成页生成完成后留在 BP 页，然后调用 `refreshProjectStatus`。
- 导师反馈页回复完成后留在导师反馈页，插件会刷新数据。
- 路演评分完成后调用 `refreshProjectStatus`，后端自动刷新项目状态并生成下一步待办。
