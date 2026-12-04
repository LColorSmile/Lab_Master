package com.lab.equipment.ai;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** 将明确的导出指令映射到数据统计页现有的三个导出接口。 */
public final class AdminAssistantExportCommand {

    private static final Pattern RECENT_DAYS = Pattern.compile("(?:最近|近|过去)\\s*(\\d+)\\s*(?:天|日)");
    private static final Pattern DATE = Pattern.compile("\\d{4}(?:[-/]\\d{1,2}[-/]\\d{1,2}|年\\d{1,2}月\\d{1,2}日)");
    private static final DateTimeFormatter TIME = DateTimeFormatter.ISO_LOCAL_DATE_TIME;
    private static final String OPTIONS = "可直接导出：统计报表、预约记录、审计日志。"
            + "例如说“导出近 7 天统计报表”“导出近 30 天预约记录”或“导出审计日志”。一次请指定一种数据。";

    private AdminAssistantExportCommand() {}

    public record Command(String type, String label, Map<String, Object> params, String reply) {
        public boolean shouldDownload() { return type != null; }
    }

    public static Command parse(String question, int selectedDays, LocalDateTime now) {
        String text = question.toLowerCase(Locale.ROOT).trim();
        boolean action = hasAny(text, "导出", "下载", "export", "download")
                || (hasAny(text, "生成", "制作", "整理", "保存")
                    && hasAny(text, "excel", "xlsx", "报表"));
        if (!action) return null;

        if (hasAny(text, "不要导出", "别导出", "不想导出", "不需要导出", "无需导出", "不要下载", "别下载")) {
            return help("没有执行导出。" + OPTIONS);
        }
        if (hasAny(text, "如何导出", "怎么导出", "能否导出", "可以导出", "能导出", "导出什么", "如何下载", "怎么下载")) {
            return help(OPTIONS);
        }

        boolean statistics = hasAny(text, "统计报表", "统计数据", "统计汇总", "概览报表", "汇总报表", "statistics report");
        boolean reservations = hasAny(text, "预约记录", "预约明细", "预约数据", "预约列表", "reservation", "booking");
        boolean audit = hasAny(text, "审计日志", "操作日志", "审计记录", "audit log");
        if (!statistics && !reservations && !audit) {
            statistics = hasAny(text, "数据统计", "报表", "统计表");
            if (!statistics && hasAny(text, "预约")) reservations = true;
            if (!statistics && !reservations && hasAny(text, "审计")) audit = true;
        }
        int count = (statistics ? 1 : 0) + (reservations ? 1 : 0) + (audit ? 1 : 0);
        if (count != 1) return help(OPTIONS);

        Integer rangeDays = recentDays(text);
        if (rangeDays != null && (rangeDays < 1 || rangeDays > 365)) {
            return help("导出时间范围须为近 1 至 365 天。" + OPTIONS);
        }
        if (rangeDays == null && (DATE.matcher(text).find() || hasAny(text, "本月", "上月", "今年", "去年"))) {
            return help("当前仅支持“近 N 天”的时间范围，请改写指令。" + OPTIONS);
        }
        if (rangeDays == null && hasAny(text, "最近", "近期")) rangeDays = selectedDays;

        Map<String, Object> params = new LinkedHashMap<>();
        if (statistics) {
            int days = rangeDays == null ? selectedDays : rangeDays;
            params.put("days", days);
            return new Command("statistics", "近 " + days + " 天统计报表", params,
                    "正在导出近 " + days + " 天统计报表 Excel。统计范围按数据统计页现有口径计算。");
        }
        if (rangeDays != null) {
            params.put("startTime", now.minusDays(rangeDays).format(TIME));
            params.put("endTime", now.format(TIME));
        }
        if (reservations) {
            String label = rangeDays == null ? "全部预约记录" : "近 " + rangeDays + " 天预约记录";
            return new Command("reservations", label, params,
                    "正在导出" + label + " Excel。时间范围按预约创建时间筛选。");
        }
        String label = rangeDays == null ? "审计日志" : "近 " + rangeDays + " 天审计日志";
        return new Command("auditLogs", label, params,
                "正在导出" + label + " Excel。普通管理员只能导出自己的操作记录。");
    }

    private static Command help(String reply) {
        return new Command(null, null, Map.of(), reply);
    }

    private static Integer recentDays(String text) {
        Matcher match = RECENT_DAYS.matcher(text);
        if (match.find()) {
            try { return Integer.parseInt(match.group(1)); }
            catch (NumberFormatException ignored) { return 366; }
        }
        if (hasAny(text, "近一周", "最近一周", "过去一周", "近一个星期")) return 7;
        if (hasAny(text, "近两周", "最近两周")) return 14;
        if (hasAny(text, "近一个月", "最近一个月")) return 30;
        if (hasAny(text, "近两个月", "最近两个月")) return 60;
        if (hasAny(text, "近三个月", "最近三个月")) return 90;
        if (hasAny(text, "近一年", "最近一年")) return 365;
        return null;
    }

    private static boolean hasAny(String text, String... values) {
        for (String value : values) if (text.contains(value)) return true;
        return false;
    }
}
