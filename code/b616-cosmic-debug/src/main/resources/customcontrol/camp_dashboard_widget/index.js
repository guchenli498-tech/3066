(function (KDApi, $) {
  function MyComponent(model) {
    this.model = model;
  }

  var DEFAULT_DATA = {
    projectCount: 12,
    bpCount: 8,
    avgScore: 78,
    mentorTodo: 5,
    projectName: "科创智导：大学生科研项目智能孵化系统",
    studentName: "李同学",
    majorInfo: "大数据与软件学院 / 软件工程",
    stage: "已生成BP",
    painPoint: "传统科研项目存在选题盲目、申报材料粗糙、导师匹配低效等问题。",
    maturityScore: 75
  };

  function getData(props) {
    var payload = props && props.data ? props.data : {};
    return $.extend({}, DEFAULT_DATA, payload);
  }

  function bindEvents(model) {
    var $root = $(model.dom);
    $root.off(".campDashboard");
    $root.on("click.campDashboard", ".js-dashboard-action", function () {
      var action = $(this).data("action");
      model.invoke("dashboardAction", { action: action });
    });
  }

  function updateData(model, props) {
    var data = getData(props);
    var $root = $(model.dom);

    $root.find("#projectCount").text(data.projectCount);
    $root.find("#bpCount").text(data.bpCount);
    $root.find("#avgScore").text(data.avgScore + "%");
    $root.find("#mentorTodo").text(data.mentorTodo);
    $root.find("#projectName").text(data.projectName);
    $root.find("#studentName").text(data.studentName);
    $root.find("#majorInfo").text(data.majorInfo);
    $root.find("#stage").text(data.stage);
    $root.find("#painPoint").text(data.painPoint);
    $root.find("#maturityScore").text(data.maturityScore + "%");
  }

  function renderTemplate(model, props) {
    var templateResult = KDApi.getTemplateStringByFilePath("./html/dashboard.html", model, {});

    function afterTemplate(templateHtml) {
      model.dom.innerHTML = templateHtml;
      bindEvents(model);
      updateData(model, props);
      model.campDashboardReady = true;
    }

    if (templateResult && typeof templateResult.then === "function") {
      templateResult.then(function (templateHtml) {
        afterTemplate(templateHtml || "");
      });
      return;
    }

    afterTemplate(templateResult || "");
  }

  MyComponent.prototype = {
    init: function (props) {
      var model = this.model;
      KDApi.loadFile("./css/dashboard.css", model, function () {
        renderTemplate(model, props);
      });
    },

    update: function (props) {
      if (!this.model.campDashboardReady) {
        this.init(props);
        return;
      }
      updateData(this.model, props);
    },

    destoryed: function () {
      var model = this.model;
      $(model.dom).off(".campDashboard");
      $(model.dom).empty();
      model.campDashboardReady = false;
    }
  };

  KDApi.register("campDashboard", MyComponent);
})(window.KDApi, jQuery);
