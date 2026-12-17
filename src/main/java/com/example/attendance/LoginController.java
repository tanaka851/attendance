package com.example.attendance;

import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequiredArgsConstructor
public class LoginController {

    private final EmployeeRepository employeeRepository;

    // 1. ログイン画面の表示
    @GetMapping("/login")
    public String loginPage() {
        return "login";
    }

    // 2. ログイン実行（社員番号 + パスワード照合）
    @PostMapping("/login")
    public String doLogin(@RequestParam("employeeNo") String employeeNo,
                          @RequestParam("password") String password,
                          HttpSession session,
                          RedirectAttributes redirectAttributes) {

        String trimmedNo = (employeeNo != null) ? employeeNo.trim() : "";

        if (trimmedNo.isEmpty() || password == null || password.isEmpty()) {
            redirectAttributes.addFlashAttribute("errorMessage", "社員番号（ID）とパスワードを入力してください。");
            redirectAttributes.addFlashAttribute("employeeNo", trimmedNo);
            return "redirect:/login";
        }

        Employee emp = employeeRepository.findByEmployeeNo(trimmedNo).orElse(null);

        if (emp == null || emp.getPassword() == null || !emp.getPassword().equals(password)) {
            redirectAttributes.addFlashAttribute("errorMessage", "社員番号（ID）またはパスワードが正しくありません。");
            redirectAttributes.addFlashAttribute("employeeNo", trimmedNo);
            return "redirect:/login";
        }

        // セッションには従来通りDBの主キー(emp.getId())を保存
        session.setAttribute("loginEmpId", emp.getId());
        return "redirect:/"; // static/index.html が開きます
    }

    // 3. ログアウト
    @GetMapping("/logout")
    public String logout(HttpSession session) {
        session.invalidate();
        return "redirect:/login";
    }
}