package com.example.attendance;

import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Controller
@RequiredArgsConstructor
public class AttendanceSummaryController {

    private final EmployeeRepository employeeRepository;
    private final AttendanceRepository attendanceRepository;

    private static final ZoneId JST = ZoneId.of("Asia/Tokyo");
    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyy/MM/dd");
    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm");

    @GetMapping("/attendance/summary")
    public String showSummary(@RequestParam(value = "employeeId", required = false) Long employeeId,
                              @RequestParam(value = "yearMonth", required = false) String yearMonthStr,
                              HttpSession session,
                              Model model,
                              RedirectAttributes redirectAttributes) {

        // 1. ログインチェック
        Long loginEmpId = (Long) session.getAttribute("loginEmpId");
        if (loginEmpId == null) {
            return "redirect:/login";
        }

        Employee loginEmp = employeeRepository.findById(loginEmpId).orElse(null);
        if (loginEmp == null) {
            session.invalidate();
            return "redirect:/login";
        }

        boolean isManager = loginEmp.isManagerAccount();
        String loginDept = (loginEmp.getDepartment() != null && !loginEmp.getDepartment().isBlank())
                ? loginEmp.getDepartment()
                : "開発第1部";

        // 2. 対象年月の決定
        YearMonth targetMonth = YearMonth.now(JST);
        if (yearMonthStr != null && !yearMonthStr.isBlank()) {
            try {
                targetMonth = YearMonth.parse(yearMonthStr.trim());
            } catch (DateTimeParseException ignored) {
                targetMonth = YearMonth.now(JST);
            }
        }

        // 3. 選択可能な社員リスト（管理者は全社員、一般は同じ部署の社員のみ）
        List<Employee> selectableEmployees = isManager
                ? employeeRepository.findAllByOrderByEmployeeNoAsc()
                : employeeRepository.findByDepartmentOrderByIdAsc(loginDept);

        if (selectableEmployees.isEmpty()) {
            redirectAttributes.addFlashAttribute("errorMessage", "社員データが存在しません。");
            return "redirect:/attendance/list";
        }

        // 4. 対象社員の決定（一般社員が他部署のIDを指定した場合は自分に戻す）
        Employee targetEmp = null;
        if (employeeId != null) {
            Employee found = employeeRepository.findById(employeeId).orElse(null);
            if (found != null) {
                String targetDept = (found.getDepartment() != null && !found.getDepartment().isBlank())
                        ? found.getDepartment()
                        : "開発第1部";
                if (isManager || loginDept.equals(targetDept)) {
                    targetEmp = found;
                }
            }
        }
        if (targetEmp == null) {
            targetEmp = loginEmp;
        }

        // 5. 指定月の勤怠レコード取得
        LocalDate monthStart = targetMonth.atDay(1);
        LocalDate monthEnd = targetMonth.atEndOfMonth();
        List<AttendanceRecord> records =
                attendanceRepository.findByEmployeeIdAndTargetDateBetween(targetEmp.getId(), monthStart, monthEnd);

        Map<LocalDate, AttendanceRecord> recordMap = records.stream()
                .collect(Collectors.toMap(
                        AttendanceRecord::getTargetDate,
                        Function.identity(),
                        (existing, replacement) -> replacement
                ));

        // 6. 1日〜末日までの明細作成
        LocalDate today = LocalDate.now(JST);
        LocalTime now = LocalTime.now(JST);

        List<DailyAttendanceSummaryDto> dailyList = new ArrayList<>();
        long totalWorkMinutes = 0;
        long totalOvertimeMinutes = 0;
        int workDays = 0;

        for (int day = 1; day <= targetMonth.lengthOfMonth(); day++) {
            LocalDate date = targetMonth.atDay(day);
            DayOfWeek dow = date.getDayOfWeek();
            boolean isWeekend = (dow == DayOfWeek.SATURDAY || dow == DayOfWeek.SUNDAY);
            String dowJa = dow.getDisplayName(TextStyle.SHORT, Locale.JAPANESE);
            String dateLabel = date.format(DATE_FMT) + " (" + dowJa + ")";

            AttendanceRecord record = recordMap.get(date);

            if (record == null || record.getClockInTime() == null) {
                String statusLabel = (record != null && record.getWorkStatus() != null)
                        ? record.getWorkStatus().getLabel()
                        : "-";
                String location = (record != null && record.getWorkLocation() != null && !record.getWorkLocation().isBlank())
                        ? record.getWorkLocation()
                        : "-";

                dailyList.add(DailyAttendanceSummaryDto.builder()
                        .dateLabel(dateLabel)
                        .weekend(isWeekend)
                        .statusLabel(statusLabel)
                        .workLocation(location)
                        .clockInTime("-")
                        .clockOutTime("-")
                        .breakTime("-")
                        .workTime("-")
                        .overtime("-")
                        .dailyReport(isManager && record != null && record.getDailyReport() != null ? record.getDailyReport() : "")
                        .note("")
                        .build());
                continue;
            }

            String clockInStr = record.getClockInTime().format(TIME_FMT);
            String clockOutStr = record.getClockOutTime() != null ? record.getClockOutTime().format(TIME_FMT) : "-";
            String location = (record.getWorkLocation() != null && !record.getWorkLocation().isBlank())
                    ? record.getWorkLocation()
                    : "-";

            // 管理者以外は出退勤時刻・状況・勤務場所のみ（勤務時間や集計値は算出・表示しない）
            if (!isManager) {
                dailyList.add(DailyAttendanceSummaryDto.builder()
                        .dateLabel(dateLabel)
                        .weekend(isWeekend)
                        .statusLabel(record.getWorkStatus().getLabel())
                        .workLocation(location)
                        .clockInTime(clockInStr)
                        .clockOutTime(clockOutStr)
                        .breakTime("-")
                        .workTime("-")
                        .overtime("-")
                        .dailyReport("")
                        .note("")
                        .build());
                continue;
            }

            // 管理者用の勤務時間・残業時間集計
            workDays++;
            long breakMin = (record.getBreakMinutes() != null) ? record.getBreakMinutes() : 0L;

            LocalTime endTime = null;
            String note = "";

            if (record.getClockOutTime() != null) {
                endTime = record.getClockOutTime();
            } else if (today.equals(date)) {
                if (record.getWorkStatus() == WorkStatus.WORKING) {
                    endTime = now;
                    note = "勤務中(暫定)";
                } else if (record.getWorkStatus() == WorkStatus.ON_BREAK) {
                    endTime = (record.getBreakStartTime() != null) ? record.getBreakStartTime() : now;
                    note = "休憩中(暫定)";
                }
            } else {
                note = "退勤未打刻";
            }

            String workTimeStr = "-";
            String overtimeStr = "-";
            if (endTime != null) {
                long rawMinutes = Math.max(0, Duration.between(record.getClockInTime(), endTime).toMinutes());
                long dailyWorkMinutes = Math.max(0, rawMinutes - breakMin);
                long dailyOvertimeMinutes = Math.max(0, dailyWorkMinutes - 480);

                totalWorkMinutes += dailyWorkMinutes;
                totalOvertimeMinutes += dailyOvertimeMinutes;

                workTimeStr = formatHourMinutes(dailyWorkMinutes);
                overtimeStr = formatHourMinutes(dailyOvertimeMinutes);
            }

            dailyList.add(DailyAttendanceSummaryDto.builder()
                    .dateLabel(dateLabel)
                    .weekend(isWeekend)
                    .statusLabel(record.getWorkStatus().getLabel())
                    .workLocation(location)
                    .clockInTime(clockInStr)
                    .clockOutTime(clockOutStr)
                    .breakTime(breakMin > 0 ? breakMin + "分" : "0分")
                    .workTime(workTimeStr)
                    .overtime(overtimeStr)
                    .dailyReport(record.getDailyReport() != null ? record.getDailyReport() : "")
                    .note(note)
                    .build());
        }

        String overtimeStatus;
        String overtimeColor;
        if (totalOvertimeMinutes >= 45 * 60) {
            overtimeStatus = "超過";
            overtimeColor = "#d9534f";
        } else if (totalOvertimeMinutes >= 30 * 60) {
            overtimeStatus = "注意";
            overtimeColor = "#f0ad4e";
        } else {
            overtimeStatus = "正常";
            overtimeColor = "#155724";
        }

        model.addAttribute("isManager", isManager);
        model.addAttribute("loginUser", loginEmp.getName());
        model.addAttribute("allEmployees", selectableEmployees);
        model.addAttribute("targetEmployee", targetEmp);
        model.addAttribute("yearMonth", targetMonth.toString());
        model.addAttribute("yearMonthLabel", targetMonth.getYear() + "年" + targetMonth.getMonthValue() + "月");
        model.addAttribute("dailyList", dailyList);
        model.addAttribute("workDays", workDays);
        model.addAttribute("totalWorkTime", formatHourMinutes(totalWorkMinutes));
        model.addAttribute("totalOvertime", formatHourMinutes(totalOvertimeMinutes));
        model.addAttribute("overtimeStatus", overtimeStatus);
        model.addAttribute("overtimeColor", overtimeColor);

        return "attendance_summary";
    }

    private String formatHourMinutes(long totalMinutes) {
        long hours = totalMinutes / 60;
        long mins = totalMinutes % 60;
        return String.format("%d時間%02d分", hours, mins);
    }
}