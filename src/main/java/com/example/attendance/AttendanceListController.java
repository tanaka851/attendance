package com.example.attendance;

import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

@Controller
@RequiredArgsConstructor
public class AttendanceListController {

    private final EmployeeRepository employeeRepository;
    private final AttendanceRepository attendanceRepository;

    private static final ZoneId JST = ZoneId.of("Asia/Tokyo");
    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm");

    private Long getCurrentEmpId(HttpSession session) {
        return (Long) session.getAttribute("loginEmpId");
    }

    // 一覧画面の表示
    @GetMapping("/attendance/list")
    public String showList(@RequestParam(value = "dept", required = false) String dept,
                           Model model,
                           HttpSession session) {
        Long loginEmpId = getCurrentEmpId(session);
        if (loginEmpId == null) {
            return "redirect:/login";
        }

        Employee myEmployee = employeeRepository.findById(loginEmpId).orElse(null);
        if (myEmployee == null) {
            session.invalidate();
            return "redirect:/login";
        }

        boolean isManager = myEmployee.isManagerAccount();
        String currentDept = (myEmployee.getDepartment() != null && !myEmployee.getDepartment().isBlank())
                ? myEmployee.getDepartment()
                : "開発第1部";
        LocalDate today = LocalDate.now(JST);

        String selectedDept = currentDept;
        List<Employee> employees;
        List<String> departments = List.of(currentDept);

        if (isManager) {
            // 上司は全部署リストを取得し、部署切り替え・全社員表示が可能
            departments = employeeRepository.findAllByOrderByEmployeeNoAsc().stream()
                    .map(e -> (e.getDepartment() != null && !e.getDepartment().isBlank()) ? e.getDepartment() : "開発第1部")
                    .distinct()
                    .toList();

            if (dept != null && !dept.isBlank()) {
                selectedDept = dept;
            }

            if ("ALL".equals(selectedDept)) {
                employees = employeeRepository.findAllByOrderByEmployeeNoAsc();
            } else {
                employees = employeeRepository.findByDepartmentOrderByIdAsc(selectedDept);
            }
        } else {
            employees = employeeRepository.findByDepartmentOrderByIdAsc(currentDept);
        }

        List<AttendanceListDto> dtoList = new ArrayList<>();
        int countWorking = 0;
        int countLeft = 0;
        int countBefore = 0;

        for (Employee emp : employees) {
            var recordOpt = attendanceRepository.findByEmployeeIdAndTargetDate(emp.getId(), today);

            WorkStatus status = recordOpt.map(AttendanceRecord::getWorkStatus).orElse(WorkStatus.BEFORE_WORK);
            String location = recordOpt.map(AttendanceRecord::getWorkLocation).orElse("-");
            String clockInTime = recordOpt
                    .map(AttendanceRecord::getClockInTime)
                    .map(t -> t.format(TIME_FMT))
                    .orElse("-");
            String clockOutTime = recordOpt
                    .map(AttendanceRecord::getClockOutTime)
                    .map(t -> t.format(TIME_FMT))
                    .orElse("-");

            if (status == WorkStatus.WORKING || status == WorkStatus.ON_BREAK) countWorking++;
            else if (status == WorkStatus.LEFT) countLeft++;
            else countBefore++;

            String note = emp.getId().equals(loginEmpId)
                    ? "(自分)"
                    : (emp.getNote() != null && !emp.getNote().isBlank() ? emp.getNote() : "-");

            String empDept = (emp.getDepartment() != null && !emp.getDepartment().isBlank())
                    ? emp.getDepartment()
                    : "開発第1部";

            dtoList.add(AttendanceListDto.builder()
                    .id(emp.getId())
                    .no(emp.getEmployeeNo())
                    .name(emp.getName())
                    .department(empDept)
                    .statusLabel(status.getLabel())
                    .workLocation(location != null && !location.isBlank() ? location : "-")
                    .clockInTime(clockInTime)
                    .clockOutTime(clockOutTime)
                    .phone(emp.getPhone())
                    .email(emp.getEmail())
                    .note(note)
                    .build());
        }

        model.addAttribute("loginEmpId", loginEmpId);
        model.addAttribute("loginUser", myEmployee.getName());
        model.addAttribute("department", "ALL".equals(selectedDept) ? "すべての部署" : selectedDept);
        model.addAttribute("selectedDept", selectedDept);
        model.addAttribute("departments", departments);
        model.addAttribute("targetDate", today);
        model.addAttribute("myEmployee", myEmployee);
        model.addAttribute("isManager", isManager);
        model.addAttribute("attendanceList", dtoList);
        model.addAttribute("countTotal", dtoList.size());
        model.addAttribute("countWorking", countWorking);
        model.addAttribute("countLeft", countLeft);
        model.addAttribute("countBefore", countBefore);

        return "attendance_list";
    }

    // 連絡先更新処理
    @PostMapping("/attendance/list/update-contact")
    @Transactional
    public String updateContact(@RequestParam(value = "phone", required = false) String phone,
                                @RequestParam(value = "email", required = false) String email,
                                @RequestParam(value = "note", required = false) String note,
                                HttpSession session,
                                RedirectAttributes redirectAttributes) {

        Long loginEmpId = getCurrentEmpId(session);
        if (loginEmpId == null) {
            return "redirect:/login";
        }

        var empOpt = employeeRepository.findById(loginEmpId);
        if (empOpt.isEmpty()) {
            redirectAttributes.addFlashAttribute("errorMessage", "対象の社員データが見つかりません。");
            return "redirect:/attendance/list";
        }

        Employee emp = empOpt.get();
        if (phone != null) emp.setPhone(phone);
        if (email != null) emp.setEmail(email);
        if (note != null) emp.setNote(note);
        employeeRepository.save(emp);

        redirectAttributes.addFlashAttribute("successMessage", "連絡先情報を更新しました。");
        return "redirect:/attendance/list";
    }

    // 【上司専用】社員追加処理
    @PostMapping("/attendance/list/add-employee")
    @Transactional
    public String addEmployee(@RequestParam("employeeNo") String employeeNo,
                              @RequestParam("name") String name,
                              @RequestParam(value = "password", required = false) String password,
                              @RequestParam(value = "department", required = false) String department,
                              @RequestParam(value = "phone", required = false) String phone,
                              @RequestParam(value = "email", required = false) String email,
                              @RequestParam(value = "note", required = false) String note,
                              @RequestParam(value = "manager", defaultValue = "false") boolean manager,
                              HttpSession session,
                              RedirectAttributes redirectAttributes) {

        Long loginEmpId = getCurrentEmpId(session);
        if (loginEmpId == null) {
            return "redirect:/login";
        }

        Employee loginEmp = employeeRepository.findById(loginEmpId).orElse(null);
        if (loginEmp == null || !loginEmp.isManagerAccount()) {
            redirectAttributes.addFlashAttribute("errorMessage", "社員の追加は上司アカウントのみ行えます。");
            return "redirect:/attendance/list";
        }

        if (employeeNo == null || employeeNo.isBlank() || name == null || name.isBlank()) {
            redirectAttributes.addFlashAttribute("errorMessage", "社員番号と氏名は必須です。");
            return "redirect:/attendance/list";
        }

        if (employeeRepository.existsByEmployeeNo(employeeNo.trim())) {
            redirectAttributes.addFlashAttribute("errorMessage", "社員番号「" + employeeNo.trim() + "」は既に登録されています。");
            return "redirect:/attendance/list";
        }

        String targetDept = (department != null && !department.isBlank())
                ? department.trim()
                : (loginEmp.getDepartment() != null && !loginEmp.getDepartment().isBlank()
                    ? loginEmp.getDepartment()
                    : "開発第1部");

        String rawPassword = (password != null && !password.isBlank()) ? password.trim() : "1234";

        Employee newEmp = Employee.builder()
                .employeeNo(employeeNo.trim())
                .name(name.trim())
                .password(rawPassword)
                .department(targetDept)
                .phone(phone != null ? phone.trim() : "")
                .email(email != null ? email.trim() : "")
                .note(note != null ? note.trim() : "")
                .manager(manager)
                .build();

        employeeRepository.save(newEmp);

        redirectAttributes.addFlashAttribute("successMessage", "社員「" + newEmp.getName() + "」を追加しました。");
        redirectAttributes.addAttribute("dept", targetDept);
        return "redirect:/attendance/list";
    }

    // 【上司専用】社員削除処理
    @PostMapping("/attendance/list/delete-employee")
    @Transactional
    public String deleteEmployee(@RequestParam("employeeId") Long employeeId,
                                 @RequestParam(value = "dept", required = false) String dept,
                                 HttpSession session,
                                 RedirectAttributes redirectAttributes) {

        Long loginEmpId = getCurrentEmpId(session);
        if (loginEmpId == null) {
            return "redirect:/login";
        }

        Employee loginEmp = employeeRepository.findById(loginEmpId).orElse(null);
        if (loginEmp == null || !loginEmp.isManagerAccount()) {
            redirectAttributes.addFlashAttribute("errorMessage", "社員の削除は上司アカウントのみ行えます。");
            return "redirect:/attendance/list";
        }

        if (loginEmpId.equals(employeeId)) {
            redirectAttributes.addFlashAttribute("errorMessage", "ログイン中の自分自身は削除できません。");
            return "redirect:/attendance/list";
        }

        var targetOpt = employeeRepository.findById(employeeId);
        if (targetOpt.isEmpty()) {
            redirectAttributes.addFlashAttribute("errorMessage", "対象の社員が見つかりません。");
            return "redirect:/attendance/list";
        }

        Employee target = targetOpt.get();
        attendanceRepository.deleteByEmployeeId(target.getId());
        employeeRepository.delete(target);

        redirectAttributes.addFlashAttribute("successMessage", "社員「" + target.getName() + "」を削除しました。");
        if (dept != null && !dept.isBlank()) {
            redirectAttributes.addAttribute("dept", dept);
        }
        return "redirect:/attendance/list";
    }
}