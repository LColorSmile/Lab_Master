package com.lab.equipment.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.lab.equipment.common.enums.AuditAction;
import com.lab.equipment.common.enums.AuditTargetType;
import com.lab.equipment.common.enums.UserRole;
import com.lab.equipment.common.exception.BusinessException;
import com.lab.equipment.common.util.AuditLogSupport;
import com.lab.equipment.common.util.PermissionUtils;
import com.lab.equipment.entity.AuditLog;
import com.lab.equipment.entity.Reservation;
import com.lab.equipment.entity.Repair;
import com.lab.equipment.mapper.AuditLogMapper;
import com.lab.equipment.mapper.ReservationMapper;
import com.lab.equipment.mapper.RepairMapper;
import com.lab.equipment.mapper.SysUserMapper;
import com.lab.equipment.security.CurrentUserHolder;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.apache.poi.ss.usermodel.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * 数据导出 Controller
 * 直接用 POI 写 .xlsx，返回 blob（Content-Type: application/vnd.openxmlformats-officedocument.spreadsheetml.sheet）
 */
@RestController
@RequestMapping("/api/export")
@RequiredArgsConstructor
public class ExportController {

    private final ReservationMapper reservationMapper;
    private final RepairMapper repairMapper;
    private final SysUserMapper sysUserMapper;
    private final AuditLogMapper auditLogMapper;
    private final com.lab.equipment.mapper.EquipmentMapper equipmentMapper;

    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    /**
     * 预约记录导出
     * 管理员导出全量；教师与学生仅能导出本人预约，避免越权拿到全站数据
     */
    @GetMapping("/reservations")
    @PreAuthorize("isAuthenticated()")
    public void exportReservations(@RequestParam(defaultValue = "") String status,
                                   @RequestParam(required = false) String startTime,
                                   @RequestParam(required = false) String endTime,
                                   HttpServletResponse resp) throws IOException {
        LocalDateTime from = parseTime(startTime);
        LocalDateTime to = parseTime(endTime);
        if (from != null && to != null && from.isAfter(to)) throw BusinessException.paramError("开始时间不能晚于结束时间");
        LambdaQueryWrapper<Reservation> query = new LambdaQueryWrapper<Reservation>()
                .eq(status != null && !status.isBlank(), Reservation::getStatus, status)
                .ge(from != null, Reservation::getCreateTime, from)
                .le(to != null, Reservation::getCreateTime, to);
        if (!PermissionUtils.canExportBusiness()) {
            query.eq(Reservation::getUserId, CurrentUserHolder.getCurrentUserId());
        }
        List<Reservation> list = reservationMapper.selectList(query.orderByDesc(Reservation::getCreateTime));
        String filename = "预约记录_" + LocalDate.now() + ".xlsx";
        writeWorkbook(resp, filename, wb -> {
            Sheet sheet = wb.createSheet("预约记录");
            int rowNum = 0;
            Row header = sheet.createRow(rowNum++);
            String[] headers = {"ID", "设备ID", "设备名称", "用户ID", "开始时间", "结束时间", "状态", "用途", "创建时间"};
            for (int i = 0; i < headers.length; i++) header.createCell(i).setCellValue(headers[i]);
            CellStyle headerStyle = wb.createCellStyle();
            Font f = wb.createFont(); f.setBold(true); headerStyle.setFont(f);
            for (int i = 0; i < headers.length; i++) header.getCell(i).setCellStyle(headerStyle);

            for (Reservation r : list) {
                Row row = sheet.createRow(rowNum++);
                row.createCell(0).setCellValue(r.getId());
                row.createCell(1).setCellValue(r.getEquipmentId() != null ? r.getEquipmentId() : 0);
                row.createCell(2).setCellValue(r.getEquipmentId() != null ? getEquipmentName(r.getEquipmentId()) : "");
                row.createCell(3).setCellValue(r.getUserId() != null ? r.getUserId() : 0);
                row.createCell(4).setCellValue(r.getStartTime() != null ? r.getStartTime().format(FMT) : "");
                row.createCell(5).setCellValue(r.getEndTime() != null ? r.getEndTime().format(FMT) : "");
                row.createCell(6).setCellValue(r.getStatus() != null ? r.getStatus() : "");
                row.createCell(7).setCellValue(r.getPurpose() != null ? r.getPurpose() : "");
                row.createCell(8).setCellValue(r.getCreateTime() != null ? r.getCreateTime().format(FMT) : "");
            }
            for (int i = 0; i < headers.length; i++) sheet.autoSizeColumn(i);
        });
    }

    /**
     * 报修记录导出
     * 管理员导出全量；教师与学生仅能导出本人上报的工单
     */
    @GetMapping("/repairs")
    @PreAuthorize("isAuthenticated()")
    public void exportRepairs(HttpServletResponse resp) throws IOException {
        LambdaQueryWrapper<Repair> query = new LambdaQueryWrapper<Repair>();
        if (!PermissionUtils.canExportBusiness()) {
            query.eq(Repair::getReporterId, CurrentUserHolder.getCurrentUserId());
        }
        List<Repair> list = repairMapper.selectList(query.orderByDesc(Repair::getCreateTime));
        String filename = "报修记录_" + LocalDate.now() + ".xlsx";
        writeWorkbook(resp, filename, wb -> {
            Sheet sheet = wb.createSheet("报修记录");
            int rowNum = 0;
            Row header = sheet.createRow(rowNum++);
            String[] headers = {"ID", "设备ID", "设备名称", "上报人ID", "状态", "优先级", "故障描述", "创建时间"};
            for (int i = 0; i < headers.length; i++) header.createCell(i).setCellValue(headers[i]);
            for (Repair r : list) {
                Row row = sheet.createRow(rowNum++);
                row.createCell(0).setCellValue(r.getId());
                row.createCell(1).setCellValue(r.getEquipmentId() != null ? r.getEquipmentId() : 0);
                row.createCell(2).setCellValue(r.getEquipmentId() != null ? getEquipmentName(r.getEquipmentId()) : "");
                row.createCell(3).setCellValue(r.getReporterId() != null ? r.getReporterId() : 0);
                row.createCell(4).setCellValue(r.getStatus() != null ? r.getStatus() : "");
                row.createCell(5).setCellValue(r.getPriority() != null ? r.getPriority() : "");
                row.createCell(6).setCellValue(r.getDescription() != null ? r.getDescription() : "");
                row.createCell(7).setCellValue(r.getCreateTime() != null ? r.getCreateTime().format(FMT) : "");
            }
            for (int i = 0; i < headers.length; i++) sheet.autoSizeColumn(i);
        });
    }

    /**
     * 审计日志导出（与页面查询条件保持一致）
     */
    @GetMapping("/audit-logs")
    @PreAuthorize("hasAnyRole('SYS_ADMIN', 'ADMIN')")
    public void exportAuditLogs(@RequestParam(required = false) Long userId,
                                @RequestParam(required = false) String action,
                                @RequestParam(required = false) String targetType,
                                @RequestParam(required = false) String keyword,
                                @RequestParam(required = false) String startTime,
                                @RequestParam(required = false) String endTime,
                                HttpServletResponse resp) throws IOException {
        LocalDateTime from = parseTime(startTime);
        LocalDateTime to = parseTime(endTime);
        if (from != null && to != null && from.isAfter(to)) throw BusinessException.paramError("开始时间不能晚于结束时间");

        LambdaQueryWrapper<AuditLog> wrapper = new LambdaQueryWrapper<>();
        // 权限收敛：实验室管理员只能导出自己的操作记录，且忽略前端传来的 userId
        if (!PermissionUtils.canViewAllAudit()) {
            wrapper.eq(AuditLog::getUserId, CurrentUserHolder.getCurrentUserId());
        } else if (userId != null) {
            wrapper.eq(AuditLog::getUserId, userId);
        }
        if (targetType != null && !targetType.isBlank()) wrapper.eq(AuditLog::getTargetType, targetType.trim());
        AuditLogSupport.applyActionFilter(wrapper, action);
        AuditLogSupport.applyKeywordFilter(wrapper, keyword);
        if (from != null) wrapper.ge(AuditLog::getCreateTime, from);
        if (to != null) wrapper.le(AuditLog::getCreateTime, to);
        wrapper.orderByDesc(AuditLog::getCreateTime);

        List<AuditLog> list = auditLogMapper.selectList(wrapper);
        AuditLogSupport.fillUserInfo(list, sysUserMapper);

        String filename = "审计日志_" + LocalDate.now() + ".xlsx";
        writeWorkbook(resp, filename, wb -> {
            Sheet sheet = wb.createSheet("审计日志");
            int rowNum = 0;
            Row header = sheet.createRow(rowNum++);
            String[] headers = {"ID", "操作人", "角色", "操作类型", "对象类型", "对象ID", "详情", "IP", "时间"};
            for (int i = 0; i < headers.length; i++) header.createCell(i).setCellValue(headers[i]);
            CellStyle headerStyle = wb.createCellStyle();
            Font f = wb.createFont(); f.setBold(true); headerStyle.setFont(f);
            for (int i = 0; i < headers.length; i++) header.getCell(i).setCellStyle(headerStyle);

            for (AuditLog a : list) {
                Row row = sheet.createRow(rowNum++);
                row.createCell(0).setCellValue(a.getId() != null ? a.getId() : 0);
                row.createCell(1).setCellValue(a.getUserName() != null ? a.getUserName() : (a.getUserId() != null ? "用户#" + a.getUserId() : "系统"));
                row.createCell(2).setCellValue(UserRole.labelOf(a.getUserRole()));
                row.createCell(3).setCellValue(AuditAction.labelOf(a.getAction()));
                row.createCell(4).setCellValue(AuditTargetType.labelOf(a.getTargetType()));
                row.createCell(5).setCellValue(a.getTargetId() != null ? a.getTargetId() : 0);
                row.createCell(6).setCellValue(a.getDetail() != null ? a.getDetail() : "");
                row.createCell(7).setCellValue(a.getIp() != null ? a.getIp() : "");
                row.createCell(8).setCellValue(a.getCreateTime() != null ? a.getCreateTime().format(FMT) : "");
            }
            for (int i = 0; i < headers.length; i++) sheet.autoSizeColumn(i);
        });
    }

    /** 同时接受页面的 yyyy-MM-dd HH:mm 和 ISO 时间；无效筛选不能默默退化成全量导出。 */
    private static LocalDateTime parseTime(String value) {
        if (value == null || value.isBlank()) return null;
        try {
            String v = value.trim().replace(' ', 'T');
            if (v.length() == 16) v = v + ":00";
            return LocalDateTime.parse(v);
        } catch (Exception e) {
            throw BusinessException.paramError("时间格式应为 yyyy-MM-dd HH:mm");
        }
    }

    /**
     * 统计报表导出（汇总概览 + 各分类统计）
     */
    @GetMapping("/statistics")
    @PreAuthorize("hasAnyRole('ADMIN', 'SYS_ADMIN', 'TEACHER')")
    public void exportStatistics(@RequestParam(defaultValue = "30") int days,
                                 HttpServletResponse resp) throws IOException {
        if (days < 1 || days > 365) throw BusinessException.paramError("统计范围须为 1 至 365 天");
        LocalDateTime start = LocalDate.now().minusDays(days).atStartOfDay();

        long totalEquipment = equipmentMapper.selectCount(null);
        long totalReservations = reservationMapper.selectCount(
                new LambdaQueryWrapper<Reservation>().ge(Reservation::getCreateTime, start));
        long approvedReservations = reservationMapper.selectCount(
                new LambdaQueryWrapper<Reservation>()
                        .ge(Reservation::getCreateTime, start)
                        .eq(Reservation::getStatus, "APPROVED"));
        long totalRepairs = repairMapper.selectCount(
                new LambdaQueryWrapper<Repair>().ge(Repair::getCreateTime, start));

        String filename = "统计报表_" + days + "天_" + LocalDate.now() + ".xlsx";
        writeWorkbook(resp, filename, wb -> {
            // Sheet1 概览
            Sheet sheet1 = wb.createSheet("概览");
            CellStyle headerStyle = wb.createCellStyle();
            Font f = wb.createFont(); f.setBold(true); headerStyle.setFont(f);

            int rowNum = 0;
            Row header = sheet1.createRow(rowNum++);
            header.createCell(0).setCellValue("指标"); header.createCell(1).setCellValue("数值");
            header.getCell(0).setCellStyle(headerStyle); header.getCell(1).setCellStyle(headerStyle);
            String[][] overview = {
                    {"设备总数", String.valueOf(totalEquipment)},
                    {days + "天内预约总数", String.valueOf(totalReservations)},
                    {days + "天内已批准预约", String.valueOf(approvedReservations)},
                    {days + "天内报修总数", String.valueOf(totalRepairs)}
            };
            for (String[] o : overview) {
                Row row = sheet1.createRow(rowNum++);
                row.createCell(0).setCellValue(o[0]);
                row.createCell(1).setCellValue(o[1]);
            }
            sheet1.autoSizeColumn(0); sheet1.autoSizeColumn(1);

            // Sheet2 预约趋势
            Sheet sheet2 = wb.createSheet("预约趋势");
            rowNum = 0;
            header = sheet2.createRow(rowNum++);
            header.createCell(0).setCellValue("日期"); header.createCell(1).setCellValue("预约数");
            header.getCell(0).setCellStyle(headerStyle); header.getCell(1).setCellStyle(headerStyle);
            for (int i = days - 1; i >= 0; i--) {
                LocalDate d = LocalDate.now().minusDays(i);
                long c = reservationMapper.selectCount(
                        new LambdaQueryWrapper<Reservation>()
                                .eq(Reservation::getStatus, "APPROVED")
                                .ge(Reservation::getCreateTime, d.atStartOfDay())
                                .lt(Reservation::getCreateTime, d.plusDays(1).atStartOfDay()));
                Row row = sheet2.createRow(rowNum++);
                row.createCell(0).setCellValue(d.toString());
                row.createCell(1).setCellValue(c);
            }
            sheet2.autoSizeColumn(0); sheet2.autoSizeColumn(1);
        });
    }

    // ========== 工具 ==========

    private void writeWorkbook(HttpServletResponse resp, String filename,
                                WorkbookWriter writer) throws IOException {
        Workbook wb = new XSSFWorkbook();
        writer.write(wb);
        resp.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        resp.setHeader("Content-Disposition",
                "attachment; filename=\"" + URLEncoder.encode(filename, StandardCharsets.UTF_8) + "\"");
        try (var out = resp.getOutputStream()) {
            wb.write(out);
        }
        wb.close();
    }

    @FunctionalInterface
    private interface WorkbookWriter {
        void write(Workbook wb) throws IOException;
    }

    private String getEquipmentName(Long equipmentId) {
        var eq = equipmentMapper.selectById(equipmentId);
        return eq != null && eq.getName() != null ? eq.getName() : "";
    }
}
