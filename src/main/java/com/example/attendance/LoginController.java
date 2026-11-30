package com.example.attendance;

import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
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
    public String loginPage(Model model) {
        model.addAttribute("employees", employeeRepository.findAll());
        return "login";
    }

    // 2. ログイン実行（パスワード照合）
    @PostMapping("/login")
    public String doLogin(@RequestParam("employeeId") Long employeeId,
                          @RequestParam("password") String password,
                          HttpSession session,
                          RedirectAttributes redirectAttributes) {

        Employee emp = employeeRepository.findById(employeeId).orElse(null);

        if (emp == null || emp.getPassword() == null || !emp.getPassword().equals(password)) {
            redirectAttributes.addFlashAttribute("errorMessage", "パスワードが正しくありません。");
            return "redirect:/login";
        }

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